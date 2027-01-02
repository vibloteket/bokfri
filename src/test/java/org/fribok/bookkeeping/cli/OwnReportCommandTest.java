package org.fribok.bookkeeping.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.system.SSDB;

class OwnReportCommandTest {
    private static final String REPORT_ID = "2147483648";
    @TempDir Path temp;

    @Test
    void readsExactFiguresFromReopenedCatalogWithoutLegacyJdbcOrSelectionChanges() throws Exception {
        Path data = temp.resolve("normalized");
        Path config = temp.resolve("selection.config");
        Files.writeString(config, "# Saved selection must not change\n");
        byte[] selection = Files.readAllBytes(config);
        seed(data);
        Path script = data.resolve("db/JFSDB.script");
        byte[] original = Files.readAllBytes(script);
        var field = SSDB.class.getDeclaredField("iConnection");
        field.setAccessible(true);
        var db = SSDB.getInstance();
        var previous = field.get(db);
        field.set(db, Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                }));
        try {
            var list = execute(data, config, "1", "11", "json", "list").json().path("reports");
            assertThat(list.size()).isEqualTo(2);
            assertThat(list.get(0).path("id").asText()).isEqualTo("0");
            assertThat(list.get(1).path("id").asText()).isEqualTo(REPORT_ID);
            assertThat(list.get(1).path("number").asInt()).isEqualTo(list.get(0).path("number").asInt());
            assertThat(list.get(0).path("name").isNull()).isTrue();
            var first = execute(data, config, "1", "11", "json", "show", "--id", "0",
                    "--from", "2026-01-01", "--to", "2026-03-01").json();
            assertThat(first.at("/report/definition/summary/id").asText()).isEqualTo("0");
            String[] show = {"show", "--id", REPORT_ID, "--from", "2025-01-01", "--to", "2026-03-01"};
            var result = execute(data, config, "1", "11", "json", show).json();
            assertThat(result.path("selection").path("companyName").asText()).isEqualTo("Selected company");
            var report = result.path("report");
            assertThat(report.path("definition").path("headings").get(0).path("text").asText())
                    .isEqualTo("Revenue");
            assertThat(report.path("budget").path("3001").decimalValue())
                    .isEqualByComparingTo("4.000000000000000000000000000001");
            assertThat(report.path("actual").path("3001").decimalValue()).isEqualByComparingTo("125.50");
            assertThat(report.path("deviation").path("3001").decimalValue())
                    .isEqualByComparingTo("121.499999999999999999999999999999");
            var text = execute(data, config, "1", "11", "text", show);
            assertThat(text.code()).as(text.err()).isZero();
            assertThat(text.out()).contains("Sales", "Budget", "3001", "121.499999999999999999999999999999");
            assertThat(execute(data, config, "2", "22", "json", show).error()).isEqualTo("REPORT_NOT_FOUND");
            assertThat(execute(data, config, "1", "22", "json", show).error()).isEqualTo("YEAR_NOT_FOUND");
            assertThat(execute(data, config, "1", "11", "json", "show", "--id", REPORT_ID,
                    "--from", "2026-03-02", "--to", "2026-03-01").error()).isEqualTo("REPORT_INVALID");
        } finally {
            field.set(db, previous);
        }
        assertThat(Files.readAllBytes(config)).isEqualTo(selection);
        assertThat(Files.readAllBytes(script)).isEqualTo(original);
        assertThat(data.resolve("db/JFSDB.lck")).doesNotExist();
    }

    @Test
    void exportsScopedPdfWithMatchingFiguresAndRefusesAnExistingDestination() throws Exception {
        Path data = temp.resolve("pdf-source");
        Path config = temp.resolve("selection.config");
        Path pdf = temp.resolve("exports/report.pdf");
        seed(data);
        Path script = data.resolve("db/JFSDB.script");
        byte[] source = Files.readAllBytes(script);
        String[] show = {"show", "--id", REPORT_ID, "--from", "2025-01-01", "--to", "2026-03-01",
            "--output", pdf.toString()};
        assertThat(execute(data, config, "2", "22", "json", show).error()).isEqualTo("REPORT_NOT_FOUND");
        assertThat(pdf.getParent()).doesNotExist();
        var result = execute(data, config, "1", "11", "json", show).json();
        assertThat(result.path("output").asText()).isEqualTo(pdf.toString());
        assertThat(result.path("bytes").asLong()).isEqualTo(Files.size(pdf)).isPositive();
        assertThat(result.at("/report/actual/3001").decimalValue()).isEqualByComparingTo("125.50");
        try (var document = Loader.loadPDF(pdf.toFile())) {
            assertThat(new PDFTextStripper().getText(document))
                    .contains("Selected company", "Sales", "Revenue", "3001")
                    .containsPattern("125[.,]50").doesNotContain("9999");
        }
        byte[] exported = Files.readAllBytes(pdf);
        assertThat(execute(data, config, "1", "11", "json", show).error()).isEqualTo("OUTPUT_EXISTS");
        assertThat(Files.readAllBytes(pdf)).isEqualTo(exported);
        assertThat(Files.readAllBytes(script)).isEqualTo(source);
        assertThat(data.resolve("db/JFSDB.lck")).doesNotExist();
        assertThat(config).doesNotExist();
        try (var files = Files.list(pdf.getParent())) {
            assertThat(files.toList()).containsExactly(pdf);
        }
    }

    @Test
    void refusesMissingAndLegacyCatalogsWithoutCreatingOrModifyingThem() throws Exception {
        Path config = temp.resolve("selection.config");
        Path missing = temp.resolve("missing");
        assertThat(execute(missing, config, "1", "11", "json", "list").error()).isEqualTo("DATABASE_NOT_FOUND");
        assertThat(missing).doesNotExist();
        for (int format : List.of(2, 4)) {
            Path data = temp.resolve("format-" + format);
            try (var connection = create(data); var sql = connection.createStatement()) {
                DataFormatManager.recordVersion(connection, format);
                sql.execute("SHUTDOWN");
            }
            Path script = data.resolve("db/JFSDB.script");
            byte[] original = Files.readAllBytes(script);
            assertThat(execute(data, config, "1", "11", "json", "list").error())
                    .isEqualTo("NORMALIZED_STORAGE_REQUIRED");
            assertThat(Files.readAllBytes(script)).isEqualTo(original);
            assertThat(data.resolve("db/JFSDB.lck")).doesNotExist();
        }
    }

    @Test
    void refusesRealHistoricalCatalogBeforeItsEngineCanUpgrade() throws Exception {
        Path data = temp.resolve("historical");
        Path db = Files.createDirectories(data.resolve("db"));
        var fixture = getClass().getResourceAsStream("/compat/v1.0.1/database-v1.0.1.zip");
        var original = new java.util.LinkedHashMap<Path, byte[]>();
        try (var zip = new ZipInputStream(fixture)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.getName().matches("JFSDB\\.[a-z]+")) continue;
                Path file = db.resolve(entry.getName());
                original.put(file, zip.readAllBytes());
                Files.write(file, original.get(file));
            }
        }
        assertThat(original).containsKey(db.resolve("JFSDB.properties"));
        assertThat(execute(data, temp.resolve("selection.config"), "1", "11", "json", "list").error())
                .isEqualTo("NORMALIZED_STORAGE_REQUIRED");
        for (var file : original.entrySet()) {
            assertThat(Files.readAllBytes(file.getKey())).isEqualTo(file.getValue());
        }
        assertThat(data.resolve("backups")).doesNotExist();
        assertThat(db.resolve("JFSDB.lck")).doesNotExist();
    }

    @Test
    void refusesOlderSchemaWithoutUpgradingIt() throws Exception {
        Path data = temp.resolve("older-schema");
        try (var connection = create(data); var sql = connection.createStatement()) {
            var migrations = NormalizedSchemaMigrations.load();
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, migrations.subList(0, 17));
            DataFormatManager.recordVersion(connection, 3);
            sql.execute("SHUTDOWN");
        }
        Path script = data.resolve("db/JFSDB.script");
        byte[] original = Files.readAllBytes(script);
        assertThat(execute(data, temp.resolve("selection.config"), "1", "11", "json", "list").error())
                .isEqualTo("NORMALIZED_SCHEMA_REQUIRED");
        assertThat(Files.readAllBytes(script)).isEqualTo(original);
    }

    @Test
    void readsAndExportsFromV18WithoutUpgradingIt() throws Exception {
        Path data = temp.resolve("v18");
        Path config = temp.resolve("selection.config");
        seed(data, 18);
        Path script = data.resolve("db/JFSDB.script");
        byte[] before = Files.readAllBytes(script);
        var result = execute(data, config, "1", "11", "json", "show", "--id", REPORT_ID,
                "--from", "2025-01-01", "--to", "2026-03-01", "--output", temp.resolve("v18.pdf").toString()).json();
        assertThat(result.at("/report/actual/3001").decimalValue()).isEqualByComparingTo("125.50");
        assertThat(Files.readAllBytes(script)).isEqualTo(before);
    }

    private static void seed(Path data) throws Exception {
        seed(data, NormalizedSchemaMigrations.load().size());
    }

    private static void seed(Path data, int version) throws Exception {
        try (var connection = create(data); var sql = connection.createStatement()) {
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load().subList(0, version));
            sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES (10,1,'Selected company'),(20,2,'Other')");
            sql.executeUpdate("""
                    INSERT INTO accounting_year(id,legacy_id,company_id,starts_on,ends_on) VALUES
                    (100,10,10,DATE '2025-01-01',DATE '2025-12-31'),
                    (110,11,10,DATE '2026-01-01',DATE '2026-12-31'),
                    (220,22,20,DATE '2026-01-01',DATE '2026-12-31')
                    """);
            sql.executeUpdate("""
                    INSERT INTO account(id,accounting_year_id,number,active,project_required,result_unit_required)
                    VALUES (1,100,3001,TRUE,FALSE,FALSE),(2,110,3001,TRUE,FALSE,FALSE),(3,220,3001,TRUE,FALSE,FALSE)
                    """);
            sql.executeUpdate("""
                    INSERT INTO voucher(id,accounting_year_id,number,voucher_date) VALUES
                    (1,100,1,DATE '2025-12-31'),(2,110,1,DATE '2026-03-01'),(3,220,1,DATE '2026-03-01')
                    """);
            sql.executeUpdate("""
                    INSERT INTO voucher_row(voucher_id,accounting_year_id,row_number,account_id,credit,crossed,added)
                    VALUES (1,100,0,1,25.25,FALSE,FALSE),(2,110,0,2,100.25,FALSE,FALSE),
                           (3,220,0,3,9999,FALSE,FALSE)
                    """);
            sql.executeUpdate("INSERT INTO own_report(legacy_id,company_id,number) VALUES (41,10,7)");
            sql.executeUpdate("""
                    INSERT INTO own_report(id,legacy_id,company_id,number,name) VALUES
                    (2147483648,40,10,7,'Sales'),(2147483650,42,20,7,'Other')
                    """);
            sql.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,0,'HEADING1','Revenue')");
            sql.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,1,'HEADING2','Sales accounts')");
            sql.executeUpdate("""
                    INSERT INTO own_report_account_row(own_report_id,heading_row_number,row_number,account_number)
                    VALUES (2147483648,1,0,3001)
                    """);
            sql.executeUpdate("""
                    INSERT INTO own_report_account_budget VALUES
                    (2147483648,1,0,DATE '2026-01-01',DATE '2026-01-31',4.000000000000000000000000000001)
                    """);
            DataFormatManager.recordVersion(connection, 3);
            sql.execute("SHUTDOWN");
        }
        assertThat(data.resolve("db/JFSDB.lck")).doesNotExist();
    }

    private static Connection create(Path data) throws Exception {
        Files.createDirectories(data.resolve("db"));
        return DriverManager.getConnection("jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";shutdown=true", "sa", "");
    }

    private static Result execute(Path data, Path config, String company, String year, String format, String... tail) {
        var args = new ArrayList<>(List.of("--data-dir", data.toString(), "--config", config.toString(),
                "--company-id", company, "--year-id", year, "--format", format, "own-report"));
        args.addAll(List.of(tail));
        var out = new StringWriter();
        var err = new StringWriter();
        int code = BokfriCli.execute(args.toArray(String[]::new), new PrintWriter(out, true), new PrintWriter(err, true));
        return new Result(code, out.toString(), err.toString());
    }

    private record Result(int code, String out, String err) {
        JsonNode json() throws Exception {
            assertThat(code).as(err).isZero();
            return BokfriCli.jsonMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readTree(out);
        }

        String error() throws Exception {
            assertThat(code).as(err).isEqualTo(1);
            assertThat(out).isEmpty();
            return BokfriCli.jsonMapper().readTree(err).path("error").path("code").asText();
        }
    }
}
