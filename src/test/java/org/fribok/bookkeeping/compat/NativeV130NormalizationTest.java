package org.fribok.bookkeeping.compat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.fribok.bookkeeping.cli.BokfriCli;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
class NativeV130NormalizationTest {
    private static final String FIXTURES = "/compat/v1.3.0/";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void normalizesNativeFormatTwoDatabase(@TempDir Path temp) throws Exception {
        Path data = temp.resolve("database");
        Path db = Files.createDirectories(data.resolve("db"));
        try (var zip = new ZipInputStream(fixture("database-v1.3.0.zip"))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                assertThat(entry.getName()).isIn("JFSDB.script", "JFSDB.properties", "JFSDB.data");
                Files.copy(zip, db.resolve(entry.getName()));
            }
        }
        verifyNormalization(data);
    }

    @Test
    void restoresNativeFormatTwoBackupThenNormalizesWithoutChangingArchive(@TempDir Path temp)
            throws Exception {
        Path archive = temp.resolve("original.zip");
        try (var source = fixture("backup-v1.3.0.zip")) {
            Files.copy(source, archive);
        }
        byte[] original = Files.readAllBytes(archive);
        Path data = temp.resolve("restored");
        var verification = cli(temp, List.of(), "backup", "verify", "--file", archive.toString());
        assertThat(verification.required("dataFormatVersion").intValue()).isEqualTo(2);
        assertThat(verification.required("applicationVersion").asText()).contains("1.3.0", "3b209fb");
        assertThat(cli(temp, List.of(), "backup", "restore", "--file", archive.toString(),
                "--target-data-dir", data.toString(), "--commit").required("committed").booleanValue()).isTrue();
        verifyNormalization(data);
        assertThat(Files.readAllBytes(archive)).isEqualTo(original);
    }

    private static void verifyNormalization(Path data) throws Exception {
        assertThat(cli(data, List.of(), "database", "status").required("format").intValue()).isEqualTo(2);
        assertReports(data);
        var migration = cli(data, List.of(), "database", "normalize");
        assertThat(migration.required("fromFormat").intValue()).isEqualTo(2);
        assertThat(migration.required("toFormat").intValue()).isEqualTo(3);
        assertThat(Path.of(migration.required("backup").asText())).isRegularFile();
        assertThat(Path.of(migration.required("retainedSource").asText())).isDirectory();
        assertReports(data);
    }

    private static void assertReports(Path data) throws Exception {
        var context = List.of("--company-id", "1", "--year-id", "2");
        for (String report : List.of("general-ledger", "balance-sheet", "income-statement")) {
            var actual = report.equals("general-ledger")
                    ? cli(data, context, report, "--account", "1930") : cli(data, context, report);
            var scope = (ObjectNode) actual.remove("selection");
            assertThat(scope.required("companyId").intValue()).isEqualTo(1);
            assertThat(scope.required("yearId").intValue()).isEqualTo(2);
            try (var expected = fixture(report + ".json")) {
                assertThat(actual).as(report).isEqualTo(JSON.readTree(expected));
            }
        }
    }

    private static ObjectNode cli(Path data, List<String> context, String... command) throws Exception {
        var args = new ArrayList<>(List.of("--data-dir", data.toString(), "--format", "json"));
        args.addAll(context);
        args.addAll(List.of(command));
        var stdout = new StringWriter();
        var stderr = new StringWriter();
        assertThat(BokfriCli.execute(args.toArray(String[]::new), new PrintWriter(stdout, true),
                new PrintWriter(stderr, true))).as("%s: %s", List.of(command), stderr).isZero();
        return (ObjectNode) JSON.readTree(stdout.toString());
    }

    private static InputStream fixture(String name) {
        return Objects.requireNonNull(NativeV130NormalizationTest.class.getResourceAsStream(FIXTURES + name), name);
    }
}
