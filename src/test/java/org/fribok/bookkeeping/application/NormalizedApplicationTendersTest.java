package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Line;
import org.fribok.bookkeeping.service.order.NormalizedTenders.Draft;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationTendersTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 1);

    @Test
    void persistsEditedAndCopiedValuesAcrossReopenWithoutWritingOtherDomains(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("quotations");
        long copyId;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                NormalizedApplicationCustomerOrdersTest.seed(f);
                execute(f, "INSERT INTO company_auto_increment SELECT id,'tender',40 FROM company WHERE legacy_id=71");
                var before = f.snapshot();
                var active = owner.select(71, 11);
                var created = active.createTender(draft("Original"));
                assertEquals(41, created.number());
                var old = active.tender(created.id()).orElseThrow();
                assertEquals(2, old.draft().lines().size());
                var updated = new Draft(DATE, DATE.plusDays(20), "C1", "Edited", old.draft().lines());
                assertEquals(41, active.updateTender(old, updated).number());
                assertThrows(IllegalArgumentException.class, () -> active.deleteTender(old));
                assertThrows(IllegalArgumentException.class, () -> active.copyTender(old));
                var reviewed = active.tender(created.id()).orElseThrow();
                var copy = active.copyTender(reviewed);
                copyId = copy.id();
                assertEquals(42, copy.number());
                assertNotEquals(created.id(), copy.id());
                assertEquals(reviewed.draft(), active.tender(copy.id()).orElseThrow().draft());
                active.deleteTender(reviewed);
                assertTrue(active.tender(created.id()).isEmpty());
                var other = owner.select(72, 12);
                assertTrue(other.tenders().isEmpty());
                assertTrue(other.tender(copyId).isEmpty());
                assertThrows(IllegalArgumentException.class, () -> other.copyTender(reviewed));
                assertThrows(SQLException.class, () -> active.copyTender(reviewed));
                var after = f.snapshot();
                after.keySet().removeIf(t -> t.equals("TENDER") || t.startsWith("TENDER_") || t.equals("COMPANY_AUTO_INCREMENT"));
                before.keySet().retainAll(after.keySet());
                assertEquals(before, after);
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                var copy = active.tender(copyId).orElseThrow();
                assertEquals(42, copy.header().number());
                assertEquals(DATE.plusDays(20), copy.draft().expires());
                assertEquals("Edited", copy.draft().text());
                assertEquals(new BigDecimal("1.25"), copy.draft().lines().getFirst().quantity());
                active.deleteTender(copy);
                assertEquals(43, active.createTender(draft("Next")).number());
            }
        }
    }

    @Test
    void linkedSourceIsReadOnlyButCanBeCopiedWithoutLinkAndPrintState() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            var active = owner.select(71, 11);
            var source = active.createTender(draft("Linked"));
            var old = active.tender(source.id()).orElseThrow();
            execute(f, "UPDATE tender SET order_number=9,printed=TRUE WHERE id=" + source.id());
            assertThrows(IllegalArgumentException.class, () -> active.copyTender(old));
            var current = active.tender(source.id()).orElseThrow();
            assertThrows(IllegalArgumentException.class, () -> active.updateTender(current, draft("Blocked")));
            assertThrows(IllegalArgumentException.class, () -> active.deleteTender(current));
            var copy = active.copyTender(current);
            assertNull(copy.order());
            assertEquals(current.draft(), active.tender(copy.id()).orElseThrow().draft());
            assertEquals("FALSE", f.value("SELECT printed FROM tender WHERE id=" + copy.id()).toUpperCase());
            assertEquals(9, active.tender(source.id()).orElseThrow().header().order());
        }
    }

    @Test
    void rollsBackFailedRowAndRejectsExpiryBeforeQuotationDate() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            execute(f, "ALTER TABLE tender_row ADD CONSTRAINT tender_test CHECK(description <> 'FAIL')");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var valid = draft("Text");
            assertThrows(SQLException.class, () -> active.createTender(new Draft(DATE, null, "C1", null,
                    List.of(valid.lines().getFirst(), new Line(null, null, "FAIL", BigDecimal.ONE, BigDecimal.TEN)))));
            assertThrows(IllegalArgumentException.class, () -> active.createTender(
                    new Draft(DATE, DATE.minusDays(1), "C1", null, valid.lines())));
            assertEquals(before, f.snapshot());
            assertEquals(1, active.createTender(valid).number());
        }
    }

    @Test
    void convertsExactlyOnceAndRollsBackWhenLateLinkFails(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("conversion");
        long orderId;
        int invoiceNumber;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                NormalizedApplicationCustomerOrdersTest.seed(f);
                execute(f, "UPDATE product SET tax_code='TAXRATE_0' WHERE number='ITEM'");
                execute(f, "INSERT INTO product_default_account SELECT id,'Sales',3010 FROM product WHERE number='ITEM'");
                execute(f, "MERGE INTO account a USING (SELECT id FROM accounting_year WHERE legacy_id=11) y "
                        + "ON (a.accounting_year_id=y.id AND a.number=3010) WHEN NOT MATCHED THEN INSERT "
                        + "(accounting_year_id,number,active,project_required,result_unit_required) "
                        + "VALUES(y.id,3010,TRUE,FALSE,FALSE)");
                var active = owner.select(71, 11);
                var tender = active.createTender(new Draft(DATE, null, "C1", null, List.of(
                        new Line(null, "ITEM", "Article", BigDecimal.ONE, new BigDecimal("8.125")))));
                var reviewed = active.tender(tender.id()).orElseThrow();
                var stale = active.previewTenderOrder(reviewed, DATE);
                active.updateTender(reviewed, new Draft(DATE, null, "C1", "Changed", reviewed.draft().lines()));
                assertThrows(IllegalArgumentException.class, () -> active.confirmSaleConversion(stale));
                var current = active.tender(tender.id()).orElseThrow();
                var preview = active.previewTenderOrder(current, DATE);
                assertEquals(1, preview.value().stock().getFirst().reservedAfter());
                var independent = active.previewTenderOrder(current, DATE);
                var order = active.confirmSaleConversion(preview);
                orderId = order.id();
                assertThrows(IllegalArgumentException.class, () -> active.confirmSaleConversion(preview));
                assertThrows(IllegalArgumentException.class, () -> active.confirmSaleConversion(independent));
                assertEquals(order.number(), active.tender(tender.id()).orElseThrow().header().order());
                var orderReview = active.customerOrder(orderId).orElseThrow();
                var invoice = active.previewOrderInvoice(orderReview, DATE);
                assertEquals(1, invoice.value().stock().getFirst().after());
                assertEquals(0, invoice.value().stock().getFirst().reservedAfter());
                execute(f, "ALTER TABLE customer_order ADD CONSTRAINT block_invoice_link CHECK(invoice_number IS NULL)");
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> active.confirmSaleConversion(invoice));
                assertEquals(before, f.snapshot());
                execute(f, "ALTER TABLE customer_order DROP CONSTRAINT block_invoice_link");
                invoiceNumber = active.confirmSaleConversion(active.previewOrderInvoice(orderReview, DATE)).number();
                assertEquals("FALSE", f.value("SELECT entered FROM customer_invoice WHERE number=" + invoiceNumber).toUpperCase());
                assertEquals(Integer.toString(order.number()), f.value("SELECT order_numbers FROM customer_invoice WHERE number=" + invoiceNumber));
                var other = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> other.confirmSaleConversion(independent));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                assertEquals(invoiceNumber, active.customerOrder(orderId).orElseThrow().header().invoice());
                var stock = active.stockOverview().stream().filter(row -> "ITEM".equals(row.number())).findFirst().orElseThrow();
                assertEquals(1, stock.onHand());
                assertEquals(0, stock.reserved());
                assertEquals(3, stock.ordered());
            }
        }
    }

    private static Draft draft(String text) {
        return new Draft(DATE, DATE.plusDays(10), "C1", text, List.of(
                new Line(null, "ITEM", "Article", new BigDecimal("1.25"), new BigDecimal("8.125")),
                new Line(null, null, "Manual", BigDecimal.ONE, BigDecimal.TEN)));
    }

    private static void execute(NormalizedApplicationOwnerTest.Fixture f, String sql) throws SQLException {
        try (var statement = f.anchor.createStatement()) { statement.executeUpdate(sql); }
        f.anchor.commit();
    }
}
