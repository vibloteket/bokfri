package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Exact budget rows scoped to a company and accounting year. Does not write ledger rows. */
public final class NormalizedBudgetStore {
    public record Row(int account, LocalDate start, LocalDate end, BigDecimal amount) {}
    private record Key(int account, YearMonth month) {}
    private final Connection sql;
    private final int company;
    private final int year;

    public NormalizedBudgetStore(Connection sql, int company, int year) {
        this.sql = sql;
        this.company = company;
        this.year = year;
    }

    public List<Row> rows() throws SQLException {
        var result = new ArrayList<Row>();
        try (var query = sql.prepareStatement("""
                SELECT a.number,b.period_start,b.period_end,b.amount FROM budget_entry b
                JOIN account a ON a.id=b.account_id AND a.accounting_year_id=b.accounting_year_id
                JOIN accounting_year y ON y.id=b.accounting_year_id JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND y.legacy_id=? ORDER BY a.number,b.period_start
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Row(rows.getInt(1), rows.getObject(2, LocalDate.class),
                        rows.getObject(3, LocalDate.class), rows.getBigDecimal(4)));
            }
        }
        return List.copyOf(result);
    }

    /** Replaces exactly the reviewed rows. Unchanged imported periods are not normalized. */
    public List<Row> replace(List<Row> expected, List<Row> changes, LocalDate from, LocalDate to) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Budget edits require a caller-owned serializable transaction");
        }
        if (!rows().equals(expected)) throw new IllegalArgumentException("Budgeten har ändrats. Läs in den igen.");
        var accounts = new HashMap<Integer, Long>();
        long yearId;
        try (var query = sql.prepareStatement("""
                SELECT y.id,a.number,a.id FROM accounting_year y JOIN company c ON c.id=y.company_id
                LEFT JOIN account a ON a.accounting_year_id=y.id WHERE c.legacy_id=? AND y.legacy_id=?
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Budget year not found");
                yearId = rows.getLong(1);
                do {
                    var account = rows.getObject(2, Integer.class);
                    if (account != null) accounts.put(account, rows.getLong(3));
                } while (rows.next());
            }
        }
        Set<Key> seen = new HashSet<>();
        for (Row row : changes) {
            YearMonth month = YearMonth.from(row.start());
            if (!accounts.containsKey(row.account()) || !seen.add(new Key(row.account(), month))) {
                throw new IllegalArgumentException("Välj ett konto i året och högst en rad per konto och månad.");
            }
            boolean storedPeriod = expected.stream().anyMatch(old -> old.account() == row.account()
                    && old.start().equals(row.start()) && old.end().equals(row.end()));
            if (!storedPeriod && (!row.start().equals(month.atDay(1)) || !row.end().equals(month.atEndOfMonth())
                    || row.end().isBefore(from) || row.start().isAfter(to))) {
                throw new IllegalArgumentException("Nya rader måste avse en kalendermånad i valt räkenskapsår.");
            }
            if (row.amount() != null) {
                var amount = row.amount().stripTrailingZeros();
                if (amount.scale() > 30 || (long) amount.precision() - amount.scale() > 70) {
                    throw new IllegalArgumentException("Budgetbeloppet ryms inte utan avrundning.");
                }
            }
        }
        try (var delete = sql.prepareStatement("DELETE FROM budget_entry WHERE accounting_year_id=?")) {
            delete.setLong(1, yearId);
            delete.executeUpdate();
        }
        try (var insert = sql.prepareStatement("INSERT INTO budget_entry VALUES(?,?,?,?,?)")) {
            for (Row row : changes) {
                insert.setLong(1, yearId);
                insert.setLong(2, accounts.get(row.account()));
                insert.setObject(3, row.start());
                insert.setObject(4, row.end());
                insert.setBigDecimal(5, row.amount());
                insert.executeUpdate();
            }
        }
        return rows();
    }
}
