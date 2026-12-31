package org.fribok.bookkeeping.gui.application;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.*;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Maintains account descriptions and adds accounts in the explicitly selected year. */
final class NormalizedAccountMaintenancePanel extends JPanel {
    private record Choice(Account account) {
        @Override public String toString() { return account.number() + " — " + Objects.toString(account.description(), ""); }
    }
    private final JComboBox<Choice> accounts = new JComboBox<>();
    private final JButton load = button("load");
    private final JButton add = button("add");
    private final JButton edit = button("edit");
    private final JButton delete = button("delete");
    private final JLabel status = new JLabel();
    private Selection lease;
    private Selection.AccountReview review;
    private boolean host;
    private boolean busy;
    private long revision;

    NormalizedAccountMaintenancePanel() {
        super(new BorderLayout());
        setName("workspace-accounts");
        accounts.setName("accounts-choice");
        status.setName("accounts-status");
        var actions = new JPanel();
        for (var item : new JComponent[] {load, accounts, add, edit, delete}) actions.add(item);
        add(actions, BorderLayout.NORTH);
        add(status, BorderLayout.CENTER);
        load.addActionListener(event -> {
            if (available()) run(lease::accountDefinitions, result -> {
                review = result;
                accounts.removeAllItems();
                result.accounts().forEach(account -> accounts.addItem(new Choice(account)));
                status.setText(text("loaded"));
            });
        });
        accounts.addActionListener(event -> controls());
        add.addActionListener(event -> save(null));
        edit.addActionListener(event -> {
            if (accounts.getSelectedItem() instanceof Choice choice) save(choice);
        });
        delete.addActionListener(event -> {
            if (accounts.getSelectedItem() instanceof Choice choice) delete(choice);
        });
        replaceSelection(null);
    }

    private void delete(Choice choice) {
        if (!available() || review == null) return;
        var current = lease;
        var snapshot = review;
        if (JOptionPane.showConfirmDialog(this, text("deletenotice") + " " + choice,
                text("delete"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                || !available() || lease != current || review != snapshot || choice != accounts.getSelectedItem()) return;
        run(() -> { current.deleteAccount(snapshot, choice.account()); return true; }, ignored -> {
            review = null;
            accounts.removeAllItems();
            status.setText(text("deleted"));
        });
    }

    private void save(Choice choice) {
        if (!available() || review == null) return;
        var current = lease;
        var snapshot = review;
        var number = new JTextField(choice == null ? "" : Integer.toString(choice.account().number()));
        number.setEditable(choice == null);
        var description = new JTextField(choice == null ? "" : choice.account().description());
        var form = new JPanel(new GridLayout(2, 2));
        form.add(new JLabel(text("number")));
        form.add(number);
        form.add(new JLabel(text("description")));
        form.add(description);
        if (JOptionPane.showConfirmDialog(this, new Object[] {text("notice"), form}, text("tab"),
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION || !available() || lease != current
                || review != snapshot || choice != null && choice != accounts.getSelectedItem()) return;
        final int value;
        try { value = Integer.parseInt(number.getText().strip()); }
        catch (NumberFormatException invalid) { status.setText(text("invalid")); return; }
        run(() -> { current.saveAccount(snapshot, choice == null ? null : choice.account(), value, description.getText());
            return true; }, ignored -> {
                review = null;
                accounts.removeAllItems();
                status.setText(text("saved"));
            });
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        review = null;
        accounts.removeAllItems();
        status.setText(text("instructions"));
        setBusy(false);
    }
    void setHostAvailable(boolean value) { host = value; controls(); }
    boolean isBusy() { return busy; }
    private boolean available() { return host && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        load.setEnabled(enabled);
        add.setEnabled(enabled && review != null);
        accounts.setEnabled(enabled && accounts.getItemCount() > 0);
        edit.setEnabled(enabled && accounts.getSelectedItem() != null);
        delete.setEnabled(enabled && accounts.getSelectedItem() != null);
    }
    private void setBusy(boolean value) {
        boolean previous = busy;
        busy = value;
        controls();
        firePropertyChange("busy", previous, value);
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
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException failed) {
                    status.setText(failed.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally { setBusy(false); }
            }
        }.execute();
    }
    private static JButton button(String key) {
        var button = new JButton(text(key));
        button.setName("accounts-" + key);
        return button;
    }
    static String text(String key) { return SSBundle.getBundle().getString("normalized.accounts." + key); }
}
