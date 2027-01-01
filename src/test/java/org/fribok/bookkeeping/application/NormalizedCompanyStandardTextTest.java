package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static se.swedsoft.bookkeeping.data.SSStandardText.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyStandardTextTest {
    @Test
    void changesOnlyTheReviewedDefaultAndSurvivesReopening(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("standard-text");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            selection.saveStandardText(selection.standardTexts(), Email, "Mail text");
            var before = fixture.snapshot();
            var review = selection.standardTexts();
            selection.saveStandardText(review, Customerinvoice, "First line\nSecond line");
            assertThrows(SQLException.class, () -> selection.saveStandardText(review, Customerinvoice, "Stale"));
            selection.saveStandardText(selection.standardTexts(), Tender, "Offer");
            selection.saveStandardText(selection.standardTexts(), Tender, "");
            assertEquals("Mail text", selection.standardTexts().texts().get(Email));
            assertFalse(selection.standardTexts().texts().containsKey(Tender));
            var after = fixture.snapshot();
            after.put("COMPANY_STANDARD_TEXT", before.get("COMPANY_STANDARD_TEXT"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveStandardText(review, Customerinvoice, "Wrong"));
            assertFalse(other.standardTexts().texts().containsKey(Customerinvoice));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            assertEquals("First line\nSecond line", owner.select(71, 11).standardTexts().texts().get(Customerinvoice));
        }
    }
}
