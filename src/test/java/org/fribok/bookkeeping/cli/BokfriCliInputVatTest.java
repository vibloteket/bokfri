package org.fribok.bookkeeping.cli;

import static org.junit.jupiter.api.Assertions.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BokfriCliInputVatTest {
    @Test
    void previewsAndCommitsVatSettingsAcrossReopen(@TempDir Path data) throws Exception {
        var db = Files.createDirectory(data.resolve("db")).resolve("JFSDB");
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:file:" + db + ";shutdown=true", "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(connection, 3);
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES(1,71,'Company')");
                sql.executeUpdate("INSERT INTO accounting_year(id,legacy_id,company_id,starts_on,ends_on) "
                        + "VALUES(2,11,1,DATE '2026-01-01',DATE '2026-12-31')");
                sql.executeUpdate("INSERT INTO account_plan(accounting_year_id,name) VALUES(2,'Plan')");
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "VALUES(2,2640,'I',TRUE,FALSE,FALSE)");
                sql.executeUpdate("INSERT INTO company_default_account VALUES(1,'IncommingTax',2641)");
            }
            connection.commit();
        }
        var period = run(data, "vat-period", "--months", "3");
        assertEquals(0, period.code(), period.error());
        var periodJson = BokfriCli.jsonMapper();
        assertEquals(3, periodJson.readTree(period.out()).required("proposedMonths").intValue());
        assertFalse(periodJson.readTree(period.out()).required("committed").booleanValue());
        assertTrue(periodJson.readTree(run(data, "vat-period").out()).required("currentMonths").isNull());
        assertTrue(run(data, "vat-period", "--months", "2", "--commit").error().contains("VAT_PERIOD_INVALID"));
        var savedPeriod = run(data, "vat-period", "--months", "3", "--commit");
        assertEquals(0, savedPeriod.code(), savedPeriod.error());
        assertEquals(3, periodJson.readTree(run(data, "vat-period").out()).required("currentMonths").intValue());
        var preview = run(data, "input-vat", "--account", "2640");
        assertEquals(0, preview.code(), preview.error());
        var json = BokfriCli.jsonMapper();
        assertEquals(2640, json.readTree(preview.out()).required("proposed").intValue());
        assertFalse(json.readTree(preview.out()).required("committed").booleanValue());
        assertEquals(2641, json.readTree(run(data, "input-vat").out()).required("current").intValue());
        assertTrue(run(data, "input-vat", "--account", "1930", "--commit").error().contains("INPUT_VAT_ACCOUNT_INVALID"));
        assertTrue(run(data, "input-vat", "--commit").error().contains("INPUT_VAT_ACCOUNT_REQUIRED"));
        var saved = run(data, "input-vat", "--account", "2640", "--commit");
        assertEquals(0, saved.code(), saved.error());
        assertTrue(json.readTree(saved.out()).required("committed").booleanValue());
        assertEquals(2640, json.readTree(run(data, "input-vat").out()).required("current").intValue());
    }

    @Test
    void defaultAccountUsesTheDesktopRoleRulesAndPersistsOnlyOnCommit(@TempDir Path data) throws Exception {
        var db = Files.createDirectory(data.resolve("db")).resolve("JFSDB");
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:file:" + db + ";shutdown=true", "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(connection, 3);
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES(1,71,'Company')");
                sql.executeUpdate("INSERT INTO accounting_year(id,legacy_id,company_id,starts_on,ends_on) "
                        + "VALUES(2,11,1,DATE '2026-01-01',DATE '2026-12-31')");
                sql.executeUpdate("INSERT INTO account_plan(accounting_year_id,name) VALUES(2,'Plan')");
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "VALUES(2,2612,'U1',TRUE,FALSE,FALSE),(2,2622,'U2',TRUE,FALSE,FALSE)");
                sql.executeUpdate("INSERT INTO company_default_account VALUES(1,'Tax1',2611),(1,'Tax2',2621)");
            }
            connection.commit();
        }
        var json = BokfriCli.jsonMapper();
        var preview = run(data, "default-account", "--role", "Tax1", "--account", "2612");
        assertEquals(0, preview.code(), preview.error());
        assertFalse(json.readTree(preview.out()).required("committed").asBoolean());
        assertEquals(2611, json.readTree(run(data, "default-account", "--role", "Tax1").out()).get("current").asInt());
        assertTrue(run(data, "default-account", "--role", "Tax1", "--account", "2622", "--commit")
                .error().contains("COMPANY_DEFAULT_ACCOUNT_INVALID"));
        var saved = run(data, "default-account", "--role", "Tax1", "--account", "2612", "--commit");
        assertEquals(0, saved.code(), saved.error());
        assertEquals(2612, json.readTree(run(data, "default-account", "--role", "Tax1").out()).get("current").asInt());
        assertEquals(2621, json.readTree(run(data, "default-account", "--role", "Tax2").out()).get("current").asInt());
    }

    @Test
    void identityPreviewDoesNotWriteAndCommitPreservesOmittedFields(@TempDir Path data) throws Exception {
        var db = Files.createDirectory(data.resolve("db")).resolve("JFSDB");
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:file:" + db + ";shutdown=true", "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(connection, 3);
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name,corporate_id,vat_number) VALUES(1,71,'Before','001','SE001')");
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES(3,72,'Taken')");
                sql.executeUpdate("INSERT INTO accounting_year(id,legacy_id,company_id,starts_on,ends_on) "
                        + "VALUES(2,11,1,DATE '2026-01-01',DATE '2026-12-31')");
            }
            connection.commit();
        }
        var json = BokfriCli.jsonMapper();
        var preview = run(data, "identity", "--name", " After ", "--vat-number", "");
        assertEquals(0, preview.code(), preview.error());
        assertEquals("After", json.readTree(preview.out()).at("/proposed/name").asText());
        assertEquals("Before", json.readTree(run(data, "identity").out()).at("/current/name").asText());
        assertTrue(run(data, "identity", "--name", "Taken").error().contains("COMPANY_IDENTITY_INVALID"));
        var committed = run(data, "identity", "--name", "After", "--vat-number", "", "--commit");
        assertEquals(0, committed.code(), committed.error());
        var current = json.readTree(run(data, "identity").out()).required("current");
        assertEquals("After", current.required("name").asText());
        assertEquals("001", current.required("corporateId").asText());
        assertTrue(current.required("vatNumber").isNull());
    }

    private static Result run(Path data, String... options) {
        var args = new ArrayList<>(List.of("--data-dir", data.toString(), "--company-id", "71", "--year-id", "11",
                "--format", "json", "company"));
        args.addAll(List.of(options));
        var out = new StringWriter();
        var error = new StringWriter();
        int code = BokfriCli.execute(args.toArray(String[]::new), new PrintWriter(out), new PrintWriter(error));
        return new Result(code, out.toString(), error.toString());
    }

    private record Result(int code, String out, String error) {}
}
