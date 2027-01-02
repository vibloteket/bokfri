package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class NormalizedApplicationSupplierJournalTest {
    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 31);

    @Test
    void previewIsReadOnlyAndConfirmationIsBoundToOneLeaseAndOneUse() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seedPayable(fixture);
            var first = owner.select(71, 11);
            var before = fixture.snapshot();
            var original = first.previewSupplierJournal(false, FROM, TO);
            assertEquals(List.of(fixture.supplier), original.plan().documentIds());
            assertEquals(before, fixture.snapshot());
            var replacement = owner.select(71, 11);
            assertThrows(SQLException.class, () -> first.postSupplierJournal(original));
            assertThrows(SQLException.class, () -> replacement.postSupplierJournal(original));
            assertEquals(before, fixture.snapshot());
            var review = replacement.previewSupplierJournal(false, FROM, TO);
            var posted = replacement.postSupplierJournal(review);
            assertEquals(List.of(fixture.supplier), posted.documentIds());
            assertEquals(1, posted.voucherNumber());
            assertThrows(SQLException.class, () -> replacement.postSupplierJournal(review));
        }
    }

    @Test
    void unknownCommitBlocksOtherOwnerActions() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seedPayable(fixture);
            var selection = owner.select(71, 11);
            var review = selection.previewSupplierJournal(false, FROM, TO);
            var before = fixture.snapshot();
            fixture.failure.set("before");
            assertThrows(SQLException.class, () -> selection.postSupplierJournal(review));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, () -> owner.select(72, 12));
            assertThrows(SQLException.class, () -> selection.postSupplierJournal(review));
            assertEquals(before, fixture.snapshot());
        }
    }
    private static void seedPayable(NormalizedApplicationOwnerTest.Fixture fixture) throws SQLException {
        try (var insert = fixture.anchor.prepareStatement(
                "INSERT INTO supplier_invoice_default_account VALUES (?, 'SupplierDebt', 2440)")) {
            insert.setLong(1, fixture.supplier);
            insert.executeUpdate();
        }
        fixture.anchor.commit();
    }

}
