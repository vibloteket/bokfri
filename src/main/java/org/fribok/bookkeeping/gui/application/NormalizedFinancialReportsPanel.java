package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedFinancialReports;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.fribok.bookkeeping.service.report.FinancialReportSnapshotPdf;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportPdf;
import org.fribok.bookkeeping.service.vat.VatSettlementAmounts;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory;

import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.print.ReportFormats;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/**
 * Explicit financial reports and own-report title edits. Background JDBC, EDT UI, no defaults.
 */
public final class NormalizedFinancialReportsPanel extends JPanel implements AutoCloseable {
    private enum Kind {
        TRIAL,
        LEDGER,
        BALANCE,
        INCOME,
        VAT,
        VAT_DECLARATION,
        VAT_SETTLEMENT_PREVIEW,
        OWN
    }

    private record KindChoice(Kind value) {
        public String toString() {
            return text(
                    value == null
                            ? "choosekind"
                            : switch (value) {
                                case TRIAL -> "trial";
                                case LEDGER -> "ledger";
                                case BALANCE -> "balance";
                                case INCOME -> "income";
                                case VAT -> "vatcompat";
                                case VAT_DECLARATION -> "vatdeclaration";
                                case VAT_SETTLEMENT_PREVIEW -> "vatsettlementpreview";
                                case OWN -> "own";
                            });
        }
    }

    private record AccountChoice(NormalizedFinancialReports.Account value) {
        public String toString() {
            return value == null
                    ? text("chooseaccount")
                    : value.number() + " : " + raw(value.description());
        }
    }

    private record OwnReportChoice(NormalizedOwnReportStore.Summary value) {
        public String toString() {
            return value == null
                    ? text("chooseown")
                    : text("ownid") + " " + value.id() + " : " + raw(value.name());
        }
    }

    private final JComboBox<KindChoice> kind = new JComboBox<>();
    private final JComboBox<AccountChoice> account = new JComboBox<>();
    private final JComboBox<OwnReportChoice> ownReport = new JComboBox<>();
    private final JLabel choiceLabel = new JLabel();
    private final CardLayout choiceLayout = new CardLayout();
    private final JPanel choiceField = new JPanel(choiceLayout);
    private final JTextField from = new JTextField();
    private final JTextField to = new JTextField();
    private final JButton load = new JButton(text("load"));
    private final JButton suggestVatDates = new JButton(text("vatsuggest"));
    private final JButton generate = new JButton(text("generate"));
    private final JButton recheckSources = new JButton(text("checksources"));
    private final JButton postVat = new JButton(text("vatpost"));
    private final JButton approveEvidence = new JButton(text("vatevidenceapprove"));
    private final JButton recordEvidence = new JButton(text("vatevidencerecord"));
    private final JButton historyScenario = new JButton(text("vathistoryscenario"));
    private final JButton export = new JButton(text("exportpdf"));
    private final JButton loadOwnTitle = new JButton(text("ownloadtitle"));
    private final JTextField ownTitle = new JTextField(22);
    private final JButton saveOwnTitle = new JButton(text("ownsavetitle"));
    private enum DefinitionAction { CREATE, EDIT, COPY, DELETE }
    private final JButton newDefinition = definitionButton("create", DefinitionAction.CREATE);
    private final JButton editDefinition = definitionButton("edit", DefinitionAction.EDIT);
    private final JButton copyDefinition = definitionButton("copy", DefinitionAction.COPY);
    private final JButton deleteDefinition = definitionButton("delete", DefinitionAction.DELETE);
    private final JPanel ownTitleActions = new JPanel();
    private final JPanel definitionActions = new JPanel();
    private NormalizedOwnReportStore.Definition ownTitleSource;
    private String loadedOwnTitle;
    private final JButton exportOwnLayout = new JButton(text("ownlayoutpdf"));

    @FunctionalInterface
    public interface DestinationChooser {
        java.nio.file.Path choose(java.awt.Component parent);
    }

    @FunctionalInterface
    public interface SnapshotWriter {
        java.nio.file.Path write(
                FinancialReportSnapshotPdf.Snapshot snapshot, java.nio.file.Path path)
                throws Exception;
    }

    private final DestinationChooser destinationChooser;
    private final SnapshotWriter snapshotWriter;
    private FinancialReportSnapshotPdf.Snapshot displayedSnapshot;
    private NormalizedOwnReportPdf.Snapshot ownLayoutSnapshot;
    private NormalizedFinancialReports.VatSettlementReview sourceReview;
    private final JTextArea header = new JTextArea(7, 80);
    private final JTextArea status = new JTextArea(3, 80);
    private final DefaultTableModel model =
            new DefaultTableModel() {
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };
    private final JTable rows = new JTable(model);
    private Selection selection;
    private boolean busy;
    private boolean closed;
    private boolean hostAvailable = true;
    private long revision;
    private long inputRevision;

    /** Constructs without SQL, dates, account or report-kind selection. Requires EDT. */
    public NormalizedFinancialReportsPanel() {
        this(
                parent -> {
                    var chooser = new javax.swing.JFileChooser();
                    chooser.setDialogTitle(text("pdfdestination"));
                    chooser.setFileFilter(
                            new javax.swing.filechooser.FileNameExtensionFilter("PDF", "pdf"));
                    return chooser.showSaveDialog(parent) == javax.swing.JFileChooser.APPROVE_OPTION
                            ? chooser.getSelectedFile().toPath()
                            : null;
                },
                new FinancialReportSnapshotPdf()::export);
    }

    /** Injectable explicit destination and off-EDT writer; neither is used during construction. */
    public NormalizedFinancialReportsPanel(
            DestinationChooser destinationChooser, SnapshotWriter snapshotWriter) {
        super(new BorderLayout(8, 8));
        requireEdt();
        this.destinationChooser = java.util.Objects.requireNonNull(destinationChooser);
        this.snapshotWriter = java.util.Objects.requireNonNull(snapshotWriter);
        setName("workspace-financial-reports");
        kind.setName("financial-report-kind");
        account.setName("financial-report-account");
        ownReport.setName("financial-report-own-report");
        from.setName("financial-report-from");
        to.setName("financial-report-to");
        load.setName("financial-report-load");
        suggestVatDates.setName("financial-report-suggest-vat-dates");
        generate.setName("financial-report-generate");
        recheckSources.setName("financial-report-check-sources");
        postVat.setName("financial-report-post-vat");
        approveEvidence.setName("financial-report-approve-evidence");
        recordEvidence.setName("financial-report-record-evidence");
        historyScenario.setName("financial-report-history-scenario");
        export.setName("financial-report-export-pdf");
        loadOwnTitle.setName("financial-report-own-load-title");
        ownTitle.setName("financial-report-own-title");
        saveOwnTitle.setName("financial-report-own-save-title");
        exportOwnLayout.setName("financial-report-export-own-layout");
        header.setName("financial-report-header");
        status.setName("financial-report-status");
        rows.setName("financial-report-rows");
        kind.addItem(new KindChoice(null));
        kind.addItem(new KindChoice(Kind.TRIAL));
        kind.addItem(new KindChoice(Kind.LEDGER));
        kind.addItem(new KindChoice(Kind.BALANCE));
        kind.addItem(new KindChoice(Kind.INCOME));
        kind.addItem(new KindChoice(Kind.VAT));
        kind.addItem(new KindChoice(Kind.VAT_DECLARATION));
        kind.addItem(new KindChoice(Kind.VAT_SETTLEMENT_PREVIEW));
        kind.addItem(new KindChoice(Kind.OWN));
        account.addItem(new AccountChoice(null));
        ownReport.addItem(new OwnReportChoice(null));
        header.setEditable(false);
        status.setEditable(false);
        header.setLineWrap(true);
        header.setWrapStyleWord(true);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        JPanel fields = new JPanel(new GridLayout(2, 4, 8, 8));
        fields.add(new JLabel(text("kind")));
        fields.add(choiceLabel);
        fields.add(new JLabel(text("from")));
        fields.add(new JLabel(text("to")));
        fields.add(kind);
        choiceField.add(account, "account");
        choiceField.add(ownReport, "own");
        fields.add(choiceField);
        fields.add(from);
        fields.add(to);
        JPanel top = new JPanel(new BorderLayout());
        top.add(fields, BorderLayout.NORTH);
        top.add(new JScrollPane(header));
        JPanel actions = new JPanel();
        actions.add(load);
        actions.add(generate);
        actions.add(suggestVatDates);
        actions.add(recheckSources);
        actions.add(historyScenario);
        actions.add(recordEvidence);
        actions.add(approveEvidence);
        actions.add(postVat);
        actions.add(export);
        actions.add(exportOwnLayout);
        ownTitleActions.add(loadOwnTitle);
        var ownTitleLabel = new JLabel(text("owntitle"));
        ownTitleLabel.setLabelFor(ownTitle);
        ownTitleActions.add(ownTitleLabel);
        ownTitleActions.add(ownTitle);
        ownTitleActions.add(saveOwnTitle);
        JPanel footer = new JPanel(new BorderLayout());
        for (var button : java.util.List.of(newDefinition, editDefinition, copyDefinition, deleteDefinition)) {
            definitionActions.add(button);
        }
        var ownActions = new JPanel(new GridLayout(2, 1));
        ownActions.setName("own-definition-actions");
        ownActions.add(ownTitleActions);
        ownActions.add(definitionActions);
        footer.add(ownActions, BorderLayout.NORTH);
        footer.add(new JScrollPane(status));
        footer.add(actions, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(rows));
        add(footer, BorderLayout.SOUTH);
        kind.addActionListener(e -> invalidateReport());
        account.addActionListener(e -> invalidateReport());
        ownReport.addActionListener(e -> invalidateReport());
        DocumentListener edits =
                new DocumentListener() {
                    public void insertUpdate(DocumentEvent e) {
                        invalidateReport();
                    }

                    public void removeUpdate(DocumentEvent e) {
                        invalidateReport();
                    }

                    public void changedUpdate(DocumentEvent e) {
                        invalidateReport();
                    }
                };
        from.getDocument().addDocumentListener(edits);
        to.getDocument().addDocumentListener(edits);
        load.addActionListener(e -> load());
        suggestVatDates.addActionListener(e -> suggestVatDates());
        generate.addActionListener(e -> generate());
        recheckSources.addActionListener(e -> checkSources());
        postVat.addActionListener(e -> postVat());
        approveEvidence.addActionListener(e -> approveEvidence());
        recordEvidence.addActionListener(e -> recordEvidence());
        historyScenario.addActionListener(e -> historyScenario());
        export.addActionListener(e -> exportSnapshot(false));
        exportOwnLayout.addActionListener(e -> exportSnapshot(true));
        loadOwnTitle.addActionListener(e -> loadOwnTitle());
        saveOwnTitle.addActionListener(e -> saveOwnTitle());
        ownTitle.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { controls(); }
            public void removeUpdate(DocumentEvent event) { controls(); }
            public void changedUpdate(DocumentEvent event) { controls(); }
        });
        status.setText(text("unselected"));
        controls();
    }

    /** Clears all old results/choices and fences callbacks on explicit context replacement. */
    public void replaceSelection(Selection value) {
        requireEdt();
        if (closed) return;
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

    /** State-only host interlock; never polls storage. */
    public void setHostAvailable(boolean value) {
        requireEdt();
        hostAvailable = value;
        controls();
    }

    private void setBusy(boolean value) {
        boolean old = busy;
        busy = value;
        firePropertyChange("busy", old, value);
    }

    private boolean available() {
        return !closed
                && !busy
                && hostAvailable
                && selection != null
                && selection.isActive()
                && !selection.isBlocked();
    }

    private Kind selectedKind() {
        var choice = (KindChoice) kind.getSelectedItem();
        return choice == null ? null : choice.value();
    }

    private void clear() {
        sourceReview = null;
        displayedSnapshot = null;
        ownLayoutSnapshot = null;
        header.setText("");
        model.setRowCount(0);
    }

    private void clearOwnTitle() {
        ownTitleSource = null;
        loadedOwnTitle = null;
        ownTitle.setText("");
    }

    private void reset() {
        clear();
        clearOwnTitle();
        kind.setSelectedIndex(0);
        account.removeAllItems();
        account.addItem(new AccountChoice(null));
        ownReport.removeAllItems();
        ownReport.addItem(new OwnReportChoice(null));
        from.setText("");
        to.setText("");
    }

    private void invalidateReport() {
        inputRevision++;
        clear();
        clearOwnTitle();
        if (!closed && !busy) status.setText(text("instructions"));
        controls();
    }

    private static boolean isVat(Kind kind) {
        return kind == Kind.VAT || kind == Kind.VAT_DECLARATION || kind == Kind.VAT_SETTLEMENT_PREVIEW;
    }

    private void suggestVatDates() {
        if (!available() || !isVat(selectedKind())) return;
        run(selection::suggestVatDates, suggestion -> {
            if (suggestion.isEmpty()) {
                status.setText(text("vatsuggestnone"));
                return;
            }
            var dates = suggestion.orElseThrow();
            from.setText(dates.from().toString());
            to.setText(dates.to().toString());
            status.setText(text("instructions"));
        }, false);
    }

    private void load() {
        if (!available()) return;
        var reports = selection.reports();
        if (selectedKind() == Kind.LEDGER) {
            run(
                    reports::accounts,
                    values -> {
                        account.removeAllItems();
                        account.addItem(new AccountChoice(null));
                        for (var value : values) account.addItem(new AccountChoice(value));
                        status.setText(text("loaded") + " " + values.size());
                    });
        } else if (selectedKind() == Kind.OWN) {
            ownReport.removeAllItems();
            ownReport.addItem(new OwnReportChoice(null));
            run(
                    reports::ownReports,
                    values -> {
                        for (var value : values) ownReport.addItem(new OwnReportChoice(value));
                        status.setText(text("ownloaded") + " " + values.size());
                    });
        }
    }

    private void loadOwnTitle() {
        var choice = (OwnReportChoice) ownReport.getSelectedItem();
        if (!available() || selectedKind() != Kind.OWN || choice == null || choice.value() == null) return;
        clearOwnTitle();
        var reports = selection.reports();
        run(() -> reports.ownReportDefinition(choice.value().id()).orElseThrow(
                () -> new java.sql.SQLException(text("ownmissing"))), definition -> {
            ownTitle.setText(definition.summary().name());
            loadedOwnTitle = ownTitle.getText();
            ownTitleSource = definition;
            status.setText(text("owntitleloaded"));
        });
    }

    private boolean changedOwnTitle() {
        if (ownTitleSource == null) return false;
        String title = ownTitle.getText();
        return !title.isBlank() && title.length() <= 255
                && !title.equals(loadedOwnTitle)
                && !title.equals(ownTitleSource.summary().name());
    }

    private void saveOwnTitle() {
        if (!available() || selectedKind() != Kind.OWN || !changedOwnTitle()) return;
        var expected = ownTitleSource;
        var title = ownTitle.getText();
        var reports = selection.reports();
        int index = ownReport.getSelectedIndex();
        clearOwnTitle();
        run(() -> reports.renameOwnReport(expected, title), saved -> {
            ownReport.removeItemAt(index);
            ownReport.insertItemAt(new OwnReportChoice(saved.summary()), index);
            ownReport.setSelectedIndex(index);
            status.setText(text("owntitlesaved"));
        });
    }

    private JButton definitionButton(String key, DefinitionAction action) {
        var button = new JButton(OwnReportDefinitionEditor.text(key));
        button.setName("own-definition-" + key);
        button.addActionListener(event -> openDefinition(action, button.getText()));
        return button;
    }

    private void openDefinition(DefinitionAction action, String title) {
        if (!available() || selectedKind() != Kind.OWN) return;
        var lease = selection;
        var choice = (OwnReportChoice) ownReport.getSelectedItem();
        if (action == DefinitionAction.CREATE) editDefinition(action, title, lease, choice, null);
        else if (choice != null && choice.value() != null) {
            run(() -> lease.reports().ownReportDefinition(choice.value().id()).orElseThrow(),
                    definition -> editDefinition(action, title, lease, choice, definition));
        }
    }

    private void editDefinition(DefinitionAction action, String title, Selection lease, OwnReportChoice choice,
            NormalizedOwnReportStore.Definition definition) {
        if (action == DefinitionAction.DELETE) {
            if (javax.swing.JOptionPane.showConfirmDialog(this, definition.summary().name(), title,
                    javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.WARNING_MESSAGE)
                    != javax.swing.JOptionPane.OK_OPTION || !definitionSelectionCurrent(lease, choice)) return;
            run(() -> {
                lease.reports().deleteOwnReport(definition);
                return definition.summary().id();
            }, id -> applyOwnDefinitionChange(id, null));
            return;
        }
        var draft = definition == null ? new NormalizedOwnReportStore.Draft("", null, null, java.util.List.of())
                : new NormalizedOwnReportStore.Draft(definition.summary().name(), definition.summary().projectNumber(),
                        definition.summary().resultUnitNumber(), definition.headings());
        var proposed = OwnReportDefinitionEditor.edit(this, title, draft);
        if (proposed.isEmpty() || !definitionSelectionCurrent(lease, choice)) return;
        var reports = lease.reports();
        run(() -> switch (action) {
            case CREATE -> reports.createOwnReport(proposed.orElseThrow());
            case EDIT -> reports.replaceOwnReport(definition, proposed.orElseThrow());
            case COPY -> reports.copyOwnReport(definition, proposed.orElseThrow());
            case DELETE -> throw new IllegalStateException();
        }, saved -> applyOwnDefinitionChange(action == DefinitionAction.EDIT ? definition.summary().id() : null,
                saved.summary()));
    }

    private boolean definitionSelectionCurrent(Selection lease, OwnReportChoice choice) {
        return selection == lease && ownReport.getSelectedItem() == choice && available() && selectedKind() == Kind.OWN;
    }

    private void applyOwnDefinitionChange(Long previous, NormalizedOwnReportStore.Summary saved) {
        int index = ownReport.getItemCount();
        if (previous != null) {
            for (int i = 1; i < ownReport.getItemCount(); i++) {
                if (ownReport.getItemAt(i).value().id() == previous) {
                    ownReport.removeItemAt(i);
                    index = i;
                    break;
                }
            }
        }
        if (saved != null) {
            var choice = new OwnReportChoice(saved);
            ownReport.insertItemAt(choice, index);
            ownReport.setSelectedItem(choice);
        } else ownReport.setSelectedIndex(0);
        status.setText(OwnReportDefinitionEditor.text("saved"));
    }

    private void generate() {
        if (!available()) return;
        clear();
        clearOwnTitle();
        try {
            LocalDate first =
                    selectedKind() == Kind.BALANCE ? null : LocalDate.parse(from.getText().trim());
            LocalDate last = LocalDate.parse(to.getText().trim());
            var reports = selection.reports();
            if (selectedKind() == Kind.TRIAL) {
                run(
                        () -> reports.trialBalance(first, last),
                        value -> {
                            var report = value.report();
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("account"),
                                        text("description"),
                                        text("opening"),
                                        text("debit"),
                                        text("credit"),
                                        text("closing")
                                    });
                            for (var row : report.rows()) {
                                model.addRow(
                                        new Object[] {
                                            row.account(),
                                            raw(row.description()),
                                            row.opening(),
                                            row.debit(),
                                            row.credit(),
                                            row.closing()
                                        });
                            }
                            header.setText(
                                    scope(value.scope(), report.from(), report.to())
                                            + "\n"
                                            + text("totals")
                                            + " : "
                                            + pdfDecimal(report.openingTotal())
                                            + " / "
                                            + pdfDecimal(report.debitTotal())
                                            + " / "
                                            + pdfDecimal(report.creditTotal())
                                            + " / "
                                            + pdfDecimal(report.closingTotal()));
                            status.setText(text("generated") + " " + report.rows().size());
                        });
            } else if (selectedKind() == Kind.BALANCE) {
                run(
                        () -> reports.balanceSheet(last),
                        value -> {
                            var report = value.report();
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("account"), text("description"), text("balanceamount")
                                    });
                            for (var row : report.rows()) {
                                model.addRow(
                                        new Object[] {
                                            row.account(), raw(row.description()), row.balance()
                                        });
                            }
                            header.setText(
                                    scope(value.scope(), selection.year().from(), report.date())
                                            + "\n"
                                            + text("balancescope")
                                            + "\n"
                                            + text("assets")
                                            + " "
                                            + pdfDecimal(report.assets())
                                            + " / "
                                            + text("liabilities")
                                            + " "
                                            + pdfDecimal(report.liabilitiesAndEquity())
                                            + " / "
                                            + text("currentresult")
                                            + " "
                                            + pdfDecimal(report.currentResult())
                                            + " / "
                                            + text("difference")
                                            + " "
                                            + pdfDecimal(report.difference()));
                            status.setText(text("generated"));
                        });
            } else if (selectedKind() == Kind.INCOME) {
                run(
                        () -> reports.incomeStatement(first, last),
                        value -> {
                            var report = value.report();
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("account"), text("description"), text("incomeamount")
                                    });
                            for (var row : report.rows()) {
                                model.addRow(
                                        new Object[] {
                                            row.account(), raw(row.description()), row.amount()
                                        });
                            }
                            header.setText(
                                    scope(value.scope(), report.from(), report.to())
                                            + "\n"
                                            + text("incomescope")
                                            + "\n"
                                            + text("result")
                                            + " "
                                            + pdfDecimal(report.result()));
                            status.setText(text("generated"));
                        });
            } else if (selectedKind() == Kind.OWN) {
                var choice = (OwnReportChoice) ownReport.getSelectedItem();
                if (choice == null || choice.value() == null) {
                    throw new IllegalArgumentException(text("chooseown"));
                }
                long id = choice.value().id();
                if (last.isBefore(first)) {
                    throw new IllegalArgumentException(text("owninvaliddates"));
                }
                run(
                        () -> reports.ownReport(id, first, last),
                        value -> {
                            if (value.isPresent()) showOwnReport(value.orElseThrow());
                            else status.setText(text("ownmissing"));
                        });
            } else if (selectedKind() == Kind.VAT_SETTLEMENT_PREVIEW) {
                run(
                        () -> reports.vatSettlementReview(first, last),
                        review -> {
                            var value = review.preview();
                            sourceReview = review;
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("account"),
                                        text("description"),
                                        text("debit"),
                                        text("credit"),
                                        text("vatsettlementproject"),
                                        text("vatsettlementunit")
                                    });
                            for (var row : value.rows()) {
                                model.addRow(
                                        new Object[] {
                                            row.account(),
                                            raw(row.description()),
                                            row.debit() == null ? "" : row.debit().toPlainString(),
                                            row.credit() == null
                                                    ? ""
                                                    : row.credit().toPlainString(),
                                            raw(row.project()),
                                            raw(row.resultUnit())
                                        });
                            }
                            header.setText(
                                    scope(value.scope(), value.report().from(), value.report().to())
                                            + "\n"
                                            + text("vatsettlementmeaning")
                                            + "\n"
                                            + text("vatsourcecaptured")
                                            + "\n"
                                            + text("vatnet")
                                            + " "
                                            + pdfDecimal(value.report().vatToPayOrRefund())
                                            + "\n"
                                            + text("vatsettlementdescription")
                                            + " "
                                            + raw(value.description())
                                            + "\n"
                                            + text("totals")
                                            + " : "
                                            + pdfDecimal(value.debitTotal())
                                            + " / "
                                            + pdfDecimal(value.creditTotal())
                                            + settlementFindings(value.findings())
                                            + settlementAmounts(value.amountFindings()));
                            status.setText(text("generated") + " " + value.rows().size());
                        });
            } else if (selectedKind() == Kind.VAT || selectedKind() == Kind.VAT_DECLARATION) {
                boolean declaration = selectedKind() == Kind.VAT_DECLARATION;
                run(
                        () ->
                                declaration
                                        ? reports.vatDeclarationReport(first, last)
                                        : reports.vatReport(first, last),
                        value -> {
                            var report = value.report();
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("vatbox"), text("vatcodes"), text("vatamount")
                                    });
                            for (var box : report.boxes()) {
                                model.addRow(
                                        new Object[] {box.number(), box.vatCodes(), box.amount()});
                            }
                            header.setText(
                                    scope(value.scope(), report.from(), report.to())
                                            + "\n"
                                            + text(
                                                    declaration
                                                            ? "vatdeclarationmeaning"
                                                            : "vatmeaning")
                                            + "\n"
                                            + text("vatnet")
                                            + " "
                                            + pdfDecimal(report.vatToPayOrRefund()));
                            status.setText(text("generated") + " " + report.boxes().size());
                        });
            } else if (selectedKind() == Kind.LEDGER) {
                var choice = (AccountChoice) account.getSelectedItem();
                if (choice == null || choice.value() == null) {
                    throw new IllegalArgumentException(text("chooseaccount"));
                }
                int number = choice.value().number();
                run(
                        () -> reports.accountLedger(number, first, last),
                        value -> {
                            var report = value.report();
                            model.setColumnIdentifiers(
                                    new String[] {
                                        text("voucher"),
                                        text("date"),
                                        text("description"),
                                        text("debit"),
                                        text("credit"),
                                        text("running")
                                    });
                            for (var row : report.rows()) {
                                model.addRow(
                                        new Object[] {
                                            row.voucherNumber(),
                                            row.date(),
                                            raw(row.description()),
                                            row.debit(),
                                            row.credit(),
                                            row.balance()
                                        });
                            }
                            header.setText(
                                    scope(value.scope(), report.from(), report.to())
                                            + "\n"
                                            + text("account")
                                            + " : "
                                            + report.account()
                                            + " "
                                            + raw(report.description())
                                            + "\n"
                                            + text("opening")
                                            + " : "
                                            + pdfDecimal(report.opening())
                                            + " / "
                                            + text("closing")
                                            + " : "
                                            + pdfDecimal(report.closing()));
                            status.setText(text("generated") + " " + report.rows().size());
                        });
            }
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException failure) {
            status.setText(text("failed") + " " + failure.getMessage());
            controls();
        }
    }

    private void showOwnReport(NormalizedOwnReportPdf.Snapshot snapshot) {
        var figures = snapshot.figures();
        var summary = figures.definition().summary();
        model.setColumnIdentifiers(new String[] {text("account"), text("ownbudget"),
            text("ownactual"), text("owndeviation")});
        for (int number : new TreeSet<>(figures.deviation().keySet())) {
            model.addRow(new Object[] {number, ownAmount(figures.budget(), number),
                ownAmount(figures.actual(), number), ownAmount(figures.deviation(), number)});
        }
        header.setText(text("ownid") + " " + summary.id() + " : " + raw(summary.name()) + "\n"
                + text("context") + " : " + selection.company().id() + " / " + selection.year().id()
                + " / " + raw(snapshot.company()) + "\n"
                + text("period") + " : " + figures.from() + " - " + figures.to() + "\n"
                + text("ownmeaning"));
        ownLayoutSnapshot = snapshot;
        status.setText(text("generated") + " " + model.getRowCount());
    }

    private static String pdfDecimal(BigDecimal amount) {
        return ReportFormats.decimal(amount, ReportFormats.SWEDISH);
    }

    private static String ownAmount(Map<Integer, BigDecimal> amounts, int account) {
        return amounts.getOrDefault(account, BigDecimal.ZERO).stripTrailingZeros().toPlainString();
    }

    private static String settlementAmounts(java.util.List<VatSettlementAmounts.Finding> findings) {
        if (findings.isEmpty()) return "\n" + text("vatamountnofindings");
        StringBuilder value = new StringBuilder("\n" + text("vatamountfindings"));
        for (var finding : findings) {
            value.append("\n")
                    .append(text("vatamountfinding." + finding.kind().name()))
                    .append(" / ")
                    .append(
                            text(
                                    finding.proposedRow() == null
                                            ? "vatamountproposedtotal"
                                            : "vatamountproposedrow"));
            if (finding.proposedRow() != null) {
                value.append(" ").append(finding.proposedRow());
            }
            if (finding.account() != null) {
                value.append(" / ").append(text("account")).append(" ").append(finding.account());
            }
            if (finding.side() != null) {
                value.append(" / ")
                        .append(
                                text(
                                        finding.side() == VatSettlementAmounts.Side.DEBIT
                                                ? "debit"
                                                : "credit"));
            }
            if (finding.amount() != null) {
                value.append(" : ").append(pdfDecimal(finding.amount()));
            }
        }
        return value.toString();
    }

    private static String settlementFindings(
            java.util.List<org.fribok.bookkeeping.service.vat.VatSettlementDiagnostics.Finding>
                    findings) {
        if (findings.isEmpty()) return "\n" + text("vatsettlementnofindings");
        StringBuilder value = new StringBuilder("\n" + text("vatsettlementfindings"));
        for (var finding : findings) {
            value.append("\n")
                    .append(text("vatsettlementfinding." + finding.kind().name()))
                    .append(" / ")
                    .append(text("account"))
                    .append(" ")
                    .append(finding.account());
            if (finding.sourceVoucher() != null) {
                value.append(" / ")
                        .append(text("voucher"))
                        .append(" ")
                        .append(finding.sourceVoucher())
                        .append(" / ")
                        .append(text("vatsettlementfindingrow"))
                        .append(" ")
                        .append(finding.sourceRow());
            }
            if (finding.dimension() != null) value.append(" / ").append(raw(finding.dimension()));
        }
        return value.toString();
    }

    private static String scope(
            NormalizedFinancialReports.Scope scope, LocalDate from, LocalDate to) {
        return text("meaning")
                + "\n"
                + text("context")
                + " : "
                + scope.company()
                + " / "
                + scope.year()
                + " / "
                + raw(scope.companyName())
                + "\n"
                + text("period")
                + " : "
                + from
                + " - "
                + to
                + " / "
                + text("maximum")
                + " : "
                + scope.maximumVoucher();
    }

    private void postVat() {
        if (!available() || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW || sourceReview == null) return;
        var lease = selection;
        var review = sourceReview;
        var proposal = review.preview();
        var actor = new JTextField(24);
        actor.setName("vat-post-actor");
        var message = new Object[] {text("vatpostwarning"),
                proposal.scope().companyName() + " / " + proposal.scope().year(),
                proposal.report().from() + " – " + proposal.report().to(),
                text("vatevidenceactor"), actor};
        if (JOptionPane.showConfirmDialog(this, message, text("vatpost"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION
                || !available() || selection != lease || sourceReview != review) return;
        String postedBy = actor.getText();
        if (postedBy.isBlank()) {
            status.setText(text("vatpostinvalid"));
            return;
        }
        run(() -> lease.postVatSettlement(review, postedBy), number -> {
            clear();
            status.setText(text("vatposted") + " " + number);
            firePropertyChange("voucherPosted", null, lease);
        }, false);
    }

    private void approveEvidence() {
        if (!available() || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW || sourceReview == null) return;
        var lease = selection;
        var proposal = sourceReview;
        run(lease::reviewVatEvidence, review -> showApprovalForm(lease, proposal, review), false);
    }

    private void showApprovalForm(Selection lease, NormalizedFinancialReports.VatSettlementReview proposal,
            Selection.VatEvidenceReview review) {
        var claims = review.history().evidence().stream()
                .filter(claim -> !claim.claimedCoverage().isEmpty() || !claim.knownSettlements().isEmpty())
                .toList();
        if (claims.isEmpty()) {
            status.setText(text("vatevidenceempty"));
            return;
        }
        var choices = new JComboBox<>(claims.stream().map(claim -> "#" + claim.id()).toArray(String[]::new));
        choices.setName("vat-approval-claim");
        choices.setSelectedIndex(-1);
        var details = new JTextArea(8, 48);
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        choices.addActionListener(event -> {
            int index = choices.getSelectedIndex();
            if (index < 0) return;
            var claim = claims.get(index);
            details.setText(claim.recordedAt() + " | " + raw(claim.recordedBy()) + "\n" + raw(claim.reference())
                    + "\n" + text("vathistorycoverage") + " " + claim.claimedCoverage()
                    + "\n" + text("vathistoryknown") + " " + claim.knownSettlements());
            details.setCaretPosition(0);
        });
        var actor = new JTextField(24);
        actor.setName("vat-approval-actor");
        if (JOptionPane.showConfirmDialog(this, new Object[] {text("vatevidenceapprovalwarning"), choices,
                new JScrollPane(details), text("vatevidenceactor"), actor}, text("vatevidenceapprove"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            status.setText(text("generated"));
            return;
        }
        if (!available() || selection != lease || sourceReview != proposal) return;
        if (choices.getSelectedIndex() < 0 || actor.getText().isBlank()) {
            status.setText(text("vatevidenceapprovalinvalid"));
            return;
        }
        long id = claims.get(choices.getSelectedIndex()).id();
        String approvedBy = actor.getText();
        run(() -> lease.approveVatEvidence(review, id, approvedBy), approval -> {
            clear();
            status.setText(text("vatevidenceapproved") + " #" + approval.evidenceId());
        }, false);
    }

    private void recordEvidence() {
        if (!available() || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW || sourceReview == null) return;
        var lease = selection;
        var proposal = sourceReview.preview();
        run(lease::reviewVatEvidence, review -> showEvidenceForm(lease, proposal, review), false);
    }

    private void showEvidenceForm(Selection lease, NormalizedFinancialReports.VatSettlementPreview proposal,
            Selection.VatEvidenceReview review) {
        var actor = new JTextField(24);
        actor.setName("vat-evidence-actor");
        var reference = new JTextField(24);
        reference.setName("vat-evidence-reference");
        var covered = new JCheckBox(text("vathistorycoverage"));
        covered.setName("vat-evidence-coverage");
        var settled = new JCheckBox(text("vathistoryknown"));
        settled.setName("vat-evidence-settled");
        var period = new VatSettlementHistory.Period(proposal.report().from(), proposal.report().to());
        var form = new Object[] {text("vatevidencenotapproval"), period.first() + " – " + period.last(),
                text("vatevidenceactor"), actor, text("vatevidencereference"), reference, covered, settled};
        if (JOptionPane.showConfirmDialog(this, form, text("vatevidencerecord"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            status.setText(text("generated"));
            return;
        }
        if (!available() || selection != lease || sourceReview == null || sourceReview.preview() != proposal) return;
        if (actor.getText().isBlank() || reference.getText().isBlank() || !covered.isSelected() && !settled.isSelected()) {
            status.setText(text("vatevidenceinvalid"));
            return;
        }
        var coverage = covered.isSelected() ? java.util.List.of(period) : java.util.List.<VatSettlementHistory.Period>of();
        var known = settled.isSelected() ? java.util.List.of(period) : java.util.List.<VatSettlementHistory.Period>of();
        String recordedBy = actor.getText(), source = reference.getText();
        run(() -> lease.recordVatEvidence(review, recordedBy, source, coverage, known), stored -> {
            clear();
            status.setText(text("vatevidencesaved") + " #" + stored.id());
        }, false);
    }

    /** Explicit hypothetical history only: no acceptance, posting, SQL read or PDF mutation. */
    private void historyScenario() {
        if (!available() || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW || sourceReview == null) {
            return;
        }
        var review = sourceReview;
        var lease = selection;
        var reports = lease.reports();
        try {
            var history = reports.capturedVatHistory(review);
            if (history.evidence().size() > 200) {
                status.setText(text("vathistorytoomany"));
                return;
            }
            var choices = new ArrayList<JCheckBox>();
            if (!history.evidence().isEmpty()) {
                var list = new JPanel();
                list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
                for (var item : history.evidence()) {
                    var label = new JCheckBox(
                            "#" + item.id() + " | " + item.recordedAt() + " | "
                                    + raw(item.recordedBy()) + " | " + raw(item.reference()) + " | "
                                    + text("vathistorycoverage") + " " + item.claimedCoverage() + " | "
                                    + text("vathistoryknown") + " " + item.knownSettlements());
                    label.setName("vat-history-evidence-" + item.id());
                    choices.add(label);
                    list.add(label);
                }
                var scroll = new JScrollPane(list);
                scroll.setPreferredSize(new Dimension(760, Math.min(300, 30 * choices.size() + 20)));
                if (JOptionPane.showConfirmDialog(
                                this, new Object[] {text("vathistorychoose"), scroll},
                                text("vathistoryscenario"), JOptionPane.OK_CANCEL_OPTION,
                                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                    return;
                }
            }
            if (!available() || selection != lease || sourceReview != review
                    || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW) {
                return;
            }
            var selected = new ArrayList<Long>();
            for (int i = 0; i < choices.size(); i++) {
                if (choices.get(i).isSelected()) selected.add(history.evidence().get(i).id());
            }
            var scenario = reports.inspectVatHistoryScenario(review, selected);
            var result = new StringBuilder(text("vathistorywarning"));
            result.append("\n").append(text("vathistoryassumed"))
                    .append(" ").append(scenario.assumedEvidenceIds());
            if (scenario.findings().isEmpty()) result.append("\n").append(text("vathistorynone"));
            for (var finding : scenario.findings()) {
                result.append("\n")
                        .append(text(finding.kind() == VatSettlementHistory.Kind.UNREVIEWED_COVERAGE
                                ? "vathistorygap" : "vathistoryoverlap"))
                        .append(" ").append(finding.period().first())
                        .append(" – ").append(finding.period().last());
            }
            status.setText(result.toString());
            status.setCaretPosition(0);
        } catch (SQLException | IllegalArgumentException failure) {
            status.setText(text("failed") + " " + failure.getMessage());
        }
        controls();
    }

    private void checkSources() {
        if (!available() || selectedKind() != Kind.VAT_SETTLEMENT_PREVIEW || sourceReview == null) {
            return;
        }
        var review = sourceReview;
        var reports = selection.reports();
        run(
                () -> reports.checkVatSettlementSources(review),
                state ->
                        status.setText(
                                text(
                                        state
                                                        == NormalizedFinancialReports
                                                                .VatSettlementSourceState.UNCHANGED
                                                ? "vatsourcesunchanged"
                                                : "vatsourceschanged")),
                false);
    }

    private <T> void run(Callable<T> action, Consumer<T> success) {
        run(action, success, true);
    }

    private <T> void run(Callable<T> action, Consumer<T> success, boolean replaceResult) {
        if (replaceResult) clear();
        setBusy(true);
        long request = ++revision;
        long inputs = inputRevision;
        status.setText(text("working"));
        controls();
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception {
                return action.call();
            }

            protected void done() {
                if (closed || request != revision) return;
                setBusy(false);
                if (closed || request != revision) return;
                try {
                    var result = get();
                    if (available() && inputs == inputRevision) {
                        success.accept(result);
                        if (replaceResult) displayedSnapshot = captureDisplayedSnapshot();
                    } else {
                        clear();
                        status.setText(text("instructions"));
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    clear();
                    status.setText(text("failed"));
                } catch (ExecutionException failure) {
                    clear();
                    status.setText(text("failed") + " " + failure.getCause().getMessage());
                }
                if (selection != null && selection.isBlocked()) {
                    reset();
                    status.setText(text("blocked"));
                }
                controls();
            }
        }.execute();
    }

    private FinancialReportSnapshotPdf.Snapshot captureDisplayedSnapshot() {
        if (header.getText().isBlank()) return null;
        var columns = new java.util.ArrayList<String>();
        var values = new java.util.ArrayList<java.util.List<String>>();
        for (int col = 0; col < model.getColumnCount(); col++) {
            columns.add(model.getColumnName(col));
        }
        for (int row = 0; row < model.getRowCount(); row++) {
            var cells = new java.util.ArrayList<String>();
            for (int col = 0; col < model.getColumnCount(); col++) {
                Object cell = model.getValueAt(row, col);
                if (cell instanceof BigDecimal amount) {
                    cells.add(pdfDecimal(amount));
                } else if ((selectedKind() == Kind.OWN && col > 0)
                        || (selectedKind() == Kind.VAT_SETTLEMENT_PREVIEW && (col == 2 || col == 3))) {
                    String amount = String.valueOf(cell);
                    cells.add(amount.isEmpty() ? "" : pdfDecimal(new BigDecimal(amount)));
                } else {
                    cells.add(String.valueOf(cell));
                }
            }
            values.add(cells);
        }
        return new FinancialReportSnapshotPdf.Snapshot(
                kind.getSelectedItem().toString(),
                header.getText() + "\n" + text("pdfmeaning"),
                columns,
                values);
    }

    private void exportSnapshot(boolean ownLayout) {
        if (!available() || displayedSnapshot == null || (ownLayout && ownLayoutSnapshot == null)) return;
        var snapshot = displayedSnapshot;
        var layout = ownLayoutSnapshot;
        long inputs = inputRevision;
        java.nio.file.Path destination;
        try {
            destination = destinationChooser.choose(this);
        } catch (RuntimeException error) {
            status.setText(text("pdffailed") + " " + error.getMessage());
            return;
        }
        // A modal chooser may process replacement/closure events before returning.
        if (destination == null || !available() || displayedSnapshot != snapshot || inputRevision != inputs) return;
        long request = ++revision;
        setBusy(true);
        status.setText(text("pdfworking"));
        controls();
        new SwingWorker<java.nio.file.Path, Void>() {
            protected java.nio.file.Path doInBackground() throws Exception {
                return ownLayout ? layout.export(destination) : snapshotWriter.write(snapshot, destination);
            }

            protected void done() {
                if (closed || request != revision) return;
                setBusy(false);
                try {
                    var path = get();
                    if (available() && inputs == inputRevision) status.setText(text("pdfsaved") + " " + path);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    if (available() && inputs == inputRevision) status.setText(text("pdffailed"));
                } catch (ExecutionException error) {
                    if (available() && inputs == inputRevision) {
                        status.setText(text("pdffailed") + " " + error.getCause().getMessage());
                    }
                }
                if (inputs != inputRevision && available()) status.setText(text("instructions"));
                if (selection != null && selection.isBlocked()) {
                    clear();
                    status.setText(text("blocked"));
                }
                controls();
            }
        }.execute();
    }

    private void controls() {
        boolean enabled = available();
        Kind selected = selectedKind();
        kind.setEnabled(enabled);
        suggestVatDates.setVisible(isVat(selected));
        suggestVatDates.setEnabled(enabled && isVat(selected));
        export.setEnabled(enabled && displayedSnapshot != null);
        exportOwnLayout.setVisible(selected == Kind.OWN);
        exportOwnLayout.setEnabled(enabled && selected == Kind.OWN && ownLayoutSnapshot != null);
        recheckSources.setEnabled(
                enabled
                        && selected == Kind.VAT_SETTLEMENT_PREVIEW
                        && sourceReview != null
                        && displayedSnapshot != null);
        postVat.setVisible(selected == Kind.VAT_SETTLEMENT_PREVIEW);
        postVat.setEnabled(enabled && selected == Kind.VAT_SETTLEMENT_PREVIEW && sourceReview != null);
        approveEvidence.setVisible(selected == Kind.VAT_SETTLEMENT_PREVIEW);
        approveEvidence.setEnabled(enabled && selected == Kind.VAT_SETTLEMENT_PREVIEW && sourceReview != null);
        recordEvidence.setVisible(selected == Kind.VAT_SETTLEMENT_PREVIEW);
        recordEvidence.setEnabled(enabled && selected == Kind.VAT_SETTLEMENT_PREVIEW && sourceReview != null);
        historyScenario.setEnabled(
                enabled && selected == Kind.VAT_SETTLEMENT_PREVIEW
                        && sourceReview != null && displayedSnapshot != null);
        from.setEnabled(enabled && selectedKind() != Kind.BALANCE);
        to.setEnabled(enabled);
        account.setEnabled(enabled && selected == Kind.LEDGER);
        ownReport.setEnabled(enabled && selected == Kind.OWN);
        String choiceKey = selected == Kind.OWN ? "own" : "account";
        choiceLabel.setText(text(choiceKey));
        choiceLabel.setLabelFor(selected == Kind.OWN ? ownReport : account);
        choiceLayout.show(choiceField, choiceKey);
        load.setEnabled(enabled && (selected == Kind.LEDGER || selected == Kind.OWN));
        load.setText(text(selected == Kind.OWN ? "ownload" : "load"));
        var choice = (AccountChoice) account.getSelectedItem();
        var reportChoice = (OwnReportChoice) ownReport.getSelectedItem();
        ownTitleActions.getParent().setVisible(selected == Kind.OWN);
        newDefinition.setEnabled(enabled && selected == Kind.OWN);
        for (var button : java.util.List.of(editDefinition, copyDefinition, deleteDefinition)) {
            button.setEnabled(enabled && selected == Kind.OWN && reportChoice != null && reportChoice.value() != null);
        }
        loadOwnTitle.setEnabled(enabled && selected == Kind.OWN
                && reportChoice != null && reportChoice.value() != null);
        ownTitle.setEnabled(enabled && selected == Kind.OWN && ownTitleSource != null);
        saveOwnTitle.setEnabled(enabled && selected == Kind.OWN && changedOwnTitle());
        generate.setEnabled(
                enabled
                        && selected != null
                        && (selectedKind() == Kind.BALANCE || !from.getText().isBlank())
                        && !to.getText().isBlank()
                        && (selected != Kind.LEDGER || (choice != null && choice.value() != null))
                        && (selected != Kind.OWN || (reportChoice != null && reportChoice.value() != null)));
        rows.setEnabled(enabled);
    }

    /** Clears display and fences callbacks without owning application/database lifetime. */
    @Override
    public void close() {
        requireEdt();
        closed = true;
        revision++;
        reset();
        status.setText(text(selection != null && selection.isBlocked() ? "blocked" : "closed"));
        controls();
    }

    private static String raw(String value) {
        return value == null
                ? "null"
                : "\""
                        + value.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace("\n", "\\n")
                                .replace("\r", "\\r")
                                .replace("\t", "\\t")
                        + "\"";
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("normalized.financialreports." + key);
    }

    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Financial reports require EDT");
        }
    }
}
