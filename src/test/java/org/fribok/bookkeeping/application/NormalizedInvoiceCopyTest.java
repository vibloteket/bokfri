package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class NormalizedInvoiceCopyTest {
    @Test
    void copyDropsReferencesAndStockEffectAndRejectsChangedSource() throws Exception {
        var date = LocalDate.of(2026, 2, 15);
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var docs = active.customers();
            var old = docs.previewInvoiceCopy(f.customer, date);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_invoice SET printed=TRUE,ocr_number='123',order_numbers='50',"
                        + "customer_order_number='Reference',stock_influencing=TRUE,entered=TRUE WHERE id=" + f.customer);
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> docs.confirmInvoiceCopy(old));
            var before = f.snapshot();
            var review = docs.previewInvoiceCopy(f.customer, date);
            assertEquals(1, review.rows());
            int number = docs.confirmInvoiceCopy(review);
            assertThrows(IllegalArgumentException.class, () -> docs.confirmInvoiceCopy(review));
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer_invoice WHERE number=" + number
                    + " AND invoice_date=DATE '2026-02-15' AND NOT printed AND NOT entered AND NOT stock_influencing"
                    + " AND ocr_number IS NULL AND order_numbers IS NULL AND customer_order_number IS NULL"));
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer_invoice WHERE id=" + f.customer
                    + " AND printed AND entered AND stock_influencing AND ocr_number='123'"));
            var after = f.snapshot();
            after.keySet().removeIf(t -> t.equals("CUSTOMER_INVOICE") || t.startsWith("CUSTOMER_INVOICE_"));
            before.keySet().retainAll(after.keySet());
            assertEquals(before, after);
            var other = owner.select(72, 12).customers();
            assertThrows(IllegalArgumentException.class, () -> other.confirmInvoiceCopy(review));
            assertThrows(SQLException.class, () -> docs.previewInvoiceCopy(f.customer, date));
        }
    }
}
