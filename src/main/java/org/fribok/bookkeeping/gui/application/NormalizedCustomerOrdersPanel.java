package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CustomerOrderReview;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Draft;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Header;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Line;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Company-bound list, detail and confirmed editing of customer orders. */
final class NormalizedCustomerOrdersPanel extends JPanel {
    private record Choice(Header order) {
        @Override public String toString() {
            return "#" + show(order.number()) + " / ID " + order.id() + " — " + show(order.date()) + " — "
                    + show(order.customer()) + " " + show(order.name()) + (order.linked() ? " (" + text("linked") + ")" : "");
        }
    }

    private final JComboBox<Choice> orders = new JComboBox<>();
    private final JButton load = button("load");
    private final JButton create = button("new");
    private final JButton open = button("open");
    private final JButton add = button("add");
    private final JButton remove = button("remove");
    private final JButton convert = button("convert");
    private final JButton save = button("save");
    private final JTextField date = field("date");
    private final JTextField customer = field("customer");
    private final JTextField reference = field("reference");
    private final JTextField delivery = field("delivery");
    private final JTextArea notes = new JTextArea(3, 35);
    private final JTextArea status = new JTextArea(2, 45);
    private final List<Line> sources = new ArrayList<>();
    private final DefaultTableModel rows = new DefaultTableModel(new Object[] {
        text("article"), text("description"), text("quantity"), text("price")}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return editable(); }
    };
    private final JTable table = new JTable(rows);
    private final Consumer<Selection> onSaved;
    private final Consumer<Selection> onInvoiceCreated;
    private Selection lease;
    private CustomerOrderReview review;
    private boolean creating;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedCustomerOrdersPanel(Consumer<Selection> onSaved, Consumer<Selection> onInvoiceCreated) {
        super(new BorderLayout(8, 8));
        this.onSaved = onSaved;
        this.onInvoiceCreated = onInvoiceCreated;
        setName("workspace-customer-orders");
        orders.setName("customer-orders-choice");
        table.setName("customer-orders-rows");
        notes.setName("customer-orders-notes");
        status.setName("customer-orders-status");
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        var actions = new JPanel();
        for (var item : List.of(load, orders, open, create, save, convert)) actions.add(item);
        add(actions, BorderLayout.NORTH);
        var fields = new JPanel(new GridLayout(0, 2, 8, 3));
        labeled(fields, "date", date);
        labeled(fields, "customer", customer);
        labeled(fields, "reference", reference);
        labeled(fields, "delivery", delivery);
        labeled(fields, "notes", new JScrollPane(notes));
        var editor = new JPanel(new BorderLayout(6, 6));
        editor.add(fields, BorderLayout.NORTH);
        editor.add(new JScrollPane(table), BorderLayout.CENTER);
        var lineActions = new JPanel();
        lineActions.add(add);
        lineActions.add(remove);
        editor.add(lineActions, BorderLayout.SOUTH);
        add(editor, BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);

        convert.addActionListener(event -> convert());
        orders.addActionListener(event -> controls());
        table.getSelectionModel().addListSelectionListener(event -> controls());
        load.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            run(current::customerOrders, choices -> {
                setOrders(choices);
                status.setText(text(choices.isEmpty() ? "empty" : "instructions"));
            });
        });
        open.addActionListener(event -> {
            if (!available() || !(orders.getSelectedItem() instanceof Choice choice)) return;
            var current = lease;
            run(() -> current.customerOrder(choice.order().id()), loaded -> {
                if (loaded.isEmpty()) {
                    display(null, false);
                    status.setText(text("missing"));
                } else {
                    display(loaded.get(), false);
                    var header = review.header();
                    status.setText(header.linked()
                            ? MessageFormat.format(text("readonly"), show(header.invoice()), show(header.periodicInvoice()))
                            : new Choice(header).toString());
                }
            });
        });
        create.addActionListener(event -> {
            if (!available()) return;
            display(null, true);
            status.setText(text("draft"));
        });
        add.addActionListener(event -> {
            if (!editable() || !finishCell()) return;
            append(null);
            table.setRowSelectionInterval(rows.getRowCount() - 1, rows.getRowCount() - 1);
        });
        remove.addActionListener(event -> {
            if (!editable() || !finishCell() || table.getSelectedRow() < 0) return;
            int index = table.getSelectedRow();
            sources.remove(index);
            rows.removeRow(index);
        });
        save.addActionListener(event -> save());
        replaceSelection(null);
    }

    private void setOrders(List<Header> headers) {
        var items = headers.stream().map(Choice::new).toArray(Choice[]::new);
        var model = new DefaultComboBoxModel<>(items);
        model.setSelectedItem(null);
        orders.setModel(model);
    }

    private void display(CustomerOrderReview value, boolean newOrder) {
        if (table.isEditing()) table.getCellEditor().cancelCellEditing();
        review = value;
        creating = newOrder;
        var draft = value == null ? null : value.draft();
        date.setText(draft == null ? newOrder ? lease.customerOrderDefaultDate().toString() : "" : show(draft.date()));
        customer.setText(draft == null ? "" : show(draft.customer()));
        reference.setText(draft == null ? "" : show(draft.reference()));
        delivery.setText(draft == null ? "" : show(draft.delivery()));
        notes.setText(draft == null ? "" : draft.text());
        sources.clear();
        rows.setRowCount(0);
        if (draft != null) draft.lines().forEach(this::append);
        if (newOrder) append(null);
        controls();
    }

    private void append(Line line) {
        sources.add(line);
        rows.addRow(line == null ? new Object[] {"", "", "1", "0"} : new Object[] {
            show(line.article()), show(line.description()), show(line.quantity()), show(line.price())});
    }

    private boolean finishCell() { return !table.isEditing() || table.getCellEditor().stopCellEditing(); }

    private void save() {
        if (!editable() || !finishCell()) return;
        var current = lease;
        var expected = review;
        Draft input;
        try {
            List<Line> lines = new ArrayList<>();
            for (int index = 0; index < rows.getRowCount(); index++) {
                var before = sources.get(index);
                String article = fieldValue(cell(index, 0), before == null ? null : before.article());
                String description = fieldValue(cell(index, 1), before == null ? null : before.description());
                lines.add(new Line(before == null ? null : before.source(), article, description,
                        amount(cell(index, 2)), amount(cell(index, 3))));
            }
            var original = expected == null ? null : expected.draft();
            input = new Draft(LocalDate.parse(date.getText().strip()),
                    original == null ? customer.getText().strip() : original.customer(),
                    fieldValue(reference.getText(), original == null ? null : original.reference()),
                    fieldValue(delivery.getText(), original == null ? null : original.delivery()),
                    fieldValue(notes.getText(), original == null ? null : original.text()), lines);
        } catch (NumberFormatException | DateTimeParseException invalid) {
            status.setText(text("invalid"));
            return;
        }
        String prompt = MessageFormat.format(text(expected == null ? "confirmnew" : "confirmedit"),
                current.company().id(), show(expected == null ? null : expected.header().number()), input.lines().size());
        if (JOptionPane.showConfirmDialog(this, prompt, text("save"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                || lease != current || review != expected || !editable()) return;
        run(() -> expected == null ? current.createCustomerOrder(input) : current.updateCustomerOrder(expected, input),
                saved -> {
                    display(null, false);
                    orders.setModel(new DefaultComboBoxModel<>());
                    status.setText(MessageFormat.format(text("saved"), show(saved.number())));
                    onSaved.accept(current);
                });
    }

    private String cell(int row, int column) { return show(rows.getValueAt(row, column)); }

    private static BigDecimal amount(String value) {
        String trimmed = value.strip();
        if (trimmed.isEmpty()) return null;
        if (!trimmed.matches("-?[0-9]+([.,][0-9]+)?")) throw new NumberFormatException();
        return new BigDecimal(trimmed.replace(',', '.'));
    }

    private static String fieldValue(String value, String before) {
        return value.isEmpty() && before == null ? null : value;
    }

    private static String show(Object value) {
        if (value instanceof BigDecimal decimal) return decimal.stripTrailingZeros().toPlainString();
        return value == null ? "" : value.toString();
    }

    void replaceSelection(Selection selection) {
        revision++;
        lease = selection;
        setBusy(false);
        orders.setModel(new DefaultComboBoxModel<>());
        display(null, false);
        status.setText(selection == null ? "" : text("instructions"));
    }

    void setHostAvailable(boolean value) { host = value; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void convert() {
        if (!available() || review == null || !(!review.header().linked())) return;
        var current = lease;
        var source = review;
        var defaultDate = current.customerOrderDefaultDate();
        if (defaultDate.isBefore(current.year().from()) || defaultDate.isAfter(current.year().to())) {
            defaultDate = current.year().to();
        }
        String input = JOptionPane.showInputDialog(this, text("conversiondate"), defaultDate.toString());
        if (input == null || current != lease || source != review || !available()) return;
        final LocalDate target;
        try {
            target = LocalDate.parse(input.strip());
        } catch (DateTimeParseException invalid) {
            status.setText(text("invalid"));
            return;
        }
        run(() -> current.previewOrderInvoice(source, target), proposal -> {
            var area = new JTextArea(SaleConversionText.describe(current.company().id(), proposal.value()), 18, 60);
            area.setEditable(false);
            area.setCaretPosition(0);
            if (JOptionPane.showConfirmDialog(this, new JScrollPane(area), text("convert"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                status.setText("");
                return;
            }
            javax.swing.SwingUtilities.invokeLater(() -> {
                if (lease != current || review != source || !available()) return;
                run(() -> current.confirmSaleConversion(proposal), saved -> {
                    display(null, false);
                    orders.setModel(new DefaultComboBoxModel<>());
                    onSaved.accept(current);
                    onInvoiceCreated.accept(current);
                    status.setText(MessageFormat.format(text("converted"), saved.number()));
                });
            });
        });
    }

    private boolean editable() { return available() && (creating || review != null && !review.header().linked()); }

    private void controls() {
        boolean enabled = available();
        load.setEnabled(enabled);
        create.setEnabled(enabled);
        convert.setEnabled(enabled && review != null && (!review.header().linked()));
        orders.setEnabled(enabled && orders.getItemCount() > 0);
        open.setEnabled(enabled && orders.getSelectedIndex() >= 0);
        boolean editing = editable();
        for (var field : List.of(date, reference, delivery)) field.setEditable(editing);
        notes.setEditable(editing);
        customer.setEditable(editing && creating);
        table.setEnabled(enabled && (creating || review != null));
        add.setEnabled(editing);
        remove.setEnabled(editing && table.getSelectedRow() >= 0);
        save.setEnabled(editing);
    }

    private void setBusy(boolean value) {
        boolean previous = busy;
        busy = value;
        firePropertyChange("busy", previous, value);
        controls();
    }

    private <T> void run(Callable<T> work, Consumer<T> done) {
        var current = lease;
        long request = ++revision;
        setBusy(true);
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (request != revision || lease != current) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) done.accept(result);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException error) {
                    status.setText(error.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private static JTextField field(String key) {
        var field = new JTextField(22);
        field.setName("customer-orders-" + key);
        return field;
    }

    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("customer-orders-" + key);
        return button;
    }

    private static void labeled(JPanel panel, String key, JComponent component) {
        var label = new JLabel(text(key));
        label.setLabelFor(component);
        panel.add(label);
        panel.add(component);
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.customerorders." + key); }
}
