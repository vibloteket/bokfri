package org.fribok.bookkeeping.gui.creditinvoice;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.*;

import org.fribok.bookkeeping.service.invoice.NormalizedCustomerFinancialEditService.Kind;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("integration")
class CustomerReferenceEditGuiTest {
    @Test
    void bothDocumentRoutesReviewAndConfirmWithoutChangingOtherValues() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        assertEquals("Ändra referenstexter i utkast",
                se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("customer.references.title"));
        assertTrue(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("customer.references.warning")
                .contains("utfärdats"));
        for (var kind : Kind.values()) {
            try (var f = new CustomerCreditGuiFixture()) {
                long id = CustomerFinancialEditAdapterTest.target(f, kind);
                String tableName = kind == Kind.INVOICE ? "customer_invoice" : "customer_credit_invoice";
                try (var sql = f.anchor.prepareStatement("UPDATE " + tableName
                        + " SET our_contact_person=?,customer_contact_person=NULL,customer_order_number='',invoice_text=?,printed=FALSE,customer_name='Example customer' WHERE id=?")) {
                    sql.setString(1, "Original"); sql.setString(2, "Line one\r\nLine two\tend\rThird"); sql.setLong(3, id); sql.executeUpdate();
                }
                f.anchor.commit();
                var before = CustomerFinancialEditAdapterTest.snapshot(f, kind, id, Set.of(), Set.of(),
                        Set.of("OUR_CONTACT_PERSON", "CUSTOMER_CONTACT_PERSON", "CUSTOMER_ORDER_NUMBER", "INVOICE_TEXT"));
                f.anchor.rollback();
                var session = new CustomerDocumentGuiSession(() -> {
                    assertFalse(SwingUtilities.isEventDispatchThread()); return f.open();
                }, f.gate, 71, 11, CustomerCreditGuiFixture.CLOCK);
                var frame = new AtomicReference<JFrame>();
                var viewRef = new AtomicReference<CustomerDocumentView>();
                try {
                    edt(() -> { var window = new JFrame(); frame.set(window);
                        var view = new CustomerDocumentView(window, session); viewRef.set(view);
                        window.add(view); window.setSize(1350, 700); window.setVisible(true); });
                    var view = viewRef.get();
                    var rows = component(view, kind == Kind.INVOICE ? "normalized-invoices" : "normalized-credits", JTable.class);
                    waitFor(() -> rows.getRowCount() == (kind == Kind.INVOICE ? 2 : 1));
                    edt(() -> select(rows, id));
                    SwingUtilities.invokeLater(() -> button(view,
                            kind == Kind.INVOICE ? "invoice-references" : "credit-references").doClick());
                    var dialog = showing();
                    try {
                        waitFor(() -> button(dialog, "reference-preview").isEnabled());
                        edt(() -> {
                            assertEquals("Line one\r\nLine two\tend\rThird", area(dialog, "reference-note").getText());
                            assertTrue(area(dialog, "reference-status").getText().contains("Example customer"));
                            assertTrue(check(dialog, "reference-customer-missing").isSelected());
                            assertFalse(check(dialog, "reference-order-missing").isSelected());
                            assertEquals("", area(dialog, "reference-order").getText());
                            area(dialog, "reference-our").setText("New contact");
                            button(dialog, "reference-preview").doClick();
                        });
                        waitFor(() -> check(dialog, "reference-confirm").isEnabled());
                        edt(() -> {
                            assertTrue(area(dialog, "reference-status").getText().contains("Original"));
                            assertTrue(area(dialog, "reference-status").getText().contains("New contact"));
                            assertFalse(button(dialog, "reference-save").isEnabled());
                            check(dialog, "reference-confirm").doClick();
                            assertTrue(button(dialog, "reference-save").isEnabled());
                            area(dialog, "reference-order").setText("Changed order");
                            assertFalse(check(dialog, "reference-confirm").isSelected());
                            assertFalse(button(dialog, "reference-save").isEnabled());
                            button(dialog, "reference-preview").doClick();
                        });
                        waitFor(() -> check(dialog, "reference-confirm").isEnabled());
                        edt(() -> { check(dialog, "reference-confirm").doClick(); button(dialog, "reference-save").doClick(); });
                        waitFor(() -> !dialog.isDisplayable());
                        var after = CustomerFinancialEditAdapterTest.snapshot(f, kind, id, Set.of(), Set.of(),
                                Set.of("OUR_CONTACT_PERSON", "CUSTOMER_CONTACT_PERSON", "CUSTOMER_ORDER_NUMBER", "INVOICE_TEXT"));
                        assertEquals(before, after);
                        try (var sql = f.anchor.createStatement(); var result = sql.executeQuery("SELECT our_contact_person,"
                                + "customer_contact_person,customer_order_number,invoice_text FROM " + tableName + " WHERE id=" + id)) {
                            assertTrue(result.next()); assertEquals("New contact", result.getString(1)); assertNull(result.getString(2));
                            assertEquals("Changed order", result.getString(3)); assertEquals("Line one\r\nLine two\tend\rThird", result.getString(4));
                        }
                        f.anchor.rollback();
                    } finally { edt(dialog::dispose); }
                } finally {
                    edt(() -> { if (viewRef.get() != null) viewRef.get().close(); if (frame.get() != null) frame.get().dispose(); });
                    session.close();
                }
            }
        }
    }

    @Test
    void replacingSelectionInvalidatesOpenReviewWithoutSaving() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new CustomerCreditGuiFixture()) {
            long id = CustomerFinancialEditAdapterTest.target(f, Kind.INVOICE);
            var session = new CustomerDocumentGuiSession(f::open, f.gate, 71, 11, CustomerCreditGuiFixture.CLOCK);
            var next = new CustomerDocumentGuiSession(f::open, f.gate, 71, 11, CustomerCreditGuiFixture.CLOCK);
            var frame = new AtomicReference<JFrame>(); var view = new AtomicReference<CustomerDocumentView>();
            try {
                edt(() -> { var window = new JFrame(); frame.set(window); var panel = new CustomerDocumentView(window, session);
                    view.set(panel); window.add(panel); window.setSize(1350, 700); window.setVisible(true); });
                var rows = component(view.get(), "normalized-invoices", JTable.class);
                waitFor(() -> rows.getRowCount() == 2);
                edt(() -> select(rows, id));
                SwingUtilities.invokeLater(() -> button(view.get(), "invoice-references").doClick());
                var dialog = showing();
                try {
                    waitFor(() -> button(dialog, "reference-preview").isEnabled());
                    edt(() -> { if (check(dialog, "reference-our-missing").isSelected()) check(dialog, "reference-our-missing").doClick();
                        area(dialog, "reference-our").setText("Not saved"); button(dialog, "reference-preview").doClick(); });
                    waitFor(() -> check(dialog, "reference-confirm").isEnabled());
                    edt(() -> { check(dialog, "reference-confirm").doClick(); view.get().replaceSelection(next); });
                    waitFor(() -> !dialog.isDisplayable());
                    try (var db = f.open()) {
                        assertNotEquals("Not saved", new org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit(db)
                                .load(71, 11, org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.INVOICE, id)
                                .references().ourContact());
                    }
                } finally { edt(dialog::dispose); }
            } finally {
                edt(() -> { if (view.get() != null) view.get().close(); if (frame.get() != null) frame.get().dispose(); });
                session.close(); next.close();
            }
        }
    }
    @Test
    void staleCustomerAndPrintedDocumentNeverBecomeConfirmedWrites() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new CustomerCreditGuiFixture()) {
            long id = CustomerFinancialEditAdapterTest.target(f, Kind.INVOICE);
            var session = new CustomerDocumentGuiSession(f::open, f.gate, 71, 11, CustomerCreditGuiFixture.CLOCK);
            var adapter = session.referenceEdit(
                    org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.INVOICE, id);
            var holder = new AtomicReference<CustomerReferenceEditDialog>();
            try {
                edt(() -> holder.set(new CustomerReferenceEditDialog(null, adapter, ignored -> fail("Unexpected confirmation"))));
                var dialog = holder.get();
                SwingUtilities.invokeLater(() -> dialog.setVisible(true));
                waitFor(() -> button(dialog, "reference-preview").isEnabled());
                edt(() -> {
                    if (check(dialog, "reference-our-missing").isSelected()) check(dialog, "reference-our-missing").doClick();
                    area(dialog, "reference-our").setText("Must not save");
                    button(dialog, "reference-preview").doClick();
                });
                waitFor(() -> check(dialog, "reference-confirm").isEnabled());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_invoice SET customer_name='Changed elsewhere' WHERE id=" + id);
                }
                f.anchor.commit();
                edt(() -> { check(dialog, "reference-confirm").doClick(); button(dialog, "reference-save").doClick(); });
                waitFor(() -> button(dialog, "reference-reload").isEnabled()
                        && area(dialog, "reference-status").getText().contains("misslyckades"));
                assertFalse(button(dialog, "reference-save").isEnabled());
                assertFalse(check(dialog, "reference-confirm").isSelected());
                try (var sql = f.anchor.createStatement(); var rows = sql.executeQuery(
                        "SELECT our_contact_person FROM customer_invoice WHERE id=" + id)) {
                    assertTrue(rows.next()); assertNotEquals("Must not save", rows.getString(1));
                }
                f.anchor.rollback();
                edt(dialog::dispose);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer_invoice SET printed=TRUE WHERE id=" + id);
                }
                f.anchor.commit();
                edt(() -> holder.set(new CustomerReferenceEditDialog(null, adapter, ignored -> fail("Unexpected confirmation"))));
                var printed = holder.get();
                SwingUtilities.invokeLater(() -> printed.setVisible(true));
                waitFor(() -> button(printed, "reference-reload").isEnabled()
                        && area(printed, "reference-status").getText().contains("misslyckades"));
                assertFalse(button(printed, "reference-preview").isEnabled());
                assertFalse(button(printed, "reference-save").isEnabled());
            } finally {
                edt(() -> { if (holder.get() != null) holder.get().dispose(); });
                session.close();
            }
        }
    }

    private static void select(JTable rows, long id) {
        for (int i = 0; i < rows.getRowCount(); i++) if (((Number) rows.getValueAt(i, 0)).longValue() == id) {
            rows.setRowSelectionInterval(i, i); return;
        }
        throw new AssertionError("Missing document " + id);
    }
    private static CustomerReferenceEditDialog showing() throws Exception {
        var result = new AtomicReference<CustomerReferenceEditDialog>();
        waitFor(() -> { for (Window w : Window.getWindows())
            if (w instanceof CustomerReferenceEditDialog d && d.isShowing()) result.set(d);
            return result.get() != null; });
        return result.get();
    }
    private static JButton button(Container c, String name) { return component(c, name, JButton.class); }
    private static JCheckBox check(Container c, String name) { return component(c, name, JCheckBox.class); }
    private static JTextArea area(Container c, String name) { return component(c, name, JTextArea.class); }
    private static <T extends Component> T component(Container root, String name, Class<T> type) {
        for (var child : root.getComponents()) {
            if (name.equals(child.getName())) return type.cast(child);
            if (child instanceof Container container) { var result = component(container, name, type); if (result != null) return result; }
        }
        return null;
    }
    private static void edt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }
    private static void waitFor(java.util.function.BooleanSupplier condition) throws Exception {
        CustomerCreditDialogAdapterTest.waitFor(condition);
    }
}
