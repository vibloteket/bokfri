package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyRegistration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyRegistrationTest {
    @Test
    void comparesStoredDetailsAndPreservesOtherDataAcrossReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-registration");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var details = new CompanyRegistration("Malmö", true);
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            var review = selection.companyRegistration();
            var before = fixture.snapshot();
            selection.saveCompanyRegistration(review, details);
            assertEquals(details, selection.companyRegistration().registration());
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(row -> after.get("COMPANY").contains(row)).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            assertThrows(SQLException.class, () -> selection.saveCompanyRegistration(review, review.registration()));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyRegistration(review, details));
            assertNotEquals(details, other.companyRegistration().registration());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            assertEquals(details, owner.select(71, 11).companyRegistration().registration());
        }
    }
}
