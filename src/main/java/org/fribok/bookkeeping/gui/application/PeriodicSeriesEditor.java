package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.PeriodicSeriesReview;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle.Line;

import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;

/** Edits a detached manual-series template and returns one explicitly accepted operation. */
final class PeriodicSeriesEditor {
    private PeriodicSeriesEditor() {}

    private record Choice(PeriodicSeriesReview review) {
        @Override public String toString() {
            if (review == null) return text("seriesnew");
            var value = review.value();
            return Objects.toString(value.number(), "—") + " / " + value.id() + " — "
                    + Objects.toString(value.draft().description(), "") + " — "
                    + (value.closed() ? text("seriesclosed") : value.managed() ? text("seriesmanaged") : text("serieslegacy"));
        }
    }

    static Optional<Callable<Boolean>> review(Component parent, Selection lease, List<PeriodicSeriesReview> series) {
        var choices = new JComboBox<Choice>();
        choices.addItem(new Choice(null));
        series.forEach(item -> choices.addItem(new Choice(item)));
        String[] actions = {text("seriesedit"), text("seriesclose"), text("seriesdelete"), text("seriescancel")};
        int action = JOptionPane.showOptionDialog(parent, choices, text("manage"), JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, actions, actions[0]);
        var selected = ((Choice) choices.getSelectedItem()).review();
        if (action == 0) {
            if (selected != null && (!selected.value().managed() || selected.value().closed())) {
                JOptionPane.showMessageDialog(parent, text("seriesnoteditable"));
                return Optional.empty();
            }
            var input = editor(parent, lease, selected == null ? null : selected.value().draft(),
                    selected == null ? null : selected.value().lastIssuedSlot());
            return input.map(draft -> () -> {
                lease.savePeriodicSeries(selected, draft);
                return true;
            });
        }
        if ((action == 1 || action == 2) && selected != null) {
            if (JOptionPane.showConfirmDialog(parent, choices.getSelectedItem().toString(), actions[action],
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                return Optional.empty();
            }
            return Optional.of(() -> {
                lease.finishPeriodicSeries(selected, action == 2);
                return true;
            });
        }
        return Optional.empty();
    }

    private static Optional<Draft> editor(Component parent, Selection lease, Draft original, LocalDate lastIssued) {
        var description = new JTextField(original == null ? "" : original.description());
        var customer = new JTextField(original == null ? "" : original.customer());
        var start = new JTextField((original == null ? lease.year().from()
                : lastIssued == null ? original.start() : lastIssued.plusMonths(original.months())).toString());
        var count = new JTextField(original == null ? "1" : Integer.toString(original.count()));
        var months = new JTextField(original == null ? "1" : Integer.toString(original.months()));
        var invoiceText = new JTextArea(original == null ? null : original.invoiceText(), 3, 40);
        String displayedInvoiceText = invoiceText.getText();
        invoiceText.setLineWrap(true);
        invoiceText.setWrapStyleWord(true);
        var omitInvoiceText = new JCheckBox(text("textmissing"), original == null || original.invoiceText() == null);
        invoiceText.setEnabled(!omitInvoiceText.isSelected());
        omitInvoiceText.addActionListener(event -> invoiceText.setEnabled(!omitInvoiceText.isSelected()));
        var fields = new JPanel(new GridLayout(5, 2));
        field(fields, "seriesdescription", description);
        field(fields, "seriescustomer", customer);
        field(fields, "seriesstart", start);
        field(fields, "seriescount", count);
        field(fields, "seriesmonths", months);
        var rows = new DefaultTableModel(new Object[] {text("seriesdescription"), text("seriesquantity"),
                text("seriesprice"), text("seriesaccount"), text("seriesvat")}, 0);
        if (original != null) for (var line : original.lines()) rows.addRow(new Object[] {
                line.text(), line.quantity(), line.price(), line.account(), line.vat()});
        var table = new JTable(rows);
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(610, 190));
        table.putClientProperty("terminateEditOnFocusLost", true);
        table.getColumnModel().getColumn(4).setCellEditor(new DefaultCellEditor(new JComboBox<>(SSTaxCode.values())));
        var buttons = new JPanel();
        var add = new JButton(text("seriesaddrow"));
        var remove = new JButton(text("seriesremoverow"));
        add.addActionListener(event -> rows.addRow(new Object[] {"", BigDecimal.ONE, null, null, SSTaxCode.TAXRATE_0}));
        remove.addActionListener(event -> {
            if (table.isEditing()) table.getCellEditor().cancelCellEditing();
            if (table.getSelectedRow() >= 0) rows.removeRow(table.getSelectedRow());
        });
        buttons.add(add);
        buttons.add(remove);
        var form = new JPanel(new BorderLayout(8, 8));
        var header = new JPanel(new BorderLayout(4, 4));
        header.add(fields, BorderLayout.NORTH);
        var textPanel = new JPanel(new BorderLayout());
        var label = new JLabel(text("seriesinvoicetext"));
        label.setLabelFor(invoiceText);
        textPanel.add(label, BorderLayout.NORTH);
        textPanel.add(new JScrollPane(invoiceText), BorderLayout.CENTER);
        textPanel.add(omitInvoiceText, BorderLayout.SOUTH);
        header.add(textPanel, BorderLayout.CENTER);
        form.add(header, BorderLayout.NORTH);
        form.add(new JScrollPane(table), BorderLayout.CENTER);
        form.add(buttons, BorderLayout.SOUTH);
        while (JOptionPane.showConfirmDialog(parent, form, text("seriesedit"), JOptionPane.OK_CANCEL_OPTION)
                == JOptionPane.OK_OPTION) {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) continue;
            try {
                var lines = new ArrayList<Line>();
                for (int i = 0; i < rows.getRowCount(); i++) lines.add(new Line(cell(rows, i, 0),
                        amount(rows.getValueAt(i, 1)), amount(rows.getValueAt(i, 2)), Integer.parseInt(cell(rows, i, 3)),
                        (SSTaxCode) rows.getValueAt(i, 4)));
                return Optional.of(new Draft(description.getText(), customer.getText().strip(),
                        LocalDate.parse(start.getText().strip()), Integer.parseInt(count.getText().strip()),
                        Integer.parseInt(months.getText().strip()),
                        omitInvoiceText.isSelected() ? null : original != null && original.invoiceText() != null
                                && displayedInvoiceText.equals(invoiceText.getText())
                                ? original.invoiceText() : invoiceText.getText(), lines));
            } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
                JOptionPane.showMessageDialog(parent, text("seriesinvalid"));
            }
        }
        return Optional.empty();
    }

    private static String cell(DefaultTableModel model, int row, int column) {
        return Objects.toString(model.getValueAt(row, column), "").strip();
    }
    private static BigDecimal amount(Object value) {
        return value instanceof BigDecimal exact ? exact : GuiNumbers.parse(Objects.toString(value, ""));
    }
    private static void field(JPanel fields, String key, JTextField input) {
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        fields.add(label);
        fields.add(input);
    }
    private static String text(String key) { return NormalizedPeriodicInvoicePanel.text(key); }
}
