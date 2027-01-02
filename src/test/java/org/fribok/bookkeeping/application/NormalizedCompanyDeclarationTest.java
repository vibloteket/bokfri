package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.DeclarationPreferences;
import org.junit.jupiter.api.Test;

class NormalizedCompanyDeclarationTest {
    @Test
    void changesOnlyReviewedPreferencesAndPreservesSavedChoices() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO company_sru_choice SELECT id,'ink2:2026','choice' FROM company WHERE legacy_id=71");
                f.anchor.commit();
            }
            var active = owner.select(71, 11);
            var review = active.companyDeclaration();
            var before = f.snapshot();
            var next = new DeclarationPreferences("limited_company", "future-choice", true);
            active.saveCompanyDeclaration(review, next);
            assertEquals(next, active.companyDeclaration().preferences());
            assertThrows(SQLException.class, () -> active.saveCompanyDeclaration(review, next));
            var after = f.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(new DeclarationPreferences(null, null, false), other.companyDeclaration().preferences());
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyDeclaration(review, next));
        }
    }
}
