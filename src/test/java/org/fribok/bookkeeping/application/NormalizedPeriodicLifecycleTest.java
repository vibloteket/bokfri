package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.common.SSTaxCode;

class NormalizedPeriodicLifecycleTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 1);

    @Test
    void reschedulingPreservesIssuedInstallmentsAndRejectsRetiredPreviews(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("periodic");
        long id;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            var active = owner.select(71, 11);
            id = active.savePeriodicSeries(null, draft(DATE, 2, "Original"));
            var before = active.periodicLifecycle().getFirst();
            var first = active.previewPeriodicInvoice(id, 0, DATE);
            assertEquals("Original\r\n ", first.snapshot().details().text());
            var issued = active.generatePeriodicInvoice(first);
            assertThrows(IllegalArgumentException.class, () -> active.generatePeriodicInvoice(first));
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(before, draft(DATE, 1, "Stale")));
            var review = active.periodicLifecycle().getFirst();
            assertEquals(1, review.value().issued());
            assertThrows(IllegalArgumentException.class, () -> active.finishPeriodicSeries(review, true));
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(review, draft(DATE, 1, "Overlap")));
            var date = DATE.plusMonths(1);
            var beforeInvalid = f.snapshot();
            var replacement = draft(date, 1, "Replacement");
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(review,
                    new Draft(replacement.description(), replacement.customer(), replacement.start(),
                            replacement.count(), replacement.months(), "a".repeat(16385), replacement.lines())));
            assertEquals(beforeInvalid, f.snapshot());
            var stale = active.previewPeriodicInvoice(id, 1, date);
            active.savePeriodicSeries(review, replacement);
            assertThrows(SQLException.class, () -> active.generatePeriodicInvoice(stale));
            assertEquals("Original", f.value("SELECT description FROM periodic_invoice_instance_row "
                    + "WHERE periodic_invoice_id=" + id + " AND instance_row_number=0"));
            assertEquals("Original\r\n ", f.value("SELECT invoice_text FROM periodic_invoice_instance "
                    + "WHERE periodic_invoice_id=" + id + " AND row_number=0"));
            assertEquals("Original\r\n ", f.value("SELECT invoice_text FROM customer_invoice WHERE id=" + issued.id()));
            var unused = active.savePeriodicSeries(null, draft(date, 1, "Delete me"));
            active.finishPeriodicSeries(active.periodicLifecycle().stream().filter(r -> r.value().id() == unused)
                    .findFirst().orElseThrow(), true);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var date = DATE.plusMonths(1);
            var review = active.periodicLifecycle().getFirst();
            assertEquals(id, review.value().id());
            assertEquals("Replacement", review.value().draft().lines().getFirst().text());
            assertEquals("Replacement\r\n ", review.value().draft().invoiceText());
            var pending = active.pendingPeriodicInvoices(date).getFirst();
            var preview = active.previewPeriodicInvoice(id, pending.ordinal(), date);
            assertEquals("Replacement\r\n ", preview.snapshot().details().text());
            active.finishPeriodicSeries(review, false);
            assertTrue(active.pendingPeriodicInvoices(date).isEmpty());
            assertThrows(SQLException.class, () -> active.generatePeriodicInvoice(preview));
            assertEquals(1, active.periodicLifecycle().getFirst().value().issued());
        }
    }

    @Test
    void snapshotsTaxCurrencyAddressesAndRejectsChangedPendingGraph(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("periodic-customer");
        long id;
        int invoiceNumber;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('EUR',11.2345)");
                sql.executeUpdate("INSERT INTO payment_term(name,description) VALUES ('30','30 days')");
                sql.executeUpdate("UPDATE company SET tax_rate_1=25 WHERE legacy_id=71");
                sql.executeUpdate("UPDATE customer SET invoice_currency_code='EUR',payment_term_name='30',"
                        + "vat_free_sale=TRUE,eu_sale_commodity=TRUE WHERE company_id="
                        + "(SELECT id FROM company WHERE legacy_id=71)");
                sql.executeUpdate("INSERT INTO customer_address(customer_id,company_id,address_type,name,city) "
                        + "SELECT id,company_id,'invoice','Original address','Uppsala' FROM customer "
                        + "WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
                sql.executeUpdate("INSERT INTO customer_address(customer_id,company_id,address_type,name,city) "
                        + "SELECT id,company_id,'delivery','Original delivery','Uppsala' FROM customer "
                        + "WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
            }
            f.anchor.commit();
            var active = owner.select(71, 11);
            id = active.savePeriodicSeries(null, new Draft("Tax snapshot", "C1", DATE, 1, 1,
                    List.of(new Line("Taxed", BigDecimal.ONE, BigDecimal.TEN, 3010, SSTaxCode.TAXRATE_1))));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_added_state SET added=TRUE WHERE periodic_invoice_id=" + id);
            }
            f.anchor.commit();
            var inconsistent = active.periodicLifecycle().getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(inconsistent, draft(DATE, 1, "Unsafe")));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_added_state SET added=FALSE WHERE periodic_invoice_id=" + id);
                sql.executeUpdate("UPDATE currency SET exchange_rate=NULL WHERE code='EUR'");
            }
            f.anchor.commit();
            var noRate = active.periodicLifecycle().getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(noRate, draft(DATE, 1, "No rate")));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE currency SET exchange_rate=11.2345 WHERE code='EUR'");
            }
            f.anchor.commit();
            var review = active.periodicLifecycle().getFirst();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance SET customer_name='Changed' WHERE periodic_invoice_id=" + id);
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> active.savePeriodicSeries(review, draft(DATE, 1, "Stale")));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice_instance SET customer_name='First customer' WHERE periodic_invoice_id=" + id);
                sql.executeUpdate("UPDATE currency SET exchange_rate=22 WHERE code='EUR'");
                sql.executeUpdate("UPDATE customer SET vat_free_sale=FALSE WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
                sql.executeUpdate("UPDATE customer_address SET city='Changed' WHERE company_id=(SELECT id FROM company WHERE legacy_id=71)");
            }
            f.anchor.commit();
            var preview = active.previewPeriodicInvoice(id, 0, DATE);
            assertTrue(preview.snapshot().details().taxFree());
            assertTrue(preview.snapshot().details().euCommodity());
            assertEquals("EUR", preview.snapshot().details().currency());
            assertEquals(0, new BigDecimal("11.2345").compareTo(preview.snapshot().details().currencyRate()));
            assertEquals("Uppsala", preview.snapshot().addresses().getFirst().city());
            invoiceNumber = active.generatePeriodicInvoice(preview).number();
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var invoice = new org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore(db).listInvoices(71).stream()
                    .filter(row -> row.document().getNumber() == invoiceNumber).findFirst().orElseThrow().document();
            assertTrue(invoice.getTaxFree());
            assertTrue(invoice.getEuSaleCommodity());
            assertEquals(0, new BigDecimal("11.2345").compareTo(invoice.getCurrencyRate()));
            assertEquals("Uppsala", invoice.getInvoiceAddress().getCity());
            assertEquals(DATE.plusDays(30), invoice.getLocalDueDate());
        }
    }

    private static Draft draft(LocalDate date, int count, String description) {
        return new Draft(description, "C1", date, count, 1, description + "\r\n ",
                List.of(new Line(description, BigDecimal.ONE, BigDecimal.TEN, 3010, SSTaxCode.TAXRATE_0)));
    }
}
