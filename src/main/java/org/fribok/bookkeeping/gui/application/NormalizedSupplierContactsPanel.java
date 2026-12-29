package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierAddress;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierContact;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierDraft;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfile;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfileDetails;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.GridLayout;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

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
    private final JButton editProfile = new JButton(text("profile-edit"));
    private final JButton saveProfile = new JButton(text("profile-save"));
    private final JButton openImport = new JButton(text("import-open"));
    private final JButton previewImport = new JButton(text("import-preview"));
    private final JButton applyImport = new JButton(text("import-apply"));
    private final JButton chooseImportFile = new JButton(text("import-browse"));
    private final JTextField importFile = new JTextField(32);
    private final DefaultTableModel importRows = new DefaultTableModel(new Object[] {
        text("import-row"), text("number"), text("name"), text("import-outpayment"), text("import-result"),
        text("phone"), text("phone2"), text("email"), text("import-fax"), text("import-homepage"),
        text("profile-person"), text("import-registration"), text("import-customer-number"),
        text("import-bankgiro"), text("import-plusgiro"), text("profile-recipient"), text("profile-line1"),
        text("profile-line2"), text("profile-postal"), text("profile-city"), text("profile-country")
    }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private Selection.SupplierImportPreview reviewedImport;
    private boolean importing;
    private final Field profileName;
    private final Field contactPerson;
    private final Field recipient;
    private final Field line1;
    private final Field line2;
    private final Field postalCode;
    private final Field city;
    private final Field country;
    private SupplierProfile reviewedProfile;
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
        editProfile.setName("supplier-profile-edit");
        saveProfile.setName("supplier-profile-save");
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
        actions.add(editProfile);
        actions.add(saveProfile);
        actions.add(openImport);
        actions.add(applyImport);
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
        var profileForm = new JPanel(new GridLayout(8, 3, 8, 4));
        profileName = new Field(profileForm, "profile-name");
        contactPerson = new Field(profileForm, "profile-person");
        recipient = new Field(profileForm, "profile-recipient");
        line1 = new Field(profileForm, "profile-line1");
        line2 = new Field(profileForm, "profile-line2");
        postalCode = new Field(profileForm, "profile-postal");
        city = new Field(profileForm, "profile-city");
        country = new Field(profileForm, "profile-country");
        forms.add(new JScrollPane(profileForm), "profile");
        forms.add(importForm(), "import");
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
            if (!available() || creating || reviewedProfile != null) return;
            creating = true;
            status.setText(text("create-instructions"));
            controls();
            newNumber.requestFocusInWindow();
        });
        cancel.addActionListener(event -> {
            if (!available() || (!creating && reviewedProfile == null && !importing)) return;
            resetDraft();
            status.setText(text("instructions"));
            controls();
        });
        create.addActionListener(event -> create());
        editProfile.addActionListener(event -> loadProfile());
        saveProfile.addActionListener(event -> saveProfile());
        clear();
    }

    private JPanel importForm() {
        openImport.setName("supplier-import-open");
        previewImport.setName("supplier-import-preview");
        applyImport.setName("supplier-import-apply");
        importFile.setName("supplier-import-file");
        var label = new JLabel(text("import-file"));
        label.setLabelFor(importFile);
        var fileControls = new JPanel();
        fileControls.add(label);
        fileControls.add(importFile);
        fileControls.add(chooseImportFile);
        fileControls.add(previewImport);
        var table = new JTable(importRows);
        table.setName("supplier-import-rows");
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(160);
        table.getColumnModel().getColumn(3).setPreferredWidth(125);
        table.getColumnModel().getColumn(4).setPreferredWidth(370);
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.add(fileControls, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        importFile.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { changed(); }
            @Override public void removeUpdate(DocumentEvent event) { changed(); }
            @Override public void changedUpdate(DocumentEvent event) { changed(); }
            private void changed() {
                if (!importing) return;
                clearImportReview();
                status.setText(text("import-instructions"));
                controls();
            }
        });
        openImport.addActionListener(event -> {
            if (!available() || creating || reviewedProfile != null || importing) return;
            importing = true;
            status.setText(text("import-instructions"));
            controls();
        });
        chooseImportFile.addActionListener(event -> {
            if (!available() || !importing) return;
            var current = lease;
            var chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx)", "xlsx"));
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION
                    && current == lease && importing && available()) {
                importFile.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        previewImport.addActionListener(event -> previewImport());
        applyImport.addActionListener(event -> applyImport());
        return panel;
    }

    private void previewImport() {
        if (!available() || !importing || importFile.getText().isBlank()) return;
        clearImportReview();
        Path path;
        try {
            path = Path.of(importFile.getText());
        } catch (InvalidPathException failure) {
            status.setText(text("import-invalid-file"));
            controls();
            return;
        }
        var current = lease;
        run(current, () -> current.previewSupplierImport(path), preview -> {
            reviewedImport = preview;
            for (var entry : preview.entries()) {
                var row = entry.row();
                var draft = row.draft();
                var address = row.address();
                importRows.addRow(new Object[] {row.spreadsheetRow(), draft.number(), draft.name(),
                    entry.outpaymentNumber(), entry.error() == null ? text("import-ready") : entry.error(),
                    draft.phone(), draft.phone2(), draft.email(), row.fax(), row.homepage(), row.contact(),
                    row.registrationNumber(), row.ourCustomerNumber(), row.bankgiro(), row.plusgiro(),
                    address.recipient(), address.line1(), address.line2(), address.postalCode(), address.city(), address.country()});
            }
            status.setText(text(canApplyImport() ? "import-confirm" : "import-invalid-rows"));
        }, true);
    }

    private boolean canApplyImport() {
        return importing && reviewedImport != null && !reviewedImport.entries().isEmpty()
                && reviewedImport.entries().stream().noneMatch(entry -> entry.error() != null);
    }

    private void applyImport() {
        if (!available() || !canApplyImport()) return;
        var current = lease;
        var expected = reviewedImport;
        clearImportReview();
        run(current, () -> current.applySupplierImport(expected), count -> {
            resetDraft();
            clear();
            status.setText(MessageFormat.format(text("import-saved"), count));
        }, true);
    }

    private void clearImportReview() {
        reviewedImport = null;
        importRows.setRowCount(0);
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
        if (!available() || creating || reviewedProfile != null) return;
        var current = lease;
        clear();
        run(current, current::supplierContacts, contacts -> {
            contacts.forEach(contact -> choices.addItem(new Choice(contact)));
            status.setText(text(contacts.isEmpty() ? "empty" : "instructions"));
        });
    }

    private void save() {
        var expected = chosen();
        if (!available() || creating || reviewedProfile != null || expected == null) return;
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

    private void loadProfile() {
        var selected = chosen();
        if (!available() || creating || reviewedProfile != null || selected == null) return;
        var current = lease;
        run(current, () -> current.supplierProfile(selected.id()), result -> {
            if (result.isEmpty()) {
                clear();
                status.setText(text("stale"));
                return;
            }
            reviewedProfile = result.orElseThrow();
            var details = reviewedProfile.details();
            var address = details.address();
            profileName.set(details.name());
            contactPerson.set(details.contactPerson());
            recipient.set(address == null ? null : address.recipient());
            line1.set(address == null ? null : address.line1());
            line2.set(address == null ? null : address.line2());
            postalCode.set(address == null ? null : address.postalCode());
            city.set(address == null ? null : address.city());
            country.set(address == null ? null : address.country());
            status.setText(text("profile-instructions") + " " + reviewedProfile.number());
        });
    }

    private void saveProfile() {
        var expected = reviewedProfile;
        if (!available() || expected == null) return;
        var address = new SupplierAddress(recipient.value(), line1.value(), line2.value(),
                postalCode.value(), city.value(), country.value());
        var details = new SupplierProfileDetails(profileName.value(), contactPerson.value(),
                expected.details().address() == null && address.allMissing() ? null : address);
        if (!details.valid()) {
            status.setText(text("profile-invalid"));
            return;
        }
        var current = lease;
        run(current, () -> current.updateSupplierProfile(expected, details), saved -> {
            resetDraft();
            clear();
            status.setText(text(saved ? "profile-saved" : "stale"));
        });
    }

    private Field[] profileFields() {
        return new Field[] {profileName, contactPerson, recipient, line1, line2, postalCode, city, country};
    }

    private void resetDraft() {
        creating = false;
        importing = false;
        clearImportReview();
        importFile.setText("");
        reviewedProfile = null;
        for (var field : profileFields()) field.set(null);
        for (var field : new JTextField[] {newNumber, newName, newPhone, newPhone2, newEmail}) field.setText("");
    }

    private static String optional(JTextField field) {
        return field.getText().isEmpty() ? null : field.getText();
    }

    private <T> void run(Selection current, Callable<T> work, Consumer<T> success) {
        run(current, work, success, false);
    }

    private <T> void run(Selection current, Callable<T> work, Consumer<T> success, boolean importOperation) {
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
                    var cause = failure.getCause();
                    if (importOperation && (cause instanceof IllegalArgumentException
                            || cause instanceof se.swedsoft.bookkeeping.importexport.util.SSImportException)) {
                        clearImportReview();
                        status.setText(cause.getMessage());
                    } else {
                        resetDraft();
                        clear();
                        status.setText(text("failed"));
                    }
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
        boolean profile = reviewedProfile != null;
        boolean browsing = !creating && !profile && !importing;
        boolean editable = enabled && browsing && chosen() != null;
        cards.show(forms, importing ? "import" : profile ? "profile" : creating ? "create" : "contacts");
        openImport.setVisible(browsing);
        openImport.setEnabled(enabled && browsing);
        applyImport.setVisible(importing);
        applyImport.setEnabled(enabled && canApplyImport());
        previewImport.setEnabled(enabled && importing && !importFile.getText().isBlank());
        chooseImportFile.setEnabled(enabled && importing);
        importFile.setEnabled(enabled && importing);
        load.setVisible(browsing);
        choices.setVisible(browsing);
        save.setVisible(browsing);
        newSupplier.setVisible(browsing);
        editProfile.setVisible(browsing);
        saveProfile.setVisible(profile);
        create.setVisible(creating);
        cancel.setVisible(!browsing);
        load.setEnabled(enabled && browsing);
        choices.setEnabled(enabled && browsing && choices.getItemCount() > 1);
        save.setEnabled(editable);
        editProfile.setEnabled(editable);
        saveProfile.setEnabled(enabled && profile);
        newSupplier.setEnabled(enabled && browsing);
        create.setEnabled(enabled && creating);
        cancel.setEnabled(enabled && !browsing);
        for (var field : profileFields()) field.enable(enabled && profile);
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
