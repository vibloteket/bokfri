package org.fribok.bookkeeping.dataformat;

import org.fribok.bookkeeping.service.spreadsheet.AccountPlanSpreadsheetService;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSUnit;
import se.swedsoft.bookkeeping.importexport.util.SSImportException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Prepares a new, empty format-3 catalog independently of legacy or normal startup. */
public final class FreshNormalizedCatalogService {
    private static final List<String> WORKBOOKS = List.of(
            "BAS-2026---Aktiebolag.xlsx",
            "BAS-2026---Ekonomisk-forening.xlsx",
            "BAS-2026---Enskild-firma-K1.xlsx",
            "BAS-2026---Enskild-firma-ej-K1.xlsx",
            "BAS-2026---Handelsbolag-och-kommanditbolag.xlsx",
            "BAS-2026---Ideell-forening-stiftelse-och-trossamfund.xlsx");

    private final Clock clock;

    public FreshNormalizedCatalogService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Creates and verifies a catalog in a new staging directory under an existing parent.
     * The destination must not exist, even if empty. No active catalog is opened or replaced.
     * The caller must exclusively own the staging location and never activate it if this method
     * throws. If an error occurs after claiming the directory, it is retained for inspection.
     */
    public void prepare(Path stagingDirectory) throws IOException, SQLException {
        Path staging = stagingDirectory.toAbsolutePath().normalize();
        if (staging.toString().contains(";")) {
            throw new IOException("HSQLDB staging path cannot contain a semicolon: " + staging);
        }
        var migrations = NormalizedSchemaMigrations.load();
        var plans = readBundledPlans();
        Files.createDirectory(staging);
        Path db = Files.createDirectory(staging.resolve("db")).resolve("JFSDB");
        String url = "jdbc:hsqldb:file:" + db + ";shutdown=true";
        var runner = new SchemaMigrationRunner(clock);
        var catalogVerifier = new AccountPlanCatalogStagingConverter();
        var coreVerifier = new AccountingCoreStagingConverter();
        SemanticFingerprint expectedPlans;
        SemanticFingerprint expectedCore;
        try (Connection connection = DriverManager.getConnection(url, "sa", "")) {
            connection.setAutoCommit(false);
            runner.migrate(connection, migrations);
            var catalog = new NormalizedAccountPlanCatalogStore(connection);
            for (var plan : plans) {
                catalog.addAccountPlan(plan);
            }
            seedLookups(connection);
            expectedPlans = catalogVerifier.fingerprintNormalized(connection);
            expectedCore = coreVerifier.fingerprintNormalized(connection);
            connection.commit();
        }
        try (Connection connection = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            connection.setAutoCommit(false);
            if (runner.validateInstalled(connection, migrations).size() != migrations.size()
                    || !expectedPlans.equals(catalogVerifier.fingerprintNormalized(connection))
                    || !expectedCore.equals(coreVerifier.fingerprintNormalized(connection))) {
                throw new SQLException("Fresh normalized catalog failed verification after reopen");
            }
            DataFormatManager.recordVersion(connection, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
        }
    }

    private static List<SSAccountPlan> readBundledPlans() throws IOException {
        var reader = new AccountPlanSpreadsheetService();
        var plans = new ArrayList<SSAccountPlan>();
        for (String file : WORKBOOKS) {
            String resource = "/account/default/" + file;
            try (var input = FreshNormalizedCatalogService.class.getResourceAsStream(resource)) {
                if (input == null) {
                    throw new IOException("Missing bundled account plan: " + resource);
                }
                plans.add(reader.read(input));
            } catch (SSImportException failure) {
                throw new IOException("Invalid bundled account plan: " + resource, failure);
            }
        }
        return plans;
    }

    private static void seedLookups(Connection connection) throws SQLException {
        try (var insert = connection.prepareStatement(
                "INSERT INTO currency (code,description,exchange_rate) VALUES (?,?,?)")) {
            for (var currency : SSCurrency.getDefaultCurrencies()) {
                insert.setString(1, currency.getName());
                insert.setString(2, currency.getDescription());
                insert.setBigDecimal(3, currency.getExchangeRate());
                insert.executeUpdate();
            }
        }
        seedNames(connection, "unit_definition", SSUnit.getDefaultUnits(),
                SSUnit::getName, SSUnit::getDescription);
        seedNames(connection, "payment_term", SSPaymentTerm.getDefaultPaymentTerms(),
                SSPaymentTerm::getName, SSPaymentTerm::getDescription);
        seedNames(connection, "delivery_term", SSDeliveryTerm.getDefaultDeliveryTerms(),
                SSDeliveryTerm::getName, SSDeliveryTerm::getDescription);
        seedNames(connection, "delivery_way", SSDeliveryWay.getDefaultDeliveryWays(),
                SSDeliveryWay::getName, SSDeliveryWay::getDescription);
    }

    private static <T> void seedNames(Connection connection, String table, List<T> defaults,
            Function<T, String> name, Function<T, String> description) throws SQLException {
        // The identifier comes from the fixed schema table names above, not caller input.
        try (var insert = connection.prepareStatement(
                "INSERT INTO " + table + " (name,description) VALUES (?,?)")) {
            for (T value : defaults) {
                insert.setString(1, name.apply(value));
                insert.setString(2, description.apply(value));
                insert.executeUpdate();
            }
        }
    }
}
