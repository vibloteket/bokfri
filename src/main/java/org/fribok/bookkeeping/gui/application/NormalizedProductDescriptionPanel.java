package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductDescription;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;

/** Guarded editing of the base article description; JDBC work runs off the EDT. */
final class NormalizedProductDescriptionPanel extends JPanel {
    private record Choice(ProductDescription snapshot) {
        @Override public String toString() { return snapshot.id() + " : " + snapshot.number(); }
    }

    private final JComboBox<Choice> choices = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton save = new JButton(text("save"));
    private final JTextArea input = new JTextArea(5, 50);
    private final JCheckBox missing = new JCheckBox(text("missing"));
    private final JTextArea status = new JTextArea(2, 50);
    private Selection lease;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;
    private String displayed;

    NormalizedProductDescriptionPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-product-descriptions");
        choices.setName("product-description-choice");
        load.setName("product-description-load");
        save.setName("product-description-save");
        input.setName("product-description-input");
        missing.setName("product-description-missing");
        status.setName("product-description-status");
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        var actions = new JPanel();
        actions.add(load);
        actions.add(choices);
        actions.add(save);
        add(actions, BorderLayout.NORTH);
        var form = new JPanel(new BorderLayout());
        var label = new JLabel(text("description"));
        label.setLabelFor(input);
        form.add(label, BorderLayout.NORTH);
        form.add(new JScrollPane(input), BorderLayout.CENTER);
        form.add(missing, BorderLayout.SOUTH);
        add(form, BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);
        choices.addActionListener(event -> {
            var choice = (Choice) choices.getSelectedItem();
            String value = choice == null ? null : choice.snapshot().description();
            input.setText(value);
            displayed = input.getText();
            missing.setSelected(value == null);
            controls();
        });
        missing.addActionListener(event -> controls());
        load.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            choices.removeAllItems();
            run(current::productDescriptions, products -> {
                products.forEach(product -> choices.addItem(new Choice(product)));
                choices.setSelectedIndex(-1);
                status.setText(text(products.isEmpty() ? "empty" : "instructions"));
            });
        });
        save.addActionListener(event -> {
            if (!available() || !(choices.getSelectedItem() instanceof Choice choice)) return;
            var current = lease;
            var expected = choice.snapshot();
            // JTextArea can normalize line endings; preserve unchanged text exactly.
            String edited = input.getText();
            String value = missing.isSelected() ? null
                    : expected.description() != null && edited.equals(displayed) ? expected.description() : edited;
            run(() -> current.updateProductDescription(expected, value), saved -> {
                choices.removeAllItems();
                status.setText(text(saved ? "saved" : "stale"));
            });
        });
        replaceSelection(null);
    }

    void replaceSelection(Selection value) {
        revision++;
        lease = value;
        choices.removeAllItems();
        status.setText(value == null ? "" : text("instructions"));
        setBusy(false);
        controls();
    }

    boolean isBusy() { return busy; }
    void setHostAvailable(boolean value) { hostAvailable = value; controls(); }

    private boolean available() {
        return hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked();
    }

    private void controls() {
        boolean enabled = available();
        boolean editing = enabled && choices.getSelectedIndex() >= 0;
        load.setEnabled(enabled);
        choices.setEnabled(enabled && choices.getItemCount() > 0);
        save.setEnabled(editing);
        missing.setEnabled(editing);
        input.setEditable(editing && !missing.isSelected());
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private <T> void run(Callable<T> work, Consumer<T> success) {
        var current = lease;
        long request = ++revision;
        setBusy(true);
        controls();
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (revision != request || lease != current) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    choices.removeAllItems();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    if (failure.getCause() instanceof IllegalArgumentException invalid) {
                        status.setText(invalid.getMessage());
                    } else {
                        choices.removeAllItems();
                        status.setText(text("failed"));
                    }
                } finally {
                    setBusy(false);
                    controls();
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.productdescription." + key); }
}
