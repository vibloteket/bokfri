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
    private final NormalizedActivationService activation;

    public NormalizedMigrationService(Clock clock) {
        this(clock, new NormalizedActivationService(clock));
    }

    NormalizedMigrationService(Clock clock, NormalizedActivationService activation) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.activation = Objects.requireNonNull(activation, "activation");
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
            if (format > DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION) {
                throw new IOException("Database format " + format + " is newer than supported");
            }
            staged = new AccountingCoreStagingCatalogService(clock).create(data, legacy);
            legacy.rollback();
            // HSQLDB caches file catalogs per path in the JVM; shut down the source so the
            // activation swap is followed by a clean reopen of the normalized catalog.
            try (var statement = legacy.createStatement()) { statement.execute("SHUTDOWN"); }
        }

        NormalizedActivationService.ActivationResult activated =
                activation.activate(data, staged.stagingDirectory(),
                        () -> verifyActivatedCatalog(database, staged));
        return new MigrationResult(staged, activated, clock.instant());
    }

    private void verifyActivatedCatalog(Path database,
            AccountingCoreStagingCatalogService.StagingCatalogResult staged) throws IOException {
        try (Connection normalized = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + database + ";ifexists=true;shutdown=true", "sa", "")) {
            normalized.setReadOnly(true);
            if (DataFormatManager.detect(normalized) != DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new IOException("Activated catalog is missing the normalized format marker");
            }
            var migrations = NormalizedSchemaMigrations.load();
            if (new SchemaMigrationRunner(clock).validateInstalled(normalized, migrations).size() != migrations.size()) {
                throw new IOException("Activated catalog is missing part of the normalized schema history");
            }
            verifyFingerprint(staged.durableFingerprint(),
                    new AccountingCoreStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableCompanyDetailsFingerprint(),
                    new CompanyDetailsStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableAccountingDimensionsFingerprint(),
                    new AccountingDimensionsStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableAccountingTemplatesFingerprint(),
                    new AccountingTemplatesStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableCustomerRegisterFingerprint(),
                    new CustomerRegisterStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableSupplierRegisterFingerprint(),
                    new SupplierRegisterStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableProductRegisterFingerprint(),
                    new ProductRegisterStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableCustomerInvoiceFingerprint(),
                    new CustomerInvoiceStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableCustomerCreditInvoiceFingerprint(),
                    new CustomerCreditInvoiceStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durablePeriodicInvoiceFingerprint(),
                    new PeriodicInvoiceStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durablePaymentFingerprint(),
                    new PaymentStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableSupplierInvoiceFingerprint(),
                    new SupplierInvoiceStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableSupplierCreditInvoiceFingerprint(),
                    new SupplierCreditInvoiceStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableSaleDocumentFingerprint(),
                    new SaleDocumentStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durablePurchaseOrderFingerprint(),
                    new PurchaseOrderStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableStockDocumentFingerprint(),
                    new StockDocumentStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableOwnReportFingerprint(),
                    new OwnReportStagingConverter().fingerprintNormalized(normalized));
            verifyFingerprint(staged.durableAccountPlanCatalogFingerprint(),
                    new AccountPlanCatalogStagingConverter().fingerprintNormalized(normalized));
        } catch (SQLException failure) {
            throw new IOException("Could not read the activated catalog", failure);
        }
    }

    private static void verifyFingerprint(SemanticFingerprint verified, SemanticFingerprint reopened)
            throws IOException {
        var differences = verified.differences(reopened);
        if (!differences.isEmpty()) {
            throw new IOException("Activated catalog fingerprint mismatch: " + String.join("; ", differences));
        }
    }

    public record MigrationResult(AccountingCoreStagingCatalogService.StagingCatalogResult staging,
                                  NormalizedActivationService.ActivationResult activation,
                                  java.time.Instant completedAt) {}
}
