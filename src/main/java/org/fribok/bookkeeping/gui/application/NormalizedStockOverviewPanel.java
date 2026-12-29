package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore.OverviewRow;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

/** Read-only snapshot of company-wide stock; no accounting-year filter. */
final class NormalizedStockOverviewPanel extends JPanel {
    private final JButton load = new JButton(text("load"));
    private final JLabel status = new JLabel(text("instructions"));
    private final DefaultTableModel rows = new DefaultTableModel(new Object[] {text("number"), text("description"),
            text("expired"), text("on-hand"), text("reserved"), text("available"), text("ordered")}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
        @Override public Class<?> getColumnClass(int column) {
            return column < 2 ? String.class : column == 2 ? Boolean.class : Integer.class;
        }
    };
    private Selection lease;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedStockOverviewPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-stock-overview");
        load.setName("stock-overview-load");
        status.setName("stock-overview-status");
        var toolbar = new JPanel();
        toolbar.add(load);
        toolbar.add(status);
        add(toolbar, BorderLayout.NORTH);
        var table = new JTable(rows);
        table.setName("stock-overview-rows");
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(new JLabel(text("scope")), BorderLayout.SOUTH);
        load.addActionListener(event -> load());
        controls();
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        rows.setRowCount(0);
        status.setText(text("instructions"));
        setBusy(false);
    }

    boolean isBusy() { return busy; }

    void setHostAvailable(boolean available) {
        hostAvailable = available;
        controls();
    }

    private void controls() {
        load.setEnabled(hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked());
    }

    private void setBusy(boolean next) {
        boolean before = busy;
        busy = next;
        controls();
        firePropertyChange("busy", before, next);
    }

    private void load() {
        if (!load.isEnabled()) return;
        var current = lease;
        long request = ++revision;
        rows.setRowCount(0);
        status.setText(text("working"));
        setBusy(true);
        new SwingWorker<List<OverviewRow>, Void>() {
            @Override protected List<OverviewRow> doInBackground() throws Exception { return current.stockOverview(); }

            @Override protected void done() {
                if (revision != request || lease != current) return;
                try {
                    var result = get();
                    if (!current.isActive() || current.isBlocked()) return;
                    for (var row : result) rows.addRow(new Object[] {row.number(), row.description(), row.expired(),
                            row.onHand(), row.reserved(), row.available(), row.ordered()});
                    status.setText(text(result.isEmpty() ? "empty" : "loaded"));
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    status.setText(text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.stockoverview." + key); }
}
