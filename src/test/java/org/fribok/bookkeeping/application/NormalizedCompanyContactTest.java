package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyContact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyContactTest {
    @Test
    void preservesNonContactSettingsAndRejectsStaleReviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-contact");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var input = new CompanyContact(" Test ", "123", "test@example.org", null);
        var saved = new CompanyContact("Test", "123", "test@example.org", null);
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            var before = fixture.snapshot();
            var review = selection.companyContact();
            selection.saveCompanyContact(review, input);
            assertEquals(saved, selection.companyContact().contact());
            assertThrows(IllegalArgumentException.class, () -> selection.saveCompanyContact(review, input));
            try (var stmt = fixture.anchor.createStatement()) {
                stmt.executeUpdate("ALTER TABLE company ADD CONSTRAINT contact_test CHECK (phone <> '0')");
            }
            fixture.anchor.commit();
            assertThrows(SQLException.class, () -> selection.saveCompanyContact(selection.companyContact(),
                    new CompanyContact("Wrong", "0", null, null)));
            assertEquals(saved, selection.companyContact().contact());
            var after = fixture.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyContact(review, input));
            assertNull(other.companyContact().contact().phone());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            assertEquals(saved, owner.select(71, 11).companyContact().contact());
        }
    }
}
