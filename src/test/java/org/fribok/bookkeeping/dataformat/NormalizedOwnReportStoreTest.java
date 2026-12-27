package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormalizedOwnReportStoreTest {
    @TempDir Path directory;

    @Test
    void readsExactOrderedSnapshotsAfterShutdownWithoutChangingCatalog() throws Exception {
        Path catalog = directory.resolve("reports");
        String url = "jdbc:hsqldb:file:" + catalog.toAbsolutePath();
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id) VALUES (10,1),(20,2)");
                sql.executeUpdate("INSERT INTO project(company_id,number,concluded) VALUES (10,'P1',FALSE)");
                sql.executeUpdate("INSERT INTO result_unit(company_id,number) VALUES (10,'R1')");
                sql.executeUpdate("""
                        INSERT INTO own_report(id,legacy_id,company_id,number,name,project_number,result_unit_number)
                        VALUES (101,8,10,7,'Mall','P1','R1'),(102,6,10,7,'',NULL,NULL),
                               (103,9,10,NULL,NULL,NULL,NULL),(201,5,20,7,'Annat företag',NULL,NULL)
                        """);
                sql.executeUpdate("""
                        INSERT INTO own_report_heading VALUES
                            (101,9,NULL,'Sist'),(101,2,'HEADING1','Intäkter'),(101,0,'HEADING2',NULL)
                        """);
                sql.executeUpdate("""
                        INSERT INTO own_report_account_row VALUES
                            (101,2,3,NULL,'Frikopplad',NULL,NULL,NULL,NULL,NULL,NULL),
                            (101,2,1,3001,'Historisk försäljning','7410','05','R1',FALSE,TRUE,FALSE),
                            (101,9,1,1930,NULL,NULL,NULL,NULL,TRUE,FALSE,TRUE)
                        """);
                sql.executeUpdate("""
                        INSERT INTO own_report_account_budget VALUES
                            (101,2,1,DATE '2026-02-01',DATE '2026-02-28',NULL),
                            (101,2,1,DATE '2026-01-02',DATE '2026-01-31',125.000000000000000000000000000001),
                            (101,9,1,DATE '2026-01-01',DATE '2026-01-31',0)
                        """);
                connection.commit();
                sql.execute("SHUTDOWN");
            }
        }
        assertThat(Files.exists(Path.of(catalog + ".lck"))).isFalse();

        var field = SSDB.class.getDeclaredField("iConnection");
        field.setAccessible(true);
        var legacy = SSDB.getInstance();
        Object previous = field.get(legacy);
        field.set(legacy, Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                }));
        try (var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "")) {
            connection.setAutoCommit(false);
            var converter = new OwnReportStagingConverter();
            var before = converter.fingerprintNormalized(connection);
            var store = new NormalizedOwnReportStore(connection);
            var summaries = store.list(1);
            assertThat(summaries).extracting(NormalizedOwnReportStore.Summary::id).containsExactly(101L, 102L, 103L);
            assertThat(summaries).extracting(NormalizedOwnReportStore.Summary::number).containsExactly(7, 7, null);
            assertThat(summaries.get(0)).isEqualTo(new NormalizedOwnReportStore.Summary(101, 8, 7, "Mall", "P1", "R1"));
            assertThat(store.find(1, 201)).isEmpty();
            assertThat(store.find(2, 101)).isEmpty();
            assertThat(store.list(3)).isEmpty();
            assertThat(store.list(2)).extracting(NormalizedOwnReportStore.Summary::id).containsExactly(201L);
            assertThat(store.find(1, 102).orElseThrow().headings()).isEmpty();
            assertThat(store.find(1, 103).orElseThrow().summary().name()).isNull();

            var report = store.find(1, 101).orElseThrow();
            assertThat(report.summary()).isEqualTo(summaries.getFirst());
            assertThat(report.headings()).extracting(NormalizedOwnReportStore.Heading::ordinal).containsExactly(0, 2, 9);
            assertThat(report.headings().getFirst().text()).isNull();
            assertThat(report.headings().getFirst().accounts()).isEmpty();
            var heading = report.headings().get(1);
            assertThat(heading.type()).isEqualTo("HEADING1");
            assertThat(heading.text()).isEqualTo("Intäkter");
            assertThat(heading.accounts()).extracting(NormalizedOwnReportStore.AccountRow::ordinal).containsExactly(1, 3);
            var account = heading.accounts().getFirst();
            assertThat(account.accountNumber()).isEqualTo(3001);
            assertThat(account.description()).isEqualTo("Historisk försäljning");
            assertThat(account.sruCode()).isEqualTo("7410");
            assertThat(account.vatCode()).isEqualTo("05");
            assertThat(account.reportCode()).isEqualTo("R1");
            assertThat(account.active()).isFalse();
            assertThat(account.projectRequired()).isTrue();
            assertThat(account.resultUnitRequired()).isFalse();
            assertThat(account.budgets()).extracting(NormalizedOwnReportStore.Budget::start)
                    .containsExactly(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 2, 1));
            assertThat(account.budgets().getFirst().end()).isEqualTo(LocalDate.of(2026, 1, 31));
            assertThat(account.budgets().getFirst().amount()).isEqualByComparingTo("125.000000000000000000000000000001");
            assertThat(account.budgets().getLast().amount()).isNull();
            assertThat(heading.accounts().getLast()).isEqualTo(new NormalizedOwnReportStore.AccountRow(
                    3, null, "Frikopplad", null, null, null, null, null, null, java.util.List.of()));
            var last = report.headings().getLast();
            assertThat(last.type()).isNull();
            assertThat(last.accounts().getFirst().budgets().getFirst().amount()).isZero();
            assertThatThrownBy(report.headings()::clear).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(account.budgets()::clear).isInstanceOf(UnsupportedOperationException.class);
            assertThat(connection.getAutoCommit()).isFalse();
            assertThat(converter.fingerprintNormalized(connection)).isEqualTo(before);
            connection.rollback();
        } finally {
            field.set(legacy, previous);
        }
        assertThat(Files.exists(Path.of(catalog + ".lck"))).isFalse();
    }
}
