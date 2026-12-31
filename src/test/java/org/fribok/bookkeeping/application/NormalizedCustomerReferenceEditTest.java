package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Values;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;

class NormalizedCustomerReferenceEditTest {
    private static long credit(NormalizedApplicationOwnerTest.Fixture f) throws Exception {
        var store = new NormalizedInvoiceStore(f.anchor);
        var invoice = store.findInvoice(71, f.customer).orElseThrow().document();
        var credit = SSCreditInvoice.forPersistence();
        credit.copyFrom(invoice);
        credit.setCreditingNr(invoice.getNumber());
        credit.setNumber(3);
        credit.setEntered(false);
        credit.setPrinted(false);
        long id = store.addCreditInvoice(71, credit);
        f.anchor.commit();
        return id;
    }

    @Test
    void editsOnlyReferenceFieldsForUnprintedDraftsAndSurvivesReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("references");
        long invoiceId, creditId;
        var invoiceValues = new Values("Our person", "Customer person", "Order reference", "Invoice note");
        var creditValues = new Values(null, "", "Credit ref", "Credit note");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            invoiceId = f.customer; creditId = credit(f);
            var docs = owner.select(71, 11).customers();
            var original = f.snapshot();
            var before = original;
            for (var item : List.of(Kind.INVOICE, Kind.CREDIT)) {
                long id = item == Kind.INVOICE ? invoiceId : creditId;
                var values = item == Kind.INVOICE ? invoiceValues : creditValues;
                var editor = docs.referenceEdit(item, id);
                var loaded = editor.load();
                var preview = editor.preview(loaded, values);
                assertEquals(before, f.snapshot());
                var result = editor.save(preview);
                assertEquals(values, result.references());
                assertEquals(result, editor.save(preview));
                before = f.snapshot();
            }
            var after = f.snapshot();
            after.remove("CUSTOMER_INVOICE"); after.remove("CUSTOMER_CREDIT_INVOICE");
            original.remove("CUSTOMER_INVOICE"); original.remove("CUSTOMER_CREDIT_INVOICE");
            assertEquals(original, after);
            assertEquals("1", f.value("SELECT crediting_invoice_number FROM customer_credit_invoice WHERE id=" + creditId));
            assertEquals("0", f.value("SELECT COUNT(*) FROM voucher"));
            var foreign = owner.select(72, 12).customers().referenceEdit(Kind.INVOICE, invoiceId);
            assertThrows(SQLException.class, foreign::load);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var docs = owner.select(71, 11).customers();
            assertEquals(invoiceValues, docs.referenceEdit(Kind.INVOICE, invoiceId).load().state().references());
            assertEquals(creditValues, docs.referenceEdit(Kind.CREDIT, creditId).load().state().references());
            assertEquals(1, docs.referenceEdit(Kind.CREDIT, creditId).load().state().creditedInvoice());
        }
    }

    @Test
    void stalePrintedBookedWrongYearAndForeignTokensNeverWrite() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var docs = owner.select(71, 11).customers();
            var editor = docs.referenceEdit(Kind.INVOICE, f.customer);
            var other = docs.referenceEdit(Kind.INVOICE, f.customer);
            var loaded = editor.load();
            var value = new Values("O", null, "A", "note");
            assertThrows(IllegalArgumentException.class, () -> editor.preview(loaded,
                    new Values("x".repeat(256), null, null, null)));
            assertThrows(SQLException.class, () -> other.preview(loaded, value));
            var plan = editor.preview(loaded, value);
            assertThrows(SQLException.class, () -> other.save(plan));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_invoice SET customer_order_number='Concurrent' WHERE id=" + f.customer);
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> editor.save(plan));
            assertEquals(before, f.snapshot());
            for (String change : List.of("printed=TRUE", "entered=TRUE", "invoice_date=DATE '2025-12-31'", "invoice_date=NULL")) {
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_invoice SET printed=FALSE,entered=FALSE,invoice_date=DATE '2026-02-02' WHERE id=" + f.customer);
                    sql.executeUpdate("UPDATE customer_invoice SET " + change + " WHERE id=" + f.customer);
                }
                f.anchor.commit();
                before = f.snapshot();
                assertThrows(IllegalArgumentException.class, editor::load);
                assertEquals(before, f.snapshot());
            }
        }
    }

    @Test
    void lateSqlFailureRollsBackAndUnknownCommitBlocksTheOwner() throws Exception {
        for (String failure : List.of("late", "before", "after")) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture();
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var selected = owner.select(71, 11);
                var editor = selected.customers().referenceEdit(Kind.INVOICE, f.customer);
                var preview = editor.preview(editor.load(), new Values("Bad", "Their", "ref", "note"));
                if (failure.equals("late")) {
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("ALTER TABLE customer_invoice ADD CONSTRAINT reject_reference CHECK(our_contact_person <> 'Bad')");
                    }
                    f.anchor.commit();
                } else f.failure.set(failure);
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> editor.save(preview));
                if (failure.equals("late")) {
                    assertEquals(before, f.snapshot());
                    assertFalse(owner.isBlocked());
                } else {
                    assertTrue(owner.isBlocked());
                    assertThrows(SQLException.class, () -> editor.save(preview));
                    assertThrows(SQLException.class, selected.customers()::documents);
                    assertEquals(failure.equals("after") ? "Bad" : null,
                            f.value("SELECT our_contact_person FROM customer_invoice WHERE id=" + f.customer));
                }
            }
        }
    }
    @Test
    void changedCustomerOrYearBoundsInvalidateTheReviewedDocument() throws Exception {
        for (String change : List.of("customer_name='Another customer'", "customer_number='new-number'")) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture();
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var editor = owner.select(71, 11).customers().referenceEdit(Kind.INVOICE, f.customer);
                var plan = editor.preview(editor.load(), new Values("Changed", null, null, null));
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_invoice SET " + change + " WHERE id=" + f.customer);
                }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(IllegalArgumentException.class, () -> editor.save(plan));
                assertEquals(before, f.snapshot());
            }
        }
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var editor = owner.select(71, 11).customers().referenceEdit(Kind.INVOICE, f.customer);
            var plan = editor.preview(editor.load(), new Values("Changed", null, null, null));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE accounting_year SET ends_on=DATE '2026-12-30' WHERE legacy_id=11");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> editor.save(plan));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void postUpdateReadFailureRollsBackSavepointEvenIfCallerCommits() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var real = f.open()) {
            real.setTransactionIsolation(java.sql.Connection.TRANSACTION_SERIALIZABLE);
            real.setAutoCommit(false);
            var service = new org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit(real);
            var state = service.load(71, 11, Kind.INVOICE, f.customer);
            var plan = service.preview(state, new Values("Changed", null, null, null));
            var updated = new java.util.concurrent.atomic.AtomicBoolean();
            var proxy = (java.sql.Connection) java.lang.reflect.Proxy.newProxyInstance(
                    java.sql.Connection.class.getClassLoader(), new Class<?>[] {java.sql.Connection.class},
                    (instance, method, args) -> {
                        try {
                            Object result = method.invoke(real, args);
                            if (method.getName().equals("prepareStatement") && args[0] instanceof String sql) {
                                var statement = (java.sql.PreparedStatement) result;
                                boolean update = sql.startsWith("UPDATE customer_invoice SET our_contact_person");
                                boolean read = sql.startsWith("SELECT d.number,d.invoice_date");
                                return java.lang.reflect.Proxy.newProxyInstance(
                                        java.sql.PreparedStatement.class.getClassLoader(),
                                        new Class<?>[] {java.sql.PreparedStatement.class}, (p, m, a) -> {
                                            if (read && updated.get() && m.getName().equals("executeQuery"))
                                                throw new SQLException("Injected post-update read failure");
                                            try {
                                                Object value = m.invoke(statement, a);
                                                if (update && m.getName().equals("executeUpdate")) updated.set(true);
                                                return value;
                                            } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
                                        });
                            }
                            return result;
                        } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
                    });
            assertThrows(SQLException.class,
                    () -> new org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit(proxy).save(plan));
            assertTrue(updated.get());
            real.commit();
            assertNull(f.value("SELECT our_contact_person FROM customer_invoice WHERE id=" + f.customer));
        }
    }

}
