package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyVatRates;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerInvoiceCreation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

class NormalizedCompanyVatRatesTest {
    @Test
    void updatesFutureInvoicesOnlyAndRejectsChangedReviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-vat-rates");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var rate = new BigDecimal("17.125");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            try (var connection = fixture.open()) {
                connection.setAutoCommit(false);
                var customer = SSCustomer.forPersistence();
                customer.setNumber("C1");
                customer.setName("New invoice customer");
                new NormalizedRegisterStore(connection).addCustomer(71, customer);
                // A missing stored rate is a legacy default, not an instruction to rewrite it.
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("UPDATE company SET tax_rate_2=NULL WHERE legacy_id=71");
                }
                connection.commit();
            }
            var selection = owner.select(71, 11);
            var review = selection.companyVatRates();
            assertNull(review.rates().second());
            var before = fixture.snapshot();
            assertThrows(IllegalArgumentException.class, () -> selection.saveCompanyVatRates(review,
                    new CompanyVatRates(new BigDecimal("100.1"), null, review.rates().third())));
            assertThrows(IllegalArgumentException.class, () -> selection.saveCompanyVatRates(review,
                    new CompanyVatRates(BigDecimal.ONE.scaleByPowerOfTen(-31), null, review.rates().third())));
            assertEquals(before, fixture.snapshot());
            var next = new CompanyVatRates(rate, null, review.rates().third());
            selection.saveCompanyVatRates(review, next);
            assertThrows(SQLException.class, () -> selection.saveCompanyVatRates(review, review.rates()));
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(after.get("COMPANY")::contains).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var when = LocalDate.of(2026, 3, 5);
            selection.createCustomerInvoice(new NormalizedCustomerInvoiceCreation.Draft("C1", when,
                    when.plusDays(20), List.of(new NormalizedCustomerInvoiceCreation.Row("Service",
                            BigDecimal.ONE, BigDecimal.valueOf(100), 3010, SSTaxCode.TAXRATE_1))));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyVatRates(review, next));
            assertNotEquals(0, rate.compareTo(other.companyVatRates().rates().first()));
        }
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                var owner = new NormalizedApplicationOwner(
                        () -> DriverManager.getConnection(url + ";ifexists=true", "sa", ""), clock)) {
            var rates = owner.select(71, 11).companyVatRates().rates();
            assertEquals(0, rate.compareTo(rates.first()));
            assertNull(rates.second());
            var invoices = new NormalizedInvoiceStore(connection).getInvoices(71);
            var original = invoices.stream().filter(invoice -> invoice.getNumber() == 1).findFirst().orElseThrow();
            var created = invoices.stream().filter(invoice -> invoice.getNumber() != 1).findFirst().orElseThrow();
            assertNull(original.getStoredTaxRates().get(0));
            assertEquals(0, rate.compareTo(created.getStoredTaxRates().get(0)));
            assertEquals(0, BigDecimal.valueOf(12).compareTo(created.getStoredTaxRates().get(1)));
        }
    }

    @Test
    void cliPreviewsExactRatesAndPreservesOmittedValues(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var before = cli(temp, 0).required("current");
            var preview = cli(temp, 0, "--first", "17.125");
            assertEquals(0, new BigDecimal("17.125").compareTo(preview.at("/proposed/first").decimalValue()));
            assertFalse(preview.required("committed").asBoolean());
            assertEquals("COMPANY_VAT_RATES_INVALID", cli(temp, 1, "--second", "100.001").at("/error/code").asText());
            assertEquals(before, cli(temp, 0).required("current"));
            assertTrue(cli(temp, 0, "--first", "17.125", "--commit").required("committed").asBoolean());
            var after = cli(temp, 0).required("current");
            assertEquals(0, new BigDecimal("17.125").compareTo(after.required("first").decimalValue()));
            assertEquals(before.required("second"), after.required("second"));
            assertEquals(before.required("third"), after.required("third"));
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode cli(Path data, int expected, String... options)
            throws Exception {
        var args = new java.util.ArrayList<>(List.of("--config", data.resolve("cli.yaml").toString(),
                "--data-dir", data.toString(), "--company-id", "71", "--year-id", "11", "--format", "json",
                "company", "vat-rates"));
        args.addAll(List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

}
