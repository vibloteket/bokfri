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

    @Test
    void cliPreviewsClearsAndHonorsIndependentLocks(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET weight_unit='kg',volume_unit='m3' WHERE legacy_id=71");
                sql.executeUpdate("UPDATE product SET weight=1 WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
                f.anchor.commit();
            }
        }
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            assertEquals("COMPANY_MEASUREMENT_UNITS_INVALID", cli(temp, 1, "--weight", "lb").at("/error/code").asText());
            var preview = cli(temp, 0, "--volume", " L ");
            assertEquals("L", preview.at("/proposed/volume").asText());
            assertFalse(preview.required("committed").asBoolean());
            assertEquals("m3", cli(temp, 0).at("/current/volume").asText());
            assertTrue(cli(temp, 0, "--volume", "", "--commit").required("committed").asBoolean());
            var current = cli(temp, 0).required("current");
            assertEquals("kg", current.required("weight").asText());
            assertTrue(current.required("volume").isNull());
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode cli(Path data, int expected, String... options) throws Exception {
        var args = new java.util.ArrayList<>(java.util.List.of("--config", data.resolve("cli.yaml").toString(),
                "--data-dir", data.toString(), "--company-id", "71", "--year-id", "11", "--format", "json",
                "company", "measurement-units"));
        args.addAll(java.util.List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

}
