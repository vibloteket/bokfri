package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedCompanyMeasurementUnitsTest {
    @Test
    void keepsNonzeroMeasurementsAndRejectsStaleAndForeignReviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("units");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            var active = owner.select(71, 11);
            var review = active.companyMeasurementUnits();
            active.saveCompanyMeasurementUnits(review, "kg", "m3");
            assertThrows(SQLException.class, () -> active.saveCompanyMeasurementUnits(review, "lb", "L"));
            var current = active.companyMeasurementUnits();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE product SET weight=1.25,volume=0 WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
                f.anchor.commit();
            }
            assertThrows(SQLException.class, () -> active.saveCompanyMeasurementUnits(current, "lb", "L"));
            var locked = active.companyMeasurementUnits();
            assertFalse(locked.units().weightEditable());
            assertTrue(locked.units().volumeEditable());
            assertThrows(IllegalArgumentException.class, () -> active.saveCompanyMeasurementUnits(locked, "lb", "L"));
            var before = f.snapshot();
            active.saveCompanyMeasurementUnits(locked, "kg", "L");
            var after = f.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertTrue(other.companyMeasurementUnits().units().weightEditable());
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyMeasurementUnits(locked, "lb", "L"));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            var units = owner.select(71, 11).companyMeasurementUnits().units();
            assertEquals("kg", units.weight());
            assertEquals("L", units.volume());
            assertFalse(units.weightEditable());
        }
    }
}
