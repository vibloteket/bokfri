package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class NormalizedCompanyLogoTest {
    @Test
    void changesOnlyTheReviewedLogoAndCanClearIt() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            var review = selection.companyLogo();
            assertNull(review.path());
            var before = fixture.snapshot();
            selection.saveCompanyLogo(review, " logo.png ");
            assertEquals("logo.png", selection.companyLogo().path());
            assertThrows(SQLException.class, () -> selection.saveCompanyLogo(review, "other.png"));
            var after = fixture.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            selection.saveCompanyLogo(selection.companyLogo(), "");
            assertNull(selection.companyLogo().path());
            var other = owner.select(72, 12);
            assertNull(other.companyLogo().path());
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyLogo(review, "other.png"));
        }
    }
}
