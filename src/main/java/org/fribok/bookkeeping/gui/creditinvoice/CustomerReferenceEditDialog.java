package org.fribok.bookkeeping.gui.creditinvoice;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.State;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Values;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Explicit draft-only text review and confirmation, with all database work off the EDT. */
public final class CustomerReferenceEditDialog extends JDialog {
    private final CustomerReferenceEditAdapter adapter;
    private final Consumer<State> committed;
    private final JTextArea[] values = {new JTextArea(2, 32), new JTextArea(2, 32),
            new JTextArea(2, 32), new JTextArea(4, 32)};
    private final JCheckBox[] missing = {new JCheckBox(text("missing")), new JCheckBox(text("missing")),
            new JCheckBox(text("missing")), new JCheckBox(text("missing"))};
    private final JButton reload = new JButton(text("reload")), preview = new JButton(text("preview")),
            save = new JButton(text("save")), cancel = new JButton(text("cancel"));
    private final JCheckBox confirm = new JCheckBox(text("confirm"));
    private final JTextArea status = new JTextArea(8, 76);
    private CustomerReferenceEditAdapter.Loaded loaded;
    private CustomerReferenceEditAdapter.Preview reviewed;
    private boolean busy, invalid, updating;
    private long revision;

    public CustomerReferenceEditDialog(JFrame owner, CustomerReferenceEditAdapter adapter, Consumer<State> committed) {
        super(owner, text("title"), true);
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Reference editor requires EDT");
        this.adapter = java.util.Objects.requireNonNull(adapter);
        this.committed = java.util.Objects.requireNonNull(committed);
        setName("customer-reference-edit");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        var fields = new JPanel(new GridLayout(4, 3, 5, 5));
        String[] keys = {"our", "customer", "order", "note"};
        DocumentListener changes = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { changed(); }
            public void removeUpdate(DocumentEvent e) { changed(); }
            public void changedUpdate(DocumentEvent e) { changed(); }
        };
        for (int i = 0; i < values.length; i++) {
            var label = new JLabel(text(keys[i]));
            label.setLabelFor(values[i]);
            values[i].setName("reference-" + keys[i]);
            missing[i].setName("reference-" + keys[i] + "-missing");
            values[i].getDocument().addDocumentListener(changes);
            missing[i].addActionListener(event -> changed());
            fields.add(label); fields.add(new JScrollPane(values[i])); fields.add(missing[i]);
        }
        status.setName("reference-status"); status.setEditable(false); status.setLineWrap(true); status.setWrapStyleWord(true);
        reload.setName("reference-reload"); preview.setName("reference-preview"); save.setName("reference-save");
        cancel.setName("reference-cancel"); confirm.setName("reference-confirm");
        var actions = new JPanel();
        actions.add(reload); actions.add(preview); actions.add(confirm); actions.add(save); actions.add(cancel);
        add(new JLabel(text("warning")), BorderLayout.NORTH);
        var body = new JPanel(new BorderLayout()); body.add(fields, BorderLayout.NORTH); body.add(new JScrollPane(status));
        add(body); add(actions, BorderLayout.SOUTH);
        reload.addActionListener(event -> load());
        preview.addActionListener(event -> preview());
        confirm.addActionListener(event -> controls());
        save.addActionListener(event -> save());
        cancel.addActionListener(event -> { if (!busy) dispose(); });
        addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { if (!busy) dispose(); } });
        load(); pack(); setLocationRelativeTo(owner);
    }

    public void invalidateSelection() {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Reference editor requires EDT");
        invalid = true; revision++; controls(); if (!busy) dispose();
    }
    private void changed() {
        if (updating) return;
        revision++; reviewed = null; confirm.setSelected(false); controls();
    }
    private Values input() {
        return new Values(missing[0].isSelected() ? null : values[0].getText(),
                missing[1].isSelected() ? null : values[1].getText(),
                missing[2].isSelected() ? null : values[2].getText(),
                missing[3].isSelected() ? null : values[3].getText());
    }
    private void display(Values input) {
        String[] items = {input.ourContact(), input.customerContact(), input.customerOrder(), input.invoiceText()};
        updating = true;
        try {
            for (int i = 0; i < items.length; i++) {
                missing[i].setSelected(items[i] == null); values[i].setText(items[i] == null ? "" : items[i]);
            }
        } finally { updating = false; }
    }
    private void load() {
        if (busy || invalid || adapter.isBlocked()) return;
        loaded = null; reviewed = null; confirm.setSelected(false); long request = ++revision;
        run(() -> adapter.load(), result -> {
            if (request != revision) return;
            loaded = result; display(result.state().references());
            status.setText(target(result.state()) + "\n" + text("ready"));
        });
    }
    private void preview() {
        if (busy || invalid || loaded == null || adapter.isBlocked()) return;
        var source = loaded; var draft = input(); long request = ++revision;
        reviewed = null; confirm.setSelected(false);
        run(() -> adapter.preview(source, draft), result -> {
            if (request != revision) return;
            reviewed = result;
            var before = result.before().references(); var after = result.after();
            status.setText(target(result.before()) + "\n" + text("review") + "\n" + text("our") + ": " + literal(before.ourContact()) + " -> " + literal(after.ourContact())
                    + "\n" + text("customer") + ": " + literal(before.customerContact()) + " -> " + literal(after.customerContact())
                    + "\n" + text("order") + ": " + literal(before.customerOrder()) + " -> " + literal(after.customerOrder())
                    + "\n" + text("note") + ": " + literal(before.invoiceText()) + " -> " + literal(after.invoiceText()));
            status.setCaretPosition(0);
        });
    }
    private void save() {
        if (busy || invalid || reviewed == null || !confirm.isSelected() || adapter.isBlocked()) return;
        var accepted = reviewed;
        run(() -> adapter.save(accepted), result -> {
            try { committed.accept(result); }
            catch (RuntimeException notification) {
                org.slf4j.LoggerFactory.getLogger(CustomerReferenceEditDialog.class)
                        .warn("Reference change committed but refresh failed; do not retry", notification);
            } finally { dispose(); }
        });
    }
    private <T> void run(java.util.concurrent.Callable<T> work, Consumer<T> success) {
        busy = true; controls();
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception { return work.call(); }
            protected void done() {
                busy = false;
                if (invalid) { dispose(); return; }
                try { success.accept(get()); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); status.setText(text("failed")); }
                catch (ExecutionException error) {
                    reviewed = null; confirm.setSelected(false);
                    status.setText(adapter.isBlocked() ? text("uncertain") : text("failed") + " " + error.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }
    private void controls() {
        boolean enabled = !busy && !invalid && !adapter.isBlocked();
        for (int i = 0; i < values.length; i++) {
            missing[i].setEnabled(enabled && loaded != null);
            values[i].setEnabled(enabled && loaded != null && !missing[i].isSelected());
        }
        reload.setEnabled(enabled); preview.setEnabled(enabled && loaded != null);
        confirm.setEnabled(enabled && reviewed != null);
        save.setEnabled(enabled && reviewed != null && confirm.isSelected());
        cancel.setEnabled(!busy);
    }
    private static String target(State state) {
        return state.kind() + " | id=" + state.id() + " | nr=" + state.number() + " | " + state.date()
                + " | company=" + state.company() + " | year=" + state.year() + " (" + state.yearFrom()
                + " – " + state.yearTo() + ")\n" + text("targetcustomer") + " "
                + literal(state.customerNumber()) + " / " + literal(state.customerName())
                + " | " + text("targetcredited") + " " + state.creditedInvoice();
    }
    private static String literal(String value) {
        return value == null ? "<NULL>" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }
    private static String text(String key) { return SSBundle.getBundle().getString("customer.references." + key); }
}
