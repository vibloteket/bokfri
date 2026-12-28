package org.fribok.bookkeeping.dataformat;

import org.fribok.bookkeeping.service.spreadsheet.AccountPlanSpreadsheetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Types;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class FreshNormalizedCatalogServiceTest {
    @TempDir Path temp;
    private final FreshNormalizedCatalogService service = new FreshNormalizedCatalogService(Clock.systemUTC());

    @Test
    void createsOnlyNormalizedSchemaAndExactBundledDefaultsAfterReopen() throws Exception {
        Path staging = temp.resolve("staging");
        var field = SSDB.class.getDeclaredField("iConnection");
        field.setAccessible(true);
        var legacy = SSDB.getInstance();
        var saved = field.get(legacy);
        field.set(legacy, Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                }));
        try {
            service.prepare(staging);
            assertThat(staging.resolve("db/JFSDB.lck")).doesNotExist();
            String url = "jdbc:hsqldb:file:" + staging.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
            try (var connection = DriverManager.getConnection(url, "sa", "")) {
                assertThat(DataFormatManager.detect(connection)).isEqualTo(3);
                assertThat(new SchemaMigrationRunner(Clock.systemUTC())
                        .validateInstalled(connection, NormalizedSchemaMigrations.load()))
                        .hasSize(NormalizedSchemaMigrations.load().size());
                assertNoLegacySchema(connection);
                assertPlans(new NormalizedAccountPlanCatalogStore(connection).getAccountPlans());
                assertLookups(new NormalizedRegisterStore(connection));
                try (var store = new NormalizedAccountingStore(connection, Clock.systemUTC())) {
                    assertThat(store.getCompanies()).isEmpty();
                }
            }
        } finally {
            field.set(legacy, saved);
        }
        byte[] script = Files.readAllBytes(staging.resolve("db/JFSDB.script"));
        assertThatThrownBy(() -> service.prepare(staging)).isInstanceOf(FileAlreadyExistsException.class);
        assertThat(staging.resolve("db/JFSDB.script")).hasBinaryContent(script);
    }

    @Test
    void refusesToTouchExistingDestinationWithPartialCatalogFiles() throws Exception {
        Path existing = Files.createDirectory(temp.resolve("staging"));
        Path db = Files.createDirectory(existing.resolve("db"));
        Path sentinel = Files.writeString(db.resolve("JFSDB.script"), "not an empty destination");
        assertThatThrownBy(() -> service.prepare(existing)).isInstanceOf(FileAlreadyExistsException.class);
        assertThat(sentinel).hasContent("not an empty destination");
        assertThat(db).isDirectoryContaining(path -> path.equals(sentinel));
        try (var files = Files.list(db)) {
            assertThat(files.toList()).containsExactly(sentinel);
        }
    }

    @Test
    void installsVerifiedCatalogWithoutTouchingOtherFiles() throws Exception {
        Path sentinel = Files.writeString(temp.resolve("database.config"), "keep this");
        Path db = service.install(temp);
        assertThat(db).isEqualTo(temp.resolve("db"));
        assertThat(sentinel).hasContent("keep this");
        assertThat(MigrationRecoveryInspector.inspect(temp).kind())
                .isEqualTo(MigrationRecoveryInspector.RecoveryKind.CLEAN);
        assertThat(db.resolve("JFSDB.lck")).doesNotExist();
        try (var connection = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + db.resolve("JFSDB") + ";ifexists=true;shutdown=true", "sa", "")) {
            assertThat(DataFormatManager.detect(connection)).isEqualTo(3);
            assertNoLegacySchema(connection);
            assertPlans(new NormalizedAccountPlanCatalogStore(connection).getAccountPlans());
            assertLookups(new NormalizedRegisterStore(connection));
            try (var store = new NormalizedAccountingStore(connection, Clock.systemUTC())) {
                assertThat(store.getCompanies()).isEmpty();
            }
        }
        var before = NormalizedCatalogRecoveryService.catalogHashes(db);
        assertThatThrownBy(() -> service.install(temp)).isInstanceOf(FileAlreadyExistsException.class);
        assertThat(NormalizedCatalogRecoveryService.catalogHashes(db)).isEqualTo(before);
    }

    @Test
    void refusesToReplaceExistingPartialCatalogOrIgnoreMigrationArtifacts() throws Exception {
        Path db = Files.createDirectory(temp.resolve("db"));
        Path sentinel = Files.writeString(db.resolve("JFSDB.script"), "unfinished catalog");
        assertThatThrownBy(() -> service.install(temp)).isInstanceOf(FileAlreadyExistsException.class);
        assertThat(sentinel).hasContent("unfinished catalog");
        Path other = Files.createDirectory(temp.resolve("other"));
        Path staging = Files.createDirectory(other.resolve(MigrationRecoveryInspector.NORMALIZED_STAGING_PREFIX + "old"));
        assertThatThrownBy(() -> service.install(other)).isInstanceOf(IOException.class)
                .hasMessageContaining(staging.toString());
        assertThat(other.resolve("db")).doesNotExist();
        assertThat(staging).isDirectory();
    }

    @Test
    void retainsRecoveryMarkerWhenReopenedCatalogDiffers() throws Exception {
        var altered = new FreshNormalizedCatalogService(Clock.systemUTC(), (source, destination) -> {
            Files.move(source, destination);
            try (var connection = DriverManager.getConnection(
                    "jdbc:hsqldb:file:" + destination.resolve("JFSDB") + ";ifexists=true;shutdown=true", "sa", "");
                    var update = connection.createStatement()) {
                assertThat(update.executeUpdate("UPDATE currency SET description='Changed' WHERE code='SEK'"))
                        .isEqualTo(1);
            } catch (java.sql.SQLException failure) {
                throw new IOException(failure);
            }
        });
        assertThatThrownBy(() -> altered.install(temp)).isInstanceOf(IOException.class)
                .hasMessageContaining("preserve").hasRootCauseMessage("Fresh normalized catalog failed verification after reopen");
        var state = MigrationRecoveryInspector.inspect(temp);
        assertThat(state.kind()).isEqualTo(MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_WITH_LEFTOVERS);
        assertThat(state.stagingDirectories()).hasSize(1);
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireOpenable(temp))
                .isInstanceOf(IOException.class).hasMessageContaining("ACTIVE_DATABASE_WITH_LEFTOVERS");
        assertThat(temp.resolve("db/JFSDB.lck")).doesNotExist();
    }

    private static void assertNoLegacySchema(Connection connection) throws Exception {
        var metadata = connection.getMetaData();
        try (var tables = metadata.getTables(null, "PUBLIC", "%", new String[]{"TABLE"})) {
            assertThat(tables.next()).isTrue();
            do {
                assertThat(tables.getString("TABLE_NAME")).doesNotStartWith("TBL_");
            } while (tables.next());
        }
        try (var columns = metadata.getColumns(null, "PUBLIC", "%", "%")) {
            while (columns.next()) {
                assertThat(columns.getInt("DATA_TYPE")).isNotIn(Types.OTHER, Types.JAVA_OBJECT);
                assertThat(columns.getString("TYPE_NAME")).isNotIn("OBJECT", "OTHER", "JAVA_OBJECT");
            }
        }
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT trigger_name FROM information_schema.triggers")) {
            assertThat(rows.next()).isFalse();
        }
    }

    private static void assertPlans(List<SSAccountPlan> plans) throws Exception {
        assertThat(plans).extracting(SSAccountPlan::getName).containsExactly(
                "BAS 2026 - Aktiebolag", "BAS 2026 - Ekonomisk förening", "BAS 2026 - Enskild firma K1",
                "BAS 2026 - Enskild firma, ej K1", "BAS 2026 - Handelsbolag och kommanditbolag",
                "BAS 2026 - Ideell förening, stiftelse och trossamfund");
        var files = List.of("Aktiebolag", "Ekonomisk-forening", "Enskild-firma-K1", "Enskild-firma-ej-K1",
                "Handelsbolag-och-kommanditbolag", "Ideell-forening-stiftelse-och-trossamfund");
        for (int i = 0; i < files.size(); i++) {
            SSAccountPlan actual = plans.get(i);
            try (var workbook = FreshNormalizedCatalogServiceTest.class.getResourceAsStream(
                    "/account/default/BAS-2026---" + files.get(i) + ".xlsx")) {
                var expected = new AccountPlanSpreadsheetService().read(workbook);
                assertThat(actual.getId()).isEqualTo(i);
                assertThat(actual.getAssessementYear()).isEqualTo("2026");
                assertThat(actual.getType().getName()).isEqualTo("EUBAS97");
                assertThat(actual.getBaseName()).isEqualTo(expected.getBaseName());
                assertThat(actual.getAccounts().stream().map(a -> tuple(a.getNumber(), a.getDescription(),
                        a.getSRUCode(), a.getVATCode(), a.getReportCode(), a.isActive(), a.isProjectRequired(),
                        a.isResultUnitRequired())).toList()).containsExactlyElementsOf(
                        expected.getAccounts().stream().map(a -> tuple(a.getNumber(), a.getDescription(),
                                a.getSRUCode(), a.getVATCode(), a.getReportCode(), a.isActive(), a.isProjectRequired(),
                                a.isResultUnitRequired())).toList());
            }
        }
    }

    private static void assertLookups(NormalizedRegisterStore store) throws Exception {
        assertThat(store.getCurrencies()).extracting(c -> tuple(c.getName(), c.getDescription(),
                c.getExchangeRate().stripTrailingZeros().toPlainString())).containsExactly(
                tuple("EUR", "Euro", "1"), tuple("SEK", "Svenska kronor", "1"), tuple("USD", "US Dollar", "1"));
        assertThat(store.getUnits()).extracting(u -> tuple(u.getName(), u.getDescription())).containsExactly(
                tuple("H", "Timmar"), tuple("m", "Meter"), tuple("pkt", "Förpackningar"), tuple("st", "Styck"));
        assertThat(store.getPaymentTerms()).extracting(p -> tuple(p.getName(), p.getDescription())).containsExactly(
                tuple("10", "10 dagar netto"), tuple("30", "30 dagar netto"), tuple("52", "10 dagar netto"),
                tuple("K", "Kontant"), tuple("PF", "Postförskott"));
        assertThat(store.getDeliveryTerms()).extracting(d -> tuple(d.getName(), d.getDescription())).containsExactly(
                tuple("FK", "Fritt kund"), tuple("FVL", "Fritt vårt lager"));
        assertThat(store.getDeliveryWays()).extracting(d -> tuple(d.getName(), d.getDescription())).containsExactly(
                tuple("HÄM", "Hämtas"), tuple("P", "Post"));
    }
}
