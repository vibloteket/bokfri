package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.CustomerContact;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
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
import javax.swing.SwingWorker;

/** Guarded company-scoped contact editor; JDBC work runs off the EDT. */
final class NormalizedCustomerContactsPanel extends JPanel {
    private record Choice(CustomerContact contact) {
        @Override public String toString() { return contact.id() + " : " + contact.number() + " / " + contact.name(); }
    }

    private static final class Field {
        private final JTextArea input = new JTextArea(2, 28);
        private final JCheckBox missing = new JCheckBox(text("missing"));
        private String original;
        private String displayed;

        Field(JPanel form, String name) {
            var label = new JLabel(text(name));
            label.setLabelFor(input);
            input.setName("customer-contact-" + name);
            missing.setName("customer-contact-" + name + "-missing");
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
    private final JTextArea status = new JTextArea(3, 60);
    private final Field phone;
    private final Field phone2;
    private final Field email;
    private Selection lease;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedCustomerContactsPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-customer-contacts");
        choices.setName("customer-contact-choice");
        load.setName("customer-contact-load");
        save.setName("customer-contact-save");
        status.setName("customer-contact-status");
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        var actions = new JPanel();
        actions.add(load);
        actions.add(choices);
        actions.add(save);
        add(actions, BorderLayout.NORTH);
        var fields = new JPanel(new GridLayout(3, 3, 8, 8));
        phone = new Field(fields, "phone");
        phone2 = new Field(fields, "phone2");
        email = new Field(fields, "email");
        add(fields, BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);
        choices.addActionListener(event -> {
            var choice = (Choice) choices.getSelectedItem();
            var contact = choice == null ? null : choice.contact();
            phone.set(contact == null ? null : contact.phone());
            phone2.set(contact == null ? null : contact.phone2());
            email.set(contact == null ? null : contact.email());
            controls();
        });
        load.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            run(current::customerContacts, rows -> {
                clear();
                rows.forEach(row -> choices.addItem(new Choice(row)));
                choices.setSelectedIndex(-1);
                status.setText(text(rows.isEmpty() ? "empty" : "instructions"));
            });
        });
        save.addActionListener(event -> {
            if (!available() || !(choices.getSelectedItem() instanceof Choice choice)) return;
            var current = lease;
            String first = phone.value(), second = phone2.value(), address = email.value();
            run(() -> current.updateCustomerContact(choice.contact(), first, second, address), saved -> {
                clear();
                status.setText(text(saved ? "saved" : "stale"));
            });
        });
        clear();
        controls();
    }

    private void clear() {
        choices.removeAllItems();
        phone.set(null);
        phone2.set(null);
        email.set(null);
    }

    void replaceSelection(Selection value) {
        revision++;
        lease = value;
        clear();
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
        for (var field : new Field[] {phone, phone2, email}) field.enable(editing);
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
                    clear();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    if (failure.getCause() instanceof IllegalArgumentException invalid) {
                        status.setText(invalid.getMessage());
                    } else {
                        clear();
                        status.setText(text("failed"));
                    }
                } finally {
                    setBusy(false);
                    controls();
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.customercontacts." + key); }
}
