package org.fribok.bookkeeping.gui.creditinvoice;

import se.swedsoft.bookkeeping.gui.util.SSBundle;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.text.MessageFormat;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * Read-only normalized invoice/credit tables with an explicit owner and selection. This view never
 * constructs legacy frames/models or refreshes SSDB caches. Production startup remains separate.
 * All UI/lifecycle methods require the EDT; each load uses the session's dedicated gated transaction.
 */
public final class CustomerDocumentView extends JPanel implements AutoCloseable {
    private final JFrame owner;
    private CustomerDocumentGuiSession session;
    private final Rows invoices = new Rows(false), credits = new Rows(true);
    private final JTable invoiceTable = new JTable(invoices), creditTable = new JTable(credits);
    private final JLabel context = new JLabel(), status = new JLabel();
    private final JButton refresh = new JButton(text("refresh")),
            credit = new JButton(text("credit"));
    private final JButton invoiceMetadata = new JButton(text("invoicemetadata")),
            creditMetadata = new JButton(text("creditmetadata"));
    private final java.util.List<CustomerDocumentMetadataDialog> metadataDialogs = new java.util.ArrayList<>();
    private final JButton invoiceDelete = new JButton(text("invoicedelete")),
            creditDelete = new JButton(text("creditdelete"));
    private final java.util.List<CustomerDocumentDeletionDialog> deletionDialogs = new java.util.ArrayList<>();
    private final JButton invoiceJournal = new JButton(text("invoicejournal")),
            creditJournal = new JButton(text("creditjournal"));
    private final java.util.List<CustomerJournalDialog> journalDialogs = new java.util.ArrayList<>();
    private java.time.LocalDate yearFrom, yearTo;
    private final JButton invoiceCopy = new JButton(text("invoicecopy"));
    private final JButton creditCopy = new JButton(text("creditcopy"));
    private final JButton invoicePdf = new JButton(text("invoicepdf"));
    private final JButton creditPdf = new JButton(text("creditpdf"));
    private final JButton invoicePrint = new JButton(text("invoiceprint"));
    private final JButton creditPrint = new JButton(text("creditprint"));
    private final JButton interest = new JButton(text("interest"));
    private final JButton invoiceOrder = new JButton(text("invoiceorder"));
    private final JButton creditOrder = new JButton(text("creditorder"));
    private boolean copying;
    private final JButton invoiceReferences = new JButton(text("invoicereferences")),
            creditReferences = new JButton(text("creditreferences"));
    private final java.util.List<CustomerReferenceEditDialog> referenceDialogs = new java.util.ArrayList<>();
    private final JButton invoiceEdit = new JButton(text("invoiceedit")),
            creditEdit = new JButton(text("creditedit"));
    private final java.util.List<CustomerFinancialEditDialog> financialDialogs =
            new java.util.ArrayList<>();
    private long revision;
    private boolean closed;

    public CustomerDocumentView(JFrame owner, CustomerDocumentGuiSession session) {
        requireEdt(); this.owner = Objects.requireNonNull(owner, "owner");
        setLayout(new BorderLayout(8, 8));
        invoiceTable.setName("normalized-invoices"); creditTable.setName("normalized-credits");
        invoiceTable.setAutoCreateRowSorter(true); creditTable.setAutoCreateRowSorter(true);
        context.setName("document-context"); status.setName("document-status");
        refresh.setName("document-refresh"); credit.setName("document-credit");
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab(text("invoices"), new JScrollPane(invoiceTable));
        tabs.addTab(text("credits"), new JScrollPane(creditTable));
        invoiceMetadata.setName("invoice-metadata"); creditMetadata.setName("credit-metadata");
        invoiceDelete.setName("invoice-delete"); creditDelete.setName("credit-delete");
        JPanel actions = new JPanel(new java.awt.GridLayout(0, 3, 4, 4));
        actions.add(refresh); actions.add(credit); actions.add(invoiceMetadata); actions.add(creditMetadata);
        actions.add(invoiceDelete); actions.add(creditDelete);
        invoiceJournal.setName("invoice-journal"); creditJournal.setName("credit-journal");
        actions.add(invoiceJournal); actions.add(creditJournal);
        invoiceEdit.setName("invoice-edit");
        creditEdit.setName("credit-edit");
        actions.add(invoiceEdit);
        actions.add(creditEdit);
        invoiceReferences.setName("invoice-references"); creditReferences.setName("credit-references");
        actions.add(invoiceReferences); actions.add(creditReferences);
        invoiceReferences.addActionListener(event -> references(false));
        creditReferences.addActionListener(event -> references(true));
        actions.add(invoiceCopy);
        actions.add(creditCopy);
        actions.add(invoicePdf);
        actions.add(creditPdf);
        actions.add(interest);
        actions.add(invoicePrint);
        actions.add(creditPrint);
        actions.add(invoiceOrder);
        actions.add(creditOrder);
        invoiceOrder.setName("invoice-row-order");
        creditOrder.setName("credit-row-order");
        invoiceOrder.addActionListener(event -> reorderRows(false));
        creditOrder.addActionListener(event -> reorderRows(true));
        invoicePrint.setName("invoice-print");
        creditPrint.setName("credit-print");
        invoicePrint.addActionListener(event -> printDocument(false));
        creditPrint.addActionListener(event -> printDocument(true));
        interest.setName("invoice-interest");
        interest.addActionListener(event -> createInterest());
        invoicePdf.setName("invoice-pdf");
        creditPdf.setName("credit-pdf");
        invoicePdf.addActionListener(event -> exportDocument(false));
        creditPdf.addActionListener(event -> exportDocument(true));
        creditCopy.setName("credit-copy");
        creditCopy.addActionListener(event -> copyCredit());
        invoiceCopy.setName("invoice-copy");
        invoiceCopy.addActionListener(event -> copyInvoice());
        invoiceEdit.addActionListener(event -> financial(false));
        creditEdit.addActionListener(event -> financial(true));
        invoiceJournal.addActionListener(event -> journal(CustomerJournalAdapter.Kind.INVOICE));
        creditJournal.addActionListener(event -> journal(CustomerJournalAdapter.Kind.CREDIT));
        invoiceDelete.addActionListener(event -> deletion(false)); creditDelete.addActionListener(event -> deletion(true));
        invoiceTable.getSelectionModel().addListSelectionListener(event -> selectionEnablement());
        creditTable.getSelectionModel().addListSelectionListener(event -> selectionEnablement());
        invoiceMetadata.addActionListener(event -> metadata(false)); creditMetadata.addActionListener(event -> metadata(true));
        JPanel bottom = new JPanel(new BorderLayout()); bottom.add(status); bottom.add(actions, BorderLayout.EAST);
        add(context, BorderLayout.NORTH); add(tabs); add(bottom, BorderLayout.SOUTH);
        refresh.addActionListener(event -> refresh());
        credit.addActionListener(event -> CustomerCreditMenuBinding.openIfInstalled(owner));
        replaceSelection(session);
    }

    /** Clears old-company rows immediately; a superseded worker can never repopulate them. */
    public void replaceSelection(CustomerDocumentGuiSession selected) {
        requireEdt(); if (closed) throw new IllegalStateException("Document view is closed");
        Objects.requireNonNull(selected, "session");
        CustomerCreditMenuBinding.install(owner, selected, this::creditSaved);
        for (var dialog : List.copyOf(metadataDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(deletionDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(journalDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(financialDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(referenceDialogs)) dialog.invalidateSelection();
        session = selected; revision++; yearFrom = null; yearTo = null;
        setTables(List.of(), List.of()); selectionEnablement();
        context.setText(text("loading")); refresh();
    }

    /** Accept only confirmed commits for this company/year; source row indices are never used. */
    public void creditSaved(CustomerCreditMenuBinding.Saved saved) {
        requireEdt(); Objects.requireNonNull(saved, "saved");
        if (!closed && session.isActive() && saved.companyId() == session.companyId()
                && saved.yearId() == session.yearId()) refresh();
    }

    private void selectionEnablement() {
        boolean active = !closed && session != null && session.isActive();
        invoicePrint.setEnabled(active && !copying && invoiceTable.getSelectedRow() >= 0);
        creditPrint.setEnabled(active && !copying && creditTable.getSelectedRow() >= 0);
        invoicePdf.setEnabled(active && !copying && invoiceTable.getSelectedRow() >= 0);
        interest.setEnabled(active && !copying && yearTo != null && invoiceTable.getSelectedRow() >= 0);
        creditPdf.setEnabled(active && !copying && creditTable.getSelectedRow() >= 0);
        invoiceCopy.setEnabled(active && !copying && invoiceTable.getSelectedRow() >= 0 && yearTo != null);
        creditCopy.setEnabled(active && !copying && creditTable.getSelectedRow() >= 0 && yearTo != null);
        invoiceMetadata.setEnabled(active && invoiceTable.getSelectedRow() >= 0);
        creditMetadata.setEnabled(active && creditTable.getSelectedRow() >= 0);
        invoiceDelete.setEnabled(active && invoiceTable.getSelectedRow() >= 0);
        creditDelete.setEnabled(active && creditTable.getSelectedRow() >= 0);
        invoiceJournal.setEnabled(active && yearFrom != null && yearTo != null);
        creditJournal.setEnabled(active && yearFrom != null && yearTo != null);
        invoiceEdit.setEnabled(active && unbookedSelection(invoiceTable, invoices));
        creditEdit.setEnabled(active && unbookedSelection(creditTable, credits));
        invoiceOrder.setEnabled(active && !copying && unbookedSelection(invoiceTable, invoices));
        creditOrder.setEnabled(active && !copying && unbookedSelection(creditTable, credits));
        invoiceReferences.setEnabled(active && unbookedSelection(invoiceTable, invoices));
        creditReferences.setEnabled(active && unbookedSelection(creditTable, credits));
    }

    private void reorderRows(boolean creditDocument) {
        var selected = session;
        var id = selection(creditDocument ? creditTable : invoiceTable, creditDocument ? credits : invoices);
        if (id == null || closed || copying || !selected.isActive()) return;
        runDocumentAction(selected, () -> selected.rowOrder(creditDocument, id), reviewed -> {
            if (reviewed.rows().size() < 2) { status.setText(text("orderempty")); return; }
            var model = new DefaultListModel<org.fribok.bookkeeping.service.invoice.NormalizedCustomerRowOrder.Row>();
            model.addAll(reviewed.rows());
            var list = new JList<>(model);
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setSelectedIndex(0);
            var up = new JButton(text("orderup"));
            var down = new JButton(text("orderdown"));
            up.addActionListener(event -> moveListRow(list, model, -1));
            down.addActionListener(event -> moveListRow(list, model, 1));
            var controls = new JPanel();
            controls.add(up); controls.add(down);
            var form = new JPanel(new BorderLayout());
            form.add(new JLabel(text("orderconfirm")), BorderLayout.NORTH);
            form.add(new JScrollPane(list));
            form.add(controls, BorderLayout.SOUTH);
            if (JOptionPane.showConfirmDialog(this, form, text(creditDocument ? "creditorder" : "invoiceorder"),
                    JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION || closed || selectionChanged(selected)) return;
            var order = java.util.Collections.list(model.elements()).stream().map(row -> row.key()).toList();
            if (!order.equals(reviewed.rows().stream().map(row -> row.key()).toList())) {
                runDocumentAction(selected, () -> { selected.saveRowOrder(reviewed, order); return true; }, ignored -> refresh());
            }
        });
    }

    private static <T> void moveListRow(JList<T> list, DefaultListModel<T> model, int offset) {
        int from = list.getSelectedIndex(), to = from + offset;
        if (from < 0 || to < 0 || to >= model.size()) return;
        model.add(to, model.remove(from));
        list.setSelectedIndex(to);
    }

    private void printDocument(boolean creditDocument) {
        var selected = session;
        var id = selection(creditDocument ? creditTable : invoiceTable, creditDocument ? credits : invoices);
        if (id == null || closed || copying || !selected.isActive()) return;
        runDocumentAction(selected, () -> selected.printDocument(creditDocument, id), printed -> {
            if (printed) refresh();
        });
    }

    private void exportDocument(boolean creditDocument) {
        var selected = session;
        Long id = selection(creditDocument ? creditTable : invoiceTable, creditDocument ? credits : invoices);
        if (id == null || closed || copying || !selected.isActive()) return;
        var chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File((creditDocument ? "kredit-" : "faktura-") + id + ".pdf"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION || closed || selectionChanged(selected)) return;
        var destination = chooser.getSelectedFile().toPath();
        copying = true;
        selectionEnablement();
        new SwingWorker<java.nio.file.Path, Void>() {
            @Override protected java.nio.file.Path doInBackground() throws Exception {
                return selected.exportDocumentPdf(creditDocument, id, destination);
            }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || selectionChanged(selected)) return;
                try {
                    get();
                    status.setText(text("pdfsaved"));
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private boolean selectionChanged(CustomerDocumentGuiSession selected) {
        return session != selected || !selected.isActive();
    }

    private void createInterest() {
        var selected = session;
        var id = selection(invoiceTable, invoices);
        if (!interest.isEnabled() || id == null) return;
        var input = JOptionPane.showInputDialog(this, text("interestdate"), yearTo.toString());
        if (input == null || closed || selectionChanged(selected)) return;
        final java.time.LocalDate date;
        try { date = java.time.LocalDate.parse(input.strip()); }
        catch (java.time.format.DateTimeParseException invalid) { status.setText(text("interestdate")); return; }
        runDocumentAction(selected, () -> selected.previewInterest(id, date), review -> {
            var d = review.details();
            var message = MessageFormat.format(text("interestconfirm"), d.sourceNumber(), d.dueDate(),
                    d.paidDate(), d.issueDate(), d.principal().stripTrailingZeros().toPlainString(),
                    d.rate().stripTrailingZeros().toPlainString(), d.interest().toPlainString(),
                    Objects.toString(d.currency(), ""), d.account());
            if (JOptionPane.showConfirmDialog(this, message, text("interest"), JOptionPane.OK_CANCEL_OPTION)
                    == JOptionPane.OK_OPTION && !closed && !selectionChanged(selected)) {
                runDocumentAction(selected, () -> selected.confirmInterest(review), number -> refresh());
            }
        });
    }

    private <T> void runDocumentAction(CustomerDocumentGuiSession selected, java.util.concurrent.Callable<T> work,
            java.util.function.Consumer<T> success) {
        copying = true;
        selectionEnablement();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || selectionChanged(selected)) return;
                try { success.accept(get()); }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
                catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private void copyInvoice() {
        var selected = session;
        var id = selection(invoiceTable, invoices);
        if (!invoiceCopy.isEnabled() || id == null) return;
        String input = JOptionPane.showInputDialog(this, text("invoicecopydate"), yearTo.toString());
        if (input == null || selected != session || !selected.isActive()) return;
        final java.time.LocalDate date;
        try {
            date = java.time.LocalDate.parse(input.strip());
        } catch (java.time.format.DateTimeParseException invalid) {
            status.setText(text("invoicecopydate"));
            return;
        }
        copying = true;
        selectionEnablement();
        new SwingWorker<CustomerDocumentGuiSession.InvoiceCopyReview, Void>() {
            @Override protected CustomerDocumentGuiSession.InvoiceCopyReview doInBackground() throws Exception {
                return selected.previewInvoiceCopy(id, date);
            }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || session != selected || !selected.isActive()) return;
                try {
                    var review = get();
                    String summary = MessageFormat.format(text("invoicecopyconfirm"), review.sourceNumber(),
                            review.customer(), date, review.rows());
                    if (JOptionPane.showConfirmDialog(CustomerDocumentView.this, summary, text("invoicecopy"),
                            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION && session == selected
                            && selected.isActive()) confirmCopy(selected, review);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private void confirmCopy(CustomerDocumentGuiSession selected, CustomerDocumentGuiSession.InvoiceCopyReview review) {
        copying = true;
        selectionEnablement();
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception { return selected.confirmInvoiceCopy(review); }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || session != selected || !selected.isActive()) return;
                try {
                    get();
                    refresh();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private void copyCredit() {
        var selected = session;
        var id = selection(creditTable, credits);
        if (!creditCopy.isEnabled() || id == null) return;
        String input = JOptionPane.showInputDialog(this, text("creditcopydate"), yearTo.toString());
        if (input == null || selected != session || !selected.isActive()) return;
        final java.time.LocalDate date;
        try {
            date = java.time.LocalDate.parse(input.strip());
        } catch (java.time.format.DateTimeParseException invalid) {
            status.setText(text("creditcopydate"));
            return;
        }
        copying = true;
        selectionEnablement();
        new SwingWorker<CustomerDocumentGuiSession.CreditCopyReview, Void>() {
            @Override protected CustomerDocumentGuiSession.CreditCopyReview doInBackground() throws Exception {
                return selected.previewCreditCopy(id, date);
            }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || session != selected || !selected.isActive()) return;
                try {
                    var review = get();
                    String summary = MessageFormat.format(text("creditcopyconfirm"), review.sourceNumber(),
                            review.invoiceNumber(), review.customer(), date, review.rows(),
                            review.amount().toPlainString(), review.balance().toPlainString());
                    if (JOptionPane.showConfirmDialog(CustomerDocumentView.this, summary, text("creditcopy"),
                            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION && session == selected
                            && selected.isActive()) confirmCreditCopy(selected, review);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private void confirmCreditCopy(CustomerDocumentGuiSession selected, CustomerDocumentGuiSession.CreditCopyReview review) {
        copying = true;
        selectionEnablement();
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception { return selected.confirmCreditCopy(review); }
            @Override protected void done() {
                copying = false;
                selectionEnablement();
                if (closed || session != selected || !selected.isActive()) return;
                try {
                    get();
                    refresh();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(MessageFormat.format(text("failed"), failed.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private void metadata(boolean isCredit) {
        requireEdt(); if (closed || !session.isActive()) return;
        Long id = selection(isCredit ? creditTable : invoiceTable, isCredit ? credits : invoices);
        if (id == null) return;
        CustomerDocumentGuiSession selected = session;
        try {
            var kind = isCredit ? CustomerDocumentMetadataAdapter.Kind.CREDIT : CustomerDocumentMetadataAdapter.Kind.INVOICE;
            var dialog = new CustomerDocumentMetadataDialog(owner, selected.metadata(kind, id), saved -> {
                if (!closed && session == selected && selected.isActive() && saved.companyId() == selected.companyId()
                        && saved.yearId() == selected.yearId()) refresh();
            });
            metadataDialogs.add(dialog);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosed(java.awt.event.WindowEvent event) { metadataDialogs.remove(dialog); }
            });
            dialog.setVisible(true);
        } catch (java.sql.SQLException failure) {
            status.setText(MessageFormat.format(text("failed"), failure.getMessage()));
        }
    }

    private void deletion(boolean isCredit) {
        requireEdt(); if (closed || !session.isActive()) return;
        Long id = selection(isCredit ? creditTable : invoiceTable, isCredit ? credits : invoices);
        if (id == null) return;
        CustomerDocumentGuiSession selected = session;
        try {
            var kind = isCredit ? org.fribok.bookkeeping.service.invoice.NormalizedCustomerDocumentDeletionService.Kind.CREDIT
                    : org.fribok.bookkeeping.service.invoice.NormalizedCustomerDocumentDeletionService.Kind.INVOICE;
            var dialog = new CustomerDocumentDeletionDialog(owner, selected.deletion(kind, id), saved -> {
                if (!closed && session == selected && selected.isActive() && saved.companyId() == selected.companyId()
                        && saved.yearId() == selected.yearId()) refresh();
            });
            deletionDialogs.add(dialog);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosed(java.awt.event.WindowEvent event) { deletionDialogs.remove(dialog); }
            });
            dialog.setVisible(true);
        } catch (java.sql.SQLException failure) {
            status.setText(MessageFormat.format(text("failed"), failure.getMessage()));
        }
    }

    private void journal(CustomerJournalAdapter.Kind kind) {
        requireEdt(); if (closed || !session.isActive() || yearFrom == null || yearTo == null) return;
        CustomerDocumentGuiSession selected = session;
        try {
            var dialog = new CustomerJournalDialog(owner, selected.journal(kind), yearFrom, yearTo, saved -> {
                if (!closed && session == selected && selected.isActive() && saved.companyId() == selected.companyId()
                        && saved.yearId() == selected.yearId()) {
                    refresh();
                    firePropertyChange("voucherPosted", null, selected);
                }
            });
            journalDialogs.add(dialog);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosed(java.awt.event.WindowEvent event) { journalDialogs.remove(dialog); }
            });
            dialog.setVisible(true);
        } catch (java.sql.SQLException failure) {
            status.setText(MessageFormat.format(text("failed"), failure.getMessage()));
        }
    }

    private static boolean unbookedSelection(JTable table, Rows rows) {
        int selected = table.getSelectedRow();
        if (selected < 0 || selected >= table.getRowCount()) return false;
        int model = table.convertRowIndexToModel(selected);
        return model >= 0 && model < rows.values.size() && !rows.values.get(model).entered();
    }

    private void references(boolean isCredit) {
        requireEdt();
        if (closed || !session.isActive()) return;
        Long id = selection(isCredit ? creditTable : invoiceTable, isCredit ? credits : invoices);
        if (id == null) return;
        var selected = session;
        try {
            var kind = isCredit
                    ? org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.CREDIT
                    : org.fribok.bookkeeping.service.invoice.NormalizedCustomerReferenceEdit.Kind.INVOICE;
            var dialog = new CustomerReferenceEditDialog(owner, selected.referenceEdit(kind, id), saved -> {
                if (!closed && session == selected && selected.isActive()
                        && saved.company() == selected.companyId() && saved.year() == selected.yearId()) refresh();
            });
            referenceDialogs.add(dialog);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosed(java.awt.event.WindowEvent event) { referenceDialogs.remove(dialog); }
            });
            dialog.setVisible(true);
        } catch (java.sql.SQLException failure) {
            status.setText(MessageFormat.format(text("failed"), failure.getMessage()));
        }
    }

    private void financial(boolean isCredit) {
        requireEdt();
        if (closed || !session.isActive()) return;
        Long id = selection(isCredit ? creditTable : invoiceTable, isCredit ? credits : invoices);
        if (id == null) return;
        CustomerDocumentGuiSession selected = session;
        try {
            var kind =
                    isCredit
                            ? org.fribok.bookkeeping.service.invoice
                                    .NormalizedCustomerFinancialEditService.Kind.CREDIT
                            : org.fribok.bookkeeping.service.invoice
                                    .NormalizedCustomerFinancialEditService.Kind.INVOICE;
            var dialog =
                    new CustomerFinancialEditDialog(
                            owner,
                            selected.financialEdit(kind, id),
                            saved -> {
                                if (!closed
                                        && session == selected
                                        && selected.isActive()
                                        && saved.companyId() == selected.companyId()
                                        && saved.yearId() == selected.yearId()) refresh();
                            });
            financialDialogs.add(dialog);
            dialog.addWindowListener(
                    new java.awt.event.WindowAdapter() {
                        @Override
                        public void windowClosed(java.awt.event.WindowEvent event) {
                            financialDialogs.remove(dialog);
                        }
                    });
            dialog.setVisible(true);
        } catch (java.sql.SQLException failure) {
            status.setText(MessageFormat.format(text("failed"), failure.getMessage()));
        }
    }

    /** Explicit reload; both tables are replaced from the same successful snapshot on the EDT. */
    public void refresh() {
        requireEdt();
        if (closed || !session.isActive()) return;
        long request = ++revision;
        CustomerDocumentGuiSession selected = session;
        Long invoiceId = selection(invoiceTable, invoices), creditId = selection(creditTable, credits);
        status.setText(text("loading")); refresh.setEnabled(false);
        new SwingWorker<CustomerDocumentGuiSession.Documents, Void>() {
            @Override
            protected CustomerDocumentGuiSession.Documents doInBackground() throws Exception {
                return selected.documents();
            }

            @Override
            protected void done() {
                if (closed || request != revision || session != selected || !selected.isActive())
                    return;
                refresh.setEnabled(true);
                try {
                    var snapshot = get();
                    setTables(snapshot.invoices(), snapshot.credits());
                    yearFrom = snapshot.from();
                    yearTo = snapshot.to();
                    restore(invoiceTable, invoices, invoiceId);
                    restore(creditTable, credits, creditId);
                    selectionEnablement();
                    context.setText(
                            MessageFormat.format(
                                    text("context"),
                                    snapshot.companyName(),
                                    Integer.toString(snapshot.companyId()),
                                    String.valueOf(snapshot.from()),
                                    String.valueOf(snapshot.to()),
                                    Integer.toString(snapshot.yearId())));
                    status.setText(text("ready"));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    status.setText(text("interrupted"));
                } catch (ExecutionException failure) {
                    // Retain the last confirmed table snapshot; never represent load failure as
                    // empty data.
                    status.setText(
                            MessageFormat.format(text("failed"), failure.getCause().getMessage()));
                }
            }
        }.execute();
    }

    @Override public void close() {
        requireEdt(); if (closed) return;
        closed = true; revision++;
        for (var dialog : List.copyOf(metadataDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(deletionDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(journalDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(financialDialogs)) dialog.invalidateSelection();
        for (var dialog : List.copyOf(referenceDialogs)) dialog.invalidateSelection();
        CustomerCreditMenuBinding.closeIfInstalled(owner, session);
        setTables(List.of(), List.of()); refresh.setEnabled(false); credit.setEnabled(false); selectionEnablement();
        status.setText(text("closed"));
    }

    private void setTables(List<CustomerDocumentGuiSession.Document> invoiceRows,
                           List<CustomerDocumentGuiSession.Document> creditRows) {
        invoices.values = List.copyOf(invoiceRows); credits.values = List.copyOf(creditRows);
        invoices.fireTableDataChanged(); credits.fireTableDataChanged();
    }

    private static Long selection(JTable table, Rows rows) {
        int row = table.getSelectedRow();
        return row < 0 ? null : rows.values.get(table.convertRowIndexToModel(row)).id();
    }
    private static void restore(JTable table, Rows rows, Long id) {
        table.clearSelection(); if (id == null) return;
        for (int i = 0; i < rows.values.size(); i++) if (rows.values.get(i).id() == id) {
            int view = table.convertRowIndexToView(i);
            if (view >= 0) table.setRowSelectionInterval(view, view);
            return;
        }
    }
    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread())
            throw new IllegalStateException("Document view requires the EDT");
    }
    private static String text(String key) {
        return SSBundle.getBundle().getString("customer.documents." + key);
    }

    private static final class Rows extends AbstractTableModel {
        private final boolean credit;
        private List<CustomerDocumentGuiSession.Document> values = List.of();
        private final String[] columns = {
            "id", "number", "date", "customer", "currency", "total", "balance", "entered"
        };

        Rows(boolean credit) { this.credit = credit; }
        public int getRowCount() { return values.size(); }
        public int getColumnCount() { return columns.length; }
        public String getColumnName(int column) {
            return text(credit && column == 6 ? "crediting" : columns[column]);
        }
        public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 0 -> Long.class;
                case 1 -> Integer.class;
                case 2 -> java.time.LocalDate.class;
                case 5 -> java.math.BigDecimal.class;
                case 6 -> credit ? Integer.class : java.math.BigDecimal.class;
                case 7 -> Boolean.class;
                default -> String.class;
            };
        }
        public Object getValueAt(int row, int column) {
            var value = values.get(row);
            return switch (column) {
                case 0 -> value.id(); case 1 -> value.number(); case 2 -> value.date();
                case 3 -> value.customer(); case 4 -> value.currency(); case 5 -> value.total();
                case 6 -> credit ? value.creditingNumber() : value.balance(); case 7 -> value.entered();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
