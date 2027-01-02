package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NormalizedPaymentAccountDefaultsTest {
    @Test
    void changesOnlyReviewedDefaultsAndPreservesExistingDocuments() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,active,project_required,result_unit_required) "
                        + "SELECT id,1910,TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            }
            fixture.anchor.commit();
            var selection = owner.select(71, 11);
            var review = selection.paymentAccountDefaults();
            assertEquals(1930, review.incoming());
            assertThrows(IllegalArgumentException.class, () -> selection.savePaymentAccountDefaults(review, 4010, null));
            var before = fixture.snapshot();
            selection.savePaymentAccountDefaults(review, 1910, null);
            assertEquals(1910, selection.paymentAccountDefaults().incoming());
            assertEquals(1930, selection.paymentAccountDefaults().outgoing());
            assertThrows(IllegalArgumentException.class, () -> selection.savePaymentAccountDefaults(review, null, 1910));
            var after = fixture.snapshot();
            after.put("COMPANY_DEFAULT_ACCOUNT", before.get("COMPANY_DEFAULT_ACCOUNT"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(1930, other.paymentAccountDefaults().incoming());
            assertThrows(IllegalArgumentException.class, () -> other.savePaymentAccountDefaults(review, 1910, null));
        }
    }
}
