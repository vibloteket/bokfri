package org.fribok.bookkeeping.gui.creditinvoice;

import org.fribok.bookkeeping.dataformat.CustomerInvoiceStagingConverter;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CustomerDocumentGuiSessionTest {
    @Test
    void reordersOnlyExistingRowKeysAndRejectsStaleOrPrintedDocuments() throws Exception {
        try (var f = new CustomerCreditGuiFixture(); var docs = session(f, f::open)) {
            var store = new NormalizedInvoiceStore(f.anchor);
            var invoice = source(2, false);
            invoice.getRows().getFirst().setDescription("First");
            var second = new SSSaleRow();
            second.setDescription("Second"); second.setQuantity(BigDecimal.ONE);
            second.setUnitprice(new BigDecimal("13.25")); second.setAccountNr(3010);
            invoice.getRows().add(second);
            long id = store.addInvoice(71, invoice);
            var credit = se.swedsoft.bookkeeping.data.SSCreditInvoice.forPersistence();
            credit.copyFrom(invoice); credit.setNumber(3); credit.setCreditingNr(2);
            long creditId = store.addCreditInvoice(71, credit);
            f.anchor.commit();
            for (boolean isCredit : List.of(false, true)) {
                long target = isCredit ? creditId : id;
                var review = docs.rowOrder(isCredit, target);
                assertEquals(List.of("First", "Second"), review.rows().stream().map(r -> r.description()).toList());
                int first = review.rows().get(0).key(), last = review.rows().get(1).key();
                assertThrows(IllegalArgumentException.class, () -> docs.saveRowOrder(review, List.of(first, first)));
                docs.saveRowOrder(review, List.of(last, first));
                assertThrows(IllegalArgumentException.class, () -> docs.saveRowOrder(review, List.of(last, first)));
                var stored = (isCredit ? store.findCreditInvoice(71, target) : store.findInvoice(71, target)).orElseThrow().document();
                assertEquals(List.of("Second", "First"), stored.getRows().stream().map(SSSaleRow::getDescription).toList());
                assertEquals(0, new BigDecimal("13.25").compareTo(stored.getRows().getFirst().getUnitprice()));
                assertFalse(stored.isEntered());
            }
            var reviewed = docs.rowOrder(false, id);
            var metadata = store.findInvoiceMetadata(71, id).orElseThrow();
            store.updateInvoiceMetadata(71, id, metadata, new NormalizedInvoiceStore.Metadata(true, null, 0, false));
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> docs.saveRowOrder(reviewed,
                    reviewed.rows().reversed().stream().map(r -> r.key()).toList()));
        }
    }

    @Test
    void onlySuccessfulUnchangedPrintSubmissionMarksInvoiceOrCreditPrinted() throws Exception {
        try (var f = new CustomerCreditGuiFixture(); var docs = session(f, f::open)) {
            var store = new NormalizedInvoiceStore(f.anchor);
            var invoice = source(2, false);
            var address = new se.swedsoft.bookkeeping.data.SSAddress();
            address.setName("Customer");
            invoice.setInvoiceAddress(address);
            invoice.setDeliveryAddress(address);
            long id = store.addInvoice(71, invoice);
            var credit = se.swedsoft.bookkeeping.data.SSCreditInvoice.forPersistence();
            credit.copyFrom(invoice);
            credit.setNumber(3);
            credit.setCreditingNr(2);
            long creditId = store.addCreditInvoice(71, credit);
            f.anchor.commit();
            assertFalse(docs.printDocument(false, id, report -> false));
            assertThrows(net.sf.jasperreports.engine.JRException.class, () -> docs.printDocument(false, id, report -> {
                throw new net.sf.jasperreports.engine.JRException("Spooler failed");
            }));
            assertFalse(store.findInvoiceMetadata(71, id).orElseThrow().printed());
            assertTrue(docs.printDocument(false, id, report -> report.pageCount() > 0));
            assertTrue(store.findInvoiceMetadata(71, id).orElseThrow().printed());
            assertThrows(SQLException.class, () -> docs.printDocument(true, creditId, report -> {
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_credit_invoice SET ocr_number='changed' WHERE id=" + creditId);
                    f.anchor.commit();
                } catch (SQLException failure) { throw new AssertionError(failure); }
                return true;
            }));
            assertFalse(store.findCreditInvoiceMetadata(71, creditId).orElseThrow().printed());
            assertTrue(docs.printDocument(true, creditId, report -> report.pageCount() > 0));
            assertTrue(store.findCreditInvoiceMetadata(71, creditId).orElseThrow().printed());
            assertEquals("changed", store.findCreditInvoiceMetadata(71, creditId).orElseThrow().ocrNumber());
        }
    }

    @Test void sourcesUseExplicitCompanyYearAndStableIdsWithoutWritesOrImplicitDefaults() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            addOtherSelection(f);
            var store = new NormalizedInvoiceStore(f.anchor);
            store.addInvoice(71, source(2, false));
            SSInvoice cash = source(3, true); cash.setType(SSInvoiceType.CASH); store.addInvoice(71, cash);
            store.addInvoice(71, source(4, true)); store.addInvoice(71, source(4, false));
            store.addInvoice(71, source(null, true)); f.anchor.commit();
            AtomicInteger opened = new AtomicInteger(), commits = new AtomicInteger(), closed = new AtomicInteger();
            var session = session(f, () -> {
                opened.incrementAndGet(); return proxy(f.open(), (connection, method) -> {
                    if (method.equals("commit")) commits.incrementAndGet();
                    if (method.equals("close")) closed.incrementAndGet();
                });
            });
            assertEquals(0, opened.get());
            var before = new CustomerInvoiceStagingConverter().fingerprintNormalized(f.anchor);
            var sources = session.sources();
            assertEquals(71, sources.companyId()); assertEquals(11, sources.yearId());
            assertEquals("GUI company", sources.companyName()); assertEquals(1, sources.invoices().size());
            assertEquals(f.invoice, sources.invoices().get(0).id());
            assertEquals(1, sources.invoices().get(0).number());
            assertEquals(before, new CustomerInvoiceStagingConverter().fingerprintNormalized(f.anchor));
            assertEquals(0, commits.get()); assertEquals(1, opened.get()); assertEquals(1, closed.get());
        }
    }

    @Test void wrongSelectionAndLegacyOrIncompleteFormatNeverFallBackOrMigrate() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            assertThrows(SQLException.class, () -> new CustomerDocumentGuiSession(
                    f::open, f.gate, 71, 999, CustomerCreditGuiFixture.CLOCK).sources());
            assertThrows(SQLException.class, () -> new CustomerDocumentGuiSession(
                    f::open, f.gate, 999, 11, CustomerCreditGuiFixture.CLOCK).sources());
            assertThrows(SQLException.class, () -> new CustomerDocumentGuiSession(
                    f::open, f.gate, 71, 999, CustomerCreditGuiFixture.CLOCK).documents());
            DataFormatManager.recordVersion(f.anchor, 2);
            assertThrows(SQLException.class, () -> session(f, f::open).sources());
            assertThrows(SQLException.class, () -> session(f, f::open).documents());
            assertEquals(2, DataFormatManager.detect(f.anchor));
            DataFormatManager.recordVersion(f.anchor, 3);
            try (var s = f.anchor.createStatement()) { s.executeUpdate("DELETE FROM bokfri_schema_history"); }
            f.anchor.commit();
            assertThrows(SQLException.class, () -> session(f, f::open).sources());
            assertThrows(SQLException.class, () -> session(f, f::open).documents());
            try (var s = f.anchor.createStatement(); var r = s.executeQuery("SELECT COUNT(*) FROM bokfri_schema_history")) {
                r.next(); assertEquals(0, r.getInt(1));
            }
        }
    }

    @Test void closingSelectionInvalidatesAnExistingPreviewWithoutRetargetingIt() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            var session = session(f, f::open); var adapter = session.credit(f.invoice);
            var preview = adapter.preview(null, new BigDecimal("25"));
            session.close();
            assertThrows(SQLException.class, () -> adapter.save(preview));
            assertThrows(SQLException.class, session::sources);
            assertThrows(SQLException.class, () -> session.credit(f.invoice));
            assertEquals(0, f.count());
            var replacement = session(f, f::open);
            var fresh = replacement.credit(f.invoice); fresh.save(fresh.preview(null, BigDecimal.ONE));
        }
    }

    @Test void closingPendingSourceLoadDoesNotWaitOnGateAndClosesItsLease() throws Exception {
        try (var f = new CustomerCreditGuiFixture(); var executor = Executors.newSingleThreadExecutor()) {
            CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
            AtomicInteger closed = new AtomicInteger();
            var session = session(f, () -> {
                Connection connection = proxy(f.open(), (c, name) -> { if (name.equals("close")) closed.incrementAndGet(); });
                entered.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new SQLException("Test wait timed out"); }
                catch (InterruptedException interrupted) { throw new SQLException(interrupted); }
                return connection;
            });
            var pending = executor.submit(() -> assertThrows(SQLException.class, session::sources));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            try { session.close(); assertFalse(session.isActive()); }
            finally { release.countDown(); }
            pending.get(10, TimeUnit.SECONDS); assertEquals(1, closed.get()); assertEquals(0, f.count());
        }
    }

    @Test void sourcePresentationCannotAuthorizeAForeignCompanyInvoice() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            long other = addOtherSelection(f);
            var session = session(f, f::open);
            var forged = new CustomerDocumentGuiSession.Source(other, 1, 1, "forged", LocalDate.now());
            assertThrows(IllegalArgumentException.class, () -> session.credit(forged.id()).preview(null, BigDecimal.ONE));
            assertEquals(0, f.count());
        }
    }

    @Test void closingSessionDoesNotShutDownTheDatabaseOrAcquireAnotherConnection() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            AtomicInteger opened = new AtomicInteger();
            var session = session(f, () -> { opened.incrementAndGet(); return f.open(); });
            session.close(); session.close(); assertEquals(0, opened.get());
            try (Connection c = f.open()) {
                assertTrue(new NormalizedInvoiceStore(c).findInvoice(71, f.invoice).isPresent());
            }
        }
    }

    @Test void alreadyAcceptedWriteCompletesOnlyInOriginalContextDuringReplacement() throws Exception {
        try (var f = new CustomerCreditGuiFixture(); var executor = Executors.newSingleThreadExecutor()) {
            long other = addOtherSelection(f);
            CountDownLatch enteredCommit = new CountDownLatch(1), release = new CountDownLatch(1);
            var original = session(f, () -> proxy(f.open(), (connection, name) -> {
                if (name.equals("commit")) {
                    enteredCommit.countDown();
                    try { if (!release.await(10, TimeUnit.SECONDS)) throw new SQLException("Test wait timed out"); }
                    catch (InterruptedException interrupted) { throw new SQLException(interrupted); }
                }
            }));
            var adapter = original.credit(f.invoice); var preview = adapter.preview(null, new BigDecimal("25"));
            var write = executor.submit(() -> adapter.save(preview));
            assertTrue(enteredCommit.await(10, TimeUnit.SECONDS));
            try { original.close(); }
            finally { release.countDown(); }
            assertEquals(1, write.get(10, TimeUnit.SECONDS).number());
            assertEquals(1, f.count());
            assertTrue(new NormalizedInvoiceStore(f.anchor).listCreditInvoices(72).isEmpty());
            var replacement = new CustomerDocumentGuiSession(f::open, f.gate, 72, 12, CustomerCreditGuiFixture.CLOCK);
            assertEquals(other, replacement.sources().invoices().get(0).id());
        }
    }

    static long addOtherSelection(CustomerCreditGuiFixture f) throws Exception {
        var writer = new NormalizedAccountingWriter(CustomerCreditGuiFixture.CLOCK);
        SSNewCompany company = new SSNewCompany(); company.setId(72); company.setName("Other company");
        company.setRoundingOff(true); writer.addCompany(f.anchor, company);
        SSNewAccountingYear year = new SSNewAccountingYear(); year.setId(12);
        year.setLocalFrom(LocalDate.of(2026, 1, 1)); year.setLocalTo(LocalDate.of(2026, 12, 31));
        SSAccountPlan plan = new SSAccountPlan();
        plan.setAccounts(new ArrayList<>(List.of(new SSAccount(1510), new SSAccount(3010))));
        year.setAccountPlan(plan); writer.addAccountingYear(f.anchor, 72, year);
        long id = new NormalizedInvoiceStore(f.anchor).addInvoice(72, source(1, true)); f.anchor.commit(); return id;
    }
    static SSInvoice source(Integer number, boolean entered) {
        SSInvoice invoice = SSInvoice.forPersistence(); invoice.setNumber(number); invoice.setEntered(entered);
        invoice.setLocalDate(LocalDate.of(2026, 10, 1)); invoice.setCurrencyRate(BigDecimal.ONE); invoice.setTaxFree(true);
        invoice.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, 1510);
        SSSaleRow row = new SSSaleRow(); row.setAccountNr(3010); row.setUnitprice(new BigDecimal("100"));
        row.setQuantity(BigDecimal.ONE); invoice.getRows().add(row); return invoice;
    }
    @Test void documentSnapshotIsImmutableReadOnlyAndIncludesCreditsPaymentsAndStableIds() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            addOtherSelection(f);
            var adapter = f.adapter(); var created = adapter.save(adapter.preview(null, new BigDecimal("25")));
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("INSERT INTO inpayment(legacy_id,company_id,entered) SELECT 1,id,FALSE FROM company WHERE legacy_id=71");
                s.executeUpdate("INSERT INTO inpayment_row(inpayment_id,row_number,invoice_number,value) SELECT id,0,1,10 FROM inpayment");
            }
            f.anchor.commit();
            var before = new CustomerInvoiceStagingConverter().fingerprintNormalized(f.anchor);
            AtomicInteger commits = new AtomicInteger(), closes = new AtomicInteger();
            var selection = session(f, () -> proxy(f.open(), (connection, method) -> {
                if (method.equals("commit")) commits.incrementAndGet();
                if (method.equals("close")) closes.incrementAndGet();
            }));
            var documents = selection.documents();
            assertEquals(71, documents.companyId()); assertEquals(11, documents.yearId());
            assertEquals("GUI company", documents.companyName()); assertEquals(1, documents.invoices().size());
            var invoice = documents.invoices().getFirst();
            assertEquals(f.invoice, invoice.id()); assertTrue(invoice.entered());
            assertEquals(0, new BigDecimal("100").compareTo(invoice.total()));
            assertEquals(0, new BigDecimal("65.00").compareTo(invoice.balance()));
            assertEquals(1, documents.credits().size()); assertEquals(created.id(), documents.credits().getFirst().id());
            assertEquals(1, documents.credits().getFirst().creditingNumber());
            assertFalse(documents.credits().getFirst().entered());
            assertThrows(UnsupportedOperationException.class, () -> documents.invoices().clear());
            assertEquals(before, new CustomerInvoiceStagingConverter().fingerprintNormalized(f.anchor));
            assertEquals(0, commits.get()); assertEquals(1, closes.get());
        }
    }

    @Test void documentBalancesRespectCompanyRoundingCashAndAmbiguousNumbers() throws Exception {
        try (var f = new CustomerCreditGuiFixture()) {
            var store = new NormalizedInvoiceStore(f.anchor);
            var fractional = source(2, false); fractional.getRows().getFirst().setUnitprice(new BigDecimal("12.49"));
            long fractionalId = store.addInvoice(71, fractional);
            var cash = source(3, false); cash.setType(SSInvoiceType.CASH); long cashId = store.addInvoice(71, cash);
            store.addInvoice(71, source(4, true)); store.addInvoice(71, source(4, false));
            store.addInvoice(71, source(null, false)); f.anchor.commit();
            var selection = session(f, f::open);
            var snapshot = selection.documents();
            assertEquals(0, new BigDecimal("12.49").compareTo(snapshot.invoices().stream()
                    .filter(r -> r.id() == fractionalId).findFirst().orElseThrow().total()));
            assertEquals(0, BigDecimal.ZERO.compareTo(snapshot.invoices().stream()
                    .filter(r -> r.id() == cashId).findFirst().orElseThrow().balance()));
            for (var row : snapshot.invoices()) if (row.number() == null || row.number() == 4) assertNull(row.balance());
            try (var s = f.anchor.createStatement()) { s.executeUpdate("UPDATE company SET rounding_off=FALSE WHERE legacy_id=71"); }
            f.anchor.commit();
            assertEquals(0, new BigDecimal("12").compareTo(selection.documents().invoices().stream()
                    .filter(r -> r.id() == fractionalId).findFirst().orElseThrow().total()));
            selection.close(); assertThrows(SQLException.class, selection::documents);
        }
    }

    private static CustomerDocumentGuiSession session(CustomerCreditGuiFixture f, CustomerCreditDialogAdapter.Connections c) {
        return new CustomerDocumentGuiSession(c, f.gate, 71, 11, CustomerCreditGuiFixture.CLOCK);
    }
    @FunctionalInterface private interface Before { void call(Connection connection, String name) throws SQLException; }
    private static Connection proxy(Connection c, Before before) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    before.call(c, method.getName());
                    try { return method.invoke(c, args); }
                    catch (InvocationTargetException exception) { throw exception.getCause(); }
                });
    }
}
