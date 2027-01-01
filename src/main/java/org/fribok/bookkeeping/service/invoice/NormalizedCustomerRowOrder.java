package org.fribok.bookkeeping.service.invoice;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind;

/** Reorders existing rows on an unprinted, unbooked customer document without replacing their values. */
public final class NormalizedCustomerRowOrder {
    /** A stable stored row key and its displayed description. */
    public record Row(int key, String description) {
        @Override public String toString() { return key + " | " + java.util.Objects.toString(description, ""); }
    }

    /** Frozen company/year and document graph for an explicit reorder. */
    public record Review(int company, int year, Kind kind, long id, List<Row> rows, String fingerprint) {
        public Review { rows = List.copyOf(rows); }
    }

    private final Connection sql;

    /** Uses the caller's normalized connection. */
    public NormalizedCustomerRowOrder(Connection sql) { this.sql = sql; }

    /** Captures the exact original order and persisted graph without a write. */
    public Review load(int company, int year, Kind kind, long id) throws SQLException {
        new NormalizedCustomerReferenceEdit(sql).load(company, year, kind, id);
        var rows = new ArrayList<Row>();
        try (var query = sql.prepareStatement("SELECT row_number,description FROM " + table(kind)
                + " WHERE " + key(kind) + "=? ORDER BY row_number")) {
            query.setLong(1, id);
            try (var result = query.executeQuery()) {
                while (result.next()) rows.add(new Row(result.getInt(1), result.getString(2)));
            }
        }
        var fingerprint = new CanonicalFingerprintWriter();
        CustomerDocumentFingerprint.write(fingerprint, sql, kind == Kind.CREDIT, id);
        return new Review(company, year, kind, id, rows, fingerprint.finish());
    }

    /** Applies a complete permutation under a caller-owned serializable transaction. */
    public void save(Review review, List<Integer> order) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE)
            throw new SQLException("Row ordering requires a serializable transaction");
        var current = load(review.company(), review.year(), review.kind(), review.id());
        if (!review.equals(current)) throw new IllegalArgumentException("Dokumentet har ändrats. Läs in det igen.");
        var keys = current.rows().stream().map(Row::key).toList();
        if (keys.size() != order.size() || !new HashSet<>(keys).equals(new HashSet<>(order)))
            throw new IllegalArgumentException("Alla befintliga rader måste väljas exakt en gång.");
        if (keys.equals(order)) return;
        if (keys.getFirst() < 0) throw new IllegalArgumentException("Historiska negativa radnummer kan inte sorteras om.");
        var point = sql.setSavepoint();
        try (var update = sql.prepareStatement("UPDATE " + table(review.kind()) + " SET row_number=? WHERE "
                + key(review.kind()) + "=? AND row_number=?")) {
            // Negative keys cannot collide with the reviewed nonnegative keys. Preserve the final key set.
            for (int i = 0; i < order.size(); i++) move(update, review.id(), order.get(i), -1 - i);
            for (int i = 0; i < keys.size(); i++) move(update, review.id(), -1 - i, keys.get(i));
            sql.releaseSavepoint(point);
        } catch (SQLException | RuntimeException | Error failure) {
            try { sql.rollback(point); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private static void move(java.sql.PreparedStatement update, long id, int from, int to) throws SQLException {
        update.setInt(1, to); update.setLong(2, id); update.setInt(3, from);
        if (update.executeUpdate() != 1) throw new SQLException("Document row changed during reorder");
    }

    private static String key(Kind kind) { return kind == Kind.CREDIT ? "credit_invoice_id" : "invoice_id"; }
    private static String table(Kind kind) { return kind == Kind.CREDIT ? "customer_credit_invoice_row" : "customer_invoice_row"; }
}
