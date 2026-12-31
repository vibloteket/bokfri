package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.math.BigDecimal;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.swing.*;

import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

@Tag("integration")
class NormalizedApplicationAccountingSetupGuiTest {
    @Test
    void budgetReviewCancelAndSaveUseExactAmountsWithoutTouchingLedger() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK);
                var h = new Host(owner)) {
            h.apply(1); h.tab("workspace-budget"); h.click("budget-load");
            await(() -> h.button("budget-add").isEnabled());
            var before = f.snapshot();
            edt(() -> {
                h.button("budget-add").doClick();
                var table = (JTable) find(h.frame, "budget-rows");
                table.setValueAt(1930, 0, 0);
                table.setValueAt(new BigDecimal("123.456789012345678901234567890001"), 0, 3);
                return null;
            });
            h.dialog("budget-save", null, JOptionPane.CANCEL_OPTION);
            assertEquals(before, f.snapshot());
            h.dialog("budget-save", null, JOptionPane.OK_OPTION);
            await(() -> h.label("budget-status").getText().equals(bundle("normalized.budget.saved")));
            try (var sql = f.anchor.createStatement(); var rows = sql.executeQuery("SELECT amount FROM budget_entry")) {
                assertTrue(rows.next());
                assertEquals(0, rows.getBigDecimal(1).compareTo(new BigDecimal("123.456789012345678901234567890001")));
                assertFalse(rows.next());
            }
            f.anchor.rollback();
            var after = f.snapshot();
            after.remove("BUDGET_ENTRY"); before.remove("BUDGET_ENTRY");
            assertEquals(before, after);
            h.apply(2); h.tab("workspace-budget"); h.click("budget-load");
            await(() -> h.button("budget-add").isEnabled());
            assertEquals(0, edt(() -> ((JTable) find(h.frame, "budget-rows")).getRowCount()));
            h.apply(1); h.tab("workspace-budget"); h.click("budget-load");
            await(() -> h.button("budget-add").isEnabled());
            assertEquals(1, edt(() -> ((JTable) find(h.frame, "budget-rows")).getRowCount()));
        }
    }

    @Test
    void templateAndDistributionAreCreatedEditedAndRemovedThroughScopedGui() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK);
                var h = new Host(owner)) {
            h.apply(1); h.tab("workspace-accounting-definitions"); h.loadDefinitions();
            var ledger = f.snapshot();
            h.dialog("definitions-create", dialog -> {
                ((JTextField) find(dialog, "definitions-field-name")).setText("GUI template");
                ((JTextField) find(dialog, "definitions-field-description")).setText("Original");
                ((JButton) find(dialog, "definitions-add-row")).doClick();
                var rows = (JTable) find(dialog, "definitions-rows");
                rows.setValueAt(1930, 0, 0); rows.setValueAt(true, 0, 1);
            }, JOptionPane.OK_OPTION);
            h.waitDefinitionSaved(); h.loadDefinitions();
            assertEquals(1, edt(() -> h.choices().getItemCount()));
            h.dialog("definitions-edit", dialog ->
                    ((JTextField) find(dialog, "definitions-field-description")).setText("Changed"), JOptionPane.OK_OPTION);
            h.waitDefinitionSaved(); h.loadDefinitions();
            assertEquals("Changed", f.value("SELECT description FROM voucher_template WHERE name='GUI template'"));
            edt(() -> { ((JComboBox<?>) find(h.frame, "definitions-kind")).setSelectedIndex(1); return null; });
            h.dialog("definitions-create", dialog -> {
                ((JTextField) find(dialog, "definitions-field-number")).setText("1930");
                ((JTextField) find(dialog, "definitions-field-description")).setText("GUI distribution");
                ((JTextField) find(dialog, "definitions-field-amount")).setText("100");
                ((JButton) find(dialog, "definitions-add-row")).doClick();
                var rows = (JTable) find(dialog, "definitions-rows");
                rows.setValueAt(3010, 0, 0); rows.setValueAt(new BigDecimal("-100"), 0, 2);
            }, JOptionPane.OK_OPTION);
            h.waitDefinitionSaved(); h.loadDefinitions();
            assertEquals(1, edt(() -> h.choices().getItemCount()));
            assertEquals("1", f.value("SELECT COUNT(*) FROM auto_distribution_row WHERE account_number=3010 AND percentage=-100"));
            var beforeCancel = f.snapshot();
            h.dialog("definitions-delete", null, JOptionPane.CANCEL_OPTION);
            assertEquals(beforeCancel, f.snapshot());
            h.dialog("definitions-delete", null, JOptionPane.OK_OPTION);
            h.waitDefinitionSaved();
            assertEquals("0", f.value("SELECT COUNT(*) FROM auto_distribution"));
            edt(() -> { ((JComboBox<?>) find(h.frame, "definitions-kind")).setSelectedIndex(0); return null; });
            h.loadDefinitions();
            assertEquals(1, edt(() -> h.choices().getItemCount()));
            h.dialog("definitions-delete", null, JOptionPane.OK_OPTION);
            h.waitDefinitionSaved();
            assertEquals("0", f.value("SELECT COUNT(*) FROM voucher_template"));
            assertEquals(ledger.get("VOUCHER"), f.snapshot().get("VOUCHER"));
            assertEquals(ledger.get("VOUCHER_ROW"), f.snapshot().get("VOUCHER_ROW"));
            h.apply(2); h.tab("workspace-accounting-definitions");
            edt(() -> { ((JComboBox<?>) find(h.frame, "definitions-kind")).setSelectedIndex(0); return null; });
            h.loadDefinitions();
            assertEquals(0, edt(() -> h.choices().getItemCount()));
        }
    }
    private static String bundle(String key) { return SSBundle.getBundle().getString(key); }
    private static final class Host implements AutoCloseable {
        final JFrame frame; final NormalizedDocumentWorkspace workspace;
        Host(NormalizedApplicationOwner owner) throws Exception {
            frame = edt(JFrame::new);
            workspace = edt(() -> { var w = new NormalizedDocumentWorkspace(frame, owner);
                frame.add(w); frame.setSize(1400, 1000); frame.setVisible(true); return w; });
            await(() -> !workspace.isBusy() && ((JComboBox<?>) find(frame, "workspace-company")).getItemCount() == 3);
        }
        void apply(int index) throws Exception {
            edt(() -> { ((JComboBox<?>) find(frame, "workspace-company")).setSelectedIndex(index);
                ((JComboBox<?>) find(frame, "workspace-year")).setSelectedIndex(1);
                ((JButton) find(frame, "workspace-apply")).doClick(); return null; });
            int expected = index == 1 ? 71 : 72;
            await(() -> !workspace.isBusy() && workspace.selection().map(s -> s.company().id() == expected).orElse(false)
                    && find(frame, "workspace-budget") != null && button("budget-load").isEnabled());
        }
        void tab(String name) throws Exception {
            edt(() -> { ((JTabbedPane) find(frame, "workspace-documents")).setSelectedComponent(find(frame, name)); return null; });
        }
        JButton button(String name) { return (JButton) find(frame, name); }
        JLabel label(String name) { return (JLabel) find(frame, name); }
        JComboBox<?> choices() { return (JComboBox<?>) find(frame, "definitions-choices"); }
        void click(String name) throws Exception { edt(() -> { assertTrue(button(name).isEnabled()); button(name).doClick(); return null; }); }
        void loadDefinitions() throws Exception { click("definitions-load"); await(() -> button("definitions-create").isEnabled()); }
        void waitDefinitionSaved() throws Exception { await(() -> label("definitions-status").getText()
                .equals(bundle("normalized.accountingdefinitions.saved"))); }
        void dialog(String name, Consumer<JDialog> edit, int result) throws Exception {
            var acted = new AtomicBoolean(); var failure = new AtomicReference<Throwable>();
            var timer = edt(() -> {
                var t = new Timer(25, event -> {
                    for (var window : Window.getWindows()) {
                        if (!(window instanceof JDialog dialog) || !dialog.isShowing()) continue;
                        if (edit != null && find(dialog, "definitions-rows") == null) continue;
                        if (edit == null && !(dialog.getContentPane().getComponent(0) instanceof JOptionPane)) continue;
                        var pane = (JOptionPane) dialog.getContentPane().getComponent(0);
                        try { if (edit != null) edit.accept(dialog); acted.set(true); pane.setValue(result); }
                        catch (Throwable problem) { failure.set(problem); pane.setValue(JOptionPane.CANCEL_OPTION); }
                    }
                });
                t.start(); assertTrue(button(name).isEnabled()); button(name).doClick(); return t;
            });
            try { await(() -> acted.get() || failure.get() != null); assertNull(failure.get()); }
            finally { edt(() -> { timer.stop(); return null; }); }
        }
        public void close() throws Exception { edt(() -> { workspace.close(); frame.dispose(); return null; }); }
    }
    private static Component find(Container root, String name) {
        for (var child : root.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) { var result = find(container, name); if (result != null) return result; }
        }
        return null;
    }
    private static void await(Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < end) { if (edt(condition)) return; Thread.sleep(20); }
        fail("Timed out waiting for accounting setup GUI");
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action); SwingUtilities.invokeAndWait(task); return task.get();
    }
}
