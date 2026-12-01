package se.swedsoft.bookkeeping.data.system;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SSLocalTriggersTest {
    @Test
    void registersEveryTriggerIndividuallyAndIsIdempotent() throws Exception {
        try (Connection connection = database()) {
            SSLocalTriggers.create(connection);
            Set<String> names = names(connection);
            assertThat(names).hasSize(65).contains("NEWVOUCHER", "EDITVOUCHER", "DELETEVOUCHER", "NEWPROJECT");
            SSLocalTriggers.create(connection);
            assertThat(names(connection)).isEqualTo(names);
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DROP TRIGGER NEWVOUCHER");
            }
            SSLocalTriggers.create(connection);
            assertThat(names(connection)).isEqualTo(names);
        }
    }

    @Test
    void dropAndRecreateAreRepeatableAndPreserveUnrelatedTriggers() throws Exception {
        try (Connection connection = database()) {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TRIGGER EXTERNAL_TRIGGER AFTER INSERT ON tbl_voucher "
                        + "FOR EACH ROW CALL \"se.swedsoft.bookkeeping.SSTriggerHandler\"");
            }
            SSLocalTriggers.create(connection);
            SSLocalTriggers.drop(connection);
            assertThat(names(connection)).containsExactly("EXTERNAL_TRIGGER");
            SSLocalTriggers.drop(connection);
            SSLocalTriggers.create(connection);
            assertThat(names(connection)).hasSize(66);
        }
    }

    @Test
    void registrationFailureIsNotSilentlyAccepted() throws Exception {
        try (Connection connection = database()) {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("DROP TABLE tbl_voucher");
            }
            assertThatThrownBy(() -> SSLocalTriggers.create(connection)).isInstanceOf(SQLException.class);
            assertThat(names(connection)).doesNotContain("NEWVOUCHER");
            var constructor = SSDB.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            SSDB database = constructor.newInstance();
            database.iConnection = connection;
            assertThatThrownBy(database::createLocalTriggers)
                    .isInstanceOf(IllegalStateException.class).hasCauseInstanceOf(SQLException.class);
        }
    }

    @Test
    void allCallbacksStayOnTheWritingThread() {
        assertThat(SSLocalTriggers.definitions()).hasSize(65)
                .allSatisfy(sql -> assertThat(sql).contains("FOR EACH ROW QUEUE 0 CALL"));
    }

    @Test
    void voucherCallbacksAreSynchronous() {
        assertThat(SSLocalTriggers.definitions().stream().filter(sql -> sql.contains(" ON tbl_voucher ")))
                .hasSize(3).allMatch(sql -> sql.contains("FOR EACH ROW QUEUE 0 CALL"));
    }

    private static Connection database() throws Exception {
        Connection connection = DriverManager.getConnection("jdbc:hsqldb:mem:triggers_" + UUID.randomUUID(), "sa", "");
        try (var stream = SSLocalTriggersTest.class.getResourceAsStream("/sql/create_tables.sql");
                var statement = connection.createStatement()) {
            String schema = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            for (String sql : schema.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
        return connection;
    }

    private static Set<String> names(Connection connection) throws SQLException {
        Set<String> names = new HashSet<>();
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT TRIGGER_NAME FROM INFORMATION_SCHEMA.TRIGGERS")) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }
}
