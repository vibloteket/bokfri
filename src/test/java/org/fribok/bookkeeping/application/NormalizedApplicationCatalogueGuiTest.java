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
import java.util.function.Consumer;

import javax.swing.*;

import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("integration")
class NormalizedApplicationCatalogueGuiTest {
    @Test
    void explicitProjectAndSharedTermsStayScopedAndReferencedTermsCannotBeDeleted() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK);
                var h = new Host(owner)) {
            h.apply(1);
            h.kind(0);
            h.load();
            assertEquals(0, edt(() -> h.entries().getItemCount()));
            h.form("create", dialog -> {
                field(dialog, "key").setText("P1");
                field(dialog, "name").setText("Local project");
                field(dialog, "description").setText("Project note");
            });
            h.load();
            assertEquals(1, edt(() -> h.entries().getItemCount()));
            h.form("edit", dialog -> {
                assertFalse(field(dialog, "key").isEditable());
                ((JCheckBox) find(dialog, "catalogue-field-closed")).setSelected(true);
                field(dialog, "date").setText("2026-06-01");
            });
            assertEquals("1", f.value("SELECT COUNT(*) FROM project p JOIN company c ON c.id=p.company_id "
                    + "WHERE c.legacy_id=71 AND p.number='P1' AND p.concluded AND p.concluded_on=DATE '2026-06-01'"));
            h.apply(2);
            h.kind(0);
            h.load();
            assertEquals(0, edt(() -> h.entries().getItemCount()));
            h.kind(2);
            h.load();
            h.form("create", dialog -> {
                field(dialog, "key").setText("45");
                field(dialog, "description").setText("45 days");
            });
            h.apply(1);
            h.kind(2);
            h.load();
            assertEquals(1, edt(() -> h.entries().getItemCount()));
            assertTrue(edt(() -> h.entries().getItemAt(0).toString().contains("45")));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET payment_term_name='45' WHERE legacy_id=71");
            }
            f.anchor.commit();
            var before = f.snapshot();
            h.confirmRemoval();
            assertEquals(before, f.snapshot());
            assertEquals("1", f.value("SELECT COUNT(*) FROM payment_term WHERE name='45'"));
        }
    }

    private static JTextField field(Container root, String key) {
        return (JTextField) find(root, "catalogue-field-" + key);
    }

    private static final class Host implements AutoCloseable {
        final JFrame frame;
        final NormalizedDocumentWorkspace workspace;
        Host(NormalizedApplicationOwner owner) throws Exception {
            frame = edt(JFrame::new);
            workspace = edt(() -> {
                var value = new NormalizedDocumentWorkspace(frame, owner);
                frame.add(value); frame.setSize(1400, 1000); frame.setVisible(true); return value;
            });
            await(() -> !workspace.isBusy() && ((JComboBox<?>) find(frame, "workspace-company")).getItemCount() == 3);
        }
        void apply(int index) throws Exception {
            edt(() -> {
                ((JComboBox<?>) find(frame, "workspace-company")).setSelectedIndex(index);
                ((JComboBox<?>) find(frame, "workspace-year")).setSelectedIndex(1);
                ((JButton) find(frame, "workspace-apply")).doClick();
                return null;
            });
            int expected = index == 1 ? 71 : 72;
            await(() -> !workspace.isBusy() && workspace.selection().map(s -> s.company().id() == expected).orElse(false)
                    && find(frame, "workspace-catalogue") != null && button("load").isEnabled());
            edt(() -> { ((JTabbedPane) find(frame, "workspace-documents"))
                    .setSelectedComponent(find(frame, "workspace-catalogue")); return null; });
        }
        void kind(int index) throws Exception {
            edt(() -> { ((JComboBox<?>) find(frame, "catalogue-kind")).setSelectedIndex(index); return null; });
        }
        JComboBox<?> entries() { return (JComboBox<?>) find(frame, "catalogue-entries"); }
        JButton button(String name) { return (JButton) find(frame, "catalogue-" + name); }
        JLabel status() { return (JLabel) find(frame, "catalogue-status"); }
        void load() throws Exception {
            edt(() -> { assertTrue(button("load").isEnabled()); button("load").doClick(); return null; });
            await(() -> button("create").isEnabled());
        }
        void form(String action, Consumer<JDialog> edit) throws Exception {
            var acted = new AtomicBoolean(); var error = new AtomicReference<Throwable>();
            var timer = edt(() -> {
                var t = new Timer(25, event -> {
                    for (var window : Window.getWindows()) {
                        if (!(window instanceof JDialog dialog) || !dialog.isShowing()
                                || find(dialog, "catalogue-field-key") == null) continue;
                        var pane = (JOptionPane) dialog.getContentPane().getComponent(0);
                        try { edit.accept(dialog); acted.set(true); pane.setValue(JOptionPane.OK_OPTION); }
                        catch (Throwable failure) { error.set(failure); pane.setValue(JOptionPane.CANCEL_OPTION); }
                    }
                });
                t.start(); button(action).doClick(); return t;
            });
            try {
                await(() -> error.get() != null || (acted.get() && button("load").isEnabled() && !button("create").isEnabled()));
                assertNull(error.get());
            } finally { edt(() -> { timer.stop(); return null; }); }
        }
        void confirmRemoval() throws Exception {
            var acted = new AtomicBoolean();
            var timer = edt(() -> {
                var t = new Timer(25, event -> {
                    for (var window : Window.getWindows()) {
                        if (window instanceof JDialog dialog && dialog.isShowing()
                                && dialog.getContentPane().getComponent(0) instanceof JOptionPane pane) {
                            acted.set(true); pane.setValue(JOptionPane.OK_OPTION);
                        }
                    }
                });
                t.start(); button("remove").doClick(); return t;
            });
            try {
                await(() -> acted.get() && button("load").isEnabled() && status().getText().contains("används"));
            } finally { edt(() -> { timer.stop(); return null; }); }
        }
        public void close() throws Exception { edt(() -> { workspace.close(); frame.dispose(); return null; }); }
    }
    private static Component find(Container root, String name) {
        for (var child : root.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) {
                var found = find(container, name); if (found != null) return found;
            }
        }
        return null;
    }
    private static void await(Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < end) { if (edt(condition)) return; Thread.sleep(20); }
        fail("Timed out waiting for catalogue UI");
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action); SwingUtilities.invokeAndWait(task); return task.get();
    }
}
