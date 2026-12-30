package org.fribok.bookkeeping.gui.supplierinvoice;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Previews and reserves an unbooked credit; posting is an explicit supplier credit journal. */
final class SupplierCreditCreationDialog extends JDialog {
    private final JTextField date = new JTextField(18);
    private final JTextField amount = new JTextField(18);
    private final JButton preview = new JButton(text("preview"));
    private final JButton save = new JButton(text("save"));
    private final JTextArea status = new JTextArea(5, 42);
    private final SupplierDocumentGuiSession session;
    private SupplierDocumentGuiSession.CreditPreview token;
    private boolean busy;
    private boolean invalid;

    SupplierCreditCreationDialog(JFrame frame, SupplierDocumentGuiSession session, long source, Runnable saved) {
        super(frame, text("open"), true);
        this.session = session;
        setName("supplier-credit-creation");
        date.setName("supplier-create-credit-date");
        amount.setName("supplier-create-credit-amount");
        preview.setName("supplier-create-credit-preview");
        save.setName("supplier-create-credit-save");
        status.setName("supplier-create-credit-status");
        status.setEditable(false);
        var form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel(text("date")));
        form.add(date);
        form.add(new JLabel(text("amount")));
        form.add(amount);
        form.add(new JLabel(text("scope")));
        form.add(new JLabel(session.companyId() + " / " + session.yearId() + " / " + source));
        var actions = new JPanel();
        actions.add(preview);
        actions.add(save);
        add(form, BorderLayout.NORTH);
        add(new JScrollPane(status));
        add(actions, BorderLayout.SOUTH);
        var edits = new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { invalidatePreview(); }
            public void removeUpdate(DocumentEvent event) { invalidatePreview(); }
            public void changedUpdate(DocumentEvent event) { invalidatePreview(); }
        };
        date.getDocument().addDocumentListener(edits);
        amount.getDocument().addDocumentListener(edits);
        preview.addActionListener(event -> {
            try {
                var day = LocalDate.parse(date.getText().strip());
                var input = amount.getText().strip();
                var value = input.isEmpty() ? null : GuiNumbers.parse(input, 2);
                run(() -> session.previewCredit(source, day, value), result -> {
                    token = result;
                    var summary = result.summary();
                    status.setText(text("source") + " " + summary.sourceNumber() + "\n"
                            + text("balance") + " " + money(summary.balance()) + "\n"
                            + text("credit") + " " + summary.creditNumber() + ": " + money(summary.amount()));
                });
            } catch (DateTimeParseException | NumberFormatException badInput) {
                invalidatePreview();
                status.setText(text("invalid"));
            }
        });
        save.addActionListener(event -> {
            var accepted = token;
            if (accepted == null) return;
            run(() -> { session.createCredit(accepted); return null; }, result -> {
                dispose();
                saved.run();
            });
        });
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        controls();
        pack();
        setLocationRelativeTo(frame);
    }

    void invalidateSelection() {
        invalid = true;
        invalidatePreview();
        if (!busy) dispose();
    }

    private void invalidatePreview() {
        if (token != null) status.setText("");
        token = null;
        controls();
    }

    private <T> void run(Callable<T> work, Consumer<T> success) {
        if (busy || invalid || !session.isActive() || session.isBlocked()) return;
        token = null;
        busy = true;
        status.setText(text("working"));
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        controls();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                busy = false;
                if (invalid || !isDisplayable() || !session.isActive()) {
                    dispose();
                    return;
                }
                setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                try {
                    var result = get();
                    if (isDisplayable() && session.isActive()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    dispose();
                } catch (ExecutionException failure) {
                    status.setText(session.isBlocked() ? text("unknown")
                            : text("failed") + " " + failure.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void controls() {
        boolean enabled = !busy && !invalid && session.isActive() && !session.isBlocked();
        date.setEnabled(enabled);
        amount.setEnabled(enabled);
        preview.setEnabled(enabled && !date.getText().isBlank());
        save.setEnabled(enabled && token != null);
    }

    private static String money(BigDecimal value) { return GuiNumbers.display(value); }
    static String text(String key) { return SSBundle.getBundle().getString("supplier.createcredit." + key); }
}
