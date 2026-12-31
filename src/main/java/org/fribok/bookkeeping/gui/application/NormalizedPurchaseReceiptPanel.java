package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSIntegerCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSIntegerRenderer;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.CopySource;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.HistoryOrder;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.HistoryRow;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.InvoiceLink;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Line;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.OrderDraft;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Pending;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Stock;

import org.fribok.bookkeeping.service.purchase.NormalizedReceiptInvoiceDraft.Input;
import org.fribok.bookkeeping.service.purchase.NormalizedReceiptInvoicePreview.Preview;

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
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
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
    private final JComboBox<CopySource> copySources = new JComboBox<>();
    private final JButton loadCopySources = button("copy-load");
    private final JButton copyOrder = button("copy-draft");
    private final JButton invoicePreview = button("invoice-preview");
    private final JTextField invoiceDate = field("invoice-date");
    private final JTextField invoiceDue = field("invoice-due");
    private final JTextField invoiceReference = field("invoice-reference");
    private final JTextField invoiceVat = field("invoice-vat");
    private final JTextField invoiceAccount = field("invoice-account");
    private final JTextField invoiceCurrency = field("invoice-currency");
    private final JTextField invoiceRate = field("invoice-rate");
    private final JButton reviewInvoice = button("invoice-review");
    private final JButton saveInvoice = button("invoice-save");
    private final JPanel invoiceForm = new JPanel(new GridLayout(5, 4, 8, 4));
    private final Consumer<Selection> invoiceCreated;
    private Preview invoiceBasis;
    private Input reviewedInput;
    private final JTable historyTable;
    private List<HistoryRow> displayedHistory = List.of();
    private final JLabel historyOrderStatus = new JLabel();
    private final DefaultTableModel historyRows = new DefaultTableModel(new Object[] {text("history-delivery"),
            text("receipt-date"), text("history-order-row"), text("product"), text("quantity"), text("history-invoice")}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTextArea status = new JTextArea(4, 60);
    private Selection selection;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedPurchaseReceiptPanel(Consumer<Selection> invoiceCreated) {
        super(new BorderLayout(8, 8));
        this.invoiceCreated = invoiceCreated;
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
        review.getColumnModel().getColumn(4).setCellEditor(new SSIntegerCellEditor());
        review.getColumnModel().getColumn(4).setCellRenderer(new SSIntegerRenderer());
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
        var copyActions = new JPanel();
        copySources.setName("purchase-copy-sources");
        copyActions.add(loadCopySources);
        copyActions.add(copySources);
        copyActions.add(copyOrder);
        draftPanel.add(copyActions, BorderLayout.NORTH);
        loadCopySources.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            run(lease, lease::purchaseCopySources, list -> {
                copySources.removeAllItems();
                list.forEach(copySources::addItem);
                copySources.setSelectedIndex(-1);
                status.setText(text("copy-choose"));
            });
        });
        copySources.addActionListener(event -> {
            if (available() && copySources.getSelectedItem() instanceof CopySource source && !source.tracked()) {
                status.setText(text("copy-migrated"));
            }
            controls();
        });
        copyOrder.addActionListener(event -> copyOrder());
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
                            row.remaining(), 0, GuiNumbers.display(row.line().unitPrice())});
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
        historyTable.getSelectionModel().addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            if (invoiceBasis != null && (!hasHistoryRow()
                    || displayedHistory.get(historyTable.getSelectedRow()).deliveryId() != invoiceBasis.deliveryId())) {
                clearInvoiceBasis();
                status.setText(text("history-tab"));
            }
            controls();
        });
        panel.add(new JScrollPane(historyTable), BorderLayout.CENTER);
        var detail = new JPanel(new BorderLayout());
        var historyNotes = new JPanel(new GridLayout(2, 1));
        historyOrderStatus.setName("purchase-history-order-status");
        historyNotes.add(historyOrderStatus);
        historyNotes.add(new JLabel(text("history-legend")));
        detail.add(historyNotes, BorderLayout.NORTH);
        addField(invoiceForm, "invoice-date", invoiceDate);
        addField(invoiceForm, "invoice-due", invoiceDue);
        addField(invoiceForm, "invoice-reference", invoiceReference);
        addField(invoiceForm, "invoice-vat", invoiceVat);
        addField(invoiceForm, "invoice-account", invoiceAccount);
        addField(invoiceForm, "invoice-currency", invoiceCurrency);
        addField(invoiceForm, "invoice-rate", invoiceRate);
        invoiceForm.add(reviewInvoice);
        invoiceForm.add(saveInvoice);
        detail.add(invoiceForm, BorderLayout.CENTER);
        panel.add(detail, BorderLayout.SOUTH);
        var edits = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { changed(); }
            @Override public void removeUpdate(DocumentEvent event) { changed(); }
            @Override public void changedUpdate(DocumentEvent event) { changed(); }
            private void changed() {
                if (reviewedInput == null) return;
                reviewedInput = null;
                status.setText(text("invoice-review-again"));
                controls();
            }
        };
        for (var field : invoiceFields()) field.getDocument().addDocumentListener(edits);
        reviewInvoice.addActionListener(event -> reviewInvoice());
        saveInvoice.addActionListener(event -> saveInvoice());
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
                        row.orderRow() == null ? null : (long) row.orderRow() + 1, row.product(), row.quantity(), invoiceLabel(row.invoice())});
                status.setText(text(rows.isEmpty() ? "history-empty" : "history-tab"));
            });
        });
        invoicePreview.addActionListener(event -> previewInvoice());
        return panel;
    }

    private void clearHistory() {
        clearInvoiceBasis();
        displayedHistory = List.of();
        historyRows.setRowCount(0);
    }

    private boolean hasHistoryRow() {
        int row = historyTable.getSelectedRow();
        return row >= 0 && row < displayedHistory.size();
    }

    private boolean canPreviewInvoice() {
        return hasHistoryRow() && displayedHistory.get(historyTable.getSelectedRow()).invoice() == null;
    }

    private static String invoiceLabel(InvoiceLink link) {
        if (link == null) return "";
        return link.number() == null ? MessageFormat.format(text("history-invoice-id"), Long.toString(link.id()))
                : Integer.toString(link.number());
    }

    private void previewInvoice() {
        if (!available() || !canPreviewInvoice() || !(historyOrders.getSelectedItem() instanceof HistoryOrder order)) return;
        long delivery = displayedHistory.get(historyTable.getSelectedRow()).deliveryId();
        var lease = selection;
        clearInvoiceBasis();
        run(lease, () -> lease.purchaseInvoicePreview(order.id(), delivery), preview -> {
            invoiceBasis = preview;
            invoiceCurrency.setText(preview.currency());
            invoiceRate.setText(preview.currencyRate() == null ? "" : GuiNumbers.display(preview.currencyRate()));
            String currency = preview.currency() == null ? text("invoice-no-currency") : preview.currency();
            status.setText(invoiceSummary(preview, currency) + "\n" + MessageFormat.format(text("invoice-subtotal"),
                    GuiNumbers.display(preview.subtotal()), currency));
            status.setCaretPosition(0);
        });
    }

    private static String invoiceSummary(Preview preview, String currency) {
        String header = MessageFormat.format(text("invoice-header"), Integer.toString(preview.orderNumber()),
                Integer.toString(preview.deliveryNumber()), preview.deliveryDate(), preview.supplierNumber(), currency);
        String lines = preview.rows().stream().map(row -> MessageFormat.format(text("invoice-line"),
                Long.toString((long) row.orderRow() + 1), row.product(), Integer.toString(row.quantity()),
                GuiNumbers.display(row.unitPrice()), GuiNumbers.display(row.amount())))
                .collect(Collectors.joining("\n"));
        return header + "\n" + lines;
    }

    private void reviewInvoice() {
        if (!available() || invoiceBasis == null) return;
        try {
            var input = new Input(LocalDate.parse(invoiceDate.getText().strip()),
                    LocalDate.parse(invoiceDue.getText().strip()), invoiceReference.getText().strip(),
                    decimal(invoiceVat), Integer.parseInt(invoiceAccount.getText().strip()),
                    invoiceCurrency.getText().strip(), decimal(invoiceRate));
            if (input.reference().isEmpty() || input.currency().isEmpty() || input.costAccount() <= 0
                    || input.dueDate().isBefore(input.invoiceDate()) || input.vat().signum() < 0
                    || input.currencyRate().signum() <= 0) {
                throw new IllegalArgumentException();
            }
            reviewedInput = input;
            var total = invoiceBasis.subtotal().add(input.vat());
            status.setText(invoiceSummary(invoiceBasis, input.currency()) + "\n" + MessageFormat.format(
                    text("invoice-confirm"), input.reference(), input.invoiceDate(), input.dueDate(),
                    GuiNumbers.display(input.vat()), GuiNumbers.display(total), input.currency(),
                    input.costAccount(), GuiNumbers.display(input.currencyRate())));
            status.setCaretPosition(0);
        } catch (IllegalArgumentException | DateTimeParseException failure) {
            reviewedInput = null;
            status.setText(text("invoice-invalid"));
        }
        controls();
    }

    private static BigDecimal decimal(JTextField field) {
        var value = GuiNumbers.parse(field.getText()).stripTrailingZeros();
        if (value.scale() > 30 || (long) value.precision() - value.scale() > 70) throw new IllegalArgumentException();
        return value;
    }

    private void saveInvoice() {
        if (!available() || invoiceBasis == null || reviewedInput == null) return;
        var lease = selection;
        var basis = invoiceBasis;
        var input = reviewedInput;
        clearInvoiceBasis();
        run(lease, () -> lease.createReceiptInvoiceDraft(basis, input), result -> {
            var link = new InvoiceLink(result.id(), result.number());
            displayedHistory = displayedHistory.stream().map(row -> row.deliveryId() == basis.deliveryId()
                    ? new HistoryRow(row.deliveryId(), row.number(), row.date(), row.orderRow(), row.product(),
                            row.quantity(), link) : row).toList();
            for (int i = 0; i < displayedHistory.size(); i++) {
                historyRows.setValueAt(invoiceLabel(displayedHistory.get(i).invoice()), i, 5);
            }
            status.setText(MessageFormat.format(text("invoice-created"), Integer.toString(result.number())));
            invoiceCreated.accept(lease);
        });
    }

    private void clearInvoiceBasis() {
        invoiceBasis = null;
        reviewedInput = null;
        for (var field : invoiceFields()) field.setText("");
    }

    private JTextField[] invoiceFields() {
        return new JTextField[] {invoiceDate, invoiceDue, invoiceReference, invoiceVat, invoiceAccount,
                invoiceCurrency, invoiceRate};
    }

    private void copyOrder() {
        if (!available() || !(copySources.getSelectedItem() instanceof CopySource source)) return;
        var lease = selection;
        if (!draft.isEmpty() && javax.swing.JOptionPane.showConfirmDialog(this, text("copy-replace"),
                text("copy-draft"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION) return;
        if (!available() || selection != lease || copySources.getSelectedItem() != source) return;
        final LocalDate date;
        try {
            date = LocalDate.parse(orderDate.getText().strip());
        } catch (DateTimeParseException failure) {
            status.setText(text("invalid"));
            return;
        }
        run(lease, () -> lease.copyPurchaseDraft(source.id(), date), copy -> {
            draft.clear();
            copy.lines().forEach(draft::addElement);
            supplier.setText(copy.supplier());
            status.setText(text("copy-ready"));
        });
    }

    private void addLine() {
        if (!available()) return;
        try {
            var number = product.getText().strip();
            var count = GuiNumbers.parseInteger(quantity.getText());
            var unitPrice = GuiNumbers.parse(price.getText());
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
                amounts.add(GuiNumbers.parseInteger(java.util.Objects.toString(receiptRows.getValueAt(i, 4), "")));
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
        copySources.removeAllItems();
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
        loadCopySources.setEnabled(enabled);
        copySources.setEnabled(enabled && copySources.getItemCount() > 0);
        copyOrder.setEnabled(enabled && copySources.getSelectedIndex() >= 0);
        draftView.setEnabled(enabled);
        create.setEnabled(enabled && !draft.isEmpty());
        removeLine.setEnabled(enabled && draftView.getSelectedIndex() >= 0);
        orders.setEnabled(enabled && orders.getItemCount() > 0);
        boolean receiving = enabled && orders.getSelectedIndex() >= 0;
        loadHistory.setEnabled(enabled);
        historyOrders.setEnabled(enabled && historyOrders.getItemCount() > 0);
        showHistory.setEnabled(enabled && historyOrders.getSelectedIndex() >= 0);
        historyTable.setEnabled(enabled);
        invoicePreview.setEnabled(enabled && historyOrders.getSelectedIndex() >= 0 && canPreviewInvoice());
        invoiceForm.setVisible(invoiceBasis != null);
        for (var field : invoiceFields()) field.setEnabled(enabled && invoiceBasis != null);
        if (invoiceBasis != null) {
            invoiceCurrency.setEditable(invoiceBasis.currency() == null);
            invoiceRate.setEditable(invoiceBasis.currencyRate() == null);
        }
        reviewInvoice.setEnabled(enabled && invoiceBasis != null);
        saveInvoice.setEnabled(enabled && invoiceBasis != null && reviewedInput != null);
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
        return line.product() + " × " + line.quantity() + " / " + GuiNumbers.display(line.unitPrice());
    }

    private static String stockText(Stock stock) {
        return MessageFormat.format(text("stock"), stock.product(), stock.onHand(), stock.ordered());
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.purchase." + key); }
}
