package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.*;

import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

@Tag("integration")
class NormalizedEmptyCompanyDeletionGuiTest {
    private static void empty(NormalizedApplicationOwnerTest.Fixture f) throws Exception {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("INSERT INTO company(legacy_id,name,corporate_id,vat_number) VALUES(73,'Empty company','ORG','VAT')");
        }
        f.anchor.commit();
    }
    @Test
    void explicitCancelAndConfirmationPreserveAnotherActiveCompany() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        assertEquals("Ta bort tomt företag", SSBundle.getBundle().getString("normalized.workspace.companydelete"));
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            empty(f);
            try (var h = new Host(owner)) {
                h.applyFirstCompany();
                var active = edt(() -> h.workspace.selection().orElseThrow());
                assertFalse(edt(() -> h.delete().isEnabled()));
                h.choose(73);
                await(() -> h.delete().isEnabled());
                var before = f.snapshot();
                h.confirm(JOptionPane.CANCEL_OPTION);
                assertEquals(before, f.snapshot());
                assertTrue(active.isActive());
                h.confirm(JOptionPane.OK_OPTION);
                await(() -> h.companies().getItemCount() == 3 && !h.workspace.isBusy());
                assertEquals("0", f.value("SELECT COUNT(*) FROM company WHERE legacy_id=73"));
                assertSame(active, edt(() -> h.workspace.selection().orElseThrow()));
                assertTrue(active.isActive());
                assertFalse(active.customers().documents().invoices().isEmpty());
            }
        }
    }
    @Test
    void changedSettingsBetweenReviewAndConfirmationDoNotDelete() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            empty(f);
            try (var h = new Host(owner)) {
                h.choose(73);
                await(() -> h.delete().isEnabled());
                SwingUtilities.invokeLater(() -> h.delete().doClick());
                var shown = new AtomicReference<JDialog>();
                await(() -> { for (Window w : Window.getWindows())
                    if (w instanceof JDialog d && d.isShowing() && d.getTitle().equals(
                            SSBundle.getBundle().getString("normalized.workspace.companydelete"))) shown.set(d);
                    return shown.get() != null; });
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE company SET phone='changed' WHERE legacy_id=73");
                }
                f.anchor.commit();
                var before = f.snapshot();
                edt(() -> { ((JOptionPane) shown.get().getContentPane().getComponent(0)).setValue(JOptionPane.OK_OPTION); return null; });
                await(() -> !h.workspace.isBusy() && h.status().getText().contains("kunde inte tas bort"));
                assertEquals(before, f.snapshot());
                assertEquals("1", f.value("SELECT COUNT(*) FROM company WHERE legacy_id=73"));
            }
        }
    }
    @Test
    void desktopPeriodLockNeedsConfirmationAndPreservesTheSelectedYear() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            empty(f);
            try (var h = new Host(owner)) {
                h.applyFirstCompany();
                var lease = edt(() -> h.workspace.selection().orElseThrow());
                var button = edt(() -> (JButton) find(h.frame, "workspace-posting-lock"));
                var before = f.snapshot();
                answerLock(button, JOptionPane.CANCEL_OPTION);
                assertEquals(before, f.snapshot());
                answerLock(button, JOptionPane.OK_OPTION);
                await(() -> !h.workspace.isBusy() && h.status().getText().contains("2026-03-31"));
                assertEquals(java.time.LocalDate.of(2026, 3, 31), lease.postingLockedThrough());
                assertSame(lease, edt(() -> h.workspace.selection().orElseThrow()));
                assertEquals("Operator", f.value("SELECT locked_by FROM posting_period_lock"));
            }
        }
    }

    private static void answerLock(JButton button, int answer) throws Exception {
        SwingUtilities.invokeLater(button::doClick);
        var dialog = new AtomicReference<JDialog>();
        await(() -> {
            for (Window w : Window.getWindows()) {
                if (w instanceof JDialog d && d.isShowing() && find(d, "posting-lock-through") != null) dialog.set(d);
            }
            return dialog.get() != null;
        });
        edt(() -> {
            var d = dialog.get();
            ((JTextField) find(d, "posting-lock-through")).setText("2026-03-31");
            ((JTextField) find(d, "posting-lock-actor")).setText("Operator");
            ((JOptionPane) d.getContentPane().getComponent(0)).setValue(answer);
            return null;
        });
    }

    private static final class Host implements AutoCloseable {
        final JFrame frame; final NormalizedDocumentWorkspace workspace;
        Host(NormalizedApplicationOwner owner) throws Exception {
            frame = edt(JFrame::new);
            workspace = edt(() -> { var w = new NormalizedDocumentWorkspace(frame, owner);
                frame.add(w); frame.setSize(1450, 1000); frame.setVisible(true); return w; });
            await(() -> !workspace.isBusy() && companies().getItemCount() == 4);
        }
        JComboBox<?> companies() { return (JComboBox<?>) find(frame, "workspace-company"); }
        JButton delete() { return (JButton) find(frame, "workspace-company-delete"); }
        JTextArea status() { return (JTextArea) find(frame, "workspace-status"); }
        void choose(int id) throws Exception {
            edt(() -> { for (int i = 1; i < companies().getItemCount(); i++) {
                    if (companies().getItemAt(i).toString().startsWith(id + " :")) {
                        companies().setSelectedIndex(i); return null;
                    }
                } throw new AssertionError("Company not found " + id); });
        }
        void applyFirstCompany() throws Exception {
            choose(71);
            edt(() -> { ((JComboBox<?>) find(frame, "workspace-year")).setSelectedIndex(1);
                ((JButton) find(frame, "workspace-apply")).doClick(); return null; });
            await(() -> !workspace.isBusy() && workspace.selection().map(s -> s.company().id() == 71).orElse(false));
        }
        void confirm(int response) throws Exception {
            var answered = new AtomicBoolean(); var failure = new AtomicReference<Throwable>();
            var timer = edt(() -> {
                var t = new Timer(25, event -> {
                    for (Window w : Window.getWindows()) {
                        if (!(w instanceof JDialog dialog) || !dialog.isShowing() || !dialog.getTitle().equals(
                                SSBundle.getBundle().getString("normalized.workspace.companydelete"))) continue;
                        try {
                            var pane = (JOptionPane) dialog.getContentPane().getComponent(0);
                            String text = String.valueOf(pane.getMessage());
                            assertTrue(text.contains("Empty company")); assertTrue(text.contains("ORG")); assertTrue(text.contains("VAT"));
                            answered.set(true); pane.setValue(response);
                        } catch (Throwable problem) { failure.set(problem); }
                    }
                });
                t.start(); delete().doClick(); return t;
            });
            try { await(() -> answered.get() || failure.get() != null); assertNull(failure.get()); }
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
        fail("Timed out waiting for empty company deletion GUI");
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action); SwingUtilities.invokeAndWait(task); return task.get();
    }
}
