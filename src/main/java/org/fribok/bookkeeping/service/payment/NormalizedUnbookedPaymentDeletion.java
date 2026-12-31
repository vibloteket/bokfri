package org.fribok.bookkeeping.service.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction;

/** Removes only an exactly reviewed unbooked payment without a voucher snapshot. */
public final class NormalizedUnbookedPaymentDeletion {
    public record Row(Integer invoice, BigDecimal amount, String currency, BigDecimal invoiceRate, BigDecimal paymentRate) {}
    public record Account(String type, Integer number) {}
    public record Payment(long id, int number, LocalDate date, String text, List<Row> rows, List<Account> accounts) {
        public Payment { rows = List.copyOf(rows); accounts = List.copyOf(accounts); }
    }

    private final Connection sql;
    private final int company;
    private final String table;
    private final String fk;

    public NormalizedUnbookedPaymentDeletion(Connection sql, int company, Direction direction) {
        this.sql = sql;
        this.company = company;
        table = switch (direction) { case IN -> "inpayment"; case OUT -> "outpayment"; };
        fk = table + "_id";
    }

    public List<Payment> list(LocalDate from, LocalDate to) throws SQLException {
        return list(from, to, false);
    }

    /** For guarded difference maintenance only; arbitrary legacy differences still need separate validation. */
    List<Payment> listIncludingDifferences(LocalDate from, LocalDate to) throws SQLException {
        return list(from, to, true);
    }

    private List<Payment> list(LocalDate from, LocalDate to, boolean includeDifferences) throws SQLException {
        var result = new ArrayList<Payment>();
        try (var query = sql.prepareStatement("SELECT p.id,p.number,p.payment_date,p.text FROM " + table
                + " p JOIN company c ON p.company_id=c.id WHERE c.legacy_id=? AND p.payment_date BETWEEN ? AND ?"
                + " AND p.number IS NOT NULL AND NOT p.entered AND NOT EXISTS (SELECT 1 FROM " + table
                + "_voucher v WHERE v." + fk + "=p.id" + (includeDifferences ? " AND v.voucher_kind='main'" : "")
                + ") ORDER BY p.number,p.id")) {
            query.setInt(1, company);
            query.setObject(2, from);
            query.setObject(3, to);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    long id = rows.getLong(1);
                    result.add(new Payment(id, rows.getInt(2), rows.getObject(3, LocalDate.class),
                            rows.getString(4), lines(id), accounts(id)));
                }
            }
        }
        return List.copyOf(result);
    }

    private List<Row> lines(long id) throws SQLException {
        var result = new ArrayList<Row>();
        try (var query = sql.prepareStatement("SELECT invoice_number,value,invoice_currency_code,"
                + "invoice_currency_rate,currency_rate FROM " + table + "_row WHERE " + fk + "=? ORDER BY row_number")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Row(rows.getObject(1, Integer.class), rows.getBigDecimal(2),
                        rows.getString(3), rows.getBigDecimal(4), rows.getBigDecimal(5)));
            }
        }
        return result;
    }

    private List<Account> accounts(long id) throws SQLException {
        var result = new ArrayList<Account>();
        try (var query = sql.prepareStatement("SELECT account_type,account_number FROM " + table
                + "_default_account WHERE " + fk + "=? ORDER BY account_type")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Account(rows.getString(1), rows.getObject(2, Integer.class)));
            }
        }
        return result;
    }

    /** Keeps the number reserved and releases all invoice allocations atomically. */
    public void delete(LocalDate from, LocalDate to, Payment expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Deletion requires a caller-owned serializable transaction");
        }
        if (!list(from, to).contains(expected)) {
            throw new IllegalArgumentException("Betalningen är ändrad eller bokförd. Läs in listan igen.");
        }
        try (var counter = sql.prepareStatement("""
                MERGE INTO company_auto_increment a
                USING (SELECT id, CAST(? AS INTEGER) AS n FROM company WHERE legacy_id=?) c
                ON (a.company_id=c.id AND a.counter_name=CAST(? AS VARCHAR(255)))
                WHEN MATCHED THEN UPDATE SET a.counter_value=CASE WHEN a.counter_value<c.n THEN c.n ELSE a.counter_value END
                WHEN NOT MATCHED THEN INSERT (company_id,counter_name,counter_value) VALUES(c.id,?,c.n)
                """)) {
            counter.setInt(1, expected.number());
            counter.setInt(2, company);
            counter.setString(3, table);
            counter.setString(4, table);
            counter.executeUpdate();
        }
        for (String child : List.of("row", "default_account")) {
            try (var delete = sql.prepareStatement("DELETE FROM " + table + "_" + child + " WHERE " + fk + "=?")) {
                delete.setLong(1, expected.id());
                delete.executeUpdate();
            }
        }
        try (var delete = sql.prepareStatement("DELETE FROM " + table + " WHERE id=? AND NOT entered"
                + " AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            delete.setLong(1, expected.id());
            delete.setInt(2, company);
            if (delete.executeUpdate() != 1) throw new SQLException("Payment changed before deletion");
        }
    }
}
