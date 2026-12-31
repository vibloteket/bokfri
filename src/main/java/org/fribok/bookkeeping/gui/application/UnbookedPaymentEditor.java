package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Optional;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Allocation;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Edits detached inputs only; no database or ambient company selection is accessed on the EDT. */
final class UnbookedPaymentEditor {
    private UnbookedPaymentEditor() {}

    static Optional<Draft> edit(Component parent, Draft source) {
        var date = new JTextField(source.date().toString());
        var text = new JTextField(source.text());
        var fields = new JPanel(new GridLayout(2, 2));
        fields.add(new JLabel(label("date")));
        fields.add(date);
        fields.add(new JLabel(label("text")));
        fields.add(text);
        var rows = new DefaultTableModel(new Object[] {label("invoice"), label("amount"), label("rate")}, 0);
        for (var line : source.allocations()) rows.addRow(new Object[] {line.invoiceId(), line.amount(), line.exchangeRate()});
        var table = new JTable(rows);
        table.setName("payment-edit-allocations");
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(560, 160));
        table.putClientProperty("terminateEditOnFocusLost", true);
        var add = new JButton(label("add"));
        var remove = new JButton(label("remove"));
        add.addActionListener(event -> rows.addRow(new Object[3]));
        remove.addActionListener(event -> {
            if (table.isEditing()) table.getCellEditor().cancelCellEditing();
            if (table.getSelectedRow() >= 0) rows.removeRow(table.getSelectedRow());
        });
        var actions = new JPanel();
        actions.add(add);
        actions.add(remove);
        var form = new JPanel(new BorderLayout(8, 8));
        form.add(fields, BorderLayout.NORTH);
        form.add(new JScrollPane(table), BorderLayout.CENTER);
        form.add(actions, BorderLayout.SOUTH);
        while (JOptionPane.showConfirmDialog(parent, form, label("edit"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) continue;
            try {
                var allocations = new ArrayList<Allocation>();
                for (int i = 0; i < rows.getRowCount(); i++) {
                    var rate = rows.getValueAt(i, 2);
                    allocations.add(new Allocation(Long.parseLong(value(rows.getValueAt(i, 0))),
                            decimal(rows.getValueAt(i, 1)), value(rate).isEmpty() ? null : decimal(rate)));
                }
                return Optional.of(new Draft(source.direction(), LocalDate.parse(date.getText().strip()),
                        text.getText().strip(), allocations));
            } catch (NumberFormatException | DateTimeParseException invalid) {
                JOptionPane.showMessageDialog(parent, label("invalid"));
            }
        }
        return Optional.empty();
    }

    private static BigDecimal decimal(Object value) {
        return value instanceof BigDecimal exact ? exact : GuiNumbers.parse(value(value));
    }
    private static String value(Object value) { return Objects.toString(value, "").strip(); }
    private static String label(String key) { return SSBundle.getBundle().getString("normalized.paymentedit." + key); }
}
