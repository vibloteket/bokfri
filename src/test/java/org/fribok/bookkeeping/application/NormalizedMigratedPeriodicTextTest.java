package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedMigratedPeriodicTextTest {
    @Test
    void editsOnlyMatchingPendingTextAndPreservesIssuedDataAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("periodic-text");
        long id;
        String newText = "Text line 1\r\nText line 2 ";
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            id = NormalizedMigratedPeriodicShiftTest.seed(f, active);
            var series = active.periodicLifecycle().getFirst();
            var before = f.snapshot();
            var inspected = active.inspectMigratedPeriodicText(series);
            assertNull(inspected.before());
            assertEquals(List.of(1, 2), inspected.slots().stream().map(s -> s.ordinal()).toList());
            var plan = active.previewMigratedPeriodicText(inspected, newText);
            assertEquals(before, f.snapshot());
            active.confirmMigratedPeriodicText(plan);
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicText(plan));
            assertEquals(newText, f.value("SELECT template_invoice_text FROM periodic_invoice WHERE id=" + id));
            assertNull(f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=0"));
            assertEquals(newText, f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=1"));
            assertEquals(newText, f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=2"));
            var after = f.snapshot();
            after.put("PERIODIC_INVOICE", before.get("PERIODIC_INVOICE"));
            after.put("PERIODIC_INVOICE_INSTANCE", before.get("PERIODIC_INVOICE_INSTANCE"));
            assertEquals(before, after);
        }
        // Apply shutdown on both connection paths, either of which can reopen the database.
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var pending = active.previewPeriodicInvoice(id, 1, LocalDate.of(2026, 3, 1));
            assertEquals(newText, pending.snapshot().details().text());
            var created = active.generatePeriodicInvoice(pending);
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "");
                    var query = db.prepareStatement("SELECT invoice_text FROM customer_invoice WHERE id=?")) {
                query.setLong(1, created.id());
                try (var row = query.executeQuery()) { assertTrue(row.next()); assertEquals(newText, row.getString(1)); }
            }
        }
        assertFalse(Files.exists(temp.resolve("periodic-text.lck")), "Reopened periodic database must shut down");
    }

    @Test
    void refusesDivergentNullEmptyHistoryStaleSnapshotsAndForeignSelection() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = NormalizedMigratedPeriodicShiftTest.seed(f, active);
            var source = active.periodicLifecycle().getFirst();
            var inspected = active.inspectMigratedPeriodicText(source);
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicText(inspected, null));
            assertThrows(IllegalArgumentException.class, () -> active.previewMigratedPeriodicText(inspected, "x".repeat(16385)));
            var plan = active.previewMigratedPeriodicText(inspected, "New");
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance SET invoice_text='' WHERE periodic_invoice_id=" + id + " AND row_number=1");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.confirmMigratedPeriodicText(plan));
            assertEquals(before, f.snapshot());
            var changed = active.periodicLifecycle().getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.inspectMigratedPeriodicText(changed));
            assertEquals(before, f.snapshot());
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.inspectMigratedPeriodicText(changed));
            assertThrows(IllegalArgumentException.class, () -> other.previewMigratedPeriodicText(inspected, "Other"));
        }
    }

    @Test
    void nullEmptyAndTrailingSpacesRemainDistinctAcrossExplicitEdits() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = NormalizedMigratedPeriodicShiftTest.seed(f, active);
            for (String after : new String[]{"", " ", "  ", null}) {
                var inspected = active.inspectMigratedPeriodicText(active.periodicLifecycle().getFirst());
                var plan = active.previewMigratedPeriodicText(inspected, after);
                active.confirmMigratedPeriodicText(plan);
                assertEquals(after, f.value("SELECT template_invoice_text FROM periodic_invoice WHERE id=" + id));
                assertEquals(after, f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=1"));
                assertEquals(after, f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=2"));
            }
        }
    }

    @Test
    void printedOrAmbiguousPendingAndLateSecondRowFailureDoNotWrite() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            long id = NormalizedMigratedPeriodicShiftTest.seed(f, active);
            for (String change : List.of("printed=TRUE", "entered=TRUE")) {
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE periodic_invoice_instance SET " + change + " WHERE periodic_invoice_id=" + id + " AND row_number=1");
                }
                f.anchor.commit();
                var before = f.snapshot();
                var source = active.periodicLifecycle().getFirst();
                assertThrows(IllegalArgumentException.class, () -> active.inspectMigratedPeriodicText(source));
                assertEquals(before, f.snapshot());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE periodic_invoice_instance SET printed=FALSE,entered=FALSE WHERE periodic_invoice_id=" + id + " AND row_number=1");
                }
                f.anchor.commit();
            }
            var inspection = active.inspectMigratedPeriodicText(active.periodicLifecycle().getFirst());
            var plan = active.previewMigratedPeriodicText(inspection, "Bad");
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE periodic_invoice_instance ADD CONSTRAINT fail_second_text "
                        + "CHECK(row_number<>2 OR invoice_text<>'Bad')");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.confirmMigratedPeriodicText(plan));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
        }
    }
}
