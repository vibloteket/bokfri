package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedBudgetStore.Row;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Loads and explicitly confirms a year budget without posting. */
final class NormalizedBudgetPanel extends JPanel {
    private final JButton load = button("load");
    private final JButton add = button("add");
    private final JButton remove = button("remove");
    private final JButton save = button("save");
    private final JLabel status = new JLabel();
    private final DefaultTableModel rows = new DefaultTableModel(new Object[] {
            text("account"), text("start"), text("end"), text("amount")}, 0);
    private final JTable table = new JTable(rows);
    private Selection lease;
    private Selection.BudgetReview expected;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedBudgetPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-budget");
        status.setName("budget-status");
        table.setName("budget-rows");
        table.putClientProperty("terminateEditOnFocusLost", true);
        var actions = new JPanel();
        for (var button : new JButton[] {load, add, remove, save}) actions.add(button);
        add(actions, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        load.addActionListener(event -> {
            if (!available()) return;
            if (expected != null && !confirm("reload")) return;
            if (!available()) return;
            run(lease::budget, this::show);
        });
        add.addActionListener(event -> {
            if (!available() || expected == null || !finish()) return;
            var month = java.time.YearMonth.from(lease.year().from());
            rows.addRow(new Object[] {null, month.atDay(1), month.atEndOfMonth(), null});
        });
        remove.addActionListener(event -> {
            if (!available() || expected == null || table.getSelectedRow() < 0 || !finish()) return;
            rows.removeRow(table.getSelectedRow());
        });
        save.addActionListener(event -> save());
        table.getSelectionModel().addListSelectionListener(event -> controls());
        replaceSelection(null);
    }

    private void save() {
        if (!available() || expected == null || !finish()) return;
        var draft = new ArrayList<Row>();
        try {
            for (int i = 0; i < rows.getRowCount(); i++) {
                var cell = rows.getValueAt(i, 3);
                String raw = Objects.toString(cell, "");
                BigDecimal amount = cell instanceof BigDecimal exact ? exact : raw.isBlank() ? null : GuiNumbers.parse(raw);
                draft.add(new Row(Integer.parseInt(string(i, 0)), LocalDate.parse(string(i, 1)),
                        LocalDate.parse(string(i, 2)), amount));
            }
        } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
            status.setText(text("invalid"));
            return;
        }
        var current = lease;
        var reviewed = expected;
        if (!confirmed(java.text.MessageFormat.format(text("confirm"), current.company().name(),
                current.year().from(), current.year().to(), draft.size())) || !available()
                || current != lease || expected != reviewed) return;
        run(() -> current.saveBudget(reviewed, draft), result -> {
            show(result);
            status.setText(text("saved"));
        });
    }

    private boolean confirm(String key) { return confirmed(text(key)); }
    private boolean confirmed(String message) {
        return JOptionPane.showConfirmDialog(this, message, text("tab"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private String string(int row, int column) { return Objects.toString(rows.getValueAt(row, column), "").strip(); }
    private boolean finish() { return !table.isEditing() || table.getCellEditor().stopCellEditing(); }

    private void show(Selection.BudgetReview review) {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        rows.setRowCount(0);
        expected = review;
        if (review != null) for (var row : review.rows()) rows.addRow(new Object[] {
                row.account(), row.start(), row.end(), row.amount()});
        status.setText(text(review == null ? "instructions" : "loaded"));
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        show(null);
        setBusy(false);
    }

    void setHostAvailable(boolean enabled) { host = enabled; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        load.setEnabled(available());
        boolean editing = available() && expected != null;
        table.setEnabled(editing);
        add.setEnabled(editing);
        save.setEnabled(editing);
        remove.setEnabled(editing && table.getSelectedRow() >= 0);
    }
    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        controls();
        firePropertyChange("busy", before, value);
    }
    private <T> void run(Callable<T> read, Consumer<T> success) {
        long request = ++revision;
        var current = lease;
        status.setText(text("working"));
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return read.call(); }
            @Override protected void done() {
                if (request != revision || current != lease) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException error) {
                    status.setText(error.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }
    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("budget-" + key);
        return button;
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.budget." + key); }
}
