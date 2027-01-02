package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import org.dhatim.fastexcel.Workbook;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterSpreadsheet.Register;
import org.fribok.bookkeeping.service.spreadsheet.CustomerSpreadsheetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationRegisterSpreadsheetTest {
    @TempDir Path temp;

    @Test
    void bothRegistersReportDuplicatesInvalidAndHistoricalNumbersWithoutWriting() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            execute(f, "UPDATE customer_invoice SET customer_number='OLD'");
            execute(f, "UPDATE indelivery_row SET product_number='OLD'");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            for (var register : Register.values()) {
                String existing = register == Register.ARTICLES ? "ITEM" : "FIRST";
                if (register == Register.CUSTOMERS) {
                    var existingFile = book(register, "existing", new String[] {existing, "Existing"});
                    active.applyRegisterImport(active.previewRegisterImport(register, existingFile));
                }
                var baseline = f.snapshot();
                var input = book(register, "invalid", new String[] {"OK", "Fine"}, new String[] {" OK ", "Duplicate"},
                        new String[] {"", "No number"}, new String[] {existing, "Existing"}, new String[] {"OLD", "History"},
                        register == Register.ARTICLES ? new String[] {"BAD", "Bad quantity", "10", "3.5"}
                                : new String[] {"BAD", "x".repeat(256)});
                var preview = active.previewRegisterImport(register, input);
                assertEquals(List.of(2, 3, 4, 5, 6, 7), preview.rows().stream().map(row -> row.line()).toList());
                assertNull(preview.rows().getFirst().error());
                assertTrue(preview.rows().subList(1, 6).stream().allMatch(row -> row.error() != null));
                assertEquals(baseline, f.snapshot());
                assertThrows(IllegalArgumentException.class, () -> active.applyRegisterImport(preview));
                assertEquals(baseline, f.snapshot());
            }
            var after = f.snapshot();
            after.put("CUSTOMER", before.get("CUSTOMER"));
            after.put("CUSTOMER_ADDRESS", before.get("CUSTOMER_ADDRESS"));
            assertEquals(before, after);
        }
    }

    @Test
    void bothRegistersRejectRetiredReviewsRecheckNumbersAndRollbackAfterFirstInsert() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            execute(f, "ALTER TABLE customer ADD CONSTRAINT xlsx_customer_test CHECK (name <> 'Force SQL failure')");
            execute(f, "ALTER TABLE product ADD CONSTRAINT xlsx_product_test CHECK (description <> 'Force SQL failure')");
            for (var register : Register.values()) {
                var input = book(register, "rollback", new String[] {"A", "First"}, new String[] {"B", "Force SQL failure"});
                var active = owner.select(71, 11);
                var retired = active.previewRegisterImport(register, input);
                var other = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> other.applyRegisterImport(retired));
                assertThrows(SQLException.class, () -> active.applyRegisterImport(retired));
                var reviewed = other.previewRegisterImport(register, input);
                assertTrue(reviewed.rows().stream().allMatch(row -> row.error() == null));
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> other.applyRegisterImport(reviewed));
                assertFalse(owner.isBlocked());
                assertEquals(before, f.snapshot());

                var first = book(register, "first", new String[] {"A", "First"});
                var a = other.previewRegisterImport(register, first);
                var stale = other.previewRegisterImport(register, first);
                assertEquals(1, other.applyRegisterImport(a));
                assertThrows(IllegalArgumentException.class, () -> other.applyRegisterImport(stale));
                assertThrows(IllegalArgumentException.class, () -> other.applyRegisterImport(a));
            }
        }
    }

    @Test
    void articleCliAppliesAtomicallyWithoutImportingStock() throws Exception {
        String url = "jdbc:hsqldb:file:" + Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url)) {
            execute(fixture, "ALTER TABLE product ADD CONSTRAINT late_cli_product CHECK (description <> 'Force SQL failure')");
        }
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var batch = book(Register.ARTICLES, "batch", new String[] {"0001", "First", "10", "4", "999"},
                    new String[] {"0002", "Force SQL failure"});
            assertEquals(2, articleImport(batch, 0).required("newCount").asInt());
            assertEquals("PRODUCT_IMPORT_FAILED", articleImport(batch, 1, "--apply").at("/error/code").asText());
            assertEquals(2, articleImport(batch, 0).required("newCount").asInt());
            try (var db = java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                    var sql = db.createStatement()) {
                sql.execute("ALTER TABLE product DROP CONSTRAINT late_cli_product");
            }
            assertEquals(2, articleImport(batch, 0, "--apply").required("newCount").asInt());
            assertEquals(2, articleImport(batch, 0).required("duplicateCount").asInt());
            try (var owner = NormalizedFileApplication.openExisting(temp, NormalizedApplicationOwnerTest.CLOCK)) {
                assertEquals(0, owner.select(71, 11).purchaseStock("0001").onHand());
                assertTrue(owner.select(72, 12).previewRegisterImport(Register.ARTICLES, batch).rows().stream()
                        .allMatch(row -> row.error() == null));
            }
        }
    }

    @Test
    void articleJsonUsesSelectedDefaultsAndKeepsExactPriceAcrossReopen() throws Exception {
        String url = "jdbc:hsqldb:file:" + Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            execute(f, "UPDATE indelivery_row SET product_number='OLD'");
            execute(f, "INSERT INTO unit_definition(name) VALUES ('TEST-ST')");
            execute(f, "UPDATE company SET standard_unit_name='TEST-ST', tax_rate_1=22.5 WHERE legacy_id=71");
            execute(f, "ALTER TABLE product_default_account ADD CONSTRAINT article_sales_test CHECK (account_type <> 'Sales' OR account_number <> 4010)");
        }
        var input = temp.resolve("article.json");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            Files.writeString(input, """
                    {"number":"OLD","description":"History","sellingPrice":12,"vatRate":22.5,"salesAccount":4010}
                    """);
            assertEquals("PRODUCT_INVALID", articleJson(input, "validate", 1).at("/error/code").asText());
            Files.writeString(input, """
                    {"number":"001","description":"New","sellingPrice":12.34567,"vatRate":22.5,"salesAccount":4010}
                    """);
            assertTrue(articleJson(input, "validate", 0).required("valid").asBoolean());
            assertEquals("DATABASE_FAILED", articleJson(input, "create", 1).at("/error/code").asText());
            Files.writeString(input, """
                    {"number":"001","description":"New","sellingPrice":12.34567,"vatRate":22.5,"salesAccount":1930}
                    """);
            var result = articleJson(input, "create", 0).required("product");
            assertEquals("TEST-ST", result.required("unit").asText());
            assertEquals(0, new java.math.BigDecimal("22.5").compareTo(
                    new java.math.BigDecimal(result.required("taxRate").asText())));
            try (var db = java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                    var sql = db.createStatement();
                    var rows = sql.executeQuery("SELECT selling_price FROM product WHERE number='001'")) {
                assertTrue(rows.next());
                assertEquals(0, new java.math.BigDecimal("12.34567").compareTo(rows.getBigDecimal(1)));
                assertFalse(rows.next());
            }
        }
    }

    private com.fasterxml.jackson.databind.JsonNode articleJson(Path file, String action, int expected)
            throws Exception {
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        String[] args = {"--config", temp.resolve("cli.yaml").toString(), "--data-dir", temp.toString(),
                "--company-id", "71", "--year-id", "11", "--format", "json", "product", action, "--file", file.toString()};
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args, new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

    private com.fasterxml.jackson.databind.JsonNode articleImport(Path file, int expected, String... options)
            throws Exception {
        var args = new java.util.ArrayList<>(List.of("--config", temp.resolve("cli.yaml").toString(),
                "--data-dir", temp.toString(), "--company-id", "71", "--year-id", "11", "--format", "json",
                "product", "import", "--file", file.toString()));
        args.addAll(List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

    @Test
    void exportsOnlySelectedCompanyAndNeverOverwritesOrImportsStockQuantities() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            for (var register : Register.values()) {
                var input = book(register, "selected", new String[] {"001", "Selected", "12,34567", "4", "999"});
                var review = active.previewRegisterImport(register, input);
                assertEquals(1, active.applyRegisterImport(review));
            }
            var other = owner.select(72, 12);
            for (var register : Register.values()) {
                var input = book(register, "other", new String[] {"TWO", "Other"});
                assertEquals(1, other.applyRegisterImport(other.previewRegisterImport(register, input)));
            }
            var before = f.snapshot();
            var selected = owner.select(71, 11);
            assertEquals(0, selected.purchaseStock("001").onHand());
            var customers = selected.exportRegister(Register.CUSTOMERS, temp.resolve("customers-export.xlsx"));
            var exported = new CustomerSpreadsheetService().readForNormalizedImport(customers);
            assertEquals(List.of("001"), exported.stream().map(row -> row.number()).toList());
            assertEquals("Selected", exported.getFirst().value().getName());
            var articles = selected.exportRegister(Register.ARTICLES, temp.resolve("articles-export.xlsx"));
            try (var workbook = new org.dhatim.fastexcel.reader.ReadableWorkbook(Files.newInputStream(articles))) {
                var rows = workbook.getFirstSheet().read();
                assertEquals(2, rows.size());
                assertEquals("001", rows.getLast().getCell(0).getText());
                assertEquals(0, new java.math.BigDecimal("12.34567").compareTo(rows.getLast().getCell(2).asNumber()));
                assertEquals(0, rows.getLast().getCell(13).asNumber().intValueExact());
            }
            byte[] original = Files.readAllBytes(articles);
            assertThrows(FileAlreadyExistsException.class, () -> selected.exportRegister(Register.ARTICLES, articles));
            assertArrayEquals(original, Files.readAllBytes(articles));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void companyOnlyCustomerCliPreviewsAndRollsBackBeforeRetry() throws Exception {
        String url = "jdbc:hsqldb:file:" + Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url)) {
            execute(fixture, "ALTER TABLE customer ADD CONSTRAINT late_cli_customer CHECK (name <> 'Force SQL failure')");
        }
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var duplicate = book(Register.CUSTOMERS, "duplicate", new String[] {"0001", "First"},
                    new String[] {"0001", "Duplicate"});
            assertEquals(1, customerImport(duplicate, 0).required("invalidCount").asInt());
            assertEquals("CUSTOMER_IMPORT_INVALID", customerImport(duplicate, 1, "--apply").at("/error/code").asText());
            var batch = book(Register.CUSTOMERS, "batch", new String[] {"0001", "First"},
                    new String[] {"0002", "Force SQL failure"});
            assertEquals(2, customerImport(batch, 0).required("newCount").asInt());
            assertEquals("CUSTOMER_IMPORT_FAILED", customerImport(batch, 1, "--apply").at("/error/code").asText());
            assertEquals(2, customerImport(batch, 0).required("newCount").asInt());
            try (var db = java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                    var sql = db.createStatement()) {
                sql.execute("ALTER TABLE customer DROP CONSTRAINT late_cli_customer");
            }
            assertEquals(2, customerImport(batch, 0, "--apply").required("newCount").asInt());
            assertEquals(2, customerImport(batch, 0).required("duplicateCount").asInt());
            try (var owner = NormalizedFileApplication.openExisting(temp, NormalizedApplicationOwnerTest.CLOCK)) {
                var other = owner.select(72, 12).previewRegisterImport(Register.CUSTOMERS, batch);
                assertTrue(other.rows().stream().allMatch(row -> row.error() == null));
            }
        }
    }

    @Test
    void customerJsonSharesProfileValidationAndRollsBackOnAddressFailure() throws Exception {
        String url = "jdbc:hsqldb:file:" + Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url)) {
            execute(fixture, "UPDATE company SET contact_person='Company Contact' WHERE legacy_id=71");
            execute(fixture, "UPDATE customer_invoice SET customer_number='OLD'");
            execute(fixture, "ALTER TABLE customer_address ADD CONSTRAINT late_address CHECK (city <> 'Rollback')");
        }
        var input = temp.resolve("customer.json");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            Files.writeString(input, """
                    {"number":"OLD","name":"History"}
                    """);
            assertEquals("CUSTOMER_INVALID", customerJson(input, "validate", 71, 1).at("/error/code").asText());
            Files.writeString(input, """
                    {"number":"001","name":"New","deliveryAddress":{"city":"Rollback"}}
                    """);
            assertEquals("Company Contact", customerJson(input, "validate", 71, 0).at("/customer/ourContact").asText());
            assertEquals("DATABASE_FAILED", customerJson(input, "create", 71, 1).at("/error/code").asText());
            Files.writeString(input, """
                    {"number":"001","name":"New","invoiceAddress":{"postalCode":"01234"}}
                    """);
            assertTrue(customerJson(input, "create", 71, 0).required("created").asBoolean());
            assertEquals("CUSTOMER_INVALID", customerJson(input, "validate", 71, 1).at("/error/code").asText());
            assertTrue(customerJson(input, "validate", 72, 0).required("valid").asBoolean());
            try (var db = java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                    var sql = db.createStatement();
                    var rows = sql.executeQuery("SELECT postal_code FROM customer_address WHERE address_type='invoice'")) {
                assertTrue(rows.next());
                assertEquals("01234", rows.getString(1));
                assertFalse(rows.next());
            }
        }
    }

    private com.fasterxml.jackson.databind.JsonNode customerJson(Path file, String action, int company, int expected)
            throws Exception {
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        String[] args = {"--config", temp.resolve("cli.yaml").toString(), "--data-dir", temp.toString(),
                "--company-id", Integer.toString(company), "--format", "json", "customer", action, "--file", file.toString()};
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args, new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

    private com.fasterxml.jackson.databind.JsonNode customerImport(Path file, int expected, String... options)
            throws Exception {
        var args = new java.util.ArrayList<>(List.of("--config", temp.resolve("cli.yaml").toString(),
                "--data-dir", temp.toString(), "--company-id", "71", "--format", "json", "customer", "import",
                "--file", file.toString()));
        args.addAll(List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

    private Path book(Register register, String name, String[]... data) throws Exception {
        Path output = Files.createTempFile(temp, name, ".xlsx");
        try (var stream = Files.newOutputStream(output); var workbook = new Workbook(stream, "Bokfri", "1.1")) {
            var sheet = workbook.newWorksheet("Register");
            String[] columns = register == Register.CUSTOMERS
                    ? new String[] {"Kund-id", "Namn", "Telefon1", "Fakturaadress.Postnummer", "Leveransadress.Postort"}
                    : new String[] {"Produkt-id", "Beskrivning", "Försäljningspris", "Beställningspunkt", "Lagerantal"};
            for (int c = 0; c < columns.length; c++) sheet.value(0, c, columns[c]);
            for (int r = 0; r < data.length; r++) {
                for (int c = 0; c < data[r].length; c++) sheet.value(r + 1, c, data[r][c]);
            }
        }
        return output;
    }

    private static void execute(NormalizedApplicationOwnerTest.Fixture f, String sql) throws SQLException {
        try (var statement = f.anchor.createStatement()) { statement.executeUpdate(sql); }
        f.anchor.commit();
    }
}
