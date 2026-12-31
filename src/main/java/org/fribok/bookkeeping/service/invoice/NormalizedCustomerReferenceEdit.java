package org.fribok.bookkeeping.service.invoice;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;

/** A narrow reference-text edit for an unprinted, unbooked selected-year document. */
public final class NormalizedCustomerReferenceEdit {
    public enum Kind { INVOICE, CREDIT }
    public record Values(String ourContact, String customerContact, String customerOrder, String invoiceText) {}
    public record State(int company, int year, LocalDate yearFrom, LocalDate yearTo, Kind kind, long id,
                        Integer number, LocalDate date, String customerNumber, String customerName,
                        Integer creditedInvoice, Values references) {}
    public static final class Plan {
        private final State before;
        private final Values after;
        private Plan(State before, Values after) { this.before = before; this.after = after; }
        public State before() { return before; }
        public Values after() { return after; }
    }
    private final Connection connection;
    public NormalizedCustomerReferenceEdit(Connection connection) {
        this.connection = Objects.requireNonNull(connection);
    }
    private static String table(Kind kind) {
        return Objects.requireNonNull(kind) == Kind.INVOICE ? "customer_invoice" : "customer_credit_invoice";
    }
    /** Read current values; printed or booked documents and missing dates fail closed. */
    public State load(int company, int year, Kind kind, long id) throws SQLException {
        String credited = kind == Kind.CREDIT ? "d.crediting_invoice_number" : "CAST(NULL AS INTEGER)";
        String query = "SELECT d.number,d.invoice_date," + credited + ",d.our_contact_person,"
                + "d.customer_contact_person,d.customer_order_number,d.invoice_text,d.printed,d.entered,"
                + "y.starts_on,y.ends_on,d.customer_number,d.customer_name FROM " + table(kind) + " d JOIN company c ON c.id=d.company_id "
                + "JOIN accounting_year y ON y.company_id=c.id AND y.legacy_id=? "
                + "WHERE c.legacy_id=? AND d.id=?";
        try (var q = connection.prepareStatement(query)) {
            q.setInt(1, year); q.setInt(2, company); q.setLong(3, id);
            try (var rows = q.executeQuery()) {
                if (!rows.next()) throw new SQLException("Missing or foreign invoice or accounting year");
                LocalDate date = rows.getObject(2, LocalDate.class);
                LocalDate first = rows.getObject(10, LocalDate.class);
                LocalDate last = rows.getObject(11, LocalDate.class);
                if (rows.getBoolean(8) || rows.getBoolean(9) || date == null || first == null || last == null
                        || date.isBefore(first) || date.isAfter(last)) {
                    throw new IllegalArgumentException("Only unprinted, unbooked documents dated in the selected year may be edited");
                }
                return new State(company, year, first, last, kind, id, rows.getObject(1, Integer.class), date,
                        rows.getString(12), rows.getString(13), rows.getObject(3, Integer.class),
                        new Values(rows.getString(4), rows.getString(5), rows.getString(6), rows.getString(7)));
            }
        }
    }
    /** Preview compares the reviewed source and validates values without writing. */
    public Plan preview(State expected, Values proposed) throws SQLException {
        Objects.requireNonNull(expected); validate(proposed);
        if (!expected.equals(load(expected.company(), expected.year(), expected.kind(), expected.id())))
            throw new IllegalArgumentException("Document references changed; reload before editing");
        return new Plan(expected, proposed);
    }
    /** Rechecks under a caller-owned serializable transaction, then writes only the four text fields. */
    public State save(Plan plan) throws SQLException {
        Objects.requireNonNull(plan);
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE)
            throw new SQLException("Reference edits require a serializable caller-owned transaction");
        var savepoint = connection.setSavepoint();
        try {
            var before = plan.before;
            if (!before.equals(load(before.company(), before.year(), before.kind(), before.id()))) {
                throw new IllegalArgumentException("Document references changed; reload before saving");
            }
            String update = "UPDATE " + table(before.kind()) + " SET our_contact_person=?,customer_contact_person=?,"
                    + "customer_order_number=?,invoice_text=? WHERE id=? AND company_id=(SELECT id FROM company "
                    + "WHERE legacy_id=?) AND NOT printed AND NOT entered";
            try (var q = connection.prepareStatement(update)) {
                q.setString(1, plan.after.ourContact()); q.setString(2, plan.after.customerContact());
                q.setString(3, plan.after.customerOrder()); q.setString(4, plan.after.invoiceText());
                q.setLong(5, before.id()); q.setInt(6, before.company());
                if (q.executeUpdate() != 1) throw new SQLException("Reference edit lost its selected document");
            }
            var saved = load(before.company(), before.year(), before.kind(), before.id());
            if (!saved.references().equals(plan.after)) {
                throw new SQLException("Stored references did not match the confirmed edit");
            }
            connection.releaseSavepoint(savepoint);
            return saved;
        } catch (SQLException | RuntimeException | Error failure) {
            try { connection.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private static void validate(Values values) {
        Objects.requireNonNull(values, "reference values");
        if (tooLong(values.ourContact(), 255) || tooLong(values.customerContact(), 255)
                || tooLong(values.customerOrder(), 1024) || tooLong(values.invoiceText(), 16384))
            throw new IllegalArgumentException("Reference text exceeds storage limits");
    }
    private static boolean tooLong(String value, int max) { return value != null && value.length() > max; }
}
