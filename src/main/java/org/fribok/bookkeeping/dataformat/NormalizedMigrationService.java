package org.fribok.bookkeeping.dataformat;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Objects;

/**
 * The complete opt-in normalized migration pipeline.
 *
 * <p>Order: recovery-state rejection, engine upgrade check, staging creation with all converters
 * and fingerprint verification, format marking in staging, then activation with rollback artifacts.
 * The caller must hold exclusive application ownership of the data directory; this service never
 * runs during normal startup yet.
 */
public final class NormalizedMigrationService {
    private final Clock clock;

    public NormalizedMigrationService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public MigrationResult migrate(Path dataDirectory) throws IOException, SQLException {
        Path data = dataDirectory.toAbsolutePath().normalize();
        MigrationRecoveryInspector.requireClean(data);
        try {
            Class.forName("org.hsqldb.jdbcDriver");
            HsqlEngineMigrationService.migrateIfRequired(data);
        } catch (ClassNotFoundException exception) {
            throw new IOException("HSQLDB driver is unavailable", exception);
        }

        Path database = data.resolve("db/JFSDB");
        AccountingCoreStagingCatalogService.StagingCatalogResult staged;
        try (Connection legacy = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + database + ";ifexists=true;shutdown=true", "sa", "")) {
            legacy.setAutoCommit(false);
            int format = DataFormatManager.detect(legacy);
            if (format > DataFormatManager.CURRENT_DATA_FORMAT_VERSION) {
                throw new IOException("Database format " + format + " is newer than supported");
            }
            staged = new AccountingCoreStagingCatalogService(clock).create(data, legacy);
            legacy.rollback();
            // HSQLDB caches file catalogs per path in the JVM; shut down the source so the
            // activation swap is followed by a clean reopen of the normalized catalog.
            try (var statement = legacy.createStatement()) { statement.execute("SHUTDOWN"); }
        }

        NormalizedActivationService.ActivationResult activated =
                new NormalizedActivationService(clock).activate(data, staged.stagingDirectory(),
                        () -> verifyActivatedCatalog(database, staged));
        return new MigrationResult(staged, activated, clock.instant());
    }

    private static void verifyActivatedCatalog(Path database,
            AccountingCoreStagingCatalogService.StagingCatalogResult staged) throws IOException {
        try (Connection normalized = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + database + ";ifexists=true;shutdown=true", "sa", "")) {
            normalized.setReadOnly(true);
            if (DataFormatManager.detect(normalized) != DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new IOException("Activated catalog is missing the normalized format marker");
            }
            SemanticFingerprint reopened =
                    new AccountingCoreStagingConverter().fingerprintNormalized(normalized);
            var differences = staged.conversion().destinationFingerprint().differences(reopened);
            if (!differences.isEmpty()) {
                throw new IOException("Activated catalog fingerprint mismatch: "
                        + String.join("; ", differences));
            }
            SemanticFingerprint reopenedCatalog = new AccountPlanCatalogStagingConverter()
                    .fingerprintNormalized(normalized);
            var catalogDifferences = staged.accountPlanCatalog().destinationFingerprint().differences(reopenedCatalog);
            if (!catalogDifferences.isEmpty()) {
                throw new IOException("Activated account-plan catalogue fingerprint mismatch: "
                        + String.join("; ", catalogDifferences));
            }
        } catch (SQLException failure) {
            throw new IOException("Could not read the activated catalog", failure);
        }
    }

    public record MigrationResult(AccountingCoreStagingCatalogService.StagingCatalogResult staging,
                                  NormalizedActivationService.ActivationResult activation,
                                  java.time.Instant completedAt) {}
}
