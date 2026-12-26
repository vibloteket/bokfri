package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.PaymentJournalPreview;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Explicit preview and posting for existing payments in the normalized workspace. */
final class NormalizedPaymentJournalPanel extends JPanel implements AutoCloseable {
    private record Choice(Direction direction) {
        @Override public String toString() { return text(direction == Direction.IN ? "incoming" : "outgoing"); }
    }

    private final JComboBox<Choice> direction = new JComboBox<>(new Choice[] {
        new Choice(Direction.IN), new Choice(Direction.OUT)
    });
    private final JTextField from = new JTextField();
    private final JTextField to = new JTextField();
    private final JButton preview = new JButton(text("preview"));
    private final JButton post = new JButton(text("post"));
    private final JTextArea status = new JTextArea(14, 70);
    private Selection selection;
    private PaymentJournalPreview token;
    private boolean busy;
    private boolean closed;
    private boolean hostAvailable = true;
    private long revision;

    NormalizedPaymentJournalPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-payment-journals");
        direction.setName("payment-journal-direction");
        from.setName("payment-journal-from");
        to.setName("payment-journal-to");
        preview.setName("payment-journal-preview");
        post.setName("payment-journal-post");
        status.setName("payment-journal-status");
        status.setEditable(false);
        var fields = new JPanel(new GridLayout(2, 3, 8, 8));
        fields.add(new JLabel(text("direction")));
        fields.add(new JLabel(text("from")));
        fields.add(new JLabel(text("to")));
        fields.add(direction);
        fields.add(from);
        fields.add(to);
        var actions = new JPanel();
        actions.add(preview);
        actions.add(post);
        add(fields, BorderLayout.NORTH);
        add(new JScrollPane(status));
        add(actions, BorderLayout.SOUTH);
        status.setText(text("instructions"));
        var edits = new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { invalidatePreview(); }
            public void removeUpdate(DocumentEvent event) { invalidatePreview(); }
            public void changedUpdate(DocumentEvent event) { invalidatePreview(); }
        };
        from.getDocument().addDocumentListener(edits);
        to.getDocument().addDocumentListener(edits);
        direction.addActionListener(event -> invalidatePreview());
        preview.addActionListener(event -> preview());
        post.addActionListener(event -> post());
        controls();
    }

    void replaceSelection(Selection value) {
        revision++;
        selection = value;
        token = null;
        from.setText("");
        to.setText("");
        setBusy(false);
        status.setText(text("instructions"));
        controls();
    }

    boolean isBusy() { return busy; }

    void setHostAvailable(boolean value) {
        hostAvailable = value;
        controls();
    }

    private void invalidatePreview() {
        if (token != null) status.setText(text("instructions"));
        token = null;
        controls();
    }

    private void preview() {
        if (!available()) return;
        try {
            var start = LocalDate.parse(from.getText().strip());
            var end = LocalDate.parse(to.getText().strip());
            var choice = (Choice) direction.getSelectedItem();
            var lease = selection;
            run(() -> lease.previewPaymentJournal(choice.direction(), start, end), value -> {
                token = value;
                var journal = value.journal();
                var summary = new StringBuilder(text("summary")).append(' ').append(journal.journalNumber())
                        .append('\n').append(journal.company()).append(" / ").append(journal.year())
                        .append(" | ").append(journal.from()).append(" – ").append(journal.to()).append('\n');
                for (var payment : journal.payments()) {
                    summary.append(payment.number()).append(" | ").append(payment.date()).append(" | ")
                            .append(oneLine(payment.text())).append('\n');
                }
                summary.append('\n').append(text("columns")).append('\n');
                for (var row : journal.rows()) {
                    summary.append(row.account()).append(" | ").append(oneLine(row.project())).append(" | ")
                            .append(oneLine(row.resultUnit())).append(" | ")
                            .append(row.debit() == null ? "" : row.debit().toPlainString()).append(" | ")
                            .append(row.credit() == null ? "" : row.credit().toPlainString()).append('\n');
                }
                status.setText(summary.toString());
            });
        } catch (DateTimeParseException failure) {
            invalidatePreview();
            status.setText(text("instructions"));
        }
    }

    private void post() {
        if (!available() || token == null) return;
        var accepted = token;
        var lease = selection;
        run(() -> lease.postPaymentJournal(accepted), posted ->
                status.setText(text("posted") + " " + posted.voucherNumber()));
    }

    private <T> void run(Callable<T> action, Consumer<T> success) {
        token = null;
        long request = ++revision;
        setBusy(true);
        status.setText(text("working"));
        controls();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                if (closed || request != revision) return;
                setBusy(false);
                try {
                    var result = get();
                    if (available()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    status.setText(text("failed") + " " + failure.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private boolean available() {
        return !closed && !busy && hostAvailable && selection != null
                && selection.isActive() && !selection.isBlocked();
    }

    private void controls() {
        boolean active = available();
        direction.setEnabled(active);
        from.setEnabled(active);
        to.setEnabled(active);
        preview.setEnabled(active && !from.getText().isBlank() && !to.getText().isBlank());
        post.setEnabled(active && token != null);
    }

    @Override public void close() {
        closed = true;
        revision++;
        token = null;
        selection = null;
        setBusy(false);
        controls();
    }

    private static String text(String key) { return SSBundle.getBundle().getString("normalized.paymentjournal." + key); }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ");
    }
}
