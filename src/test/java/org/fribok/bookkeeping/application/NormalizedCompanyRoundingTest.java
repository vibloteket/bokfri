package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSInvoice;

class NormalizedCompanyRoundingTest {
    @Test
    void onlyChangesCompanyWithoutSalesHistoryAndRechecksBeforeWriting(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-rounding");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var original = owner.select(71, 11);
            var history = original.companyRounding();
            assertFalse(history.editable());
            assertThrows(SQLException.class, () -> original.saveCompanyRounding(history, !history.roundingOff()));
            var empty = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> empty.saveCompanyRounding(history, true));
            var review = empty.companyRounding();
            assertTrue(review.editable());
            var before = fixture.snapshot();
            empty.saveCompanyRounding(review, !review.roundingOff());
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(after.get("COMPANY")::contains).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            assertThrows(SQLException.class, () -> empty.saveCompanyRounding(review, review.roundingOff()));
            var fresh = empty.companyRounding();
            try (var db = fixture.open()) {
                db.setAutoCommit(false);
                var invoice = SSInvoice.forPersistence();
                invoice.setNumber(1);
                new NormalizedInvoiceStore(db).addInvoice(72, invoice);
                db.commit();
            }
            assertThrows(SQLException.class, () -> empty.saveCompanyRounding(fresh, review.roundingOff()));
            assertFalse(empty.companyRounding().editable());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", ""), clock)) {
            assertNotEquals(owner.select(71, 11).companyRounding().roundingOff(),
                    owner.select(72, 12).companyRounding().roundingOff());
        }
    }

    @Test
    void cliSharesRoundingGuardAndDoesNotSavePreview(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            boolean current = cli(temp, 72, 12, 0).required("currentWholeKronor").asBoolean();
            String proposed = Boolean.toString(!current);
            assertFalse(cli(temp, 72, 12, 0, "--whole-kronor", proposed).required("committed").asBoolean());
            assertEquals(current, cli(temp, 72, 12, 0).required("currentWholeKronor").asBoolean());
            assertTrue(cli(temp, 72, 12, 0, "--whole-kronor", proposed, "--commit").required("committed").asBoolean());
            assertEquals(!current, cli(temp, 72, 12, 0).required("currentWholeKronor").asBoolean());
            assertEquals("COMPANY_ROUNDING_LOCKED", cli(temp, 71, 11, 1, "--whole-kronor", proposed,
                    "--commit").at("/error/code").asText());
            assertEquals(current, cli(temp, 71, 11, 0).required("currentWholeKronor").asBoolean());
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode cli(Path data, int company, int year, int expected,
            String... options) throws Exception {
        var args = new java.util.ArrayList<>(java.util.List.of("--config", data.resolve("cli.yaml").toString(),
                "--data-dir", data.toString(), "--company-id", Integer.toString(company), "--year-id",
                Integer.toString(year), "--format", "json", "company", "rounding"));
        args.addAll(java.util.List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

}
