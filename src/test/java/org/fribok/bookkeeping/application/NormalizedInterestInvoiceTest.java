package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerDocumentGuiSession;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.junit.jupiter.api.Test;

class NormalizedInterestInvoiceTest {
    private static final LocalDate PAYMENT_DATE = LocalDate.of(2026, 3, 10);

    @Test
    void draftAndSourceFlagCommitTogetherWithoutPostingOrStockChanges() throws Exception {
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, clock);
                var documents = new CustomerDocumentGuiSession(f::open, new Object(), 71, 11, clock)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET rounding_off=TRUE WHERE legacy_id=71");
                sql.executeUpdate("UPDATE customer_invoice SET due_date=DATE '2026-03-01', delay_interest=36.5 WHERE id=" + f.customer);
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,active,project_required,result_unit_required) "
                        + "SELECT id,8310,TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
                sql.executeUpdate("INSERT INTO company_default_account SELECT id,'InterestProfit',8310 FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            var active = owner.select(71, 11);
            var invoiceDate = PAYMENT_DATE.plusDays(1);
            var direction = NormalizedPaymentRegistrationService.Direction.IN;
            active.registerPayment(active.previewPayment(new NormalizedPaymentRegistrationService.Draft(direction,
                    PAYMENT_DATE, "Settlement", List.of(new NormalizedPaymentRegistrationService.Allocation(
                            f.customer, new BigDecimal("100"), null)))));
            assertThrows(IllegalArgumentException.class, () -> documents.previewInterest(f.customer, invoiceDate));
            active.postPaymentJournal(active.previewPaymentJournal(NormalizedPaymentJournalService.Direction.IN,
                    PAYMENT_DATE, PAYMENT_DATE));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE customer_invoice ADD CONSTRAINT refuse_interest_flag CHECK(NOT interest_invoiced)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            var review = documents.previewInterest(f.customer, invoiceDate);
            assertEquals(new BigDecimal("0.90"), review.details().interest());
            assertEquals(before, f.snapshot());
            assertThrows(SQLException.class, () -> documents.confirmInterest(review));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE customer_invoice DROP CONSTRAINT refuse_interest_flag");
            }
            f.anchor.commit();
            var confirmed = documents.previewInterest(f.customer, invoiceDate);
            assertEquals(2, documents.confirmInterest(confirmed));
            assertThrows(IllegalArgumentException.class, () -> documents.confirmInterest(confirmed));
            assertThrows(IllegalArgumentException.class, () -> documents.previewInterest(f.customer, invoiceDate));
            var store = new NormalizedInvoiceStore(f.anchor);
            assertTrue(store.findInvoiceMetadata(71, f.customer).orElseThrow().interestInvoiced());
            var draft = store.listInvoices(71).stream().map(NormalizedInvoiceStore.Stored::document)
                    .filter(i -> i.getNumber() == 2).findFirst().orElseThrow();
            assertFalse(draft.isEntered());
            assertFalse(draft.isPrinted());
            assertFalse(draft.isStockInfluencing());
            assertNull(draft.getStoredVoucher());
            assertEquals(8310, draft.getRows().getFirst().getAccountNr());
            assertEquals(0, new BigDecimal("0.90").compareTo(draft.getRows().getFirst().getUnitprice()));
            assertEquals(before.get("VOUCHER"), f.snapshot().get("VOUCHER"));
            assertEquals(before.get("VOUCHER_ROW"), f.snapshot().get("VOUCHER_ROW"));
        }
    }
}
