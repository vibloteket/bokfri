package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class NormalizedApplicationCustomerJournalTest {
    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 31);

    @Test
    void previewIsReadOnlyAndConfirmationIsBoundToOneLeaseAndOneUse() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seedReceivable(fixture);
            var first = owner.select(71, 11);
            var before = fixture.snapshot();
            var original = first.previewCustomerJournal(false, FROM, TO);
            assertEquals(List.of(fixture.customer), original.plan().documentIds());
            assertEquals(before, fixture.snapshot());
            var replacement = owner.select(71, 11);
            assertThrows(SQLException.class, () -> first.postCustomerJournal(original));
            assertThrows(SQLException.class, () -> replacement.postCustomerJournal(original));
            assertEquals(before, fixture.snapshot());
            var review = replacement.previewCustomerJournal(false, FROM, TO);
            var posted = replacement.postCustomerJournal(review);
            assertEquals(List.of(fixture.customer), posted.documentIds());
            assertEquals(1, posted.voucherNumber());
            assertThrows(SQLException.class, () -> replacement.postCustomerJournal(review));
        }
    }

    @Test
    void unknownCommitBlocksOtherOwnerActions() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seedReceivable(fixture);
            var selection = owner.select(71, 11);
            var review = selection.previewCustomerJournal(false, FROM, TO);
            var before = fixture.snapshot();
            fixture.failure.set("before");
            assertThrows(SQLException.class, () -> selection.postCustomerJournal(review));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, () -> owner.select(72, 12));
            assertThrows(SQLException.class, () -> selection.postCustomerJournal(review));
            assertEquals(before, fixture.snapshot());
        }
    }
    private static void seedReceivable(NormalizedApplicationOwnerTest.Fixture fixture) throws SQLException {
        try (var insert = fixture.anchor.prepareStatement(
                "INSERT INTO customer_invoice_default_account VALUES (?, 'CustomerClaim', 1510)")) {
            insert.setLong(1, fixture.customer);
            insert.executeUpdate();
        }
        fixture.anchor.commit();
    }

}
