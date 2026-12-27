package org.fribok.bookkeeping.dataformat;

import org.fribok.bookkeeping.cli.BokfriCli;
import org.fribok.bookkeeping.service.backup.BackupService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSPeriodicInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The full opt-in pipeline on the real v1.0.1 fixture: migrate → format 3 → readable normalized DB. */
@Tag("integration")
class NormalizedMigrationServiceTest {
    private static final String FIXTURE = "/compat/v1.0.1/database-v1.0.1.zip";

    @Test
    void migratesTheFixtureEndToEnd(@TempDir Path tempDir) throws Exception {
        Path data = tempDir.resolve("data");
        extractFixture(data.resolve("db"));

        NormalizedMigrationService.MigrationResult result =
                new NormalizedMigrationService(
                        Clock.fixed(Instant.parse("2026-09-27T08:30:00Z"), ZoneOffset.UTC))
                        .migrate(data);

        assertThat(result.staging().stagingDirectory()).doesNotExist();
        assertThat(result.activation().rollbackArchive()).isRegularFile();
        assertThat(result.activation().retainedSource()).isDirectory();

        DataFormatManager.DataFormatStatus status = DataFormatManager.inspect(data);
        assertThat(status.format()).isEqualTo(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);

        Class.forName("org.hsqldb.jdbcDriver");
        try (var connection = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + data.resolve("db/JFSDB"), "sa", "")) {
            connection.setReadOnly(true);
            try (var statement = connection.createStatement();
                 var count = statement.executeQuery("SELECT COUNT(*) FROM company")) {
                assertThat(count.next()).isTrue();
                assertThat(count.getLong(1)).isGreaterThanOrEqualTo(1);
            }
            assertThat(new AccountPlanCatalogStagingConverter().fingerprintNormalized(connection))
                    .isEqualTo(result.staging().accountPlanCatalog().sourceFingerprint());
            try (var statement = connection.createStatement();
                 var count = statement.executeQuery("SELECT COUNT(*) FROM account_plan_catalog")) {
                assertThat(count.next()).isTrue();
                assertThat(count.getLong(1)).isEqualTo(result.staging().accountPlanCatalog().plans());
            }
            try (var statement = connection.createStatement();
                 var legacyTables = statement.executeQuery("SELECT COUNT(*) FROM "
                         + "INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME LIKE 'TBL_%'")) {
                assertThat(legacyTables.next()).isTrue();
                assertThat(legacyTables.getLong(1)).isZero();
            }
            try (var columns = connection.getMetaData().getColumns(null, null, "%", "%")) {
                while (columns.next()) {
                    assertThat(columns.getInt("DATA_TYPE"))
                            .as(columns.getString("TABLE_NAME"))
                            .isNotEqualTo(java.sql.Types.JAVA_OBJECT);
                }
            }
            try (var statement = connection.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    @Test
    void changedCompanyDetailsAfterSwapKeepRecoveryArtifactsAndBlockOpen(@TempDir Path data) throws Exception {
        extractFixture(data.resolve("db"));
        var clock = Clock.fixed(Instant.parse("2026-09-27T08:30:00Z"), ZoneOffset.UTC);
        Path active = data.toAbsolutePath().normalize().resolve("db");
        var sourceHashes = new AtomicReference<Map<String, String>>();
        var activation = new NormalizedActivationService(clock, (from, to) -> {
            if (from.equals(active)) {
                sourceHashes.set(NormalizedCatalogRecoveryService.catalogHashes(from));
            }
            Files.move(from, to);
            if (to.equals(active)) {
                try (var connection = DriverManager.getConnection("jdbc:hsqldb:file:" + active.resolve("JFSDB")
                        + ";ifexists=true;shutdown=true", "sa", ""); var sql = connection.createStatement()) {
                    sql.executeUpdate("UPDATE company SET email='post-swap-change@example.invalid'");
                } catch (java.sql.SQLException failure) {
                    throw new IOException("Could not inject a company-details mismatch", failure);
                }
            }
        });
        assertThatThrownBy(() -> new NormalizedMigrationService(clock, activation).migrate(data))
                .isInstanceOf(IOException.class).hasMessageContaining("Activated catalog verification failed")
                .hasCauseInstanceOf(IOException.class)
                .satisfies(failure -> assertThat(failure.getCause()).hasMessageContaining("company-details"));
        var recovery = MigrationRecoveryInspector.inspect(data);
        assertThat(recovery.stagingDirectories()).hasSize(1);
        assertThat(recovery.retainedSourceDirectories()).hasSize(1);
        assertThat(recovery.activeDatabaseExists()).isTrue();
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireOpenable(data))
                .hasMessageContaining("ACTIVE_DATABASE_WITH_LEFTOVERS");
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(recovery.retainedSourceDirectories().getFirst()))
                .isEqualTo(sourceHashes.get());
        Path archive = data.resolve("backups/bokfri-before-normalized-20260927-083000-000.zip");
        Path rollback = data.resolve("rollback-test-copy");
        NormalizedCatalogRecoveryService.extractCatalog(archive, rollback);
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(rollback)).isEqualTo(sourceHashes.get());
        assertThat(active.resolve("JFSDB.lck")).doesNotExist();
    }

    @Test
    void recoversActivationRollbackZipInSeparateDirectoryWithoutChangingActiveData(@TempDir Path tempDir)
            throws Exception {
        Path active = tempDir.resolve("active");
        extractFixture(active.resolve("db"));
        var result = new NormalizedMigrationService(Clock.systemUTC()).migrate(active);
        Path archive = result.activation().rollbackArchive();
        String archiveBefore = NormalizedCatalogRecoveryService.sha256(archive);
        var activeBefore = NormalizedCatalogRecoveryService.catalogHashes(active.resolve("db"));
        var retainedBefore = NormalizedCatalogRecoveryService.catalogHashes(result.activation().retainedSource());

        Path isolated = Files.createDirectory(tempDir.resolve("recovered"));
        NormalizedCatalogRecoveryService.extractCatalog(archive, isolated.resolve("db"));
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(isolated.resolve("db")))
                .isEqualTo(retainedBefore);
        try (var db = DriverManager.getConnection("jdbc:hsqldb:file:" + isolated.resolve("db/JFSDB")
                + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(DataFormatManager.detect(db)).isEqualTo(DataFormatManager.LEGACY_DATA_FORMAT_VERSION);
            assertThat(new AccountingCoreStagingConverter().fingerprintLegacy(db))
                    .isEqualTo(result.staging().conversion().sourceFingerprint());
        }
        assertThat(NormalizedCatalogRecoveryService.sha256(archive)).isEqualTo(archiveBefore);
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(active.resolve("db"))).isEqualTo(activeBefore);
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(result.activation().retainedSource()))
                .isEqualTo(retainedBefore);
    }

    @Test
    void restoresHistoricalFullBackupAndMigratesInASeparateDirectory(@TempDir Path tempDir)
            throws Exception {
        Path archive = tempDir.resolve("v1.0.1.zip");
        try (InputStream input = getClass().getResourceAsStream("/compat/v1.0.1/backup-v1.0.1.zip")) {
            if (input == null) throw new IOException("Missing historical full backup fixture");
            Files.copy(input, archive);
        }
        var originalArchive = Files.readAllBytes(archive);
        Path restored = tempDir.resolve("restored");
        var backups = new BackupService(restored);
        assertThat(backups.verify(archive).legacy()).isTrue();
        backups.restore(archive, restored, false, false);
        assertThat(restored).doesNotExist();
        backups.restore(archive, restored, false, true);

        Path reference = tempDir.resolve("direct-fixture");
        extractFixture(reference.resolve("db"));
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(restored.resolve("db")))
                .isEqualTo(NormalizedCatalogRecoveryService.catalogHashes(reference.resolve("db")));
        var migration = new NormalizedMigrationService(Clock.systemUTC());
        var result = migration.migrate(restored);
        var direct = migration.migrate(reference);
        assertThat(result.activation().retainedSource()).isDirectory();
        assertThat(result.activation().rollbackArchive()).isRegularFile();
        assertThat(DataFormatManager.inspect(restored).format()).isEqualTo(3);
        try (var db = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + restored.resolve("db/JFSDB") + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(new AccountingCoreStagingConverter().fingerprintNormalized(db))
                    .isEqualTo(direct.staging().durableFingerprint());
        }
        assertThat(Files.readAllBytes(archive)).isEqualTo(originalArchive);
    }

    @Test
    void rejectsInterruptedStagingBeforeOpeningOrUpgradingTheSource(@TempDir Path tempDir) throws Exception {
        Path data = tempDir.resolve("data");
        extractFixture(data.resolve("db"));
        var original = NormalizedCatalogRecoveryService.catalogHashes(data.resolve("db"));
        Path staging = Files.createDirectories(data.resolve(".bokfri-normalized-staging-old"));
        Path marker = Files.writeString(staging.resolve("marker"), "preserve interrupted state");

        assertThatThrownBy(() -> new NormalizedMigrationService(Clock.systemUTC()).migrate(data))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Unresolved normalized database migration state");
        var output = new StringWriter();
        var error = new StringWriter();
        int code = BokfriCli.execute(new String[]{"--data-dir", data.toString(), "--format", "json",
                "database", "normalize"}, new PrintWriter(output, true), new PrintWriter(error, true));
        assertThat(code).isEqualTo(1);
        assertThat(error.toString()).contains("Unresolved normalized database migration state");
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(data.resolve("db"))).isEqualTo(original);
        assertThat(data.resolve("backups")).doesNotExist();
        assertThat(marker).hasContent("preserve interrupted state");
    }

    @Test
    void earlierNormalizedCatalogIsNotSilentlyUpgradedOrSeeded(@TempDir Path tempDir) throws Exception {
        Path data = tempDir.resolve("older-normalized");
        Files.createDirectories(data.resolve("db"));
        String url = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB");
        Class.forName("org.hsqldb.jdbcDriver");
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection,
                    NormalizedSchemaMigrations.load().subList(0, 18));
            DataFormatManager.recordVersion(connection, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
            try (var statement = connection.createStatement()) { statement.execute("SHUTDOWN"); }
        }
        try (var runtime = org.fribok.bookkeeping.cli.BokfriRuntime.open(data)) {
            assertThat(runtime.isNormalized()).isTrue();
            assertThat(runtime.getCompanies()).isEmpty();
        }
        var output = new java.io.StringWriter();
        var error = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(new String[]{"--data-dir", data.toString(),
                "--format", "json", "database", "normalize"}, new java.io.PrintWriter(output, true),
                new java.io.PrintWriter(error, true));
        assertThat(code).as(error.toString()).isZero();
        assertThat(output.toString()).contains("\"normalized\":false").doesNotContain("accountPlanCatalog");
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            try (var tables = connection.getMetaData().getTables(null, "PUBLIC", "ACCOUNT_PLAN_CATALOG", null)) {
                assertThat(tables.next()).isFalse();
            }
            try (var statement = connection.createStatement();
                 var history = statement.executeQuery("SELECT MAX(version) FROM bokfri_schema_history")) {
                assertThat(history.next()).isTrue();
                assertThat(history.getInt(1)).isEqualTo(18);
            }
            try (var statement = connection.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    @Test
    void explicitFormatTwoAndUnmarkedSourceProduceSameAccounting(@TempDir Path temp) throws Exception {
        Path legacy = temp.resolve("unmarked");
        Path marked = temp.resolve("format-two");
        extractFixture(legacy.resolve("db"));
        extractFixture(marked.resolve("db"));
        HsqlEngineMigrationService.migrateIfRequired(marked);
        DataMigrationService.migrate(marked);
        assertThat(DataFormatManager.inspect(marked).format()).isEqualTo(2);

        var service = new NormalizedMigrationService(Clock.systemUTC());
        var expected = service.migrate(legacy).staging();
        var actual = service.migrate(marked).staging();
        assertThat(actual.durableFingerprint()).isEqualTo(expected.durableFingerprint());
        assertThat(actual.durableAccountPlanCatalogFingerprint())
                .isEqualTo(expected.durableAccountPlanCatalogFingerprint());
    }

    @Test
    void unsupportedPeriodicSubtypeRefusesActivationWithoutReplacingSource(@TempDir Path data) throws Exception {
        assertUnsupportedPeriodicSource(data, SSCreditInvoice.forPersistence(), "invoice subtype",
                invoice -> assertThat(invoice).isInstanceOf(SSCreditInvoice.class));
    }

    @Test
    void nestedCorrectionGraphRefusesActivationWithoutReplacingSource(@TempDir Path data) throws Exception {
        var invoice = SSInvoice.forPersistence();
        var correction = new SSVoucher(41, java.time.LocalDate.of(2010, 3, 10));
        var original = new SSVoucher(40, java.time.LocalDate.of(2010, 3, 9));
        original.setDescription("Original linked voucher");
        correction.setCorrects(original);
        original.setCorrectedBy(correction);
        invoice.setVoucher(correction);
        assertUnsupportedPeriodicSource(data, invoice, "correction-linked voucher", stored -> {
            var voucher = stored.getStoredVoucher();
            assertThat(voucher.getNumber()).isEqualTo(41);
            assertThat(voucher.getCorrects().getNumber()).isEqualTo(40);
            assertThat(voucher.getCorrects().getDescription()).isEqualTo("Original linked voucher");
            assertThat(voucher.getCorrects().getCorrectedBy()).isSameAs(voucher);
        });
    }

    private static void assertUnsupportedPeriodicSource(Path data, SSInvoice template, String message,
            Consumer<SSInvoice> verifyTemplate) throws Exception {
        extractFixture(data.resolve("db"));
        HsqlEngineMigrationService.migrateIfRequired(data);
        String url = "jdbc:hsqldb:file:" + data.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
        var periodic = new SSPeriodicInvoice();
        periodic.setNumber(987654);
        periodic.setTemplate(template);
        try (var db = DriverManager.getConnection(url, "sa", "");
                var insert = db.prepareStatement("INSERT INTO tbl_periodicinvoice (number,periodicinvoice,companyid) "
                        + "SELECT ?,?,MIN(id) FROM tbl_company")) {
            insert.setInt(1, periodic.getNumber());
            insert.setObject(2, periodic);
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
        assertThatThrownBy(() -> new NormalizedMigrationService(Clock.systemUTC()).migrate(data))
                .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("PERIODIC_SNAPSHOT_UNSUPPORTED").hasMessageContaining(message);
        assertThat(MigrationRecoveryInspector.inspect(data).kind())
                .isEqualTo(MigrationRecoveryInspector.RecoveryKind.CLEAN);
        assertThat(data.resolve("db/JFSDB.lck")).doesNotExist();
        try (var db = DriverManager.getConnection(url, "sa", "");
                var statement = db.prepareStatement("SELECT periodicinvoice FROM tbl_periodicinvoice WHERE number=?")) {
            assertThat(DataFormatManager.detect(db)).isEqualTo(DataFormatManager.LEGACY_DATA_FORMAT_VERSION);
            statement.setInt(1, periodic.getNumber());
            try (var rows = statement.executeQuery()) {
                assertThat(rows.next()).isTrue();
                var stored = (SSPeriodicInvoice) rows.getObject(1);
                verifyTemplate.accept(stored.getStoredTemplate());
                assertThat(rows.next()).isFalse();
            }
        }
    }

    private static void extractFixture(Path destination) throws IOException {
        Files.createDirectories(destination);
        try (InputStream input = NormalizedMigrationServiceTest.class.getResourceAsStream(FIXTURE)) {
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
