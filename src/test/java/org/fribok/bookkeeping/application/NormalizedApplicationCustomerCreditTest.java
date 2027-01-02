package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NormalizedApplicationCustomerCreditTest {
    @Test
    void creditReviewIsScopedAndDoesNotRewriteTheOriginal() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.prepareStatement("""
                    INSERT INTO customer_invoice_default_account VALUES (?, 'CustomerClaim', 1510)
                    """)) {
                sql.setLong(1, fixture.customer);
                assertEquals(1, sql.executeUpdate());
            }
            fixture.anchor.commit();
            var first = owner.select(71, 11);
            var from = LocalDate.of(2026, 1, 1);
            var date = LocalDate.of(2026, 3, 5);
            first.postCustomerJournal(first.previewCustomerJournal(false, from, date));
            var before = fixture.snapshot();
            var review = first.previewCustomerCreditByNumber(1, date, BigDecimal.TEN).orElseThrow();
            assertEquals(before, fixture.snapshot());
            var other = owner.select(72, 12);
            assertTrue(other.previewCustomerCreditByNumber(1, date, BigDecimal.TEN).isEmpty());
            assertThrows(SQLException.class, () -> other.createCustomerCredit(review));
            assertEquals(before, fixture.snapshot());
            var current = owner.select(71, 11);
            var fresh = current.previewCustomerCreditByNumber(1, date, BigDecimal.TEN).orElseThrow();
            var credit = current.createCustomerCredit(fresh);
            assertFalse(credit.isEntered());
            assertThrows(SQLException.class, () -> current.createCustomerCredit(fresh));
            var after = fixture.snapshot();
            before.keySet().stream().filter(table -> table.startsWith("CUSTOMER_INVOICE")
                    || table.startsWith("VOUCHER")).forEach(table -> assertEquals(before.get(table), after.get(table), table));
        }
    }
}
