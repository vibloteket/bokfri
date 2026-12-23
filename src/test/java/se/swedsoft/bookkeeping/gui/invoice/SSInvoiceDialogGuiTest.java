package se.swedsoft.bookkeeping.gui.invoice;

import org.fribok.bookkeeping.GuiTestLookAndFeel;
import org.fribok.bookkeeping.service.invoice.InvoiceService;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.invoice.dialog.SSInvoiceTypeDialog;
import se.swedsoft.bookkeeping.gui.invoice.panel.SSInvoicePanel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Real populated form and all four public dialog entry points; separate JVM per font/LAF case. */
@Tag("integration")
class SSInvoiceDialogGuiTest {
    private Robot robot;
    private static final AtomicReference<Throwable> eventFailure = new AtomicReference<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    @BeforeAll
    static void initialize() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Requires a desktop");
        SSDBTestFixture.setupOnce();
        onEdt(() -> {
            String look = System.getProperty("bokfri.invoiceTest.laf");
            if (look == null) {
                GuiTestLookAndFeel.configure();
            } else {
                UIManager.setLookAndFeel(look);
            }
            float scale = Float.parseFloat(System.getProperty("bokfri.invoiceTest.fontScale", "1"));
            Map<Object, Font> fonts = new HashMap<>();
            for (Object key : new ArrayList<>(UIManager.getDefaults().keySet())) {
                Object value = UIManager.get(key);
                if (value instanceof Font font) {
                    fonts.put(key, font);
                }
            }
            fonts.forEach((key, font) -> UIManager.put(key,
                    new FontUIResource(font.deriveFont(font.getSize2D() * scale))));
            for (Window window : Window.getWindows()) {
                SwingUtilities.updateComponentTreeUI(window);
            }
            System.out.println("Invoice GUI: " + UIManager.getLookAndFeel().getClass().getName()
                    + " font scale=" + scale);
            return null;
        });
    }

    @BeforeEach
    void setup() throws Exception {
        robot = new Robot();
        robot.setAutoDelay(40);
        eventFailure.set(null);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            if (thread.getName().startsWith("AWT-EventQueue")) {
                eventFailure.compareAndSet(null, error);
            } else if (previousHandler != null) {
                previousHandler.uncaughtException(thread, error);
            }
        });
    }

    @AfterEach
    void cleanup(org.junit.jupiter.api.TestInfo info) throws Exception {
        try {
            if (robot != null) {
                JDialog visible = onEdt(SSInvoiceDialogGuiTest::visibleInvoiceDialog);
                if (visible != null) {
                    screenshot(visible, info.getTestMethod().orElseThrow().getName() + "-final");
                }
            }
            onEdt(() -> {
                for (Window window : Window.getWindows()) {
                    window.dispose();
                }
                return null;
            });
        } finally {
            if (robot != null) {
                Thread.setDefaultUncaughtExceptionHandler(previousHandler);
                assertNull(eventFailure.get(), "Uncaught Swing exception");
            }
        }
    }

    @Test
    void populatedFormKeepsButtonsOutsideScrollableBodyAtSmallAndPreferredSizes() throws Exception {
        SSDialog dialog = onEdt(() -> {
            SSDialog d = new SSDialog((javax.swing.JFrame) null, "Invoice layout regression", false);
            SSInvoicePanel panel = new SSInvoicePanel(d);
            panel.setInvoice(sampleInvoice());
            d.add(panel.getPanel());
            SSInvoiceDialogLayout.sizeAndPosition(d, null);
            d.setVisible(true);
            return d;
        });
        JPanel root = onEdt(() -> (JPanel) dialog.getContentPane().getComponent(0));
        // Keep simulated work areas inside the physical work area. Cocoa constrains
        // windows/shadows near screen edges, so an invented 1000x740 area may be
        // larger than a runner's real work area and cannot be asserted pixel-exactly.
        Rectangle normalArea = onEdt(() -> {
            var configuration = dialog.getGraphicsConfiguration();
            Rectangle screen = configuration.getBounds();
            var insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(configuration);
            Rectangle area = new Rectangle(screen.x + insets.left + 32, screen.y + insets.top + 32,
                    screen.width - insets.left - insets.right - 64,
                    screen.height - insets.top - insets.bottom - 64);
            area.width = Math.min(1000, area.width);
            area.height = Math.min(740, area.height);
            return area;
        });
        Rectangle smallArea = new Rectangle(normalArea.x + 8, normalArea.y + 8,
                Math.min(640, normalArea.width - 16), Math.min(440, normalArea.height - 16));
        for (Rectangle workArea : List.of(normalArea, smallArea)) {
            onEdt(() -> {
                SSInvoiceDialogLayout.sizeAndPosition(dialog, null, workArea);
                dialog.validate();
                assertTrue(dialog.getMinimumSize().width <= workArea.width);
                assertTrue(dialog.getMinimumSize().height <= workArea.height);
                return null;
            });
            // Native configure/move events can arrive after the Swing layout task.
            await(() -> workArea.contains(dialog.getBounds()));
            assertAllTabsAndButtonsFit(dialog, root);
            screenshot(dialog, "form-" + workArea.width + "x" + workArea.height);
        }
        JScrollPane scroll = onEdt(() -> (JScrollPane) ((BorderLayout) root.getLayout())
                .getLayoutComponent(BorderLayout.CENTER));
        onEdt(() -> {
            assertTrue(scroll.getVerticalScrollBar().isVisible(), "Small-screen vertical fallback");
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
            scroll.getHorizontalScrollBar().setValue(scroll.getHorizontalScrollBar().getMaximum());
            assertTrue(scroll.getViewport().getViewPosition().y > 0);
            return null;
        });
        AtomicInteger saves = new AtomicInteger();
        AtomicInteger cancels = new AtomicInteger();
        SSButtonPanel actions = onEdt(() -> actions(root));
        onEdt(() -> {
            actions.addOkActionListener(e -> saves.incrementAndGet());
            actions.addCancelActionListener(e -> cancels.incrementAndGet());
            return null;
        });
        click(actions.getOkButton());
        click(actions.getCancelButton());
        assertEquals(1, saves.get());
        assertEquals(1, cancels.get());
        onEdt(() -> {
            dialog.setSize(dialog.getMinimumSize());
            dialog.validate();
            return null;
        });
        assertAllTabsAndButtonsFit(dialog, root);
    }

    @Test
    void allFourPublicDialogPathsShowAccessibleActionsAndCancelWithoutSaving() throws Exception {
        SSMainFrame owner = onEdt(() -> {
            SSMainFrame f = SSMainFrame.getInstance();
            f.setVisible(true);
            return f;
        });
        int before = SSDB.getInstance().getInvoices().size();
        for (int mode = 0; mode < 4; mode++) {
            int path = mode;
            AtomicInteger completed = new AtomicInteger();
            SwingUtilities.invokeLater(() -> {
                try {
                    SSInvoice invoice = sampleInvoice();
                    switch (path) {
                        case 0 -> SSInvoiceDialog.newDialog(owner, null);
                        case 1 -> SSInvoiceDialog.editDialog(owner, invoice, null);
                        case 2 -> SSInvoiceDialog.copyDialog(owner, invoice, null);
                        case 3 -> SSInvoiceDialog.newDialog(owner, invoice, List.of(), null);
                        default -> throw new AssertionError(path);
                    }
                } catch (Throwable error) {
                    eventFailure.compareAndSet(null, error);
                } finally {
                    completed.incrementAndGet();
                }
            });
            if (mode == 0) {
                await(() -> visibleTypeDialog() != null);
                JButton normal = onEdt(() -> findButton(visibleTypeDialog(),
                        SSBundle.getBundle().getString("invoiceframe.type.1")));
                click(normal);
            }
            await(() -> visibleInvoiceDialog() != null);
            JDialog dialog = onEdt(SSInvoiceDialogGuiTest::visibleInvoiceDialog);
            JPanel root = onEdt(() -> (JPanel) dialog.getContentPane().getComponent(0));
            assertAllTabsAndButtonsFit(dialog, root);
            screenshot(dialog, "entry-path-" + mode);
            SSButtonPanel footer = onEdt(() -> actions(root));
            click(footer.getCancelButton());
            await(() -> completed.get() == 1);
            assertFalse(onEdt(dialog::isVisible));
            onEdt(() -> { dialog.dispose(); return null; });
        }
        assertEquals(before, SSDB.getInstance().getInvoices().size(), "Cancel must not create invoices");
    }

    @Test
    void actualEditDialogSaveWorksAfterResizingAndScrolling() throws Exception {
        SSMainFrame owner = onEdt(() -> {
            SSMainFrame f = SSMainFrame.getInstance();
            f.setVisible(true);
            return f;
        });
        SSInvoice invoice = onEdt(SSInvoiceDialogGuiTest::sampleInvoice);
        SSDB.getInstance().addInvoice(invoice);
        try {
            AtomicInteger completed = new AtomicInteger();
            SwingUtilities.invokeLater(() -> {
                try {
                    SSInvoiceDialog.editDialog(owner, invoice, null);
                } catch (Throwable error) {
                    eventFailure.compareAndSet(null, error);
                } finally {
                    completed.incrementAndGet();
                }
            });
            await(() -> visibleInvoiceDialog() != null);
            JDialog dialog = onEdt(SSInvoiceDialogGuiTest::visibleInvoiceDialog);
            JPanel root = onEdt(() -> (JPanel) dialog.getContentPane().getComponent(0));
            onEdt(() -> {
                SSInvoiceDialogLayout.sizeAndPosition(dialog, owner, new Rectangle(20, 40, 640, 440));
                dialog.validate();
                JScrollPane scroll = (JScrollPane) ((BorderLayout) root.getLayout())
                        .getLayoutComponent(BorderLayout.CENTER);
                scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
                assertTrue(replaceTextField(root, invoice.getCustomerName(), "Saved layout test customer"));
                return null;
            });
            assertAllTabsAndButtonsFit(dialog, root);
            screenshot(dialog, "edit-before-save");
            click(onEdt(() -> actions(root).getOkButton()));
            await(() -> completed.get() == 1);
            SSInvoice saved = SSDB.getInstance().getInvoice(invoice).orElseThrow();
            assertEquals("Saved layout test customer", saved.getCustomerName());
            assertEquals(invoice.getRows().size(), saved.getRows().size());
            onEdt(() -> { dialog.dispose(); return null; });
        } finally {
            SSDB.getInstance().deleteInvoice(invoice);
        }
    }

    @Test
    void saveCommitsActivePlainDescriptionToDatabaseReopenedDialogAndPdf() throws Exception {
        saveActiveDescription(false, false);
    }

    @Test
    void saveCommitsActiveProductDescriptionToDatabaseReopenedDialogAndPdf() throws Exception {
        saveActiveDescription(true, false);
    }

    @Test
    void rejectedCellCommitKeepsDialogAndInputWithoutSaving() throws Exception {
        saveActiveDescription(false, true);
    }

    @Test
    void enterThenSaveStillCommitsExactlyOnce() throws Exception {
        saveActiveDescription(false, false, SaveGesture.ENTER);
    }

    @Test
    void saveOnCloseCommitsActiveDescription() throws Exception {
        saveActiveDescription(false, false, SaveGesture.CLOSE);
    }

    private enum SaveGesture { DIRECT, ENTER, CLOSE }

    private void saveActiveDescription(boolean productLinked, boolean rejectFirst) throws Exception {
        saveActiveDescription(productLinked, rejectFirst, SaveGesture.DIRECT);
    }

    private void saveActiveDescription(boolean productLinked, boolean rejectFirst, SaveGesture gesture) throws Exception {
        SSMainFrame owner = onEdt(() -> {
            SSMainFrame frame = SSMainFrame.getInstance();
            frame.setVisible(true);
            return frame;
        });
        SSInvoice invoice = onEdt(SSInvoiceDialogGuiTest::sampleInvoice);
        se.swedsoft.bookkeeping.data.SSProduct product = null;
        if (productLinked) {
            product = new se.swedsoft.bookkeeping.data.SSProduct();
            product.setNumber("ACTIVE-EDITOR-PRODUCT");
            product.setDescription("Original product description");
            product.setSellingPrice(new java.math.BigDecimal("100"));
            SSDB.getInstance().addProduct(product);
            invoice.getRows().get(0).setProduct(product);
            invoice.getRows().get(0).setAccountNr(SSDB.getInstance().getAccounts().get(0).getNumber());
        }
        String original = invoice.getRows().get(0).getDescription();
        String replacement = productLinked ? "Updated product row description" : "Updated plain row description";
        SSDB db = SSDB.getInstance();
        db.addInvoice(invoice);
        int invoiceCount = db.getInvoices().size();
        AtomicReference<Boolean> reject = new AtomicReference<>(rejectFirst);
        try {
            SwingUtilities.invokeLater(() -> {
                try {
                    SSInvoiceDialog.editDialog(owner, invoice, null);
                } catch (Throwable error) {
                    eventFailure.compareAndSet(null, error);
                }
            });
            await(() -> visibleInvoiceDialog() != null);
            JDialog dialog = onEdt(SSInvoiceDialogGuiTest::visibleInvoiceDialog);
            JPanel root = onEdt(() -> (JPanel) dialog.getContentPane().getComponent(0));
            javax.swing.JTable table = onEdt(() -> descriptionTable(root, original));
            assertNotNull(table);
            onEdt(() -> {
                int column = descriptionColumn(table, original);
                if (rejectFirst) {
                    table.getColumnModel().getColumn(column).setCellEditor(
                            new javax.swing.DefaultCellEditor(new javax.swing.JTextField()) {
                                @Override
                                public boolean stopCellEditing() {
                                    return !reject.get() && super.stopCellEditing();
                                }
                            });
                }
                table.scrollRectToVisible(table.getCellRect(0, column, true));
                assertTrue(table.editCellAt(0, column));
                ((javax.swing.text.JTextComponent) table.getEditorComponent()).setText(replacement);
                assertEquals(original, table.getValueAt(0, column), "Edit must still be uncommitted before Save");
                return null;
            });
            SSButtonPanel footer = onEdt(() -> actions(root));
            if (gesture == SaveGesture.ENTER) {
                onEdt(() -> { table.getEditorComponent().requestFocusInWindow(); return null; });
                await(() -> table.getEditorComponent().isFocusOwner());
                robot.keyPress(java.awt.event.KeyEvent.VK_ENTER);
                robot.keyRelease(java.awt.event.KeyEvent.VK_ENTER);
                await(() -> !table.isEditing());
            }
            if (gesture == SaveGesture.CLOSE) {
                SwingUtilities.invokeLater(() -> dialog.dispatchEvent(
                        new java.awt.event.WindowEvent(dialog, java.awt.event.WindowEvent.WINDOW_CLOSING)));
                await(() -> visibleSaveConfirmation() != null);
                onEdt(() -> { visibleSaveConfirmation().setValue(javax.swing.JOptionPane.OK_OPTION); return null; });
            } else {
                click(footer.getOkButton()); // DIRECT deliberately sends no Enter or Tab.
            }
            if (rejectFirst) {
                assertTrue(onEdt(dialog::isVisible), "Refused editor commit must not close the dialog");
                assertTrue(onEdt(table::isEditing));
                assertEquals(replacement, onEdt(() ->
                        ((javax.swing.text.JTextComponent) table.getEditorComponent()).getText()));
                assertEquals(original, db.getInvoice(invoice).orElseThrow().getRows().get(0).getDescription());
                assertEquals(invoiceCount, db.getInvoices().size());
                reject.set(false);
                click(footer.getOkButton());
            }
            await(() -> !dialog.isVisible());
            SSInvoice saved = db.getInvoice(invoice).orElseThrow(); // SQL read, not the warm invoice list.
            assertEquals(replacement, saved.getRows().get(0).getDescription());
            assertEquals(invoiceCount, db.getInvoices().size(), "One Save must not duplicate invoices");
            assertEquals(invoice.getNumber(), saved.getNumber());
            assertEquals(invoice.getRows().get(0).getProductNr(), saved.getRows().get(0).getProductNr());

            SwingUtilities.invokeLater(() -> {
                try {
                    SSInvoiceDialog.editDialog(owner, saved, null);
                } catch (Throwable error) {
                    eventFailure.compareAndSet(null, error);
                }
            });
            await(() -> visibleInvoiceDialog() != null);
            JDialog reopened = onEdt(SSInvoiceDialogGuiTest::visibleInvoiceDialog);
            JPanel reopenedRoot = onEdt(() -> (JPanel) reopened.getContentPane().getComponent(0));
            assertNotNull(onEdt(() -> descriptionTable(reopenedRoot, replacement)));
            click(onEdt(() -> actions(reopenedRoot).getCancelButton()));
            await(() -> !reopened.isVisible());

            var reports = new se.swedsoft.bookkeeping.print.ReportService();
            java.nio.file.Path pdf = java.nio.file.Files.createTempFile("invoice-active-editor-", ".pdf");
            try {
                reports.exportPdf(reports.renderInvoices(List.of(saved), java.util.Locale.forLanguageTag("sv-SE")),
                        pdf, true);
                var reader = new com.lowagie.text.pdf.PdfReader(java.nio.file.Files.readAllBytes(pdf));
                try {
                    var extractor = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader);
                    StringBuilder text = new StringBuilder();
                    for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                        text.append(extractor.getTextFromPage(page));
                    }
                    assertTrue(text.toString().contains(replacement), "Exported PDF must use the saved description");
                } finally {
                    reader.close();
                }
            } finally {
                java.nio.file.Files.deleteIfExists(pdf);
            }
        } finally {
            db.deleteInvoice(invoice);
            if (product != null) {
                db.deleteProduct(product);
            }
        }
    }

    private static javax.swing.JOptionPane visibleSaveConfirmation() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isShowing()) {
                for (Component child : dialog.getContentPane().getComponents()) {
                    if (child instanceof javax.swing.JOptionPane pane) {
                        return pane;
                    }
                }
            }
        }
        return null;
    }

    private static javax.swing.JTable descriptionTable(Container parent, String description) {
        for (Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JTable table && descriptionColumn(table, description) >= 0) {
                return table;
            }
            if (child instanceof Container container) {
                javax.swing.JTable found = descriptionTable(container, description);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int descriptionColumn(javax.swing.JTable table, String description) {
        if (table.getRowCount() > 0) {
            for (int column = 0; column < table.getColumnCount(); column++) {
                if (description.equals(table.getValueAt(0, column))) {
                    return column;
                }
            }
        }
        return -1;
    }

    private void assertAllTabsAndButtonsFit(JDialog dialog, JPanel root) throws Exception {
        onEdt(() -> {
            SSButtonPanel footer = actions(root);
            JTabbedPane tabs = findTabs(root);
            for (int index = 0; index < tabs.getTabCount(); index++) {
                tabs.setSelectedIndex(index);
                dialog.validate();
                for (JButton button : List.of(footer.getOkButton(), footer.getCancelButton())) {
                    Rectangle rect = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(),
                            dialog.getContentPane());
                    Rectangle area = new Rectangle(dialog.getContentPane().getSize());
                    assertTrue(area.contains(rect), "Clipped action: " + rect + " in " + area);
                    assertEquals(button.getSize(), button.getVisibleRect().getSize(), "Action clipped by parent");
                }
                JScrollPane scroll = (JScrollPane) ((BorderLayout) root.getLayout())
                        .getLayoutComponent(BorderLayout.CENTER);
                Component view = scroll.getViewport().getView();
                Dimension min = view.getMinimumSize();
                assertTrue(view.getWidth() >= min.width && view.getHeight() >= min.height,
                        "Form squeezed below minimum: " + view.getSize() + " vs " + min);
            }
            return null;
        });
    }

    @Test
    void invoiceUsesRowAccountsThroughRefreshSaveAndJournal() throws Exception {
        onEdt(() -> {
            var db = SSDB.getInstance();
            var invoice = sampleInvoice();
            var sales = SSDefaultAccount.Sales;
            invoice.getDefaultAccounts().put(sales, 3999);
            var first = invoice.getRows().get(0);
            first.setAccountNr(3001);
            invoice.getRows().add(new se.swedsoft.bookkeeping.data.base.SSSaleRow(first));
            SSDialog dialog = new SSDialog((javax.swing.JFrame) null, "Invoice accounts", false);
            try {
                var panel = new SSInvoicePanel(dialog);
                panel.setInvoice(invoice);
                var root = panel.getPanel();
                var accounts = findTabs(root).getComponentAt(2);
                var labels = new ArrayList<String>();
                collectLabels((Container) accounts, labels);
                assertFalse(labels.contains("Försäljning"));
                assertFalse(labels.contains("Kontant"));
                assertTrue(labels.contains("Kundfordran"));
                assertTrue(labels.contains(SSBundle.getBundle().getString("invoiceframe.salesaccount.hint")));
                var table = descriptionTable(root, first.getDescription());
                assertNotNull(table);
                int column = table.getColumnModel().getColumnIndex(SSBundle.getBundle().getString("salerowtable.column.9"));
                table.setValueAt(db.getCurrentAccountPlan().getAccount(3308), 0, column);
                findButton(root, SSBundle.getBundle().getString("invoiceframe.voucherrefresh")).doClick();
                assertTrue(invoice.getVoucher().getRows().stream().anyMatch(r -> Integer.valueOf(3308).equals(r.getAccountNr())));
                var saved = panel.getInvoice();
                db.addInvoice(saved);
                try {
                    SSDBTestFixture.resetCaches();
                    var read = db.getInvoice(saved).orElseThrow();
                    assertEquals(3999, read.getDefaultAccounts().get(sales));
                    assertEquals(3308, read.getRows().get(0).getAccountNr());
                    assertEquals(3001, read.getRows().get(1).getAccountNr());
                    assertEquals(se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_1, read.getRows().get(0).getTaxCode());
                    var date = read.getLocalDate();
                    var plan = new InvoiceService(db).planJournal(date, date);
                    for (int account : List.of(3001, 3308)) {
                        assertTrue(plan.voucher().getRows().stream().anyMatch(r -> Integer.valueOf(account).equals(r.getAccountNr())
                                && new java.math.BigDecimal("100").compareTo(r.getCredit()) == 0));
                    }
                } finally {
                    db.deleteInvoice(saved);
                }
                var cash = sampleInvoice();
                cash.setType(SSInvoiceType.CASH);
                panel.setInvoice(cash);
                labels.clear();
                collectLabels((Container) accounts, labels);
                assertTrue(labels.contains("Kontant"));
                assertFalse(labels.contains("Kundfordran"));
            } finally {
                dialog.dispose();
            }
            return null;
        });
    }

    private static void collectLabels(Container parent, List<String> labels) {
        for (Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JLabel label && label.isVisible()) {
                labels.add(label.getText());
            } else if (child instanceof Container container) {
                collectLabels(container, labels);
            }
        }
    }

    private static SSInvoice sampleInvoice() {
        SSInvoice invoice = new SSInvoice(SSInvoiceType.NORMAL);
        invoice.setCustomerNr("LAYOUT-TEST");
        invoice.setCustomerName("Layout Test Customer");
        invoice.setLocalDate(java.time.LocalDate.now());
        invoice.setLocalDueDate(java.time.LocalDate.now().plusDays(30));
        var row = new se.swedsoft.bookkeeping.data.base.SSSaleRow();
        row.setDescription("Layout test service");
        row.setQuantity(1);
        row.setUnitprice(new java.math.BigDecimal("100"));
        row.setAccountNr(SSDB.getInstance().getAccounts().get(0).getNumber());
        row.setTaxCode(se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_1);
        invoice.setRows(new ArrayList<>(List.of(row)));
        return invoice;
    }

    private static SSButtonPanel actions(JPanel root) {
        return (SSButtonPanel) ((BorderLayout) root.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
    }

    private static JTabbedPane findTabs(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JTabbedPane tabs) {
                return tabs;
            }
            if (child instanceof Container container) {
                JTabbedPane found = findTabs(container);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean replaceTextField(Container parent, String old, String replacement) {
        for (Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JTextField field && old.equals(field.getText())) {
                field.setText(replacement);
                return true;
            }
            if (child instanceof Container container && replaceTextField(container, old, replacement)) {
                return true;
            }
        }
        return false;
    }

    private static JButton findButton(Container parent, String text) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
            if (child instanceof Container container) {
                JButton found = findButton(container, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static SSInvoiceTypeDialog visibleTypeDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof SSInvoiceTypeDialog type && type.isShowing()) {
                return type;
            }
        }
        return null;
    }

    private static JDialog visibleInvoiceDialog() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog dialog && dialog.isShowing()
                    && dialog.getContentPane().getComponentCount() == 1
                    && dialog.getContentPane().getComponent(0) instanceof JPanel root
                    && root.getLayout() instanceof BorderLayout
                    && ((BorderLayout) root.getLayout()).getLayoutComponent(BorderLayout.SOUTH)
                            instanceof SSButtonPanel) {
                return dialog;
            }
        }
        return null;
    }

    private void screenshot(JDialog dialog, String name) throws Exception {
        String directory = System.getProperty("bokfri.invoiceTest.artifacts");
        if (directory != null) {
            java.nio.file.Path path = java.nio.file.Path.of(directory);
            java.nio.file.Files.createDirectories(path);
            Rectangle bounds = onEdt(dialog::getBounds);
            javax.imageio.ImageIO.write(robot.createScreenCapture(bounds), "png",
                    path.resolve(name + ".png").toFile());
        }
    }

    private void click(Component component) throws Exception {
        Window target = onEdt(() -> SwingUtilities.getWindowAncestor(component));
        assertNotNull(target, "Robot target must belong to a window");
        onEdt(() -> {
            target.toFront();
            target.requestFocus();
            component.requestFocusInWindow();
            return null;
        });
        // isShowing() precedes native activation on Windows. Without this handshake the first
        // mouse press can merely activate the chooser, leaving its action undispatched.
        await(() -> target.isFocused() && component.isShowing() && component.isEnabled()
                && component.getWidth() > 0 && component.getHeight() > 0);
        robot.waitForIdle();
        Point p = onEdt(() -> {
            Point point = component.getLocationOnScreen();
            point.translate(component.getWidth() / 2, component.getHeight() / 2);
            return point;
        });
        robot.mouseMove(p.x, p.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        try {
            // A native press may still be queued when Robot sends its release.
            // Require acknowledgement of that one press, without doClick(),
            // repeated clicks, or relaxing the subsequent transition assertions.
            robot.waitForIdle();
            if (component instanceof javax.swing.AbstractButton button) {
                await(() -> button.getModel().isPressed() && button.getModel().isArmed());
            }
        } finally {
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        }
        robot.waitForIdle();
    }

    private void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            if (eventFailure.get() != null) {
                fail("Swing failure", eventFailure.get());
            }
            if (onEdt(condition::getAsBoolean)) {
                return;
            }
            robot.delay(80);
        } while (System.nanoTime() < deadline);
        String windows = onEdt(() -> {
            StringBuilder state = new StringBuilder("Focus owner: ")
                    .append(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
            for (Window window : Window.getWindows()) {
                if (window.isShowing()) {
                    state.append("\n").append(window.getClass().getName())
                            .append(" focused=").append(window.isFocused())
                            .append(" active=").append(window.isActive())
                            .append(" bounds=").append(window.getBounds());
                }
            }
            return state.toString();
        });
        for (Window window : onEdt(Window::getWindows)) {
            if (window instanceof JDialog dialog && onEdt(dialog::isShowing)) {
                try {
                    screenshot(dialog, "timeout-" + dialog.getClass().getSimpleName());
                } catch (Exception diagnosticFailure) {
                    System.err.println("Cannot capture timeout screenshot: " + diagnosticFailure);
                }
            }
        }
        fail("Invoice dialog did not reach expected state\n" + windows);
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
