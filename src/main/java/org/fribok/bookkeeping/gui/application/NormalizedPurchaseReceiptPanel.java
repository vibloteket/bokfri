package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/** Guarded purchasing tab; every database action uses the active selection off the EDT. */
final class NormalizedPurchaseReceiptPanel extends JPanel {
    private final JTextField supplier = field("supplier");
    private final JTextField product = field("product");
    private final JTextField quantity = field("quantity");
    private final JTextField price = field("price");
    private final JTextField orderDate = field("order-date");
    private final JTextField receiptDate = field("receipt-date");
    private final JButton create = button("create");
    private final JButton load = button("load");
    private final JButton receive = button("receive");
    private final JButton balance = button("balance");
    private final JComboBox<Pending> orders = new JComboBox<>();
    private final JTextArea status = new JTextArea(4, 60);
    private Selection selection;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedPurchaseReceiptPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-purchase-receipts");
        orders.setName("purchase-orders");
        status.setName("purchase-status");
        status.setEditable(false);
        status.setWrapStyleWord(true);
        status.setLineWrap(true);
        var form = new JPanel(new GridLayout(8, 2, 8, 4));
        addField(form, "supplier", supplier);
        addField(form, "product", product);
        addField(form, "quantity", quantity);
        addField(form, "price", price);
        addField(form, "order-date", orderDate);
        form.add(create);
        form.add(balance);
        form.add(load);
        form.add(orders);
        addField(form, "receipt-date", receiptDate);
        add(form, BorderLayout.NORTH);
        var lower = new JPanel(new BorderLayout());
        lower.add(receive, BorderLayout.NORTH);
        lower.add(new JScrollPane(status), BorderLayout.CENTER);
        add(lower, BorderLayout.CENTER);
        orders.addActionListener(event -> controls());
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
        balance.addActionListener(event -> {
            if (!available()) return;
            var lease = selection;
            var number = product.getText().strip();
            run(lease, () -> lease.purchaseStock(number), stock -> status.setText(stockText(stock)));
        });
        controls();
    }

    private void create() {
        if (!available()) return;
        var lease = selection;
        try {
            var draft = new OrderDraft(supplier.getText().strip(), product.getText().strip(),
                    LocalDate.parse(orderDate.getText().strip()), Integer.parseInt(quantity.getText().strip()),
                    new BigDecimal(price.getText().strip().replace(',', '.')));
            run(lease, () -> lease.createPurchase(draft), order -> {
                orders.removeAllItems();
                orders.addItem(order);
                orders.setSelectedIndex(-1);
                status.setText(MessageFormat.format(text("created"), order.number()));
            });
        } catch (NumberFormatException | DateTimeParseException failure) {
            status.setText(text("invalid"));
        }
    }

    private void receive() {
        if (!available() || !(orders.getSelectedItem() instanceof Pending order)) return;
        var lease = selection;
        try {
            var date = LocalDate.parse(receiptDate.getText().strip());
            run(lease, () -> lease.receivePurchase(order, date), receipt -> {
                orders.removeAllItems();
                status.setText(MessageFormat.format(text("received"), receipt.number()) + "\n" + stockText(receipt.stock()));
            });
        } catch (DateTimeParseException failure) {
            status.setText(text("invalid"));
        }
    }

    void replaceSelection(Selection lease) {
        revision++;
        selection = lease;
        orders.removeAllItems();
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
        for (var button : new JButton[] {create, load, balance}) button.setEnabled(enabled);
        orders.setEnabled(enabled && orders.getItemCount() > 0);
        receive.setEnabled(enabled && orders.getSelectedIndex() >= 0);
    }

    private JTextField[] fields() { return new JTextField[] {supplier, product, quantity, price, orderDate, receiptDate}; }

    private <T> void run(Selection lease, Callable<T> work, Consumer<T> success) {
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

    private static String stockText(Stock stock) {
        return MessageFormat.format(text("stock"), stock.product(), stock.onHand(), stock.ordered());
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.purchase." + key); }
}
