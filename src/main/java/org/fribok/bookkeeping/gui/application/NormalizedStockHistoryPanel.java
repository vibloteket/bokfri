package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryHeader;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Read-only history of persisted inventory counts and outbound deliveries. */
final class NormalizedStockHistoryPanel extends JPanel {
    private record Choice(HistoryKind kind) {
        @Override public String toString() { return text(kind == HistoryKind.INVENTORY ? "inventory" : "outdelivery"); }
    }

    private final JComboBox<Choice> kinds = new JComboBox<>(new Choice[] {
            new Choice(HistoryKind.INVENTORY), new Choice(HistoryKind.OUTDELIVERY)});
    private final JButton load = new JButton(text("load"));
    private final JButton show = new JButton(text("show"));
    private final JLabel status = new JLabel();
    private final JTextArea note = new JTextArea(3, 40);
    private final DefaultTableModel headers = model("id", "number", "date");
    private final DefaultTableModel lines = model("product", "stock", "change");
    private final JTable documents = new JTable(headers);
    private List<HistoryHeader> displayed = List.of();
    private Selection lease;
    private boolean hostAvailable;
    private boolean busy;
    private long revision;

    NormalizedStockHistoryPanel() {
        super(new BorderLayout(8, 8));
        setName("workspace-stock-history");
        kinds.setName("stock-history-kind");
        load.setName("stock-history-load");
        show.setName("stock-history-show");
        documents.setName("stock-history-documents");
        documents.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var rowTable = new JTable(lines);
        rowTable.setName("stock-history-lines");
        note.setName("stock-history-note");
        note.setEditable(false);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        status.setName("stock-history-status");
        var actions = new JPanel();
        actions.add(kinds);
        actions.add(load);
        actions.add(show);
        add(actions, BorderLayout.NORTH);
        var detail = new JPanel(new BorderLayout());
        detail.add(new JScrollPane(note), BorderLayout.NORTH);
        detail.add(new JScrollPane(rowTable), BorderLayout.CENTER);
        var body = new JPanel(new GridLayout(2, 1, 0, 8));
        body.add(new JScrollPane(documents));
        body.add(detail);
        add(body, BorderLayout.CENTER);
        var footer = new JPanel(new GridLayout(2, 1));
        footer.add(status);
        footer.add(new JLabel(text("scope")));
        add(footer, BorderLayout.SOUTH);
        kinds.addActionListener(event -> reset());
        documents.getSelectionModel().addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            clearDetail();
            if (!busy) status.setText(text("choose"));
            controls();
        });
        load.addActionListener(event -> {
            if (!available()) return;
            var current = lease;
            var kind = kind();
            reset();
            run(() -> current.stockHistory(kind), result -> {
                displayed = result;
                for (var header : result) headers.addRow(new Object[] {header.id(), header.number(), header.date()});
                status.setText(text(result.isEmpty() ? "empty" : "choose"));
            });
        });
        show.addActionListener(event -> {
            if (!available() || documents.getSelectedRow() < 0) return;
            var current = lease;
            var kind = kind();
            long id = displayed.get(documents.getSelectedRow()).id();
            clearDetail();
            run(() -> current.stockHistoryDocument(kind, id), snapshot -> {
                snapshot.ifPresent(document -> {
                    note.setText(document.header().text());
                    note.setCaretPosition(0);
                    for (var line : document.lines()) lines.addRow(new Object[] {
                            line.product(), line.stockQuantity(), line.changeQuantity()});
                });
                status.setText(text(snapshot.isEmpty() ? "missing" : "loaded"));
            });
        });
        reset();
    }

    private HistoryKind kind() { return ((Choice) kinds.getSelectedItem()).kind(); }

    private static DefaultTableModel model(String... keys) {
        return new DefaultTableModel(java.util.Arrays.stream(keys).map(NormalizedStockHistoryPanel::text).toArray(), 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    void replaceSelection(Selection next) {
        revision++;
        lease = next;
        reset();
        setBusy(false);
    }

    private void reset() {
        documents.clearSelection();
        headers.setRowCount(0);
        displayed = List.of();
        clearDetail();
        status.setText(text("instructions"));
        controls();
    }

    private void clearDetail() {
        lines.setRowCount(0);
        note.setText("");
    }

    boolean isBusy() { return busy; }
    void setHostAvailable(boolean value) { hostAvailable = value; controls(); }
    private boolean available() { return hostAvailable && !busy && lease != null && lease.isActive() && !lease.isBlocked(); }
    private void controls() {
        boolean enabled = available();
        kinds.setEnabled(enabled);
        load.setEnabled(enabled);
        documents.setEnabled(enabled);
        show.setEnabled(enabled && documents.getSelectedRow() >= 0);
    }

    private void setBusy(boolean value) {
        boolean before = busy;
        busy = value;
        controls();
        firePropertyChange("busy", before, value);
    }

    private <T> void run(Callable<T> read, Consumer<T> success) {
        var current = lease;
        long request = ++revision;
        status.setText(text("working"));
        setBusy(true);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return read.call(); }
            @Override protected void done() {
                if (revision != request || lease != current) return;
                try {
                    var result = get();
                    if (current.isActive() && !current.isBlocked()) success.accept(result);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("failed"));
                } catch (ExecutionException error) {
                    status.setText(text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.stockhistory." + key); }
}
