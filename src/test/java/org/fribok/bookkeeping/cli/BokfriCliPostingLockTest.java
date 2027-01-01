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

class BokfriCliPostingLockTest {
    @Test
    void previewsAndAdvancesAnAttributedLockAcrossReopen(@TempDir Path data) throws Exception {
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
            }
            connection.commit();
        }
        var preview = run(data, "--through", "2026-03-31");
        assertEquals(0, preview.code(), preview.error());
        var json = BokfriCli.jsonMapper();
        assertTrue(json.readTree(preview.out()).required("lockedThrough").isNull());
        assertTrue(run(data, "--through", "2026-03-31", "--commit").error().contains("POSTING_LOCK_CONFIRMATION_REQUIRED"));
        assertTrue(run(data, "--through", "2027-01-01").error().contains("POSTING_LOCK_DATE_INVALID"));
        var saved = run(data, "--through", "2026-03-31", "--actor", "Operator", "--commit");
        assertEquals(0, saved.code(), saved.error());
        assertTrue(json.readTree(saved.out()).required("committed").booleanValue());
        assertEquals("2026-03-31", json.readTree(run(data).out()).required("lockedThrough").asText());
        assertTrue(run(data, "--through", "2026-03-30").error().contains("POSTING_LOCK_DATE_INVALID"));
        try (var runtime = BokfriRuntime.open(data)) {
            var company = runtime.selectCompany(71);
            runtime.selectYear(company, 11);
            var open = new se.swedsoft.bookkeeping.data.SSVoucher(1, java.time.LocalDate.of(2026, 4, 1));
            var closed = new se.swedsoft.bookkeeping.data.SSVoucher(2, java.time.LocalDate.of(2026, 3, 31));
            var failure = assertThrows(java.sql.SQLException.class, () -> runtime.addSieVouchers(List.of(open, closed)));
            assertTrue(failure.getMessage().contains("Posting period locked"));
        }
        try (var runtime = BokfriRuntime.open(data)) {
            var company = runtime.selectCompany(71);
            runtime.selectYear(company, 11);
            assertTrue(runtime.getVouchers().isEmpty());
        }
    }

    private static Result run(Path data, String... options) {
        var args = new ArrayList<>(List.of("--data-dir", data.toString(), "--company-id", "71", "--year-id", "11",
                "--format", "json", "year", "posting-lock"));
        args.addAll(List.of(options));
        var out = new StringWriter();
        var error = new StringWriter();
        int code = BokfriCli.execute(args.toArray(String[]::new), new PrintWriter(out), new PrintWriter(error));
        return new Result(code, out.toString(), error.toString());
    }

    private record Result(int code, String out, String error) {}
}
