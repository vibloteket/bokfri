package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyContact;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyPostalAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyContactTest {
    @Test
    void preservesNonContactSettingsAndRejectsStaleReviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-contact");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var postal = new CompanyPostalAddress("Filial", "Box 10", null, "00123", "Uppsala", "SE");
        var delivery = new CompanyPostalAddress(null, null, null, null, "Original delivery", null);
        var input = new CompanyContact(" Test ", "123", "test@example.org", null, postal, delivery, "456", "789");
        var saved = new CompanyContact("Test", "123", "test@example.org", null, postal, delivery, "456", "789");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            try (var stmt = fixture.anchor.createStatement()) {
                stmt.executeUpdate("INSERT INTO company_address(company_id,address_type,city) "
                        + "SELECT id,'delivery','Original delivery' FROM company WHERE legacy_id=71");
            }
            fixture.anchor.commit();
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
                    new CompanyContact("Wrong", "0", null, null, null, delivery, null, null)));
            assertEquals(saved, selection.companyContact().contact());
            try (var stmt = fixture.anchor.createStatement()) {
                stmt.executeUpdate("ALTER TABLE company_address ADD CONSTRAINT refuse_city CHECK (city <> 'Refused')");
            }
            fixture.anchor.commit();
            var beforeFailure = fixture.snapshot();
            var refused = new CompanyContact("Changed", "123", null, null,
                    new CompanyPostalAddress(null, null, null, null, "Refused", null), delivery, null, null);
            assertThrows(SQLException.class, () -> selection.saveCompanyContact(selection.companyContact(), refused));
            assertEquals(beforeFailure, fixture.snapshot());
            var replace = new CompanyContact(saved.person(), saved.phone(), saved.email(), saved.website(),
                    new CompanyPostalAddress(null, "Second address", null, "01234", null, null), delivery, saved.phone2(), saved.fax());
            selection.saveCompanyContact(selection.companyContact(), replace);
            assertEquals(replace, selection.companyContact().contact());
            var clear = new CompanyContact(saved.person(), saved.phone(), saved.email(), saved.website(), null, delivery, saved.phone2(), saved.fax());
            selection.saveCompanyContact(selection.companyContact(), clear);
            assertEquals(clear, selection.companyContact().contact());
            assertEquals(before.get("COMPANY_ADDRESS"), fixture.snapshot().get("COMPANY_ADDRESS"));
            selection.saveCompanyContact(selection.companyContact(), saved);
            var after = fixture.snapshot();
            assertTrue(after.get("COMPANY_ADDRESS").containsAll(before.get("COMPANY_ADDRESS")));
            after.put("COMPANY_ADDRESS", before.get("COMPANY_ADDRESS"));
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var next = new CompanyContact(saved.person(), saved.phone(), saved.email(), saved.website(), postal,
                    new CompanyPostalAddress(null, "Gate 2", null, "00123", "Uppsala", "SE"), saved.phone2(), saved.fax());
            selection.saveCompanyContact(selection.companyContact(), next);
            assertEquals(next, selection.companyContact().contact());
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyContact(review, input));
            assertNull(other.companyContact().contact().phone());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var stored = owner.select(71, 11).companyContact().contact();
            assertEquals(postal, stored.postalAddress());
            assertEquals("Gate 2", stored.deliveryAddress().line1());
            assertEquals("456", stored.phone2());
            assertEquals("789", stored.fax());
        }
    }
}
