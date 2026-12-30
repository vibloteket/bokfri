package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.stock.NormalizedOutboundDelivery.Draft;
import org.fribok.bookkeeping.service.stock.NormalizedOutboundDelivery.Line;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** A standalone outbound delivery; all database operations run off the EDT. */
final class NormalizedOutboundDeliveryPanel extends JPanel {
    private final JTextField date = new JTextField(10);
    private final JTextField note = new JTextField(24);
    private final JTextField product = new JTextField(14);
    private final JTextField quantity = new JTextField(6);
    private final JButton add = button("add");
    private final JButton remove = button("remove");
    private final JButton preview = button("preview");
    private final JButton confirm = button("confirm");
    private final DefaultListModel<Line> draft = new DefaultListModel<>();
    private final JList<Line> rows = new JList<>(draft);
    private final JTextArea review = new JTextArea(6, 50);
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.OutboundDeliveryPreview reviewed;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedOutboundDeliveryPanel(Consumer<Selection> saved) {
        super(new BorderLayout(8, 8));
        setName("workspace-outbound-delivery");
        var fields = new JPanel();
        field(fields, "date", date);
        field(fields, "note", note);
        var items = new JPanel();
        field(items, "product", product);
        field(items, "quantity", quantity);
        items.add(add);
        items.add(remove);
        var input = new JPanel(new GridLayout(2, 1));
        input.add(fields);
        input.add(items);
        add(input, BorderLayout.NORTH);
        rows.setName("dispatch-rows");
        rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        rows.setCellRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                var line = (Line) value;
                return super.getListCellRendererComponent(list, line.product() + " × " + line.quantity(), index, selected, focus);
            }
        });
        review.setName("dispatch-review");
        review.setEditable(false);
        var center = new JPanel(new GridLayout(2, 1, 0, 8));
        center.add(new JScrollPane(rows));
        center.add(new JScrollPane(review));
        add(center, BorderLayout.CENTER);
        var actions = new JPanel();
        actions.add(preview);
        actions.add(confirm);
        status.setName("dispatch-status");
        actions.add(status);
        add(actions, BorderLayout.SOUTH);

        var edits = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { invalidateReview(); }
            @Override public void removeUpdate(DocumentEvent event) { invalidateReview(); }
            @Override public void changedUpdate(DocumentEvent event) { invalidateReview(); }
        };
        for (var field : fields()) field.getDocument().addDocumentListener(edits);
        rows.addListSelectionListener(event -> controls());
        add.addActionListener(event -> {
            if (!available()) return;
            try {
                var number = product.getText();
                int count = GuiNumbers.parseInteger(quantity.getText());
                if (number.isBlank() || count <= 0) throw new IllegalArgumentException();
                draft.addElement(new Line(number, count));
                product.setText("");
                quantity.setText("");
                invalidateReview();
            } catch (IllegalArgumentException error) {
                status.setText(text("invalid-line"));
            }
        });
        remove.addActionListener(event -> {
            if (!available() || rows.getSelectedIndex() < 0) return;
            draft.remove(rows.getSelectedIndex());
            invalidateReview();
        });
        preview.addActionListener(event -> {
            if (!available() || draft.isEmpty()) return;
            invalidateReview();
            if (!product.getText().isBlank() || !quantity.getText().isBlank()) {
                status.setText(text("pending-line"));
                return;
            }
            try {
                var lines = new ArrayList<Line>();
                for (int i = 0; i < draft.size(); i++) lines.add(draft.get(i));
                var request = new Draft(LocalDate.parse(date.getText().strip()),
                        note.getText().isEmpty() ? null : note.getText(), lines);
                var current = lease;
                run(() -> current.previewOutboundDelivery(request), result -> {
                    var data = result.value();
                    var output = new StringBuilder(MessageFormat.format(text("review-header"),
                            Integer.toString(data.number()), data.draft().date(), current.company().name()));
                    for (var balance : data.balances()) {
                        output.append('\n').append(MessageFormat.format(text("review-line"), balance.product(),
                                balance.dispatch(), balance.onHand(), balance.reserved(), balance.available()));
                    }
                    reviewed = result;
                    review.setText(output.toString());
                    review.setCaretPosition(0);
                    status.setText(text("review-ready"));
                });
            } catch (DateTimeParseException error) {
                status.setText(text("invalid-date"));
            }
        });
        confirm.addActionListener(event -> {
            if (!available() || reviewed == null) return;
            var current = lease;
            var expected = reviewed;
            invalidateReview();
            run(() -> current.createOutboundDelivery(expected), result -> {
                clearForm();
                saved.accept(current);
                status.setText(MessageFormat.format(text("saved"), Integer.toString(result.number())));
            });
        });
        replaceSelection(null);
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        clearForm();
        setBusy(false);
    }

    private void clearForm() {
        draft.clear();
        for (var field : fields()) field.setText("");
        invalidateReview();
    }

    private void invalidateReview() {
        reviewed = null;
        review.setText("");
        status.setText(text("instructions"));
        controls();
    }

    boolean isBusy() { return busy; }
    void setHostAvailable(boolean value) { hostAvailable = value; controls(); }
    private boolean available() { return hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        for (var field : fields()) field.setEnabled(enabled);
        rows.setEnabled(enabled);
        add.setEnabled(enabled);
        remove.setEnabled(enabled && rows.getSelectedIndex() >= 0);
        preview.setEnabled(enabled && !draft.isEmpty());
        confirm.setEnabled(enabled && reviewed != null);
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        controls();
        firePropertyChange("busy", before, value);
    }

    private <T> void run(Callable<T> work, Consumer<T> success) {
        var current = lease;
        long request = ++revision;
        status.setText(text("working"));
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (revision != request || lease != current) return;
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

    private JTextField[] fields() { return new JTextField[] {date, note, product, quantity}; }
    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("dispatch-" + key);
        return button;
    }
    private static void field(JPanel panel, String key, JTextField input) {
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        input.setName("dispatch-" + key);
        panel.add(label);
        panel.add(input);
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.dispatch." + key); }
}
