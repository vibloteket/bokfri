package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore.Metadata;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerCreditMenuBinding;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerDocumentMetadataAdapter;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierDocumentMenuBinding;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierJournalAdapter;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierDocumentMetadataService.Kind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

import javax.swing.*;

@Tag("integration")
class NormalizedApplicationWorkspaceGuiTest {
    @BeforeEach
    void display() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    @Test
    void explicitChoicesLoadBothViewsWithoutPersistingOrGuessingSelectionAndRenderNamesLiterally()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("UPDATE company SET name='<html>Company' WHERE legacy_id=71");
            }
            f.anchor.commit();
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                edt(
                        () -> {
                            assertTrue(ui.workspace.selection().isEmpty());
                            assertFalse(button(ui, "apply").isEnabled());
                            assertFalse(combo(ui, "company").isEditable());
                            assertFalse(combo(ui, "year").isEditable());
                            assertEquals(0, combo(ui, "company").getSelectedIndex());
                            select(combo(ui, "company"), 71);
                            assertEquals(0, combo(ui, "year").getSelectedIndex());
                            assertFalse(button(ui, "apply").isEnabled());
                            return null;
                        });
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                assertEquals(before, f.snapshot());
                edt(
                        () -> {
                            assertTrue(
                                    combo(ui, "company")
                                            .getSelectedItem()
                                            .toString()
                                            .startsWith("71 : \"<html>"));
                            assertNotNull(find(ui.workspace, "workspace-supplier-contacts"));
                            assertNotNull(find(ui.workspace, "workspace-periodic-invoices"));
                            assertNotNull(find(ui.workspace, "workspace-manual-voucher"));
                            assertNotNull(find(ui.workspace, "workspace-voucher-register"));
                            assertNotNull(find(ui.workspace, "workspace-voucher-reversal"));
                            assertNotNull(find(ui.workspace, "workspace-financial-reports"));
                            assertNotNull(find(ui.workspace, "workspace-opening-balances"));
                            return null;
                        });
            }
        }
    }

    @Test
    void supplierContactsRequireSelectionAndReloadAfterStaleSave() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            seedContactRows(f);
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            loadSupplierContacts(ui);
            edt(() -> {
                assertFalse(find(ui.workspace, "supplier-contact-save").isEnabled());
                var contacts = (JComboBox<?>) find(ui.workspace, "supplier-contact-choice");
                assertEquals(2, contacts.getItemCount());
                contacts.setSelectedIndex(1);
                assertEquals("Old  ", ((JTextArea) find(ui.workspace, "supplier-contact-phone")).getText());
                assertTrue(((JCheckBox) find(ui.workspace, "supplier-contact-phone2-missing")).isSelected());
                return null;
            });
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("UPDATE supplier SET phone='Old ' WHERE id=2147483719");
            }
            f.anchor.commit();
            edt(() -> {
                click(ui.workspace, "supplier-contact-save");
                return null;
            });
            waitFor(() -> edt(() -> supplierContactStatus(ui, "stale")));
            assertEquals("Old ", f.value("SELECT phone FROM supplier WHERE id=2147483719"));
            loadSupplierContacts(ui);
            edt(() -> {
                var contacts = (JComboBox<?>) find(ui.workspace, "supplier-contact-choice");
                contacts.setSelectedIndex(1);
                ((JTextArea) find(ui.workspace, "supplier-contact-phone")).setText("New ");
                click(ui.workspace, "supplier-contact-phone2-missing");
                click(ui.workspace, "supplier-contact-save");
                return null;
            });
            waitFor(() -> edt(() -> supplierContactStatus(ui, "saved")));
            assertEquals("New ", f.value("SELECT phone FROM supplier WHERE id=2147483719"));
            assertEquals("", f.value("SELECT phone_2 FROM supplier WHERE id=2147483719"));
            assertEquals("keep\r\nexact", f.value("SELECT email FROM supplier WHERE id=2147483719"));
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            assertEquals(1, edt(() -> ((JComboBox<?>) find(ui.workspace, "supplier-contact-choice")).getItemCount()));
            loadSupplierContacts(ui);
            edt(() -> {
                var contacts = (JComboBox<?>) find(ui.workspace, "supplier-contact-choice");
                assertEquals(2, contacts.getItemCount());
                contacts.setSelectedIndex(1);
                assertEquals("Old  ", ((JTextArea) find(ui.workspace, "supplier-contact-phone")).getText());
                return null;
            });
        }
    }

    @Test
    void createsSupplierThroughGuardedRegisterAndReopensFile(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("supplier-register");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url); var ui = new Host(f)) {
                seedContactRows(f);
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                selectSupplierRegister(ui);
                edt(() -> {
                    click(ui.workspace, "supplier-new");
                    supplierCreationField(ui, "number").setText("DUP");
                    click(ui.workspace, "supplier-create");
                    assertTrue(supplierContactStatus(ui, "invalid-draft"));
                    supplierCreationField(ui, "name").setText("Ny leverantör");
                    supplierCreationField(ui, "phone").setText("0123");
                    supplierCreationField(ui, "email").setText("test@example.test");
                    click(ui.workspace, "supplier-create");
                    return null;
                });
                waitFor(() -> edt(() -> supplierContactStatus(ui, "number-in-use")));
                assertEquals("2", f.value("SELECT COUNT(*) FROM supplier"));
                edt(() -> {
                    assertEquals("Ny leverantör", supplierCreationField(ui, "name").getText());
                    supplierCreationField(ui, "number").setText("NEW-01");
                    click(ui.workspace, "supplier-create");
                    return null;
                });
                waitFor(() -> edt(() -> supplierContactStatus(ui, "created")));
                edt(() -> {
                    assertEquals("0123", ((JTextArea) find(ui.workspace, "supplier-contact-phone")).getText());
                    click(ui.workspace, "supplier-new");
                    supplierCreationField(ui, "number").setText("UNSAVED");
                    return null;
                });
                apply(ui, 72, 12);
                loaded(ui, 72, 0);
                edt(() -> {
                    click(ui.workspace, "supplier-new");
                    assertEquals("", supplierCreationField(ui, "number").getText());
                    click(ui.workspace, "supplier-create-cancel");
                    return null;
                });
            }
            assertFalse(java.nio.file.Files.exists(temp.resolve("supplier-register.lck")));
            String existing = url + ";ifexists=true;shutdown=true";
            try (var db = DriverManager.getConnection(existing, "SA", "")) {
                var store = new NormalizedRegisterStore(db);
                var created = store.getSuppliers(71).stream()
                        .filter(supplier -> "NEW-01".equals(supplier.getNumber())).findFirst().orElseThrow();
                assertEquals("Ny leverantör", created.getName());
                assertEquals("0123", created.getPhone1());
                assertNull(created.getPhone2());
                assertEquals("test@example.test", created.getEMail());
                assertEquals(1, created.getOutpaymentNumber());
                assertNull(created.getBankgiro());
                assertEquals("Ny leverantör", created.getAddress().getName());
                assertEquals("", created.getAddress().getAddress1());
                assertEquals(List.of("DUP"), store.supplierContacts(72).stream()
                        .map(NormalizedRegisterStore.SupplierContact::number).toList());
            }
        }
    }

    @Test
    void editsOneScopedCustomerContactAndPreservesHistoryAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("customer-contacts");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url); var ui = new Host(f)) {
                NormalizedApplicationOwnerTest.seedCustomerContacts(f);
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                loadCustomerContacts(ui);
                edt(() -> {
                    var contacts = (JComboBox<?>) find(ui.workspace, "customer-contact-choice");
                    assertEquals(2, contacts.getItemCount());
                    assertEquals(-1, contacts.getSelectedIndex());
                    assertFalse(find(ui.workspace, "customer-contact-save").isEnabled());
                    contacts.setSelectedIndex(0);
                    return null;
                });
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE customer SET phone='Old ' WHERE legacy_id=71");
                }
                f.anchor.commit();
                edt(() -> { click(ui.workspace, "customer-contact-save"); return null; });
                waitFor(() -> edt(() -> customerContactStatus(ui, "stale")));
                assertEquals("Old ", f.value("SELECT phone FROM customer WHERE legacy_id=71"));
                loadCustomerContacts(ui);
                var before = f.snapshot();
                edt(() -> {
                    ((JComboBox<?>) find(ui.workspace, "customer-contact-choice")).setSelectedIndex(0);
                    ((JTextArea) find(ui.workspace, "customer-contact-phone")).setText("New ");
                    click(ui.workspace, "customer-contact-phone2-missing");
                    click(ui.workspace, "customer-contact-save");
                    return null;
                });
                waitFor(() -> edt(() -> customerContactStatus(ui, "saved")));
                var after = f.snapshot();
                after.put("CUSTOMER", before.get("CUSTOMER"));
                assertEquals(before, after, "Invoice and address snapshots stay unchanged");
                apply(ui, 72, 12);
                loaded(ui, 72, 0);
                assertEquals(0, edt(() -> ((JComboBox<?>) find(ui.workspace, "customer-contact-choice")).getItemCount()));
            }
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
                var store = new NormalizedRegisterStore(db);
                var saved = store.customerContacts(71).getFirst();
                assertEquals("DUP", saved.number());
                assertEquals("New ", saved.phone());
                assertEquals("", saved.phone2());
                assertEquals("first\r\nsecond", saved.email());
                assertEquals("Leave alone", store.customerContacts(71).getLast().phone());
                assertEquals("Old  ", store.customerContacts(72).getFirst().phone());
            }
        }
    }

    @Test
    void createsEditsAndConfirmsCustomerProfileDeletionInTheWorkspace() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            NormalizedApplicationOwnerTest.seedCustomerContacts(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code) VALUES ('SEK')");
            }
            f.anchor.commit();
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-customer-contacts"));
                click(ui.workspace, "customer-profile-new");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "customer-profile-save").isEnabled()));
            edt(() -> {
                profileText(ui, "number", "K-100");
                profileText(ui, "name", "Ny kund");
                ((JTabbedPane) find(ui.workspace, "customer-profile-form")).setSelectedIndex(3);
                click(ui.workspace, "customer-profile-invoice-present");
                click(ui.workspace, "customer-profile-invoice-city-missing");
                profileText(ui, "invoice-city", "Lund");
                ((JTabbedPane) find(ui.workspace, "customer-profile-form")).setSelectedIndex(2);
                ((JComboBox<?>) find(ui.workspace, "customer-profile-currency")).setSelectedIndex(1);
                click(ui.workspace, "customer-profile-vatFree");
                click(ui.workspace, "customer-profile-save");
                return null;
            });
            waitFor(() -> edt(() -> customerContactStatus(ui, "profile-created")));
            assertEquals("Lund", f.value("""
                    SELECT a.city FROM customer_address a JOIN customer c ON a.customer_id=c.id WHERE c.number='K-100'
                    """));
            assertEquals("SEK", f.value("SELECT invoice_currency_code FROM customer WHERE number='K-100'"));
            openCustomerProfile(ui, 2);
            edt(() -> {
                profileText(ui, "name", "Nytt namn");
                click(ui.workspace, "customer-profile-save");
                return null;
            });
            waitFor(() -> edt(() -> customerContactStatus(ui, "profile-saved")));
            assertEquals("Nytt namn", f.value("SELECT name FROM customer WHERE number='K-100'"));
            openCustomerProfile(ui, 0);
            edt(() -> {
                click(ui.workspace, "customer-profile-delete");
                click(ui.workspace, "customer-profile-confirm");
                return null;
            });
            waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "customer-contact-status")).getText()
                    .contains("dokumenthistoriken och kan inte bytas eller tas bort")));
            assertEquals("3", f.value("SELECT COUNT(*) FROM customer WHERE number='DUP'"));
            edt(() -> { click(ui.workspace, "customer-profile-cancel"); return null; });
            openCustomerProfile(ui, 2);
            edt(() -> { click(ui.workspace, "customer-profile-delete"); return null; });
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer WHERE number='K-100'"));
            edt(() -> { click(ui.workspace, "customer-profile-confirm"); return null; });
            waitFor(() -> edt(() -> customerContactStatus(ui, "profile-deleted")));
            assertEquals("0", f.value("SELECT COUNT(*) FROM customer WHERE number='K-100'"));
        }
    }

    private static void openCustomerProfile(Host ui, int index) throws Exception {
        loadCustomerContacts(ui);
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "customer-contact-choice")).setSelectedIndex(index);
            click(ui.workspace, "customer-profile-edit");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "customer-profile-save").isEnabled()));
    }

    private static void profileText(Host ui, String key, String value) {
        var field = (JTextArea) find(ui.workspace, "customer-profile-" + key);
        assertTrue(field.isEditable());
        field.setText(value);
    }

    private static void loadCustomerContacts(Host ui) throws Exception {
        edt(() -> {
            ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                    .setSelectedComponent(find(ui.workspace, "workspace-customer-contacts"));
            click(ui.workspace, "customer-contact-load");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "customer-contact-choice").isEnabled()));
    }

    private static boolean customerContactStatus(Host ui, String key) {
        return ((JTextArea) find(ui.workspace, "customer-contact-status")).getText().equals(
                se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.customercontacts." + key));
    }

    @Test
    void purchasesAndReceivesStockInTheGuardedWorkspace(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("purchases");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url); var ui = new Host(f)) {
                NormalizedApplicationOwnerTest.seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('SEK',1)");
                }
                f.anchor.commit();
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                edt(() -> {
                    ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                            .setSelectedComponent(find(ui.workspace, "workspace-purchase-receipts"));
                    text(ui.workspace, "purchase-supplier", "SUP");
                    text(ui.workspace, "purchase-product", "ITEM");
                    text(ui.workspace, "purchase-order-date", "2026-03-01");
                    text(ui.workspace, "purchase-quantity", "5");
                    text(ui.workspace, "purchase-price", "10,50");
                    click(ui.workspace, "purchase-add-line");
                    text(ui.workspace, "purchase-product", "ITEM-2");
                    text(ui.workspace, "purchase-quantity", "3");
                    text(ui.workspace, "purchase-price", "9");
                    click(ui.workspace, "purchase-add-line");
                    text(ui.workspace, "purchase-product", "ITEM");
                    click(ui.workspace, "purchase-create");
                    return null;
                });
                waitFor(() -> edt(() -> purchaseStatus(ui).contains("41")));
                edt(() -> { click(ui.workspace, "purchase-balance"); return null; });
                waitFor(() -> edt(() -> purchaseStatus(ui).contains("2 i lager, 8")));
                edt(() -> {
                    assertFalse(find(ui.workspace, "purchase-receive").isEnabled());
                    ((JComboBox<?>) find(ui.workspace, "purchase-orders")).setSelectedIndex(0);
                    var review = (JTable) find(ui.workspace, "purchase-review");
                    assertEquals(2, review.getRowCount());
                    assertEquals("ITEM", review.getValueAt(0, 0));
                    assertEquals(5, review.getValueAt(0, 3));
                    assertEquals("10,5", review.getValueAt(0, 5));
                    click(ui.workspace, "purchase-fill-remaining");
                    assertEquals(3, review.getValueAt(1, 4));
                    review.setValueAt("2", 0, 4);
                    text(ui.workspace, "purchase-receipt-date", "2026-03-02");
                    click(ui.workspace, "purchase-receive");
                    return null;
                });
                waitFor(() -> edt(() -> purchaseStatus(ui).contains("4 i lager, 6")
                        && purchaseStatus(ui).contains("ITEM-2: 3 i lager, 0")));
                edt(() -> {
                    var review = (JTable) find(ui.workspace, "purchase-review");
                    assertEquals(2, review.getValueAt(0, 2));
                    assertEquals(3, review.getValueAt(0, 3));
                    assertEquals(0, review.getValueAt(1, 3));
                    assertFalse(review.isCellEditable(1, 4));
                    return null;
                });
                edt(() -> {
                    var history = find(ui.workspace, "purchase-history-panel");
                    ((JTabbedPane) history.getParent()).setSelectedComponent(history);
                    click(ui.workspace, "purchase-history-load");
                    return null;
                });
                waitFor(() -> edt(() -> find(ui.workspace, "purchase-history-orders").isEnabled()));
                edt(() -> {
                    ((JComboBox<?>) find(ui.workspace, "purchase-history-orders")).setSelectedIndex(0);
                    click(ui.workspace, "purchase-history-show");
                    return null;
                });
                waitFor(() -> edt(() -> ((JTable) find(ui.workspace, "purchase-history-table")).getRowCount() == 2));
                edt(() -> {
                    var table = (JTable) find(ui.workspace, "purchase-history-table");
                    assertEquals(1L, table.getValueAt(0, 2));
                    assertEquals("ITEM-2", table.getValueAt(1, 3));
                    assertEquals(3, table.getValueAt(1, 4));
                    assertFalse(table.isCellEditable(1, 4));
                    return null;
                });
                edt(() -> {
                    var table = (JTable) find(ui.workspace, "purchase-history-table");
                    assertFalse(find(ui.workspace, "purchase-invoice-preview").isEnabled());
                    table.setRowSelectionInterval(1, 1);
                    click(ui.workspace, "purchase-invoice-preview");
                    return null;
                });
                waitFor(() -> edt(() -> purchaseStatus(ui).contains("Summa till orderpris: 48")
                        && purchaseStatus(ui).contains("Ingen faktura skapad")));
                edt(() -> {
                    assertFalse(find(ui.workspace, "purchase-invoice-save").isEnabled());
                    text(ui.workspace, "purchase-invoice-date", "2026-03-02");
                    text(ui.workspace, "purchase-invoice-due", "2026-04-02");
                    text(ui.workspace, "purchase-invoice-reference", "EXT-42");
                    text(ui.workspace, "purchase-invoice-vat", "12,00");
                    text(ui.workspace, "purchase-invoice-account", "4010");
                    text(ui.workspace, "purchase-invoice-currency", "SEK");
                    text(ui.workspace, "purchase-invoice-rate", "1");
                    click(ui.workspace, "purchase-invoice-review");
                    assertTrue(purchaseStatus(ui).contains("totalt 60 SEK"));
                    assertTrue(find(ui.workspace, "purchase-invoice-save").isEnabled());
                    text(ui.workspace, "purchase-invoice-reference", "EXT-43");
                    assertFalse(find(ui.workspace, "purchase-invoice-save").isEnabled());
                    click(ui.workspace, "purchase-invoice-review");
                    return null;
                });
                assertEquals("1", f.value("SELECT COUNT(*) FROM supplier_invoice"));
                edt(() -> {
                    click(ui.workspace, "purchase-invoice-save");
                    return null;
                });
                waitFor(() -> edt(() -> purchaseStatus(ui).contains("Lagersaldot är oförändrat")));
                waitFor(() -> edt(() -> ((JTable) find(ui.workspace, "normalized-supplier-invoices")).getRowCount() == 2));
                assertEquals("1", f.value("SELECT COUNT(*) FROM purchase_receipt_invoice"));
                assertEquals("1", f.value("SELECT COUNT(*) FROM supplier_invoice WHERE reference_number='EXT-43'"
                        + " AND NOT entered AND NOT stock_influencing"));
                assertFalse(edt(() -> find(ui.workspace, "purchase-invoice-save").isEnabled()));
                edt(() -> {
                    var table = (JTable) find(ui.workspace, "purchase-history-table");
                    assertEquals("2", table.getValueAt(0, 5));
                    assertEquals("2", table.getValueAt(1, 5));
                    assertFalse(find(ui.workspace, "purchase-invoice-preview").isEnabled());
                    table.setRowSelectionInterval(0, 0);
                    assertFalse(find(ui.workspace, "purchase-invoice-preview").isEnabled());
                    click(ui.workspace, "purchase-history-show");
                    return null;
                });
                waitFor(() -> edt(() -> ((JTable) find(ui.workspace, "purchase-history-table")).getRowCount() == 2));
                edt(() -> {
                    var table = (JTable) find(ui.workspace, "purchase-history-table");
                    assertEquals("2", table.getValueAt(0, 5));
                    table.setRowSelectionInterval(1, 1);
                    assertFalse(find(ui.workspace, "purchase-invoice-preview").isEnabled());
                    return null;
                });
            }
            assertFalse(java.nio.file.Files.exists(temp.resolve("purchases.lck")));
            try (var owner = new NormalizedApplicationOwner(
                    () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var selected = owner.select(71, 11);
                try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "");
                     var sql = db.createStatement(); var rows = sql.executeQuery("""
                        SELECT i.reference_number, i.tax_sum, i.entered, i.stock_influencing
                        FROM purchase_receipt_invoice l JOIN supplier_invoice i ON i.id=l.supplier_invoice_id
                        """)) {
                    assertTrue(rows.next());
                    assertEquals("EXT-43", rows.getString(1));
                    assertEquals(0, new BigDecimal("12").compareTo(rows.getBigDecimal(2)));
                    assertFalse(rows.getBoolean(3));
                    assertFalse(rows.getBoolean(4));
                    assertFalse(rows.next());
                }
                var pending = selected.pendingPurchases().getFirst();
                assertEquals(List.of(3, 0), pending.remaining());
                assertEquals(4, selected.purchaseStock("ITEM").onHand());
                assertEquals(6, selected.purchaseStock("ITEM").ordered());
                assertEquals(List.of(2, 3), selected.purchaseHistory(pending.id()).stream()
                        .map(row -> row.quantity()).toList());
                var finalReceipt = selected.receivePurchase(pending, LocalDate.of(2026, 3, 3));
                assertNull(finalReceipt.remainingOrder());
                assertTrue(selected.pendingPurchases().isEmpty());
                assertEquals(7, selected.purchaseStock("ITEM").onHand());
                assertEquals(3, selected.purchaseStock("ITEM").ordered());
                assertEquals(3, selected.purchaseStock("ITEM-2").onHand());
                assertEquals(0, selected.purchaseStock("ITEM-2").ordered());
                assertEquals(pending.id(), selected.purchaseHistoryOrders().getFirst().id());
                var history = selected.purchaseHistory(pending.id());
                assertEquals(List.of(2, 2, 3), history.stream().map(row -> row.number()).toList());
                assertEquals(List.of(0, 1, 0), history.stream().map(row -> row.orderRow()).toList());
                assertEquals(2, history.getFirst().invoice().number());
                assertEquals(history.getFirst().invoice(), history.get(1).invoice());
                assertNull(history.getLast().invoice());
                assertEquals(LocalDate.of(2026, 3, 3), history.getLast().date());
                var second = owner.select(72, 12);
                assertEquals(0, second.purchaseStock("ITEM").onHand());
                assertEquals(0, second.purchaseStock("ITEM").ordered());
                assertEquals(0, second.purchaseStock("ITEM-2").onHand());
                assertTrue(second.purchaseHistoryOrders().isEmpty());
                assertTrue(second.purchaseHistory(pending.id()).isEmpty());
            }
        }
    }

    @Test
    void articleDescriptionEditPreservesPricesStockAndDocumentsAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("article-descriptions");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url); var ui = new Host(f)) {
                NormalizedApplicationOwnerTest.seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE product SET selling_price=12.34,purchase_price=7.89 WHERE legacy_id=71");
                    sql.executeUpdate("UPDATE product SET number='ITEM' WHERE legacy_id=171");
                    sql.executeUpdate("INSERT INTO product_description SELECT id,'en','Translation' FROM product WHERE legacy_id=71");
                    sql.executeUpdate("UPDATE purchase_order_row SET description='Historic description'");
                }
                f.anchor.commit();
                var before = f.snapshot();
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                edt(() -> {
                    ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                            .setSelectedComponent(find(ui.workspace, "workspace-product-descriptions"));
                    click(ui.workspace, "product-description-load");
                    return null;
                });
                waitFor(() -> edt(() -> find(ui.workspace, "product-description-choice").isEnabled()));
                edt(() -> {
                    var choices = (JComboBox<?>) find(ui.workspace, "product-description-choice");
                    assertEquals(2, choices.getItemCount());
                    assertFalse(find(ui.workspace, "product-description-save").isEnabled());
                    choices.setSelectedIndex(0);
                    var input = (JTextArea) find(ui.workspace, "product-description-input");
                    assertEquals("Stock item", input.getText());
                    input.setText("Ny beskrivning ");
                    click(ui.workspace, "product-description-save");
                    return null;
                });
                waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "product-description-status"))
                        .getText().equals("Artikelbeskrivningen sparades.")));
                var after = f.snapshot();
                after.put("PRODUCT", before.get("PRODUCT"));
                assertEquals(before, after);
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var db = DriverManager.getConnection(existing, "SA", "");
                    var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                            NormalizedApplicationOwnerTest.CLOCK)) {
                var selected = owner.select(71, 11);
                assertEquals(List.of("Ny beskrivning ", "Second stock item"), selected.productDescriptions().stream()
                        .map(NormalizedRegisterStore.ProductDescription::description).toList());
                try (var sql = db.createStatement(); var rows = sql.executeQuery("""
                        SELECT p.selling_price,p.purchase_price,d.description
                        FROM product p JOIN product_description d ON d.product_id=p.id WHERE p.legacy_id=71
                        """)) {
                    assertTrue(rows.next());
                    assertEquals(0, new BigDecimal("12.34").compareTo(rows.getBigDecimal(1)));
                    assertEquals(0, new BigDecimal("7.89").compareTo(rows.getBigDecimal(2)));
                    assertEquals("Translation", rows.getString(3));
                }
                assertEquals("Stock item", owner.select(72, 12).productDescriptions().getFirst().description());
            }
        }
    }

    @Test
    void articleRegisterCreatesEditsAndConfirmsDeletion() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-product-descriptions"));
                click(ui.workspace, "product-description-new");
                text(ui.workspace, "product-description-number", "NEW");
                ((JTextArea) find(ui.workspace, "product-description-input")).setText("New item");
                text(ui.workspace, "product-description-selling", "13,125");
                text(ui.workspace, "product-description-location", "A2");
                click(ui.workspace, "product-description-stock");
                click(ui.workspace, "product-description-save");
                return null;
            });
            waitFor(() -> edt(() -> articleStatus(ui).startsWith("Artikeln skapades.")));
            var active = edt(() -> ui.workspace.selection().orElseThrow());
            assertEquals(new BigDecimal("13.125"), active.productReviews().getFirst().settings().sellingPrice());
            assertEquals("A2", active.productReviews().getFirst().settings().location());
            assertTrue(active.productReviews().getFirst().settings().stockGoods());
            selectFirstArticle(ui);
            edt(() -> {
                assertFalse(((JTextField) find(ui.workspace, "product-description-number")).isEditable());
                text(ui.workspace, "product-description-purchase", "4,25");
                click(ui.workspace, "product-description-save");
                return null;
            });
            waitFor(() -> edt(() -> articleStatus(ui).equals("Artikelinställningarna sparades.")));
            assertEquals(new BigDecimal("4.25"), active.productReviews().getFirst().settings().purchasePrice());
            selectFirstArticle(ui);
            confirmArticleDeletion(ui, JOptionPane.CANCEL_OPTION);
            assertEquals(1, active.productReviews().size());
            confirmArticleDeletion(ui, JOptionPane.OK_OPTION);
            waitFor(() -> edt(() -> articleStatus(ui).equals("Artikeln togs bort.")));
            assertTrue(active.productReviews().isEmpty());
        }
    }

    private static String articleStatus(Host ui) {
        return ((JTextArea) find(ui.workspace, "product-description-status")).getText();
    }

    private static void selectFirstArticle(Host ui) throws Exception {
        edt(() -> { click(ui.workspace, "product-description-load"); return null; });
        waitFor(() -> edt(() -> find(ui.workspace, "product-description-choice").isEnabled()));
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "product-description-choice")).setSelectedIndex(0);
            return null;
        });
    }

    private static void confirmArticleDeletion(Host ui, int option) throws Exception {
        edt(() -> {
            SwingUtilities.invokeLater(() -> click(ui.workspace, "product-description-delete"));
            return null;
        });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) != null));
        edt(() -> {
            articleDeletionDialog(ui).setValue(option);
            return null;
        });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) == null));
    }

    private static JOptionPane articleDeletionDialog(Host ui) {
        for (var window : ui.frame.getOwnedWindows()) {
            if (!(window instanceof JDialog dialog) || !dialog.isShowing()) continue;
            if (dialog.getContentPane() instanceof JOptionPane pane) return pane;
            for (var child : dialog.getContentPane().getComponents()) {
                if (child instanceof JOptionPane pane) return pane;
            }
        }
        return null;
    }

    @Test
    void registerXlsxRequiresConfirmationAndClearsReviewOnCompanyChange(@TempDir Path temp) throws Exception {
        var file = temp.resolve("customers.xlsx");
        var customer = SSCustomer.forPersistence();
        customer.setNumber("001");
        customer.setName("Xlsx customer");
        new org.fribok.bookkeeping.service.spreadsheet.CustomerSpreadsheetService()
                .write(List.of(customer), file, false);
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-register-xlsx"));
                assertFalse(find(ui.workspace, "register-xlsx-apply").isEnabled());
                return null;
            });
            chooseRegisterWorkbook(ui, "register-xlsx-preview", file);
            waitFor(() -> edt(() -> find(ui.workspace, "register-xlsx-apply").isEnabled()));
            assertEquals("0", f.value("SELECT COUNT(*) FROM customer"));
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            assertFalse(edt(() -> find(ui.workspace, "register-xlsx-apply").isEnabled()));
            chooseRegisterWorkbook(ui, "register-xlsx-preview", file);
            waitFor(() -> edt(() -> find(ui.workspace, "register-xlsx-apply").isEnabled()));
            edt(() -> {
                SwingUtilities.invokeLater(() -> click(ui.workspace, "register-xlsx-apply"));
                return null;
            });
            waitFor(() -> edt(() -> articleDeletionDialog(ui) != null));
            edt(() -> { articleDeletionDialog(ui).setValue(JOptionPane.OK_OPTION); return null; });
            waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "register-xlsx-output"))
                    .getText().equals("Importerade 1 rader.")));
            assertEquals("72", f.value("SELECT c.legacy_id FROM customer r JOIN company c ON r.company_id=c.id"));
            var destination = temp.resolve("exported");
            chooseRegisterWorkbook(ui, "register-xlsx-export", destination);
            waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "register-xlsx-output"))
                    .getText().startsWith("Exporten sparades")));
            assertTrue(java.nio.file.Files.isRegularFile(temp.resolve("exported.xlsx")));
        }
    }

    private static void chooseRegisterWorkbook(Host ui, String action, Path path) throws Exception {
        edt(() -> {
            SwingUtilities.invokeLater(() -> click(ui.workspace, action));
            return null;
        });
        waitFor(() -> edt(() -> registerWorkbookChooser(ui) != null));
        edt(() -> {
            var chooser = registerWorkbookChooser(ui);
            chooser.setSelectedFile(path.toFile());
            chooser.approveSelection();
            return null;
        });
    }

    private static JFileChooser registerWorkbookChooser(Host ui) {
        for (var window : ui.frame.getOwnedWindows()) {
            if (window.isShowing() && find(window, "register-xlsx-file") instanceof JFileChooser chooser) return chooser;
        }
        return null;
    }

    @Test
    void tendersGuiSavesEditsCopiesAndConfirmsDeletion() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var ui = new Host(f)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-tenders"));
                click(ui.workspace, "tenders-new");
                text(ui.workspace, "tenders-customer", "C1");
                var table = (JTable) find(ui.workspace, "tenders-rows");
                table.setValueAt("ITEM", 0, 0);
                table.setValueAt("Artikelrad", 0, 1);
                table.setValueAt("1,25", 0, 2);
                table.setValueAt("10,75", 0, 3);
                return null;
            });
            confirmTender(ui, "save", JOptionPane.OK_OPTION);
            waitForTenderStatus(ui, "Offert 1 sparades");
            openFirstTender(ui);
            edt(() -> {
                ((JTextArea) find(ui.workspace, "tenders-notes")).setText("Ändrad offerttext");
                return null;
            });
            confirmTender(ui, "save", JOptionPane.OK_OPTION);
            waitForTenderStatus(ui, "Offert 1 sparades");
            openFirstTender(ui);
            confirmTender(ui, "copy", JOptionPane.OK_OPTION);
            waitForTenderStatus(ui, "Offert 2 skapades som kopia");
            assertEquals("Ändrad offerttext", f.value("SELECT sale_text FROM tender WHERE number=2"));
            openFirstTender(ui);
            confirmTender(ui, "delete", JOptionPane.CANCEL_OPTION);
            assertEquals("2", f.value("SELECT COUNT(*) FROM tender"));
            confirmTender(ui, "delete", JOptionPane.OK_OPTION);
            waitForTenderStatus(ui, "Offert 2 togs bort");
            assertEquals("1", f.value("SELECT COUNT(*) FROM tender"));
        }
    }

    private static void openFirstTender(Host ui) throws Exception {
        edt(() -> { click(ui.workspace, "tenders-load"); return null; });
        waitFor(() -> edt(() -> find(ui.workspace, "tenders-choice").isEnabled()));
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "tenders-choice")).setSelectedIndex(0);
            click(ui.workspace, "tenders-open");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "tenders-save").isEnabled()));
    }

    private static void confirmTender(Host ui, String action, int option) throws Exception {
        edt(() -> {
            SwingUtilities.invokeLater(() -> click(ui.workspace, "tenders-" + action));
            return null;
        });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) != null));
        edt(() -> { articleDeletionDialog(ui).setValue(option); return null; });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) == null));
    }

    private static void waitForTenderStatus(Host ui, String prefix) throws Exception {
        waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "tenders-status")).getText().startsWith(prefix)));
    }

    @Test
    void customerOrdersGuiConfirmsMultiRowDraftAndShowsLinkedOrderReadOnly() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var ui = new Host(f)) {
            NormalizedApplicationCustomerOrdersTest.seed(f);
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-customer-orders"));
                click(ui.workspace, "customer-orders-new");
                text(ui.workspace, "customer-orders-customer", "C1");
                click(ui.workspace, "customer-orders-add");
                var table = (JTable) find(ui.workspace, "customer-orders-rows");
                for (int row = 0; row < 2; row++) {
                    table.setValueAt(row == 0 ? "ITEM" : "ITEM-2", row, 0);
                    table.setValueAt("Line " + row, row, 1);
                    table.setValueAt("2", row, 2);
                    table.setValueAt("12,375", row, 3);
                }
                return null;
            });
            confirmCustomerOrder(ui, JOptionPane.CANCEL_OPTION);
            assertEquals("0", f.value("SELECT COUNT(*) FROM customer_order"));
            confirmCustomerOrder(ui, JOptionPane.OK_OPTION);
            waitFor(() -> edt(() -> customerOrderStatus(ui).startsWith("Order 41 sparades")));
            assertEquals("2", f.value("SELECT COUNT(*) FROM customer_order_row"));
            openFirstCustomerOrder(ui);
            waitFor(() -> edt(() -> find(ui.workspace, "customer-orders-save").isEnabled()));
            edt(() -> {
                var table = (JTable) find(ui.workspace, "customer-orders-rows");
                assertEquals("12.375", table.getValueAt(0, 3));
                table.setValueAt("3", 0, 2);
                return null;
            });
            confirmCustomerOrder(ui, JOptionPane.OK_OPTION);
            waitFor(() -> edt(() -> customerOrderStatus(ui).startsWith("Order 41 sparades")));
            assertEquals("3", f.value("SELECT CAST(quantity AS INTEGER) FROM customer_order_row WHERE row_number=0"));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE customer_order SET invoice_number=1");
            }
            f.anchor.commit();
            openFirstCustomerOrder(ui);
            waitFor(() -> edt(() -> customerOrderStatus(ui).startsWith("Fakturakopplad order")));
            edt(() -> {
                assertFalse(find(ui.workspace, "customer-orders-save").isEnabled());
                assertFalse(((JTable) find(ui.workspace, "customer-orders-rows")).isCellEditable(0, 2));
                return null;
            });
        }
    }

    private static String customerOrderStatus(Host ui) {
        return ((JTextArea) find(ui.workspace, "customer-orders-status")).getText();
    }

    private static void openFirstCustomerOrder(Host ui) throws Exception {
        edt(() -> { click(ui.workspace, "customer-orders-load"); return null; });
        waitFor(() -> edt(() -> find(ui.workspace, "customer-orders-choice").isEnabled()));
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "customer-orders-choice")).setSelectedIndex(0);
            click(ui.workspace, "customer-orders-open");
            return null;
        });
    }

    private static void confirmCustomerOrder(Host ui, int option) throws Exception {
        edt(() -> {
            SwingUtilities.invokeLater(() -> click(ui.workspace, "customer-orders-save"));
            return null;
        });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) != null));
        edt(() -> { articleDeletionDialog(ui).setValue(option); return null; });
        waitFor(() -> edt(() -> articleDeletionDialog(ui) == null));
    }

    @Test
    void cancellationRequiresConfirmationAndSurvivesReopening(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("purchase-cancellation");
        var date = LocalDate.of(2026, 3, 1);
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url)) {
                NormalizedApplicationOwnerTest.seedPurchases(f);
                try (var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                    var selected = owner.select(71, 11);
                    var order = selected.createPurchase(new org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.OrderDraft(
                            "SUP", date, List.of(new org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Line(
                            "ITEM", 5, BigDecimal.ONE))));
                    selected.receivePurchase(order, date, List.of(2));
                }
                try (var ui = new Host(f)) {
                    ready(ui);
                    apply(ui, 71, 11);
                    loaded(ui, 71, 1);
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                                .setSelectedComponent(find(ui.workspace, "workspace-purchase-receipts"));
                        click(ui.workspace, "purchase-load");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ui.workspace, "purchase-orders").isEnabled()));
                    edt(() -> {
                        var choices = (JComboBox<?>) find(ui.workspace, "purchase-orders");
                        choices.setSelectedIndex(0);
                        assertFalse(find(ui.workspace, "purchase-confirm-cancellation").isEnabled());
                        click(ui.workspace, "purchase-cancel-remainder");
                        assertTrue(find(ui.workspace, "purchase-confirm-cancellation").isEnabled());
                        assertFalse(find(ui.workspace, "purchase-receive").isEnabled());
                        choices.setSelectedIndex(-1);
                        choices.setSelectedIndex(0);
                        assertFalse(find(ui.workspace, "purchase-confirm-cancellation").isEnabled());
                        click(ui.workspace, "purchase-cancel-remainder");
                        click(ui.workspace, "purchase-confirm-cancellation");
                        return null;
                    });
                    waitFor(() -> edt(() -> purchaseStatus(ui).contains("4 i lager, 3")));
                    assertFalse(edt(() -> find(ui.workspace, "purchase-confirm-cancellation").isEnabled()));
                }
            }
            try (var owner = new NormalizedApplicationOwner(
                    () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var selected = owner.select(71, 11);
                assertTrue(selected.pendingPurchases().isEmpty());
                var order = selected.purchaseHistoryOrders().getFirst();
                assertTrue(order.remainderCancelled());
                assertEquals(2, selected.purchaseHistory(order.id()).getFirst().quantity());
                assertEquals(4, selected.purchaseStock("ITEM").onHand());
                assertEquals(3, selected.purchaseStock("ITEM").ordered());
            }
        }
    }

    @Test
    void stockOverviewShowsAvailableAndOrderedWithoutWritingOrLeakingCompanyRows() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE product SET expired=TRUE WHERE legacy_id=71");
                sql.executeUpdate("""
                        INSERT INTO product(legacy_id,company_id,number,description,expired,stock_goods)
                        SELECT 271,id,'DUP','Stock duplicate',FALSE,TRUE FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("""
                        INSERT INTO product(legacy_id,company_id,number,description,expired,stock_goods)
                        SELECT 272,id,'DUP','Non-stock duplicate',FALSE,FALSE FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("""
                        INSERT INTO customer_order(legacy_id,company_id,tax_free,eu_sale_commodity,
                            eu_sale_third_party_commodity,printed,hide_unit_price)
                        SELECT 1,id,FALSE,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("""
                        INSERT INTO customer_order_row(order_id,company_id,row_number,product_number,quantity)
                        SELECT id,company_id,0,'ITEM',4 FROM customer_order WHERE legacy_id=1
                        """);
            }
            f.anchor.commit();
            var before = f.snapshot();
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                selectStockOverview(ui);
                click(ui.workspace, "stock-overview-load");
                return null;
            });
            waitFor(() -> edt(() -> table(ui, "stock-overview-rows").getRowCount() == 3));
            edt(() -> {
                var table = table(ui, "stock-overview-rows");
                assertEquals("DUP", table.getValueAt(0, 0));
                for (int col = 3; col < 7; col++) assertNull(table.getValueAt(0, col));
                assertEquals("ITEM", table.getValueAt(1, 0));
                assertEquals(true, table.getValueAt(1, 2));
                assertEquals(List.of(2, 4, -2, 3), java.util.stream.IntStream.range(3, 7)
                        .mapToObj(col -> table.getValueAt(1, col)).toList());
                assertFalse(table.isCellEditable(1, 3));
                return null;
            });
            assertEquals(before, f.snapshot());
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            edt(() -> {
                selectStockOverview(ui);
                assertEquals(0, table(ui, "stock-overview-rows").getRowCount());
                click(ui.workspace, "stock-overview-load");
                return null;
            });
            waitFor(() -> edt(() -> table(ui, "stock-overview-rows").getRowCount() == 2));
            edt(() -> {
                var table = table(ui, "stock-overview-rows");
                assertEquals("ITEM", table.getValueAt(0, 0));
                assertEquals(false, table.getValueAt(0, 2));
                for (int col = 3; col < 7; col++) assertEquals(0, table.getValueAt(0, col));
                return null;
            });
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void outboundDeliveryRequiresFreshConfirmationAndClearsOnCompanyChange() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            var before = f.snapshot();
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                openDispatch(ui);
                enterDispatch(ui);
                assertFalse(find(ui.workspace, "dispatch-confirm").isEnabled());
                click(ui.workspace, "dispatch-preview");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "dispatch-confirm").isEnabled()));
            assertEquals(before, f.snapshot());
            edt(() -> {
                assertTrue(((JTextArea) find(ui.workspace, "dispatch-review")).getText().contains("ITEM: leverera 1"));
                text(ui.workspace, "dispatch-note", "Reviewed dispatch");
                assertFalse(find(ui.workspace, "dispatch-confirm").isEnabled());
                click(ui.workspace, "dispatch-preview");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "dispatch-confirm").isEnabled()));
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            edt(() -> {
                openDispatch(ui);
                assertFalse(find(ui.workspace, "dispatch-confirm").isEnabled());
                assertFalse(find(ui.workspace, "dispatch-preview").isEnabled());
                assertEquals("", ((JTextArea) find(ui.workspace, "dispatch-review")).getText());
                return null;
            });
            assertEquals(before, f.snapshot());
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                openDispatch(ui);
                enterDispatch(ui);
                text(ui.workspace, "dispatch-note", "Reviewed dispatch");
                click(ui.workspace, "dispatch-preview");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "dispatch-confirm").isEnabled()));
            edt(() -> {
                click(ui.workspace, "dispatch-confirm");
                assertFalse(find(ui.workspace, "dispatch-confirm").isEnabled());
                return null;
            });
            waitFor(() -> edt(() -> ((javax.swing.JLabel) find(ui.workspace, "dispatch-status"))
                    .getText().startsWith("Utleverans 1 sparades.")));
            assertEquals("Reviewed dispatch", f.value("SELECT delivery_text FROM outdelivery WHERE number=1"));
            assertEquals("1", f.value("SELECT change_quantity FROM outdelivery_row"));
            var after = f.snapshot();
            after.put("OUTDELIVERY", before.get("OUTDELIVERY"));
            after.put("OUTDELIVERY_ROW", before.get("OUTDELIVERY_ROW"));
            assertEquals(before, after);
        }
    }

    private static void openDispatch(Host ui) {
        ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                .setSelectedComponent(find(ui.workspace, "workspace-outbound-delivery"));
    }

    private static void enterDispatch(Host ui) {
        text(ui.workspace, "dispatch-date", "2026-03-05");
        text(ui.workspace, "dispatch-product", "ITEM");
        text(ui.workspace, "dispatch-quantity", "1");
        click(ui.workspace, "dispatch-add");
    }

    @Test
    void stockHistoryDisplaysExactStoredRowsAndClearsOnCompanyChange(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("stock-history");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("""
                        INSERT INTO inventory(id,legacy_id,company_id,number,inventory_date,inventory_text)
                        SELECT 2147483650+legacy_id,legacy_id,id,7,DATE '2020-01-02','Count '||legacy_id FROM company
                        """);
                sql.executeUpdate("INSERT INTO inventory_row VALUES (2147483721, 4, 'OLD ', NULL, -2)");
                sql.executeUpdate("INSERT INTO inventory_row VALUES (2147483721, 1, 'OLD ', 9, 0)");
                sql.executeUpdate("""
                        INSERT INTO outdelivery(id,legacy_id,company_id,delivery_text)
                        SELECT 2147483721,1,id,'Dispatch' FROM company WHERE legacy_id=71
                        """);
                sql.executeUpdate("INSERT INTO outdelivery_row VALUES (2147483721, 0, 'OLD ', 3)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                edt(() -> {
                    ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                            .setSelectedComponent(find(ui.workspace, "workspace-stock-history"));
                    click(ui.workspace, "stock-history-load");
                    return null;
                });
                waitFor(() -> edt(() -> table(ui, "stock-history-documents").getRowCount() == 1));
                edt(() -> {
                    var headers = table(ui, "stock-history-documents");
                    assertEquals(2147483721L, headers.getValueAt(0, 0));
                    assertEquals(LocalDate.of(2020, 1, 2), headers.getValueAt(0, 2));
                    headers.setRowSelectionInterval(0, 0);
                    click(ui.workspace, "stock-history-show");
                    return null;
                });
                waitFor(() -> edt(() -> table(ui, "stock-history-lines").getRowCount() == 2));
                edt(() -> {
                    var lines = table(ui, "stock-history-lines");
                    assertEquals("OLD ", lines.getValueAt(0, 0));
                    assertEquals(9, lines.getValueAt(0, 1));
                    assertEquals(0, lines.getValueAt(0, 2));
                    assertNull(lines.getValueAt(1, 1));
                    assertEquals(-2, lines.getValueAt(1, 2));
                    assertFalse(lines.isCellEditable(0, 2));
                    ((JComboBox<?>) find(ui.workspace, "stock-history-kind")).setSelectedIndex(1);
                    assertEquals(0, lines.getRowCount());
                    click(ui.workspace, "stock-history-load");
                    return null;
                });
                waitFor(() -> edt(() -> table(ui, "stock-history-documents").getRowCount() == 1));
                edt(() -> {
                    var headers = table(ui, "stock-history-documents");
                    assertNull(headers.getValueAt(0, 1));
                    headers.setRowSelectionInterval(0, 0);
                    click(ui.workspace, "stock-history-show");
                    return null;
                });
                waitFor(() -> edt(() -> table(ui, "stock-history-lines").getRowCount() == 1));
                edt(() -> {
                    assertEquals(3, table(ui, "stock-history-lines").getValueAt(0, 2));
                    assertEquals("Dispatch", ((JTextArea) find(ui.workspace, "stock-history-note")).getText());
                    return null;
                });
                apply(ui, 72, 12);
                loaded(ui, 72, 0);
                edt(() -> {
                    assertEquals(0, table(ui, "stock-history-documents").getRowCount());
                    assertEquals(0, table(ui, "stock-history-lines").getRowCount());
                    assertFalse(find(ui.workspace, "stock-history-show").isEnabled());
                    return null;
                });
            }
            assertEquals(before, f.snapshot());
        }
        String existing = url + ";ifexists=true;shutdown=true";
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                        NormalizedApplicationOwnerTest.CLOCK)) {
            var kind = org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind.INVENTORY;
            assertTrue(owner.select(72, 12).stockHistoryDocument(kind, 2147483721L).isEmpty());
            var document = owner.select(71, 11).stockHistoryDocument(kind, 2147483721L).orElseThrow();
            assertEquals("Count 71", document.header().text());
            assertEquals(2, document.lines().size());
        }
    }

    @Test
    void inventoryCountRequiresFreshReviewAndSavesTheConfirmedDifference() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            var before = f.snapshot();
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            previewInventory(ui, "0");
            assertEquals(before, f.snapshot());
            edt(() -> {
                var review = ((JTextArea) find(ui.workspace, "inventory-count-review")).getText();
                assertTrue(review.contains("Tidigare saldo: 2"));
                assertTrue(review.contains("Räknat antal: 0"));
                assertTrue(review.contains("Differens: -2"));
                text(ui.workspace, "inventory-count-counted", "3");
                assertFalse(find(ui.workspace, "inventory-count-confirm").isEnabled());
                assertEquals("", ((JTextArea) find(ui.workspace, "inventory-count-review")).getText());
                click(ui.workspace, "inventory-count-preview");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "inventory-count-confirm").isEnabled()));
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            edt(() -> {
                assertFalse(find(ui.workspace, "inventory-count-confirm").isEnabled());
                assertEquals("", ((JTextArea) find(ui.workspace, "inventory-count-review")).getText());
                return null;
            });
            assertEquals(before, f.snapshot());
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            waitFor(() -> edt(() -> find(ui.workspace, "inventory-count-add").isEnabled()));
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-inventory-count"));
                text(ui.workspace, "inventory-count-date", "2026-03-05");
                text(ui.workspace, "inventory-count-article", "ITEM");
                text(ui.workspace, "inventory-count-counted", "3");
                click(ui.workspace, "inventory-count-add");
                text(ui.workspace, "inventory-count-article", "ITEM-2");
                text(ui.workspace, "inventory-count-counted", "6");
                click(ui.workspace, "inventory-count-add");
                click(ui.workspace, "inventory-count-preview");
                return null;
            });
            waitFor(() -> edt(() -> find(ui.workspace, "inventory-count-confirm").isEnabled()));
            edt(() -> {
                click(ui.workspace, "inventory-count-confirm");
                assertFalse(find(ui.workspace, "inventory-count-confirm").isEnabled());
                return null;
            });
            waitFor(() -> edt(() -> ((javax.swing.JLabel) find(ui.workspace, "inventory-count-status"))
                    .getText().startsWith("Inventering 1 sparades.")));
            assertEquals("2", f.value("SELECT stock_quantity FROM inventory_row WHERE product_number='ITEM'"));
            assertEquals("1", f.value("SELECT change_quantity FROM inventory_row WHERE product_number='ITEM'"));
            assertEquals("6", f.value("SELECT change_quantity FROM inventory_row WHERE product_number='ITEM-2'"));
            var after = f.snapshot();
            after.put("INVENTORY", before.get("INVENTORY"));
            after.put("INVENTORY_ROW", before.get("INVENTORY_ROW"));
            assertEquals(before, after);
        }
    }

    private static void previewInventory(Host ui, String count) throws Exception {
        edt(() -> {
            ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                    .setSelectedComponent(find(ui.workspace, "workspace-inventory-count"));
            text(ui.workspace, "inventory-count-date", "2026-03-05");
            text(ui.workspace, "inventory-count-article", "ITEM");
            text(ui.workspace, "inventory-count-counted", count);
            click(ui.workspace, "inventory-count-preview");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "inventory-count-confirm").isEnabled()));
    }

    private static void selectStockOverview(Host ui) {
        ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                .setSelectedComponent(find(ui.workspace, "workspace-stock-overview"));
    }

    private static String purchaseStatus(Host ui) {
        return ((JTextArea) find(ui.workspace, "purchase-status")).getText();
    }

    @Test
    void editsSupplierProfileOnlyAfterFreshReviewAndReopensFile(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("supplier-profile");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url); var ui = new Host(f)) {
                seedContactRows(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE supplier SET bankgiro='123-4567',outpayment_number=40 WHERE legacy_id=71");
                    sql.executeUpdate("UPDATE supplier_invoice SET supplier_number='DUP' WHERE id=" + f.supplier);
                    sql.executeUpdate("""
                            INSERT INTO supplier_address(supplier_id,company_id,name,city)
                            SELECT id,company_id,'Existing recipient','Old town ' FROM supplier WHERE legacy_id=71
                            """);
                }
                f.anchor.commit();
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                openSupplierProfile(ui);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE supplier_address SET city='Old town' WHERE supplier_id=2147483719");
                }
                f.anchor.commit();
                edt(() -> {
                    setSupplierProfileField(ui, "name", "Updated supplier");
                    click(ui.workspace, "supplier-profile-save");
                    return null;
                });
                waitFor(() -> edt(() -> supplierContactStatus(ui, "stale")));
                assertEquals("Company 71", f.value("SELECT name FROM supplier WHERE legacy_id=71"));
                openSupplierProfile(ui);
                edt(() -> {
                    setSupplierProfileField(ui, "name", "Updated supplier");
                    setSupplierProfileField(ui, "person", "Anna");
                    setSupplierProfileField(ui, "line1", "Storgatan 1");
                    setSupplierProfileField(ui, "line2", "");
                    click(ui.workspace, "supplier-profile-save");
                    return null;
                });
                waitFor(() -> edt(() -> supplierContactStatus(ui, "profile-saved")));
                assertEquals("Stored supplier", f.value("SELECT supplier_name FROM supplier_invoice WHERE id=" + f.supplier));
            }
            assertFalse(java.nio.file.Files.exists(temp.resolve("supplier-profile.lck")));
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
                var store = new NormalizedRegisterStore(db);
                var supplier = store.getSuppliers(71).getFirst();
                assertEquals("DUP", supplier.getNumber());
                assertEquals("Updated supplier", supplier.getName());
                assertEquals("Anna", supplier.getYourContact());
                assertEquals("Old  ", supplier.getPhone1());
                assertEquals("123-4567", supplier.getBankgiro());
                assertEquals(40, supplier.getOutpaymentNumber());
                assertEquals("Existing recipient", supplier.getAddress().getName());
                assertEquals("Storgatan 1", supplier.getAddress().getAddress1());
                assertEquals("", supplier.getAddress().getAddress2());
                assertEquals("Old town", supplier.getAddress().getCity());
                assertNull(supplier.getAddress().getCountry());
                assertEquals("Company 72", store.getSuppliers(72).getFirst().getName());
                assertNull(store.getSuppliers(72).getFirst().getAddress());
            }
        }
    }

    @Test
    void reviewsSupplierSettingsBeforeWritingAndConfirmsDeletionSeparately() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            seedContactRows(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code) VALUES ('EUR')");
                sql.executeUpdate("UPDATE supplier SET bankgiro='123-4567' WHERE legacy_id=71");
                sql.executeUpdate("UPDATE supplier_invoice SET supplier_number='DUP' WHERE id=" + f.supplier);
            }
            f.anchor.commit();
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            openSupplierSettings(ui, 1);
            edt(() -> {
                var bank = (JTextArea) find(ui.workspace, "supplier-contact-settings-bankgiro");
                bank.setText("987-6543");
                ((JComboBox<?>) find(ui.workspace, "supplier-settings-currency")).setSelectedIndex(1);
                click(ui.workspace, "supplier-settings-review");
                var review = ((JTextArea) find(ui.workspace, "supplier-settings-confirmation")).getText();
                assertTrue(review.contains("123-4567") && review.contains("987-6543") && review.contains("EUR"));
                assertFalse(bank.isEditable());
                return null;
            });
            assertEquals("123-4567", f.value("SELECT bankgiro FROM supplier WHERE legacy_id=71"));
            edt(() -> {
                click(ui.workspace, "supplier-settings-back");
                assertFalse(find(ui.workspace, "supplier-settings-confirm").isEnabled());
                click(ui.workspace, "supplier-settings-review");
                click(ui.workspace, "supplier-settings-confirm");
                return null;
            });
            waitFor(() -> edt(() -> supplierContactStatus(ui, "settings-saved")));
            assertEquals("987-6543", f.value("SELECT bankgiro FROM supplier WHERE legacy_id=71"));
            assertEquals("EUR", f.value("SELECT currency_code FROM supplier WHERE legacy_id=71"));
            assertNull(f.value("SELECT currency_code FROM supplier_invoice WHERE id=" + f.supplier));
            openSupplierSettings(ui, 1);
            edt(() -> {
                click(ui.workspace, "supplier-settings-delete");
                click(ui.workspace, "supplier-settings-confirm-delete");
                return null;
            });
            waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "supplier-contact-status")).getText()
                    .contains("kan inte tas bort")));
            assertEquals("2", f.value("SELECT COUNT(*) FROM supplier WHERE number='DUP'"));
            edt(() -> { click(ui.workspace, "supplier-create-cancel"); return null; });
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            openSupplierSettings(ui, 1);
            edt(() -> { click(ui.workspace, "supplier-settings-delete"); return null; });
            assertEquals("2", f.value("SELECT COUNT(*) FROM supplier WHERE number='DUP'"));
            edt(() -> { click(ui.workspace, "supplier-settings-confirm-delete"); return null; });
            waitFor(() -> edt(() -> supplierContactStatus(ui, "settings-deleted")));
            assertEquals("1", f.value("SELECT COUNT(*) FROM supplier WHERE number='DUP'"));
            assertEquals("Company 71", f.value("SELECT name FROM supplier WHERE number='DUP'"));
        }
    }

    private static void openSupplierSettings(Host ui, int index) throws Exception {
        loadSupplierContacts(ui);
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "supplier-contact-choice")).setSelectedIndex(index);
            click(ui.workspace, "supplier-settings-edit");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "supplier-settings-review").isEnabled()));
    }

    private static void openSupplierProfile(Host ui) throws Exception {
        loadSupplierContacts(ui);
        edt(() -> {
            ((JComboBox<?>) find(ui.workspace, "supplier-contact-choice")).setSelectedIndex(1);
            click(ui.workspace, "supplier-profile-edit");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "supplier-profile-save").isEnabled()));
    }

    private static void setSupplierProfileField(Host ui, String key, String value) {
        String name = "supplier-contact-profile-" + key;
        if (((JCheckBox) find(ui.workspace, name + "-missing")).isSelected()) {
            click(ui.workspace, name + "-missing");
        }
        ((JTextArea) find(ui.workspace, name)).setText(value);
    }

    @Test
    void uncertainSupplierCreationRetiresTheWorkspaceWithoutReenablingSubmitOrReload() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            selectSupplierRegister(ui);
            var reenabled = new java.util.concurrent.atomic.AtomicBoolean();
            edt(() -> {
                click(ui.workspace, "supplier-new");
                supplierCreationField(ui, "number").setText("NEW");
                supplierCreationField(ui, "name").setText("New supplier");
                for (var watched : List.of(button(ui, "reload"), find(ui.workspace, "supplier-create"))) {
                    watched.addPropertyChangeListener("enabled", event -> {
                        if (Boolean.TRUE.equals(event.getNewValue())) reenabled.set(true);
                    });
                }
                f.failure.set("after");
                click(ui.workspace, "supplier-create");
                return null;
            });
            waitFor(() -> edt(() -> !find(ui.workspace, "workspace-documents").isEnabled()));
            assertFalse(edt(() -> button(ui, "reload").isEnabled()));
            assertFalse(edt(() -> find(ui.workspace, "supplier-create").isEnabled()));
            assertFalse(reenabled.get());
            assertEquals("1", f.value("SELECT COUNT(*) FROM supplier WHERE number='NEW'"));
            assertEquals("1", f.value("SELECT COUNT(*) FROM supplier_address"));
        }
    }

    private static void selectSupplierRegister(Host ui) throws Exception {
        edt(() -> {
            ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                    .setSelectedComponent(find(ui.workspace, "workspace-supplier-contacts"));
            return null;
        });
    }

    private static JTextField supplierCreationField(Host ui, String key) {
        return (JTextField) find(ui.workspace, "supplier-create-" + key);
    }

    @Test
    void createsOnePeriodicInvoiceAfterAStalePreviewAndReopensTheCatalog(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("periodic");
        String when = "2026-06-02";
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url)) {
                NormalizedApplicationOwnerTest.seedPeriodic(f.anchor);
                var before = f.snapshot();
                try (var ui = new Host(f)) {
                    ready(ui);
                    apply(ui, 71, 11);
                    loaded(ui, 71, 1);
                    edt(() -> {
                        var tabs = (JTabbedPane) find(ui.workspace, "workspace-documents");
                        tabs.setSelectedComponent(find(ui.workspace, "workspace-periodic-invoices"));
                        assertFalse(find(ui.workspace, "periodic-load").isEnabled());
                        return null;
                    });
                    previewPeriodic(ui, when);
                    assertEquals(before, f.snapshot());
                    edt(() -> {
                        assertTrue(periodicStatus(ui).contains("Service"));
                        assertTrue(periodicStatus(ui).contains("125"));
                        assertTrue(periodicStatus(ui).contains("2147483719 / 0"));
                        text(ui.workspace, "periodic-issue-date", "2026-06-03");
                        assertFalse(find(ui.workspace, "periodic-create").isEnabled());
                        assertEquals(0, periodicPending(ui).getItemCount());
                        return null;
                    });
                    previewPeriodic(ui, when);
                    try (var update = f.anchor.createStatement()) {
                        assertEquals(1, update.executeUpdate("""
                                UPDATE periodic_invoice_instance_row SET description='Changed service'
                                WHERE periodic_invoice_id=2147483719
                                """));
                    }
                    f.anchor.commit();
                    edt(() -> { click(ui.workspace, "periodic-create"); return null; });
                    waitFor(() -> edt(() -> periodicStatus(ui).contains("PERIODIC_INSTALLMENT_STALE")));
                    assertFalse(edt(() -> find(ui.workspace, "periodic-create").isEnabled()));
                    assertEquals("1", f.value("SELECT COUNT(*) FROM customer_invoice"));
                    previewPeriodic(ui, when);
                    assertTrue(edt(() -> periodicStatus(ui).contains("Changed service")));
                    edt(() -> { click(ui.workspace, "periodic-create"); return null; });
                    waitFor(() -> edt(() -> periodicStatus(ui).equals("Created unbooked invoice 2")));
                    waitFor(() -> edt(() -> table(ui, "normalized-invoices").getRowCount() == 2));
                    assertFalse(edt(() -> find(ui.workspace, "periodic-create").isEnabled()));
                    apply(ui, 72, 12);
                    loaded(ui, 72, 0);
                    assertEquals(0, edt(() -> periodicPending(ui).getItemCount()));
                    previewPeriodic(ui, when);
                    assertTrue(edt(() -> periodicStatus(ui).contains("2147483720 / 0")));
                }
            }
            assertFalse(java.nio.file.Files.exists(temp.resolve("periodic.lck")));
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(
                    () -> DriverManager.getConnection(existing, "SA", ""), NormalizedApplicationOwnerTest.CLOCK);
                    var db = DriverManager.getConnection(existing, "SA", "")) {
                var date = LocalDate.parse(when);
                assertTrue(owner.select(71, 11).pendingPeriodicInvoices(date).isEmpty());
                assertEquals(1, owner.select(72, 12).pendingPeriodicInvoices(date).size());
                try (var query = db.createStatement(); var rows = query.executeQuery("""
                        SELECT i.added,s.added FROM periodic_invoice_instance i
                        JOIN periodic_invoice_added_state s ON s.periodic_invoice_id=i.periodic_invoice_id
                            AND s.invoice_number=i.invoice_number ORDER BY i.periodic_invoice_id
                        """)) {
                    assertTrue(rows.next());
                    assertTrue(rows.getBoolean(1));
                    assertTrue(rows.getBoolean(2));
                    assertTrue(rows.next());
                    assertFalse(rows.getBoolean(1));
                    assertFalse(rows.getBoolean(2));
                    assertFalse(rows.next());
                }
                try (var query = db.createStatement(); var rows = query.executeQuery("""
                        SELECT i.id FROM customer_invoice i JOIN company c ON c.id=i.company_id
                        WHERE c.legacy_id=71 AND i.number=2
                        """)) {
                    assertTrue(rows.next());
                    var invoice = new NormalizedInvoiceStore(db).findInvoice(71, rows.getLong(1)).orElseThrow().document();
                    assertFalse(rows.next());
                    assertEquals(date, invoice.getLocalDate());
                    assertFalse(invoice.isEntered());
                    assertEquals("Changed service", invoice.getRows().getFirst().getDescription());
                    assertEquals(0, new BigDecimal("125.00").compareTo(invoice.getRows().getFirst().getUnitprice()));
                }
            }
        }
    }

    @Test
    void supplierContactUncertaintyRetiresWorkspaceBeforeEnablingReload() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            seedContactRows(f);
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            loadSupplierContacts(ui);
            var reenabled = new java.util.concurrent.atomic.AtomicBoolean();
            edt(() -> {
                ((JComboBox<?>) find(ui.workspace, "supplier-contact-choice")).setSelectedIndex(1);
                ((JTextArea) find(ui.workspace, "supplier-contact-phone")).setText("Durable");
                button(ui, "reload").addPropertyChangeListener("enabled", event -> {
                    if (Boolean.TRUE.equals(event.getNewValue())) reenabled.set(true);
                });
                f.failure.set("after");
                click(ui.workspace, "supplier-contact-save");
                return null;
            });
            waitFor(() -> edt(() -> !find(ui.workspace, "workspace-documents").isEnabled()));
            assertFalse(edt(() -> button(ui, "reload").isEnabled()));
            assertFalse(edt(() -> find(ui.workspace, "supplier-contact-save").isEnabled()));
            assertFalse(reenabled.get(), "Reload was briefly enabled after uncertain save");
            assertEquals("Durable", f.value("SELECT phone FROM supplier WHERE id=2147483719"));
        }
    }

    private static void seedContactRows(NormalizedApplicationOwnerTest.Fixture f) throws SQLException {
        try (var s = f.anchor.createStatement()) {
            s.executeUpdate("""
                    INSERT INTO supplier(id,legacy_id,company_id,number,name,phone,email)
                    SELECT 2147483648+CAST(legacy_id AS BIGINT),legacy_id,id,'DUP',name,'Old  ',
                           'keep' || CHAR(13) || CHAR(10) || 'exact' FROM company
                    """);
        }
        f.anchor.commit();
    }

    private static void loadSupplierContacts(Host ui) throws Exception {
        selectSupplierRegister(ui);
        edt(() -> {
            click(ui.workspace, "supplier-contact-load");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "supplier-contact-choice").isEnabled()));
    }

    private static boolean supplierContactStatus(Host ui, String key) {
        return ((JTextArea) find(ui.workspace, "supplier-contact-status")).getText().equals(
                se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.suppliercontacts." + key));
    }

    @Test
    void periodicCommitUncertaintyDisablesTheWorkspaceWithoutRetry() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard(); var ui = new Host(f)) {
            NormalizedApplicationOwnerTest.seedPeriodic(f.anchor);
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            edt(() -> {
                ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                        .setSelectedComponent(find(ui.workspace, "workspace-periodic-invoices"));
                return null;
            });
            previewPeriodic(ui, "2026-06-02");
            f.failure.set("after");
            edt(() -> { click(ui.workspace, "periodic-create"); return null; });
            waitFor(() -> edt(() -> ui.workspace.isBlocked()));
            edt(() -> {
                assertFalse(find(ui.workspace, "periodic-create").isEnabled());
                assertFalse(button(ui, "reload").isEnabled());
                return null;
            });
            assertEquals("2", f.value("SELECT COUNT(*) FROM customer_invoice"));
        }
    }

    private static void previewPeriodic(Host ui, String when) throws Exception {
        edt(() -> {
            text(ui.workspace, "periodic-issue-date", when);
            click(ui.workspace, "periodic-load");
            return null;
        });
        waitFor(() -> edt(() -> periodicPending(ui).isEnabled()));
        edt(() -> {
            assertEquals(1, periodicPending(ui).getItemCount());
            assertEquals(-1, periodicPending(ui).getSelectedIndex());
            assertFalse(find(ui.workspace, "periodic-review").isEnabled());
            periodicPending(ui).setSelectedIndex(0);
            click(ui.workspace, "periodic-review");
            return null;
        });
        waitFor(() -> edt(() -> find(ui.workspace, "periodic-create").isEnabled()));
    }

    private static JComboBox<?> periodicPending(Host ui) {
        return (JComboBox<?>) find(ui.workspace, "periodic-pending");
    }

    private static String periodicStatus(Host ui) {
        return ((JTextArea) find(ui.workspace, "periodic-status")).getText();
    }

    @Test
    void createsAndPostsSupplierCreditFromBookedSelectionWithoutLegacyJdbc() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var store = new org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore(f.anchor);
            var invoice = store.findSupplierInvoice(71, f.supplier).orElseThrow().document();
            invoice.getDefaultAccounts().put(se.swedsoft.bookkeeping.data.common.SSDefaultAccount.SupplierDebt, 2440);
            store.updateSupplierInvoice(71, f.supplier, invoice);
            var journals = new org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService(
                    f.anchor, NormalizedApplicationOwnerTest.CLOCK);
            var date = java.time.LocalDate.of(2026, 2, 2);
            journals.post(journals.planInvoices(71, 11, date, date));
            f.anchor.commit();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                edt(() -> {
                    ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(1);
                    var action = (JButton) find(ui.workspace, "supplier-create-credit");
                    assertFalse(action.isEnabled());
                    table(ui, "normalized-supplier-invoices").setRowSelectionInterval(0, 0);
                    assertTrue(action.isEnabled());
                    SwingUtilities.invokeLater(action::doClick);
                    return null;
                });
                waitFor(() -> edt(() -> ownedDialog(ui, "supplier-credit-creation") != null));
                edt(() -> {
                    var dialog = ownedDialog(ui, "supplier-credit-creation");
                    ((JTextField) find(dialog, "supplier-create-credit-date")).setText(date.toString());
                    ((JButton) find(dialog, "supplier-create-credit-preview")).doClick();
                    return null;
                });
                waitFor(() -> edt(() -> ((JButton) find(ownedDialog(ui, "supplier-credit-creation"),
                        "supplier-create-credit-save")).isEnabled()));
                edt(() -> {
                    var dialog = ownedDialog(ui, "supplier-credit-creation");
                    var amount = (JTextField) find(dialog, "supplier-create-credit-amount");
                    assertTrue(((JTextArea) find(dialog, "supplier-create-credit-status")).getText().contains("100"));
                    amount.setText("100");
                    assertFalse(((JButton) find(dialog, "supplier-create-credit-save")).isEnabled());
                    ((JButton) find(dialog, "supplier-create-credit-preview")).doClick();
                    return null;
                });
                waitFor(() -> edt(() -> ((JButton) find(ownedDialog(ui, "supplier-credit-creation"),
                        "supplier-create-credit-save")).isEnabled()));
                edt(() -> {
                    ((JButton) find(ownedDialog(ui, "supplier-credit-creation"), "supplier-create-credit-save")).doClick();
                    return null;
                });
                waitFor(() -> edt(() -> table(ui, "normalized-supplier-credits").getRowCount() == 1));
                edt(() -> {
                    var credit = table(ui, "normalized-supplier-credits").getModel();
                    assertEquals(1, credit.getValueAt(0, 6));
                    assertEquals(false, credit.getValueAt(0, 7));
                    assertFalse(((JButton) find(ui.workspace, "supplier-create-credit")).isEnabled());
                    var action = (JButton) find(ui.workspace, "supplier-credit-journal");
                    SwingUtilities.invokeLater(action::doClick);
                    return null;
                });
                waitFor(() -> edt(() -> ownedDialog(ui, "supplier-journal") != null));
                edt(() -> {
                    ((JButton) find(ownedDialog(ui, "supplier-journal"), "journal-preview")).doClick();
                    return null;
                });
                waitFor(() -> edt(() -> ((JCheckBox) find(ownedDialog(ui, "supplier-journal"), "journal-confirm")).isEnabled()));
                edt(() -> {
                    var dialog = ownedDialog(ui, "supplier-journal");
                    ((JCheckBox) find(dialog, "journal-confirm")).doClick();
                    ((JButton) find(dialog, "journal-post")).doClick();
                    return null;
                });
                waitFor(() -> edt(() -> Boolean.TRUE.equals(table(ui, "normalized-supplier-credits").getModel().getValueAt(0, 7))));
            }
            try (var reopened = new Host(f)) {
                ready(reopened);
                apply(reopened, 71, 11);
                loaded(reopened, 71, 1);
                edt(() -> {
                    assertEquals(Boolean.TRUE, table(reopened, "normalized-supplier-credits").getModel().getValueAt(0, 7));
                    var balance = (java.math.BigDecimal) table(reopened, "normalized-supplier-invoices").getModel().getValueAt(0, 6);
                    assertEquals(0, balance.signum());
                    return null;
                });
                apply(reopened, 72, 12);
                loaded(reopened, 72, 0);
                assertEquals(0, edt(() -> table(reopened, "normalized-supplier-credits").getRowCount()));
            }
        }
    }

    @Test
    void supplierInvoicePaymentAndCreditReconcileAfterDatabaseShutdown(@TempDir Path temp)
            throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("supplier");
        String date = "2026-03-01";
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url)) {
                var supplier = SSSupplier.forPersistence();
                supplier.setNumber("S1");
                supplier.setName("Restart supplier");
                new NormalizedRegisterStore(fixture.anchor).addSupplier(71, supplier);
                seedPriorYear(fixture);
                fixture.anchor.commit();
                try (var ui = new Host(fixture)) {
                    ready(ui);
                    apply(ui, 71, 11);
                    loaded(ui, 71, 1);
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(1);
                        SwingUtilities.invokeLater(() -> button(ui, "invoice-create").doClick());
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) != null));
                    edt(() -> {
                        var dialog = invoiceDialog(ui);
                        for (var field : Map.of("party", "S1", "date", date, "due", date,
                                "description", "Restart expense", "quantity", "1", "price", "100",
                                "account", "4010", "vat", "25").entrySet()) {
                            text(dialog, "invoice-create-" + field.getKey(), field.getValue());
                        }
                        click(dialog, "invoice-create-save");
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) == null));
                    waitFor(() -> edt(() -> table(ui, "normalized-supplier-invoices").getRowCount() == 2));
                    postDocumentJournal(ui, "supplier-invoice-journal", "supplier-journal", date);
                    var invoices = edt(() -> table(ui, "normalized-supplier-invoices"));
                    waitFor(() -> edt(() -> Boolean.TRUE.equals(invoices.getModel().getValueAt(1, 7))));
                    edt(() -> {
                        var tabs = (JTabbedPane) find(ui.workspace, "workspace-documents");
                        tabs.setSelectedComponent(find(ui.workspace, "workspace-payment-journals"));
                        ((JComboBox<?>) find(ui.workspace, "payment-journal-direction")).setSelectedIndex(1);
                        text(ui.workspace, "payment-registration-invoice", invoices.getModel().getValueAt(1, 0).toString());
                        text(ui.workspace, "payment-registration-amount", "25.00");
                        text(ui.workspace, "payment-registration-date", date);
                        text(ui.workspace, "payment-registration-text", "Partial payment");
                        click(ui.workspace, "payment-registration-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ui.workspace, "payment-registration-save").isEnabled()));
                    edt(() -> { click(ui.workspace, "payment-registration-save"); return null; });
                    waitFor(() -> edt(() -> paymentStatus(ui).equals("Registered payment 1")));
                    edt(() -> {
                        text(ui.workspace, "payment-journal-from", date);
                        text(ui.workspace, "payment-journal-to", date);
                        click(ui.workspace, "payment-journal-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ui.workspace, "payment-journal-post").isEnabled()));
                    edt(() -> { click(ui.workspace, "payment-journal-post"); return null; });
                    waitFor(() -> edt(() -> paymentStatus(ui).equals("Posted voucher 2")));
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(1);
                        int row = invoices.convertRowIndexToView(1);
                        invoices.setRowSelectionInterval(row, row);
                        openDialog(ui, "supplier-create-credit");
                        return null;
                    });
                    waitFor(() -> edt(() -> ownedDialog(ui, "supplier-credit-creation") != null));
                    edt(() -> {
                        var dialog = ownedDialog(ui, "supplier-credit-creation");
                        text(dialog, "supplier-create-credit-date", date);
                        click(dialog, "supplier-create-credit-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ownedDialog(ui, "supplier-credit-creation"),
                            "supplier-create-credit-save").isEnabled()));
                    edt(() -> {
                        click(ownedDialog(ui, "supplier-credit-creation"), "supplier-create-credit-save");
                        return null;
                    });
                    waitFor(() -> edt(() -> table(ui, "normalized-supplier-credits").getRowCount() == 1));
                    postDocumentJournal(ui, "supplier-credit-journal", "supplier-journal", date);
                    waitFor(() -> edt(() -> Boolean.TRUE.equals(table(ui, "normalized-supplier-credits")
                            .getModel().getValueAt(0, 7))));
                }
            } // Fixture issues explicit SQL SHUTDOWN after the original workspace has closed.
            assertFalse(java.nio.file.Files.exists(temp.resolve("supplier.lck")));
            String existing = url + ";ifexists=true;shutdown=true";
            try (var ui = new Host(new NormalizedApplicationOwner(() -> {
                assertFalse(SwingUtilities.isEventDispatchThread());
                return DriverManager.getConnection(existing, "SA", "");
            }, clock))) {
                ready(ui);
                apply(ui, 71, 11);
                waitFor(() -> edt(() -> table(ui, "normalized-supplier-invoices") != null && table(ui, "normalized-supplier-invoices").getRowCount() == 2));
                edt(() -> {
                    var invoices = table(ui, "normalized-supplier-invoices").getModel();
                    var credits = table(ui, "normalized-supplier-credits").getModel();
                    assertEquals(2, invoices.getValueAt(1, 1));
                    assertEquals(Boolean.TRUE, invoices.getValueAt(1, 7));
                    assertEquals(0, ((BigDecimal) invoices.getValueAt(1, 6)).signum());
                    assertEquals(1, credits.getRowCount());
                    assertEquals(2, credits.getValueAt(0, 6));
                    assertEquals(Boolean.TRUE, credits.getValueAt(0, 7));
                    return null;
                });
                apply(ui, 72, 12);
                loaded(ui, 72, 0);
                assertEquals(0, edt(() -> table(ui, "normalized-supplier-credits").getRowCount()));
            }
            try (var db = DriverManager.getConnection(existing, "SA", "")) {
                var store = new NormalizedAccountingStore(db, clock);
                var counters = new NormalizedRegisterStore(db);
                for (var company : store.getCompanies()) {
                    boolean selected = company.getId() == 71;
                    store.setCurrentCompany(company);
                    var years = store.getYears();
                    var postingYear = years.stream().filter(y -> y.getId() == (selected ? 11 : 12))
                            .findFirst().orElseThrow();
                    var vouchers = store.getVouchers(postingYear);
                    if (selected) assertPriorYearUnchanged(store, years);
                    var payments = new NormalizedOutpaymentStore(db).getOutpayments(company.getId());
                    for (String counter : List.of("supplierinvoicejournal", "outpaymentjournal", "suppliercreditinvoicejournal")) {
                        assertEquals(selected ? 1 : 0, counters.autoIncrementValue(company.getId(), counter), counter);
                    }
                    if (!selected) {
                        assertTrue(vouchers.isEmpty());
                        assertTrue(payments.isEmpty());
                        continue;
                    }
                    assertEquals(1, payments.size());
                    var payment = payments.getFirst();
                    assertTrue(payment.isEntered());
                    assertEquals(1, payment.getNumber());
                    assertEquals(1, payment.getRows().size());
                    assertEquals(2, payment.getRows().getFirst().getInvoiceNr());
                    assertEquals(3, vouchers.size());
                    assertEquals(Map.of(4010, "100", 2641, "25", 2440, "-125"), movements(vouchers, 1));
                    assertEquals(Map.of(2440, "25", 1930, "-25"), movements(vouchers, 2));
                    assertEquals(Map.of(4010, "-80", 2641, "-20", 2440, "100"), movements(vouchers, 3));
                }
            }
        }
    }

    @Test
    void customerInvoicePaymentAndCreditReconcileAfterDatabaseShutdown(@TempDir Path temp)
            throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("customer");
        String date = "2026-03-01";
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url)) {
                var customer = SSCustomer.forPersistence();
                customer.setNumber("S1");
                customer.setName("Restart customer");
                new NormalizedRegisterStore(fixture.anchor).addCustomer(71, customer);
                seedPriorYear(fixture);
                fixture.anchor.commit();
                try (var ui = new Host(fixture)) {
                    ready(ui);
                    apply(ui, 71, 11);
                    loaded(ui, 71, 1);
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(0);
                        SwingUtilities.invokeLater(() -> button(ui, "invoice-create").doClick());
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) != null));
                    edt(() -> {
                        var dialog = invoiceDialog(ui);
                        for (var field : Map.of("party", "S1", "date", date, "due", date,
                                "description", "Restart expense", "quantity", "1", "price", "100",
                                "account", "3010").entrySet()) {
                            text(dialog, "invoice-create-" + field.getKey(), field.getValue());
                        }
                        ((JComboBox<?>) find(dialog, "invoice-create-tax")).setSelectedItem(SSTaxCode.TAXRATE_1);
                        click(dialog, "invoice-create-save");
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) == null));
                    waitFor(() -> edt(() -> table(ui, "normalized-invoices").getRowCount() == 2));
                    postDocumentJournal(ui, "invoice-journal", "customer-journal", date);
                    var invoices = edt(() -> table(ui, "normalized-invoices"));
                    waitFor(() -> edt(() -> Boolean.TRUE.equals(invoices.getModel().getValueAt(1, 7))));
                    edt(() -> {
                        var tabs = (JTabbedPane) find(ui.workspace, "workspace-documents");
                        tabs.setSelectedComponent(find(ui.workspace, "workspace-payment-journals"));
                        ((JComboBox<?>) find(ui.workspace, "payment-journal-direction")).setSelectedIndex(0);
                        text(ui.workspace, "payment-registration-invoice", invoices.getModel().getValueAt(1, 0).toString());
                        text(ui.workspace, "payment-registration-amount", "25.00");
                        text(ui.workspace, "payment-registration-date", date);
                        text(ui.workspace, "payment-registration-text", "Partial payment");
                        click(ui.workspace, "payment-registration-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ui.workspace, "payment-registration-save").isEnabled()));
                    edt(() -> { click(ui.workspace, "payment-registration-save"); return null; });
                    waitFor(() -> edt(() -> paymentStatus(ui).equals("Registered payment 1")));
                    edt(() -> {
                        text(ui.workspace, "payment-journal-from", date);
                        text(ui.workspace, "payment-journal-to", date);
                        click(ui.workspace, "payment-journal-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ui.workspace, "payment-journal-post").isEnabled()));
                    edt(() -> { click(ui.workspace, "payment-journal-post"); return null; });
                    waitFor(() -> edt(() -> paymentStatus(ui).equals("Posted voucher 2")));
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(0);
                        openDialog(ui, "document-credit");
                        return null;
                    });
                    waitFor(() -> edt(() -> ownedDialog(ui, "customer-credit-source") != null));
                    waitFor(() -> edt(() -> ((JComboBox<?>) find(ownedDialog(ui, "customer-credit-source"),
                            "credit-source")).getItemCount() == 1));
                    edt(() -> {
                        var selector = ownedDialog(ui, "customer-credit-source");
                        ((JComboBox<?>) find(selector, "credit-source")).setSelectedIndex(0);
                        SwingUtilities.invokeLater(() -> click(selector, "credit-source-choose"));
                        return null;
                    });
                    waitFor(() -> edt(() -> ownedDialog(ui, "normalized-credit-request") != null));
                    edt(() -> {
                        var dialog = ownedDialog(ui, "normalized-credit-request");
                        text(dialog, "credit-date", date);
                        click(dialog, "credit-preview");
                        return null;
                    });
                    waitFor(() -> edt(() -> find(ownedDialog(ui, "normalized-credit-request"), "credit-create").isEnabled()));
                    edt(() -> { click(ownedDialog(ui, "normalized-credit-request"), "credit-create"); return null; });
                    waitFor(() -> edt(() -> table(ui, "normalized-credits").getRowCount() == 1));
                    postDocumentJournal(ui, "credit-journal", "customer-journal", date);
                    waitFor(() -> edt(() -> Boolean.TRUE.equals(table(ui, "normalized-credits")
                            .getModel().getValueAt(0, 7))));
                }
            } // Fixture issues explicit SQL SHUTDOWN after the original workspace has closed.
            assertFalse(java.nio.file.Files.exists(temp.resolve("customer.lck")));
            String existing = url + ";ifexists=true;shutdown=true";
            try (var ui = new Host(new NormalizedApplicationOwner(() -> {
                assertFalse(SwingUtilities.isEventDispatchThread());
                return DriverManager.getConnection(existing, "SA", "");
            }, clock))) {
                ready(ui);
                apply(ui, 71, 11);
                waitFor(() -> edt(() -> table(ui, "normalized-invoices") != null && table(ui, "normalized-invoices").getRowCount() == 2));
                edt(() -> {
                    var invoices = table(ui, "normalized-invoices").getModel();
                    var credits = table(ui, "normalized-credits").getModel();
                    assertEquals(2, invoices.getValueAt(1, 1));
                    assertEquals(Boolean.TRUE, invoices.getValueAt(1, 7));
                    assertEquals(0, ((BigDecimal) invoices.getValueAt(1, 6)).signum());
                    assertEquals(1, credits.getRowCount());
                    assertEquals(2, credits.getValueAt(0, 6));
                    assertEquals(Boolean.TRUE, credits.getValueAt(0, 7));
                    return null;
                });
                apply(ui, 72, 12);
                loaded(ui, 72, 0);
                assertEquals(0, edt(() -> table(ui, "normalized-credits").getRowCount()));
            }
            try (var db = DriverManager.getConnection(existing, "SA", "")) {
                var store = new NormalizedAccountingStore(db, clock);
                var counters = new NormalizedRegisterStore(db);
                for (var company : store.getCompanies()) {
                    boolean selected = company.getId() == 71;
                    store.setCurrentCompany(company);
                    var years = store.getYears();
                    var postingYear = years.stream().filter(y -> y.getId() == (selected ? 11 : 12))
                            .findFirst().orElseThrow();
                    var vouchers = store.getVouchers(postingYear);
                    if (selected) assertPriorYearUnchanged(store, years);
                    var payments = new NormalizedInpaymentStore(db).getInpayments(company.getId());
                    for (String counter : List.of("invoicejournal", "inpaymentjournal", "creditinvoicejournal")) {
                        assertEquals(selected ? 1 : 0, counters.autoIncrementValue(company.getId(), counter), counter);
                    }
                    if (!selected) {
                        assertTrue(vouchers.isEmpty());
                        assertTrue(payments.isEmpty());
                        continue;
                    }
                    assertEquals(1, payments.size());
                    var payment = payments.getFirst();
                    assertTrue(payment.isEntered());
                    assertEquals(1, payment.getNumber());
                    assertEquals(1, payment.getRows().size());
                    assertEquals(2, payment.getRows().getFirst().getInvoiceNr());
                    assertEquals(3, vouchers.size());
                    assertEquals(Map.of(3010, "-100", 2611, "-25", 1510, "125"), movements(vouchers, 1));
                    assertEquals(Map.of(1510, "-25", 1930, "25"), movements(vouchers, 2));
                    var creditMovements = movements(vouchers, 3);
                    assertEquals("0", creditMovements.remove(null), "Zero-value rounding row without an account");
                    assertEquals(Map.of(3010, "80", 2611, "20", 1510, "-100"), creditMovements);
                }
            }
        }
    }


    private static void seedPriorYear(NormalizedApplicationOwnerTest.Fixture fixture) throws Exception {
        var year = new SSNewAccountingYear();
        year.setId(13);
        year.setLocalFrom(LocalDate.of(2025, 1, 1));
        year.setLocalTo(LocalDate.of(2025, 12, 31));
        var plan = new SSAccountPlan();
        plan.setAccounts(new java.util.ArrayList<>(List.of(new SSAccount(1930), new SSAccount(3010))));
        year.setAccountPlan(plan);
        var writer = new NormalizedAccountingWriter(NormalizedApplicationOwnerTest.CLOCK);
        writer.addAccountingYear(fixture.anchor, 71, year);
        var voucher = new SSVoucher(1, year.getLocalTo());
        voucher.setDescription("Prior year sentinel");
        voucher.getRows().add(new SSVoucherRow(new SSAccount(1930), new BigDecimal("9"), null));
        voucher.getRows().add(new SSVoucherRow(new SSAccount(3010), null, new BigDecimal("9")));
        writer.addVoucher(fixture.anchor, 13, voucher);
    }

    private static void assertPriorYearUnchanged(NormalizedAccountingStore store,
            List<SSNewAccountingYear> years) throws SQLException {
        assertEquals(2, years.size());
        var prior = years.stream().filter(y -> y.getId() == 13).findFirst().orElseThrow();
        var vouchers = store.getVouchers(prior);
        assertEquals(1, vouchers.size());
        assertEquals("Prior year sentinel", vouchers.getFirst().getDescription());
        assertEquals(LocalDate.of(2025, 12, 31), vouchers.getFirst().getLocalDate());
        assertEquals(Map.of(1930, "9", 3010, "-9"), movements(vouchers, 1));
    }

    private static Map<Integer, String> movements(List<SSVoucher> vouchers, int number) {
        var voucher = vouchers.stream().filter(v -> v.getNumber() == number).findFirst().orElseThrow();
        return voucher.getRows().stream().collect(java.util.stream.Collectors.toMap(
                row -> row.getAccountNr(), row -> row.getValue().stripTrailingZeros().toPlainString()));
    }

    private static void postDocumentJournal(Host ui, String action, String dialogName, String date) throws Exception {
        edt(() -> { openDialog(ui, action); return null; });
        waitFor(() -> edt(() -> ownedDialog(ui, dialogName) != null));
        edt(() -> {
            var dialog = ownedDialog(ui, dialogName);
            text(dialog, "journal-from", date);
            text(dialog, "journal-to", date);
            click(dialog, "journal-preview");
            return null;
        });
        waitFor(() -> edt(() -> find(ownedDialog(ui, dialogName), "journal-confirm").isEnabled()));
        edt(() -> {
            var dialog = ownedDialog(ui, dialogName);
            click(dialog, "journal-confirm");
            click(dialog, "journal-post");
            return null;
        });
        waitFor(() -> edt(() -> ownedDialog(ui, dialogName) == null));
    }

    private static void openDialog(Host ui, String name) {
        var action = (AbstractButton) find(ui.workspace, name);
        assertTrue(action.isEnabled(), name);
        SwingUtilities.invokeLater(action::doClick);
    }

    private static void click(Container root, String name) {
        var action = (AbstractButton) find(root, name);
        assertTrue(action.isEnabled(), name);
        action.doClick();
    }

    private static void text(Container root, String name, String value) {
        ((JTextField) find(root, name)).setText(value);
    }

    private static String paymentStatus(Host ui) {
        return ((JTextArea) find(ui.workspace, "payment-journal-status")).getText();
    }

    private static JDialog ownedDialog(Host ui, String name) {
        for (var window : ui.frame.getOwnedWindows()) {
            if (window instanceof JDialog dialog && dialog.isShowing() && name.equals(dialog.getName())) return dialog;
        }
        return null;
    }

    @Test
    void createsCustomerAndSupplierInvoicesInSelectedWorkspaceAndReloadsBothRegisters() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var register = new org.fribok.bookkeeping.dataformat.NormalizedRegisterStore(f.anchor);
            var customer = se.swedsoft.bookkeeping.data.SSCustomer.forPersistence();
            customer.setNumber("C1");
            customer.setName("New customer");
            register.addCustomer(71, customer);
            var supplier = se.swedsoft.bookkeeping.data.SSSupplier.forPersistence();
            supplier.setNumber("S1");
            supplier.setName("New supplier");
            register.addSupplier(71, supplier);
            f.anchor.commit();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                for (int index = 0; index < 2; index++) {
                    boolean outgoing = index == 1;
                    int tab = index;
                    edt(() -> {
                        ((JTabbedPane) find(ui.workspace, "workspace-documents")).setSelectedIndex(tab);
                        assertTrue(button(ui, "invoice-create").isEnabled());
                        SwingUtilities.invokeLater(() -> button(ui, "invoice-create").doClick());
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) != null));
                    edt(() -> {
                        var dialog = invoiceDialog(ui);
                        for (var field : java.util.Map.of("party", outgoing ? "S1" : "C1",
                                "date", "2026-03-01", "due", "2026-03-31", "description", "Manual row",
                                "quantity", "1", "price", "100", "account", outgoing ? "4010" : "3010").entrySet()) {
                            ((JTextField) find(dialog, "invoice-create-" + field.getKey())).setText(field.getValue());
                        }
                        if (!outgoing) {
                            ((JComboBox<?>) find(dialog, "invoice-create-tax")).setSelectedItem(
                                    se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_0);
                        }
                        ((JButton) find(dialog, "invoice-create-save")).doClick();
                        return null;
                    });
                    waitFor(() -> edt(() -> invoiceDialog(ui) == null));
                }
                loaded(ui, 71, 2);
            }
            try (var reopened = new Host(f)) {
                ready(reopened);
                apply(reopened, 71, 11);
                loaded(reopened, 71, 2);
                edt(() -> {
                    for (String name : List.of("normalized-invoices", "normalized-supplier-invoices")) {
                        var model = table(reopened, name).getModel();
                        int row = java.util.stream.IntStream.range(0, model.getRowCount())
                                .filter(i -> Integer.valueOf(2).equals(model.getValueAt(i, 1))).findFirst().orElseThrow();
                        assertEquals(name.contains("supplier") ? "New supplier" : "New customer", model.getValueAt(row, 3));
                        assertEquals(0, new java.math.BigDecimal("100").compareTo((java.math.BigDecimal) model.getValueAt(row, 5)));
                        assertEquals(false, model.getValueAt(row, 7));
                    }
                    return null;
                });
                apply(reopened, 72, 12);
                loaded(reopened, 72, 0);
            }
        }
    }

    private static JDialog invoiceDialog(Host ui) {
        for (var window : ui.frame.getOwnedWindows()) {
            if (window instanceof JDialog dialog && dialog.isShowing()
                    && "normalized-invoice-creation".equals(dialog.getName())) return dialog;
        }
        return null;
    }

    @Test
    void switchingCompanyReplacesBothViewsAndRetiresOldLeasesWithoutGlobalSelectionWrites()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            var old = edt(() -> ui.workspace.selection().orElseThrow());
            var adapter = old.suppliers().metadata(Kind.INVOICE, f.supplier);
            var source = adapter.load();
            var before = f.snapshot();
            apply(ui, 72, 12);
            loaded(ui, 72, 0);
            assertFalse(old.isActive());
            int opens = f.opens.get();
            assertThrows(SQLException.class, () -> adapter.save(source, "Wrong context", null));
            assertEquals(opens, f.opens.get());
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void invalidConcurrentYearChoiceRetainsOldViewsAndReloadClearsDraftsNotCurrentContext()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            var old = edt(() -> ui.workspace.selection().orElseThrow());
            edt(
                    () -> {
                        select(combo(ui, "company"), 72);
                        select(combo(ui, "year"), 12);
                        return null;
                    });
            try (var s = f.anchor.createStatement()) {
                s.executeUpdate("UPDATE accounting_year SET legacy_id=13 WHERE legacy_id=12");
            }
            f.anchor.commit();
            var before = f.snapshot();
            edt(
                    () -> {
                        button(ui, "apply").doClick();
                        return null;
                    });
            ready(ui);
            assertSame(old, edt(() -> ui.workspace.selection().orElseThrow()));
            assertTrue(old.isActive());
            assertEquals(1, edt(() -> table(ui, "normalized-invoices").getRowCount()));
            assertEquals(1, edt(() -> table(ui, "normalized-supplier-invoices").getRowCount()));
            edt(
                    () -> {
                        button(ui, "reload").doClick();
                        return null;
                    });
            ready(ui);
            edt(
                    () -> {
                        assertEquals(0, combo(ui, "company").getSelectedIndex());
                        assertFalse(button(ui, "apply").isEnabled());
                        return null;
                    });
            assertSame(old, edt(() -> ui.workspace.selection().orElseThrow()));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void unknownCommitFromEitherFamilyPoisonsBothViewsMenusAndSelectionWithoutNewConnections()
            throws Exception {
        for (boolean supplier : List.of(false, true))
            for (boolean durable : List.of(false, true))
                try (var f = new NormalizedApplicationOwnerTest.Fixture();
                        var ui = new Host(f)) {
                    ready(ui);
                    apply(ui, 71, 11);
                    loaded(ui, 71, 1);
                    var lease = edt(() -> ui.workspace.selection().orElseThrow());
                    var supplierAdapter = lease.suppliers().metadata(Kind.INVOICE, f.supplier);
                    var supplierSource = supplierAdapter.load();
                    var customerAdapter =
                            lease.customers()
                                    .metadata(
                                            CustomerDocumentMetadataAdapter.Kind.INVOICE,
                                            f.customer);
                    var customerSource = customerAdapter.load();
                    f.failure.set(durable ? "after" : "before");
                    if (supplier)
                        assertThrows(
                                SQLException.class,
                                () -> supplierAdapter.save(supplierSource, "Unknown", null));
                    else
                        assertThrows(
                                SQLException.class,
                                () ->
                                        customerAdapter.save(
                                                customerSource,
                                                new Metadata(true, "unknown", 2, true)));
                    int opens = f.opens.get();
                    waitFor(
                            () ->
                                    edt(
                                            () ->
                                                    ui.workspace.isBlocked()
                                                            && !button(ui, "reload").isEnabled()));
                    edt(
                            () -> {
                                assertFalse(button(ui, "apply").isEnabled());
                                assertFalse(combo(ui, "company").isEnabled());
                                assertFalse(combo(ui, "year").isEnabled());
                                assertFalse(
                                        ((JTabbedPane) find(ui.workspace, "workspace-documents"))
                                                .isEnabled());
                                assertTrue(CustomerCreditMenuBinding.openIfInstalled(ui.frame));
                                assertTrue(
                                        SupplierDocumentMenuBinding.openIfInstalled(
                                                ui.frame, SupplierJournalAdapter.Kind.INVOICE));
                                ui.workspace.reload();
                                return null;
                            });
                    assertFalse(lease.isActive());
                    assertEquals(opens, f.opens.get());
                    if (supplier)
                        assertEquals(
                                durable ? "Unknown" : "Stored supplier",
                                f.value(
                                        "SELECT supplier_name FROM supplier_invoice WHERE id="
                                                + f.supplier));
                    else
                        assertEquals(
                                durable ? "unknown" : null,
                                f.value(
                                        "SELECT ocr_number FROM customer_invoice WHERE id="
                                                + f.customer));
                }
    }

    @Test
    void closeRetainsConsumedMenuMarkersIsolatesUnboundOwnerAndDoesNotDisposeFrameOrDatabase()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            int opens = f.opens.get();
            edt(
                    () -> {
                        var other = new JFrame("Unbound");
                        try {
                            assertFalse(CustomerCreditMenuBinding.openIfInstalled(other));
                            assertFalse(
                                    SupplierDocumentMenuBinding.openIfInstalled(
                                            other, SupplierJournalAdapter.Kind.INVOICE));
                            ui.workspace.close();
                            assertTrue(ui.frame.isDisplayable());
                            assertTrue(ui.workspace.selection().isEmpty());
                            assertTrue(CustomerCreditMenuBinding.openIfInstalled(ui.frame));
                            assertTrue(
                                    SupplierDocumentMenuBinding.openIfInstalled(
                                            ui.frame, SupplierJournalAdapter.Kind.INVOICE));
                        } finally {
                            other.dispose();
                        }
                        return null;
                    });
            assertEquals(opens, f.opens.get());
            assertEquals("2", f.value("SELECT COUNT(*) FROM company"));
        }
    }

    @Test
    void disposingWindowDuringInitialLoadCannotInstallLateContextOrLeakConnections()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var application =
                    new NormalizedApplicationOwner(
                            () -> {
                                entered.countDown();
                                try {
                                    if (!release.await(5, TimeUnit.SECONDS))
                                        throw new SQLException("Timed out");
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                    throw new SQLException(e);
                                }
                                return f.open();
                            },
                            NormalizedApplicationOwnerTest.CLOCK);
            try (var ui = new Host(application)) {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                edt(
                        () -> {
                            ui.frame.dispose();
                            return null;
                        });
                waitFor(() -> edt(() -> !button(ui, "reload").isEnabled()));
                release.countDown();
                waitFor(() -> f.opens.get() > 0 && f.opens.get() == f.closes.get());
                assertTrue(edt(() -> ui.workspace.selection().isEmpty()));
                assertEquals("2", f.value("SELECT COUNT(*) FROM company"));
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void acceptedOldWriteFinishesBeforeReplacementWithoutRetargetingToNewCompany()
            throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            var old = edt(() -> ui.workspace.selection().orElseThrow());
            var adapter = old.suppliers().metadata(Kind.INVOICE, f.supplier);
            var source = adapter.load();
            f.entered = new CountDownLatch(1);
            f.release = new CountDownLatch(1);
            var executor = Executors.newSingleThreadExecutor();
            try {
                var save = executor.submit(() -> adapter.save(source, "Accepted original", null));
                assertTrue(f.entered.await(5, TimeUnit.SECONDS));
                apply(ui, 72, 12);
                assertSame(old, edt(() -> ui.workspace.selection().orElseThrow()));
                assertFalse(edt(() -> button(ui, "apply").isEnabled()));
                f.release.countDown();
                assertEquals(71, save.get(5, TimeUnit.SECONDS).companyId());
                loaded(ui, 72, 0);
                assertFalse(old.isActive());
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
    void legacyFormatIsRefusedWithoutInitializationOrAutomaticSelection() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            DataFormatManager.recordVersion(f.anchor, 2);
            f.anchor.commit();
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                assertTrue(edt(() -> ui.workspace.selection().isEmpty()));
                assertFalse(edt(() -> button(ui, "apply").isEnabled()));
                assertEquals(before, f.snapshot());
            }
        }
    }

    @Test
    void pendingSelectionFailureCannotOverwriteTheStrongerUnknownCommitWarning() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            var old = edt(() -> ui.workspace.selection().orElseThrow());
            var adapter = old.suppliers().metadata(Kind.INVOICE, f.supplier);
            var source = adapter.load();
            f.entered = new CountDownLatch(1);
            f.release = new CountDownLatch(1);
            f.failure.set("before");
            var executor = Executors.newSingleThreadExecutor();
            try {
                var save = executor.submit(() -> adapter.save(source, "Unknown", null));
                assertTrue(f.entered.await(5, TimeUnit.SECONDS));
                apply(ui, 72, 12);
                f.release.countDown();
                assertInstanceOf(
                        SQLException.class,
                        assertThrows(ExecutionException.class, () -> save.get(5, TimeUnit.SECONDS))
                                .getCause());
                String warning =
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                .getString("normalized.workspace.uncertain");
                waitFor(
                        () ->
                                edt(
                                        () ->
                                                warning.equals(
                                                                ((JTextArea)
                                                                                find(
                                                                                        ui.workspace,
                                                                                        "workspace-status"))
                                                                        .getText())
                                                        && !button(ui, "reload").isEnabled()
                                                        && !ui.workspace.isBusy()));
                assertSame(old, edt(() -> ui.workspace.selection().orElseThrow()));
                assertFalse(old.isActive());
                assertEquals(
                        "Stored supplier",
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
    void emptyCompanyIsNotReadyUntilBothBackgroundDocumentReadsFinish() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            var armed = new java.util.concurrent.atomic.AtomicBoolean();
            var reads = new java.util.concurrent.atomic.AtomicInteger();
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var application =
                    new NormalizedApplicationOwner(
                            () -> {
                                assertFalse(SwingUtilities.isEventDispatchThread());
                                // First connection validates selection; the next is a background
                                // document load.
                                if (armed.get() && reads.incrementAndGet() == 2) {
                                    entered.countDown();
                                    try {
                                        if (!release.await(10, TimeUnit.SECONDS))
                                            throw new SQLException("Timed out");
                                    } catch (InterruptedException error) {
                                        Thread.currentThread().interrupt();
                                        throw new SQLException(error);
                                    }
                                }
                                return f.open();
                            },
                            NormalizedApplicationOwnerTest.CLOCK);
            try (var ui = new Host(application)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                armed.set(true);
                apply(ui, 72, 12);
                assertTrue(entered.await(10, TimeUnit.SECONDS));
                assertFalse(edt(() -> isLoaded(ui, 72, 0)));
                release.countDown();
                loaded(ui, 72, 0);
                assertEquals(3, reads.get());
                assertEquals(f.opens.get(), f.closes.get());
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void creditCopyGuiCanCancelThenCreatesReviewedStockNeutralDraft() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            NormalizedCreditCopyTest.seed(f, "20");
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                waitFor(() -> edt(() -> table(ui, "normalized-credits").getRowCount() == 1));
                edt(() -> { table(ui, "normalized-credits").setRowSelectionInterval(0, 0); return null; });
                assertTrue(edt(() -> ((JButton) find(ui.workspace, "credit-copy")).isEnabled()));
                var canceled = new java.util.concurrent.atomic.AtomicBoolean();
                var cancelTimer = creditCopyResponse(ui, JOptionPane.CANCEL_OPTION, canceled);
                try { waitFor(canceled::get); }
                finally { edt(() -> { cancelTimer.stop(); return null; }); }
                waitFor(() -> edt(() -> ((JButton) find(ui.workspace, "credit-copy")).isEnabled()));
                assertEquals(before, f.snapshot());
                var accepted = new java.util.concurrent.atomic.AtomicBoolean();
                var acceptTimer = creditCopyResponse(ui, JOptionPane.OK_OPTION, accepted);
                try {
                    waitFor(() -> accepted.get() && edt(() -> table(ui, "normalized-credits").getRowCount() == 2));
                } finally { edt(() -> { acceptTimer.stop(); return null; }); }
                assertEquals("1", f.value("SELECT COUNT(*) FROM customer_credit_invoice WHERE number=2 "
                        + "AND crediting_invoice_number=1 AND NOT entered AND NOT stock_influencing"));
            }
        }
    }

    private static Timer creditCopyResponse(Host ui, int response, java.util.concurrent.atomic.AtomicBoolean answered) {
        return edt(() -> {
            var timer = new Timer(30, event -> {
                for (var window : java.awt.Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()) {
                        for (var child : dialog.getContentPane().getComponents()) {
                            if (child instanceof JOptionPane pane) {
                                if (pane.getWantsInput() && java.util.Objects.equals(pane.getMessage(),
                                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("customer.documents.creditcopydate"))) {
                                    pane.setInputValue("2026-03-01");
                                    pane.setValue(JOptionPane.OK_OPTION);
                                } else if (dialog.getTitle().equals(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                        .getString("customer.documents.creditcopy"))) {
                                    pane.setValue(response);
                                    answered.set(true);
                                }
                            }
                        }
                    }
                }
            });
            timer.start();
            ((JButton) find(ui.workspace, "credit-copy")).doClick();
            return timer;
        });
    }

    @Test
    void accountDeletionRequiresConfirmationAndClearsReview() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            try (var setup = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var active = setup.select(71, 11);
                active.saveAccount(active.accountDefinitions(), null, 3999, "Temporary");
            }
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                edt(() -> { ((JButton) find(ui.workspace, "accounts-load")).doClick(); return null; });
                waitFor(() -> edt(() -> {
                    var box = (JComboBox<?>) find(ui.workspace, "accounts-choice");
                    for (int i = 0; i < box.getItemCount(); i++) {
                        if (box.getItemAt(i).toString().startsWith("3999 ")) { box.setSelectedIndex(i); return true; }
                    }
                    return false;
                }));
                var timer = edt(() -> {
                    var t = new Timer(30, event -> {
                        for (var window : java.awt.Window.getWindows()) {
                            if (window instanceof JDialog dialog && dialog.isShowing()
                                    && dialog.getTitle().equals(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                            .getString("normalized.accounts.delete"))) {
                                for (var child : dialog.getContentPane().getComponents()) {
                                    if (child instanceof JOptionPane pane) pane.setValue(JOptionPane.OK_OPTION);
                                }
                            }
                        }
                    });
                    t.start();
                    ((JButton) find(ui.workspace, "accounts-delete")).doClick();
                    return t;
                });
                try {
                    waitFor(() -> edt(() -> ((JLabel) find(ui.workspace, "accounts-status")).getText().equals(
                            se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.accounts.deleted"))));
                } finally { edt(() -> { timer.stop(); return null; }); }
                assertFalse(edt(() -> ((JButton) find(ui.workspace, "accounts-delete")).isEnabled()));
                var after = f.snapshot();
                assertEquals(before.get("VOUCHER"), after.get("VOUCHER"));
                assertEquals(before.get("VOUCHER_ROW"), after.get("VOUCHER_ROW"));
                assertEquals(before.get("ACCOUNT").size() - 1, after.get("ACCOUNT").size());
            }
        }
    }

    @Test
    void yearDateExpansionRequiresReviewAndClearsOldSelection() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture(); var ui = new Host(f)) {
            ready(ui);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            var previous = edt(() -> ui.workspace.selection().orElseThrow());
            var before = f.snapshot();
            var timer = edt(() -> {
                var t = new Timer(30, event -> {
                    for (var window : java.awt.Window.getWindows()) {
                        if (window instanceof JDialog dialog && dialog.isShowing()
                                && dialog.getTitle().equals(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                        .getString("normalized.workspace.yeardates"))) {
                            for (var child : dialog.getContentPane().getComponents()) {
                                if (child instanceof JOptionPane pane) {
                                    var first = find(pane, "year-dates-from");
                                    var last = find(pane, "year-dates-to");
                                    if (first instanceof JTextField field && last instanceof JTextField end) {
                                        field.setText("2025-12-01");
                                        end.setText("2027-01-31");
                                    }
                                    pane.setValue(JOptionPane.OK_OPTION);
                                }
                            }
                        }
                    }
                });
                t.start();
                button(ui, "year-dates").doClick();
                return t;
            });
            try {
                waitFor(() -> edt(() -> !ui.workspace.isBusy() && ui.workspace.selection().isEmpty()
                        && combo(ui, "year").getItemCount() > 1
                        && combo(ui, "year").getItemAt(1).toString().contains("2025-12-01 - 2027-01-31")));
            } finally { edt(() -> { timer.stop(); return null; }); }
            assertFalse(previous.isActive());
            var after = f.snapshot();
            assertNotEquals(before.get("ACCOUNTING_YEAR"), after.get("ACCOUNTING_YEAR"));
            after.put("ACCOUNTING_YEAR", before.get("ACCOUNTING_YEAR"));
            assertEquals(before, after);
            apply(ui, 71, 11);
            loaded(ui, 71, 1);
            assertEquals(java.time.LocalDate.of(2025, 12, 1), edt(() -> ui.workspace.selection().orElseThrow().year().from()));
        }
    }

    @Test
    void emptyYearDeletionCanBeCancelledAndRequiresFreshSelectionAfterConfirmation() throws Exception {
        try (var f = new NormalizedApplicationYearCreationTest.Fixture(); var ui = new Host(f.owner())) {
            ready(ui);
            apply(ui, 71, 11);
            waitFor(() -> edt(() -> ui.workspace.selection().isPresent() && button(ui, "year-delete").isEnabled()));
            var old = edt(() -> ui.workspace.selection().orElseThrow());
            var before = f.snapshot();
            var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
            var cancel = yearDeletionResponse(ui, JOptionPane.CANCEL_OPTION, cancelled);
            try { waitFor(cancelled::get); }
            finally { edt(() -> { cancel.stop(); return null; }); }
            waitFor(() -> edt(() -> button(ui, "year-delete").isEnabled()));
            assertEquals(before, f.snapshot());
            assertTrue(old.isActive());
            var accepted = new java.util.concurrent.atomic.AtomicBoolean();
            var confirm = yearDeletionResponse(ui, JOptionPane.OK_OPTION, accepted);
            try {
                waitFor(() -> accepted.get() && edt(() -> !ui.workspace.isBusy() && ui.workspace.selection().isEmpty()
                        && combo(ui, "year").getItemCount() == 1));
            } finally { edt(() -> { confirm.stop(); return null; }); }
            assertFalse(old.isActive());
            var after = f.snapshot();
            assertTrue(before.stream().anyMatch(row -> row.startsWith("ACCOUNTING_YEAR|")));
            assertEquals(before.stream().filter(row -> !row.startsWith("ACCOUNTING_YEAR|")
                    && !row.startsWith("ACCOUNT_PLAN|") && !row.startsWith("ACCOUNT|")).toList(),
                    after.stream().filter(row -> !row.startsWith("ACCOUNTING_YEAR|")
                    && !row.startsWith("ACCOUNT_PLAN|") && !row.startsWith("ACCOUNT|")).toList());
        }
    }

    private static Timer yearDeletionResponse(Host ui, int response, java.util.concurrent.atomic.AtomicBoolean answered) {
        return edt(() -> {
            var timer = new Timer(30, event -> {
                for (var window : java.awt.Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()
                            && dialog.getTitle().equals(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                    .getString("normalized.workspace.yeardelete"))) {
                        for (var child : dialog.getContentPane().getComponents()) {
                            if (child instanceof JOptionPane pane) { pane.setValue(response); answered.set(true); }
                        }
                    }
                }
            });
            timer.start();
            button(ui, "year-delete").doClick();
            return timer;
        });
    }

    @Test
    void bankFeeGuiConfirmsAndCanRemoveUnpostedDifference() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            NormalizedPaymentBankFeeTest.prepare(f);
            try (var setup = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var active = setup.select(71, 11);
                var draft = new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft(
                        org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.IN,
                        java.time.LocalDate.of(2026, 3, 1), "Payment", java.util.List.of(
                        new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Allocation(
                                f.customer, new java.math.BigDecimal("100"), null)));
                active.registerPayment(active.previewPayment(draft));
            }
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                loaded(ui, 71, 1);
                var add = bankFeeResponse(ui, false);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "payment-journal-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.paymentjournal.bankfeesaved")))); }
                finally { edt(() -> { add.stop(); return null; }); }
                assertEquals("2", f.value("SELECT COUNT(*) FROM inpayment_voucher_row WHERE voucher_kind='difference'"));
                assertEquals(before.get("VOUCHER"), f.snapshot().get("VOUCHER"));
                var remove = bankFeeResponse(ui, true);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "payment-journal-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.paymentjournal.bankfeesaved")))); }
                finally { edt(() -> { remove.stop(); return null; }); }
                assertEquals(before, f.snapshot());
            }
        }
    }

    private static Timer bankFeeResponse(Host ui, boolean remove) {
        return edt(() -> {
            var timer = new Timer(30, event -> {
                for (var window : java.awt.Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()
                            && dialog.getTitle().equals(se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                                    .getString("normalized.paymentjournal.bankfee"))) {
                        for (var child : dialog.getContentPane().getComponents()) {
                            if (child instanceof JOptionPane pane) {
                                if (pane.getWantsInput()) pane.setInputValue(pane.getSelectionValues()[0]);
                                var account = find(pane, "bankfee-account");
                                var amount = find(pane, "bankfee-amount");
                                var check = find(pane, "bankfee-remove");
                                if (account instanceof JTextField field && amount instanceof JTextField value
                                        && check instanceof JCheckBox deletion) {
                                    field.setText("6570"); value.setText("2,50"); deletion.setSelected(remove);
                                }
                                pane.setValue(JOptionPane.OK_OPTION);
                            }
                        }
                    }
                }
            });
            timer.start();
            ((JButton) find(ui.workspace, "payment-registration-bank-fee")).doClick();
            return timer;
        });
    }

    @Test
    void migratedPeriodicShiftCanBeCancelledAndConfirmedWithoutChangingInvoices() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            long id;
            try (var setup = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                id = NormalizedMigratedPeriodicShiftTest.seed(f, setup.select(71, 11));
            }
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui);
                apply(ui, 71, 11);
                waitFor(() -> edt(() -> ui.workspace.selection().isPresent()
                        && ((JButton) find(ui.workspace, "periodic-shift-migrated")).isEnabled()
                        && table(ui, "normalized-invoices").getRowCount() == 2));
                var cancel = migratedShiftResponse(ui, JOptionPane.CANCEL_OPTION);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "periodic-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.shiftcancelled")))); }
                finally { edt(() -> { cancel.stop(); return null; }); }
                assertEquals(before, f.snapshot());
                var accept = migratedShiftResponse(ui, JOptionPane.OK_OPTION);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "periodic-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.shiftsaved")))); }
                finally { edt(() -> { accept.stop(); return null; }); }
                assertEquals("2026-03-31", f.value("SELECT invoice_date FROM periodic_invoice_instance "
                        + "WHERE periodic_invoice_id=" + id + " AND row_number=1"));
                var after = f.snapshot();
                after.put("PERIODIC_INVOICE_INSTANCE", before.get("PERIODIC_INVOICE_INSTANCE"));
                assertEquals(before, after);
            }
        }
    }

    @Test
    void migratedTemplateTextReviewCancelsOrUpdatesOnlyPendingParts() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture()) {
            long id;
            try (var setup = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                id = NormalizedMigratedPeriodicShiftTest.seed(f, setup.select(71, 11));
            }
            var before = f.snapshot();
            try (var ui = new Host(f)) {
                ready(ui); apply(ui, 71, 11);
                waitFor(() -> edt(() -> ui.workspace.selection().isPresent()
                        && ((JButton) find(ui.workspace, "periodic-edit-migrated-text")).isEnabled()));
                var captured = new java.util.concurrent.atomic.AtomicReference<String>();
                var cancel = migratedTextResponse(ui, JOptionPane.CANCEL_OPTION, captured);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "periodic-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.textcancelled")))); }
                finally { edt(() -> { cancel.stop(); return null; }); }
                assertTrue(captured.get().contains("<NULL>"));
                assertTrue(captured.get().contains("Ny\\u0020text"));
                assertEquals(before, f.snapshot());
                var accept = migratedTextResponse(ui, JOptionPane.OK_OPTION, captured);
                try { waitFor(() -> edt(() -> ((JTextArea) find(ui.workspace, "periodic-status")).getText().equals(
                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.textsaved")))); }
                finally { edt(() -> { accept.stop(); return null; }); }
                assertEquals("Ny text", f.value("SELECT template_invoice_text FROM periodic_invoice WHERE id=" + id));
                assertNull(f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=0"));
                assertEquals("Ny text", f.value("SELECT invoice_text FROM periodic_invoice_instance WHERE periodic_invoice_id=" + id + " AND row_number=1"));
                var after = f.snapshot();
                after.put("PERIODIC_INVOICE", before.get("PERIODIC_INVOICE"));
                after.put("PERIODIC_INVOICE_INSTANCE", before.get("PERIODIC_INVOICE_INSTANCE"));
                assertEquals(before, after);
            }
        }
    }

    private static Timer migratedTextResponse(Host ui, int response, java.util.concurrent.atomic.AtomicReference<String> captured) {
        return edt(() -> {
            var timer = new Timer(30, event -> {
                for (var window : java.awt.Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing() && dialog.getTitle().equals(
                            se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.editmigratedtext"))) {
                        for (var child : dialog.getContentPane().getComponents()) {
                            if (!(child instanceof JOptionPane pane)) continue;
                            if (pane.getWantsInput() && pane.getSelectionValues() != null) {
                                pane.setInputValue(pane.getSelectionValues()[0]); pane.setValue(JOptionPane.OK_OPTION);
                            } else if (find(pane, "periodic-migrated-text-entry") instanceof JTextArea entry) {
                                var missing = (JCheckBox) find(pane, "periodic-migrated-text-null");
                                if (missing.isSelected()) missing.doClick();
                                entry.setText("Ny text"); pane.setValue(JOptionPane.OK_OPTION);
                            } else if (find(pane, "periodic-migrated-text-review") instanceof JTextArea review) {
                                captured.set(review.getText()); pane.setValue(response);
                            }
                        }
                    }
                }
            });
            timer.start();
            ((JButton) find(ui.workspace, "periodic-edit-migrated-text")).doClick();
            return timer;
        });
    }

    private static Timer migratedShiftResponse(Host ui, int response) {
        return edt(() -> {
            var timer = new Timer(30, event -> {
                for (var window : java.awt.Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()) {
                        for (var child : dialog.getContentPane().getComponents()) {
                            if (child instanceof JOptionPane pane && pane.getWantsInput()) {
                                if (pane.getSelectionValues() != null && dialog.getTitle().equals(
                                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.shiftmigrated"))) {
                                    pane.setInputValue(pane.getSelectionValues()[0]); pane.setValue(JOptionPane.OK_OPTION);
                                } else if (java.util.Objects.equals(pane.getMessage(),
                                        se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.shiftdays"))) {
                                    pane.setInputValue("30"); pane.setValue(JOptionPane.OK_OPTION);
                                }
                            } else if (child instanceof JOptionPane pane && dialog.getTitle().equals(
                                    se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle().getString("normalized.periodic.shiftmigrated"))) {
                                pane.setValue(response);
                            }
                        }
                    }
                }
            });
            timer.start();
            ((JButton) find(ui.workspace, "periodic-shift-migrated")).doClick();
            return timer;
        });
    }

    static final class Host implements AutoCloseable {
        final JFrame frame;
        final NormalizedDocumentWorkspace workspace;

        Host(NormalizedApplicationOwnerTest.Fixture f) {
            this(
                    new NormalizedApplicationOwner(
                            () -> {
                                assertFalse(SwingUtilities.isEventDispatchThread());
                                return f.open();
                            },
                            NormalizedApplicationOwnerTest.CLOCK));
        }

        Host(NormalizedApplicationOwner application) {
            frame = edt(() -> new JFrame("Explicit normalized workspace"));
            workspace = edt(() -> new NormalizedDocumentWorkspace(frame, application));
            edt(
                    () -> {
                        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
                        frame.add(workspace);
                        frame.setSize(1450, 900);
                        frame.setVisible(true);
                        return null;
                    });
        }

        public void close() {
            edt(
                    () -> {
                        workspace.close();
                        frame.dispose();
                        return null;
                    });
        }
    }

    private static void ready(Host ui) throws Exception {
        waitFor(() -> edt(() -> button(ui, "reload").isEnabled()));
    }

    private static void apply(Host ui, int company, int year) {
        edt(
                () -> {
                    select(combo(ui, "company"), company);
                    select(combo(ui, "year"), year);
                    assertTrue(button(ui, "apply").isEnabled());
                    button(ui, "apply").doClick();
                    return null;
                });
    }

    private static void loaded(Host ui, int company, int rows) throws Exception {
        waitFor(() -> edt(() -> isLoaded(ui, company, rows)));
    }

    // Replacing a context clears both tables before its background document reads finish. Empty
    // tables and an enabled workspace Reload therefore do not prove that either view is ready.
    private static boolean isLoaded(Host ui, int company, int rows) {
        return ui.workspace.selection().map(s -> s.company().id() == company).orElse(false)
                && table(ui, "normalized-invoices") != null
                && table(ui, "normalized-supplier-invoices") != null
                && table(ui, "normalized-invoices").getRowCount() == rows
                && table(ui, "normalized-supplier-invoices").getRowCount() == rows
                && button(ui, "reload").isEnabled()
                && ((AbstractButton) find(ui.workspace, "document-refresh")).isEnabled()
                && ((AbstractButton) find(ui.workspace, "supplier-document-refresh")).isEnabled()
                && se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                        .getString("customer.documents.ready")
                        .equals(((JLabel) find(ui.workspace, "document-status")).getText())
                && se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                        .getString("supplier.documents.ready")
                        .equals(
                                ((JLabel) find(ui.workspace, "supplier-document-status"))
                                        .getText());
    }

    private static void select(JComboBox<?> box, int id) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).toString().startsWith(id + " : ")) {
                box.setSelectedIndex(i);
                return;
            }
        }
        throw new AssertionError("Missing choice " + id);
    }

    private static JComboBox<?> combo(Host ui, String suffix) {
        return (JComboBox<?>) find(ui.workspace, "workspace-" + suffix);
    }

    private static AbstractButton button(Host ui, String suffix) {
        return (AbstractButton) find(ui.workspace, "workspace-" + suffix);
    }

    private static JTable table(Host ui, String name) {
        return (JTable) find(ui.workspace, name);
    }

    private static JComponent find(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (child instanceof JComponent c && name.equals(c.getName())) return c;
            if (child instanceof Container c) {
                var found = find(c, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> T edt(Callable<T> action) {
        try {
            if (SwingUtilities.isEventDispatchThread()) return action.call();
            var task = new FutureTask<T>(action);
            SwingUtilities.invokeAndWait(task);
            return task.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + 15_000_000_000L;
        while (System.nanoTime() < end) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(20);
        }
        fail("Timed out waiting for normalized workspace");
    }
}
