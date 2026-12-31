package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryHeader;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryDocument;
import org.fribok.bookkeeping.service.stock.NormalizedStockCorrection;
import org.fribok.bookkeeping.service.stock.NormalizedStockCorrection.Link;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Shows saved stock documents and reviews append-only corrections. */
final class NormalizedStockHistoryPanel extends JPanel {
    private record Choice(HistoryKind kind) {
        @Override public String toString() {
            return text(switch (kind) {
                case INVENTORY -> "inventory";
                case OUTDELIVERY -> "outdelivery";
                case INDELIVERY -> "indelivery";
            });
        }
    }

    private record Detail(Optional<HistoryDocument> document, Optional<Link> correction) {}

    private final JComboBox<Choice> kinds = new JComboBox<>(new Choice[] {
            new Choice(HistoryKind.INVENTORY), new Choice(HistoryKind.OUTDELIVERY), new Choice(HistoryKind.INDELIVERY)});
    private final JButton load = new JButton(text("load"));
    private final JButton show = new JButton(text("show"));
    private final JButton correct = new JButton(text("correct"));
    private final Consumer<Selection> saved;
    private HistoryDocument shown;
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

    NormalizedStockHistoryPanel(Consumer<Selection> saved) {
        super(new BorderLayout(8, 8));
        this.saved = saved;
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
        correct.setName("stock-history-correct");
        actions.add(correct);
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
            run(() -> new Detail(current.stockHistoryDocument(kind, id), current.stockCorrectionLink(kind, id)), detailData -> {
                detailData.document().ifPresent(document -> {
                    shown = detailData.correction().isEmpty() ? document : null;
                    String bodyText = document.header().text();
                    if (detailData.correction().isPresent()) {
                        var link = detailData.correction().get();
                        String linkText = kind == HistoryKind.INVENTORY && id == link.correctionId()
                                ? MessageFormat.format(text("corrects"), new Choice(link.kind()), Long.toString(link.sourceId()))
                                : MessageFormat.format(text("corrected-by"), link.number(), Long.toString(link.correctionId()));
                        bodyText = linkText + "\n" + (bodyText == null ? "" : bodyText);
                    }
                    note.setText(bodyText);
                    note.setCaretPosition(0);
                    for (var line : document.lines()) lines.addRow(new Object[] {
                            line.product(), line.stockQuantity(), line.changeQuantity()});
                });
                status.setText(text(detailData.document().isEmpty() ? "missing" : "loaded"));
            });
        });
        correct.addActionListener(event -> correct());
        reset();
    }

    private void correct() {
        if (!available() || shown == null) return;
        var current = lease;
        var source = shown;
        var sourceKind = kind();
        var defaultDate = current.customerOrderDefaultDate();
        if (defaultDate.isBefore(current.year().from()) || defaultDate.isAfter(current.year().to())) {
            defaultDate = current.year().to();
        }
        var date = new JTextField(defaultDate.toString());
        var reason = new JTextField();
        var form = new JPanel(new GridLayout(2, 2));
        form.add(new JLabel(text("correction-date")));
        form.add(date);
        form.add(new JLabel(text("reason")));
        form.add(reason);
        if (JOptionPane.showConfirmDialog(this, form, text("correct"), JOptionPane.OK_CANCEL_OPTION)
                != JOptionPane.OK_OPTION || !available() || current != lease || source != shown) return;
        final NormalizedStockCorrection.Draft draft;
        try {
            draft = new NormalizedStockCorrection.Draft(sourceKind, source.header().id(),
                    LocalDate.parse(date.getText().strip()), reason.getText().strip());
        } catch (DateTimeParseException invalid) {
            status.setText(text("correction-date"));
            return;
        }
        run(() -> current.previewStockCorrection(draft), expected -> {
            var value = expected.value();
            var summary = new StringBuilder(MessageFormat.format(text("correction-summary"), current.company().name(),
                    new Choice(sourceKind), source.header().number(), Long.toString(source.header().id()),
                    draft.date(), value.number(), draft.reason()));
            for (var balance : value.balances()) {
                summary.append("\n").append(MessageFormat.format(text("correction-row"), balance.product(),
                        balance.onHand(), balance.after(), balance.change(), balance.reserved(), balance.ordered()));
            }
            var area = new JTextArea(summary.toString(), 10, 52);
            area.setEditable(false);
            area.setCaretPosition(0);
            if (JOptionPane.showConfirmDialog(this, new JScrollPane(area), text("correct"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                status.setText(text("loaded"));
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (!available() || current != lease || source != shown) return;
                run(() -> current.confirmStockCorrection(expected), savedLink -> {
                    saved.accept(current);
                    reset();
                    status.setText(MessageFormat.format(text("correction-saved"), savedLink.number()));
                });
            });
        });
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
        shown = null;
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
        correct.setEnabled(enabled && shown != null);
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
                    status.setText(error.getCause() instanceof IllegalArgumentException invalid
                            ? invalid.getMessage() : text("failed"));
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    static String text(String key) { return SSBundle.getBundle().getString("normalized.stockhistory." + key); }
}
