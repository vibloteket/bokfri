package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedPaymentBankFeeTest {
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);
    private static final BigDecimal AMOUNT = new BigDecimal("100");
    private static final BigDecimal FEE = new BigDecimal("2.50");

    static void prepare(NormalizedApplicationOwnerTest.Fixture f) throws Exception {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("UPDATE customer_invoice SET entered=TRUE WHERE id=" + f.customer);
            sql.executeUpdate("UPDATE supplier_invoice SET entered=TRUE WHERE id=" + f.supplier);
            sql.executeUpdate("INSERT INTO account(accounting_year_id,number,description,active,project_required,result_unit_required) "
                    + "SELECT id,6570,'Bank fee',TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
        }
        f.anchor.commit();
    }

    @Test
    void feesPreserveReceivableAndDebtWhileReclassifyingBankAcrossJournalAndReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("payment-fees");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            prepare(f);
            var active = owner.select(71, 11);
            for (var direction : NormalizedPaymentRegistrationService.Direction.values()) {
                long id = direction == NormalizedPaymentRegistrationService.Direction.IN ? f.customer : f.supplier;
                var draft = new NormalizedPaymentRegistrationService.Draft(direction, DATE, "Payment",
                        List.of(new NormalizedPaymentRegistrationService.Allocation(id, AMOUNT, null)));
                active.registerPayment(active.previewPayment(draft));
                var base = f.snapshot();
                var list = active.unbookedBankFees(direction);
                var entry = list.entries().getFirst();
                var preview = active.previewBankFee(list, entry, 6570, FEE);
                assertEquals(base, f.snapshot());
                active.confirmBankFee(preview);
                assertThrows(IllegalArgumentException.class, () -> active.confirmBankFee(preview));
                assertTrue(active.unbookedPayments(direction).payments().isEmpty());
                var feeList = active.unbookedBankFees(direction);
                assertEquals(0, feeList.entries().getFirst().fee().amount().compareTo(FEE));
                var removal = active.previewBankFee(feeList, feeList.entries().getFirst(), null, null);
                active.confirmBankFee(removal);
                assertEquals(base, f.snapshot());
                list = active.unbookedBankFees(direction);
                active.confirmBankFee(active.previewBankFee(list, list.entries().getFirst(), 6570, FEE));
                try (var sql = f.open()) {
                    var reserved = direction == NormalizedPaymentRegistrationService.Direction.IN
                            ? new NormalizedInvoiceStore(sql).inpaymentSum(71, 1)
                            : new NormalizedOutpaymentStore(sql).outpaymentSum(71, 1);
                    assertEquals(0, reserved.compareTo(AMOUNT));
                }
                var jd = NormalizedPaymentJournalService.Direction.valueOf(direction.name());
                var journal = active.previewPaymentJournal(jd, DATE, DATE);
                var rows = journal.journal().rows();
                int control = direction == NormalizedPaymentRegistrationService.Direction.IN ? 1510 : 2440;
                var controlRow = rows.stream().filter(r -> r.account() == control).findFirst().orElseThrow();
                assertEquals(0, (direction == NormalizedPaymentRegistrationService.Direction.IN
                        ? controlRow.credit() : controlRow.debit()).compareTo(AMOUNT));
                var bank = rows.stream().filter(r -> r.account() == 1930).findFirst().orElseThrow();
                assertEquals(0, (direction == NormalizedPaymentRegistrationService.Direction.IN
                        ? bank.debit().compareTo(new BigDecimal("97.50"))
                        : bank.credit().compareTo(new BigDecimal("102.50"))));
                var expense = rows.stream().filter(r -> r.account() == 6570).findFirst().orElseThrow();
                assertEquals(0, expense.debit().compareTo(FEE));
                if (direction == NormalizedPaymentRegistrationService.Direction.IN) {
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("ALTER TABLE voucher ADD CONSTRAINT fee_late_journal_failure CHECK(number<>1)");
                    }
                    f.anchor.commit();
                    var beforeFailure = f.snapshot();
                    var failingJournal = journal;
                    assertThrows(SQLException.class, () -> active.postPaymentJournal(failingJournal));
                    assertEquals(beforeFailure, f.snapshot());
                    assertTrue(active.isActive());
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("ALTER TABLE voucher DROP CONSTRAINT fee_late_journal_failure");
                    }
                    f.anchor.commit();
                    journal = active.previewPaymentJournal(jd, DATE, DATE);
                }
                active.postPaymentJournal(journal);
                assertTrue(active.unbookedBankFees(direction).entries().isEmpty());
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var in = new NormalizedInpaymentStore(db).getInpayments(71).getFirst();
            var out = new NormalizedOutpaymentStore(db).getOutpayments(71).getFirst();
            assertTrue(in.isEntered()); assertTrue(out.isEntered());
            assertEquals(2, in.getStoredDifference().getRows().size());
            assertEquals(2, out.getStoredDifference().getRows().size());
            assertEquals(0, new NormalizedInvoiceStore(db).inpaymentSum(71, 1).compareTo(AMOUNT));
            assertEquals(0, new NormalizedOutpaymentStore(db).outpaymentSum(71, 1).compareTo(AMOUNT));
            var accounting = new org.fribok.bookkeeping.dataformat.NormalizedAccountingStore(db, clock);
            accounting.setCurrentCompany(accounting.getCompanies().stream().filter(c -> c.getId() == 71).findFirst().orElseThrow());
            var vouchers = accounting.getVouchers(accounting.getYears().getFirst());
            assertEquals(2, vouchers.size());
            var incoming = vouchers.stream().filter(v -> v.getNumber() == 1).findFirst().orElseThrow();
            var outgoing = vouchers.stream().filter(v -> v.getNumber() == 2).findFirst().orElseThrow();
            assertEquals(0, incoming.getRows().stream().filter(r -> r.getAccountNr() == 1510).findFirst().orElseThrow()
                    .getCredit().compareTo(AMOUNT));
            assertEquals(0, incoming.getRows().stream().filter(r -> r.getAccountNr() == 1930).findFirst().orElseThrow()
                    .getDebet().compareTo(new BigDecimal("97.50")));
            assertEquals(0, outgoing.getRows().stream().filter(r -> r.getAccountNr() == 2440).findFirst().orElseThrow()
                    .getDebet().compareTo(AMOUNT));
            assertEquals(0, outgoing.getRows().stream().filter(r -> r.getAccountNr() == 1930).findFirst().orElseThrow()
                    .getCredit().compareTo(new BigDecimal("102.50")));
        }
    }

    @Test
    void staleOrUnsafeFeesAndLateInsertionFailuresNeverChangePayment() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            prepare(f);
            var active = owner.select(71, 11);
            var direction = NormalizedPaymentRegistrationService.Direction.IN;
            var draft = new NormalizedPaymentRegistrationService.Draft(direction, DATE, "Payment",
                    List.of(new NormalizedPaymentRegistrationService.Allocation(f.customer, AMOUNT, null)));
            active.registerPayment(active.previewPayment(draft));
            var list = active.unbookedBankFees(direction);
            var entry = list.entries().getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.previewBankFee(list, entry, 1510, FEE));
            assertThrows(IllegalArgumentException.class, () -> active.previewBankFee(list, entry, 6570, AMOUNT));
            assertThrows(IllegalArgumentException.class, () -> active.previewBankFee(list, entry, 6570, new BigDecimal("0.001")));
            var review = active.previewBankFee(list, entry, 6570, FEE);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE inpayment_voucher_row ADD CONSTRAINT fee_late_failure CHECK(row_number<>1)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.confirmBankFee(review));
            assertEquals(before, f.snapshot());
            assertTrue(active.isActive());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE inpayment_voucher_row DROP CONSTRAINT fee_late_failure");
                sql.executeUpdate("UPDATE inpayment SET text='Changed' WHERE id=" + entry.payment().id());
            }
            f.anchor.commit();
            var changed = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewBankFee(list, entry, 6570, FEE));
            assertEquals(changed, f.snapshot());
        }
    }
    @Test
    void foreignReviewAndUnknownHistoricalDifferencesAreNotModified() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            prepare(f);
            var active = owner.select(71, 11);
            var direction = NormalizedPaymentRegistrationService.Direction.IN;
            var draft = new NormalizedPaymentRegistrationService.Draft(direction, DATE, "Payment",
                    List.of(new NormalizedPaymentRegistrationService.Allocation(f.customer, AMOUNT, null)));
            active.registerPayment(active.previewPayment(draft));
            var review = active.unbookedBankFees(direction);
            var entry = review.entries().getFirst();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO inpayment_voucher(inpayment_id,voucher_kind,number,voucher_date,description) "
                        + "VALUES(" + entry.payment().id() + ",'difference',0,DATE '2026-03-01','Legacy')");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertTrue(active.unbookedBankFees(direction).entries().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> active.previewBankFee(review, entry, 6570, FEE));
            assertEquals(before, f.snapshot());
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.previewBankFee(review, entry, 6570, FEE));
            assertEquals(before, f.snapshot());
        }
    }

}
