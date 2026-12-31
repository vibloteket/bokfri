package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductReview;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductSettings;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/** Guarded article register maintenance; JDBC work runs off the EDT. */
final class NormalizedProductDescriptionPanel extends JPanel {
    private record Choice(ProductReview snapshot) {
        @Override public String toString() { return snapshot.id() + " : " + snapshot.number() + (snapshot.expired() ? " (" + text("inactive") + ")" : ""); }
    }

    private final JComboBox<Choice> choices = new JComboBox<>();
    private final JButton load = new JButton(text("load"));
    private final JButton save = new JButton(text("save"));
    private final JButton create = new JButton(text("new"));
    private final JButton delete = new JButton(text("delete"));
    private final JTextField number = field("number");
    private final JTextField selling = field("selling");
    private final JTextField purchase = field("purchase");
    private final JTextField stockPrice = field("stockPrice");
    private final JTextField location = field("location");
    private final JTextField orderPoint = field("orderPoint");
    private final JTextField orderCount = field("orderCount");
    private final JCheckBox stock = new JCheckBox(text("stock"));
    private final JTextArea input = new JTextArea(5, 50);
    private final JCheckBox missing = new JCheckBox(text("missing"));
    private final JTextArea status = new JTextArea(2, 50);
    private Selection lease;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;
    private String displayed;
    private String displayedLocation;
    private boolean creating;

    NormalizedProductDescriptionPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-product-descriptions");
        choices.setName("product-description-choice");
        load.setName("product-description-load");
        save.setName("product-description-save");
        create.setName("product-description-new");
        delete.setName("product-description-delete");
        stock.setName("product-description-stock");
        input.setName("product-description-input");
        missing.setName("product-description-missing");
        status.setName("product-description-status");
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        var actions = new JPanel();
        actions.add(load);
        actions.add(choices);
        actions.add(create);
        actions.add(save);
        actions.add(delete);
        add(actions, BorderLayout.NORTH);
        var form = new JPanel(new BorderLayout());
        var label = new JLabel(text("description"));
        label.setLabelFor(input);
        form.add(label, BorderLayout.NORTH);
        form.add(new JScrollPane(input), BorderLayout.CENTER);
        form.add(missing, BorderLayout.SOUTH);
        var settings = new JPanel(new GridLayout(0, 2, 6, 2));
        addField(settings, "number", number);
        addField(settings, "selling", selling);
        addField(settings, "purchase", purchase);
        addField(settings, "stockPrice", stockPrice);
        addField(settings, "location", location);
        addField(settings, "orderPoint", orderPoint);
        addField(settings, "orderCount", orderCount);
        settings.add(stock);
        var editor = new JPanel(new BorderLayout(8, 8));
        editor.add(settings, BorderLayout.NORTH);
        editor.add(form, BorderLayout.CENTER);
        add(new JScrollPane(editor), BorderLayout.CENTER);
        add(new JScrollPane(status), BorderLayout.SOUTH);
        choices.addActionListener(event -> {
            if (choices.getSelectedItem() instanceof Choice choice) {
                creating = false;
                populate(choice.snapshot().number(), choice.snapshot().settings());
            } else if (!creating) {
                populate(null, null);
            }
            controls();
        });
        missing.addActionListener(event -> controls());
        load.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            clear();
            run(current::productReviews, products -> {
                // Disable intermediate combo selection events while building the list.
                var items = products.stream().map(Choice::new).toArray(Choice[]::new);
                var model = new DefaultComboBoxModel<>(items);
                model.setSelectedItem(null);
                choices.setModel(model);
                status.setText(text(products.isEmpty() ? "empty" : "instructions"));
            });
        });
        create.addActionListener(event -> {
            if (!available()) return;
            creating = true;
            choices.setSelectedIndex(-1);
            populate(null, null);
            missing.setSelected(false);
            selling.setText("0");
            status.setText(text("newinstructions"));
            controls();
            number.requestFocusInWindow();
        });
        save.addActionListener(event -> save());
        delete.addActionListener(event -> {
            if (!available() || !(choices.getSelectedItem() instanceof Choice choice)) return;
            var current = lease;
            var expected = choice.snapshot();
            String prompt = MessageFormat.format(text("confirmdelete"), expected.number());
            if (JOptionPane.showConfirmDialog(this, prompt, text("delete"), JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION || lease != current || !available()) return;
            run(() -> current.deleteArticle(expected), removed -> {
                clear();
                status.setText(text(removed ? "deleted" : "stale"));
            });
        });
        replaceSelection(null);
    }

    private static JTextField field(String key) {
        var field = new JTextField(16);
        field.setName("product-description-" + key);
        return field;
    }

    private static void addField(JPanel panel, String key, JTextField field) {
        var label = new JLabel(text(key));
        label.setLabelFor(field);
        panel.add(label);
        panel.add(field);
    }

    private void populate(String articleNumber, ProductSettings settings) {
        number.setText(articleNumber);
        input.setText(settings == null ? null : settings.description());
        displayed = input.getText();
        missing.setSelected(settings == null || settings.description() == null);
        selling.setText(settings == null ? "" : amountText(settings.sellingPrice()));
        purchase.setText(settings == null ? "" : amountText(settings.purchasePrice()));
        stockPrice.setText(settings == null ? "" : amountText(settings.stockPrice()));
        location.setText(settings == null ? null : settings.location());
        displayedLocation = location.getText();
        orderPoint.setText(settings == null || settings.orderPoint() == null ? "" : settings.orderPoint().toString());
        orderCount.setText(settings == null || settings.orderCount() == null ? "" : settings.orderCount().toString());
        stock.setSelected(settings != null && settings.stockGoods());
    }

    private static String amountText(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString();
    }

    private static BigDecimal amount(JTextField field) {
        String value = field.getText().strip();
        if (value.isEmpty()) return null;
        if (!value.matches("-?[0-9]+([.,][0-9]+)?")) throw new NumberFormatException();
        return new BigDecimal(value.replace(',', '.')).stripTrailingZeros();
    }

    private static Integer quantity(JTextField field) {
        String value = field.getText().strip();
        return value.isEmpty() ? null : Integer.valueOf(value);
    }

    private void clear() {
        creating = false;
        choices.removeAllItems();
        populate(null, null);
    }

    private void save() {
        if (!available()) return;
        var current = lease;
        var choice = (Choice) choices.getSelectedItem();
        if (!creating && choice == null) return;
        var expected = choice == null ? null : choice.snapshot();
        var before = expected == null ? null : expected.settings();
        String edited = input.getText();
        // Preserve unchanged text, even if a Swing component normalized its representation.
        String description = missing.isSelected() ? null
                : before != null && edited.equals(displayed) && before.description() != null ? before.description() : edited;
        String storage = location.getText();
        if (before != null && storage.equals(displayedLocation)) storage = before.location();
        else if (storage.isEmpty()) storage = null;
        ProductSettings values;
        try {
            values = new ProductSettings(description, amount(selling), amount(purchase), amount(stockPrice),
                    stock.isSelected(), storage, quantity(orderPoint), quantity(orderCount));
        } catch (NumberFormatException invalid) {
            status.setText(text("invalidnumber"));
            return;
        }
        String articleNumber = number.getText();
        boolean newArticle = creating;
        boolean onlyDescription = before != null && before.equals(new ProductSettings(before.description(),
                values.sellingPrice(), values.purchasePrice(), values.stockPrice(), values.stockGoods(), values.location(),
                values.orderPoint(), values.orderCount()));
        run(() -> newArticle ? current.createArticle(articleNumber, values) : current.updateArticle(expected, values), saved -> {
            clear();
            status.setText(text(!saved ? "stale" : newArticle ? "created" : onlyDescription ? "saved" : "settingssaved"));
        });
    }

    void replaceSelection(Selection value) {
        revision++;
        lease = value;
        clear();
        status.setText(value == null ? "" : text("instructions"));
        setBusy(false);
        controls();
    }

    boolean isBusy() { return busy; }
    void setHostAvailable(boolean value) { hostAvailable = value; controls(); }

    private boolean available() {
        return hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked();
    }

    private void controls() {
        boolean enabled = available();
        boolean selected = choices.getSelectedIndex() >= 0;
        boolean editing = enabled && (selected || creating);
        load.setEnabled(enabled);
        choices.setEnabled(enabled && choices.getItemCount() > 0);
        create.setEnabled(enabled);
        save.setEnabled(editing);
        delete.setEnabled(enabled && selected);
        number.setEditable(enabled && creating);
        for (var field : List.of(selling, purchase, stockPrice, location, orderPoint, orderCount)) {
            field.setEditable(editing);
        }
        stock.setEnabled(editing);
        missing.setEnabled(editing);
        input.setEditable(editing && !missing.isSelected());
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        firePropertyChange("busy", before, value);
    }

    private <T> void run(Callable<T> work, Consumer<T> success) {
        var current = lease;
        long request = ++revision;
        setBusy(true);
        controls();
        status.setText(text("working"));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (revision != request || lease != current) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    clear();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    if (failure.getCause() instanceof IllegalArgumentException invalid) {
                        status.setText(invalid.getMessage());
                    } else {
                        clear();
                        status.setText(text("failed"));
                    }
                } finally {
                    setBusy(false);
                    controls();
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.productdescription." + key); }
}
