package org.fribok.bookkeeping.gui.application;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedOpeningBalanceCommands;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

/** Explicit initial balances only; background JDBC and EDT-only, fenced preview/confirmation. */
public final class NormalizedOpeningBalancesPanel extends JPanel implements AutoCloseable {
    private record Choice(NormalizedOpeningBalanceCommands.Account value) {
        public String toString() {
            return value == null
                    ? text("chooseaccount")
                    : value.number() + " : " + literal(value.description());
        }
    }

    private final JComboBox<Choice> account = new JComboBox<>();
    private final JTextField amount = new JTextField(18);
    private final JButton load = new JButton(text("load"));
    private final JButton add = new JButton(text("add"));
    private final JButton remove = new JButton(text("remove"));
    private final JButton preview = new JButton(text("preview"));
    private final JButton carry = new JButton(text("carry"));
    private final JButton reconcile = new JButton(text("reconcile"));
    private final JButton compare = new JButton(text("compare"));
    private final JButton confirm = new JButton(text("confirm"));
    private final JTextArea header = new JTextArea(7, 80);
    private final JTextArea status = new JTextArea(3, 80);
    private final DefaultTableModel model =
            new DefaultTableModel(
                    new String[] {text("account"), text("description"), text("amount")}, 0) {
                public boolean isCellEditable(int row, int col) {
                    return false;
                }
            };
    private final JTable rows = new JTable(model);
    private final ArrayList<NormalizedOpeningBalanceCommands.Entry> entries = new ArrayList<>();
    private Selection selection;
    private NormalizedOpeningBalanceCommands.Preview token;
    private boolean busy;
    private boolean closed;
    private boolean hostAvailable = true;
    private long revision;

    /** Constructs without storage access or inferred accounts/amounts. Requires EDT. */
    public NormalizedOpeningBalancesPanel() {
        super(new BorderLayout(8, 8));
        requireEdt();
        setName("workspace-opening-balances");
        account.setName("opening-account");
        amount.setName("opening-amount");
        load.setName("opening-load");
        add.setName("opening-add");
        remove.setName("opening-remove");
        preview.setName("opening-preview");
        compare.setName("opening-compare");
        carry.setName("opening-carry");
        reconcile.setName("opening-reconcile");
        confirm.setName("opening-confirm");
        rows.setName("opening-rows");
        header.setName("opening-header");
        status.setName("opening-status");
        account.addItem(new Choice(null));
        header.setEditable(false);
        status.setEditable(false);
        header.setLineWrap(true);
        status.setLineWrap(true);
        header.setWrapStyleWord(true);
        status.setWrapStyleWord(true);
        JPanel input = new JPanel();
        input.add(load);
        input.add(account);
        input.add(amount);
        input.add(add);
        input.add(remove);
        JPanel top = new JPanel(new BorderLayout());
        top.add(input, BorderLayout.NORTH);
        top.add(new JScrollPane(header));
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(rows));
        JPanel actions = new JPanel();
        actions.add(compare);
        actions.add(carry);
        actions.add(reconcile);
        actions.add(preview);
        actions.add(confirm);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(new JScrollPane(status));
        bottom.add(actions, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        load.addActionListener(e -> load());
        add.addActionListener(e -> addEntry());
        remove.addActionListener(e -> removeEntry());
        compare.addActionListener(e -> compare());
        carry.addActionListener(e -> carryForward(false));
        reconcile.addActionListener(e -> carryForward(true));
        preview.addActionListener(e -> preview());
        confirm.addActionListener(e -> confirm());
        account.addActionListener(e -> invalidatePreview());
        amount.getDocument()
                .addDocumentListener(
                        new DocumentListener() {
                            public void insertUpdate(DocumentEvent e) {
                                invalidatePreview();
                            }

                            public void removeUpdate(DocumentEvent e) {
                                invalidatePreview();
                            }

                            public void changedUpdate(DocumentEvent e) {
                                invalidatePreview();
                            }
                        });
        rows.getSelectionModel().addListSelectionListener(e -> controls());
        status.setText(text("instructions"));
        controls();
    }

    /** Replaces context, clearing all draft state and fencing outstanding callbacks. */
    public void replaceSelection(Selection value) {
        requireEdt();
        if (closed) {
            return;
        }
        revision++;
        selection = value;
        setBusy(false);
        reset();
        status.setText(text("instructions"));
        controls();
    }

    public boolean isBusy() {
        requireEdt();
        return busy;
    }

    public void setHostAvailable(boolean value) {
        requireEdt();
        hostAvailable = value;
        controls();
    }

    private boolean available() {
        return !closed
                && !busy
                && hostAvailable
                && selection != null
                && selection.isActive()
                && !selection.isBlocked();
    }

    private void setBusy(boolean value) {
        boolean old = busy;
        busy = value;
        firePropertyChange("busy", old, value);
    }

    private void invalidatePreview() {
        if (token != null && token.sourceYearId() != null) model.setRowCount(0);
        token = null;
        confirm.setText(text("confirm"));
        header.setText("");
        controls();
    }

    private void reset() {
        entries.clear();
        model.setRowCount(0);
        account.removeAllItems();
        account.addItem(new Choice(null));
        amount.setText("");
        invalidatePreview();
    }

    private void compare() {
        if (!available()) return;
        invalidatePreview();
        run(selection.reports()::openingDifferences, result -> {
            if (result.isEmpty()) {
                status.setText(text("comparenoearlier"));
            } else if (result.orElseThrow().isEmpty()) {
                status.setText(text("compareequal"));
            } else {
                status.setText(text("comparedifferent") + "\n" + result.orElseThrow().stream()
                        .map(row -> row.account() + ": " + row.previousClosing().stripTrailingZeros().toPlainString()
                                + " / " + row.opening().stripTrailingZeros().toPlainString())
                        .collect(java.util.stream.Collectors.joining("\n")));
                status.setCaretPosition(0);
            }
        });
    }

    private void load() {
        if (!available()) {
            return;
        }
        invalidatePreview();
        var commands = selection.openingBalances();
        run(
                commands::accounts,
                values -> {
                    reset();
                    for (var value : values) account.addItem(new Choice(value));
                    status.setText(text("loaded"));
                });
    }

    private void addEntry() {
        if (!available()) {
            return;
        }
        invalidatePreview();
        try {
            var choice = (Choice) account.getSelectedItem();
            if (choice == null || choice.value() == null) {
                throw new IllegalArgumentException(text("chooseaccount"));
            }
            BigDecimal value;
            try {
                value = GuiNumbers.parse(amount.getText(), 2);
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException(text("signedamount"), invalid);
            }
            if (value.signum() == 0
                    || entries.stream().anyMatch(e -> e.account() == choice.value().number())) {
                throw new IllegalArgumentException(text("unique"));
            }
            entries.add(new NormalizedOpeningBalanceCommands.Entry(choice.value().number(), value));
            model.addRow(
                    new Object[] {
                        choice.value().number(),
                        literal(choice.value().description()),
                        GuiNumbers.format(2, 2).format(value)
                    });
            account.setSelectedIndex(0);
            amount.setText("");
            status.setText(text("instructions"));
        } catch (IllegalArgumentException e) {
            status.setText(text("failed") + " " + e.getMessage());
        }
        controls();
    }

    private void removeEntry() {
        if (!available()) {
            return;
        }
        int row = rows.getSelectedRow();
        if (row < 0) {
            return;
        }
        invalidatePreview();
        entries.remove(row);
        model.removeRow(row);
        controls();
    }

    private void carryForward(boolean replacing) {
        if (!available()) return;
        reset();
        var commands = selection.openingBalances();
        run(replacing ? commands::previewReconciliation : commands::previewCarryForward, value -> {
            if (replacing) {
                var old = new java.util.TreeMap<Integer, BigDecimal>();
                var next = new java.util.TreeMap<Integer, BigDecimal>();
                value.existing().forEach(row -> old.put(row.account(), row.amount()));
                value.plan().balances().forEach(row -> next.put(row.account(), row.amount()));
                var accounts = new java.util.TreeSet<>(old.keySet());
                accounts.addAll(next.keySet());
                for (int number : accounts) {
                    model.addRow(new Object[] {number, text("reconcileamount"),
                            GuiNumbers.display(old.getOrDefault(number, BigDecimal.ZERO)) + " → "
                                    + GuiNumbers.display(next.getOrDefault(number, BigDecimal.ZERO))});
                }
            } else {
                for (var row : value.plan().balances()) {
                    model.addRow(new Object[] {row.account(), literal(row.description()),
                            GuiNumbers.format(2, 2).format(row.amount())});
                }
            }
            String summary = text("scope") + " " + value.companyId() + " / " + value.yearId()
                    + " (" + value.startsOn() + " – " + value.endsOn() + ")\n"
                    + text("carrysource") + " " + value.sourceYearId() + "\n"
                    + text(replacing ? "reconcilewarning" : "carrywarning");
            var adjustment = value.plan().adjustment();
            if (adjustment != null) {
                summary += "\n" + text("carryadjustment") + " " + adjustment.account() + ": "
                        + adjustment.before().toPlainString() + " → " + adjustment.after().toPlainString();
            }
            header.setText(summary);
            if (replacing) confirm.setText(text("reconcileconfirm"));
            token = value;
            status.setText(text("previewready"));
        });
    }

    private void preview() {
        if (!available()) {
            return;
        }
        invalidatePreview();
        var commands = selection.openingBalances();
        var draft = new NormalizedOpeningBalanceCommands.Draft(entries);
        run(
                () -> commands.preview(draft),
                value -> {
                    token = value;
                    BigDecimal debit = BigDecimal.ZERO;
                    BigDecimal credit = BigDecimal.ZERO;
                    for (var entry : value.draft().entries()) {
                        if (entry.amount().signum() > 0) {
                            debit = debit.add(entry.amount());
                        } else credit = credit.subtract(entry.amount());
                    }
                    header.setText(
                            text("scope")
                                    + " "
                                    + value.companyId()
                                    + " / "
                                    + value.yearId()
                                    + "\n"
                                    + value.startsOn()
                                    + " - "
                                    + value.endsOn()
                                    + "\n"
                                    + text("plan")
                                    + " "
                                    + value.planType()
                                    + "\n"
                                    + text("debit")
                                    + " "
                                    + GuiNumbers.format(2, 2).format(debit)
                                    + " / "
                                    + text("credit")
                                    + " "
                                    + GuiNumbers.format(2, 2).format(credit)
                                    + "\n"
                                    + text("warning"));
                    status.setText(text("previewready"));
                });
    }

    private void confirm() {
        if (!available() || token == null) {
            return;
        }
        var accepted = token;
        invalidatePreview();
        var commands = selection.openingBalances();
        run(
                () -> commands.create(accepted),
                count -> {
                    reset();
                    status.setText(text(accepted.existing().isEmpty() ? "created" : "reconciled") + " " + count);
                });
    }

    private <T> void run(Callable<T> task, Consumer<T> apply) {
        long request = ++revision;
        setBusy(true);
        status.setText(text("working"));
        controls();
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception {
                return task.call();
            }

            protected void done() {
                if (closed || request != revision) {
                    return;
                }
                try {
                    apply.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    invalidatePreview();
                    status.setText(text("failed"));
                } catch (ExecutionException e) {
                    invalidatePreview();
                    status.setText(text("failed") + " " + e.getCause().getMessage());
                } finally {
                    setBusy(false);
                    if (selection != null && selection.isBlocked()) {
                        invalidatePreview();
                        status.setText(text("blocked"));
                    }
                    controls();
                }
            }
        }.execute();
    }

    private void controls() {
        boolean enabled = available();
        load.setEnabled(enabled);
        compare.setEnabled(enabled);
        carry.setEnabled(enabled);
        reconcile.setEnabled(enabled);
        account.setEnabled(enabled);
        amount.setEnabled(enabled);
        add.setEnabled(
                enabled
                        && account.getSelectedIndex() > 0
                        && !amount.getText().isBlank()
                        && entries.size() < 200);
        remove.setEnabled(enabled && rows.getSelectedRow() >= 0 && rows.getSelectedRow() < entries.size());
        preview.setEnabled(enabled && entries.size() >= 2);
        confirm.setEnabled(enabled && token != null);
        rows.setEnabled(enabled);
    }

    /** Retires callbacks without cancelling an accepted transaction or closing the owner. */
    public void close() {
        requireEdt();
        if (closed) {
            return;
        }
        closed = true;
        revision++;
        setBusy(false);
        reset();
        selection = null;
        status.setText(text("closed"));
        controls();
    }

    private static String literal(String value) {
        return value == null
                ? "NULL"
                : "\""
                        + value.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace("\n", "\\n")
                                .replace("\r", "\\r")
                                .replace("\t", "\\t")
                        + "\"";
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("normalized.openingbalances." + key);
    }

    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Opening balances require EDT");
        }
    }
}
