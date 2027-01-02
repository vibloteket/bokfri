package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NormalizedVatPeriodSettingsTest {
    @Test
    void changesOnlySelectedCompanyAndRejectsUnsupportedStaleAndForeignReviews() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET vat_period=NULL WHERE legacy_id=71");
                sql.executeUpdate("UPDATE company SET vat_period=7 WHERE legacy_id=72");
            }
            fixture.anchor.commit();
            var before = fixture.snapshot();
            var selection = owner.select(71, 11);
            var review = selection.vatPeriod();
            assertNull(review.months());
            assertTrue(selection.suggestVatDates().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> selection.saveVatPeriod(review, 2));
            selection.saveVatPeriod(review, 3);
            assertEquals(3, selection.vatPeriod().months());
            var dates = selection.suggestVatDates().orElseThrow();
            assertEquals("2026-07-01", dates.from().toString());
            assertEquals("2026-09-30", dates.to().toString());
            assertThrows(IllegalArgumentException.class, () -> selection.saveVatPeriod(review, 12));
            var other = owner.select(72, 12);
            assertEquals(7, other.vatPeriod().months());
            assertTrue(other.suggestVatDates().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> other.saveVatPeriod(review, 12));
            var after = fixture.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
        }
    }
}
