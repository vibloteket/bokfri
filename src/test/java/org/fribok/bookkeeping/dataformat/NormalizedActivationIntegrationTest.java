package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** End-to-end: v1.0.1 fixture → staging → activation → reopened normalized catalog is functional. */
@Tag("integration")
class NormalizedActivationIntegrationTest {
    private static final String FIXTURE = "/compat/v1.0.1/database-v1.0.1.zip";

    @Test
    void activatesARealConvertedFixtureAndReopensIt(@TempDir Path tempDir) throws Exception {
        Path data = tempDir.resolve("data");
        extractFixture(data.resolve("db"));
        HsqlEngineMigrationService.migrateIfRequired(data);

        Class.forName("org.hsqldb.jdbcDriver");
        AccountingCoreStagingCatalogService.StagingCatalogResult staged;
        try (Connection legacy = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + data.resolve("db/JFSDB"), "sa", "")) {
            legacy.setAutoCommit(false);
            staged = new AccountingCoreStagingCatalogService(
                    Clock.fixed(Instant.parse("2026-09-26T15:10:00Z"), ZoneOffset.UTC))
                    .create(data, legacy);
            legacy.rollback();
            // HSQLDB caches file catalogs per path in the JVM; shut down the source catalog so
            // reopening the same path after activation reads the normalized files from disk.
            try (var statement = legacy.createStatement()) { statement.execute("SHUTDOWN"); }
        }

        assertThat(DataFormatManager.inspect(data).format()).isEqualTo(DataFormatManager.LEGACY_DATA_FORMAT_VERSION);
        assertThat(DataFormatManager.inspect(staged.stagingDirectory()).format())
                .isEqualTo(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);

        NormalizedActivationService.ActivationResult activated =
                new NormalizedActivationService(
                        Clock.fixed(Instant.parse("2026-09-26T15:11:00Z"), ZoneOffset.UTC))
                        .activate(data, staged.stagingDirectory());

        try (Connection normalized = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + data.resolve("db/JFSDB"), "sa", "")) {
            normalized.setReadOnly(true);
            // No migration-service finalization ran after the directory move.
            assertThat(DataFormatManager.detect(normalized))
                    .isEqualTo(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
            try (var statement = normalized.createStatement();
                 var tables = statement.executeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                         + "WHERE TABLE_SCHEMA='PUBLIC' AND TABLE_NAME='COMPANY'")) {
                assertThat(tables.next()).isTrue();
                assertThat(tables.getLong(1)).isEqualTo(1);
            }
            try (var statement = normalized.createStatement();
                 var count = statement.executeQuery("SELECT COUNT(*) FROM company")) {
                assertThat(count.next()).isTrue();
                assertThat(count.getLong(1)).isGreaterThanOrEqualTo(1);
            }
            try (var columns = normalized.getMetaData().getColumns(null, null, "%", "%")) {
                while (columns.next()) {
                    assertThat(columns.getInt("DATA_TYPE"))
                            .as(columns.getString("TABLE_NAME") + "." + columns.getString("COLUMN_NAME"))
                            .isNotEqualTo(java.sql.Types.JAVA_OBJECT);
                }
            }
            try (var statement = normalized.createStatement()) { statement.execute("SHUTDOWN"); }
        }

        assertThat(activated.rollbackArchive()).isRegularFile();
        assertThat(activated.retainedSource().resolve("JFSDB.script")).isRegularFile();
        assertThat(staged.stagingDirectory()).doesNotExist();
    }

    @Test
    void processDeathBetweenMovesLeavesRecoverableLegacyCatalog(@TempDir Path data) throws Exception {
        verifyInterruptedSwap(data, false);
    }

    @Test
    void processDeathAfterSecondMoveLeavesVerifiedNormalizedCatalog(@TempDir Path data) throws Exception {
        verifyInterruptedSwap(data, true);
    }

    private static void verifyInterruptedSwap(Path data, boolean afterSwap) throws Exception {
        extractFixture(data.resolve("db"));
        HsqlEngineMigrationService.migrateIfRequired(data);
        Clock clock = Clock.systemUTC();
        AccountingCoreStagingCatalogService.StagingCatalogResult staged;
        var converter = new AccountingCoreStagingConverter();
        SemanticFingerprint original;
        try (var source = DriverManager.getConnection("jdbc:hsqldb:file:" + data.resolve("db/JFSDB")
                + ";ifexists=true;shutdown=true", "sa", "")) {
            source.setAutoCommit(false);
            original = converter.fingerprintLegacy(source);
            staged = new AccountingCoreStagingCatalogService(clock).create(data, source);
            source.rollback();
        }
        var sourceHashes = NormalizedCatalogRecoveryService.catalogHashes(data.resolve("db"));
        Path log = data.resolve("interrupt.log");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), InterruptedActivation.class.getName(),
                data.toString(), staged.stagingDirectory().toString(), Boolean.toString(afterSwap))
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertThat(process.waitFor(30, TimeUnit.SECONDS)).as("activation subprocess finished").isTrue();
            assertThat(process.exitValue()).as(Files.readString(log)).isEqualTo(71);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                assertThat(process.waitFor(10, TimeUnit.SECONDS)).isTrue();
            }
        }
        var state = MigrationRecoveryInspector.inspect(data);
        assertThat(state.kind()).isEqualTo(afterSwap
                ? MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_WITH_LEFTOVERS
                : MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_MISSING_SOURCE_RETAINED);
        assertThat(state.stagingDirectories()).containsExactly(staged.stagingDirectory());
        assertThat(state.retainedSourceDirectories()).hasSize(1);
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireClean(data))
                .isInstanceOf(IOException.class).hasMessageContaining(state.kind().name());
        Path retained = state.retainedSourceDirectories().getFirst();
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(retained)).isEqualTo(sourceHashes);
        Path archive;
        try (var files = Files.list(data.resolve("backups"))) {
            var archives = files.filter(path -> path.getFileName().toString()
                    .matches("bokfri-before-normalized-.*[.]zip")).toList();
            assertThat(archives).hasSize(1);
            archive = archives.getFirst();
        }
        String archiveBefore = NormalizedCatalogRecoveryService.sha256(archive);
        Path recovered = data.resolve("isolated-recovery");
        NormalizedCatalogRecoveryService.extractCatalog(archive, recovered);
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(recovered)).isEqualTo(sourceHashes);
        try (var db = DriverManager.getConnection("jdbc:hsqldb:file:" + recovered.resolve("JFSDB")
                + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(original.differences(converter.fingerprintLegacy(db))).isEmpty();
        }
        assertThat(NormalizedCatalogRecoveryService.sha256(archive)).isEqualTo(archiveBefore);
        try (var source = DriverManager.getConnection("jdbc:hsqldb:file:" + retained.resolve("JFSDB")
                + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(original.differences(converter.fingerprintLegacy(source))).isEmpty();
        }
        if (!afterSwap) assertThat(data.resolve("db")).doesNotExist();
        Path normalized = afterSwap ? data.resolve("db/JFSDB") : staged.database();
        try (var db = DriverManager.getConnection("jdbc:hsqldb:file:" + normalized
                + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(DataFormatManager.detect(db)).isEqualTo(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
            assertThat(staged.conversion().destinationFingerprint()
                    .differences(converter.fingerprintNormalized(db))).isEmpty();
        }
    }

    public static final class InterruptedActivation {
        public static void main(String[] args) throws IOException {
            Path data = Path.of(args[0]);
            Path staging = Path.of(args[1]);
            Path active = data.resolve("db");
            boolean afterSwap = Boolean.parseBoolean(args[2]);
            new NormalizedActivationService(Clock.systemUTC(), (from, to) -> {
                Files.move(from, to);
                if (afterSwap ? to.equals(active) : from.equals(active)) {
                    Runtime.getRuntime().halt(71); // Skip all migration cleanup and shutdown hooks.
                }
            }).activate(data, staging);
            throw new AssertionError("Expected abrupt termination");
        }
    }

    private static void extractFixture(Path destination) throws IOException {
        Files.createDirectories(destination);
        try (InputStream input = NormalizedActivationIntegrationTest.class
                .getResourceAsStream(FIXTURE)) {
            if (input == null) throw new IOException("Missing fixture " + FIXTURE);
            try (ZipInputStream zip = new ZipInputStream(input)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.isDirectory() || entry.getName().startsWith("META-INF/")) continue;
                    Path target = destination.resolve(entry.getName()).normalize();
                    if (!target.getParent().equals(destination)) {
                        throw new IOException("Fixture entry escapes destination");
                    }
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
