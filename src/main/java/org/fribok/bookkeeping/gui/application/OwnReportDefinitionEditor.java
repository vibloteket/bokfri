package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.swing.DefaultCellEditor;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;

import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.AccountRow;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Budget;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore.Heading;

import se.swedsoft.bookkeeping.data.common.SSHeadingType;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Edits a detached definition; never opens a database or updates the account plan. */
final class OwnReportDefinitionEditor extends JPanel {
    private final JTextField name = new JTextField();
    private final JTextField project = new JTextField();
    private final JTextField unit = new JTextField();
    private final Rows headings = new Rows("type", "heading");
    private final Rows accounts = new Rows("account", "description");
    private final Rows budgets = new Rows("start", "end", "amount");
    private final JTable headingTable = table(headings, "headings");
    private final JTable accountTable = table(accounts, "accounts");
    private final JTable budgetTable = table(budgets, "budgets");
    private boolean switching;

    private static final class Row {
        final List<Row> children = new ArrayList<>();
        final Object[] cells;
        AccountRow original;
        Row(Object... cells) { this.cells = cells; }
    }

    private static final class Rows extends AbstractTableModel {
        private final String[] columns;
        private List<Row> rows = new ArrayList<>();
        Rows(String... columns) { this.columns = columns; }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int column) { return text(columns[column]); }
        @Override public Object getValueAt(int row, int column) { return rows.get(row).cells[column]; }
        @Override public void setValueAt(Object value, int row, int column) { rows.get(row).cells[column] = value; }
        @Override public boolean isCellEditable(int row, int column) { return true; }
        void display(List<Row> values) { rows = values; fireTableDataChanged(); }
    }

    OwnReportDefinitionEditor(Draft draft) {
        super(new BorderLayout(8, 8));
        var fields = new JPanel(new GridLayout(3, 2));
        field(fields, "name", name, draft.name());
        field(fields, "project", project, draft.projectNumber());
        field(fields, "unit", unit, draft.resultUnitNumber());
        add(fields, BorderLayout.NORTH);
        var tables = new JPanel(new GridLayout(3, 1, 0, 6));
        tables.add(section("headings", headingTable, headings, () -> new Row(SSHeadingType.HEADING1, ""), () -> true));
        tables.add(section("accounts", accountTable, accounts, () -> new Row(null, ""), () -> headingTable.getSelectedRow() >= 0));
        tables.add(section("budgets", budgetTable, budgets, () -> new Row(null, null, null), () -> accountTable.getSelectedRow() >= 0));
        add(tables, BorderLayout.CENTER);
        headingTable.getColumnModel().getColumn(0).setCellEditor(new DefaultCellEditor(new JComboBox<>(SSHeadingType.values())));
        for (Heading heading : draft.headings()) {
            var h = new Row(heading.type() == null ? null : SSHeadingType.valueOf(heading.type()), heading.text());
            for (AccountRow account : heading.accounts()) {
                var a = new Row(account.accountNumber(), account.description());
                a.original = account;
                for (Budget budget : account.budgets()) a.children.add(new Row(budget.start(), budget.end(), budget.amount()));
                h.children.add(a);
            }
            headings.rows.add(h);
        }
        headingTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) selectHeading();
        });
        accountTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !switching) selectAccount();
        });
    }

    private void selectHeading() {
        finishEditing(accountTable);
        finishEditing(budgetTable);
        switching = true;
        accountTable.clearSelection();
        accounts.display(children(headings, headingTable.getSelectedRow()));
        switching = false;
        selectAccount();
    }

    private void selectAccount() {
        finishEditing(budgetTable);
        budgetTable.clearSelection();
        budgets.display(children(accounts, accountTable.getSelectedRow()));
    }

    private static List<Row> children(Rows rows, int selected) {
        return selected < 0 || selected >= rows.rows.size() ? new ArrayList<>() : rows.rows.get(selected).children;
    }

    private static void finishEditing(JTable table) {
        if (table.isEditing()) table.getCellEditor().stopCellEditing();
    }

    private static JTable table(Rows model, String key) {
        var table = new JTable(model);
        table.setName("own-definition-" + key);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost", true);
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(610, 88));
        return table;
    }

    private static void field(JPanel panel, String key, JTextField input, String value) {
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        input.setName("own-definition-" + key);
        input.setText(value);
        panel.add(label);
        panel.add(input);
    }

    private static JPanel section(String key, JTable table, Rows rows, java.util.function.Supplier<Row> factory,
            java.util.function.BooleanSupplier enabled) {
        var panel = new JPanel(new BorderLayout());
        panel.setBorder(javax.swing.BorderFactory.createTitledBorder(text(key)));
        panel.add(new JScrollPane(table));
        var actions = new JPanel();
        var add = new javax.swing.JButton(text("add"));
        var remove = new javax.swing.JButton(text("remove"));
        add.addActionListener(event -> {
            if (!enabled.getAsBoolean()) return;
            finishEditing(table);
            int index = rows.rows.size();
            rows.rows.add(factory.get());
            rows.fireTableRowsInserted(index, index);
            table.getSelectionModel().setSelectionInterval(index, index);
        });
        remove.addActionListener(event -> {
            finishEditing(table);
            int index = table.getSelectedRow();
            if (index >= 0) {
                table.clearSelection();
                rows.rows.remove(index);
                rows.fireTableRowsDeleted(index, index);
            }
        });
        actions.add(add);
        actions.add(remove);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    static Optional<Draft> edit(Component parent, String title, Draft original) {
        var editor = new OwnReportDefinitionEditor(original);
        while (JOptionPane.showConfirmDialog(parent, editor, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                return Optional.of(editor.draft());
            } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
                JOptionPane.showMessageDialog(parent, text("invalid"));
            }
        }
        return Optional.empty();
    }

    Draft draft() {
        for (var table : List.of(headingTable, accountTable, budgetTable)) finishEditing(table);
        String title = value(name.getText());
        if (title == null || title.length() > 255) throw new IllegalArgumentException();
        var output = new ArrayList<Heading>();
        for (Row heading : headings.rows) {
            var rows = new ArrayList<AccountRow>();
            for (Row row : heading.children) {
                var periods = new ArrayList<Budget>();
                for (Row budget : row.children) {
                    var first = LocalDate.parse(java.util.Objects.toString(budget.cells[0], ""));
                    var last = LocalDate.parse(java.util.Objects.toString(budget.cells[1], ""));
                    if (last.isBefore(first)) throw new IllegalArgumentException();
                    var raw = value(budget.cells[2]);
                    BigDecimal amount = budget.cells[2] instanceof BigDecimal exact ? exact
                            : raw == null ? null : GuiNumbers.parse(raw);
                    periods.add(new Budget(first, last, amount));
                }
                var account = value(row.cells[0]);
                Integer number = account == null ? null : Integer.valueOf(account);
                var snapshot = row.original;
                if (snapshot != null && !java.util.Objects.equals(snapshot.accountNumber(), number)) snapshot = null;
                rows.add(new AccountRow(rows.size(), number, (String) row.cells[1],
                        snapshot == null ? null : snapshot.sruCode(), snapshot == null ? null : snapshot.vatCode(),
                        snapshot == null ? null : snapshot.reportCode(), snapshot == null ? null : snapshot.active(),
                        snapshot == null ? null : snapshot.projectRequired(), snapshot == null ? null : snapshot.resultUnitRequired(), periods));
            }
            output.add(new Heading(output.size(), heading.cells[0] == null ? null : ((SSHeadingType) heading.cells[0]).name(),
                    (String) heading.cells[1], rows));
        }
        return new Draft(title, value(project.getText()), value(unit.getText()), output);
    }

    private static String value(Object input) {
        String text = java.util.Objects.toString(input, "");
        return text.isBlank() ? null : text;
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.ownreporteditor." + key); }
}
