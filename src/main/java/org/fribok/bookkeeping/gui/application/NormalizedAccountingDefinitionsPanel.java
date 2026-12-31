package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Distribution;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.DistributionRow;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.TemplateRow;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Reviews and maintains company-scoped accounting definitions without posting. */
final class NormalizedAccountingDefinitionsPanel extends JPanel {
    private record Choice(Template template, Distribution distribution) {
        @Override public String toString() {
            return template == null ? distribution.number() + " — " + Objects.toString(distribution.description(), "")
                    : template.name();
        }
    }

    private final JComboBox<String> kind = new JComboBox<>(new String[] {text("templates"), text("distributions")});
    private final JComboBox<Choice> choices = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton create = new JButton(text("create"));
    private final JButton edit = new JButton(text("edit"));
    private final JButton delete = new JButton(text("delete"));
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.AccountingDefinitionReview review;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedAccountingDefinitionsPanel() {
        super(new BorderLayout());
        setName("workspace-accounting-definitions");
        kind.setName("definitions-kind"); choices.setName("definitions-choices");
        load.setName("definitions-load"); create.setName("definitions-create");
        edit.setName("definitions-edit"); delete.setName("definitions-delete"); status.setName("definitions-status");
        var actions = new JPanel();
        for (var item : new JComponent[] {kind, load, choices, create, edit, delete}) actions.add(item);
        add(actions, BorderLayout.NORTH);
        add(status, BorderLayout.CENTER);
        kind.addActionListener(event -> showChoices());
        choices.addActionListener(event -> controls());
        load.addActionListener(event -> { if (available()) run(lease::accountingDefinitions, this::loaded); });
        create.addActionListener(event -> change(null, false));
        edit.addActionListener(event -> change((Choice) choices.getSelectedItem(), false));
        delete.addActionListener(event -> change((Choice) choices.getSelectedItem(), true));
        replaceSelection(null);
    }

    private void loaded(Selection.AccountingDefinitionReview result) {
        review = result;
        showChoices();
        status.setText(text("loaded"));
    }

    private void showChoices() {
        var model = new DefaultComboBoxModel<Choice>();
        if (review != null) {
            if (kind.getSelectedIndex() == 0) review.templates().forEach(t -> model.addElement(new Choice(t, null)));
            else review.distributions().forEach(d -> model.addElement(new Choice(null, d)));
        }
        choices.setModel(model);
        controls();
    }

    private void change(Choice source, boolean removing) {
        if (!available() || review == null || removing && source == null) return;
        var current = lease;
        var expected = review;
        int tab = kind.getSelectedIndex();
        var oldTemplate = source == null ? null : source.template();
        var oldDistribution = source == null ? null : source.distribution();
        Object draft = null;
        if (removing) {
            if (JOptionPane.showConfirmDialog(this, source.toString(), text("delete"), JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        } else {
            draft = editor(tab == 0, oldTemplate, oldDistribution);
            if (draft == null) return;
        }
        if (!available() || current != lease || expected != review || tab != kind.getSelectedIndex()
                || source != null && source != choices.getSelectedItem()) return;
        var proposed = draft;
        run(() -> {
            if (tab == 0) current.saveVoucherTemplate(expected, oldTemplate, (Template) proposed);
            else current.saveAutoDistribution(expected, oldDistribution, (Distribution) proposed);
            return true;
        }, saved -> {
            review = null;
            showChoices();
            status.setText(text("saved"));
        });
    }

    private Object editor(boolean template, Template old, Distribution distribution) {
        var identity = new JTextField(template ? old == null ? "" : old.name()
                : distribution == null ? "" : Integer.toString(distribution.number()));
        var description = new JTextField(template ? old == null ? "" : old.description()
                : distribution == null ? "" : distribution.description());
        var amount = new JTextField(distribution == null || distribution.amount() == null
                ? "" : distribution.amount().toPlainString());
        var root = new JPanel(new BorderLayout());
        var header = new JPanel(new GridLayout(template ? 2 : 3, 2));
        field(header, template ? "name" : "number", identity);
        field(header, "description", description);
        if (!template) field(header, "amount", amount);
        root.add(header, BorderLayout.NORTH);
        String[] keys = template ? new String[] {"account", "side"}
                : new String[] {"account", "description", "percent", "debit", "credit", "project", "unit"};
        var model = new DefaultTableModel(java.util.Arrays.stream(keys).map(NormalizedAccountingDefinitionsPanel::text)
                .toArray(), 0);
        if (old != null) for (var row : old.rows()) model.addRow(new Object[] {row.account(), row.debit()});
        if (distribution != null) for (var row : distribution.rows()) model.addRow(new Object[] {row.account(),
                row.description(), row.percentage(), row.debit(), row.credit(), row.project(), row.resultUnit()});
        var table = new JTable(model);
        table.setName("definitions-rows");
        table.putClientProperty("terminateEditOnFocusLost", true);
        table.setPreferredScrollableViewportSize(new java.awt.Dimension(650, 200));
        if (template) {
            var sides = new JComboBox<>(new Boolean[] {null, true, false});
            sides.setRenderer((list, value, index, selected, focused) -> new JLabel(side(value)));
            table.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(sides));
            table.getColumnModel().getColumn(1).setCellRenderer((current, value, selected, focused, row, column) -> {
                var label = new JLabel(side((Boolean) value));
                if (selected) {
                    label.setOpaque(true);
                    label.setBackground(current.getSelectionBackground());
                }
                return label;
            });
        }
        root.add(new JScrollPane(table));
        var buttons = new JPanel();
        var plus = new JButton(text("add"));
        var minus = new JButton(text("remove"));
        plus.setName("definitions-add-row"); minus.setName("definitions-remove-row");
        plus.addActionListener(event -> model.addRow(new Object[keys.length]));
        minus.addActionListener(event -> {
            if (table.isEditing()) table.getCellEditor().cancelCellEditing();
            if (table.getSelectedRow() >= 0) model.removeRow(table.getSelectedRow());
        });
        buttons.add(plus);
        buttons.add(minus);
        root.add(buttons, BorderLayout.SOUTH);
        while (JOptionPane.showConfirmDialog(this, root, text(template ? "templates" : "distributions"),
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) continue;
            try {
                if (template) {
                    var rows = new ArrayList<TemplateRow>();
                    for (int i = 0; i < model.getRowCount(); i++) rows.add(new TemplateRow(i,
                            integer(model.getValueAt(i, 0)), (Boolean) model.getValueAt(i, 1)));
                    return new Template(identity.getText().strip(), value(description.getText()),
                            OffsetDateTime.now(ZoneOffset.UTC), rows);
                }
                var rows = new ArrayList<DistributionRow>();
                for (int i = 0; i < model.getRowCount(); i++) rows.add(new DistributionRow(i,
                        integer(model.getValueAt(i, 0)), value(model.getValueAt(i, 1)), decimal(model.getValueAt(i, 2)),
                        decimal(model.getValueAt(i, 3)), decimal(model.getValueAt(i, 4)),
                        value(model.getValueAt(i, 5)), value(model.getValueAt(i, 6))));
                return new Distribution(Integer.parseInt(identity.getText().strip()), value(description.getText()),
                        decimal(amount.getText()), rows);
            } catch (IllegalArgumentException invalid) {
                JOptionPane.showMessageDialog(this, text("invalid"));
            }
        }
        return null;
    }

    private static String side(Boolean debit) { return debit == null ? "" : text(debit ? "debit" : "credit"); }
    private static String value(Object object) {
        String raw = Objects.toString(object, "");
        return raw.isBlank() ? null : raw;
    }
    private static Integer integer(Object object) {
        var raw = value(object);
        return raw == null ? null : Integer.valueOf(raw.strip());
    }
    private static BigDecimal decimal(Object object) {
        if (object instanceof BigDecimal exact) return exact;
        var raw = value(object);
        return raw == null ? null : GuiNumbers.parse(raw);
    }
    private static void field(JPanel panel, String key, JTextField input) {
        var label = new JLabel(text(key));
        input.setName("definitions-field-" + key);
        label.setLabelFor(input);
        panel.add(label);
        panel.add(input);
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        review = null;
        showChoices();
        status.setText(text("instructions"));
        setBusy(false);
    }
    void setHostAvailable(boolean value) { host = value; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        kind.setEnabled(enabled);
        load.setEnabled(enabled);
        create.setEnabled(enabled && review != null);
        choices.setEnabled(enabled && choices.getItemCount() > 0);
        edit.setEnabled(enabled && choices.getSelectedItem() != null);
        delete.setEnabled(edit.isEnabled());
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
                } catch (java.util.concurrent.ExecutionException error) {
                    status.setText(error.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally { setBusy(false); }
            }
        }.execute();
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.accountingdefinitions." + key); }
}
