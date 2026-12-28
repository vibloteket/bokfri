package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSProductRow;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NormalizedRegisterHydrationTest {
    @Test
    void nullFieldsAbsentAddressesAndEmptyProductChildrenSurviveWithoutLegacyJdbc() throws Exception {
        try (Connection connection = database(); LegacyState ignored = new LegacyState(true)) {
            NormalizedRegisterStore store = new NormalizedRegisterStore(connection);
            SSCustomer customer = SSCustomer.forPersistence();
            customer.setNumber("C1");
            SSSupplier supplier = SSSupplier.forPersistence();
            supplier.setNumber("S1");
            SSProduct product = SSProduct.forPersistence();
            product.setNumber("P1");
            store.addCustomer(71, customer);
            store.addSupplier(71, supplier);
            store.addProduct(71, product);
            connection.commit();
            for (int pass = 0; pass < 2; pass++) {
                SSCustomer loadedCustomer = store.getCustomers(71).get(0);
                assertThat(loadedCustomer.getInvoiceAddress()).isNull();
                assertThat(loadedCustomer.getDeliveryAddress()).isNull();
                assertThat(loadedCustomer.getStoredInvoiceCurrency()).isNull();
                assertThat(loadedCustomer.getPaymentTerm()).isNull();
                assertThat(loadedCustomer.getDeliveryTerm()).isNull();
                assertThat(loadedCustomer.getDeliveryWay()).isNull();
                assertThat(loadedCustomer.getOurContactPerson()).isNull();
                SSSupplier loadedSupplier = store.getSuppliers(71).get(0);
                assertThat(loadedSupplier.getAddress()).isNull();
                assertThat(loadedSupplier.getStoredCurrency()).isNull();
                assertThat(loadedSupplier.getPaymentTerm()).isNull();
                assertThat(loadedSupplier.getDeliveryTerm()).isNull();
                assertThat(loadedSupplier.getDeliveryWay()).isNull();
                assertThat(loadedSupplier.getOurContact()).isNull();
                SSProduct loadedProduct = store.getProducts(71).get(0);
                assertThat(loadedProduct.getStoredDefaultAccounts()).isEmpty();
                assertThat(loadedProduct.getDescriptions()).isEmpty();
                assertThat(loadedProduct.getParcelRows()).isEmpty();
                assertThat(loadedProduct.getTaxCode()).isNull();
                assertThat(loadedProduct.getStoredSellingPrice()).isNull();
                assertThat(loadedProduct.getPurchasePrice()).isNull();
                assertThat(loadedProduct.getStockPrice()).isNull();
                assertThat(loadedProduct.getUnitFreight()).isNull();
                assertThat(loadedProduct.getStoredWeight()).isNull();
                assertThat(loadedProduct.getStoredVolume()).isNull();
                assertThat(loadedProduct.getUnit()).isNull();
                assertThat(loadedProduct.isStockProduct()).isFalse();
                if (pass == 0) {
                    store.addCustomer(72, loadedCustomer);
                    store.addSupplier(72, loadedSupplier);
                    store.addProduct(72, loadedProduct);
                    connection.commit();
                }
            }
            assertThat(store.getCustomers(72).get(0).getInvoiceAddress()).isNull();
            assertThat(store.getSuppliers(72).get(0).getAddress()).isNull();
            assertThat(store.getProducts(72).get(0).getTaxCode()).isNull();
            for (String table : List.of("customer_address", "supplier_address", "product_default_account")) {
                try (var sql = connection.createStatement();
                        var rows = sql.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    rows.next();
                    assertThat(rows.getInt(1)).as(table + " stays empty after a read/write cycle").isZero();
                }
            }
        }
    }

    @Test
    void populatedRegistersAndLookupsStayCompanyScopedAfterFileRestart(@TempDir Path directory) throws Exception {
        Path catalog = directory.resolve("registers");
        String url = "jdbc:hsqldb:file:" + catalog.toAbsolutePath();
        try (LegacyState ignored = new LegacyState(true);
             Connection connection = DriverManager.getConnection(url, "sa", "")) {
            initialize(connection);
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO currency (code,description,exchange_rate) VALUES ('EUR','Euro',2)");
                sql.executeUpdate("INSERT INTO unit_definition (name,description) VALUES ('st','Styck')");
                sql.executeUpdate("INSERT INTO payment_term (name,description) VALUES ('30','Net 30')");
                sql.executeUpdate("INSERT INTO delivery_term (name,description) VALUES ('FOB','FOB')");
                sql.executeUpdate("INSERT INTO delivery_way (name,description) VALUES ('Post','Post')");
                sql.executeUpdate("INSERT INTO project (company_id,number,name,concluded) "
                        + "SELECT id,'P1',CASE WHEN legacy_id=71 THEN CAST('Selected project' AS VARCHAR(255)) ELSE 'Other project' END,"
                        + "false FROM company");
                sql.executeUpdate("INSERT INTO result_unit (company_id,number,name) "
                        + "SELECT id,'U1',CASE WHEN legacy_id=71 THEN CAST('Selected unit' AS VARCHAR(255)) ELSE 'Other unit' END "
                        + "FROM company");
            }
            NormalizedRegisterStore store = new NormalizedRegisterStore(connection);
            for (int company : List.of(71, 72)) {
                String label = company == 71 ? "Selected" : "Other";
                SSCustomer customer = SSCustomer.forPersistence();
                customer.setNumber("C1");
                customer.setName(label);
                customer.setInvoiceCurrency(store.getCurrencies().get(0));
                customer.setPaymentTerm(store.getPaymentTerms().get(0));
                customer.setDeliveryTerm(store.getDeliveryTerms().get(0));
                customer.setDeliveryWay(store.getDeliveryWays().get(0));
                SSAddress address = new SSAddress();
                address.setName(label + " address");
                customer.setInvoiceAddress(address);
                store.addCustomer(company, customer);
                SSSupplier supplier = SSSupplier.forPersistence();
                supplier.setNumber("S1");
                supplier.setName(label);
                supplier.setCurrency(store.getCurrencies().get(0));
                supplier.setPaymentTerm(store.getPaymentTerms().get(0));
                supplier.setAddress(address);
                store.addSupplier(company, supplier);
                SSProduct product = SSProduct.forPersistence();
                product.setNumber("P1");
                product.setDescription(label);
                product.setTaxCode(SSTaxCode.TAXRATE_1);
                product.setSellingPrice(new BigDecimal("12.50"));
                product.setUnit(store.getUnits().get(0));
                product.setDescriptions(Map.of(Locale.ENGLISH, label + " translation"));
                product.setDefaultAccount(SSDefaultAccount.Sales, 3010);
                product.setDefaultAccount(SSDefaultAccount.Purchases, (Integer) null);
                product.setProjectNr("P1");
                product.setResultUnitNr("U1");
                SSProductRow component = new SSProductRow();
                component.setProduct("COMP");
                component.setDescription(label + " component");
                component.setQuantity(3);
                product.getParcelRows().add(component);
                store.addProduct(company, product);
            }
            connection.commit();
            try (var sql = connection.createStatement()) {
                sql.execute("SHUTDOWN");
            }
        }
        assertThat(Files.exists(Path.of(catalog + ".lck"))).isFalse();

        try (LegacyState ignored = new LegacyState(true);
             Connection connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "")) {
            NormalizedRegisterStore store = new NormalizedRegisterStore(connection);
            SSCustomer customer = store.getCustomers(71).get(0);
            assertThat(customer.getName()).isEqualTo("Selected");
            assertThat(customer.getInvoiceAddress().getName()).isEqualTo("Selected address");
            assertThat(customer.getDeliveryAddress()).isNull();
            assertThat(customer.getStoredInvoiceCurrency().getName()).isEqualTo("EUR");
            assertThat(customer.getPaymentTerm().getName()).isEqualTo("30");
            assertThat(customer.getDeliveryTerm().getName()).isEqualTo("FOB");
            assertThat(customer.getDeliveryWay().getName()).isEqualTo("Post");
            SSSupplier supplier = store.getSuppliers(71).get(0);
            assertThat(supplier.getName()).isEqualTo("Selected");
            assertThat(supplier.getAddress().getName()).isEqualTo("Selected address");
            assertThat(supplier.getStoredCurrency().getName()).isEqualTo("EUR");
            SSProduct product = store.getProducts(71).get(0);
            assertThat(product.getDescription()).isEqualTo("Selected");
            assertThat(product.getStoredSellingPrice()).isEqualByComparingTo("12.50");
            assertThat(product.getTaxCode()).isEqualTo(SSTaxCode.TAXRATE_1);
            assertThat(product.getUnit().getName()).isEqualTo("st");
            assertThat(product.getDescriptions()).containsExactlyEntriesOf(Map.of(Locale.ENGLISH,
                    "Selected translation"));
            assertThat(product.getStoredDefaultAccounts()).hasSize(2)
                    .containsEntry(SSDefaultAccount.Sales, 3010).containsEntry(SSDefaultAccount.Purchases, null);
            assertThat(product.getParcelRows()).hasSize(1);
            assertThat(product.getParcelRows().get(0).getDescription()).isEqualTo("Selected component");
            assertThat(product.getProject().getName()).isEqualTo("Selected project");
            assertThat(product.getResultUnit().getName()).isEqualTo("Selected unit");
            assertThat(store.getCustomers(72)).singleElement().satisfies(other -> {
                assertThat(other.getNumber()).isEqualTo(customer.getNumber());
                assertThat(other.getName()).isEqualTo("Other");
                assertThat(other.getInvoiceAddress().getName()).isEqualTo("Other address");
            });
            assertThat(store.getSuppliers(72)).singleElement().satisfies(other -> {
                assertThat(other.getNumber()).isEqualTo(supplier.getNumber());
                assertThat(other.getName()).isEqualTo("Other");
                assertThat(other.getAddress().getName()).isEqualTo("Other address");
            });
            assertThat(store.getProducts(72)).singleElement().satisfies(other -> {
                assertThat(other.getNumber()).isEqualTo(product.getNumber());
                assertThat(other.getDescription()).isEqualTo("Other");
                assertThat(other.getProject().getName()).isEqualTo("Other project");
                assertThat(other.getResultUnit().getName()).isEqualTo("Other unit");
                assertThat(other.getParcelRows()).singleElement().satisfies(component ->
                        assertThat(component.getDescription()).isEqualTo("Other component"));
            });
        }
        assertThat(Files.exists(Path.of(catalog + ".lck"))).isFalse();
    }

    @Test
    void supplierContactEditUsesScopedIdentityAndExactSnapshotAfterReopen(@TempDir Path directory)
            throws Exception {
        Path catalog = directory.resolve("contacts");
        String url = "jdbc:hsqldb:file:" + catalog;
        try (var guard = new LegacyState(true)) {
            try (var connection = DriverManager.getConnection(url, "sa", "")) {
                initialize(connection);
                var store = new NormalizedRegisterStore(connection);
                for (int company : List.of(71, 72)) {
                    var supplier = SSSupplier.forPersistence();
                    supplier.setNumber("S1");
                    supplier.setName("Named supplier");
                    supplier.setPhone1("010 ");
                    supplier.setBankGiro("123-4");
                    var address = new SSAddress();
                    address.setCity("Malmö");
                    supplier.setAddress(address);
                    store.addSupplier(company, supplier);
                }
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("""
                            INSERT INTO supplier(id,legacy_id,company_id,number,name)
                            SELECT 2147483648,99,id,'S1','Duplicate' FROM company WHERE legacy_id=71
                            """);
                }
                connection.commit();
                var first = store.supplierContacts(71).getFirst();
                var duplicate = store.supplierContacts(71).getLast();
                var foreign = store.supplierContacts(72).getFirst();
                assertThat(duplicate.id()).isEqualTo(2147483648L);
                org.assertj.core.api.Assertions.assertThatThrownBy(
                                () -> store.updateSupplierContact(71, first, "000", null, null))
                        .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("serializable");
                connection.rollback();
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                assertThat(store.updateSupplierContact(71, foreign, "000", null, null)).isFalse();
                assertThat(store.updateSupplierContact(71, first, "010", null, null)).isTrue();
                assertThat(store.updateSupplierContact(71, first, "stale", null, null)).isFalse();
                connection.rollback();
                assertThat(store.supplierContacts(71)).containsExactly(first, duplicate);
                assertThat(store.updateSupplierContact(71, duplicate, "020", "", "new@example.test")).isTrue();
                assertThat(store.updateSupplierContact(71, first, null, "070", null)).isTrue();
                connection.commit();
                try (var sql = connection.createStatement()) {
                    sql.execute("SHUTDOWN");
                }
            }
            assertThat(catalog.resolveSibling("contacts.lck")).doesNotExist();
            try (var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "")) {
                var store = new NormalizedRegisterStore(connection);
                var contacts = store.supplierContacts(71);
                assertThat(contacts).hasSize(2);
                assertThat(contacts.getFirst().phone()).isNull();
                assertThat(contacts.getFirst().phone2()).isEqualTo("070");
                assertThat(contacts.getLast()).isEqualTo(new NormalizedRegisterStore.SupplierContact(
                        2147483648L, "S1", "Duplicate", "020", "", "new@example.test"));
                assertThat(store.getSuppliers(71).getFirst().getBankgiro()).isEqualTo("123-4");
                assertThat(store.getSuppliers(71).getFirst().getAddress().getCity()).isEqualTo("Malmö");
                assertThat(store.supplierContacts(72)).singleElement().satisfies(other -> {
                    assertThat(other.phone()).isEqualTo("010 ");
                    assertThat(other.phone2()).isNull();
                    assertThat(other.email()).isNull();
                });
            }
        }
    }

    @Test
    void copiesPreserveAbsentAddressesAndIndependentlyCopyPresentOnes() {
        SSCustomer customer = SSCustomer.forPersistence();
        assertThat(new SSCustomer(customer).getInvoiceAddress()).isNull();
        assertThat(new SSCustomer(customer).getDeliveryAddress()).isNull();
        SSSupplier supplier = SSSupplier.forPersistence();
        assertThat(new SSSupplier(supplier).getAddress()).isNull();
        SSAddress address = new SSAddress();
        address.setName("Stored address");
        customer.setInvoiceAddress(address);
        customer.setDeliveryAddress(address);
        supplier.setAddress(address);
        SSCustomer customerCopy = new SSCustomer(customer);
        SSSupplier supplierCopy = new SSSupplier(supplier);
        assertThat(customerCopy.getInvoiceAddress()).isNotSameAs(address);
        assertThat(customerCopy.getDeliveryAddress()).isNotSameAs(address);
        assertThat(supplierCopy.getAddress()).isNotSameAs(address);
        customerCopy.getInvoiceAddress().setName("Changed invoice");
        customerCopy.getDeliveryAddress().setName("Changed delivery");
        supplierCopy.getAddress().setName("Changed supplier");
        assertThat(address.getName()).isEqualTo("Stored address");
    }

    @Test
    void applyingCustomersToInvoicesPreservesMissingAddressesAndCopiesPresentOnes() throws Exception {
        try (LegacyState ignored = new LegacyState(true)) {
            SSCustomer customer = SSCustomer.forPersistence();
            customer.setNumber("C1");
            SSInvoice invoice = SSInvoice.forPersistence();
            invoice.setCustomer(customer);
            assertThat(invoice.getInvoiceAddress()).isNull();
            assertThat(invoice.getDeliveryAddress()).isNull();
            SSAddress address = new SSAddress();
            address.setName("Stored address");
            customer.setInvoiceAddress(address);
            customer.setDeliveryAddress(address);
            invoice.setCustomer(customer);
            assertThat(invoice.getInvoiceAddress()).isNotSameAs(address);
            assertThat(invoice.getDeliveryAddress()).isNotSameAs(address);
            assertThat(invoice.getInvoiceAddress().getName()).isEqualTo("Stored address");
            assertThat(invoice.getDeliveryAddress().getName()).isEqualTo("Stored address");
        }
    }

    @Test
    void noArgumentConstructorsKeepLegacyDefaults() throws Exception {
        try (LegacyState ignored = new LegacyState(false)) {
            assertThat(new SSCustomer().getInvoiceAddress()).isNotNull();
            assertThat(new SSCustomer().getDeliveryAddress()).isNotNull();
            assertThat(new SSSupplier().getAddress()).isNotNull();
            SSProduct product = new SSProduct();
            assertThat(product.getStoredSellingPrice()).isEqualByComparingTo("0");
            assertThat(product.getPurchasePrice()).isEqualByComparingTo("0");
            assertThat(product.getTaxCode()).isEqualTo(SSTaxCode.TAXRATE_1);
            assertThat(product.isStockProduct()).isTrue();
        }
    }

    private static Connection database() throws Exception {
        Connection connection = DriverManager.getConnection(
                "jdbc:hsqldb:mem:register_hydration_" + UUID.randomUUID(), "sa", "");
        try {
            initialize(connection);
            return connection;
        } catch (Exception failure) {
            try {
                connection.close();
            } catch (Exception closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    private static void initialize(Connection connection) throws Exception {
        connection.setAutoCommit(false);
        Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        new SchemaMigrationRunner(clock).migrate(connection, NormalizedSchemaMigrations.load());
        for (int id : List.of(71, 72)) {
            SSNewCompany company = new SSNewCompany();
            company.setId(id);
            new NormalizedAccountingWriter(clock).addCompany(connection, company);
        }
        connection.commit();
    }

    private static final class LegacyState implements AutoCloseable {
        private final SSDB db = SSDB.getInstance();
        private final Map<Field, Object> saved = new LinkedHashMap<>();

        LegacyState(boolean blocked) throws Exception {
            for (String name : List.of("iConnection", "iCurrentCompany", "iCurrentYear", "iVouchers")) {
                Field field = SSDB.class.getDeclaredField(name);
                field.setAccessible(true);
                saved.put(field, field.get(db));
            }
            SSNewCompany unrelated = new SSNewCompany();
            unrelated.setContactPerson("Unrelated contact");
            unrelated.getDefaultAccounts().put(SSDefaultAccount.Sales, 9999);
            unrelated.getDefaultAccounts().put(SSDefaultAccount.Purchases, 8888);
            set("iCurrentCompany", blocked ? unrelated : null);
            set("iCurrentYear", null);
            set("iVouchers", null);
            if (blocked) set("iConnection", Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                        throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                    }));
        }

        private void set(String name, Object value) throws Exception {
            Field field = SSDB.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(db, value);
        }

        @Override public void close() throws Exception {
            for (var entry : saved.entrySet()) entry.getKey().set(db, entry.getValue());
        }
    }
}
