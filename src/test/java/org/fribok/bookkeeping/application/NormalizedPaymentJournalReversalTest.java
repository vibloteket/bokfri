package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedPaymentJournalReversalTest {
    @Test
    void incompleteAndUnlinkedJournalsAreNotReconstructedAfterReopen(@TempDir Path temp) throws Exception {
        var date = LocalDate.of(2026, 3, 10);
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("unlinked-payments");
        long incomingSource;
        long outgoingSource;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            var active = owner.select(71, 11);
            for (var direction : NormalizedPaymentJournalService.Direction.values()) {
                var draft = new NormalizedPaymentRegistrationService.Draft(
                        NormalizedPaymentRegistrationService.Direction.valueOf(direction.name()), date, "Settlement",
                        List.of(new NormalizedPaymentRegistrationService.Allocation(
                                direction == NormalizedPaymentJournalService.Direction.IN ? f.customer : f.supplier,
                                new BigDecimal("40.00"), null)));
                active.registerPayment(active.previewPayment(draft));
                active.registerPayment(active.previewPayment(draft));
                active.postPaymentJournal(active.previewPaymentJournal(direction, date, date));
            }
            incomingSource = active.paymentReversalSources(NormalizedPaymentJournalService.Direction.IN).getFirst().id();
            outgoingSource = active.paymentReversalSources(NormalizedPaymentJournalService.Direction.OUT).getFirst().id();
            try (var sql = f.anchor.createStatement()) {
                assertEquals(1, sql.executeUpdate("DELETE FROM inpayment_journal_link WHERE inpayment_id="
                        + "(SELECT MIN(inpayment_id) FROM inpayment_journal_link)"));
                assertEquals(2, sql.executeUpdate("DELETE FROM outpayment_journal_link"));
            }
            f.anchor.commit();
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var service = new org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal(db, clock, 71, 11);
            var in = NormalizedPaymentJournalService.Direction.IN;
            var out = NormalizedPaymentJournalService.Direction.OUT;
            assertEquals(incomingSource, service.sources(in).getFirst().id());
            assertTrue(service.sources(out).isEmpty());
            assertThrows(IllegalArgumentException.class,
                    () -> service.preview(in, incomingSource, date.plusDays(1), "Incomplete links"));
            assertThrows(IllegalArgumentException.class,
                    () -> service.preview(out, outgoingSource, date.plusDays(1), "No history link"));
            var expected = new BigDecimal("80");
            assertEquals(0, expected.compareTo(new NormalizedInvoiceStore(db).inpaymentSum(71, 1)));
            assertEquals(0, expected.compareTo(new NormalizedOutpaymentStore(db).outpaymentSum(71, 1)));
            try (var sql = db.createStatement(); var rows = sql.executeQuery("SELECT COUNT(*) FROM voucher")) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt(1));
            }
        }
    }

    @Test
    void counterJournalsRestoreBothBalancesAfterRestartAndLateFailureRollsBack(@TempDir Path temp) throws Exception {
        var date = LocalDate.of(2026, 3, 10);
        var correction = date.plusDays(1);
        var amount = new BigDecimal("40.00");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("payment-reversal");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            var active = owner.select(71, 11);
            for (var direction : NormalizedPaymentJournalService.Direction.values()) {
                boolean in = direction == NormalizedPaymentJournalService.Direction.IN;
                var draft = new NormalizedPaymentRegistrationService.Draft(
                        NormalizedPaymentRegistrationService.Direction.valueOf(direction.name()), date, "Settlement",
                        List.of(new NormalizedPaymentRegistrationService.Allocation(in ? f.customer : f.supplier, amount, null)));
                active.registerPayment(active.previewPayment(draft));
                active.registerPayment(active.previewPayment(draft));
                var selected = active;
                var posted = active.postPaymentJournal(active.previewPaymentJournal(direction, date, date));
                var source = active.paymentReversalSources(direction).getFirst();
                assertEquals(posted.voucherNumber(), source.voucher());
                assertThrows(IllegalArgumentException.class,
                        () -> selected.previewPaymentReversal(direction, source.id(), date.minusDays(1), "Wrong date"));
                if (in) {
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("UPDATE customer_invoice SET interest_invoiced=TRUE WHERE id=" + f.customer);
                    }
                    f.anchor.commit();
                    assertThrows(IllegalArgumentException.class,
                            () -> selected.previewPaymentReversal(direction, source.id(), correction, "Interest exists"));
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("UPDATE customer_invoice SET interest_invoiced=FALSE WHERE id=" + f.customer);
                    }
                    f.anchor.commit();
                }
                var original = f.snapshot();
                var review = active.previewPaymentReversal(direction, source.id(), correction, "Fel betalningsjournal");
                assertEquals(2, review.details().posting().payments().size());
                assertEquals(original, f.snapshot());
                var foreign = owner.select(72, 12);
                assertTrue(foreign.paymentReversalSources(direction).isEmpty());
                assertThrows(IllegalArgumentException.class, () -> foreign.confirmPaymentReversal(review));
                assertEquals(original, f.snapshot());
                var current = owner.select(71, 11);
                var currentReview = current.previewPaymentReversal(direction, source.id(), correction, "Fel betalningsjournal");
                if (in) {
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("ALTER TABLE voucher ADD CONSTRAINT refuse_link CHECK(corrected_by_voucher_id IS NULL)");
                    }
                    f.anchor.commit();
                    assertThrows(SQLException.class, () -> current.confirmPaymentReversal(currentReview));
                    assertEquals(original, f.snapshot());
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("ALTER TABLE voucher DROP CONSTRAINT refuse_link");
                    }
                    f.anchor.commit();
                }
                var confirmed = current.previewPaymentReversal(direction, source.id(), correction, "Fel betalningsjournal");
                assertEquals(posted.voucherNumber() + 1, current.confirmPaymentReversal(confirmed));
                assertThrows(IllegalArgumentException.class, () -> current.confirmPaymentReversal(confirmed));
                assertTrue(current.paymentReversalSources(direction).isEmpty());
                active = current;
                assertTrue(f.snapshot().get("VOUCHER_ROW").containsAll(original.get("VOUCHER_ROW")));
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            assertEquals(0, new NormalizedInvoiceStore(db).inpaymentSum(71, 1).signum());
            assertEquals(0, new NormalizedOutpaymentStore(db).outpaymentSum(71, 1).signum());
            try (var sql = db.createStatement(); var rows = sql.executeQuery("""
                    SELECT COUNT(*) FROM voucher original JOIN voucher correction
                    ON original.corrected_by_voucher_id=correction.id AND correction.corrects_voucher_id=original.id
                    """)) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt(1));
            }
            try (var sql = db.createStatement(); var rows = sql.executeQuery("""
                    SELECT account_id FROM voucher_row GROUP BY account_id
                    HAVING SUM(COALESCE(debit,0)-COALESCE(credit,0))<>0
                    """)) {
                assertFalse(rows.next());
            }
        }
    }
}
