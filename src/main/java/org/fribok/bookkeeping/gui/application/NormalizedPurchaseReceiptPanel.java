package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.HistoryOrder;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.HistoryRow;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Line;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.OrderDraft;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Pending;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Stock;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTable;
import javax.swing.JTabbedPane;
import javax.swing.table.DefaultTableModel;
import javax.swing.SwingWorker;

/** Guarded purchasing tab; every database action uses the active selection off the EDT. */
final class NormalizedPurchaseReceiptPanel extends JPanel {
    private final JTextField supplier = field("supplier");
    private final JTextField product = field("product");
    private final JTextField quantity = field("quantity");
    private final JTextField price = field("price");
    private final JTextField orderDate = field("order-date");
    private final JTextField receiptDate = field("receipt-date");
    private final JButton addLine = button("add-line");
    private final JButton removeLine = button("remove-line");
    private final DefaultListModel<Line> draft = new DefaultListModel<>();
    private final JList<Line> draftView = new JList<>(draft);
    private final DefaultTableModel receiptRows = new DefaultTableModel(new Object[] {text("product"),
            text("ordered"), text("already-received"), text("remaining"), text("receive-now"), text("price")}, 0) {
        @Override public boolean isCellEditable(int row, int column) {
            return column == 4 && ((Integer) getValueAt(row, 3)) > 0;
        }
    };
    private final JTable review = new JTable(receiptRows);
    private final JButton fillRemaining = button("fill-remaining");
    private final JButton create = button("create");
    private final JButton load = button("load");
    private final JButton cancelRemainder = button("cancel-remainder");
    private final JButton confirmCancellation = button("confirm-cancellation");
    private Pending cancellation;
    private final JButton receive = button("receive");
    private final JButton balance = button("balance");
    private final JComboBox<Pending> orders = new JComboBox<>();
    private final JComboBox<HistoryOrder> historyOrders = new JComboBox<>();
    private final JButton loadHistory = button("history-load");
    private final JButton showHistory = button("history-show");
    private final JButton invoicePreview = button("invoice-preview");
    private final JTable historyTable;
    private List<HistoryRow> displayedHistory = List.of();
    private final JLabel historyOrderStatus = new JLabel();
    private final DefaultTableModel historyRows = new DefaultTableModel(new Object[] {text("history-delivery"),
            text("receipt-date"), text("history-order-row"), text("product"), text("quantity")}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTextArea status = new JTextArea(4, 60);
    private Selection selection;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedPurchaseReceiptPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-purchase-receipts");
        orders.setName("purchase-orders");
        draftView.setName("purchase-draft-lines");
        draftView.setVisibleRowCount(3);
        draftView.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        draftView.setCellRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focus) {
                var label = super.getListCellRendererComponent(list, lineText((Line) value), index, selected, focus);
                ((JLabel) label).putClientProperty("html.disable", true);
                return label;
            }
        });
        review.setName("purchase-review");
        review.putClientProperty("terminateEditOnFocusLost", true);
        status.setName("purchase-status");
        status.setEditable(false);
        status.setWrapStyleWord(true);
        status.setLineWrap(true);
        var form = new JPanel(new GridLayout(6, 2, 8, 4));
        addField(form, "supplier", supplier);
        addField(form, "product", product);
        addField(form, "quantity", quantity);
        addField(form, "price", price);
        addField(form, "order-date", orderDate);
        form.add(addLine);
        form.add(balance);
        historyTable = new JTable(historyRows);
        var purchasing = new JPanel(new BorderLayout(8, 8));
        purchasing.add(form, BorderLayout.NORTH);
        var center = new JPanel(new GridLayout(2, 1, 8, 8));
        var draftPanel = new JPanel(new BorderLayout());
        draftPanel.setBorder(javax.swing.BorderFactory.createTitledBorder(text("draft")));
        draftPanel.add(new JScrollPane(draftView), BorderLayout.CENTER);
        var draftActions = new JPanel();
        draftActions.add(removeLine);
        draftActions.add(create);
        draftPanel.add(draftActions, BorderLayout.SOUTH);
        center.add(draftPanel);
        var receiptPanel = new JPanel(new BorderLayout());
        receiptPanel.setBorder(javax.swing.BorderFactory.createTitledBorder(text("review")));
        var receiptActions = new JPanel(new GridLayout(2, 4, 8, 4));
        receiptActions.add(load);
        receiptActions.add(orders);
        receiptActions.add(receive);
        receiptActions.add(cancelRemainder);
        addField(receiptActions, "receipt-date", receiptDate);
        receiptActions.add(fillRemaining);
        receiptActions.add(confirmCancellation);
        receiptPanel.add(receiptActions, BorderLayout.NORTH);
        receiptPanel.add(new JScrollPane(review), BorderLayout.CENTER);
        center.add(receiptPanel);
        purchasing.add(center, BorderLayout.CENTER);
        var tabs = new JTabbedPane();
        tabs.addTab(text("tab"), purchasing);
        tabs.addTab(text("history-tab"), historyPanel());
        add(tabs, BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);
        orders.addActionListener(event -> {
            cancellation = null;
            if (review.isEditing()) review.getCellEditor().cancelCellEditing();
            receiptRows.setRowCount(0);
            var order = (Pending) orders.getSelectedItem();
            if (order != null) {
                for (var row : order.lines()) {
                    receiptRows.addRow(new Object[] {row.line().product(), row.line().quantity(), row.received(),
                            row.remaining(), 0, row.line().unitPrice().toEngineeringString()});
                }
            }
            controls();
        });
        fillRemaining.addActionListener(event -> {
            if (!available() || (review.isEditing() && !review.getCellEditor().stopCellEditing())) return;
            for (int i = 0; i < receiptRows.getRowCount(); i++) {
                receiptRows.setValueAt(receiptRows.getValueAt(i, 3), i, 4);
            }
        });
        draftView.addListSelectionListener(event -> controls());
        addLine.addActionListener(event -> addLine());
        removeLine.addActionListener(event -> {
            if (!available() || draftView.getSelectedIndex() < 0) return;
            draft.remove(draftView.getSelectedIndex());
            controls();
        });
        create.addActionListener(event -> create());
        load.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            orders.removeAllItems();
            run(lease, lease::pendingPurchases, list -> {
                list.forEach(orders::addItem);
                orders.setSelectedIndex(-1);
                status.setText(text(list.isEmpty() ? "empty" : "choose"));
            });
        });
        receive.addActionListener(event -> receive());
        cancelRemainder.addActionListener(event -> {
            if (!available() || !(orders.getSelectedItem() instanceof Pending order)) return;
            cancellation = order;
            status.setText(MessageFormat.format(text("cancel-review"), order.number()));
            controls();
        });
        confirmCancellation.addActionListener(event -> cancelRemainder());
        balance.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            var number = product.getText().strip();
            run(lease, () -> lease.purchaseStock(number), stock -> status.setText(stockText(stock)));
        });
        controls();
    }

    private JPanel historyPanel() {
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setName("purchase-history-panel");
        var actions = new JPanel();
        historyOrders.setName("purchase-history-orders");
        actions.add(loadHistory);
        actions.add(historyOrders);
        actions.add(showHistory);
        actions.add(invoicePreview);
        panel.add(actions, BorderLayout.NORTH);
        historyTable.setName("purchase-history-table");
        historyTable.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        historyTable.getSelectionModel().addListSelectionListener(event -> controls());
        panel.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        var historyNotes = new JPanel(new GridLayout(2, 1));
        historyOrderStatus.setName("purchase-history-order-status");
        historyNotes.add(historyOrderStatus);
        historyNotes.add(new JLabel(text("history-legend")));
        panel.add(historyNotes, BorderLayout.SOUTH);
        historyOrders.addActionListener(event -> {
            clearHistory();
            var order = (HistoryOrder) historyOrders.getSelectedItem();
            historyOrderStatus.setText(order != null && order.remainderCancelled() ? text("cancelled-history") : "");
            controls();
        });
        loadHistory.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            historyOrders.removeAllItems();
            run(lease, lease::purchaseHistoryOrders, list -> {
                list.forEach(historyOrders::addItem);
                historyOrders.setSelectedIndex(-1);
                status.setText(text(list.isEmpty() ? "history-no-orders" : "history-choose"));
            });
        });
        showHistory.addActionListener(event -> {
            if (!available() || !(historyOrders.getSelectedItem() instanceof HistoryOrder order)) return;
            var lease = selection;
            clearHistory();
            run(lease, () -> lease.purchaseHistory(order.id()), rows -> {
                displayedHistory = rows;
                for (var row : rows) historyRows.addRow(new Object[] {row.number(), row.date(),
                        row.orderRow() == null ? null : (long) row.orderRow() + 1, row.product(), row.quantity()});
                status.setText(text(rows.isEmpty() ? "history-empty" : "history-tab"));
            });
        });
        invoicePreview.addActionListener(event -> previewInvoice());
        return panel;
    }

    private void clearHistory() {
        displayedHistory = List.of();
        historyRows.setRowCount(0);
    }

    private boolean hasHistoryRow() {
        int row = historyTable.getSelectedRow();
        return row >= 0 && row < displayedHistory.size();
    }

    private void previewInvoice() {
        if (!available() || !hasHistoryRow() || !(historyOrders.getSelectedItem() instanceof HistoryOrder order)) return;
        long delivery = displayedHistory.get(historyTable.getSelectedRow()).deliveryId();
        var lease = selection;
        run(lease, () -> lease.purchaseInvoicePreview(order.id(), delivery), preview -> {
            String currency = preview.currency() == null ? text("invoice-no-currency") : preview.currency();
            String header = MessageFormat.format(text("invoice-header"), Integer.toString(preview.orderNumber()),
                    Integer.toString(preview.deliveryNumber()), preview.deliveryDate(), preview.supplierNumber(), currency);
            String lines = preview.rows().stream().map(row -> MessageFormat.format(text("invoice-line"),
                    Long.toString((long) row.orderRow() + 1), row.product(), Integer.toString(row.quantity()),
                    row.unitPrice().toPlainString(), row.amount().stripTrailingZeros().toPlainString()))
                    .collect(Collectors.joining("\n"));
            status.setText(header + "\n" + lines + "\n" + MessageFormat.format(text("invoice-subtotal"),
                    preview.subtotal().stripTrailingZeros().toPlainString(), currency));
            status.setCaretPosition(0);
        });
    }

    private void addLine() {
        if (!available()) return;
        try {
            var number = product.getText().strip();
            var count = Integer.parseInt(quantity.getText().strip());
            var unitPrice = new BigDecimal(price.getText().strip().replace(',', '.'));
            if (number.isEmpty() || count <= 0 || unitPrice.signum() < 0) {
                status.setText(text("invalid"));
                return;
            }
            draft.addElement(new Line(number, count, unitPrice));
            quantity.setText("");
            price.setText("");
            status.setText(text("line-added"));
            controls();
        } catch (NumberFormatException failure) {
            status.setText(text("invalid"));
        }
    }

    private void create() {
        if (!available() || draft.isEmpty()) return;
        if (!quantity.getText().isBlank() || !price.getText().isBlank()) {
            status.setText(text("unsaved-line"));
            return;
        }
        var lease = selection;
        try {
            var orderDraft = new OrderDraft(supplier.getText().strip(), LocalDate.parse(orderDate.getText().strip()),
                    Collections.list(draft.elements()));
            run(lease, () -> lease.createPurchase(orderDraft), order -> {
                draft.clear();
                orders.removeAllItems();
                orders.addItem(order);
                orders.setSelectedIndex(-1);
                status.setText(MessageFormat.format(text("created"), order.number()));
            });
        } catch (DateTimeParseException failure) {
            status.setText(text("invalid"));
        }
    }

    private void receive() {
        if (!available() || !(orders.getSelectedItem() instanceof Pending order)) return;
        if (review.isEditing() && !review.getCellEditor().stopCellEditing()) return;
        var lease = selection;
        try {
            var date = LocalDate.parse(receiptDate.getText().strip());
            List<Integer> amounts = new ArrayList<>();
            for (int i = 0; i < receiptRows.getRowCount(); i++) {
                amounts.add(Integer.parseInt(receiptRows.getValueAt(i, 4).toString().strip()));
            }
            run(lease, () -> lease.receivePurchase(order, date, amounts), receipt -> {
                clearHistory();
                orders.removeAllItems();
                if (receipt.remainingOrder() != null) orders.addItem(receipt.remainingOrder());
                String statusKey = receipt.remainingOrder() == null ? "received" : "received-partial";
                status.setText(MessageFormat.format(text(statusKey), receipt.number()) + "\n" + receipt.stock().stream()
                        .map(NormalizedPurchaseReceiptPanel::stockText).collect(Collectors.joining("\n")));
                status.setCaretPosition(0);
            });
        } catch (DateTimeParseException | NumberFormatException failure) {
            status.setText(text("invalid"));
        }
    }

    private void cancelRemainder() {
        var order = cancellation;
        if (!available() || order == null || order != orders.getSelectedItem()) return;
        var lease = selection;
        cancellation = null;
        run(lease, () -> lease.cancelPurchaseRemainder(order), stock -> {
            orders.removeItem(order);
            historyOrders.removeAllItems();
            historyRows.setRowCount(0);
            status.setText(MessageFormat.format(text("cancelled"), order.number()) + "\n" + stock.stream()
                    .map(NormalizedPurchaseReceiptPanel::stockText).collect(Collectors.joining("\n")));
            status.setCaretPosition(0);
        });
    }

    void replaceSelection(Selection lease) {
        revision++;
        selection = lease;
        cancellation = null;
        historyOrders.removeAllItems();
        clearHistory();
        orders.removeAllItems();
        draft.clear();
        for (var field : fields()) field.setText("");
        status.setText(lease == null ? "" : text("instructions"));
        setBusy(false);
        controls();
    }

    void setHostAvailable(boolean available) { hostAvailable = available; controls(); }
    boolean isBusy() { return busy; }
    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private boolean available() {
        return hostAvailable && !busy && selection != null && selection.isActive() && !selection.isBlocked();
    }

    private void controls() {
        boolean enabled = available();
        for (var field : fields()) field.setEnabled(enabled);
        for (var button : new JButton[] {addLine, load, balance}) button.setEnabled(enabled);
        draftView.setEnabled(enabled);
        create.setEnabled(enabled && !draft.isEmpty());
        removeLine.setEnabled(enabled && draftView.getSelectedIndex() >= 0);
        orders.setEnabled(enabled && orders.getItemCount() > 0);
        boolean receiving = enabled && orders.getSelectedIndex() >= 0;
        loadHistory.setEnabled(enabled);
        historyOrders.setEnabled(enabled && historyOrders.getItemCount() > 0);
        showHistory.setEnabled(enabled && historyOrders.getSelectedIndex() >= 0);
        historyTable.setEnabled(enabled);
        invoicePreview.setEnabled(enabled && historyOrders.getSelectedIndex() >= 0 && hasHistoryRow());
        review.setEnabled(receiving && cancellation == null);
        fillRemaining.setEnabled(receiving && cancellation == null);
        receive.setEnabled(receiving && cancellation == null);
        cancelRemainder.setEnabled(receiving && cancellation == null);
        confirmCancellation.setEnabled(receiving && cancellation != null);
    }

    private JTextField[] fields() { return new JTextField[] {supplier, product, quantity, price, orderDate, receiptDate}; }

    private <T> void run(Selection lease, Callable<T> work, Consumer<T> success) {
        cancellation = null;
        long request = ++revision;
        setBusy(true);
        controls();
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (revision != request || selection != lease) return;
                try {
                    var result = get();
                    if (lease.isActive() && !lease.isBlocked()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    orders.removeAllItems();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    orders.removeAllItems();
                    status.setText(failure.getCause() instanceof IllegalArgumentException
                            ? failure.getCause().getMessage() : text("failed"));
                } finally {
                    setBusy(false);
                    controls();
                }
            }
        }.execute();
    }

    private static void addField(JPanel panel, String key, JTextField input) {
        var label = new JLabel(text(key));
        label.setLabelFor(input);
        panel.add(label);
        panel.add(input);
    }

    private static JTextField field(String key) {
        var value = new JTextField(20);
        value.setName("purchase-" + key);
        return value;
    }

    private static JButton button(String key) {
        var value = new JButton(text(key));
        value.setName("purchase-" + key);
        return value;
    }

    private static String lineText(Line line) {
        return line.product() + " × " + line.quantity() + " / " + line.unitPrice().toEngineeringString();
    }

    private static String stockText(Stock stock) {
        return MessageFormat.format(text("stock"), stock.product(), stock.onHand(), stock.ordered());
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.purchase." + key); }
}
