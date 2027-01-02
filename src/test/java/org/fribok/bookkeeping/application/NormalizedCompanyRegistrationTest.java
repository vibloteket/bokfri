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
    void cliPreviewsAndCommitsOnlySuppliedFields(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var before = fixture.snapshot();
            var preview = cli(temp, 0, "--residence", " Malmö ", "--f-tax", "true");
            assertEquals("Malmö", preview.at("/proposed/residence").asText());
            assertTrue(preview.at("/proposed/taxRegistered").asBoolean());
            assertFalse(preview.required("committed").asBoolean());
            assertEquals("COMPANY_REGISTRATION_INVALID", cli(temp, 1, "--f-tax", "maybe").at("/error/code").asText());
            assertEquals("COMPANY_REGISTRATION_INVALID", cli(temp, 1, "--residence", "A".repeat(256)).at("/error/code").asText());
            assertEquals(before, fixture.snapshot());
            assertTrue(cli(temp, 0, "--residence", "Malmö", "--f-tax", "true", "--commit").required("committed").asBoolean());
            cli(temp, 0, "--f-tax", "false", "--commit");
            var read = cli(temp, 0);
            assertEquals("Malmö", read.at("/current/residence").asText());
            assertFalse(read.at("/current/taxRegistered").asBoolean());
            try (var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
                assertEquals(new CompanyRegistration("Malmö", false), owner.select(71, 11).companyRegistration().registration());
            }
        }
    }

    @Test
    void cliPreviewsAndPersistsPaymentDetailsWithoutChangingOtherData(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var before = fixture.snapshot();
            var preview = companyCli(temp, 0, "payment-details", "--bank", " Testbanken ", "--bankgiro", "123-4567");
            assertEquals("Testbanken", preview.at("/proposed/bank").asText());
            assertFalse(preview.required("committed").asBoolean());
            var invalid = companyCli(temp, 1, "payment-details", "--bic", "X".repeat(256));
            assertEquals("COMPANY_PAYMENT_DETAILS_INVALID", invalid.at("/error/code").asText());
            assertEquals(before, fixture.snapshot());
            assertTrue(companyCli(temp, 0, "payment-details", "--bank", "Testbanken", "--bankgiro", "123-4567",
                    "--commit").required("committed").asBoolean());
            companyCli(temp, 0, "payment-details", "--bank", "", "--commit");
            var read = companyCli(temp, 0, "payment-details").required("current");
            assertTrue(read.required("bank").isNull());
            assertEquals("123-4567", read.required("bankgiro").asText());
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(after.get("COMPANY")::contains).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode cli(Path data, int expected, String... options) throws Exception {
        return companyCli(data, expected, "registration", options);
    }

    private static com.fasterxml.jackson.databind.JsonNode companyCli(Path data, int expected, String subcommand,
            String... options) throws Exception {
        var args = new java.util.ArrayList<>(java.util.List.of("--config", data.resolve("cli.yaml").toString(),
                "--data-dir", data.toString(), "--company-id", "71", "--year-id", "11", "--format", "json",
                "company", subcommand));
        args.addAll(java.util.List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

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
