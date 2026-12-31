package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.stock.NormalizedInventoryCount.Draft;
import org.fribok.bookkeeping.service.stock.NormalizedInventoryCount.Line;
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

/** Reviews and confirms a physical count for several distinct articles. JDBC runs off the EDT. */
final class NormalizedInventoryCountPanel extends JPanel {
    private final JTextField date = new JTextField(10);
    private final JTextField article = new JTextField(16);
    private final JTextField counted = new JTextField(8);
    private final JTextField note = new JTextField(24);
    private final JButton addLine = new JButton(text("add"));
    private final JButton removeLine = new JButton(text("remove"));
    private final DefaultListModel<Line> lines = new DefaultListModel<>();
    private final JList<Line> rows = new JList<>(lines);
    private final JButton preview = new JButton(text("preview"));
    private final JButton confirm = new JButton(text("confirm"));
    private final JTextArea review = new JTextArea(5, 48);
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.InventoryCountPreview reviewed;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedInventoryCountPanel(Consumer<Selection> saved) {
        super(new BorderLayout(8, 8));
        setName("workspace-inventory-count");
        var inputs = new JPanel(new GridLayout(4, 2, 8, 4));
        field(inputs, "date", date);
        field(inputs, "article", article);
        field(inputs, "counted", counted);
        field(inputs, "note", note);
        add(inputs, BorderLayout.NORTH);
        review.setName("inventory-count-review");
        review.setEditable(false);
        review.setLineWrap(true);
        review.setWrapStyleWord(true);
        rows.setName("inventory-count-lines");
        rows.setVisibleRowCount(3);
        rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        rows.setCellRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                var line = (Line) value;
                var label = (JLabel) super.getListCellRendererComponent(list,
                        line.product() + ": " + line.counted(), index, selected, focus);
                label.putClientProperty("html.disable", true);
                return label;
            }
        });
        var center = new JPanel(new BorderLayout(8, 8));
        var basket = new JPanel(new BorderLayout());
        var lineActions = new JPanel();
        addLine.setName("inventory-count-add");
        removeLine.setName("inventory-count-remove");
        lineActions.add(addLine);
        lineActions.add(removeLine);
        basket.add(new JScrollPane(rows), BorderLayout.CENTER);
        basket.add(lineActions, BorderLayout.SOUTH);
        center.add(basket, BorderLayout.NORTH);
        center.add(new JScrollPane(review), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
        preview.setName("inventory-count-preview");
        confirm.setName("inventory-count-confirm");
        status.setName("inventory-count-status");
        var actions = new JPanel();
        actions.add(preview);
        actions.add(confirm);
        actions.add(status);
        add(actions, BorderLayout.SOUTH);
        var edits = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { invalidateReview(); }
            @Override public void removeUpdate(DocumentEvent event) { invalidateReview(); }
            @Override public void changedUpdate(DocumentEvent event) { invalidateReview(); }
        };
        for (var field : fields()) field.getDocument().addDocumentListener(edits);
        rows.addListSelectionListener(event -> controls());
        addLine.addActionListener(event -> {
            if (!available()) return;
            try {
                lines.addElement(inputLine());
                article.setText("");
                counted.setText("");
                invalidateReview();
            } catch (NumberFormatException error) {
                status.setText(text("invalid"));
            }
        });
        removeLine.addActionListener(event -> {
            if (!available() || rows.getSelectedIndex() < 0) return;
            lines.remove(rows.getSelectedIndex());
            invalidateReview();
        });
        preview.addActionListener(event -> {
            if (!available()) return;
            invalidateReview();
            try {
                var inputsToReview = new ArrayList<Line>();
                for (int i = 0; i < lines.size(); i++) inputsToReview.add(lines.get(i));
                if (!article.getText().isBlank() || !counted.getText().isBlank()) inputsToReview.add(inputLine());
                var draft = new Draft(LocalDate.parse(date.getText().strip()),
                        note.getText().isEmpty() ? null : note.getText(), inputsToReview);
                var current = lease;
                run(() -> current.previewInventoryCount(draft), result -> {
                    var data = result.value();
                    var summary = new StringBuilder(MessageFormat.format(text("header"), Integer.toString(data.number()),
                            draft.date(), current.company().name()));
                    for (var balance : data.balances()) {
                        summary.append("\n\n").append(MessageFormat.format(text("line"), balance.line().product(),
                                balance.description() == null ? "" : balance.description(), balance.onHand(),
                                balance.line().counted(), balance.change(), balance.reserved(), balance.ordered()));
                    }
                    review.setText(summary.toString());
                    review.setCaretPosition(0);
                    reviewed = result;
                    status.setText(text("ready"));
                });
            } catch (NumberFormatException | DateTimeParseException error) {
                status.setText(text("invalid"));
            }
        });
        confirm.addActionListener(event -> {
            if (!available() || reviewed == null) return;
            var current = lease;
            var expected = reviewed;
            invalidateReview();
            run(() -> current.createInventoryCount(expected), result -> {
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

    private Line inputLine() {
        if (article.getText().isBlank()) throw new NumberFormatException("Missing product");
        return new Line(article.getText().strip(), GuiNumbers.parseInteger(counted.getText()));
    }

    private void clearForm() {
        lines.clear();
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
        addLine.setEnabled(enabled);
        removeLine.setEnabled(enabled && rows.getSelectedIndex() >= 0);
        preview.setEnabled(enabled);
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

    private JTextField[] fields() { return new JTextField[] {date, article, counted, note}; }
    private static void field(JPanel panel, String key, JTextField input) {
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        input.setName("inventory-count-" + key);
        panel.add(label);
        panel.add(input);
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.inventorycount." + key); }
}
