package org.fribok.bookkeeping.dataformat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.AccountRow;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Budget;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Heading;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedOwnReportWriteTest {
    private static final BigDecimal EXACT = new BigDecimal("125.000000000000000000000000000001");
    private static final LocalDate JANUARY = LocalDate.of(2026, 1, 1);
    @TempDir Path temp;

    @Test
    void createsReplacesAndDeletesOnlyTheScopedDefinitionAcrossFileReopens() throws Exception {
        Path catalog = temp.resolve("reports");
        String url = "jdbc:hsqldb:file:" + catalog + ";shutdown=true";
        NormalizedOwnReportStore.Definition first;
        NormalizedOwnReportStore.Definition other;
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            initialize(connection);
            var store = new NormalizedOwnReportStore(connection);
            var created = store.create(1, draft("Sales", "P1", EXACT));
            other = store.create(2, draft("Other", "P1", BigDecimal.TEN));
            assertThat(created.summary().legacyId()).isZero();
            assertThat(created.summary().number()).isZero();
            assertThat(other.summary().legacyId()).isEqualTo(1);
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("UPDATE own_report SET number=NULL WHERE legacy_id=0");
            }
            first = store.find(1, created.summary().id()).orElseThrow();
            connection.commit();
        }
        assertThat(Path.of(catalog + ".lck")).doesNotExist();
        NormalizedOwnReportStore.Definition updated;
        try (var connection = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            transaction(connection);
            var store = new NormalizedOwnReportStore(connection);
            var id = first.summary().id();
            assertThat(store.find(1, id)).contains(first);
            assertThatThrownBy(() -> store.replace(2, first, draft("Wrong company", null, EXACT)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("no longer matches");
            assertThatThrownBy(() -> store.delete(2, first)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("no longer matches");
            assertThatThrownBy(() -> store.replace(1, first, draft("Wrong project", "FOREIGN", EXACT)))
                    .isInstanceOf(SQLException.class);
            updated = store.replace(1, first, draft("Sales ", null, EXACT));
            assertThat(updated.summary().id()).isEqualTo(id);
            assertThat(updated.summary().number()).isNull();
            assertThat(updated.summary().legacyId()).isEqualTo(first.summary().legacyId());
            assertThat(updated.summary().name()).isEqualTo("Sales ");
            assertThat(updated.summary().projectNumber()).isNull();
            assertThat(updated.headings()).isEqualTo(first.headings());
            var budgets = updated.headings().getFirst().accounts().getFirst().budgets();
            assertThat(budgets.getFirst().amount()).isEqualByComparingTo(EXACT);
            assertThat(budgets.getLast().amount()).isNull();
            assertThatThrownBy(() -> store.delete(1, first)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("no longer matches");
            connection.commit();
        }
        assertThat(Path.of(catalog + ".lck")).doesNotExist();
        try (var connection = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            transaction(connection);
            var store = new NormalizedOwnReportStore(connection);
            assertThat(store.find(1, first.summary().id())).contains(updated);
            assertThat(store.find(2, other.summary().id())).contains(other);
            store.delete(1, updated);
            connection.commit();
        }
        try (var connection = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            var store = new NormalizedOwnReportStore(connection);
            assertThat(store.list(1)).isEmpty();
            assertThat(store.find(2, other.summary().id())).contains(other);
        }
    }

    @Test
    void lateBudgetFailureRestoresPriorGraphAndAllowsRetryWithoutRollingBackOtherWork() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:mem:own_write;shutdown=true", "sa", "")) {
            initialize(connection);
            var store = new NormalizedOwnReportStore(connection);
            var first = store.create(1, draft("Original", null, EXACT));
            connection.commit();
            var other = store.create(2, draft("Uncommitted", null, BigDecimal.TEN));
            for (String amount : List.of("1e-31", "1e70")) {
                assertThatThrownBy(() -> store.replace(1, first, draft("Partial", null, new BigDecimal(amount))))
                        .isInstanceOf(SQLException.class).hasMessageContaining("precision");
            }
            assertThat(store.find(1, first.summary().id())).contains(first);
            assertThat(store.find(2, other.summary().id())).contains(other);
            var invalid = new Draft("Invalid period", null, null, List.of(new Heading(0, "HEADING2", null,
                    List.of(new AccountRow(0, 3001, null, null, null, null, null, null, null,
                            List.of(new Budget(JANUARY, JANUARY.minusDays(1), BigDecimal.ONE)))))));
            assertThatThrownBy(() -> store.replace(1, first, invalid)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("CK_OWN_REPORT_BUDGET_PERIOD");
            assertThat(store.find(1, first.summary().id())).contains(first);
            assertThat(store.find(2, other.summary().id())).contains(other);
            assertThatThrownBy(() -> store.create(1, invalid)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("CK_OWN_REPORT_BUDGET_PERIOD");
            assertThat(store.list(1)).containsExactly(first.summary());
            // Change only a child. A stale snapshot must not overwrite it or delete the graph.
            var retry = store.replace(1, first, draft("Original", null, BigDecimal.ONE));
            assertThat(retry.summary()).isEqualTo(first.summary());
            assertThat(retry.headings().getFirst().accounts().getFirst().budgets().getFirst().amount())
                    .isEqualByComparingTo(BigDecimal.ONE);
            assertThatThrownBy(() -> store.replace(1, first, draft("Stale", null, EXACT)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("no longer matches");
            assertThatThrownBy(() -> store.delete(1, first)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("no longer matches");
            assertThat(store.find(1, first.summary().id())).contains(retry);
            connection.rollback();
            assertThat(store.find(1, first.summary().id())).contains(first);
            assertThat(store.list(2)).isEmpty();
            connection.setAutoCommit(true);
            assertThatThrownBy(() -> store.delete(1, first)).isInstanceOf(SQLException.class)
                    .hasMessageContaining("caller-owned serializable transaction");
        }
    }

    @Test
    void failedParentDeleteRestoresChildrenBeforeRetry() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:mem:own_delete;shutdown=true", "sa", "")) {
            initialize(connection);
            var store = new NormalizedOwnReportStore(connection);
            var report = store.create(1, draft("Protected", null, EXACT));
            connection.commit();
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("CREATE TABLE retained_report (id BIGINT REFERENCES own_report(id))");
                try (var insert = connection.prepareStatement("INSERT INTO retained_report VALUES (?)")) {
                    insert.setLong(1, report.summary().id());
                    insert.executeUpdate();
                }
                connection.commit();
                assertThatThrownBy(() -> store.delete(1, report)).isInstanceOf(SQLException.class);
                assertThat(store.find(1, report.summary().id())).contains(report);
                sql.executeUpdate("DELETE FROM retained_report");
                store.delete(1, report);
                assertThat(store.find(1, report.summary().id())).isEmpty();
                connection.rollback();
                assertThat(store.find(1, report.summary().id())).contains(report);
            }
        }
    }

    private static Draft draft(String name, String project, BigDecimal amount) {
        return new Draft(name, project, null, List.of(new Heading(2, "HEADING2", "Detail", List.of(
                new AccountRow(3, 3001, "Detached", "7410", null, null, false, true, null, List.of(
                        new Budget(JANUARY, JANUARY.plusDays(30), amount),
                        new Budget(JANUARY.plusMonths(1), JANUARY.plusMonths(1), null)))))));
    }

    private static void initialize(Connection connection) throws Exception {
        transaction(connection);
        new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO company(id,legacy_id) VALUES (10,1),(20,2)");
            sql.executeUpdate("INSERT INTO project(company_id,number,concluded) VALUES "
                    + "(10,'P1',FALSE),(20,'P1',FALSE),(20,'FOREIGN',FALSE)");
        }
        connection.commit();
    }

    private static void transaction(Connection connection) throws SQLException {
        connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        connection.setAutoCommit(false);
    }
}
