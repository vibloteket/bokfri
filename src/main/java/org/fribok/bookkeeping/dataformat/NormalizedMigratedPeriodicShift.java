package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Moves only dated, unissued migrated installment snapshots; never reconstructs a template. */
public final class NormalizedMigratedPeriodicShift {
    public record Slot(int ordinal, int installment, LocalDate before, LocalDate beforeDue,
                       LocalDate after, LocalDate afterDue) {}
    /** Frozen schedule review; months is zero for a uniform day shift. */
    public record Plan(NormalizedPeriodicLifecycle.Review source, int days, int months, List<Slot> slots) {
        public Plan { slots = List.copyOf(slots); }
    }
    private final Connection sql;
    private final int company, year;

    public NormalizedMigratedPeriodicShift(Connection sql, int company, int year) {
        this.sql = sql; this.company = company; this.year = year;
    }

    /** Read-only complete-graph review; every date change is explicit. */
    public Plan preview(NormalizedPeriodicLifecycle.Review source, int days) throws SQLException {
        if (days == 0 || days < -3650 || days > 3650)
            throw invalid("Ange 1–3650 dagar framåt eller bakåt.");
        return preview(source, days, 0);
    }

    /** Keeps the first pending date and redistributes existing pending snapshots at a monthly interval. */
    public Plan previewInterval(NormalizedPeriodicLifecycle.Review source, int months) throws SQLException {
        if (months < 1 || months > 120) throw invalid("Ange ett intervall på 1–120 månader.");
        return preview(source, 0, months);
    }

    private Plan preview(NormalizedPeriodicLifecycle.Review source, int days, int months) throws SQLException {
        requireTransaction();
        if (source == null || !new NormalizedPeriodicLifecycle(sql, company, year).list().contains(source)) {
            throw invalid("Serien har ändrats. Läs in den igen.");
        }
        if (source.managed() || source.closed()) {
            throw invalid("Välj en öppen migrerad serie.");
        }
        try (var query = sql.prepareStatement("""
                SELECT COUNT(*) FROM periodic_invoice_added_state s
                LEFT JOIN periodic_invoice_instance i ON i.periodic_invoice_id=s.periodic_invoice_id
                  AND i.invoice_number=s.invoice_number
                WHERE s.periodic_invoice_id=? AND i.periodic_invoice_id IS NULL
                """)) {
            query.setLong(1, source.id());
            try (var rows = query.executeQuery()) {
                rows.next();
                if (rows.getLong(1) != 0) throw invalid("Delfakturornas historik innehåller oklara extrarader.");
            }
        }
        var result = new ArrayList<Slot>();
        LocalDate anchor = null, previous = null;
        try (var query = sql.prepareStatement("""
                SELECT i.row_number,i.invoice_number,i.invoice_date,i.due_date,i.added,i.entered,i.printed,
                  s.added,
                  (SELECT COUNT(*) FROM periodic_invoice_instance d
                    WHERE d.periodic_invoice_id=i.periodic_invoice_id AND d.invoice_number=i.invoice_number),
                  (SELECT COUNT(*) FROM periodic_invoice_added_state a
                    WHERE a.periodic_invoice_id=i.periodic_invoice_id AND a.invoice_number=i.invoice_number),
                  (SELECT COUNT(*) FROM periodic_invoice_voucher v
                    WHERE v.periodic_invoice_id=i.periodic_invoice_id AND v.invoice_index=i.row_number)
                FROM periodic_invoice_instance i LEFT JOIN periodic_invoice_added_state s
                  ON s.periodic_invoice_id=i.periodic_invoice_id AND s.invoice_number=i.invoice_number
                WHERE i.periodic_invoice_id=? ORDER BY i.row_number
                """)) {
            query.setLong(1, source.id());
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var number = rows.getObject(2, Integer.class);
                    var date = rows.getObject(3, LocalDate.class);
                    var due = rows.getObject(4, LocalDate.class);
                    boolean added = rows.getBoolean(5);
                    var state = rows.getObject(8, Boolean.class);
                    if (number == null || date == null || state == null || state != added
                            || rows.getLong(9) != 1 || rows.getLong(10) != 1
                            || due != null && due.isBefore(date)) {
                        throw invalid("Delfakturornas historik är ofullständig eller tvetydig.");
                    }
                    if (added) continue;
                    if (rows.getBoolean(6) || rows.getBoolean(7) || rows.getLong(11) != 0
                            || source.lastIssuedSlot() != null && !date.isAfter(source.lastIssuedSlot())) {
                        throw invalid("En väntande delfaktura har historik eller ett osäkert schemadatum.");
                    }
                    try {
                        if (months != 0 && previous != null && !date.isAfter(previous))
                            throw invalid("Väntande datum måste ha entydig ordning.");
                        previous = date;
                        if (anchor == null) anchor = date;
                        var shifted = months == 0 ? date.plusDays(days) : anchor.plusMonths((long) result.size() * months);
                        var shiftedDue = due == null ? null : shifted.plusDays(java.time.temporal.ChronoUnit.DAYS.between(date, due));
                        if (shifted.getYear() < 1 || shifted.getYear() > 9999
                                || shiftedDue != null && (shiftedDue.getYear() < 1 || shiftedDue.getYear() > 9999)) {
                            throw invalid("De nya datumen ligger utanför lagringsintervallet.");
                        }
                        if (source.lastIssuedSlot() != null && !shifted.isAfter(source.lastIssuedSlot())) {
                            throw invalid("Nya schemadatum måste ligga efter senast utgivna delfakturan.");
                        }
                        result.add(new Slot(rows.getInt(1), number, date, due, shifted, shiftedDue));
                    } catch (DateTimeException | ArithmeticException overflow) {
                        throw invalid("De nya datumen ligger utanför lagringsintervallet.");
                    }
                }
            }
        }
        if (result.isEmpty()) throw invalid("Serien saknar entydiga väntande delfakturor.");
        if (months != 0 && result.stream().allMatch(slot -> slot.before().equals(slot.after())))
            throw invalid("Det finns inga väntande datum att ändra med detta intervall.");
        return new Plan(source, days, months, result);
    }

    /** Rechecks the whole approved graph and updates only the two pending date fields. */
    public void confirm(Plan expected) throws SQLException {
        Objects.requireNonNull(expected);
        var fresh = expected.months() == 0 ? preview(expected.source(), expected.days())
                : previewInterval(expected.source(), expected.months());
        if (!fresh.equals(expected)) throw invalid("Schemat har ändrats. Granska igen.");
        try (var update = sql.prepareStatement("""
                UPDATE periodic_invoice_instance SET invoice_date=?,due_date=?
                WHERE periodic_invoice_id=? AND row_number=? AND invoice_number=? AND NOT added
                  AND invoice_date=? AND (due_date=? OR (due_date IS NULL AND ? IS NULL))
                """)) {
            for (var slot : expected.slots()) {
                update.setObject(1, slot.after()); update.setObject(2, slot.afterDue());
                update.setLong(3, expected.source().id()); update.setInt(4, slot.ordinal());
                update.setInt(5, slot.installment()); update.setObject(6, slot.before());
                update.setObject(7, slot.beforeDue()); update.setObject(8, slot.beforeDue());
                if (update.executeUpdate() != 1) throw new SQLException("Installment changed during schedule update");
            }
        }
    }

    private void requireTransaction() throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Migrated schedule changes require a caller-owned serializable transaction");
        }
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
