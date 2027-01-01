package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

class NormalizedMigratedPeriodicShiftTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 1);

    static long seed(NormalizedApplicationOwnerTest.Fixture f, NormalizedApplicationOwner.Selection active) throws Exception {
        NormalizedApplicationCustomerOrdersTest.seed(f);
        long id = active.savePeriodicSeries(null, new Draft("Original", "C1", DATE, 3, 1,
                List.of(new Line("Stored row", BigDecimal.ONE, BigDecimal.TEN, 3010, SSTaxCode.TAXRATE_0))));
        active.generatePeriodicInvoice(active.previewPeriodicInvoice(id, 0, DATE));
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("UPDATE periodic_invoice SET managed=FALSE WHERE id=" + id);
            sql.executeUpdate("UPDATE periodic_invoice_instance SET due_date=DATE '2026-03-15',"
                    + "customer_contact_person='Preserved' WHERE periodic_invoice_id=" + id + " AND row_number=1");
            sql.executeUpdate("UPDATE periodic_invoice_instance_row SET discount=5 WHERE periodic_invoice_id=" + id + " AND instance_row_number=1");
        }
        f.anchor.commit();
        return id;
    }

    @Test
    void movesOnlyExplicitPendingDatesAndPreservesIssuedAndNestedSnapshotsAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("migrated-shift");
        long id;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            id = seed(f, active);
            var series = active.periodicLifecycle().getFirst();
            assertFalse(series.value().managed());
            var oldPreview = active.previewPeriodicInvoice(id, 1, DATE.plusMonths(2));
            var before = f.snapshot();
            var shifted = active.previewMigratedPeriodicShift(series, 30);
            assertEquals(2, shifted.plan().slots().size());
            assertEquals(LocalDate.of(2026, 3, 31), shifted.plan().slots().getFirst().after());
            assertEquals(LocalDate.of(2026, 4, 14), shifted.plan().slots().getFirst().afterDue());
            assertEquals(before, f.snapshot());
            active.confirmMigratedPeriodicShift(shifted);
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicShift(shifted));
            assertThrows(SQLException.class, () -> active.generatePeriodicInvoice(oldPreview));
            assertEquals("2026-02-01", f.value("SELECT invoice_date FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=0"));
            var after = f.snapshot();
            after.put("PERIODIC_INVOICE_INSTANCE", before.get("PERIODIC_INVOICE_INSTANCE"));
            assertEquals(before, after);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var pending = active.pendingPeriodicInvoices(LocalDate.of(2026, 3, 31));
            assertEquals(1, pending.size());
            assertEquals(LocalDate.of(2026, 3, 31), pending.getFirst().scheduledDate());
            var newPreview = active.previewPeriodicInvoice(id, 1, LocalDate.of(2026, 3, 31));
            assertEquals("Preserved", newPreview.snapshot().details().customerContact());
            assertEquals(LocalDate.of(2026, 4, 14), newPreview.snapshot().details().dueDate());
            assertEquals(0, newPreview.snapshot().lines().getFirst().discount().compareTo(new BigDecimal("5")));
            active.generatePeriodicInvoice(newPreview);
            assertThrows(IllegalArgumentException.class, () -> active.generatePeriodicInvoice(newPreview));
        }
    }

    @Test
    void changesOnlyPendingIntervalAndPreservesIssuedAndTemplateAcrossRestart(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("pending-interval");
        long id;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            id = seed(f, active);
            var source = active.periodicLifecycle().getFirst();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicInterval(source, 1));
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicInterval(source, 121));
            var review = active.previewMigratedPeriodicInterval(source, 2);
            assertEquals(List.of(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 5, 1)),
                    review.plan().slots().stream().map(slot -> slot.after()).toList());
            assertEquals(before, f.snapshot());
            active.confirmMigratedPeriodicShift(review);
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicShift(review));
            assertEquals("2026-02-01", f.value("SELECT invoice_date FROM periodic_invoice_instance "
                    + "WHERE periodic_invoice_id=" + id + " AND row_number=0"));
            var after = f.snapshot();
            after.put("PERIODIC_INVOICE_INSTANCE", before.get("PERIODIC_INVOICE_INSTANCE"));
            assertEquals(before, after);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var may = LocalDate.of(2026, 5, 1);
            assertEquals(List.of(LocalDate.of(2026, 3, 1), may), active.pendingPeriodicInvoices(may).stream()
                    .map(pending -> pending.scheduledDate()).toList());
            assertEquals("Preserved", active.previewPeriodicInvoice(id, 1, may).snapshot().details().customerContact());
        }
    }

    @Test
    void advancesPendingDatesButCannotCrossAnIssuedInstallment() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = seed(f, active);
            var source = active.periodicLifecycle().getFirst();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicShift(source, -28));
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicShift(source, -3651));
            assertEquals(before, f.snapshot());
            var preview = active.previewMigratedPeriodicShift(source, -7);
            var slot = preview.plan().slots().getFirst();
            assertEquals(LocalDate.of(2026, 2, 22), slot.after());
            assertEquals(LocalDate.of(2026, 3, 8), slot.afterDue());
            active.confirmMigratedPeriodicShift(preview);
            assertEquals("2026-02-01", f.value("SELECT invoice_date FROM periodic_invoice_instance "
                    + "WHERE periodic_invoice_id=" + id + " AND row_number=0"));
            assertEquals(slot.after(), active.pendingPeriodicInvoices(slot.after()).getFirst().scheduledDate());
        }
    }

    @Test
    void ambiguousStateAndLateFailureNeverPartiallyMoveInstallments() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = seed(f, active);
            var source = active.periodicLifecycle().getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicShift(source, 0));
            var preview = active.previewMigratedPeriodicShift(source, 30);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE periodic_invoice_instance ADD CONSTRAINT fail_second_shift "
                        + "CHECK(row_number<>2 OR invoice_date<DATE '2026-04-20')");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.confirmMigratedPeriodicShift(preview));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE periodic_invoice_instance DROP CONSTRAINT fail_second_shift");
                sql.executeUpdate("INSERT INTO periodic_invoice_added_state(periodic_invoice_id,row_number,invoice_number,added) "
                        + "VALUES(" + id + ",999,999,FALSE)");
            }
            f.anchor.commit();
            var inconsistent = active.periodicLifecycle().getFirst();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicShift(inconsistent, 30));
            assertEquals(before, f.snapshot());
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.previewMigratedPeriodicShift(inconsistent, 30));
        }
    }
    @Test
    void changedSnapshotOrConcurrentGenerationRejectsTheReviewedShift() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = seed(f, active);
            var source = active.periodicLifecycle().getFirst();
            var stale = active.previewMigratedPeriodicShift(source, 30);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance_row SET discount=6 WHERE periodic_invoice_id="
                        + id + " AND instance_row_number=1");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicShift(stale));
            assertEquals(before, f.snapshot());
            var review = active.periodicLifecycle().getFirst();
            var concurrent = active.previewMigratedPeriodicShift(review, 30);
            var invoice = active.previewPeriodicInvoice(id, 1, LocalDate.of(2026, 3, 1));
            active.generatePeriodicInvoice(invoice);
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicShift(concurrent));
            assertEquals(before, f.snapshot());
        }
    }

}
