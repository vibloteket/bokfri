package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Address;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Details;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Lookups;
import org.fribok.bookkeeping.gui.application.NormalizedCustomerContactsPanel.Field;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.List;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

import static org.fribok.bookkeeping.gui.application.NormalizedCustomerContactsPanel.text;

/** Raw profile editor, shared by create/edit; does not talk to the database. */
final class NormalizedCustomerProfileForm extends JTabbedPane {
    private static JPanel grid() { return new JPanel(new GridLayout(0, 3, 8, 4)); }

    private final JPanel identity = grid();
    private final JPanel billing = grid();
    private final JPanel settings = grid();
    private final Field number = new Field(identity, "customer-profile-number", text("profile-number"));
    private final Field name = new Field(identity, "customer-profile-name", text("profile-name"));
    private final Field registration = new Field(identity, "customer-profile-registration", text("profile-registration"));
    private final Field vatNumber = new Field(identity, "customer-profile-vatNumber", text("profile-vatNumber"));
    private final Field ourContact = new Field(identity, "customer-profile-ourContact", text("profile-ourContact"));
    private final Field theirContact = new Field(identity, "customer-profile-theirContact", text("profile-theirContact"));
    private final Field phone = new Field(identity, "customer-profile-phone", text("profile-phone"));
    private final Field phone2 = new Field(identity, "customer-profile-phone2", text("profile-phone2"));
    private final Field email = new Field(identity, "customer-profile-email", text("profile-email"));
    private final Field fax = new Field(identity, "customer-profile-fax", text("profile-fax"));
    private final Field comment = new Field(identity, "customer-profile-comment", text("profile-comment"));
    private final Field bankgiro = new Field(billing, "customer-profile-bankgiro", text("profile-bankgiro"));
    private final Field plusgiro = new Field(billing, "customer-profile-plusgiro", text("profile-plusgiro"));
    private final Field account = new Field(billing, "customer-profile-account", text("profile-account"));
    private final Field clearing = new Field(billing, "customer-profile-clearing", text("profile-clearing"));
    private final Field creditLimit = new Field(billing, "customer-profile-creditLimit", text("profile-creditLimit"));
    private final Field discount = new Field(billing, "customer-profile-discount", text("profile-discount"));
    private final Choice currency = new Choice(settings, "currency");
    private final Choice paymentTerm = new Choice(settings, "paymentTerm");
    private final Choice deliveryTerm = new Choice(settings, "deliveryTerm");
    private final Choice deliveryWay = new Choice(settings, "deliveryWay");
    private final JCheckBox euSale = flag("euSale");
    private final JCheckBox euThirdParty = flag("euThirdParty");
    private final JCheckBox vatFree = flag("vatFree");
    private final JCheckBox hideUnitPrice = flag("hideUnitPrice");
    private final AddressForm invoice = new AddressForm("invoice");
    private final AddressForm delivery = new AddressForm("delivery");

    NormalizedCustomerProfileForm() {
        setName("customer-profile-form");
        addTab(text("profile-identity"), scroll(identity));
        addTab(text("profile-billing"), scroll(billing));
        addTab(text("profile-settings"), scroll(settings));
        addTab(text("profile-invoice"), invoice);
        addTab(text("profile-delivery"), delivery);
    }

    private static JScrollPane scroll(JPanel grid) {
        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(grid, BorderLayout.NORTH);
        return new JScrollPane(wrapper);
    }

    private JCheckBox flag(String key) {
        var label = new JLabel(text("profile-" + key));
        var check = new JCheckBox();
        check.setName("customer-profile-" + key);
        label.setLabelFor(check);
        settings.add(label);
        settings.add(check);
        settings.add(new JLabel());
        return check;
    }

    void showDetails(Details d, Lookups lookups) {
        setSelectedIndex(0);
        number.set(d == null ? null : d.number());
        name.set(d == null ? null : d.name());
        registration.set(d == null ? null : d.registration());
        vatNumber.set(d == null ? null : d.vatNumber());
        ourContact.set(d == null ? null : d.ourContact());
        theirContact.set(d == null ? null : d.theirContact());
        phone.set(d == null ? null : d.phone());
        phone2.set(d == null ? null : d.phone2());
        email.set(d == null ? null : d.email());
        fax.set(d == null ? null : d.fax());
        comment.set(d == null ? null : d.comment());
        bankgiro.set(d == null ? null : d.bankgiro());
        plusgiro.set(d == null ? null : d.plusgiro());
        account.set(d == null ? null : d.account());
        clearing.set(d == null ? null : d.clearing());
        creditLimit.set(d == null ? null : decimalText(d.creditLimit()));
        discount.set(d == null ? null : decimalText(d.discount()));
        if (d == null) {
            number.set("");
            name.set("");
        }
        currency.set(d == null ? null : d.currency(), lookups.currencies());
        paymentTerm.set(d == null ? null : d.paymentTerm(), lookups.paymentTerms());
        deliveryTerm.set(d == null ? null : d.deliveryTerm(), lookups.deliveryTerms());
        deliveryWay.set(d == null ? null : d.deliveryWay(), lookups.deliveryWays());
        euSale.setSelected(d != null && d.euSale());
        euThirdParty.setSelected(d != null && d.euThirdParty());
        vatFree.setSelected(d != null && d.vatFree());
        hideUnitPrice.setSelected(d != null && d.hideUnitPrice());
        invoice.set(d == null ? null : d.invoice());
        delivery.set(d == null ? null : d.delivery());
    }

    Details details() {
        return new Details(number.value(), name.value(), email.value(), phone.value(), phone2.value(), fax.value(),
                registration.value(), ourContact.value(), theirContact.value(), vatNumber.value(),
                bankgiro.value(), plusgiro.value(), account.value(), clearing.value(),
                euSale.isSelected(), euThirdParty.isSelected(), vatFree.isSelected(), hideUnitPrice.isSelected(),
                currency.value(), paymentTerm.value(), deliveryTerm.value(), deliveryWay.value(),
                decimal(creditLimit.value()), decimal(discount.value()), comment.value(), invoice.value(), delivery.value());
    }

    void enableFields(boolean enabled) {
        for (var field : List.of(number, name, email, phone, phone2, fax, registration, ourContact, theirContact,
                vatNumber, bankgiro, plusgiro, account, clearing, creditLimit, discount, comment)) field.enable(enabled);
        for (var box : List.of(currency.input, paymentTerm.input, deliveryTerm.input, deliveryWay.input,
                euSale, euThirdParty, vatFree, hideUnitPrice)) box.setEnabled(enabled);
        invoice.enableFields(enabled);
        delivery.enableFields(enabled);
    }

    private static String decimalText(BigDecimal value) { return value == null ? null : value.toPlainString(); }

    private static BigDecimal decimal(String value) {
        if (value == null || value.isBlank()) return null;
        String input = value.strip().replace(',', '.');
        if (!input.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")) {
            throw new IllegalArgumentException(text("profile-invalidDecimal"));
        }
        return new BigDecimal(input);
    }

    private static final class Choice {
        private record Option(String value) {
            @Override public String toString() { return value == null ? text("missing") : " " + value; }
        }

        private final JComboBox<Option> input = new JComboBox<>();

        Choice(JPanel parent, String key) {
            var label = new JLabel(text("profile-" + key));
            label.setLabelFor(input);
            input.setName("customer-profile-" + key);
            parent.add(label);
            parent.add(input);
            parent.add(new JLabel());
        }

        void set(String current, List<String> options) {
            input.removeAllItems();
            input.addItem(new Option(null));
            for (String value : options) input.addItem(new Option(value));
            if (current != null && !options.contains(current)) input.addItem(new Option(current));
            input.setSelectedItem(new Option(current));
        }

        String value() { return ((Option) input.getSelectedItem()).value(); }
    }

    private static final class AddressForm extends JPanel {
        private final JCheckBox present = new JCheckBox(text("profile-address-present"));
        private final Field name;
        private final Field line1;
        private final Field line2;
        private final Field postal;
        private final Field city;
        private final Field country;

        AddressForm(String kind) {
            super(new BorderLayout());
            present.setName("customer-profile-" + kind + "-present");
            present.addActionListener(event -> enableFields(present.isEnabled()));
            add(present, BorderLayout.NORTH);
            var address = grid();
            name = field(address, kind, "recipient");
            line1 = field(address, kind, "line1");
            line2 = field(address, kind, "line2");
            postal = field(address, kind, "postal");
            city = field(address, kind, "city");
            country = field(address, kind, "country");
            add(scroll(address), BorderLayout.CENTER);
        }

        private static Field field(JPanel address, String kind, String field) {
            return new Field(address, "customer-profile-" + kind + "-" + field, text("profile-address-" + field));
        }

        void set(Address value) {
            present.setSelected(value != null);
            name.set(value == null ? null : value.name());
            line1.set(value == null ? null : value.line1());
            line2.set(value == null ? null : value.line2());
            postal.set(value == null ? null : value.postalCode());
            city.set(value == null ? null : value.city());
            country.set(value == null ? null : value.country());
        }

        Address value() {
            return present.isSelected()
                    ? new Address(name.value(), line1.value(), line2.value(), postal.value(), city.value(), country.value())
                    : null;
        }

        void enableFields(boolean enabled) {
            present.setEnabled(enabled);
            for (var field : List.of(name, line1, line2, postal, city, country)) {
                field.enable(enabled && present.isSelected());
            }
        }
    }
}
