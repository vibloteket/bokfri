package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerInvoiceCreation;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierInvoiceCreation;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

/** Manual-row invoice creation from the selected customer/supplier register, without legacy JDBC. */
final class NormalizedInvoiceCreationDialog extends JDialog {
    private final boolean supplier;
    private final Selection selection;
    private final List<JTextField> fields = new ArrayList<>();
    private final JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
    private final JTextField party, date, due, description, quantity, price, account, reference, vat, rounding;
    private final JComboBox<SSTaxCode> tax = new JComboBox<>(SSTaxCode.values());
    private final JButton save = new JButton(text("save"));
    private final JLabel status = new JLabel(" ");

    NormalizedInvoiceCreationDialog(JFrame frame, Selection selection, boolean supplier, Runnable saved) {
        super(frame, text(supplier ? "supplier" : "customer"), true);
        this.selection = selection;
        this.supplier = supplier;
        setName("normalized-invoice-creation");
        party = field(supplier ? "suppliernumber" : "customernumber", "party");
        date = field("date", "date");
        due = field("due", "due");
        description = field("description", "description");
        quantity = field("quantity", "quantity");
        price = field("price", "price");
        account = field("account", "account");
        reference = supplier ? field("reference", "reference") : null;
        vat = supplier ? field("vat", "vat") : null;
        rounding = supplier ? field("rounding", "rounding") : null;
        if (!supplier) {
            tax.setSelectedItem(null);
            tax.setName("invoice-create-tax");
            form.add(new JLabel(text("tax")));
            form.add(tax);
        }
        status.setName("invoice-create-status");
        status.putClientProperty("html.disable", true);
        save.setName("invoice-create-save");
        save.addActionListener(event -> save(saved));
        var footer = new JPanel(new BorderLayout());
        footer.add(status);
        footer.add(save, BorderLayout.EAST);
        add(new JLabel(selection.company().id() + " / " + selection.year().id()), BorderLayout.NORTH);
        add(form);
        add(footer, BorderLayout.SOUTH);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setLocationRelativeTo(frame);
    }

    private JTextField field(String label, String name) {
        var input = new JTextField(22);
        input.setName("invoice-create-" + name);
        fields.add(input);
        form.add(new JLabel(text(label)));
        form.add(input);
        return input;
    }

    private void save(Runnable saved) {
        if (!save.isEnabled() || !selection.isActive() || selection.isBlocked()) return;
        Callable<?> work;
        try {
            String number = value(party), label = value(description);
            LocalDate issued = LocalDate.parse(value(date)), payable = LocalDate.parse(value(due));
            BigDecimal unitPrice = GuiNumbers.parse(value(price));
            int ledger = Integer.parseInt(value(account));
            if (supplier) {
                var line = new NormalizedSupplierInvoiceCreation.Row(label, GuiNumbers.parseInteger(value(quantity)), unitPrice, ledger);
                var draft = new NormalizedSupplierInvoiceCreation.Draft(number, issued, payable, value(reference),
                        optionalDecimal(vat), optionalDecimal(rounding), List.of(line));
                work = () -> selection.createSupplierInvoice(draft);
            } else {
                var line = new NormalizedCustomerInvoiceCreation.Row(label, GuiNumbers.parse(value(quantity)), unitPrice,
                        ledger, (SSTaxCode) tax.getSelectedItem());
                var draft = new NormalizedCustomerInvoiceCreation.Draft(number, issued, payable, List.of(line));
                work = () -> selection.createCustomerInvoice(draft);
            }
        } catch (NumberFormatException | DateTimeParseException failure) {
            status.setText(text("invalid"));
            return;
        }
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        enableInputs(false);
        status.setText(text("saving"));
        new SwingWorker<Object, Void>() {
            @Override protected Object doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                try {
                    get();
                    dispose();
                    saved.run();
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText(text("unknown"));
                } catch (ExecutionException failure) {
                    var cause = failure.getCause();
                    status.setText(selection.isBlocked() ? text("unknown") : text("failed") + " " + cause.getMessage());
                    // A database error can include a confirmed commit with failed cleanup. Never allow a blind retry.
                    if (cause instanceof IllegalArgumentException && selection.isActive() && !selection.isBlocked()) {
                        enableInputs(true);
                    }
                }
            }
        }.execute();
    }

    private void enableInputs(boolean enabled) {
        fields.forEach(input -> input.setEnabled(enabled));
        tax.setEnabled(enabled);
        save.setEnabled(enabled);
    }

    private static BigDecimal optionalDecimal(JTextField field) {
        return value(field).isEmpty() ? null : GuiNumbers.parse(value(field));
    }

    private static String value(JTextField field) { return field.getText().strip(); }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.invoicecreate." + key); }
}
