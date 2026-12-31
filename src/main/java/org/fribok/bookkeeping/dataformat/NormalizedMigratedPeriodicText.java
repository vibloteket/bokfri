package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Edits only matching invoice text in one migrated template and its unissued snapshots. */
public final class NormalizedMigratedPeriodicText {
    /** Frozen full-graph review; slots are the existing unissued snapshots, not new invoices. */
    public record Inspection(NormalizedPeriodicLifecycle.Review source, String before,
            List<NormalizedMigratedPeriodicShift.Slot> slots) {
        public Inspection { slots = List.copyOf(slots); }
    }
    public record Plan(Inspection inspection, String after) {}
    private final Connection sql;
    private final int company, year;
    public NormalizedMigratedPeriodicText(Connection sql, int company, int year) {
        this.sql = Objects.requireNonNull(sql); this.company = company; this.year = year;
    }

    /** Read-only exact review. Divergent pending text, missing template or uncertain history blocks. */
    public Inspection inspect(NormalizedPeriodicLifecycle.Review source) throws SQLException {
        // Reuse the conservative migrated-slot validator: it checks unique added-state mappings,
        // missing dates, printed/booked/voucher snapshots and issued-versus-pending ordering.
        var eligible = new NormalizedMigratedPeriodicShift(sql, company, year).preview(source, 1);
        String before;
        try (var query = sql.prepareStatement("""
                SELECT p.template_invoice_text FROM periodic_invoice p
                JOIN company c ON c.id=p.company_id
                JOIN periodic_invoice_snapshot s ON s.periodic_invoice_id=p.id AND s.invoice_index=-1 AND s.present
                WHERE p.id=? AND c.legacy_id=? AND NOT p.managed AND NOT p.closed
                """)) {
            query.setLong(1, source.id()); query.setInt(2, company);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw invalid("En fullständig migrerad mall saknas.");
                before = rows.getString(1);
            }
        }
        try (var query = sql.prepareStatement("""
                SELECT invoice_text FROM periodic_invoice_instance
                WHERE periodic_invoice_id=? AND row_number=? AND invoice_number=? AND NOT added
                """)) {
            for (var slot : eligible.slots()) {
                query.setLong(1, source.id()); query.setInt(2, slot.ordinal()); query.setInt(3, slot.installment());
                try (var rows = query.executeQuery()) {
                    if (!rows.next() || !Objects.equals(before, rows.getString(1)))
                        throw invalid("Väntande text skiljer sig från mallen. Ingen text ändrades.");
                }
            }
        }
        return new Inspection(source, before, eligible.slots());
    }

    /** Compare the reviewed graph and validate a replacement; NULL and empty remain distinct. */
    public Plan preview(Inspection expected, String after) throws SQLException {
        Objects.requireNonNull(expected, "reviewed template text");
        if (after != null && after.length() > 16384) throw invalid("Texten är för lång.");
        if (Objects.equals(expected.before(), after)) throw invalid("Texten är oförändrad.");
        if (!expected.equals(inspect(expected.source()))) throw invalid("Serien har ändrats. Granska igen.");
        return new Plan(expected, after);
    }

    /** Rechecks the exact graph and changes only the template and reviewed pending text fields. */
    public void confirm(Plan expected) throws SQLException {
        Objects.requireNonNull(expected, "confirmed text plan");
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Migrated template text requires a caller-owned serializable transaction");
        }
        var savepoint = sql.setSavepoint();
        try {
            if (!expected.equals(preview(expected.inspection(), expected.after())))
                throw invalid("Serien har ändrats. Granska igen.");
            var inspected = expected.inspection();
            try (var update = sql.prepareStatement("""
                    UPDATE periodic_invoice SET template_invoice_text=?
                    WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?) AND NOT managed AND NOT closed
                      AND template_invoice_text IS NOT DISTINCT FROM CAST(? AS VARCHAR(16384))
                      AND CHAR_LENGTH(template_invoice_text) IS NOT DISTINCT FROM CHAR_LENGTH(CAST(? AS VARCHAR(16384)))
                    """)) {
                update.setString(1, expected.after()); update.setLong(2, inspected.source().id());
                update.setInt(3, company); update.setString(4, inspected.before()); update.setString(5, inspected.before());
                if (update.executeUpdate() != 1) throw new SQLException("Mallen har ändrats.");
            }
            try (var update = sql.prepareStatement("""
                    UPDATE periodic_invoice_instance SET invoice_text=?
                    WHERE periodic_invoice_id=? AND row_number=? AND invoice_number=? AND NOT added AND NOT entered AND NOT printed
                      AND invoice_text IS NOT DISTINCT FROM CAST(? AS VARCHAR(16384))
                      AND CHAR_LENGTH(invoice_text) IS NOT DISTINCT FROM CHAR_LENGTH(CAST(? AS VARCHAR(16384)))
                    """)) {
                for (var slot : inspected.slots()) {
                    update.setString(1, expected.after()); update.setLong(2, inspected.source().id());
                    update.setInt(3, slot.ordinal()); update.setInt(4, slot.installment());
                    update.setString(5, inspected.before()); update.setString(6, inspected.before());
                    if (update.executeUpdate() != 1) throw new SQLException("En väntande delfaktura har ändrats.");
                }
            }
            sql.releaseSavepoint(savepoint);
        } catch (SQLException | RuntimeException | Error failure) {
            try { sql.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
