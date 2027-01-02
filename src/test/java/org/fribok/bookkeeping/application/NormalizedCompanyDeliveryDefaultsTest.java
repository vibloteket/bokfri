package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.nio.file.Path;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyDeliveryDefaults;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyDeliveryDefaultsTest {
    @Test
    void changesOnlyReviewedCompanyDefaultsAndPreservesHistoricalDocuments(@TempDir Path temp) throws Exception {
        var url = "jdbc:hsqldb:file:" + temp.resolve("delivery");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var changed = new CompanyDeliveryDefaults("DAP", "Post", "Två dagar", "Net 30", "st");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO delivery_term VALUES ('DAP', 'Delivered at place')");
                sql.executeUpdate("INSERT INTO delivery_way VALUES ('Post', 'Postal delivery')");
                sql.executeUpdate("INSERT INTO payment_term VALUES ('Net 30', '30 days')");
                sql.executeUpdate("INSERT INTO unit_definition VALUES ('st', 'Pieces')");
            }
            f.anchor.commit();
            var selected = owner.select(71, 11);
            var before = f.snapshot();
            var review = selected.companyDeliveryDefaults();
            assertThrows(IllegalArgumentException.class, () -> selected.saveCompanyDeliveryDefaults(review,
                    new CompanyDeliveryDefaults("Missing", null, null, null, null)));
            assertEquals(before, f.snapshot());
            assertThrows(IllegalArgumentException.class, () -> selected.saveCompanyDeliveryDefaults(review,
                    new CompanyDeliveryDefaults("DAP", "Post", null, "Missing", "st")));
            selected.saveCompanyDeliveryDefaults(review, changed);
            assertThrows(SQLException.class, () -> selected.saveCompanyDeliveryDefaults(review, review.defaults()));
            var after = f.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(after.get("COMPANY")::contains).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(review.defaults(), other.companyDeliveryDefaults().defaults());
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyDeliveryDefaults(review, changed));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            assertEquals(changed, owner.select(71, 11).companyDeliveryDefaults().defaults());
        }
    }
}
