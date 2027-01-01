package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NormalizedInputVatDefaultTest {
    @Test
    void changesOnlyInputVatDefaultAndRejectsStaleAndForeignReviews() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "SELECT id,2640,'I',TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            }
            fixture.anchor.commit();
            var selection = owner.select(71, 11);
            var review = selection.inputVatDefault();
            assertEquals(2641, review.current());
            assertThrows(IllegalArgumentException.class, () -> selection.saveInputVatDefault(review, 1930));
            var before = fixture.snapshot();
            selection.saveInputVatDefault(review, 2640);
            assertEquals(2640, selection.inputVatDefault().current());
            assertThrows(IllegalArgumentException.class, () -> selection.saveInputVatDefault(review, 2640));
            var after = fixture.snapshot();
            after.put("COMPANY_DEFAULT_ACCOUNT", before.get("COMPANY_DEFAULT_ACCOUNT"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(2641, other.inputVatDefault().current());
            assertThrows(IllegalArgumentException.class, () -> other.saveInputVatDefault(review, 2640));
        }
    }
}
