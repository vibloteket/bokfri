package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.fribok.bookkeeping.dataformat.*;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore.Metadata;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerDocumentMetadataAdapter;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierJournalAdapter;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService.EmptyJournalException;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierDocumentMetadataService.Kind;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Line;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.OrderDraft;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Stock;
import org.fribok.bookkeeping.service.purchase.NormalizedReceiptInvoiceDraft.Input;
import org.junit.jupiter.api.Test;

import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

import org.fribok.bookkeeping.service.stock.NormalizedOutboundDelivery;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

class NormalizedApplicationOwnerTest {
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-20T14:00:00Z"), ZoneOffset.UTC);

    @Test
    void constructionIsLazyAndCatalogueIsImmutableReadOnlyScopedAndDetached() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            assertEquals(0, f.opens.get());
            var before = f.snapshot();
            var companies = owner.companies();
            assertEquals(2, companies.size());
            assertThrows(UnsupportedOperationException.class, () -> companies.clear());
            var first = companies.stream().filter(c -> c.id() == 71).findFirst().orElseThrow();
            assertEquals(
                    List.of(11),
                    first.years().stream().map(NormalizedApplicationOwner.Year::id).toList());
            assertThrows(UnsupportedOperationException.class, () -> first.years().clear());
            assertEquals(before, f.snapshot());
            assertEquals(f.opens.get(), f.closes.get());
        }
    }

    @Test
    void bothDocumentFamiliesShareSelectionAndNoDatabaseOrLegacySelectionIsWritten()
            throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK);
                var guard = new LegacyGuard()) {
            var before = f.snapshot();
            var selected = owner.select(71, 11);
            assertEquals(71, selected.company().id());
            assertEquals(11, selected.year().id());
            assertEquals(
                    List.of(f.customer),
                    selected.customers().documents().invoices().stream().map(d -> d.id()).toList());
            assertEquals(
                    List.of(f.supplier),
                    selected.suppliers().documents().invoices().stream().map(d -> d.id()).toList());
            assertEquals(before, f.snapshot());
            assertEquals(f.opens.get(), f.closes.get());
        }
    }

    @Test
    void invalidSelectionRetainsOldLeaseAndSuccessfulReplacementInvalidatesAllOldFactories()
            throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var old = owner.select(71, 11);
            var adapter = old.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            assertThrows(SQLException.class, () -> owner.select(71, 12));
            assertThrows(SQLException.class, () -> owner.select(-1, 11));
            assertTrue(old.isActive());
            old.customers().documents();
            var next = owner.select(72, 12);
            assertFalse(old.isActive());
            assertTrue(next.isActive());
            int opens = f.opens.get();
            var before = f.snapshot();
            assertThrows(SQLException.class, old.customers()::documents);
            assertThrows(SQLException.class, old.suppliers()::documents);
            assertThrows(SQLException.class, () -> adapter.save(loaded, "Wrong old write", null));
            assertEquals(opens, f.opens.get());
            assertEquals(before, f.snapshot());
            assertTrue(next.customers().documents().invoices().isEmpty());
            assertTrue(next.suppliers().documents().invoices().isEmpty());
        }
    }

    @Test
    void periodicReadsUseTheActiveCompanyAndRefuseIncompleteSnapshots() throws Exception {
        var through = LocalDate.of(2026, 6, 1);
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPeriodic(f.anchor);
            var before = f.snapshot();
            var first = owner.select(71, 11);
            var series = first.periodicSeries();
            long firstId = 2147483648L + 71;
            assertEquals(List.of(firstId), series.stream().map(NormalizedPeriodicInvoiceStore.Series::id).toList());
            assertThrows(UnsupportedOperationException.class, series::clear);
            assertTrue(first.pendingPeriodicInvoices(through.minusDays(1)).isEmpty());
            assertEquals(firstId, first.pendingPeriodicInvoices(through).getFirst().periodicId());
            var other = owner.select(72, 12);
            assertEquals(firstId + 1, other.periodicSeries().getFirst().id());
            assertEquals(firstId + 1, other.pendingPeriodicInvoices(through).getFirst().periodicId());
            int opens = f.opens.get();
            assertThrows(SQLException.class, first::periodicSeries);
            assertThrows(SQLException.class, () -> first.pendingPeriodicInvoices(through));
            assertEquals(opens, f.opens.get());
            assertEquals(opens, f.closes.get());
            assertEquals(before, f.snapshot());
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("DELETE FROM periodic_invoice_snapshot WHERE invoice_index=-1"
                        + " AND periodic_invoice_id=" + (firstId + 1));
            }
            f.anchor.commit();
            var incomplete = f.snapshot();
            assertTrue(assertThrows(SQLException.class, other::periodicSeries).getMessage()
                    .contains("PERIODIC_SNAPSHOT_RECOVERY_REQUIRED"));
            assertThrows(SQLException.class, () -> other.pendingPeriodicInvoices(through));
            assertEquals(incomplete, f.snapshot());
            assertFalse(owner.isBlocked());
        }
    }

    @Test
    void periodicDescriptionEditIsScopedAndDoesNotChangeInstallments() throws Exception {
        var date = LocalDate.of(2026, 6, 2);
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPeriodic(f.anchor);
            var first = owner.select(71, 11);
            var original = first.periodicSeries().getFirst();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE periodic_invoice SET period_months=3 WHERE id=" + original.id());
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertFalse(first.updatePeriodicSeriesDescription(original, "Stale schedule"));
            assertEquals(before, f.snapshot());
            var current = first.periodicSeries().getFirst();
            var pending = first.pendingPeriodicInvoices(date);
            f.failure.set("before");
            assertTrue(first.updatePeriodicSeriesDescription(current, current.description()));
            assertEquals("before", f.failure.get(), "An unchanged description must not commit");
            f.failure.set("");
            assertTrue(first.updatePeriodicSeriesDescription(current, current.description() + " "));
            var saved = first.periodicSeries().getFirst();
            assertEquals(new NormalizedPeriodicInvoiceStore.Series(current.id(), current.number(),
                    current.startDate(), current.count(), current.periodMonths(), current.description() + " ",
                    current.templatePresent()), saved);
            assertFalse(first.updatePeriodicSeriesDescription(current, "Stale"));
            assertEquals(pending, first.pendingPeriodicInvoices(date));
            var after = f.snapshot();
            assertNotEquals(before.remove("PERIODIC_INVOICE"), after.remove("PERIODIC_INVOICE"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertFalse(other.updatePeriodicSeriesDescription(saved, "Foreign"));
            assertThrows(SQLException.class, () -> first.updatePeriodicSeriesDescription(saved, "Retired"));
            assertEquals(other.company().name(), other.periodicSeries().getFirst().description());
        }
    }

    @Test
    void uncertainPeriodicDescriptionCommitBlocksAllActions() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPeriodic(f.anchor);
                var chosen = owner.select(71, 11);
                var series = chosen.periodicSeries().getFirst();
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> chosen.updatePeriodicSeriesDescription(series, null));
                assertTrue(owner.isBlocked());
                int opens = f.opens.get();
                assertThrows(SQLException.class, chosen.customers()::documents);
                assertThrows(SQLException.class, () -> chosen.updatePeriodicSeriesDescription(series, "Retry"));
                assertEquals(opens, f.opens.get());
                assertEquals(failure.equals("after") ? null : series.description(), f.value(
                        "SELECT description FROM periodic_invoice WHERE id=" + series.id()));
            }
        }
    }

    static void seedPeriodic(Connection connection) throws SQLException {
        try (var s = connection.createStatement()) {
            s.executeUpdate("""
                    INSERT INTO periodic_invoice(id,legacy_id,company_id,number,description,
                        append_period,append_information,template_tax_free,template_eu_sale_commodity,
                        template_eu_sale_third_party_commodity,template_printed,template_entered,
                        template_reminder_count,template_interest_invoiced,template_stock_influencing)
                    SELECT 2147483648+CAST(legacy_id AS BIGINT),legacy_id,id,7,name,
                        FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE FROM company
                    """);
            s.executeUpdate("INSERT INTO periodic_invoice_snapshot SELECT id,-1,FALSE FROM periodic_invoice");
            s.executeUpdate("""
                    INSERT INTO periodic_invoice_instance(periodic_invoice_id,row_number,invoice_number,
                        invoice_date,tax_free,eu_sale_commodity,eu_sale_third_party_commodity,
                        printed,entered,reminder_count,interest_invoiced,stock_influencing,added)
                    SELECT id,0,1,DATE '2026-06-01',FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE,FALSE
                    FROM periodic_invoice
                    """);
            s.executeUpdate("INSERT INTO periodic_invoice_snapshot SELECT id,0,TRUE FROM periodic_invoice");
            s.executeUpdate("INSERT INTO periodic_invoice_added_state SELECT id,0,1,FALSE FROM periodic_invoice");
            s.executeUpdate("UPDATE periodic_invoice_instance SET customer_number='C1',customer_name='Stored'");
            s.executeUpdate("""
                    INSERT INTO periodic_invoice_instance_row(periodic_invoice_id,instance_row_number,row_number,
                        description,unit_price,quantity,tax_code,account_number)
                    SELECT id,0,0,'Service',125,1,'TAXRATE_0',3010 FROM periodic_invoice
                    """);
        }
        connection.commit();
    }

    @Test
    void periodicConfirmationIsReadOnlyScopedAndSingleUse() throws Exception {
        var date = LocalDate.of(2026, 6, 2);
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPeriodic(f.anchor);
            var before = f.snapshot();
            var first = owner.select(71, 11);
            long id = first.periodicSeries().getFirst().id();
            assertThrows(SQLException.class, () -> first.previewPeriodicInvoice(id + 1, 0, date));
            assertThrows(IllegalArgumentException.class, () -> first.previewPeriodicInvoice(id, 0, date.plusYears(1)));
            var retired = first.previewPeriodicInvoice(id, 0, date);
            assertEquals(before, f.snapshot());
            var other = owner.select(72, 12);
            assertThrows(SQLException.class, () -> first.generatePeriodicInvoice(retired));
            assertThrows(IllegalArgumentException.class, () -> other.generatePeriodicInvoice(retired));
            var selected = owner.select(71, 11);
            var stale = selected.previewPeriodicInvoice(id, 0, date);
            assertEquals("Service", stale.snapshot().lines().getFirst().description());
            try (var update = f.anchor.prepareStatement("""
                    UPDATE periodic_invoice_instance_row SET description='Updated service'
                    WHERE periodic_invoice_id=?
                    """)) {
                update.setLong(1, id);
                assertEquals(1, update.executeUpdate());
            }
            f.anchor.commit();
            assertTrue(assertThrows(SQLException.class, () -> selected.generatePeriodicInvoice(stale))
                    .getMessage().contains("PERIODIC_INSTALLMENT_STALE"));
            assertFalse(owner.isBlocked());
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer_invoice"));
            assertThrows(IllegalArgumentException.class, () -> selected.generatePeriodicInvoice(stale));
            var preview = selected.previewPeriodicInvoice(id, 0, date);
            assertEquals(date, preview.issueDate());
            assertEquals("Updated service", preview.snapshot().lines().getFirst().description());
            assertEquals(2, selected.generatePeriodicInvoice(preview).number());
            assertThrows(IllegalArgumentException.class, () -> selected.generatePeriodicInvoice(preview));
            assertTrue(selected.pendingPeriodicInvoices(date).isEmpty());
            assertEquals(1, owner.select(72, 12).pendingPeriodicInvoices(date).size());
            assertEquals("2", f.value("SELECT COUNT(*) FROM customer_invoice"));
        }
    }

    @Test
    void uncertainPeriodicCommitFencesTheWholeOwnerBeforeAndAfterDurability() throws Exception {
        var date = LocalDate.of(2026, 6, 2);
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPeriodic(f.anchor);
                var selected = owner.select(71, 11);
                long id = selected.periodicSeries().getFirst().id();
                var preview = selected.previewPeriodicInvoice(id, 0, date);
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selected.generatePeriodicInvoice(preview));
                assertTrue(owner.isBlocked());
                int opens = f.opens.get();
                assertThrows(SQLException.class, selected.customers()::documents);
                assertThrows(SQLException.class, () -> selected.previewPeriodicInvoice(id, 0, date));
                assertThrows(SQLException.class, () -> selected.generatePeriodicInvoice(preview));
                assertEquals(opens, f.opens.get());
                String expected = failure.equals("after") ? "TRUE" : "FALSE";
                assertEquals(expected, f.value("SELECT added FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id).toUpperCase(java.util.Locale.ROOT));
                assertEquals(expected, f.value("SELECT added FROM periodic_invoice_added_state WHERE periodic_invoice_id=" + id).toUpperCase(java.util.Locale.ROOT));
                assertEquals(failure.equals("after") ? "2" : "1", f.value("SELECT COUNT(*) FROM customer_invoice"));
            }
        }
    }

    @Test
    void supplierContactsUseCurrentCompanyAndRequireExactSnapshot() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedSupplierContacts(f);
            var first = owner.select(71, 11);
            var expected = first.supplierContacts().getFirst();
            assertEquals(2147483719L, expected.id());
            assertEquals("Old ", expected.phone());
            assertTrue(first.updateSupplierContact(expected, "New", "", "new@example.test"));
            assertFalse(first.updateSupplierContact(expected, "Stale", null, null));
            var saved = first.supplierContacts().getFirst();
            assertEquals("New", saved.phone());
            assertEquals("", saved.phone2());
            assertEquals("new@example.test", saved.email());

            var other = owner.select(72, 12);
            assertThrows(SQLException.class, first::supplierContacts);
            assertThrows(SQLException.class, () -> first.updateSupplierContact(saved, "Retired", null, null));
            assertFalse(other.updateSupplierContact(saved, "Foreign", null, null));
            var foreign = other.supplierContacts().getFirst();
            assertEquals(expected.number(), foreign.number());
            assertEquals("Old ", foreign.phone());
            assertNull(foreign.email());
            assertEquals(saved, owner.select(71, 11).supplierContacts().getFirst());
        }
    }

    @Test
    void supplierContactCommitFailureFencesOtherOperationsBeforeAndAfterDurability() throws Exception {
        for (boolean durable : List.of(false, true)) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedSupplierContacts(f);
                var selected = owner.select(71, 11);
                f.failure.set(durable ? "after" : "before");
                var expected = selected.supplierContacts().getFirst();
                assertFalse(owner.isBlocked(), "Read must not attempt a commit");
                assertThrows(SQLException.class, () -> selected.updateSupplierContact(expected, "New", null, null));
                assertTrue(owner.isBlocked());
                int opens = f.opens.get();
                assertThrows(SQLException.class, selected::supplierContacts);
                assertThrows(SQLException.class, () -> selected.updateSupplierContact(expected, "Retry", null, null));
                assertThrows(SQLException.class, selected.customers()::documents);
                assertThrows(SQLException.class, () -> owner.select(72, 12));
                assertEquals(opens, f.opens.get());
                assertEquals(durable ? "New" : "Old ", f.value("SELECT phone FROM supplier WHERE id=" + expected.id()));
                assertEquals("Old ", f.value("SELECT phone FROM supplier WHERE id=2147483720"));
            }
        }
    }

    @Test
    void supplierCreationRejectsHistoricalNumbersAndUsesCompanyScopedNumbering() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedSupplierContacts(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE supplier SET number='DUP  ', outpayment_number=40 WHERE legacy_id=71");
                sql.executeUpdate("UPDATE supplier_invoice SET supplier_number='OLD-INVOICE' WHERE id=" + f.supplier);
                sql.executeUpdate("""
                        INSERT INTO supplier_credit_invoice(legacy_id,company_id,supplier_number,entered,bgc_entered,
                            stock_influencing)
                        SELECT 1,id,'OLD-CREDIT',FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("""
                        INSERT INTO purchase_order(legacy_id,company_id,supplier_number,printed,stock_influencing)
                        SELECT 1,id,'OLD-ORDER',FALSE,FALSE FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("""
                        INSERT INTO product(legacy_id,company_id,supplier_number,expired,stock_goods)
                        SELECT 1,id,'OLD-PRODUCT',FALSE,FALSE FROM company WHERE legacy_id=71
                        """);
            }
            f.anchor.commit();
            var before = f.snapshot();
            var first = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class, () -> first.createSupplier(supplierDraft(" \t")));
            for (var number : List.of("DUP", "OLD-INVOICE", "OLD-CREDIT", "OLD-ORDER", "OLD-PRODUCT")) {
                assertTrue(first.createSupplier(supplierDraft(number)).isEmpty(), number);
            }
            assertEquals(before, f.snapshot());
            var created = first.createSupplier(supplierDraft(" NEW ")).orElseThrow();
            assertEquals("NEW", created.number());
            assertEquals("41", f.value("SELECT outpayment_number FROM supplier WHERE id=" + created.id()));
            assertTrue(first.createSupplier(supplierDraft("NEW")).isEmpty());
            var second = owner.select(72, 12);
            assertThrows(SQLException.class, () -> first.createSupplier(supplierDraft("RETIRED")));
            var other = second.createSupplier(supplierDraft("NEW")).orElseThrow();
            assertNotEquals(created.id(), other.id());
            assertEquals("1", f.value("SELECT outpayment_number FROM supplier WHERE id=" + other.id()));
            assertTrue(second.createSupplier(supplierDraft("OLD-INVOICE")).isPresent());
            var after = f.snapshot();
            after.put("SUPPLIER", before.get("SUPPLIER"));
            after.put("SUPPLIER_ADDRESS", before.get("SUPPLIER_ADDRESS"));
            assertEquals(before, after, "No changes outside the supplier register");
        }
    }

    @Test
    void supplierCreationRollsBackWhenAddressCannotBeWritten() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address ADD CONSTRAINT test_address CHECK(name <> 'New supplier')");
            }
            f.anchor.commit();
            var before = f.snapshot();
            var selection = owner.select(71, 11);
            assertThrows(SQLException.class, () -> selection.createSupplier(supplierDraft("NEW")));
            assertFalse(owner.isBlocked());
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address DROP CONSTRAINT test_address");
            }
            f.anchor.commit();
            var created = selection.createSupplier(supplierDraft("NEW")).orElseThrow();
            assertEquals("1", f.value("SELECT outpayment_number FROM supplier WHERE id=" + created.id()));
            assertEquals("New supplier", f.value("SELECT name FROM supplier_address WHERE supplier_id=" + created.id()));
        }
    }

    @Test
    void uncertainSupplierCreationCannotBeRetriedBeforeOrAfterDurability() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                var selection = owner.select(71, 11);
                var draft = supplierDraft("NEW");
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selection.createSupplier(draft));
                assertTrue(owner.isBlocked());
                int opens = f.opens.get();
                assertThrows(SQLException.class, () -> selection.createSupplier(draft));
                assertThrows(SQLException.class, selection::supplierContacts);
                assertThrows(SQLException.class, selection.customers()::documents);
                assertThrows(SQLException.class, () -> owner.select(72, 12));
                assertEquals(opens, f.opens.get());
                String count = failure.equals("after") ? "1" : "0";
                assertEquals(count, f.value("SELECT COUNT(*) FROM supplier"));
                assertEquals(count, f.value("SELECT COUNT(*) FROM supplier_address"));
            }
        }
    }

    @Test
    void supplierWorkbookImportRechecksPreviewAndRollsBackAsABatch(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws Exception {
        var file = temp.resolve("suppliers.xlsx");
        var url = "jdbc:hsqldb:file:" + temp.resolve("suppliers");
        writeSupplierWorkbook(file, List.of("0001", "0002"));
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE supplier_address ADD CONSTRAINT import_failure CHECK(name <> 'Address 0002')");
                    sql.executeUpdate("UPDATE supplier_invoice SET supplier_number='OLD ' WHERE id=" + f.supplier);
                }
                f.anchor.commit();
                var invalidFile = temp.resolve("invalid.xlsx");
                writeSupplierWorkbook(invalidFile, List.of("OLD", "NEW", "NEW", ""));
                var selected = owner.select(71, 11);
                var before = f.snapshot();
                var invalid = selected.previewSupplierImport(invalidFile);
                assertEquals(List.of(2, 4, 5), invalid.entries().stream().filter(e -> e.error() != null)
                        .map(e -> e.row().spreadsheetRow()).toList());
                assertThrows(IllegalArgumentException.class, () -> selected.applySupplierImport(invalid));
                var preview = selected.previewSupplierImport(file);
                assertEquals(List.of(1, 2), preview.entries().stream().map(e -> e.outpaymentNumber()).toList());
                assertEquals(before, f.snapshot());
                assertThrows(SQLException.class, () -> selected.applySupplierImport(preview));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE supplier_address DROP CONSTRAINT import_failure");
                }
                f.anchor.commit();
                selected.createSupplier(supplierDraft("OTHER")).orElseThrow();
                assertThrows(IllegalArgumentException.class, () -> selected.applySupplierImport(preview));
                var fresh = selected.previewSupplierImport(file);
                writeSupplierWorkbook(file, List.of("CHANGED-ON-DISK"));
                assertEquals(2, selected.applySupplierImport(fresh));
                assertThrows(IllegalArgumentException.class, () -> selected.applySupplierImport(fresh));
                var other = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> other.applySupplierImport(fresh));
                assertTrue(other.supplierContacts().isEmpty());
            }
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
                var found = new NormalizedRegisterStore(db).getSuppliers(71).stream()
                        .filter(supplier -> supplier.getNumber().startsWith("000")).toList();
                assertEquals(List.of("0001", "0002"), found.stream().map(supplier -> supplier.getNumber()).toList());
                var first = found.getFirst();
                assertEquals(2, first.getOutpaymentNumber());
                assertEquals("0123-4567", first.getBankgiro());
                assertEquals("Address 0001", first.getAddress().getName());
                assertNull(first.getStoredCurrency());
            }
        }
    }

    @Test
    void supplierWorkbookImportFencesUncertainCommit(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws Exception {
        var file = temp.resolve("suppliers.xlsx");
        writeSupplierWorkbook(file, List.of("0001", "0002"));
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                var selection = owner.select(71, 11);
                var preview = selection.previewSupplierImport(file);
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selection.applySupplierImport(preview));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selection.applySupplierImport(preview));
                assertEquals(failure.equals("after") ? "2" : "0", f.value("SELECT COUNT(*) FROM supplier"));
            }
        }
    }

    @Test
    void companyOnlySupplierCliRejectsInvalidRowsAndRollsBackLateFailures(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        var url = "jdbc:hsqldb:file:" + java.nio.file.Files.createDirectory(temp.resolve("db")).resolve("JFSDB");
        var file = temp.resolve("suppliers.xlsx");
        try (var fixture = new Fixture(url)) {
            assertNotNull(fixture.anchor);
        }
        try (var guard = new LegacyGuard()) {
            writeSupplierWorkbook(file, List.of("0001", "0001"));
            assertEquals(1, supplierImportCli(temp, file, 0).required("invalidCount").asInt());
            assertEquals("SUPPLIER_IMPORT_INVALID", supplierImportCli(temp, file, 1, "--apply")
                    .at("/error/code").asText());
            assertEquals(0, supplierImportCount(url, 71));
            writeSupplierWorkbook(file, List.of("0001", "0002"));
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "");
                    var sql = db.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address ADD CONSTRAINT late_import CHECK(name <> 'Address 0002')");
            }
            supplierImportCli(temp, file, 1, "--apply");
            assertEquals(0, supplierImportCount(url, 71));
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "");
                    var sql = db.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address DROP CONSTRAINT late_import");
            }
            assertEquals(2, supplierImportCli(temp, file, 0, "--apply").required("newCount").asInt());
            assertEquals(2, supplierImportCli(temp, file, 0).required("duplicateCount").asInt());
            assertEquals(2, supplierImportCount(url, 71));
            assertEquals(0, supplierImportCount(url, 72));
        }
    }

    private static int supplierImportCount(String url, int company) throws SQLException {
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "");
                var sql = db.prepareStatement("""
                        SELECT COUNT(*) FROM supplier s JOIN company c ON s.company_id=c.id WHERE c.legacy_id=?
                        """)) {
            sql.setInt(1, company);
            try (var rows = sql.executeQuery()) {
                assertTrue(rows.next());
                return rows.getInt(1);
            }
        }
    }

    private static com.fasterxml.jackson.databind.JsonNode supplierImportCli(java.nio.file.Path data,
            java.nio.file.Path file, int expected, String... options) throws Exception {
        var args = new ArrayList<>(List.of("--config", data.resolve("cli.yaml").toString(), "--data-dir", data.toString(),
                "--company-id", "71", "--format", "json", "supplier", "import", "--file", file.toString()));
        args.addAll(List.of(options));
        var out = new java.io.StringWriter();
        var err = new java.io.StringWriter();
        int code = org.fribok.bookkeeping.cli.BokfriCli.execute(args.toArray(String[]::new),
                new java.io.PrintWriter(out), new java.io.PrintWriter(err));
        assertEquals(expected, code, err.toString());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(code == 0 ? out.toString() : err.toString());
    }

    private static void writeSupplierWorkbook(java.nio.file.Path file, List<String> numbers) throws Exception {
        try (var output = java.nio.file.Files.newOutputStream(file);
                var workbook = new org.dhatim.fastexcel.Workbook(output, "Bokfri", "1.1")) {
            var sheet = workbook.newWorksheet("Leverantörer");
            sheet.value(0, 0, "Leverantörs-id");
            sheet.value(0, 1, "Namn");
            sheet.value(0, 2, "Bankgiro");
            sheet.value(0, 3, "Adress.Namn");
            for (int i = 0; i < numbers.size(); i++) {
                sheet.value(i + 1, 0, numbers.get(i));
                sheet.value(i + 1, 1, "Supplier " + numbers.get(i));
                sheet.value(i + 1, 2, "0123-4567");
                sheet.value(i + 1, 3, "Address " + numbers.get(i));
            }
        }
    }

    private static NormalizedRegisterStore.SupplierDraft supplierDraft(String number) {
        return new NormalizedRegisterStore.SupplierDraft(number, "New supplier", "0123", null, null);
    }

    @Test
    void supplierProfileIsScopedAndAddressFailureRollsBackNameAndPerson() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedSupplierContacts(f);
            var first = owner.select(71, 11);
            var original = first.supplierProfile(2147483719L).orElseThrow();
            assertNull(original.details().address());
            var address = new NormalizedRegisterStore.SupplierAddress(null, "Main street 1", null, null, null, null);
            var changes = new NormalizedRegisterStore.SupplierProfileDetails("New name", "Anna", address);
            var foreign = owner.select(72, 12);
            assertTrue(foreign.supplierProfile(original.id()).isEmpty());
            assertFalse(foreign.updateSupplierProfile(original, changes));
            assertThrows(SQLException.class, () -> first.updateSupplierProfile(original, changes));
            var selected = owner.select(71, 11);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address ADD CONSTRAINT test_address CHECK(address_line_1 IS NULL)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> selected.updateSupplierProfile(original, changes));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE supplier_address DROP CONSTRAINT test_address");
            }
            f.anchor.commit();
            assertTrue(selected.updateSupplierProfile(original, changes));
            assertEquals(changes, selected.supplierProfile(original.id()).orElseThrow().details());
            assertFalse(selected.updateSupplierProfile(original, changes));
        }
    }

    @Test
    void supplierNameOnlyEditPreservesAbsentAddressAndRejectsInvalidInput() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedSupplierContacts(f);
            var selected = owner.select(71, 11);
            var original = selected.supplierProfile(2147483719L).orElseThrow();
            var invalid = new NormalizedRegisterStore.SupplierProfileDetails(" ", "Anna", null);
            assertThrows(IllegalArgumentException.class, () -> selected.updateSupplierProfile(original, invalid));
            assertEquals(original, selected.supplierProfile(original.id()).orElseThrow());
            var changes = new NormalizedRegisterStore.SupplierProfileDetails("New name", null, null);
            assertTrue(selected.updateSupplierProfile(original, changes));
            assertEquals(changes, selected.supplierProfile(original.id()).orElseThrow().details());
            assertEquals("0", f.value("SELECT COUNT(*) FROM supplier_address"));
        }
    }

    @Test
    void uncertainSupplierProfileCommitBlocksTheSharedOwner() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedSupplierContacts(f);
                var selected = owner.select(71, 11);
                var original = selected.supplierProfile(2147483719L).orElseThrow();
                var address = new NormalizedRegisterStore.SupplierAddress(null, "Main street 1", null, null, null, null);
                var changes = new NormalizedRegisterStore.SupplierProfileDetails("New name", "Anna", address);
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selected.updateSupplierProfile(original, changes));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selected.updateSupplierProfile(original, changes));
                assertThrows(SQLException.class, selected.customers()::documents);
                assertEquals(failure.equals("after") ? "New name" : "Company 71",
                        f.value("SELECT name FROM supplier WHERE legacy_id=71"));
                assertEquals(failure.equals("after") ? "1" : "0", f.value("SELECT COUNT(*) FROM supplier_address"));
            }
        }
    }

    @Test
    void purchaseReceiptIsScopedRejectsStaleAndRollsBackOnLinkFailure() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            assertTrue(selected.pendingPurchases().isEmpty(), "Historical order is not eligible");
            var order = selected.createPurchase(purchaseDraft());
            var date = order.date().plusDays(1);
            assertEquals(41, order.number());
            var second = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> second.receivePurchase(order, date));
            assertThrows(SQLException.class, () -> selected.receivePurchase(order, date));
            var active = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class, () -> active.receivePurchase(order, date.plusYears(1)));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE purchase_receipt ADD CONSTRAINT test_link CHECK(indelivery_id IS NULL)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.receivePurchase(order, date));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE purchase_receipt DROP CONSTRAINT test_link");
                sql.executeUpdate("UPDATE purchase_order_row SET quantity=6 WHERE purchase_order_id=" + order.id());
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> active.receivePurchase(order, date));
            var current = active.pendingPurchases().getFirst();
            var receipt = active.receivePurchase(current, date);
            assertEquals(2, receipt.number());
            assertEquals(8, receipt.stock().getFirst().onHand());
            assertEquals(3, receipt.stock().getFirst().ordered());
            assertThrows(IllegalArgumentException.class, () -> active.receivePurchase(current, date));
            assertEquals("2", f.value("SELECT COUNT(*) FROM indelivery"));
            assertNull(f.value("SELECT invoice_number FROM purchase_order WHERE id=" + order.id()));
            var after = f.snapshot();
            for (var table : List.of("VOUCHER", "VOUCHER_ROW", "SUPPLIER_INVOICE", "COMPANY_AUTO_INCREMENT")) {
                assertEquals(before.get(table), after.get(table), table);
            }
        }
    }

    @Test
    void unknownReceiptCommitBlocksRetriesAndKeepsStockAndOrderTogether() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                var date = order.date().plusDays(1);
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selected.receivePurchase(order, date));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selected.receivePurchase(order, date));
                assertThrows(SQLException.class, selected.customers()::documents);
                assertEquals(failure.equals("after") ? "2" : "1", f.value("SELECT COUNT(*) FROM indelivery"));
                assertEquals(failure.equals("after") ? "1" : "0",
                        f.value("SELECT COUNT(*) FROM purchase_receipt WHERE indelivery_id IS NOT NULL"));
                assertEquals(failure.equals("after") ? "0" : "1", f.value(
                        "SELECT COUNT(*) FROM purchase_order WHERE stock_influencing AND id=" + order.id()));
            }
        }
    }

    @Test
    void multilineReceiptRejectsInvalidOrStaleRowsAndRollsBackWhenSecondDeliveryRowFails() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            var date = LocalDate.of(2026, 3, 1);
            var price = new BigDecimal("10.50");
            var beforeCreate = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", 5, price), new Line("UNKNOWN", 3, price)))));
            assertThrows(IllegalArgumentException.class, () -> selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", Integer.MAX_VALUE, price), new Line("ITEM", 1, price)))));
            assertEquals(beforeCreate, f.snapshot());
            var order = selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", 5, price), new Line("ITEM-2", 3, price), new Line("ITEM", 1, price))));
            assertEquals(order, selected.pendingPurchases().getFirst());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE purchase_order_row SET unit_price=11 WHERE row_number=1 AND purchase_order_id="
                        + order.id());
                sql.executeUpdate("UPDATE purchase_order_row SET quantity=NULL WHERE row_number=2 AND purchase_order_id="
                        + order.id());
            }
            f.anchor.commit();
            assertTrue(selected.pendingPurchases().isEmpty(), "Never silently omit an invalid line");
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(order, date));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE purchase_order_row SET quantity=1 WHERE row_number=2 AND purchase_order_id="
                        + order.id());
                sql.executeUpdate("ALTER TABLE indelivery_row ADD CONSTRAINT test_second_line CHECK(product_number<>'ITEM-2')");
            }
            f.anchor.commit();
            var current = selected.pendingPurchases().getFirst();
            assertNotEquals(order, current);
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(order, date));
            var beforeReceipt = f.snapshot();
            assertThrows(SQLException.class, () -> selected.receivePurchase(current, date));
            assertEquals(beforeReceipt, f.snapshot());
            assertFalse(owner.isBlocked());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE indelivery_row DROP CONSTRAINT test_second_line");
            }
            f.anchor.commit();
            assertEquals(List.of(new Stock("ITEM", 8, 3), new Stock("ITEM-2", 3, 0)),
                    selected.receivePurchase(current, date).stock());
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(current, date));
        }
    }

    @Test
    void partialPurchaseTracksRepeatedArticlesByRowAndRefusesStaleOrExcessReceipts() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            var date = LocalDate.of(2026, 3, 1);
            var order = selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", 5, BigDecimal.TEN), new Line("ITEM", 1, BigDecimal.ONE))));
            var before = f.snapshot();
            for (var invalid : List.of(List.of(0, 0), List.of(-1, 0), List.of(1), List.of(1, 2))) {
                assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(order, date, invalid));
            }
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE purchase_receipt_line ADD CONSTRAINT test_second_allocation CHECK(order_row_number<>1)");
            }
            f.anchor.commit();
            assertThrows(SQLException.class, () -> selected.receivePurchase(order, date, List.of(2, 1)));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE purchase_receipt_line DROP CONSTRAINT test_second_allocation");
            }
            f.anchor.commit();
            var partial = selected.receivePurchase(order, date.plusDays(2), List.of(2, 1));
            assertEquals(List.of(new Stock("ITEM", 5, 6)), partial.stock());
            var pending = partial.remainingOrder();
            assertEquals(List.of(3, 0), pending.remaining());
            assertEquals(pending, selected.pendingPurchases().getFirst());
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(order, date.plusDays(2), List.of(2, 1)));
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(pending, date, List.of(3, 0)));
            assertThrows(IllegalArgumentException.class, () -> selected.receivePurchase(pending, date.plusDays(2), List.of(3, 1)));
            var completed = selected.receivePurchase(pending, date.plusDays(3));
            assertEquals(List.of(new Stock("ITEM", 8, 3)), completed.stock());
            assertNull(completed.remainingOrder());
            assertTrue(selected.pendingPurchases().isEmpty());
            assertEquals("3", f.value("SELECT COUNT(*) FROM purchase_receipt_line"));
        }
    }

    @Test
    void receiptHistoryShowsV23DeliveryWithoutInferringOrderRows() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE purchase_order SET stock_influencing=FALSE WHERE legacy_id=8");
                sql.executeUpdate("""
                        INSERT INTO purchase_receipt(purchase_order_id,company_id,indelivery_id)
                        SELECT o.id,o.company_id,d.id FROM purchase_order o JOIN indelivery d ON d.company_id=o.company_id
                        WHERE o.legacy_id=8 AND d.legacy_id=1
                        """);
            }
            f.anchor.commit();
            var before = f.snapshot();
            var selected = owner.select(71, 11);
            var tracked = selected.purchaseHistoryOrders().getFirst();
            assertEquals(12, tracked.number());
            assertTrue(selected.pendingPurchases().isEmpty());
            var row = selected.purchaseHistory(tracked.id()).getFirst();
            assertNull(row.orderRow());
            assertEquals(1, row.number());
            assertEquals(LocalDate.of(2026, 1, 2), row.date());
            assertEquals("ITEM", row.product());
            assertEquals(2, row.quantity());
            assertThrows(IllegalArgumentException.class, () -> selected.purchaseInvoicePreview(tracked.id(), row.deliveryId()));
            var other = owner.select(72, 12);
            assertTrue(other.purchaseHistory(tracked.id()).isEmpty());
            assertThrows(SQLException.class, () -> selected.purchaseHistory(tracked.id()));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void receiptInvoicePreviewUsesExactAllocatedQuantitiesAndStoredOrderPrices() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            var date = LocalDate.of(2026, 3, 1);
            var order = selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", 5, new BigDecimal("10.125")),
                            new Line("ITEM", 3, new BigDecimal("0.10")))));
            var remaining = selected.receivePurchase(order, date, List.of(2, 1)).remainingOrder();
            selected.receivePurchase(remaining, date.plusDays(1));
            var first = selected.purchaseHistory(order.id()).getFirst();
            var before = f.snapshot();
            var preview = selected.purchaseInvoicePreview(order.id(), first.deliveryId());
            assertEquals("SUP", preview.supplierNumber());
            assertEquals("Company 71", preview.supplierName());
            assertEquals(List.of(0, 1), preview.rows().stream().map(row -> row.orderRow()).toList());
            assertEquals(List.of(2, 1), preview.rows().stream().map(row -> row.quantity()).toList());
            assertEquals(0, new BigDecimal("20.35").compareTo(preview.subtotal()));
            var second = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> second.purchaseInvoicePreview(order.id(), first.deliveryId()));
            assertEquals(before, f.snapshot());
            var active = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class, () -> active.purchaseInvoicePreview(order.id(), -1));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE indelivery_row SET change_quantity=9 WHERE row_number=1 AND indelivery_id=" + first.deliveryId());
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> active.purchaseInvoicePreview(order.id(), first.deliveryId()));
        }
    }

    @Test
    void receiptDraftIsStockNeutralAndLinkedOnceAfterReopen(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("receipt-invoice");
        long orderId;
        long deliveryId;
        long invoiceId;
        var date = LocalDate.of(2026, 3, 1);
        var input = new Input(date, date.plusDays(30), "EXT-42", new BigDecimal("5.25"), 4010, "SEK", BigDecimal.ONE);
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('SEK',1)");
                }
                f.anchor.commit();
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                orderId = order.id();
                var remaining = selected.receivePurchase(order, date, List.of(2)).remainingOrder();
                deliveryId = selected.purchaseHistory(orderId).getFirst().deliveryId();
                var preview = selected.purchaseInvoicePreview(orderId, deliveryId);
                var stock = selected.purchaseStock("ITEM");
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE purchase_receipt_invoice ADD CONSTRAINT test_link CHECK(indelivery_id<0)");
                }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> selected.createReceiptInvoiceDraft(preview, input));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE purchase_receipt_invoice DROP CONSTRAINT test_link");
                    sql.executeUpdate("UPDATE purchase_order_row SET unit_price=11 WHERE purchase_order_id=" + orderId);
                }
                f.anchor.commit();
                assertThrows(IllegalArgumentException.class, () -> selected.createReceiptInvoiceDraft(preview, input));
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE purchase_order_row SET unit_price=10.50 WHERE purchase_order_id=" + orderId);
                }
                f.anchor.commit();
                var created = selected.createReceiptInvoiceDraft(preview, input);
                invoiceId = created.id();
                assertEquals(0, new BigDecimal("26.25").compareTo(created.total()));
                assertEquals(stock, selected.purchaseStock("ITEM"));
                assertEquals(remaining, selected.pendingPurchases().getFirst());
                assertEquals(before.get("VOUCHER"), f.snapshot().get("VOUCHER"));
                assertThrows(SQLException.class, () -> new NormalizedSupplierInvoiceStore(f.anchor)
                        .validateSupplierInvoiceDeletion(71, created.id()));
                var foreign = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> foreign.createReceiptInvoiceDraft(preview, input));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var db = DriverManager.getConnection(existing, "SA", "");
                    var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var invoice = new NormalizedSupplierInvoiceStore(db).findSupplierInvoice(71, invoiceId).orElseThrow().document();
                assertFalse(invoice.isEntered());
                assertFalse(invoice.isStockInfluencing());
                assertEquals("ITEM", invoice.getRows().getFirst().getProductNr());
                assertEquals(2, invoice.getRows().getFirst().getQuantity());
                assertEquals("EXT-42", invoice.getReferencenumber());
                try (var sql = db.createStatement()) {
                    sql.executeUpdate("UPDATE supplier_invoice SET number=NULL WHERE id=" + invoiceId);
                }
                var link = owner.select(71, 11).purchaseHistory(orderId).getFirst().invoice();
                assertEquals(invoiceId, link.id());
                assertNull(link.number());
                var selected = owner.select(71, 11);
                var preview = selected.purchaseInvoicePreview(orderId, deliveryId);
                assertThrows(IllegalArgumentException.class, () -> selected.createReceiptInvoiceDraft(preview, input));
                assertEquals(new Stock("ITEM", 4, 6), selected.purchaseStock("ITEM"));
                var remaining = selected.pendingPurchases().getFirst();
                selected.receivePurchase(remaining, date.plusDays(1));
                var next = selected.purchaseHistory(orderId).getLast();
                assertNotEquals(deliveryId, next.deliveryId());
                var secondInput = new Input(date.plusDays(1), date.plusDays(31), "EXT-43", BigDecimal.ZERO,
                        4010, "SEK", BigDecimal.ONE);
                assertNotEquals(invoiceId, selected.createReceiptInvoiceDraft(
                        selected.purchaseInvoicePreview(orderId, next.deliveryId()), secondInput).id());
                assertEquals(new Stock("ITEM", 7, 3), selected.purchaseStock("ITEM"));
            }
        }
    }

    @Test
    void journalsReceiptInvoiceWithoutMovingStockAndKeepsLinkAfterReopen(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("receipt-journal");
        var date = LocalDate.of(2026, 3, 1);
        var input = new Input(date, date.plusDays(30), "EXT-JOURNAL", new BigDecimal("5.25"),
                4010, "SEK", BigDecimal.ONE);
        long orderId;
        long deliveryId;
        long invoiceId;
        int voucherNumber;
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('SEK',1)");
                }
                f.anchor.commit();
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                orderId = order.id();
                var remaining = selected.receivePurchase(order, date, List.of(2)).remainingOrder();
                deliveryId = selected.purchaseHistory(orderId).getFirst().deliveryId();
                invoiceId = selected.createReceiptInvoiceDraft(selected.purchaseInvoicePreview(orderId, deliveryId), input).id();
                var stock = selected.purchaseStock("ITEM");
                var history = selected.purchaseHistory(orderId);
                var journal = selected.suppliers().journal(SupplierJournalAdapter.Kind.INVOICE);
                var preview = journal.preview(date, date);
                assertEquals(List.of(invoiceId), preview.summary().documents().stream().map(row -> row.id()).toList());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE voucher_row ADD CONSTRAINT test_receipt_post CHECK(row_number<0)");
                }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> journal.post(preview));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE voucher_row DROP CONSTRAINT test_receipt_post");
                }
                f.anchor.commit();
                var saved = journal.post(preview);
                voucherNumber = saved.voucherNumber();
                assertEquals(List.of(invoiceId), saved.documentIds());
                var posted = f.snapshot();
                assertEquals(saved, journal.post(preview));
                assertEquals(posted, f.snapshot());
                assertEquals(stock, selected.purchaseStock("ITEM"));
                assertEquals(remaining, selected.pendingPurchases().getFirst());
                assertEquals(history, selected.purchaseHistory(orderId));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var db = DriverManager.getConnection(existing, "SA", "");
                    var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var selected = owner.select(71, 11);
                var invoice = new NormalizedSupplierInvoiceStore(db).findSupplierInvoice(71, invoiceId).orElseThrow().document();
                assertTrue(invoice.isEntered());
                assertFalse(invoice.isStockInfluencing());
                assertNotNull(invoice.getVoucher());
                assertFalse(invoice.getVoucher().getRows().isEmpty());
                try (var query = db.prepareStatement("""
                        SELECT a.number,r.debit,r.credit FROM voucher_row r
                        JOIN voucher v ON v.id=r.voucher_id JOIN account a ON a.id=r.account_id
                        JOIN accounting_year y ON y.id=v.accounting_year_id JOIN company c ON c.id=y.company_id
                        WHERE c.legacy_id=71 AND y.legacy_id=11 AND v.number=?
                        """)) {
                    query.setInt(1, voucherNumber);
                    try (var rows = query.executeQuery()) {
                        var actual = new HashMap<Integer, String>();
                        while (rows.next()) {
                            var debit = rows.getBigDecimal(2);
                            var amount = debit == null ? rows.getBigDecimal(3).negate() : debit;
                            assertNull(actual.put(rows.getInt(1), amount.stripTrailingZeros().toPlainString()));
                        }
                        assertEquals(Map.of(4010, "21", 2641, "5.25", 2440, "-26.25"), actual);
                    }
                }
                assertEquals(new Stock("ITEM", 4, 6), selected.purchaseStock("ITEM"));
                var link = selected.purchaseHistory(orderId).getFirst();
                assertEquals(deliveryId, link.deliveryId());
                assertEquals(invoiceId, link.invoice().id());
                assertThrows(EmptyJournalException.class,
                        () -> selected.suppliers().journal(SupplierJournalAdapter.Kind.INVOICE).preview(date, date));
                var basis = selected.purchaseInvoicePreview(orderId, deliveryId);
                assertThrows(IllegalArgumentException.class, () -> selected.createReceiptInvoiceDraft(basis, input));
            }
        }
    }

    @Test
    void settlesReceiptInvoiceAcrossRestartWithoutChangingStock(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("receipt-settlement");
        String existing = url + ";ifexists=true;shutdown=true";
        var date = LocalDate.of(2026, 3, 1);
        var firstDate = date.plusDays(2);
        var finalDate = date.plusDays(3);
        long orderId;
        long invoiceId;
        int invoiceNumber;
        var stock = new Stock("ITEM", 4, 6);
        var outgoing = NormalizedPaymentJournalService.Direction.OUT;
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('SEK',1)");
                }
                f.anchor.commit();
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                orderId = order.id();
                selected.receivePurchase(order, date, List.of(2));
                var delivery = selected.purchaseHistory(orderId).getFirst();
                var invoice = selected.createReceiptInvoiceDraft(selected.purchaseInvoicePreview(orderId, delivery.deliveryId()),
                        new Input(date, date.plusDays(30), "EXT-PAY", new BigDecimal("5.25"), 4010, "SEK", BigDecimal.ONE));
                invoiceId = invoice.id();
                invoiceNumber = invoice.number();
                var partial = outgoingDraft(invoiceId, firstDate, "10");
                assertThrows(IllegalArgumentException.class, () -> selected.previewPayment(partial));
                var invoiceJournal = selected.suppliers().journal(SupplierJournalAdapter.Kind.INVOICE);
                invoiceJournal.post(invoiceJournal.preview(date, date));
                var payment = selected.previewPayment(partial);
                assertAmount("26.25", payment.payment().lines().getFirst().invoice().outstanding());
                selected.registerPayment(payment);
                assertThrows(IllegalArgumentException.class, () -> selected.registerPayment(payment));
                var journal = selected.previewPaymentJournal(outgoing, firstDate, firstDate);
                selected.postPaymentJournal(journal);
                assertThrows(IllegalArgumentException.class, () -> selected.postPaymentJournal(journal));
                assertEquals(stock, selected.purchaseStock("ITEM"));
            }
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK);
                    var db = DriverManager.getConnection(existing, "SA", "")) {
                var selected = owner.select(71, 11);
                assertEquals(List.of(3), selected.pendingPurchases().getFirst().remaining());
                assertEquals(stock, selected.purchaseStock("ITEM"));
                assertAmount("-16.25", ledgerBalance(db, 71, 2440));
                assertAmount("-10", ledgerBalance(db, 71, 1930));
                assertThrows(IllegalArgumentException.class,
                        () -> selected.previewPayment(outgoingDraft(invoiceId, finalDate, "16.26")));
                var payment = selected.previewPayment(outgoingDraft(invoiceId, finalDate, "16.25"));
                assertAmount("16.25", payment.payment().lines().getFirst().invoice().outstanding());
                selected.registerPayment(payment);
                selected.postPaymentJournal(selected.previewPaymentJournal(outgoing, finalDate, finalDate));
            }
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK);
                    var db = DriverManager.getConnection(existing, "SA", "")) {
                var selected = owner.select(71, 11);
                var payments = new NormalizedOutpaymentStore(db);
                assertAmount("26.25", payments.outpaymentSum(71, invoiceNumber));
                var outgoingPayments = payments.getOutpayments(71);
                assertEquals(2, outgoingPayments.size());
                assertTrue(outgoingPayments.stream().allMatch(SSOutpayment::isEntered));
                assertTrue(outgoingPayments.stream().allMatch(payment -> payment.getRows().size() == 1
                        && payment.getRows().getFirst().getInvoiceNr() == invoiceNumber));
                assertAmount("0", ledgerBalance(db, 71, 2440));
                assertAmount("-26.25", ledgerBalance(db, 71, 1930));
                assertAmount("21", ledgerBalance(db, 71, 4010));
                assertAmount("5.25", ledgerBalance(db, 71, 2641));
                assertThrows(IllegalArgumentException.class,
                        () -> selected.previewPayment(outgoingDraft(invoiceId, finalDate, "0.01")));
                assertEquals(List.of(3), selected.pendingPurchases().getFirst().remaining());
                assertEquals(stock, selected.purchaseStock("ITEM"));
                assertEquals(invoiceId, selected.purchaseHistory(orderId).getFirst().invoice().id());
                assertTrue(payments.getOutpayments(72).isEmpty());
                assertAmount("0", ledgerBalance(db, 72, 2440));
            }
        }
    }

    @Test
    void restoresPartialPurchaseSettlementAndPaysRemainderOnlyInCopy(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        var source = java.nio.file.Files.createDirectory(temp.resolve("active"));
        String url = "jdbc:hsqldb:file:" + source.resolve("JFSDB");
        var archive = temp.resolve("purchase-mid-payment.zip");
        var target = temp.resolve("restored");
        var date = LocalDate.of(2026, 3, 1);
        var firstDate = date.plusDays(2);
        var finalDate = date.plusDays(3);
        var outgoing = NormalizedPaymentJournalService.Direction.OUT;
        try (var guard = new LegacyGuard(); var f = new Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('SEK',1)");
            }
            f.anchor.commit();
            var selected = owner.select(71, 11);
            var order = selected.createPurchase(purchaseDraft());
            var remaining = selected.receivePurchase(order, date, List.of(2)).remainingOrder();
            var delivery = selected.purchaseHistory(order.id()).getFirst();
            var invoice = selected.createReceiptInvoiceDraft(selected.purchaseInvoicePreview(order.id(), delivery.deliveryId()),
                    new Input(date, date.plusDays(30), "EXT-BACKUP", new BigDecimal("5.25"),
                            4010, "SEK", BigDecimal.ONE));
            var invoiceJournal = selected.suppliers().journal(SupplierJournalAdapter.Kind.INVOICE);
            invoiceJournal.post(invoiceJournal.preview(date, date));
            selected.registerPayment(selected.previewPayment(outgoingDraft(invoice.id(), firstDate, "10")));
            selected.postPaymentJournal(selected.previewPaymentJournal(outgoing, firstDate, firstDate));
            var before = f.snapshot();
            var history = selected.purchaseHistory(order.id());
            var stock = selected.purchaseStock("ITEM");
            assertEquals(archive, owner.backup(archive));
            var verification = new org.fribok.bookkeeping.service.backup.BackupService(temp).verifyNormalized(archive);
            assertEquals(3, verification.dataFormatVersion());
            assertFalse(verification.entries().contains("backup.info"));
            byte[] archiveBytes = java.nio.file.Files.readAllBytes(archive);
            assertEquals(target, owner.restoreCopy(archive, target));
            String copyUrl = "jdbc:hsqldb:file:" + target.resolve("db/JFSDB") + ";ifexists=true;shutdown=true";
            try (var copy = new NormalizedApplicationOwner(() -> DriverManager.getConnection(copyUrl, "SA", ""), CLOCK);
                    var copyDb = DriverManager.getConnection(copyUrl, "SA", "")) {
                var restored = copy.select(71, 11);
                assertEquals(remaining, restored.pendingPurchases().getFirst());
                assertEquals(history, restored.purchaseHistory(order.id()));
                assertEquals(invoice.id(), restored.purchaseHistory(order.id()).getFirst().invoice().id());
                assertEquals(stock, restored.purchaseStock("ITEM"));
                assertAmount("-16.25", ledgerBalance(copyDb, 71, 2440));
                assertAmount("-10", ledgerBalance(copyDb, 71, 1930));
                try (var query = copyDb.createStatement(); var links = query.executeQuery(
                        "SELECT COUNT(*) FROM outpayment_journal_link l JOIN outpayment p ON p.id=l.outpayment_id "
                                + "JOIN voucher v ON v.id=l.voucher_id WHERE p.entered AND v.number=2")) {
                    assertTrue(links.next());
                    assertEquals(1, links.getInt(1));
                }
                var finalPayment = restored.previewPayment(outgoingDraft(invoice.id(), finalDate, "16.25"));
                assertAmount("16.25", finalPayment.payment().lines().getFirst().invoice().outstanding());
                restored.registerPayment(finalPayment);
                restored.postPaymentJournal(restored.previewPaymentJournal(outgoing, finalDate, finalDate));
            }
            try (var copyDb = DriverManager.getConnection(copyUrl, "SA", "")) {
                assertAmount("0", ledgerBalance(copyDb, 71, 2440));
                assertAmount("-26.25", ledgerBalance(copyDb, 71, 1930));
                assertAmount("26.25", new NormalizedOutpaymentStore(copyDb).outpaymentSum(71, invoice.number()));
                try (var query = copyDb.createStatement(); var links = query.executeQuery("SELECT COUNT(*) FROM outpayment_journal_link")) {
                    assertTrue(links.next());
                    assertEquals(2, links.getInt(1));
                }
            }
            assertTrue(selected.isActive());
            assertEquals(before, f.snapshot());
            assertAmount("16.25", selected.previewPayment(outgoingDraft(invoice.id(), finalDate, "16.25"))
                    .payment().lines().getFirst().invoice().outstanding());
            assertArrayEquals(archiveBytes, java.nio.file.Files.readAllBytes(archive));
        }
    }

    @Test
    void cancelsOnlyTheReviewedRemainderAndKeepsExistingDeliveries() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            var date = LocalDate.of(2026, 3, 1);
            var order = selected.createPurchase(new OrderDraft("SUP", date,
                    List.of(new Line("ITEM", 5, BigDecimal.TEN), new Line("ITEM", 1, BigDecimal.ONE),
                            new Line("ITEM-2", 4, BigDecimal.ONE))));
            var remaining = selected.receivePurchase(order, date, List.of(2, 0, 0)).remainingOrder();
            assertThrows(IllegalArgumentException.class, () -> selected.cancelPurchaseRemainder(order));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.cancelPurchaseRemainder(remaining));
            assertThrows(SQLException.class, () -> selected.cancelPurchaseRemainder(remaining));
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var history = active.purchaseHistory(order.id());
            assertEquals(List.of(new Stock("ITEM", 4, 3), new Stock("ITEM-2", 0, 0)),
                    active.cancelPurchaseRemainder(remaining));
            assertTrue(active.pendingPurchases().isEmpty());
            assertTrue(active.purchaseHistoryOrders().getFirst().remainderCancelled());
            assertEquals(history, active.purchaseHistory(order.id()));
            assertThrows(IllegalArgumentException.class, () -> active.cancelPurchaseRemainder(remaining));
            assertThrows(IllegalArgumentException.class, () -> active.receivePurchase(remaining, date));
            var after = f.snapshot();
            after.put("PURCHASE_ORDER", before.get("PURCHASE_ORDER"));
            assertEquals(before, after, "Only the order's stock flag changes");
        }
    }

    @Test
    void unknownCancellationCommitFencesTheSharedOwner() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selected.cancelPurchaseRemainder(order));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selected.cancelPurchaseRemainder(order));
                assertThrows(SQLException.class, selected.customers()::documents);
                assertEquals(failure.equals("after") ? "0" : "1", f.value(
                        "SELECT COUNT(*) FROM purchase_order WHERE stock_influencing AND id=" + order.id()));
                assertEquals("1", f.value("SELECT COUNT(*) FROM indelivery"));
            }
        }
    }

    private static NormalizedPaymentRegistrationService.Draft outgoingDraft(long invoice, LocalDate date, String amount) {
        return new NormalizedPaymentRegistrationService.Draft(NormalizedPaymentRegistrationService.Direction.OUT,
                date, "Receipt invoice settlement", List.of(new NormalizedPaymentRegistrationService.Allocation(
                        invoice, new BigDecimal(amount), null)));
    }

    private static BigDecimal ledgerBalance(Connection db, int company, int account) throws SQLException {
        try (var query = db.prepareStatement("""
                SELECT COALESCE(SUM(COALESCE(r.debit,0)-COALESCE(r.credit,0)),0)
                FROM voucher_row r JOIN account a ON a.id=r.account_id
                JOIN accounting_year y ON y.id=r.accounting_year_id JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND a.number=?
                """)) {
            query.setInt(1, company);
            query.setInt(2, account);
            try (var result = query.executeQuery()) {
                assertTrue(result.next());
                return result.getBigDecimal(1);
            }
        }
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "Expected " + expected + ", got " + actual);
    }

    private static OrderDraft purchaseDraft() {
        return new OrderDraft("SUP", LocalDate.of(2026, 3, 1), List.of(new Line("ITEM", 5, new BigDecimal("10.50"))));
    }

    @Test
    void customerContactWritesAreScopedAndFenceUnknownCommits() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedCustomerContacts(f);
            var first = owner.select(71, 11);
            var expected = first.customerContacts().getFirst();
            var other = owner.select(72, 12);
            assertFalse(other.updateCustomerContact(expected, "other", null, null));
            assertThrows(SQLException.class, () -> first.updateCustomerContact(expected, "retired", null, null));
            var active = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class,
                    () -> active.updateCustomerContact(expected, "x".repeat(256), null, null));
            assertEquals(expected, active.customerContacts().getFirst());
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.updateCustomerContact(expected, "updated", "", expected.email()));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, active::customerContacts);
            assertThrows(SQLException.class, active.suppliers()::documents);
            assertEquals("updated", f.value("SELECT phone FROM customer WHERE legacy_id=71"));
            assertEquals("Old  ", f.value("SELECT phone FROM customer WHERE legacy_id=72"));
        }
    }

    static void seedCustomerContacts(Fixture f) throws SQLException {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("""
                    INSERT INTO customer(legacy_id,company_id,number,name,phone,email,bankgiro,
                        eu_sale_commodity,eu_sale_third_party_commodity,vat_free_sale,hide_unit_price)
                    SELECT legacy_id,id,'DUP',name,'Old  ','first' || CHAR(13) || CHAR(10) || 'second',
                        '555-1234',FALSE,FALSE,FALSE,FALSE FROM company
                    """);
            sql.executeUpdate("""
                    INSERT INTO customer(legacy_id,company_id,number,name,phone,
                        eu_sale_commodity,eu_sale_third_party_commodity,vat_free_sale,hide_unit_price)
                    SELECT 73,id,'DUP','Second customer','Leave alone',FALSE,FALSE,FALSE,FALSE
                    FROM company WHERE legacy_id=71
                    """);
            sql.executeUpdate("""
                    INSERT INTO customer_address(customer_id,company_id,address_type,city)
                    SELECT id,company_id,'invoice','Uppsala' FROM customer WHERE legacy_id=71
                    """);
            sql.executeUpdate("UPDATE customer_invoice SET customer_number='DUP' WHERE id=" + f.customer);
        }
        f.anchor.commit();
    }

    @Test
    void articleDescriptionsRejectForeignAndStaleSnapshotsAndFenceUncertainCommit() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var selected = owner.select(71, 11);
            var expected = selected.productDescriptions().getFirst();
            assertFalse(owner.select(72, 12).updateProductDescription(expected, "Foreign"));
            assertThrows(SQLException.class, () -> selected.updateProductDescription(expected, "Retired"));
            var active = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class, () -> active.updateProductDescription(expected, "x".repeat(4097)));
            assertTrue(active.updateProductDescription(expected, "Stock item "));
            assertFalse(active.updateProductDescription(expected, "Stale"));
            var fresh = active.productDescriptions().getFirst();
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.updateProductDescription(fresh, null));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, active::productDescriptions);
            assertNull(f.value("SELECT description FROM product WHERE legacy_id=71"));
            assertEquals("Stock item", f.value("SELECT description FROM product WHERE legacy_id=72"));
        }
    }

    @Test
    void stockOverviewKeepsPartialReceiptAndCancellationAcrossRestarts(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("stock-overview");
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                var selected = owner.select(71, 11);
                var order = selected.createPurchase(purchaseDraft());
                assertStockOverview(selected, 2, 8);
                selected.receivePurchase(order, order.date(), List.of(2));
                assertStockOverview(selected, 4, 6);
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var selected = owner.select(71, 11);
                assertStockOverview(selected, 4, 6);
                selected.cancelPurchaseRemainder(selected.pendingPurchases().getFirst());
                assertStockOverview(selected, 4, 3);
            }
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var selected = owner.select(71, 11);
                assertStockOverview(selected, 4, 3);
                assertTrue(selected.pendingPurchases().isEmpty());
                assertEquals(2, selected.purchaseHistory(selected.purchaseHistoryOrders().getFirst().id()).getFirst().quantity());
                assertStockOverview(owner.select(72, 12), 0, 0);
                assertThrows(SQLException.class, selected::stockOverview);
            }
        }
    }

    private static void assertStockOverview(NormalizedApplicationOwner.Selection selected, int physical, int ordered)
            throws SQLException {
        var item = selected.stockOverview().stream().filter(row -> "ITEM".equals(row.number())).findFirst().orElseThrow();
        assertEquals(List.of(physical, 0, physical, ordered),
                List.of(item.onHand(), item.reserved(), item.available(), item.ordered()));
    }

    @Test
    void outboundDeliveryChecksAvailableStockAndPersistsOnlyTheReviewedRows(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("dispatch");
        long id;
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE indelivery_row SET change_quantity=8");
                    sql.executeUpdate("""
                            INSERT INTO customer_order(legacy_id,company_id,tax_free,eu_sale_commodity,
                                eu_sale_third_party_commodity,printed,hide_unit_price)
                            SELECT 1,id,FALSE,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                            """);
                    sql.executeUpdate("""
                            INSERT INTO customer_order_row(order_id,company_id,row_number,product_number,quantity)
                            SELECT id,company_id,0,'ITEM',4 FROM customer_order
                            """);
                    sql.executeUpdate("""
                            INSERT INTO outdelivery(legacy_id,company_id,number)
                            SELECT legacy_id,id,CASE WHEN legacy_id=71 THEN 5 ELSE 99 END FROM company
                            """);
                    sql.executeUpdate("ALTER TABLE outdelivery_row ADD CONSTRAINT dispatch_test CHECK(row_number=0)");
                }
                f.anchor.commit();
                var date = LocalDate.of(2026, 3, 5);
                var selection = owner.select(71, 11);
                var draft = new NormalizedOutboundDelivery.Draft(date, "Dispatch ", List.of(
                        new NormalizedOutboundDelivery.Line("ITEM", 1), new NormalizedOutboundDelivery.Line("ITEM", 3)));
                var before = f.snapshot();
                assertThrows(IllegalArgumentException.class, () -> selection.previewOutboundDelivery(
                        new NormalizedOutboundDelivery.Draft(date, null, List.of(
                                new NormalizedOutboundDelivery.Line("ITEM", 3), new NormalizedOutboundDelivery.Line("ITEM", 2)))));
                assertThrows(IllegalArgumentException.class, () -> selection.previewOutboundDelivery(
                        new NormalizedOutboundDelivery.Draft(date.minusYears(1), null, draft.lines())));
                var preview = selection.previewOutboundDelivery(draft);
                assertEquals(6, preview.value().number());
                var balance = preview.value().balances().getFirst();
                assertEquals(List.of(8, 4, 3, 4), List.of(balance.onHand(), balance.reserved(), balance.ordered(), balance.dispatch()));
                assertEquals(before, f.snapshot());
                assertThrows(SQLException.class, () -> selection.createOutboundDelivery(preview));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE outdelivery_row DROP CONSTRAINT dispatch_test");
                    sql.executeUpdate("UPDATE indelivery_row SET change_quantity=9");
                }
                f.anchor.commit();
                assertThrows(IllegalArgumentException.class, () -> selection.createOutboundDelivery(preview));
                var other = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> other.createOutboundDelivery(preview));
                assertThrows(SQLException.class, () -> selection.createOutboundDelivery(preview));
                var active = owner.select(71, 11);
                var fresh = active.previewOutboundDelivery(draft);
                var beforeSave = f.snapshot();
                var saved = active.createOutboundDelivery(fresh);
                id = saved.id();
                assertEquals(6, saved.number());
                assertThrows(IllegalArgumentException.class, () -> active.createOutboundDelivery(fresh));
                var after = f.snapshot();
                after.put("OUTDELIVERY", beforeSave.get("OUTDELIVERY"));
                after.put("OUTDELIVERY_ROW", beforeSave.get("OUTDELIVERY_ROW"));
                assertEquals(beforeSave, after);
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var selection = owner.select(71, 11);
                var kind = org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind.OUTDELIVERY;
                var stored = selection.stockHistoryDocument(kind, id).orElseThrow();
                assertEquals("Dispatch ", stored.header().text());
                assertEquals(List.of(1, 3), stored.lines().stream().map(line -> line.changeQuantity()).toList());
                var stock = selection.stockOverview().stream().filter(row -> "ITEM".equals(row.number())).findFirst().orElseThrow();
                assertEquals(List.of(5, 4, 1, 3), List.of(stock.onHand(), stock.reserved(), stock.available(), stock.ordered()));
                assertTrue(owner.select(72, 12).stockHistoryDocument(kind, id).isEmpty());
            }
        }
    }

    @Test
    void outboundDeliveryFencesUnknownCommitBeforeAndAfterDurability() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var guard = new LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                var selection = owner.select(71, 11);
                var preview = selection.previewOutboundDelivery(new NormalizedOutboundDelivery.Draft(
                        LocalDate.of(2026, 3, 5), null, List.of(new NormalizedOutboundDelivery.Line("ITEM", 1))));
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> selection.createOutboundDelivery(preview));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selection.createOutboundDelivery(preview));
                String count = failure.equals("after") ? "1" : "0";
                assertEquals(count, f.value("SELECT COUNT(*) FROM outdelivery"));
                assertEquals(count, f.value("SELECT COUNT(*) FROM outdelivery_row"));
            }
        }
    }

    static void seedPurchases(Fixture f) throws SQLException {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("INSERT INTO supplier(legacy_id,company_id,number,name) SELECT legacy_id,id,'SUP',name FROM company");
            sql.executeUpdate("""
                    INSERT INTO product(legacy_id,company_id,number,description,expired,stock_goods)
                    SELECT legacy_id,id,'ITEM','Stock item',FALSE,TRUE FROM company
                    """);
            sql.executeUpdate("""
                    INSERT INTO product(legacy_id,company_id,number,description,expired,stock_goods)
                    SELECT 100+legacy_id,id,'ITEM-2','Second stock item',FALSE,TRUE FROM company
                    """);
            sql.executeUpdate("""
                    INSERT INTO purchase_order(legacy_id,company_id,number,order_date,supplier_number,printed,stock_influencing)
                    SELECT 8,id,12,DATE '2026-01-02','SUP',FALSE,TRUE FROM company WHERE legacy_id=71
                    """);
            sql.executeUpdate("INSERT INTO purchase_order_row(purchase_order_id,row_number,product_number,quantity) "
                    + "SELECT id,0,'ITEM',3 FROM purchase_order WHERE legacy_id=8");
            sql.executeUpdate("INSERT INTO company_auto_increment(company_id,counter_name,counter_value) "
                    + "SELECT id,'purchaseorder',40 FROM company WHERE legacy_id=71");
            sql.executeUpdate("INSERT INTO indelivery(legacy_id,company_id,number,delivery_date) "
                    + "SELECT 1,id,1,DATE '2026-01-02' FROM company WHERE legacy_id=71");
            sql.executeUpdate("INSERT INTO indelivery_row(indelivery_id,row_number,product_number,change_quantity) "
                    + "SELECT id,0,'ITEM',2 FROM indelivery WHERE legacy_id=1");
        }
        f.anchor.commit();
    }

    private static void seedSupplierContacts(Fixture fixture) throws SQLException {
        try (var statement = fixture.anchor.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO supplier(id,legacy_id,company_id,number,name,phone)
                    SELECT 2147483648+CAST(legacy_id AS BIGINT),legacy_id,id,'DUP',name,'Old ' FROM company
                    """);
        }
        fixture.anchor.commit();
    }

    @Test
    void uncertainCommitsFromEitherFamilyBlockBothFamiliesAndSelectionOnBothDurabilitySides()
            throws Exception {
        for (boolean supplier : List.of(false, true))
            for (boolean durable : List.of(false, true))
                try (var f = new Fixture();
                        var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                    var selected = owner.select(71, 11);
                    var customers =
                            selected.customers()
                                    .metadata(
                                            CustomerDocumentMetadataAdapter.Kind.INVOICE,
                                            f.customer);
                    var supplierAdapter = selected.suppliers().metadata(Kind.INVOICE, f.supplier);
                    var customerLoaded = customers.load();
                    var supplierLoaded = supplierAdapter.load();
                    f.failure.set(durable ? "after" : "before");
                    if (supplier)
                        assertThrows(
                                SQLException.class,
                                () -> supplierAdapter.save(supplierLoaded, "Changed", null));
                    else
                        assertThrows(
                                SQLException.class,
                                () ->
                                        customers.save(
                                                customerLoaded,
                                                new Metadata(true, "changed", 2, true)));
                    assertTrue(owner.isBlocked());
                    assertTrue(selected.isBlocked());
                    int count = f.opens.get();
                    assertThrows(SQLException.class, selected.customers()::documents);
                    assertThrows(SQLException.class, selected.suppliers()::documents);
                    assertThrows(SQLException.class, customers::load);
                    assertThrows(SQLException.class, supplierAdapter::load);
                    assertThrows(SQLException.class, selected::periodicSeries);
                    assertThrows(SQLException.class,
                            () -> selected.pendingPeriodicInvoices(LocalDate.of(2026, 6, 1)));
                    assertThrows(SQLException.class, owner::companies);
                    assertThrows(SQLException.class, () -> owner.select(72, 12));
                    assertEquals(count, f.opens.get());
                    if (supplier)
                        assertEquals(
                                durable ? "Changed" : "Stored supplier",
                                f.value(
                                        "SELECT supplier_name FROM supplier_invoice WHERE id="
                                                + f.supplier));
                    else
                        assertEquals(
                                durable ? "changed" : null,
                                f.value(
                                        "SELECT ocr_number FROM customer_invoice WHERE id="
                                                + f.customer));
                }
    }

    @Test
    void knownCommitCloseFailureDoesNotBlockOtherFamilyOrRepeatWrites() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var selected = owner.select(71, 11);
            var adapter = selected.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            f.failure.set("close");
            var saved = adapter.save(loaded, "Committed", null);
            int opens = f.opens.get();
            assertSame(saved, adapter.save(loaded, "Committed", null));
            assertEquals(opens, f.opens.get());
            assertFalse(owner.isBlocked());
            selected.customers().documents();
            assertEquals(
                    "Committed",
                    f.value("SELECT supplier_name FROM supplier_invoice WHERE id=" + f.supplier));
        }
    }

    @Test
    void ordinaryWriteFailureRollsBackAndDoesNotPoisonOwner() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var selected = owner.select(71, 11);
            var adapter = selected.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            assertThrows(
                    IllegalArgumentException.class,
                    () -> adapter.save(loaded, "x".repeat(256), null));
            assertFalse(owner.isBlocked());
            selected.customers().documents();
            selected.suppliers().documents();
        }
    }

    @Test
    void closeInvalidatesBothFamiliesWithoutOpeningOrShuttingDownDatabase() throws Exception {
        try (var f = new Fixture()) {
            var owner = new NormalizedApplicationOwner(f::open, CLOCK);
            var selected = owner.select(71, 11);
            int opens = f.opens.get();
            owner.close();
            owner.close();
            assertFalse(selected.isActive());
            assertThrows(SQLException.class, owner::companies);
            assertThrows(SQLException.class, () -> owner.select(71, 11));
            assertThrows(SQLException.class, selected.customers()::documents);
            assertThrows(SQLException.class, selected.suppliers()::documents);
            assertEquals(opens, f.opens.get());
            assertEquals("2", f.value("SELECT COUNT(*) FROM company"));
        }
    }

    @Test
    void formatAndIncompleteOrTamperedSchemaAreRejectedWithoutRepairOrMutation() throws Exception {
        for (String mode : List.of("format", "missing", "checksum"))
            try (var f = new Fixture();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                if (mode.equals("format")) DataFormatManager.recordVersion(f.anchor, 2);
                else
                    try (var s = f.anchor.createStatement()) {
                        s.executeUpdate(
                                mode.equals("missing")
                                        ? "DELETE FROM BOKFRI_SCHEMA_HISTORY WHERE VERSION=21"
                                        : "UPDATE BOKFRI_SCHEMA_HISTORY SET SCRIPT_SHA256='bad'"
                                                + " WHERE VERSION=21");
                    }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(SQLException.class, owner::companies);
                assertThrows(SQLException.class, () -> owner.select(71, 11));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
            }
    }

    @Test
    void everyLeaseRevalidatesFullCurrentSchemaEvenForCustomerOnlyAction() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var selected = owner.select(71, 11);
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("DELETE FROM BOKFRI_SCHEMA_HISTORY WHERE VERSION=21");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, selected.customers()::documents);
            assertThrows(SQLException.class, selected.suppliers()::documents);
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void closeDoesNotWaitForAcceptedCommitAndAcceptedWriteKeepsOriginalIdentity() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var selected = owner.select(71, 11);
            var adapter = selected.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            f.entered = new CountDownLatch(1);
            f.release = new CountDownLatch(1);
            var executor = Executors.newSingleThreadExecutor();
            try {
                var save = executor.submit(() -> adapter.save(loaded, "Accepted original", null));
                assertTrue(f.entered.await(5, TimeUnit.SECONDS));
                owner.close();
                assertFalse(selected.isActive());
                assertThrows(SQLException.class, () -> owner.select(72, 12));
                f.release.countDown();
                assertEquals(71, save.get(5, TimeUnit.SECONDS).companyId());
                assertEquals(
                        "Accepted original",
                        f.value(
                                "SELECT supplier_name FROM supplier_invoice WHERE id="
                                        + f.supplier));
            } finally {
                f.release.countDown();
                executor.shutdownNow();
            }
        }
    }

    @Test
    void replacementWaitsForAcceptedWriteAndRetiresBothOldFamiliesAfterCommit() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var old = owner.select(71, 11);
            var adapter = old.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            f.entered = new CountDownLatch(1);
            f.release = new CountDownLatch(1);
            var executor = Executors.newFixedThreadPool(2);
            try {
                var save = executor.submit(() -> adapter.save(loaded, "Original context", null));
                assertTrue(f.entered.await(5, TimeUnit.SECONDS));
                var selecting = new CountDownLatch(1);
                var next =
                        executor.submit(
                                () -> {
                                    selecting.countDown();
                                    return owner.select(72, 12);
                                });
                assertTrue(selecting.await(5, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> next.get(100, TimeUnit.MILLISECONDS));
                f.release.countDown();
                assertEquals(71, save.get(5, TimeUnit.SECONDS).companyId());
                assertEquals(72, next.get(5, TimeUnit.SECONDS).company().id());
                assertFalse(old.isActive());
                assertFalse(old.customers().isActive());
                assertFalse(old.suppliers().isActive());
                assertEquals(
                        "Original context",
                        f.value(
                                "SELECT supplier_name FROM supplier_invoice WHERE id="
                                        + f.supplier));
            } finally {
                f.release.countDown();
                executor.shutdownNow();
            }
        }
    }

    @Test
    void uncheckedCommitFailureAlsoBlocksOtherFamilyWithoutBlindRetry() throws Exception {
        try (var f = new Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var selected = owner.select(71, 11);
            var adapter = selected.suppliers().metadata(Kind.INVOICE, f.supplier);
            var loaded = adapter.load();
            f.failure.set("runtime");
            assertThrows(IllegalStateException.class, () -> adapter.save(loaded, "Unknown", null));
            assertTrue(owner.isBlocked());
            int opens = f.opens.get();
            assertThrows(SQLException.class, selected.customers()::documents);
            assertEquals(opens, f.opens.get());
        }
    }

    @Test
    void factoryMustProvideFreshAutoCommitConnectionsAndRejectedSessionsAreClosed()
            throws Exception {
        try (var f = new Fixture();
                var owner =
                        new NormalizedApplicationOwner(
                                () -> {
                                    var connection = f.open();
                                    connection.setAutoCommit(false);
                                    return connection;
                                },
                                CLOCK)) {
            var before = f.snapshot();
            assertThrows(SQLException.class, owner::companies);
            assertEquals(f.opens.get(), f.closes.get());
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
        }
    }

    static final class LegacyGuard implements AutoCloseable {
        final java.lang.reflect.Field field;
        final Object previous;

        LegacyGuard() throws Exception {
            field = se.swedsoft.bookkeeping.data.system.SSDB.class.getDeclaredField("iConnection");
            field.setAccessible(true);
            previous = field.get(se.swedsoft.bookkeeping.data.system.SSDB.getInstance());
            field.set(
                    se.swedsoft.bookkeeping.data.system.SSDB.getInstance(),
                    Proxy.newProxyInstance(
                            Connection.class.getClassLoader(),
                            new Class<?>[] {Connection.class},
                            (p, m, a) -> {
                                throw new AssertionError("Legacy JDBC " + m.getName());
                            }));
        }

        public void close() throws Exception {
            field.set(se.swedsoft.bookkeeping.data.system.SSDB.getInstance(), previous);
        }
    }

    static final class Fixture implements AutoCloseable {
        final String url;
        final Connection anchor;
        final AtomicInteger opens = new AtomicInteger(), closes = new AtomicInteger();
        final AtomicReference<String> failure = new AtomicReference<>("");
        volatile CountDownLatch entered, release;
        final long customer, supplier;

        Fixture() throws Exception {
            this("jdbc:hsqldb:mem:application_owner_" + System.nanoTime());
        }

        Fixture(String url) throws Exception {
            this.url = url;
            anchor = DriverManager.getConnection(url, "SA", "");
            anchor.setAutoCommit(false);
            new SchemaMigrationRunner(CLOCK).migrate(anchor, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(anchor, 3);
            var writer = new NormalizedAccountingWriter(CLOCK);
            for (int id : List.of(71, 72)) {
                var company = new SSNewCompany();
                company.setId(id);
                company.setName("Company " + id);
                company.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, 1510);
                company.getDefaultAccounts().put(SSDefaultAccount.InPayment, 1930);
                company.getDefaultAccounts().put(SSDefaultAccount.Tax1, 2611);
                company.getDefaultAccounts().put(SSDefaultAccount.SupplierDebt, 2440);
                company.getDefaultAccounts().put(SSDefaultAccount.OutPayment, 1930);
                company.getDefaultAccounts().put(SSDefaultAccount.IncommingTax, 2641);
                writer.addCompany(anchor, company);
                var year = new SSNewAccountingYear();
                year.setId(id == 71 ? 11 : 12);
                year.setLocalFrom(LocalDate.of(2026, 1, 1));
                year.setLocalTo(LocalDate.of(2026, 12, 31));
                var plan = new SSAccountPlan();
                plan.setAccounts(
                        new ArrayList<>(
                                List.of(
                                        new SSAccount(1510),
                                        new SSAccount(1930),
                                        new SSAccount(2611),
                                        new SSAccount(2641),
                                        new SSAccount(3010),
                                        new SSAccount(2440),
                                        new SSAccount(4010))));
                year.setAccountPlan(plan);
                writer.addAccountingYear(anchor, id, year);
            }
            var invoice = SSInvoice.forPersistence();
            invoice.setNumber(1);
            invoice.setCustomerName("Stored customer");
            invoice.setLocalDate(LocalDate.of(2026, 2, 2));
            invoice.setCurrencyRate(BigDecimal.ONE);
            invoice.setTaxFree(true);
            var row = new se.swedsoft.bookkeeping.data.base.SSSaleRow();
            row.setQuantity(BigDecimal.ONE);
            row.setUnitprice(new BigDecimal("100"));
            row.setAccountNr(3010);
            invoice.getRows().add(row);
            customer = new NormalizedInvoiceStore(anchor).addInvoice(71, invoice);
            var sinvoice = SSSupplierInvoice.forPersistence();
            sinvoice.setNumber(1);
            sinvoice.setSupplierName("Stored supplier");
            sinvoice.setLocalDate(LocalDate.of(2026, 2, 2));
            sinvoice.setCurrencyRate(BigDecimal.ONE);
            sinvoice.setTaxSum(BigDecimal.ZERO);
            var srow = new SSSupplierInvoiceRow();
            srow.setQuantity(1);
            srow.setUnitprice(new BigDecimal("100"));
            srow.setAccountNr(4010);
            sinvoice.getRows().add(srow);
            supplier = new NormalizedSupplierInvoiceStore(anchor).addSupplierInvoice(71, sinvoice);
            anchor.commit();
        }

        Connection open() throws SQLException {
            opens.incrementAndGet();
            var c = DriverManager.getConnection(url, "SA", "");
            var committed = new AtomicBoolean();
            return (Connection)
                    Proxy.newProxyInstance(
                            Connection.class.getClassLoader(),
                            new Class<?>[] {Connection.class},
                            (p, m, a) -> {
                                try {
                                    if (m.getName().equals("commit")) {
                                        if (entered != null) {
                                            entered.countDown();
                                            if (!release.await(5, TimeUnit.SECONDS))
                                                throw new SQLException("Timed out");
                                        }
                                        if (failure.get().equals("runtime"))
                                            throw new IllegalStateException(
                                                    "Unchecked commit failure");
                                        if (failure.get().equals("before"))
                                            throw new SQLException(
                                                    "Unknown commit before durability");
                                        c.commit();
                                        committed.set(true);
                                        if (failure.get().equals("after"))
                                            throw new SQLException(
                                                    "Unknown commit after durability");
                                        return null;
                                    }
                                    Object result = m.invoke(c, a);
                                    if (m.getName().equals("close")) {
                                        closes.incrementAndGet();
                                        if (committed.get() && failure.get().equals("close"))
                                            throw new SQLException("Confirmed close failure");
                                    }
                                    return result;
                                } catch (InvocationTargetException e) {
                                    throw e.getCause();
                                }
                            });
        }

        String value(String sql) throws SQLException {
            try (var s = anchor.createStatement();
                    var r = s.executeQuery(sql)) {
                r.next();
                return r.getString(1);
            } finally {
                anchor.rollback();
            }
        }

        Map<String, List<String>> snapshot() throws SQLException {
            var result = new TreeMap<String, List<String>>();
            try (var tables =
                    anchor.getMetaData().getTables(null, "PUBLIC", "%", new String[] {"TABLE"})) {
                while (tables.next()) {
                    String t = tables.getString("TABLE_NAME");
                    var values = new ArrayList<String>();
                    try (var s = anchor.createStatement();
                            var rows = s.executeQuery("SELECT * FROM " + t)) {
                        while (rows.next()) {
                            var v = new ArrayList<String>();
                            for (int i = 1; i <= rows.getMetaData().getColumnCount(); i++)
                                v.add(rows.getString(i));
                            values.add(v.toString());
                        }
                    }
                    Collections.sort(values);
                    result.put(t, values);
                }
            } finally {
                anchor.rollback();
            }
            return result;
        }

        public void close() throws SQLException {
            anchor.rollback();
            try (var s = anchor.createStatement()) {
                s.execute("SHUTDOWN");
            }
            anchor.close();
        }
    }
}
