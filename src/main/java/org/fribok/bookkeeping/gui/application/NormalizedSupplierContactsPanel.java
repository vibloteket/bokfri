package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierContact;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierDraft;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.GridLayout;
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
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/** Guarded, company-scoped supplier creation and contact editing. Storage work runs off the EDT. */
final class NormalizedSupplierContactsPanel extends JPanel {
    private record Choice(SupplierContact contact) {
        @Override
        public String toString() {
            return contact == null ? text("choose")
                    : contact.id() + " : " + contact.number() + " / " + contact.name();
        }
    }

    private static final class Field {
        private final JTextArea input = new JTextArea(2, 28);
        private final JCheckBox missing = new JCheckBox(text("missing"));
        private String original;
        private String displayed;

        Field(JPanel form, String name) {
            var label = new JLabel(text(name));
            label.setLabelFor(input);
            input.setName("supplier-contact-" + name);
            missing.setName("supplier-contact-" + name + "-missing");
            missing.addActionListener(event -> input.setEditable(missing.isEnabled() && !missing.isSelected()));
            form.add(label);
            form.add(new JScrollPane(input));
            form.add(missing);
        }

        void set(String value) {
            original = value;
            input.setText(value);
            displayed = input.getText();
            missing.setSelected(value == null);
        }

        String value() {
            if (missing.isSelected()) return null;
            String edited = input.getText();
            // Preserve unchanged historical text even if Swing normalizes its line endings.
            return original != null && displayed.equals(edited) ? original : edited;
        }

        void enable(boolean enabled) {
            missing.setEnabled(enabled);
            input.setEditable(enabled && !missing.isSelected());
        }
    }

    private final JComboBox<Choice> choices = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton save = new JButton(text("save"));
    private final JButton newSupplier = new JButton(text("new"));
    private final JButton create = new JButton(text("create"));
    private final JButton cancel = new JButton(text("cancel"));
    private final CardLayout cards = new CardLayout();
    private final JPanel forms = new JPanel(cards);
    private final JTextArea status = new JTextArea(3, 60);
    private final JTextField newNumber;
    private final JTextField newName;
    private final JTextField newPhone;
    private final JTextField newPhone2;
    private final JTextField newEmail;
    private final Field phone;
    private final Field phone2;
    private final Field email;
    private Selection lease;
    private boolean hostAvailable;
    private boolean creating;
    private boolean busy;
    private boolean closed;
    private long revision;

    NormalizedSupplierContactsPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-supplier-contacts");
        choices.setName("supplier-contact-choice");
        load.setName("supplier-contact-load");
        save.setName("supplier-contact-save");
        newSupplier.setName("supplier-new");
        create.setName("supplier-create");
        cancel.setName("supplier-create-cancel");
        status.setName("supplier-contact-status");
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        var actions = new JPanel();
        actions.add(load);
        actions.add(choices);
        actions.add(save);
        actions.add(newSupplier);
        actions.add(create);
        actions.add(cancel);
        add(actions, BorderLayout.NORTH);
        var form = new JPanel(new GridLayout(3, 3, 8, 8));
        phone = new Field(form, "phone");
        phone2 = new Field(form, "phone2");
        email = new Field(form, "email");
        forms.add(form, "contacts");
        var creation = new JPanel(new BorderLayout());
        var fields = new JPanel(new GridLayout(5, 2, 8, 8));
        newNumber = createField(fields, "number");
        newName = createField(fields, "name");
        newPhone = createField(fields, "phone");
        newPhone2 = createField(fields, "phone2");
        newEmail = createField(fields, "email");
        creation.add(fields, BorderLayout.NORTH);
        forms.add(creation, "create");
        add(forms, BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);
        choices.addActionListener(event -> {
            var contact = chosen();
            phone.set(contact == null ? null : contact.phone());
            phone2.set(contact == null ? null : contact.phone2());
            email.set(contact == null ? null : contact.email());
            controls();
        });
        load.addActionListener(event -> load());
        save.addActionListener(event -> save());
        newSupplier.addActionListener(event -> {
            if (!available() || creating) return;
            creating = true;
            status.setText(text("create-instructions"));
            controls();
            newNumber.requestFocusInWindow();
        });
        cancel.addActionListener(event -> {
            if (!available() || !creating) return;
            resetDraft();
            status.setText(text("instructions"));
            controls();
        });
        create.addActionListener(event -> create());
        clear();
    }

    private static JTextField createField(JPanel fields, String key) {
        var input = new JTextField(28);
        input.setName("supplier-create-" + key);
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        fields.add(label);
        fields.add(input);
        return input;
    }

    void replaceSelection(Selection value) {
        if (closed) return;
        revision++;
        lease = value;
        resetDraft();
        clear();
        status.setText(text("instructions"));
        setBusy(false);
        controls();
    }

    void close() {
        closed = true;
        revision++;
        lease = null;
        resetDraft();
        clear();
        status.setText("");
        setBusy(false);
        controls();
    }

    boolean isBusy() {
        return busy;
    }

    void setHostAvailable(boolean value) {
        hostAvailable = value;
        controls();
    }

    private SupplierContact chosen() {
        var choice = (Choice) choices.getSelectedItem();
        return choice == null ? null : choice.contact();
    }

    private void clear() {
        choices.removeAllItems();
        choices.addItem(new Choice(null));
    }

    private void load() {
        if (!available() || creating) return;
        var current = lease;
        clear();
        run(current, current::supplierContacts, contacts -> {
            contacts.forEach(contact -> choices.addItem(new Choice(contact)));
            status.setText(text(contacts.isEmpty() ? "empty" : "instructions"));
        });
    }

    private void save() {
        var expected = chosen();
        if (!available() || creating || expected == null) return;
        var current = lease;
        var newPhone = phone.value();
        var newPhone2 = phone2.value();
        var newEmail = email.value();
        run(current, () -> current.updateSupplierContact(expected, newPhone, newPhone2, newEmail), saved -> {
            // Require a fresh read before another save, including after a stale conflict.
            clear();
            status.setText(text(saved ? "saved" : "stale"));
        });
    }

    private void create() {
        if (!available() || !creating) return;
        var draft = new SupplierDraft(newNumber.getText(), newName.getText(),
                optional(newPhone), optional(newPhone2), optional(newEmail));
        if (!draft.valid()) {
            status.setText(text("invalid-draft"));
            return;
        }
        var current = lease;
        run(current, () -> current.createSupplier(draft), result -> {
            if (result.isEmpty()) {
                status.setText(text("number-in-use"));
                newNumber.requestFocusInWindow();
                return;
            }
            resetDraft();
            clear();
            choices.addItem(new Choice(result.orElseThrow()));
            choices.setSelectedIndex(1);
            status.setText(text("created"));
        });
    }

    private void resetDraft() {
        creating = false;
        for (var field : new JTextField[] {newNumber, newName, newPhone, newPhone2, newEmail}) field.setText("");
    }

    private static String optional(JTextField field) {
        return field.getText().isEmpty() ? null : field.getText();
    }

    private <T> void run(Selection current, Callable<T> work, Consumer<T> success) {
        long request = ++revision;
        setBusy(true);
        controls();
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                if (closed || revision != request || lease != current) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    resetDraft();
                    clear();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    resetDraft();
                    clear();
                    status.setText(text("failed"));
                } finally {
                    // The host checks uncertainty before enabling controls again.
                    setBusy(false);
                    controls();
                }
            }
        }.execute();
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private boolean available() {
        return !closed && !busy && hostAvailable && lease != null && lease.isActive() && !lease.isBlocked();
    }

    private void controls() {
        boolean enabled = available();
        boolean editable = enabled && !creating && chosen() != null;
        cards.show(forms, creating ? "create" : "contacts");
        load.setVisible(!creating);
        choices.setVisible(!creating);
        save.setVisible(!creating);
        newSupplier.setVisible(!creating);
        create.setVisible(creating);
        cancel.setVisible(creating);
        load.setEnabled(enabled && !creating);
        choices.setEnabled(enabled && !creating && choices.getItemCount() > 1);
        save.setEnabled(editable);
        newSupplier.setEnabled(enabled && !creating);
        create.setEnabled(enabled && creating);
        cancel.setEnabled(enabled && creating);
        for (var field : new JTextField[] {newNumber, newName, newPhone, newPhone2, newEmail}) {
            field.setEnabled(enabled && creating);
        }
        phone.enable(editable);
        phone2.enable(editable);
        email.enable(editable);
    }

    static String text(String key) {
        return SSBundle.getBundle().getString("normalized.suppliercontacts." + key);
    }
}
