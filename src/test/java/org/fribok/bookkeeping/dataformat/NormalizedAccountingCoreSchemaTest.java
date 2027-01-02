package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormalizedAccountingCoreSchemaTest {
    private static final Instant INSTALLED_AT = Instant.parse("2026-09-18T20:00:00Z");

    @Test
    void createsOnlyExplicitAccountingCoreTables() throws Exception {
        try (Connection connection = migratedConnection();
             var tables = connection.getMetaData().getTables(null, null, "%", new String[]{"TABLE"})) {
            var applicationTables = new java.util.TreeSet<String>();
            while (tables.next()) {
                String name = tables.getString("TABLE_NAME");
                if (!"INFORMATION_SCHEMA".equalsIgnoreCase(tables.getString("TABLE_SCHEM"))) {
                    applicationTables.add(name.toLowerCase(java.util.Locale.ROOT));
                }
            }
            assertThat(applicationTables).containsExactly(
                    "account", "account_plan", "account_plan_catalog", "account_plan_catalog_account",
                    "accounting_year", "auto_distribution",
                    "auto_distribution_row", "bokfri_schema_history",
                    "budget_entry", "company", "company_address", "company_auto_increment",
                    "company_default_account", "company_sru_choice", "company_standard_text", "currency", "customer",
                    "customer_address", "customer_credit_invoice", "customer_credit_invoice_address",
                    "customer_credit_invoice_default_account", "customer_credit_invoice_row",
                    "customer_credit_invoice_voucher", "customer_credit_invoice_voucher_row",
                    "customer_invoice", "customer_invoice_address",
                    "customer_invoice_default_account", "customer_invoice_row",
                    "customer_invoice_voucher", "customer_invoice_voucher_row", "customer_order",
                    "customer_order_address", "customer_order_default_account", "customer_order_row",
                    "delivery_term", "delivery_way", "indelivery", "indelivery_row", "inpayment",
                    "inpayment_default_account", "inpayment_journal_link", "inpayment_row", "inpayment_voucher",
                    "inpayment_voucher_row", "inventory", "inventory_row", "opening_balance",
                    "outdelivery", "outdelivery_row", "outpayment",
                    "outpayment_default_account", "outpayment_journal_link", "outpayment_row", "outpayment_voucher",
                    "outpayment_voucher_row", "own_report", "own_report_account_budget",
                    "own_report_account_row", "own_report_heading", "payment_term", "periodic_invoice",
                    "periodic_invoice_added_state", "periodic_invoice_address", "periodic_invoice_default_account",
                    "periodic_invoice_instance", "periodic_invoice_instance_row", "periodic_invoice_snapshot",
                    "periodic_invoice_template_row", "periodic_invoice_voucher", "periodic_invoice_voucher_row",
                    "posting_period_lock", "product", "product_component",
                    "product_default_account", "product_description", "project",
                    "purchase_order", "purchase_order_address", "purchase_order_default_account",
                    "purchase_order_row", "purchase_receipt", "purchase_receipt_invoice", "purchase_receipt_line", "result_unit",
                    "stock_correction", "supplier", "supplier_address", "supplier_credit_invoice",
                    "supplier_credit_invoice_default_account", "supplier_credit_invoice_row",
                    "supplier_credit_invoice_voucher", "supplier_credit_invoice_voucher_row",
                    "supplier_invoice", "supplier_invoice_default_account",
                    "supplier_invoice_row", "supplier_invoice_voucher", "supplier_invoice_voucher_row",
                    "tender", "tender_address", "tender_default_account", "tender_row",
                    "unit_definition", "vat_history_approval", "vat_history_coverage", "vat_history_evidence",
                    "vat_history_known_settlement", "vat_settlement_posting", "voucher", "voucher_row", "voucher_template",
                    "voucher_template_row");
            try (var columns = connection.getMetaData().getColumns(null, null, "%", "%")) {
                while (columns.next()) {
                    assertThat(columns.getInt("DATA_TYPE"))
                            .as("%s.%s", columns.getString("TABLE_NAME"),
                                    columns.getString("COLUMN_NAME"))
                            .isNotEqualTo(java.sql.Types.JAVA_OBJECT);
                }
            }
        }
    }

    @Test
    void appliesPackagedSchemaAndRoundTripsCoreTypes() throws Exception {
        try (Connection connection = connection()) {
            assertThat(migrate(connection))
                    .containsExactly(
                            1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33);
            assertThat(migrate(connection)).isEmpty();

            long company = insertCompany(connection, 7, null);
            long year = insertYear(connection, 11, company,
                    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
            long account = insertAccount(connection, year, 1930);
            insertOpeningBalance(connection, year, account,
                    new BigDecimal("12345678901234567890.123456789012345678901234567890"));
            long voucher = insertVoucher(connection, year, 1, null);
            Instant editedAt = Instant.parse("2026-09-18T17:30:00.123456Z");
            insertVoucherRow(connection, voucher, year, account, editedAt,
                    new BigDecimal("125.000000000000000000000000000001"), null);
            connection.commit();

            try (var statement = connection.prepareStatement("""
                    SELECT c.name, y.starts_on, ob.amount, v.voucher_date,
                           r.edited_at, r.debit, r.credit
                    FROM company c
                    JOIN accounting_year y ON y.company_id=c.id
                    JOIN opening_balance ob ON ob.accounting_year_id=y.id
                    JOIN voucher v ON v.accounting_year_id=y.id
                    JOIN voucher_row r ON r.voucher_id=v.id
                    WHERE c.legacy_id=7
                    """)) {
                try (var result = statement.executeQuery()) {
                    assertThat(result.next()).isTrue();
                    assertThat(result.getString(1)).isNull();
                    assertThat(result.getObject(2, LocalDate.class))
                            .isEqualTo(LocalDate.of(2026, 1, 1));
                    assertThat(result.getBigDecimal(3))
                            .isEqualByComparingTo("12345678901234567890.123456789012345678901234567890");
                    assertThat(result.getObject(4, LocalDate.class)).isNull();
                    assertThat(result.getObject(5, OffsetDateTime.class).toInstant())
                            .isEqualTo(editedAt);
                    assertThat(result.getBigDecimal(6))
                            .isEqualByComparingTo("125.000000000000000000000000000001");
                    assertThat(result.getBigDecimal(7)).isNull();
                    assertThat(result.next()).isFalse();
                }
            }
        }
    }

    @Test
    void v24PreservesV23ReceiptAndDoesNotInferAllocations() throws Exception {
        try (var db = connection()) {
            var migrations = NormalizedSchemaMigrations.load();
            var runner = new SchemaMigrationRunner(Clock.systemUTC());
            runner.migrate(db, migrations.stream().filter(m -> m.version() <= 23).toList());
            try (var sql = db.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES (10,7,'Warehouse')");
                sql.executeUpdate("INSERT INTO purchase_order(id,legacy_id,company_id,number,printed,stock_influencing) "
                        + "VALUES (20,1,10,1,FALSE,FALSE),(21,2,10,2,FALSE,TRUE)");
                sql.executeUpdate("INSERT INTO purchase_order_row(purchase_order_id,row_number,product_number,quantity) "
                        + "VALUES (20,0,'ITEM',2),(21,0,'ITEM',5)");
                sql.executeUpdate("INSERT INTO indelivery(id,legacy_id,company_id,number) VALUES (30,1,10,1)");
                sql.executeUpdate("INSERT INTO indelivery_row VALUES (30,0,'ITEM',2)");
                sql.executeUpdate("INSERT INTO purchase_receipt VALUES (20,10,30),(21,10,NULL)");
            }
            db.commit();
            var product = se.swedsoft.bookkeeping.data.SSProduct.forPersistence();
            product.setNumber("ITEM");
            product.setStockProduct(true);
            var products = java.util.List.of(product);
            var stock = new NormalizedStockStore(db);
            assertThat(stock.read(7, products).getOrdered(product)).isEqualTo(5);
            assertThat(runner.migrate(db, migrations.stream().filter(m -> m.version() <= 24).toList())).containsExactly(24);
            assertThat(stock.read(7, products).getOrdered(product)).isEqualTo(5);
            assertThat(stock.read(7, products).getQuantity(product)).isEqualTo(2);
            try (var sql = db.createStatement(); var rows = sql.executeQuery("""
                    SELECT indelivery_id,(SELECT COUNT(*) FROM purchase_receipt_line)
                    FROM purchase_receipt WHERE purchase_order_id=20
                    """)) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getLong(1)).isEqualTo(30);
                assertThat(rows.getInt(2)).isZero();
            }
        }
    }

    @TestFactory
    java.util.stream.Stream<DynamicTest> resumesEveryPackagedSchemaPrefixAfterReopen(@TempDir Path temp)
            throws Exception {
        return java.util.stream.IntStream.rangeClosed(1, NormalizedSchemaMigrations.load().size())
                .mapToObj(version -> DynamicTest.dynamicTest("Resume packaged migrations from V" + version,
                        () -> checkSchemaUpgrade(version, temp)));
    }

    private static void checkSchemaUpgrade(int installed, Path temp) throws Exception {
        var migrations = NormalizedSchemaMigrations.load();
        var versions = migrations.stream().map(SchemaMigration::version).toList();
        var runner = new SchemaMigrationRunner(Clock.fixed(INSTALLED_AT, ZoneOffset.UTC));
        var amount = new BigDecimal("125.000000000000000000000000000001");
        var date = LocalDate.of(2026, 3, 1);
        String url = "jdbc:hsqldb:file:" + temp.resolve("catalog-v" + installed) + ";shutdown=true";
        try (var db = DriverManager.getConnection(url, "sa", "")) {
            assertThat(runner.migrate(db, migrations.subList(0, installed)))
                    .containsExactlyElementsOf(versions.subList(0, installed));
            db.setAutoCommit(false);
            long company = insertCompany(db, 7, "Preserved company");
            long year = insertYear(db, 11, company, date, date.plusMonths(11));
            long account = insertAccount(db, year, 1930);
            long sales = insertAccount(db, year, 3010);
            insertOpeningBalance(db, year, account, amount);
            long voucher = insertVoucher(db, year, 42, date);
            insertVoucherRow(db, voucher, year, account, INSTALLED_AT, amount, null);
            insertVoucherRow(db, voucher, year, sales, null, null, amount);
            db.commit();
        }
        String existing = url + ";ifexists=true";
        try (var db = DriverManager.getConnection(existing, "sa", "")) {
            assertThat(runner.validateInstalled(db, migrations))
                    .containsExactlyElementsOf(versions.subList(0, installed));
            assertThat(runner.migrate(db, migrations))
                    .containsExactlyElementsOf(versions.subList(installed, versions.size()));
        }
        try (var db = DriverManager.getConnection(existing, "sa", "");
             var statement = db.createStatement();
             var rows = statement.executeQuery("""
                     SELECT a.number, v.voucher_date, r.debit, r.credit, ob.amount
                     FROM company c JOIN accounting_year y ON y.company_id=c.id
                     JOIN voucher v ON v.accounting_year_id=y.id
                     JOIN voucher_row r ON r.voucher_id=v.id AND r.accounting_year_id=y.id
                     JOIN account a ON a.id=r.account_id AND a.accounting_year_id=y.id
                     LEFT JOIN opening_balance ob ON ob.account_id=a.id AND ob.accounting_year_id=y.id
                     WHERE c.legacy_id=7 AND y.legacy_id=11 AND v.number=42
                     ORDER BY r.row_number
                     """)) {
            assertThat(runner.validateInstalled(db, migrations)).containsExactlyElementsOf(versions);
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(1930);
            assertThat(rows.getObject(2, LocalDate.class)).isEqualTo(date);
            assertThat(rows.getBigDecimal(3)).isEqualByComparingTo(amount);
            assertThat(rows.getBigDecimal(4)).isNull();
            assertThat(rows.getBigDecimal(5)).isEqualByComparingTo(amount);
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(3010);
            assertThat(rows.getBigDecimal(3)).isNull();
            assertThat(rows.getBigDecimal(4)).isEqualByComparingTo(amount);
            assertThat(rows.next()).isFalse();
        }
    }

    @Test
    void enforcesBusinessIdentityAndDateConstraints() throws Exception {
        try (Connection connection = migratedConnection()) {
            long company = insertCompany(connection, 1, "Example AB");
            assertSqlRejected(() -> insertCompany(connection, 1, "Another name"));
            assertSqlRejected(() -> insertYear(connection, 2, company,
                    LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1)));

            long year = insertYear(connection, 2, company,
                    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
            insertAccount(connection, year, 1930);
            assertSqlRejected(() -> insertAccount(connection, year, 1930));
            long voucher = insertVoucher(connection, year, 1, null);
            assertSqlRejected(() -> insertVoucher(connection, year, 1, null));
            assertSqlRejected(() -> setCorrection(connection, voucher, voucher));
        }
    }

    @Test
    void preventsCrossYearRowsAndInvalidAmountsButPreservesEmptyRows() throws Exception {
        try (Connection connection = migratedConnection()) {
            long company = insertCompany(connection, 1, "Example AB");
            long firstYear = insertYear(connection, 1, company,
                    LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31));
            long secondYear = insertYear(connection, 2, company,
                    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
            long firstAccount = insertAccount(connection, firstYear, 1930);
            long secondAccount = insertAccount(connection, secondYear, 1930);
            long voucher = insertVoucher(connection, firstYear, 1, LocalDate.of(2025, 1, 2));
            long otherYearVoucher = insertVoucher(connection, secondYear, 1,
                    LocalDate.of(2026, 1, 2));

            assertSqlRejected(() -> setCorrection(connection, voucher, otherYearVoucher));
            assertSqlRejected(() -> insertVoucherRow(connection, voucher, firstYear,
                    secondAccount, null, BigDecimal.ONE, null));
            assertSqlRejected(() -> insertVoucherRow(connection, voucher, firstYear,
                    firstAccount, null, BigDecimal.ONE, BigDecimal.ONE));
            assertSqlRejected(() -> insertVoucherRow(connection, voucher, firstYear,
                    firstAccount, null, BigDecimal.ONE.negate(), null));

            // Legacy UI semantics explicitly allow a persisted empty row.
            insertVoucherRow(connection, voucher, firstYear, null, null, null, null);
            connection.commit();
            assertThat(count(connection, "voucher_row")).isEqualTo(1);
        }
    }

    private static Connection migratedConnection() throws Exception {
        Connection connection = connection();
        migrate(connection);
        return connection;
    }

    private static java.util.List<Integer> migrate(Connection connection) throws Exception {
        return new SchemaMigrationRunner(Clock.fixed(INSTALLED_AT, ZoneOffset.UTC))
                .migrate(connection, NormalizedSchemaMigrations.load());
    }

    private static Connection connection() throws Exception {
        Class.forName("org.hsqldb.jdbcDriver");
        Connection connection = DriverManager.getConnection(
                "jdbc:hsqldb:mem:normalized_core_" + UUID.randomUUID(), "sa", "");
        connection.setAutoCommit(false);
        return connection;
    }

    private static long insertCompany(Connection connection, int legacyId, String name)
            throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO company (legacy_id,name) VALUES (?,?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, legacyId);
            statement.setString(2, name);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long insertYear(Connection connection, int legacyId, long company,
                                   LocalDate from, LocalDate to) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO accounting_year (legacy_id,company_id,starts_on,ends_on) VALUES (?,?,?,?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, legacyId);
            statement.setLong(2, company);
            statement.setObject(3, from);
            statement.setObject(4, to);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static long insertAccount(Connection connection, long year, int number)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO account (accounting_year_id,number,active,project_required,
                  result_unit_required) VALUES (?,?,TRUE,FALSE,FALSE)
                """, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, year);
            statement.setInt(2, number);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static void insertOpeningBalance(Connection connection, long year, long account,
                                             BigDecimal amount) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO opening_balance VALUES (?,?,?)")) {
            statement.setLong(1, year);
            statement.setLong(2, account);
            statement.setBigDecimal(3, amount);
            statement.executeUpdate();
        }
    }

    private static long insertVoucher(Connection connection, long year, int number, LocalDate date)
            throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO voucher (accounting_year_id,number,voucher_date) VALUES (?,?,?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, year);
            statement.setInt(2, number);
            statement.setObject(3, date);
            statement.executeUpdate();
            return generatedKey(statement);
        }
    }

    private static void setCorrection(Connection connection, long voucher, long corrects)
            throws SQLException {
        try (var statement = connection.prepareStatement(
                "UPDATE voucher SET corrects_voucher_id=? WHERE id=?")) {
            statement.setLong(1, corrects);
            statement.setLong(2, voucher);
            statement.executeUpdate();
        }
    }

    private static void insertVoucherRow(Connection connection, long voucher, long year,
                                         Long account, Instant editedAt, BigDecimal debit,
                                         BigDecimal credit) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO voucher_row (voucher_id,accounting_year_id,row_number,account_id,
                  debit,credit,edited_at,crossed,added) VALUES (?,?,?,?,?,?,?,FALSE,FALSE)
                """)) {
            statement.setLong(1, voucher);
            statement.setLong(2, year);
            statement.setInt(3, (int) count(connection, "voucher_row"));
            if (account == null) {
                statement.setNull(4, java.sql.Types.BIGINT);
            } else {
                statement.setLong(4, account);
            }
            statement.setBigDecimal(5, debit);
            statement.setBigDecimal(6, credit);
            statement.setObject(7, editedAt == null ? null
                    : OffsetDateTime.ofInstant(editedAt, ZoneOffset.UTC));
            statement.executeUpdate();
        }
    }

    private static long generatedKey(java.sql.PreparedStatement statement) throws SQLException {
        try (var keys = statement.getGeneratedKeys()) {
            assertThat(keys.next()).isTrue();
            return keys.getLong(1);
        }
    }

    private static long count(Connection connection, String table) throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            assertThat(result.next()).isTrue();
            return result.getLong(1);
        }
    }

    private static void assertSqlRejected(SqlOperation operation) {
        assertThatThrownBy(operation::run).isInstanceOf(SQLException.class);
    }

    @FunctionalInterface
    private interface SqlOperation {
        void run() throws SQLException;
    }
}
