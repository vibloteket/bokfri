package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedCatalogue.Entry;
import org.fribok.bookkeeping.dataformat.NormalizedCatalogue.Kind;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Edits company dimensions or explicitly selected shared lookup values. */
final class NormalizedCataloguePanel extends JPanel {
    private record Choice(Kind kind) {
        @Override public String toString() { return text(kind.name()); }
    }
    private record Item(Entry entry) {
        @Override public String toString() {
            return entry.key() + " — " + Objects.toString(entry.name(), Objects.toString(entry.description(), ""))
                    + (entry.closed() ? " (" + text("closed") + ")" : "");
        }
    }
    private final JComboBox<Choice> kinds = new JComboBox<>();
    private final JComboBox<Item> entries = new JComboBox<>();
    private final JButton load = button("load");
    private final JButton create = button("create");
    private final JButton edit = button("edit");
    private final JButton remove = button("remove");
    private final JLabel scope = new JLabel();
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.CatalogueReview review;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedCataloguePanel() {
        super(new BorderLayout());
        setName("workspace-catalogue");
        kinds.setName("catalogue-kind");
        entries.setName("catalogue-entries");
        scope.setName("catalogue-scope");
        status.setName("catalogue-status");
        for (var kind : Kind.values()) kinds.addItem(new Choice(kind));
        var actions = new JPanel();
        for (var item : new JComponent[] {kinds, load, entries, create, edit, remove}) actions.add(item);
        var header = new JPanel(new BorderLayout());
        header.add(scope, BorderLayout.NORTH);
        header.add(actions, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(status, BorderLayout.CENTER);
        kinds.addActionListener(event -> reset());
        entries.addActionListener(event -> controls());
        load.addActionListener(event -> { if (available()) load(); });
        create.addActionListener(event -> save(null, false));
        edit.addActionListener(event -> save((Item) entries.getSelectedItem(), false));
        remove.addActionListener(event -> save((Item) entries.getSelectedItem(), true));
        replaceSelection(null);
    }

    private Kind kind() { return ((Choice) kinds.getSelectedItem()).kind(); }
    private void load() {
        var current = lease;
        Kind selected = kind();
        run(() -> current.catalogue(selected), this::display);
    }
    private void display(Selection.CatalogueReview result) {
        review = result;
        var list = new DefaultComboBoxModel<Item>();
        result.entries().forEach(entry -> list.addElement(new Item(entry)));
        entries.setModel(list);
        status.setText(text("loaded"));
    }
    private void save(Item item, boolean deleting) {
        if (!available() || review == null || deleting && item == null) return;
        var current = lease;
        var expected = review;
        var kind = kind();
        var original = item == null ? null : item.entry();
        String notice = text(kind.companyOwned() ? "localchange" : "sharedchange");
        Entry draft = null;
        if (deleting) {
            if (JOptionPane.showConfirmDialog(this, notice + "\n" + original.key(), text("remove"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        } else {
            var id = new JTextField(original == null ? "" : original.key(), 25);
            id.setEditable(original == null);
            var name = new JTextField(original == null ? "" : original.name());
            var description = new JTextField(original == null ? "" : original.description());
            var closed = new JCheckBox(text("closed"), original != null && original.closed());
            closed.setName("catalogue-field-closed");
            var closeDate = new JTextField(original == null ? "" : Objects.toString(original.closedOn(), ""));
            var form = new JPanel(new GridLayout(0, 2));
            field(form, "key", id);
            if (kind.companyOwned()) field(form, "name", name);
            field(form, "description", description);
            if (kind == Kind.PROJECT) {
                form.add(closed);
                form.add(new JLabel());
                field(form, "date", closeDate);
            }
            if (JOptionPane.showConfirmDialog(this, new Object[] {notice, form}, text(item == null ? "create" : "edit"),
                    JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            try {
                draft = new Entry(id.getText().strip(), kind.companyOwned() ? optional(name) : null,
                        optional(description), closed.isSelected(), closeDate.getText().isBlank() ? null
                                : LocalDate.parse(closeDate.getText().strip()));
            } catch (DateTimeParseException invalid) {
                status.setText(text("date"));
                return;
            }
        }
        if (!available() || current != lease || expected != review || kind != kind()
                || item != null && item != entries.getSelectedItem()) return;
        Entry next = draft;
        run(() -> {
            current.saveCatalogue(expected, original, next);
            return true;
        }, saved -> {
            reset();
            status.setText(text("saved"));
        });
    }
    private static String optional(JTextField field) { return field.getText().isEmpty() ? null : field.getText(); }
    private static void field(JPanel panel, String key, JTextField input) {
        var label = new JLabel(text(key));
        input.setName("catalogue-field-" + key);
        label.setLabelFor(input);
        panel.add(label);
        panel.add(input);
    }
    private void reset() {
        review = null;
        entries.removeAllItems();
        scope.setText(text(kind().companyOwned() ? "localscope" : "sharedscope"));
        status.setText(text("instructions"));
        controls();
    }
    void replaceSelection(Selection next) { revision++; lease = next; reset(); setBusy(false); }
    void setHostAvailable(boolean value) { host = value; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        kinds.setEnabled(enabled);
        load.setEnabled(enabled);
        create.setEnabled(enabled && review != null);
        entries.setEnabled(enabled && entries.getItemCount() > 0);
        edit.setEnabled(enabled && entries.getSelectedItem() != null);
        remove.setEnabled(edit.isEnabled());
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
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException error) {
                    status.setText(error.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally { setBusy(false); }
            }
        }.execute();
    }
    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("catalogue-" + key);
        return button;
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.catalogue." + key); }
}
