package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyIdentityTest {
    @Test
    void editsOnlyEmptyCompanyAndRetiresSelectionAfterRename(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("identity");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var next = new CompanyIdentity("New name", "00123", "SE00123");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var history = owner.select(71, 11);
            var locked = history.companyIdentity();
            assertFalse(locked.editable());
            assertThrows(IllegalArgumentException.class, () -> history.saveCompanyIdentity(locked, next));
            var active = owner.select(72, 12);
            var review = active.companyIdentity();
            assertTrue(review.editable());
            assertThrows(IllegalArgumentException.class, () -> active.saveCompanyIdentity(locked, next));
            assertThrows(IllegalArgumentException.class, () -> active.saveCompanyIdentity(review,
                    new CompanyIdentity("Company 71", null, null)));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET corporate_id='intervening' WHERE legacy_id=72");
                f.anchor.commit();
            }
            assertThrows(SQLException.class, () -> active.saveCompanyIdentity(review, next));
            var before = f.snapshot();
            active.saveCompanyIdentity(active.companyIdentity(), next);
            assertFalse(active.isActive());
            var after = f.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            assertEquals(locked.identity(), owner.select(71, 11).companyIdentity().identity());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            var reopened = owner.select(72, 12);
            assertEquals(next.name(), reopened.company().name());
            assertEquals(next, reopened.companyIdentity().identity());
        }
    }
}
