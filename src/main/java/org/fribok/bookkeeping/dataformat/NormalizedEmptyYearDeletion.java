package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Narrow deletion of a reviewed, unused latest fiscal year; no document graph is deleted. */
public final class NormalizedEmptyYearDeletion {
    private static final Set<String> RETAINED_COMPANY_TABLES = Set.of(
            "ACCOUNTING_YEAR", "COMPANY_ADDRESS", "COMPANY_STANDARD_TEXT", "COMPANY_DEFAULT_ACCOUNT",
            "COMPANY_AUTO_INCREMENT", "PROJECT", "RESULT_UNIT", "CUSTOMER", "CUSTOMER_ADDRESS",
            "SUPPLIER", "SUPPLIER_ADDRESS", "PRODUCT", "PRODUCT_DESCRIPTION", "PRODUCT_DEFAULT_ACCOUNT",
            "PRODUCT_COMPONENT", "VOUCHER_TEMPLATE", "VOUCHER_TEMPLATE_ROW", "AUTO_DISTRIBUTION", "AUTO_DISTRIBUTION_ROW");
    public record Plan(long companyRow, long yearRow, String planName, int accountCount, List<List<String>> snapshot) {
        public Plan {
            var copy = new ArrayList<List<String>>();
            for (var row : snapshot) copy.add(Collections.unmodifiableList(new ArrayList<>(row)));
            snapshot = List.copyOf(copy);
        }
    }
    private final Connection sql;
    private final int company, year;
    private final LocalDate from, to;

    public NormalizedEmptyYearDeletion(Connection sql, int company, int year, LocalDate from, LocalDate to) {
        this.sql = sql; this.company = company; this.year = year; this.from = from; this.to = to;
    }

    /** Read-only check and exact snapshot. Even documents from other years block conservatively. */
    public Plan preview() throws SQLException {
        transaction();
        if (from == null || to == null || to.isBefore(from)) throw invalid("Årets datum är ofullständiga.");
        long companyRow, yearRow;
        try (var query = sql.prepareStatement("""
                SELECT c.id,y.id,y.starts_on,y.ends_on FROM accounting_year y JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND y.legacy_id=?
                """)) {
            query.setInt(1, company); query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !from.equals(rows.getObject(3, LocalDate.class))
                        || !to.equals(rows.getObject(4, LocalDate.class))) throw invalid("Året har ändrats. Välj det igen.");
                companyRow = rows.getLong(1); yearRow = rows.getLong(2);
            }
        }
        try (var query = sql.prepareStatement("SELECT starts_on,ends_on FROM accounting_year WHERE company_id=? AND id<>?")) {
            query.setLong(1, companyRow); query.setLong(2, yearRow);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var first = rows.getObject(1, LocalDate.class);
                    var last = rows.getObject(2, LocalDate.class);
                    if (first == null || last == null || !last.isBefore(from)) throw invalid("Endast det senaste entydiga året kan tas bort.");
                }
            }
        }
        for (String table : List.of("VOUCHER", "OPENING_BALANCE", "BUDGET_ENTRY", "VAT_HISTORY_EVIDENCE")) {
            try (var query = sql.prepareStatement("SELECT 1 FROM " + table + " WHERE accounting_year_id=? FETCH FIRST 1 ROWS ONLY")) {
                query.setLong(1, yearRow);
                try (var rows = query.executeQuery()) {
                    if (rows.next()) throw invalid("Året innehåller bokföring, balans, budget eller momsevidens.");
                }
            }
        }
        // Number- and date-based document snapshots are not reliably year-scoped. Refuse when any
        // non-register company-owned data exists, including future schema additions with COMPANY_ID.
        try (var columns = sql.getMetaData().getColumns(null, "PUBLIC", "%", "COMPANY_ID")) {
            while (columns.next()) {
                String table = columns.getString("TABLE_NAME");
                if (!table.matches("[A-Z][A-Z0-9_]*")) throw new SQLException("Unexpected table name");
                if (RETAINED_COMPANY_TABLES.contains(table)) continue;
                try (var query = sql.prepareStatement("SELECT 1 FROM PUBLIC.\"" + table + "\" WHERE company_id=? FETCH FIRST 1 ROWS ONLY")) {
                    query.setLong(1, companyRow);
                    try (var rows = query.executeQuery()) {
                        if (rows.next()) throw invalid("Företaget har dokument eller annan historik; året kan inte tas bort här.");
                    }
                }
            }
        }
        String planName;
        try (var query = sql.prepareStatement("SELECT name FROM account_plan WHERE accounting_year_id=?")) {
            query.setLong(1, yearRow);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw invalid("Årets kontoplan saknas.");
                planName = rows.getString(1);
                if (rows.next()) throw invalid("Årets kontoplan är tvetydig.");
            }
        }
        int count;
        try (var query = sql.prepareStatement("SELECT COUNT(*) FROM account WHERE accounting_year_id=?")) {
            query.setLong(1, yearRow);
            try (var rows = query.executeQuery()) { rows.next(); count = rows.getInt(1); }
        }
        var snapshot = new ArrayList<List<String>>();
        for (String queryText : List.of("SELECT * FROM accounting_year WHERE id=?", "SELECT * FROM account_plan WHERE accounting_year_id=?",
                "SELECT * FROM account WHERE accounting_year_id=? ORDER BY number,id")) {
            try (var query = sql.prepareStatement(queryText)) {
                query.setLong(1, yearRow);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        var values = new ArrayList<String>(); values.add(queryText);
                        for (int i = 1; i <= rows.getMetaData().getColumnCount(); i++) values.add(rows.getString(i));
                        snapshot.add(values);
                    }
                }
            }
        }
        return new Plan(companyRow, yearRow, planName, count, snapshot);
    }

    /** Rechecks the exact snapshot and removes only year-owned accounts, plan and header. */
    public void confirm(Plan expected) throws SQLException {
        Objects.requireNonNull(expected);
        NormalizedPostingPeriods.requireOpen(sql, expected.yearRow(), from);
        if (!expected.equals(preview())) throw invalid("Året eller dess kontoplan har ändrats. Granska igen.");
        try (var delete = sql.prepareStatement("DELETE FROM account WHERE accounting_year_id=?")) {
            delete.setLong(1, expected.yearRow());
            if (delete.executeUpdate() != expected.accountCount()) throw new SQLException("Account count changed");
        }
        try (var delete = sql.prepareStatement("DELETE FROM account_plan WHERE accounting_year_id=?")) {
            delete.setLong(1, expected.yearRow());
            if (delete.executeUpdate() != 1) throw new SQLException("Account plan changed");
        }
        try (var delete = sql.prepareStatement("DELETE FROM accounting_year WHERE id=? AND company_id=?")) {
            delete.setLong(1, expected.yearRow()); delete.setLong(2, expected.companyRow());
            if (delete.executeUpdate() != 1) throw new SQLException("Year changed");
        }
    }
    private void transaction() throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Year deletion requires a caller-owned serializable transaction");
        }
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
