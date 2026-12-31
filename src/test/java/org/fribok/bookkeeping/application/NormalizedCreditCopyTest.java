package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;

class NormalizedCreditCopyTest {
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    static long seed(NormalizedApplicationOwnerTest.Fixture f, String amount) throws Exception {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("UPDATE customer_invoice SET entered=TRUE,customer_number='C1' WHERE id=" + f.customer);
        }
        var store = new NormalizedInvoiceStore(f.anchor);
        var original = store.findInvoice(71, f.customer).orElseThrow().document();
        var credit = SSCreditInvoice.forPersistence();
        credit.copyFrom(original);
        credit.setCreditingNr(1);
        credit.setNumber(1);
        credit.setLocalDate(LocalDate.of(2026, 2, 15));
        credit.setLocalDueDate(LocalDate.of(2026, 2, 20));
        credit.setEntered(true);
        credit.setPrinted(true);
        credit.setStockInfluencing(true);
        credit.setOrderNumbers("50");
        credit.setYourOrderNumber("Reference");
        credit.setOCRNumber("123");
        credit.setVoucher(new SSVoucher(5, LocalDate.of(2026, 2, 15)));
        credit.getRows().getFirst().setUnitprice(new BigDecimal(amount));
        var extra = new SSSaleRow();
        extra.setDescription("Zero row");
        extra.setQuantity(BigDecimal.ONE);
        extra.setUnitprice(BigDecimal.ZERO);
        extra.setAccountNr(3010);
        credit.getRows().add(extra);
        long id = store.addCreditInvoice(71, credit);
        f.anchor.commit();
        return id;
    }

    @Test
    void copyRetainsOriginalReferenceButNeverOriginalStockOrJournalState(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("credit-copy");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        int number;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            long source = seed(f, "20");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var review = active.customers().previewCreditCopy(source, DATE);
            assertEquals(1, review.invoiceNumber());
            assertEquals(0, review.amount().compareTo(new BigDecimal("20")));
            assertEquals(0, review.balance().compareTo(new BigDecimal("80")));
            assertEquals(before, f.snapshot());
            number = active.customers().confirmCreditCopy(review);
            assertThrows(IllegalArgumentException.class, () -> active.customers().confirmCreditCopy(review));
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer_credit_invoice WHERE number=" + number
                    + " AND crediting_invoice_number=1 AND invoice_date=DATE '2026-03-01' AND NOT entered AND NOT printed"
                    + " AND NOT stock_influencing AND order_numbers IS NULL AND customer_order_number IS NULL AND ocr_number IS NULL"));
            assertEquals("0", f.value("SELECT COUNT(*) FROM customer_credit_invoice_voucher WHERE credit_invoice_id="
                    + "(SELECT id FROM customer_credit_invoice WHERE number=" + number + ")"));
            var after = f.snapshot();
            after.keySet().removeIf(t -> t.equals("CUSTOMER_CREDIT_INVOICE") || t.startsWith("CUSTOMER_CREDIT_INVOICE_"));
            before.keySet().retainAll(after.keySet());
            assertEquals(before, after);
            var other = owner.select(72, 12).customers();
            assertThrows(IllegalArgumentException.class, () -> other.confirmCreditCopy(review));
        }
        try (var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var copies = new NormalizedInvoiceStore(connection).listCreditInvoices(71);
            var copy = copies.stream().filter(c -> c.document().getNumber() == number).findFirst().orElseThrow().document();
            assertEquals(1, copy.getCreditingNr());
            assertEquals(0, copy.getRows().getFirst().getUnitprice().compareTo(new BigDecimal("20")));
            assertFalse(copy.isStockInfluencing());
            assertNull(copy.getVoucher());
        }
    }

    @Test
    void staleInvoiceOrInsufficientBalanceNeverCreatesACredit() throws Exception {
        for (String revisedTotal : java.util.List.of("90", "30")) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture();
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                long source = seed(f, "20");
                var docs = owner.select(71, 11).customers();
                var review = docs.previewCreditCopy(source, DATE);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_invoice_row SET unit_price=" + revisedTotal + " WHERE invoice_id=" + f.customer);
                }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(IllegalArgumentException.class, () -> docs.confirmCreditCopy(review));
                assertEquals(before, f.snapshot());
                if (revisedTotal.equals("30")) assertThrows(IllegalArgumentException.class, () -> docs.previewCreditCopy(source, DATE));
                assertEquals(before, f.snapshot());
            }
        }
    }

    @Test
    void missingOrAmbiguousOriginalAndCustomerMismatchAreRejected() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            long source = seed(f, "20");
            var docs = owner.select(71, 11).customers();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_credit_invoice SET crediting_invoice_number=999 WHERE id=" + source);
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> docs.previewCreditCopy(source, DATE));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_credit_invoice SET crediting_invoice_number=1,customer_number='OTHER' WHERE id=" + source);
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> docs.previewCreditCopy(source, DATE));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_credit_invoice SET customer_number='C1' WHERE id=" + source);
                sql.executeUpdate("INSERT INTO customer_invoice(legacy_id,company_id,number,tax_free,eu_sale_commodity,"
                        + "eu_sale_third_party_commodity,printed,entered,reminder_count,interest_invoiced,stock_influencing) "
                        + "SELECT 9999,id,1,FALSE,FALSE,FALSE,FALSE,TRUE,0,FALSE,FALSE FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> docs.previewCreditCopy(source, DATE));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void lateRowFailureRollsBackWholeCopyAndLeavesSourceUnchanged() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            long source = seed(f, "20");
            var docs = owner.select(71, 11).customers();
            var review = docs.previewCreditCopy(source, DATE);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE customer_credit_invoice_row ADD CONSTRAINT copy_late_failure "
                        + "CHECK(row_number<>1 OR credit_invoice_id=" + source + ")");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> docs.confirmCreditCopy(review));
            assertEquals(before, f.snapshot());
        }
    }
}
