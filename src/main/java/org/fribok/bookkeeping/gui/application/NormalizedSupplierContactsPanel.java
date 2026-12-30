package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.SupplierSettingsReview;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierAddress;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierContact;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierDraft;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfile;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfileDetails;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierSettings;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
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

/** Guarded, company-scoped supplier register. Storage work runs off the EDT. */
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

    private static final class SettingChoice {
        private record Option(String value) {
            // Prefix stored text so a lookup key cannot be interpreted as Swing HTML.
            @Override public String toString() { return value == null ? text("missing") : " " + value; }
        }

        private final JComboBox<Option> input = new JComboBox<>();

        SettingChoice(JPanel form, String name) {
            var label = new JLabel(text("settings-" + name));
            input.setName("supplier-settings-" + name);
            label.setLabelFor(input);
            form.add(label);
            form.add(input);
            form.add(new JLabel());
        }

        void set(String current, List<String> options) {
            input.removeAllItems();
            input.addItem(new Option(null));
            for (String value : options) input.addItem(new Option(value));
            input.setSelectedItem(new Option(current));
        }

        String value() { return ((Option) input.getSelectedItem()).value(); }
    }

    private final JComboBox<Choice> choices = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton save = new JButton(text("save"));
    private final JButton newSupplier = new JButton(text("new"));
    private final JButton create = new JButton(text("create"));
    private final JButton cancel = new JButton(text("cancel"));
    private final JButton editProfile = new JButton(text("profile-edit"));
    private final JButton saveProfile = new JButton(text("profile-save"));
    private final JButton editSettings = settingsButton("edit");
    private final JButton reviewSettings = settingsButton("review");
    private final JButton confirmSettings = settingsButton("confirm");
    private final JButton deleteSupplier = settingsButton("delete");
    private final JButton confirmDelete = settingsButton("confirm-delete");
    private final JButton back = settingsButton("back");
    private final Field bankgiro;
    private final Field plusgiro;
    private final Field outpayment;
    private final SettingChoice currency;
    private final SettingChoice paymentTerm;
    private final SettingChoice deliveryTerm;
    private final SettingChoice deliveryWay;
    private final JTextArea confirmation = new JTextArea(12, 45);
    private SupplierSettingsReview settingsReview;
    private SupplierSettings pendingSettings;
    private boolean deleting;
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
        actions.add(editSettings);
        actions.add(reviewSettings);
        actions.add(confirmSettings);
        actions.add(deleteSupplier);
        actions.add(confirmDelete);
        actions.add(back);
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
        var settings = new JPanel(new GridLayout(7, 3, 8, 4));
        bankgiro = new Field(settings, "settings-bankgiro");
        plusgiro = new Field(settings, "settings-plusgiro");
        outpayment = new Field(settings, "settings-outpayment");
        currency = new SettingChoice(settings, "currency");
        paymentTerm = new SettingChoice(settings, "payment-term");
        deliveryTerm = new SettingChoice(settings, "delivery-term");
        deliveryWay = new SettingChoice(settings, "delivery-way");
        forms.add(new JScrollPane(settings), "settings");
        confirmation.setName("supplier-settings-confirmation");
        confirmation.setEditable(false);
        confirmation.setLineWrap(true);
        confirmation.setWrapStyleWord(true);
        forms.add(new JScrollPane(confirmation), "confirmation");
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
            if (!available() || (!creating && reviewedProfile == null && settingsReview == null)) return;
            resetDraft();
            status.setText(text("instructions"));
            controls();
        });
        create.addActionListener(event -> create());
        editProfile.addActionListener(event -> loadProfile());
        saveProfile.addActionListener(event -> saveProfile());
        editSettings.addActionListener(event -> loadSettings());
        reviewSettings.addActionListener(event -> reviewSettings());
        confirmSettings.addActionListener(event -> applySettings());
        deleteSupplier.addActionListener(event -> reviewDeletion());
        confirmDelete.addActionListener(event -> deleteSupplier());
        back.addActionListener(event -> {
            if (available() && settingsReview != null) {
                pendingSettings = null;
                deleting = false;
                confirmation.setText("");
                status.setText(text("settings-instructions") + " " + settingsReview.supplier().profile().number());
                controls();
            }
        });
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

    private static JButton settingsButton(String key) {
        var button = new JButton(text("settings-" + key));
        button.setName("supplier-settings-" + key);
        return button;
    }

    private void loadSettings() {
        var selected = chosen();
        if (!available() || creating || reviewedProfile != null || settingsReview != null || selected == null) return;
        var current = lease;
        run(current, () -> current.supplierSettingsReview(selected.id()), result -> {
            if (result.isEmpty()) {
                finishSettings("stale");
                return;
            }
            settingsReview = result.orElseThrow();
            var settings = settingsReview.supplier().settings();
            var options = settingsReview.choices();
            bankgiro.set(settings.bankgiro());
            plusgiro.set(settings.plusgiro());
            outpayment.set(Objects.toString(settings.outpaymentNumber(), null));
            currency.set(settings.currency(), options.currencies());
            paymentTerm.set(settings.paymentTerm(), options.paymentTerms());
            deliveryTerm.set(settings.deliveryTerm(), options.deliveryTerms());
            deliveryWay.set(settings.deliveryWay(), options.deliveryWays());
            status.setText(text("settings-instructions") + " " + settingsReview.supplier().profile().number());
        });
    }

    private void reviewSettings() {
        if (!available() || settingsReview == null || pendingSettings != null || deleting) return;
        var before = settingsReview.supplier().settings();
        String number = outpayment.value();
        Integer paymentNumber;
        try {
            paymentNumber = number == null ? null : Integer.valueOf(number.strip());
        } catch (NumberFormatException invalid) {
            status.setText(text("settings-invalid-outpayment"));
            return;
        }
        if (!Objects.equals(paymentNumber, before.outpaymentNumber()) && (paymentNumber == null || paymentNumber <= 0)) {
            status.setText(text("settings-invalid-outpayment"));
            return;
        }
        var after = new SupplierSettings(bankgiro.value(), plusgiro.value(), paymentNumber,
                currency.value(), paymentTerm.value(), deliveryTerm.value(), deliveryWay.value());
        var review = new StringBuilder(supplierCaption()).append("\n\n");
        appendChange(review, "bankgiro", before.bankgiro(), after.bankgiro());
        appendChange(review, "plusgiro", before.plusgiro(), after.plusgiro());
        appendChange(review, "outpayment", before.outpaymentNumber(), after.outpaymentNumber());
        appendChange(review, "currency", before.currency(), after.currency());
        appendChange(review, "payment-term", before.paymentTerm(), after.paymentTerm());
        appendChange(review, "delivery-term", before.deliveryTerm(), after.deliveryTerm());
        appendChange(review, "delivery-way", before.deliveryWay(), after.deliveryWay());
        if (before.equals(after)) {
            status.setText(text("settings-no-changes"));
            return;
        }
        pendingSettings = after;
        showConfirmation(review.toString(), "settings-review-prompt");
    }

    private String supplierCaption() {
        var supplier = settingsReview.supplier().profile();
        return supplier.id() + " : " + supplier.number() + " / " + supplier.details().name();
    }

    private static void appendChange(StringBuilder review, String key, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            review.append(text("settings-" + key)).append(": ").append(reviewValue(before))
                    .append(" → ").append(reviewValue(after)).append('\n');
        }
    }

    private static String reviewValue(Object value) {
        if (value == null) return text("missing");
        return "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") + "\"";
    }

    private void applySettings() {
        if (!available() || settingsReview == null || pendingSettings == null) return;
        var current = lease;
        var expected = settingsReview.supplier();
        var settings = pendingSettings;
        run(current, () -> current.updateSupplierSettings(expected, settings),
                saved -> finishSettings(saved ? "settings-saved" : "stale"));
    }

    private void reviewDeletion() {
        if (!available() || settingsReview == null || pendingSettings != null || deleting) return;
        deleting = true;
        showConfirmation(supplierCaption() + "\n\n" + text("settings-delete-details"), "settings-delete-prompt");
    }

    private void showConfirmation(String message, String statusKey) {
        confirmation.setText(message);
        confirmation.setCaretPosition(0);
        status.setText(text(statusKey));
        controls();
    }

    private void deleteSupplier() {
        if (!available() || settingsReview == null || !deleting) return;
        var current = lease;
        var expected = settingsReview.supplier();
        run(current, () -> current.deleteReviewedSupplier(expected),
                saved -> finishSettings(saved ? "settings-deleted" : "stale"));
    }

    private void finishSettings(String key) {
        resetDraft();
        clear();
        status.setText(text(key));
    }

    private Field[] profileFields() {
        return new Field[] {profileName, contactPerson, recipient, line1, line2, postalCode, city, country};
    }

    private void resetDraft() {
        creating = false;
        reviewedProfile = null;
        settingsReview = null;
        pendingSettings = null;
        deleting = false;
        confirmation.setText("");
        for (var field : List.of(bankgiro, plusgiro, outpayment)) field.set(null);
        for (var choice : List.of(currency, paymentTerm, deliveryTerm, deliveryWay)) choice.set(null, List.of());
        for (var field : profileFields()) field.set(null);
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
                    if (failure.getCause() instanceof IllegalArgumentException invalid && settingsReview != null) {
                        pendingSettings = null;
                        deleting = false;
                        confirmation.setText("");
                        status.setText(invalid.getMessage());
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
        boolean settings = settingsReview != null;
        boolean reviewing = pendingSettings != null || deleting;
        boolean browsing = !creating && !profile && !settings;
        boolean editable = enabled && browsing && chosen() != null;
        String card = reviewing ? "confirmation" : settings ? "settings" : profile ? "profile"
                : creating ? "create" : "contacts";
        cards.show(forms, card);
        load.setVisible(browsing);
        choices.setVisible(browsing);
        save.setVisible(browsing);
        newSupplier.setVisible(browsing);
        editProfile.setVisible(browsing);
        saveProfile.setVisible(profile);
        settingsAction(editSettings, browsing, editable);
        settingsAction(reviewSettings, settings && !reviewing, enabled);
        settingsAction(deleteSupplier, settings && !reviewing, enabled);
        settingsAction(confirmSettings, pendingSettings != null, enabled);
        settingsAction(confirmDelete, deleting, enabled);
        settingsAction(back, reviewing, enabled);
        boolean settingsEditable = enabled && settings && !reviewing;
        for (var field : List.of(bankgiro, plusgiro, outpayment)) field.enable(settingsEditable);
        for (var choice : List.of(currency, paymentTerm, deliveryTerm, deliveryWay)) {
            choice.input.setEnabled(settingsEditable);
        }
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

    private static void settingsAction(JButton button, boolean visible, boolean enabled) {
        button.setVisible(visible);
        button.setEnabled(visible && enabled);
    }

    static String text(String key) {
        return SSBundle.getBundle().getString("normalized.suppliercontacts." + key);
    }
}
