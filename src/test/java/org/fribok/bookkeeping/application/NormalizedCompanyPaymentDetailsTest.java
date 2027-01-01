package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyPaymentDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyPaymentDetailsTest {
    @Test
    void comparesStoredDetailsAndPreservesOtherDataAcrossReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-payments");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var details = new CompanyPaymentDetails("Bank", "000-1234", null, "SE001234", "TESTSESS");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            var review = selection.companyPaymentDetails();
            var before = fixture.snapshot();
            selection.saveCompanyPaymentDetails(review, details);
            assertEquals(details, selection.companyPaymentDetails().details());
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(row -> after.get("COMPANY").contains(row)).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            assertThrows(SQLException.class, () -> selection.saveCompanyPaymentDetails(review, review.details()));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyPaymentDetails(review, details));
            assertNotEquals(details, other.companyPaymentDetails().details());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            assertEquals(details, owner.select(71, 11).companyPaymentDetails().details());
        }
    }
}
