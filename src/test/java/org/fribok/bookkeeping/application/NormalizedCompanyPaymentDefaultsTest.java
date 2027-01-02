package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyPaymentDefaults;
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

class NormalizedCompanyPaymentDefaultsTest {
    @Test
    void updatesFutureInvoicesOnlyAndRejectsChangedReviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-payment-defaults");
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
                    sql.executeUpdate("UPDATE company SET reminder_fee=NULL WHERE legacy_id=71");
                }
                connection.commit();
            }
            var selection = owner.select(71, 11);
            var review = selection.companyPaymentDefaults();
            assertNull(review.defaults().reminderFee());
            var before = fixture.snapshot();
            assertThrows(IllegalArgumentException.class, () -> selection.saveCompanyPaymentDefaults(review,
                    new CompanyPaymentDefaults(new BigDecimal("100.1"), null)));
            assertThrows(IllegalArgumentException.class, () -> selection.saveCompanyPaymentDefaults(review,
                    new CompanyPaymentDefaults(rate, new BigDecimal("0.001"))));
            assertEquals(before, fixture.snapshot());
            var next = new CompanyPaymentDefaults(rate, new BigDecimal("49.95"));
            selection.saveCompanyPaymentDefaults(review, next);
            assertThrows(SQLException.class, () -> selection.saveCompanyPaymentDefaults(review, review.defaults()));
            var after = fixture.snapshot();
            assertEquals(1, before.get("COMPANY").stream().filter(after.get("COMPANY")::contains).count());
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var when = LocalDate.of(2026, 3, 5);
            selection.createCustomerInvoice(new NormalizedCustomerInvoiceCreation.Draft("C1", when,
                    when.plusDays(20), List.of(new NormalizedCustomerInvoiceCreation.Row("Service",
                            BigDecimal.ONE, BigDecimal.valueOf(100), 3010, SSTaxCode.TAXRATE_1))));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.saveCompanyPaymentDefaults(review, next));
            assertNull(other.companyPaymentDefaults().defaults().interest());
        }
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "sa", "");
                var owner = new NormalizedApplicationOwner(
                        () -> DriverManager.getConnection(url + ";ifexists=true", "sa", ""), clock)) {
            var rates = owner.select(71, 11).companyPaymentDefaults().defaults();
            assertEquals(0, rate.compareTo(rates.interest()));
            assertEquals(0, new BigDecimal("49.95").compareTo(rates.reminderFee()));
            var invoices = new NormalizedInvoiceStore(connection).getInvoices(71);
            var original = invoices.stream().filter(invoice -> invoice.getNumber() == 1).findFirst().orElseThrow();
            var created = invoices.stream().filter(invoice -> invoice.getNumber() != 1).findFirst().orElseThrow();
            assertNull(original.getStoredDelayInterest());
            assertEquals(0, rate.compareTo(created.getStoredDelayInterest()));
        }
    }
}
