package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Company-independent catalogue with explicit selected-year lease and stale-template guards. */
final class NormalizedPlanCataloguePanel extends JPanel {
    private record Choice(Plan plan) {
        @Override public String toString() {
            return plan.id() + " — " + Objects.toString(plan.name(), "") + " (" + plan.accounts().size() + ")";
        }
    }
    private final JComboBox<Choice> plans = new JComboBox<>();
    private final JButton load = button("load");
    private final JButton copy = button("copy");
    private final JButton rename = button("rename");
    private final JButton delete = button("delete");
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.PlanCatalogueReview review;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedPlanCataloguePanel() {
        super(new BorderLayout());
        setName("workspace-plan-catalogue");
        plans.setName("plan-catalogue-choice");
        plans.setRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                var label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                label.putClientProperty("html.disable", true);
                return label;
            }
        });
        var actions = new JPanel();
        for (var item : new JComponent[] {load, plans, copy, rename, delete}) actions.add(item);
        var top = new JPanel(new BorderLayout());
        top.add(new JLabel(text("scope")), BorderLayout.NORTH);
        top.add(actions, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(status, BorderLayout.CENTER);
        plans.addActionListener(event -> controls());
        load.addActionListener(event -> {
            if (available()) run(lease::planCatalogue, result -> {
                review = result;
                plans.removeAllItems();
                result.plans().forEach(plan -> plans.addItem(new Choice(plan)));
                status.setText(text("loaded"));
            });
        });
        copy.addActionListener(event -> change("copy"));
        rename.addActionListener(event -> change("rename"));
        delete.addActionListener(event -> change("delete"));
        replaceSelection(null);
    }

    private void change(String action) {
        if (!available() || review == null || !(plans.getSelectedItem() instanceof Choice choice)) return;
        var current = lease;
        var expected = review;
        String name = null;
        if ("delete".equals(action)) {
            if (JOptionPane.showConfirmDialog(this, text("deletewarning") + "\n" + choice,
                    text("delete"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        } else {
            var input = new JTextField("copy".equals(action) ? "" : choice.plan().name(), 28);
            if (JOptionPane.showConfirmDialog(this, new Object[] {text("scope"), text("name"), input}, text(action),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            name = input.getText().strip();
        }
        if (!available() || current != lease || expected != review || plans.getSelectedItem() != choice) return;
        var proposed = name;
        run(() -> {
            if ("copy".equals(action)) current.copyPlanTemplate(expected, choice.plan(), proposed);
            else current.changePlanTemplate(expected, choice.plan(), proposed);
            return true;
        }, saved -> {
            review = null;
            plans.removeAllItems();
            status.setText(text("saved"));
        });
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        review = null;
        plans.removeAllItems();
        status.setText(text("instructions"));
        setBusy(false);
    }
    void setHostAvailable(boolean value) { host = value; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        load.setEnabled(enabled);
        plans.setEnabled(enabled && plans.getItemCount() > 0);
        for (var button : new JButton[] {copy, rename, delete}) {
            button.setEnabled(enabled && review != null && plans.getSelectedItem() != null);
        }
    }
    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        controls();
        firePropertyChange("busy", before, value);
    }
    private <T> void run(Callable<T> work, Consumer<T> success) {
        long request = ++revision;
        var current = lease;
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (request != revision || current != lease) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException failed) {
                    status.setText(failed.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally { setBusy(false); }
            }
        }.execute();
    }
    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("plan-catalogue-" + key);
        return button;
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.plancatalogue." + key); }
}
