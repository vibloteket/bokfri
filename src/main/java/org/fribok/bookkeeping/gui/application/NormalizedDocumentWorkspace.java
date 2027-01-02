package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.application.DocumentSequence;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Company;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner.Year;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerDocumentView;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierDocumentView;

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.MessageFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JComboBox;
import se.swedsoft.bookkeeping.gui.company.pages.CompanyIdentityChoices;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * Explicit opt-in host for the two restricted normalized document views. Adopts exclusive ownership
 * of the supplied application owner, not its JFrame or database. This is not legacy application
 * bootstrap: construct it deliberately in a dedicated owner window behind the format-3 guard.
 */
public final class NormalizedDocumentWorkspace extends JPanel implements AutoCloseable {
    private record CompanyChoice(Company value) {
        public String toString() {
            return value == null
                    ? text("choosecompany")
                    : value.id() + " : " + literal(value.name());
        }
    }

    private record YearChoice(Year value) {
        public String toString() {
            return value == null
                    ? text("chooseyear")
                    : value.id() + " : " + value.from() + " - " + value.to();
        }
    }

    private final JFrame frame;
    private final NormalizedApplicationOwner application;
    private final JComboBox<CompanyChoice> companies = new JComboBox<>();
    private final JComboBox<YearChoice> years = new JComboBox<>();
    private final JButton reload = new JButton(text("reload"));
    private final JButton apply = new JButton(text("apply"));
    private final JButton createInvoice = new JButton(NormalizedInvoiceCreationDialog.text("open"));
    private final JButton backup = new JButton(NormalizedBackupDialog.text("backup"));
    private final JButton restoreCopy = new JButton(NormalizedBackupDialog.text("restore"));
    private final JTextArea context = area();
    private final JTextArea status = area();
    private final JTabbedPane tabs = new JTabbedPane();
    private final JButton deliveryDefaults = new JButton(text("deliverydefaults"));
    private final JButton documentSequences = new JButton(text("documentsequences"));
    private final JButton paymentDefaults = new JButton(text("paymentdefaults"));
    private final JButton vatRates = new JButton(text("vatrates"));
    private final JButton vatPeriod = new JButton(text("vatperiod"));
    private final JButton defaultAccounts = new JButton(text("defaultaccounts"));
    private final JButton paymentAccounts = new JButton(text("paymentaccounts"));
    private final JButton inputVatDefault = new JButton(text("inputvatdefault"));
    private final JButton companyContact = new JButton(text("contactedit"));
    private final JButton companyIdentity = new JButton(text("companyidentity"));
    private final JButton companyLogo = new JButton(text("companylogo"));
    private final JButton declaration = new JButton(text("declaration"));
    private final JButton registration = new JButton(text("registration"));
    private final JButton baseCurrency = new JButton(text("basecurrency"));
    private final JButton rounding = new JButton(text("rounding"));
    private final JButton measurementUnits = new JButton(text("measurementunits"));
    private final JButton outgoingMail = new JButton(text("outgoingmail"));
    private final JButton paymentDetails = new JButton(text("paymentdetails"));
    private final JButton standardText = new JButton(SSBundle.getBundle().getString("companyframe.pages.standardtexts"));
    private final JButton yearEndLock = new JButton(text("yearendlock"));
    private final JButton postingLock = new JButton(text("postinglock"));
    private final JButton yearDates = new JButton(text("yeardates"));
    private final JButton deleteYear = new JButton(text("yeardelete"));
    private final JButton deleteCompany = new JButton(text("companydelete"));
    private final NormalizedYearCreationPanel yearCreation;
    private final NormalizedCompanyCreationPanel companyCreation;
    private final NormalizedManualVoucherPanel vouchers;
    private final NormalizedVoucherRegisterPanel voucherRegister;
    private final NormalizedVoucherReversalPanel voucherReversal;
    private final NormalizedFinancialReportsPanel reports;
    private final NormalizedOpeningBalancesPanel openingBalances;
    private final NormalizedAccountingDefinitionsPanel accountingDefinitions = new NormalizedAccountingDefinitionsPanel();
    private final NormalizedBudgetPanel budget;
    private final NormalizedAccountMaintenancePanel accounts = new NormalizedAccountMaintenancePanel();
    private final NormalizedPlanCataloguePanel planCatalogue = new NormalizedPlanCataloguePanel();
    private final NormalizedPaymentJournalPanel paymentJournals;
    private final NormalizedSupplierContactsPanel supplierContacts;
    private final NormalizedCustomerContactsPanel customerContacts;
    private final NormalizedPeriodicInvoicePanel periodicInvoices;
    private final NormalizedProductDescriptionPanel productDescriptions;
    private final NormalizedCustomerOrdersPanel customerOrders;
    private final NormalizedTendersPanel tenders;
    private final NormalizedRegisterSpreadsheetPanel registerSpreadsheet;
    private final NormalizedPurchaseReceiptPanel purchasing;
    private final NormalizedStockOverviewPanel stockOverview;
    private final NormalizedCataloguePanel catalogue = new NormalizedCataloguePanel();
    private final NormalizedStockHistoryPanel stockHistory;
    private final NormalizedOutboundDeliveryPanel dispatch;
    private final NormalizedInventoryCountPanel inventoryCount;
    private final Timer health;
    private final WindowAdapter window;
    private CustomerDocumentView customers;
    private SupplierDocumentView suppliers;
    private Selection selected;
    private boolean busy;
    private boolean closed;
    private boolean blocked;
    private boolean failed;
    private long revision;

    /** Constructs on the EDT; catalogue loading and selection validation run off the EDT. */
    public NormalizedDocumentWorkspace(JFrame frame, NormalizedApplicationOwner application) {
        super(new BorderLayout(8, 8));
        requireEdt();
        this.frame = Objects.requireNonNull(frame);
        this.application = Objects.requireNonNull(application);
        vouchers = new NormalizedManualVoucherPanel();
        voucherRegister = new NormalizedVoucherRegisterPanel();
        voucherReversal = new NormalizedVoucherReversalPanel();
        reports = new NormalizedFinancialReportsPanel();
        openingBalances = new NormalizedOpeningBalancesPanel();
        budget = new NormalizedBudgetPanel();
        paymentJournals = new NormalizedPaymentJournalPanel();
        supplierContacts = new NormalizedSupplierContactsPanel();
        stockHistory = new NormalizedStockHistoryPanel(this::refreshStockViews);
        stockHistory.addPropertyChangeListener("busy", event -> controls());
        stockOverview = new NormalizedStockOverviewPanel();
        stockOverview.addPropertyChangeListener("busy", event -> controls());
        catalogue.addPropertyChangeListener("busy", event -> controls());
        dispatch = new NormalizedOutboundDeliveryPanel(this::refreshStockViews);
        dispatch.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        inventoryCount = new NormalizedInventoryCountPanel(this::refreshStockViews);
        inventoryCount.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        customerContacts = new NormalizedCustomerContactsPanel();
        customerContacts.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        purchasing = new NormalizedPurchaseReceiptPanel(lease -> {
            if (selected == lease && !closed && lease.isActive()) suppliers.refresh();
        });
        purchasing.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        productDescriptions = new NormalizedProductDescriptionPanel();
        productDescriptions.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        customerOrders = new NormalizedCustomerOrdersPanel(this::refreshStockViews, lease -> {
            if (selected == lease && !closed && lease.isActive()) customers.refresh();
        });
        customerOrders.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        tenders = new NormalizedTendersPanel(lease -> {
            if (selected == lease && !closed && lease.isActive()) {
                refreshStockViews(lease);
                customerOrders.replaceSelection(lease);
            }
        });
        tenders.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        registerSpreadsheet = new NormalizedRegisterSpreadsheetPanel();
        registerSpreadsheet.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        periodicInvoices = new NormalizedPeriodicInvoicePanel(lease -> {
            if (selected == lease && !closed && lease.isActive()) customers.refresh();
        });
        companyCreation = new NormalizedCompanyCreationPanel(application, this::reload);
        yearCreation = new NormalizedYearCreationPanel(application, this::reload);
        yearCreation.addPropertyChangeListener("busy", event -> controls());
        companyCreation.addPropertyChangeListener("busy", event -> controls());
        vouchers.addPropertyChangeListener("busy", event -> controls());
        vouchers.addPropertyChangeListener("voucherPosted", event -> invalidateVoucherRegister(event.getNewValue()));
        voucherReversal.addPropertyChangeListener("voucherPosted", event -> invalidateVoucherRegister(event.getNewValue()));
        voucherRegister.addPropertyChangeListener("busy", event -> controls());
        voucherReversal.addPropertyChangeListener("busy", event -> controls());
        reports.addPropertyChangeListener("voucherPosted", event -> invalidateVoucherRegister(event.getNewValue()));
        reports.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        openingBalances.addPropertyChangeListener("busy", event -> controls());
        budget.addPropertyChangeListener("busy", event -> controls());
        accounts.addPropertyChangeListener("busy", event -> controls());
        planCatalogue.addPropertyChangeListener("busy", event -> controls());
        paymentJournals.addPropertyChangeListener("busy", event -> controls());
        paymentJournals.addPropertyChangeListener("voucherPosted", event -> invalidateVoucherRegister(event.getNewValue()));
        accountingDefinitions.addPropertyChangeListener("busy", event -> controls());
        supplierContacts.addPropertyChangeListener("busy", event -> {
            if (application.isBlocked()) checkHealth();
            else controls();
        });
        periodicInvoices.addPropertyChangeListener("busy", event -> {
            checkHealth();
            controls();
        });
        setName("normalized-workspace");
        companies.setName("workspace-company");
        years.setName("workspace-year");
        companies.setEditable(false);
        years.setEditable(false);
        reload.setName("workspace-reload");
        apply.setName("workspace-apply");
        createInvoice.setName("workspace-invoice-create");
        createInvoice.addActionListener(event -> createInvoice());
        context.setName("workspace-context");
        status.setName("workspace-status");
        tabs.setName("workspace-documents");
        context.setText(text("unselected"));
        JPanel choices = new JPanel(new GridLayout(2, 3, 8, 8));
        choices.add(new JLabel(text("company")));
        choices.add(companies);
        choices.add(reload);
        choices.add(new JLabel(text("year")));
        choices.add(years);
        choices.add(apply);
        JPanel header = new JPanel(new BorderLayout());
        header.add(choices, BorderLayout.NORTH);
        var selectedContext = new JPanel(new BorderLayout());
        selectedContext.add(context);
        var actions = new JPanel();
        actions.add(createInvoice);
        actions.add(companyContact);
        actions.add(companyIdentity);
        companyIdentity.setName("workspace-company-identity");
        companyIdentity.addActionListener(event -> editCompanyIdentity());
        actions.add(companyLogo);
        companyLogo.setName("workspace-company-logo");
        companyLogo.addActionListener(event -> editCompanyLogo());
        actions.add(declaration);
        declaration.setName("workspace-company-declaration");
        declaration.addActionListener(event -> editCompanyDeclaration());
        actions.add(registration);
        registration.setName("workspace-company-registration");
        registration.addActionListener(event -> editCompanyRegistration());
        actions.add(baseCurrency);
        baseCurrency.setName("workspace-base-currency");
        baseCurrency.addActionListener(event -> editBaseCurrency());
        actions.add(rounding);
        rounding.setName("workspace-company-rounding");
        rounding.addActionListener(event -> editCompanyRounding());
        actions.add(measurementUnits);
        measurementUnits.setName("workspace-measurement-units");
        measurementUnits.addActionListener(event -> editCompanyMeasurementUnits());
        actions.add(outgoingMail);
        outgoingMail.setName("workspace-outgoing-mail");
        outgoingMail.addActionListener(event -> editOutgoingMail());
        actions.add(paymentDetails);
        paymentDetails.setName("workspace-company-payment-details");
        paymentDetails.addActionListener(event -> editCompanyPaymentDetails());
        actions.add(standardText);
        standardText.setName("workspace-standard-text");
        standardText.addActionListener(event -> editStandardText());
        actions.add(defaultAccounts);
        defaultAccounts.setName("workspace-default-accounts");
        defaultAccounts.addActionListener(event -> editDefaultAccount());
        actions.add(paymentAccounts);
        paymentAccounts.setName("workspace-payment-accounts");
        paymentAccounts.addActionListener(event -> editPaymentAccounts());
        actions.add(inputVatDefault);
        inputVatDefault.setName("workspace-input-vat-default");
        inputVatDefault.addActionListener(event -> editInputVatDefault());
        actions.add(deliveryDefaults);
        deliveryDefaults.setName("workspace-delivery-defaults");
        deliveryDefaults.addActionListener(event -> editCompanyDeliveryDefaults());
        actions.add(documentSequences);
        documentSequences.setName("workspace-document-sequences");
        documentSequences.addActionListener(event -> editDocumentSequence());
        actions.add(paymentDefaults);
        paymentDefaults.setName("workspace-payment-defaults");
        paymentDefaults.addActionListener(event -> editCompanyPaymentDefaults());
        actions.add(vatRates);
        vatRates.setName("workspace-vat-rates");
        vatRates.addActionListener(event -> editCompanyVatRates());
        actions.add(vatPeriod);
        vatPeriod.setName("workspace-vat-period");
        vatPeriod.addActionListener(event -> editVatPeriod());
        actions.add(deleteCompany);
        deleteCompany.setName("workspace-company-delete");
        deleteCompany.addActionListener(event -> deleteCompany());
        actions.add(yearDates);
        actions.add(yearEndLock);
        yearEndLock.setName("workspace-year-end-lock");
        yearEndLock.addActionListener(event -> lockReconciledYear());
        actions.add(postingLock);
        postingLock.setName("workspace-posting-lock");
        postingLock.addActionListener(event -> advancePostingLock());
        actions.add(deleteYear);
        deleteYear.setName("workspace-year-delete");
        deleteYear.addActionListener(event -> deleteYear());
        yearDates.setName("workspace-year-dates");
        yearDates.addActionListener(event -> editYearDates());
        companyContact.setName("workspace-company-contact");
        companyContact.addActionListener(event -> companyContact());
        actions.add(backup);
        actions.add(restoreCopy);
        selectedContext.add(actions, BorderLayout.EAST);
        backup.setName("workspace-backup");
        restoreCopy.setName("workspace-restore-copy");
        backup.addActionListener(event -> showBackup(false));
        restoreCopy.addActionListener(event -> showBackup(true));
        header.add(selectedContext);
        header.add(status, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(tabs);
        JPanel commands = new JPanel(new GridLayout(2, 1, 8, 8));
        commands.add(companyCreation);
        commands.add(yearCreation);
        add(commands, BorderLayout.SOUTH);
        companies.addActionListener(
                event -> {
                    years.removeAllItems();
                    years.addItem(new YearChoice(null));
                    var choice = (CompanyChoice) companies.getSelectedItem();
                    if (choice != null && choice.value() != null) {
                        for (var year : choice.value().years()) years.addItem(new YearChoice(year));
                    }
                    years.setSelectedIndex(0);
                    var company = choice == null ? null : choice.value();
                    if (company != null && company.years().isEmpty()) {
                        yearCreation.replaceFirstYearCompany(company);
                    } else {
                        yearCreation.replaceSelection(
                                company != null
                                                && selected != null
                                                && selected.company().id() == company.id()
                                        ? selected
                                        : null);
                    }
                    controls();
                });
        tabs.addChangeListener(event -> controls());
        years.addActionListener(event -> controls());
        reload.addActionListener(event -> reload());
        apply.addActionListener(event -> select());
        window =
                new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        close();
                    }
                };
        frame.addWindowListener(window);
        // State-only polling: no JDBC or migration. The application owner is UI-framework
        // independent.
        health = new Timer(100, event -> checkHealth());
        health.start();
        reload();
    }

    /**
     * Immutable current lease for explicit host callbacks; requires EDT, never legacy selection.
     */
    public Optional<Selection> selection() {
        requireEdt();
        return closed ? Optional.empty() : Optional.ofNullable(selected);
    }

    /** Whether a catalogue load or context validation is pending; requires EDT. */
    public boolean isBusy() {
        requireEdt();
        return busy;
    }

    /** Exposes the shared uncertainty state without opening storage. */
    public boolean isBlocked() {
        return application.isBlocked();
    }

    /** Reloads choices without changing the current context or silently selecting a first entry. */
    public void reload() {
        reload(-1);
    }

    private void reload(int companyId) {
        requireEdt();
        if (!available()) {
            return;
        }
        busy = true;
        long request = ++revision;
        status.setText(text("loading"));
        controls();
        new SwingWorker<List<Company>, Void>() {
            protected List<Company> doInBackground() throws Exception {
                return application.companies();
            }

            protected void done() {
                if (closed || request != revision) {
                    return;
                }
                busy = false;
                try {
                    var choices = get();
                    companies.removeAllItems();
                    companies.addItem(new CompanyChoice(null));
                    for (var company : choices) companies.addItem(new CompanyChoice(company));
                    companies.setSelectedIndex(0);
                    for (int index = 1; index < companies.getItemCount(); index++) {
                        if (companies.getItemAt(index).value().id() == companyId) {
                            companies.setSelectedIndex(index);
                        }
                    }
                    status.setText(text("ready"));
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("loadfailed"));
                } catch (ExecutionException error) {
                    status.setText(text("loadfailed") + " " + error.getCause().getMessage());
                }
                checkHealth();
                controls();
            }
        }.execute();
    }

    private void select() {
        requireEdt();
        if (!available()) {
            return;
        }
        var company = (CompanyChoice) companies.getSelectedItem();
        var year = (YearChoice) years.getSelectedItem();
        if (company == null || company.value() == null || year == null || year.value() == null) {
            return;
        }
        int companyId = company.value().id();
        int yearId = year.value().id();
        busy = true;
        long request = ++revision;
        status.setText(text("selecting"));
        controls();
        new SwingWorker<Selection, Void>() {
            protected Selection doInBackground() throws Exception {
                return application.select(companyId, yearId);
            }

            protected void done() {
                if (closed || request != revision) {
                    return;
                }
                busy = false;
                try {
                    install(get());
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    status.setText(text("selectfailed"));
                } catch (ExecutionException error) {
                    status.setText(text("selectfailed") + " " + error.getCause().getMessage());
                } catch (RuntimeException error) {
                    // Backend selection succeeded but host installation failed: never keep half a
                    // host active.
                    failed = true;
                    retire();
                    application.close();
                    health.stop();
                    status.setText(text("hostfailed"));
                    org.slf4j.LoggerFactory.getLogger(NormalizedDocumentWorkspace.class)
                            .error("Cannot install normalized workspace selection", error);
                }
                checkHealth();
                controls();
            }
        }.execute();
    }

    private void showBackup(boolean restore) {
        if (available()) new NormalizedBackupDialog(frame, application, restore).setVisible(true);
    }

    private void createInvoice() {
        var lease = selected;
        if (!available() || lease == null || !lease.isActive()) return;
        var tab = tabs.getSelectedComponent();
        if (tab != customers && tab != suppliers) return;
        var dialog = new NormalizedInvoiceCreationDialog(frame, lease, tab == suppliers, () -> {
            if (selected == lease && lease.isActive() && !closed) {
                if (tab == customers) customers.refresh();
                else suppliers.refresh();
            }
        });
        dialog.setVisible(true);
    }

    private void deleteCompany() {
        var choice = (CompanyChoice) companies.getSelectedItem();
        if (!available() || choice == null || choice.value() == null || !choice.value().years().isEmpty()
                || selected != null && selected.company().id() == choice.value().id()) return;
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<NormalizedApplicationOwner.EmptyCompanyDeletionReview, Void>() {
            @Override protected NormalizedApplicationOwner.EmptyCompanyDeletionReview doInBackground() throws Exception {
                return application.previewEmptyCompanyDeletion(choice.value());
            }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                controls();
                try {
                    var review = get();
                    if (!available() || companies.getSelectedItem() != choice) return;
                    String summary = text("companydeleteconfirm") + "\n" + review.companyId() + " / "
                            + literal(review.name()) + "\n" + text("companydeleteidentity") + " "
                            + literal(review.corporateId()) + " / " + literal(review.vatNumber());
                    if (javax.swing.JOptionPane.showConfirmDialog(NormalizedDocumentWorkspace.this, summary,
                                    text("companydelete"), javax.swing.JOptionPane.OK_CANCEL_OPTION,
                                    javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.OK_OPTION
                            || !available() || request != revision || companies.getSelectedItem() != choice) return;
                    commitCompanyDeletion(review);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt(); status.setText(text("companydeletefailed"));
                } catch (ExecutionException failed) {
                    status.setText(text("companydeletefailed") + " " + failed.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void commitCompanyDeletion(NormalizedApplicationOwner.EmptyCompanyDeletionReview review) {
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception { application.deleteEmptyCompany(review); return null; }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                boolean saved = false;
                try { get(); saved = true; }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); status.setText(text("companydeletefailed")); }
                catch (ExecutionException failure) { status.setText(text("companydeletefailed") + " " + failure.getCause().getMessage()); }
                checkHealth();
                controls();
                if (saved && !closed && !blocked) reload();
            }
        }.execute();
    }

    private void deleteYear() {
        var lease = selected;
        if (!available() || lease == null || !lease.isActive()) return;
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<Selection.EmptyYearDeletionReview, Void>() {
            @Override protected Selection.EmptyYearDeletionReview doInBackground() throws Exception {
                return lease.previewEmptyYearDeletion();
            }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                controls();
                try {
                    var review = get();
                    if (!available() || selected != lease || !lease.isActive()) return;
                    String summary = text("yeardeleteconfirm") + "\n" + lease.company().id() + " / " + lease.year().id()
                            + "\n" + lease.year().from() + " – " + lease.year().to() + "\n"
                            + literal(review.planName()) + " / " + review.accountCount();
                    if (javax.swing.JOptionPane.showConfirmDialog(NormalizedDocumentWorkspace.this, summary,
                            text("yeardelete"), javax.swing.JOptionPane.OK_CANCEL_OPTION,
                            javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.OK_OPTION
                            || !available() || selected != lease || !lease.isActive()) return;
                    commitYearDeletion(lease, review);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    status.setText(text("yeardeletefailed"));
                } catch (ExecutionException failed) {
                    status.setText(text("yeardeletefailed") + " " + failed.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void commitYearDeletion(Selection lease, Selection.EmptyYearDeletionReview review) {
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception { lease.deleteEmptyYear(review); return null; }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                boolean saved = false;
                try { get(); saved = true; }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); status.setText(text("yeardeletefailed")); }
                catch (ExecutionException failed) { status.setText(text("yeardeletefailed") + " " + failed.getCause().getMessage()); }
                if (selected == lease && !lease.isActive()) { selected = null; context.setText(text("unselected")); }
                checkHealth();
                controls();
                if (saved && !closed && !blocked) reload(lease.company().id());
            }
        }.execute();
    }

    private void editYearDates() {
        var lease = selected;
        if (!available() || lease == null || !lease.isActive()) return;
        var first = new javax.swing.JTextField(String.valueOf(lease.year().from()));
        var last = new javax.swing.JTextField(String.valueOf(lease.year().to()));
        first.setName("year-dates-from");
        last.setName("year-dates-to");
        var form = new JPanel(new GridLayout(2, 2));
        form.add(new JLabel(text("yearfrom")));
        form.add(first);
        form.add(new JLabel(text("yearto")));
        form.add(last);
        if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("yearwarning"), form},
                text("yeardates"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                || !available() || selected != lease || !lease.isActive()) return;
        final java.time.LocalDate from;
        final java.time.LocalDate to;
        try {
            from = java.time.LocalDate.parse(first.getText().strip());
            to = java.time.LocalDate.parse(last.getText().strip());
        } catch (java.time.DateTimeException invalid) {
            status.setText(text("yearinvalid"));
            return;
        }
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<Selection.YearDateReview, Void>() {
            @Override protected Selection.YearDateReview doInBackground() throws Exception {
                return lease.previewYearDateExpansion(from, to);
            }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                controls();
                try {
                    var review = get();
                    if (!available() || selected != lease || !lease.isActive()) return;
                    String summary = text("yearconfirm") + "\n" + lease.company().id() + " / " + lease.year().id()
                            + "\n" + lease.year().from() + " – " + lease.year().to()
                            + "\n" + review.from() + " – " + review.to();
                    if (javax.swing.JOptionPane.showConfirmDialog(NormalizedDocumentWorkspace.this, summary,
                            text("yeardates"), javax.swing.JOptionPane.OK_CANCEL_OPTION,
                            javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.OK_OPTION
                            || !available() || selected != lease || !lease.isActive()) return;
                    commitYearDates(lease, review);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    status.setText(text("yearfailed"));
                } catch (ExecutionException failed) {
                    status.setText(text("yearfailed") + " " + failed.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void commitYearDates(Selection lease, Selection.YearDateReview review) {
        busy = true;
        long request = ++revision;
        controls();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                lease.expandYearDates(review);
                return null;
            }
            @Override protected void done() {
                if (closed || request != revision) return;
                busy = false;
                boolean saved = false;
                try {
                    get();
                    saved = true;
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    status.setText(text("yearfailed"));
                } catch (ExecutionException failed) {
                    status.setText(text("yearfailed") + " " + failed.getCause().getMessage());
                }
                if (selected == lease && !lease.isActive()) {
                    selected = null;
                    context.setText(text("unselected"));
                }
                checkHealth();
                controls();
                if (saved && !closed && !blocked) reload(lease.company().id());
            }
        }.execute();
    }

    private void companyContact() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        busy = true;
        controls();
        new SwingWorker<Selection.CompanyContactReview, Void>() {
            @Override protected Selection.CompanyContactReview doInBackground() throws Exception {
                return lease.companyContact();
            }

            @Override protected void done() {
                if (closed || selected != lease) return;
                busy = false;
                controls();
                try {
                    var reviewed = get();
                    if (!available() || !lease.isActive()) return;
                    var current = reviewed.contact();
                    var address = current.postalAddress();
                    var delivery = current.deliveryAddress();
                    String[] keys = {"contactperson", "contactphone", "contactemail", "contactwebsite",
                        "postalname", "postalline1", "postalline2", "postalcode", "postalcity", "postalcountry",
                        "deliveryname", "deliveryline1", "deliveryline2", "deliverycode", "deliverycity", "deliverycountry",
                        "contactphone2", "contactfax"};
                    String[] values = {current.person(), current.phone(), current.email(), current.website(),
                        address == null ? null : address.name(), address == null ? null : address.line1(),
                        address == null ? null : address.line2(), address == null ? null : address.postalCode(),
                        address == null ? null : address.city(), address == null ? null : address.country(),
                        delivery == null ? null : delivery.name(), delivery == null ? null : delivery.line1(),
                        delivery == null ? null : delivery.line2(), delivery == null ? null : delivery.postalCode(),
                        delivery == null ? null : delivery.city(), delivery == null ? null : delivery.country(),
                        current.phone2(), current.fax()};
                    var fields = new JPanel(new GridLayout(keys.length, 2));
                    var inputs = new javax.swing.JTextField[keys.length];
                    for (int i = 0; i < inputs.length; i++) {
                        var label = new JLabel(text(keys[i]));
                        inputs[i] = new javax.swing.JTextField(values[i], 25);
                        label.setLabelFor(inputs[i]);
                        fields.add(label);
                        fields.add(inputs[i]);
                    }
                    if (javax.swing.JOptionPane.showConfirmDialog(NormalizedDocumentWorkspace.this, fields,
                            text("contactedit"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                            || selected != lease || !available()) return;
                    boolean addressChanged = java.util.stream.IntStream.range(4, 10)
                            .anyMatch(i -> !java.util.Objects.toString(values[i], "").equals(inputs[i].getText()));
                    var postal = addressChanged ? new Selection.CompanyPostalAddress(inputs[4].getText(),
                            inputs[5].getText(), inputs[6].getText(), inputs[7].getText(), inputs[8].getText(),
                            inputs[9].getText()) : address;
                    boolean deliveryChanged = java.util.stream.IntStream.range(10, 16)
                            .anyMatch(i -> !Objects.toString(values[i], "").equals(inputs[i].getText()));
                    var nextDelivery = deliveryChanged ? new Selection.CompanyPostalAddress(inputs[10].getText(),
                            inputs[11].getText(), inputs[12].getText(), inputs[13].getText(), inputs[14].getText(),
                            inputs[15].getText()) : delivery;
                    var proposal = new Selection.CompanyContact(inputs[0].getText(), inputs[1].getText(),
                            inputs[2].getText(), inputs[3].getText(), postal, nextDelivery,
                            Objects.toString(values[16], "").equals(inputs[16].getText()) ? values[16] : inputs[16].getText(),
                            Objects.toString(values[17], "").equals(inputs[17].getText()) ? values[17] : inputs[17].getText());
                    saveCompanyContact(lease, reviewed, proposal);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(text("contactfailed") + " " + failed.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void saveCompanyContact(Selection lease, Selection.CompanyContactReview expected,
            Selection.CompanyContact input) {
        busy = true;
        controls();
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                lease.saveCompanyContact(expected, input);
                return null;
            }

            @Override protected void done() {
                if (closed || selected != lease) return;
                busy = false;
                try {
                    get();
                    status.setText(text("contactsaved"));
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    status.setText(text("contactfailed") + " " + failed.getCause().getMessage());
                }
                controls();
            }
        }.execute();
    }

    private void editDefaultAccount() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        var roles = se.swedsoft.bookkeeping.data.common.SSDefaultAccount.values();
        var labels = java.util.Arrays.stream(roles).map(role -> SSBundle.getBundle().getString(
                "companyframe.defaultaccount." + role.name().toLowerCase(java.util.Locale.ROOT))).toArray(String[]::new);
        var picker = new JComboBox<>(labels);
        if (javax.swing.JOptionPane.showConfirmDialog(this, picker, text("defaultaccounts"),
                javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                || !available() || selected != lease) return;
        int index = picker.getSelectedIndex();
        settingsTask(lease, "inputvatfailed", () -> lease.companyDefaultAccount(roles[index]), review -> {
            var choices = review.accounts().stream().map(a -> a.number()).toArray(Integer[]::new);
            if (choices.length == 0) {
                status.setText(text("defaultaccountsnone"));
                return;
            }
            var accounts = new JComboBox<>(choices);
            accounts.setSelectedIndex(-1);
            if (javax.swing.JOptionPane.showConfirmDialog(this,
                    new Object[] {text("inputvatcurrent") + " " + review.current(), text("inputvatnew"), accounts},
                    labels[index], javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !(accounts.getSelectedItem() instanceof Integer number) || !available() || selected != lease) return;
            settingsTask(lease, "inputvatfailed", () -> { lease.saveReviewedDefaultAccount(review, number); return number; },
                    saved -> status.setText(text("inputvatsaved") + " " + saved));
        });
    }

    private void editDocumentSequence() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        var choices = DocumentSequence.values();
        var labels = java.util.Arrays.stream(choices).map(value -> text("sequence." + value.key())).toArray(String[]::new);
        var picker = new JComboBox<>(labels);
        if (javax.swing.JOptionPane.showConfirmDialog(this, picker, text("documentsequences"),
                javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                || !available() || selected != lease) return;
        var sequence = choices[picker.getSelectedIndex()];
        settingsTask(lease, "sequencefailed", () -> lease.documentSequence(sequence), review -> {
            var value = javax.swing.JOptionPane.showInputDialog(this,
                    text("sequencefloor") + " " + review.floor());
            if (value == null || !available() || selected != lease) return;
            settingsTask(lease, "sequencefailed", () -> {
                lease.raiseDocumentSequence(review, Integer.parseInt(value.strip()));
                return true;
            }, saved -> status.setText(text("sequencesaved")));
        });
    }

    private void editPaymentAccounts() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "inputvatfailed", lease::paymentAccountDefaults, review -> {
            var choices = review.accounts().stream().map(a -> a.number()).toArray(Integer[]::new);
            var incoming = new JComboBox<>(choices);
            var outgoing = new JComboBox<>(choices);
            incoming.setSelectedIndex(-1);
            outgoing.setSelectedIndex(-1);
            if (javax.swing.JOptionPane.showConfirmDialog(this,
                    new Object[] {text("paymentaccountshelp"),
                            text("paymentaccountin") + " " + review.incoming(), incoming,
                            text("paymentaccountout") + " " + review.outgoing(), outgoing},
                    text("paymentaccounts"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !available() || selected != lease) return;
            var in = (Integer) incoming.getSelectedItem();
            var out = (Integer) outgoing.getSelectedItem();
            if (in == null && out == null) return;
            settingsTask(lease, "inputvatfailed", () -> { lease.savePaymentAccountDefaults(review, in, out); return true; },
                    saved -> status.setText(text("paymentaccountssaved")));
        });
    }

    private void editInputVatDefault() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "inputvatfailed", lease::inputVatDefault, review -> {
            var choices = review.accounts().stream().map(a -> a.number()).toArray(Integer[]::new);
            if (choices.length == 0) {
                status.setText(text("inputvatnone"));
                return;
            }
            var picker = new JComboBox<>(choices);
            picker.setSelectedIndex(-1);
            if (javax.swing.JOptionPane.showConfirmDialog(this,
                    new Object[] {text("inputvatcurrent") + " " + review.current(), text("inputvatnew"), picker},
                    text("inputvatdefault"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !(picker.getSelectedItem() instanceof Integer number) || !available() || selected != lease) return;
            settingsTask(lease, "inputvatfailed", () -> { lease.saveInputVatDefault(review, number); return number; },
                    saved -> status.setText(text("inputvatsaved") + " " + saved));
        });
    }

    private void editCompanyIdentity() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "companyidentityfailed", lease::companyIdentity, review -> {
            var old = review.identity();
            var values = new String[] { old.name(), old.corporateId(), old.vatNumber() };
            var keys = new String[] { "name", "registrationnumber", "vatregistrationnumber" };
            var fields = new JPanel(new GridLayout(keys.length, 2));
            var inputs = new javax.swing.JTextField[keys.length];
            for (int i = 0; i < keys.length; i++) {
                var label = new JLabel(SSBundle.getBundle().getString("companypanel.basic." + keys[i]));
                inputs[i] = new javax.swing.JTextField(values[i], 24);
                inputs[i].setEditable(review.editable());
                label.setLabelFor(inputs[i]);
                fields.add(label);
                fields.add(inputs[i]);
            }
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("companyidentityhelp"), fields},
                    companyIdentity.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available() || !review.editable()) return;
            for (int i = 0; i < values.length; i++) {
                if (!Objects.toString(values[i], "").equals(inputs[i].getText())) values[i] = inputs[i].getText();
            }
            var next = new Selection.CompanyIdentity(values[0], values[1], values[2]);
            if (next.equals(old)) return;
            settingsTask(lease, "companyidentityfailed", () -> {
                lease.saveCompanyIdentity(review, next);
                return true;
            }, saved -> {
                if (!lease.isActive()) {
                    selected = null;
                    context.setText(text("unselected"));
                    reload(lease.company().id());
                }
            }, true);
        });
    }

    private void editCompanyLogo() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "companylogofailed", lease::companyLogo, review -> {
            var field = new javax.swing.JTextField(review.path(), 36);
            var browse = new JButton(text("companylogobrowse"));
            browse.addActionListener(event -> {
                var chooser = new javax.swing.JFileChooser();
                if (chooser.showOpenDialog(this) == javax.swing.JFileChooser.APPROVE_OPTION) {
                    field.setText(chooser.getSelectedFile().getAbsolutePath());
                }
            });
            var panel = new JPanel(new BorderLayout(8, 0));
            panel.add(field);
            panel.add(browse, BorderLayout.EAST);
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("companylogohelp"), panel},
                    companyLogo.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !available() || selected != lease) return;
            var path = field.getText();
            settingsTask(lease, "companylogofailed", () -> { lease.saveCompanyLogo(review, path); return true; },
                    saved -> status.setText(text("companylogosaved")));
        });
    }

    private void editCompanyDeclaration() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "declarationfailed", lease::companyDeclaration, review -> {
            var old = review.preferences();
            var form = new JComboBox<CompanyIdentityChoices.Choice>();
            var type = new JComboBox<CompanyIdentityChoices.Choice>();
            CompanyIdentityChoices.load(form, true, old.legalForm());
            CompanyIdentityChoices.load(type, false, old.manualType());
            var bundle = SSBundle.getBundle();
            var formLabel = new JLabel(bundle.getString("companypanel.identity.form"));
            var typeLabel = new JLabel(bundle.getString("companypanel.identity.declaration"));
            formLabel.setLabelFor(form);
            typeLabel.setLabelFor(type);
            var recommended = new javax.swing.JCheckBox(bundle.getString("companypanel.identity.use_recommended"), old.recommended());
            type.setEnabled(!recommended.isSelected());
            recommended.addActionListener(event -> type.setEnabled(!recommended.isSelected()));
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("declarationhelp"),
                    formLabel, form, typeLabel, type, recommended}, declaration.getText(),
                    javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            var next = new Selection.DeclarationPreferences(
                    CompanyIdentityChoices.selectedId(form),
                    CompanyIdentityChoices.selectedId(type), recommended.isSelected());
            if (next.equals(old)) return;
            settingsTask(lease, "declarationfailed", () -> {
                lease.saveCompanyDeclaration(review, next);
                return next;
            }, saved -> status.setText(text("declarationsaved")));
        });
    }

    private void editCompanyRegistration() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "registrationfailed", lease::companyRegistration, review -> {
            var current = review.registration();
            var bundle = SSBundle.getBundle();
            var residence = new javax.swing.JTextField(current.residence(), 26);
            var label = new JLabel(bundle.getString("companypanel.basic.residence"));
            label.setLabelFor(residence);
            var registered = new javax.swing.JCheckBox(bundle.getString("companypanel.basic.taxregistered"),
                    current.taxRegistered());
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {label, residence, registered},
                    registration.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            String value = Objects.toString(current.residence(), "").equals(residence.getText())
                    ? current.residence() : residence.getText();
            var next = new Selection.CompanyRegistration(value, registered.isSelected());
            if (next.equals(current)) return;
            settingsTask(lease, "registrationfailed", () -> {
                lease.saveCompanyRegistration(review, next);
                return next;
            }, saved -> status.setText(text("registrationsaved")));
        });
    }

    private void editBaseCurrency() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "basecurrencyfailed", lease::companyBaseCurrency, review -> {
            if (!review.editable()) {
                status.setText(text("basecurrencylocked"));
                return;
            }
            var picker = new JComboBox<>(review.choices().toArray(String[]::new));
            picker.setSelectedItem(review.current());
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("basecurrencyhelp"), picker},
                    baseCurrency.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !available() || selected != lease || !(picker.getSelectedItem() instanceof String code)
                    || Objects.equals(code, review.current())) return;
            settingsTask(lease, "basecurrencyfailed", () -> { lease.saveCompanyBaseCurrency(review, code); return code; },
                    saved -> status.setText(text("basecurrencysaved") + " " + saved));
        });
    }

    private void editCompanyRounding() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "roundingfailed", lease::companyRounding, review -> {
            if (!review.editable()) {
                status.setText(text("roundinglocked"));
                return;
            }
            var disable = new javax.swing.JCheckBox(text("roundingoff"), review.roundingOff());
            if (javax.swing.JOptionPane.showConfirmDialog(this, disable, rounding.getText(),
                    javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available() || disable.isSelected() == review.roundingOff()) return;
            boolean proposed = disable.isSelected();
            settingsTask(lease, "roundingfailed", () -> {
                lease.saveCompanyRounding(review, proposed);
                return proposed;
            }, saved -> status.setText(text("roundingsaved")));
        });
    }

    private void editCompanyMeasurementUnits() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "measurementunitsfailed", lease::companyMeasurementUnits, review -> {
            var old = review.units();
            var weight = new javax.swing.JTextField(old.weight(), 24);
            var volume = new javax.swing.JTextField(old.volume(), 24);
            weight.setEditable(old.weightEditable());
            volume.setEditable(old.volumeEditable());
            var bundle = SSBundle.getBundle();
            var weightLabel = new JLabel(bundle.getString("companyframe.weightunit"));
            var volumeLabel = new JLabel(bundle.getString("companyframe.volumeunit"));
            weightLabel.setLabelFor(weight);
            volumeLabel.setLabelFor(volume);
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("measurementunitshelp"),
                    weightLabel, weight, volumeLabel, volume}, measurementUnits.getText(),
                    javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            String nextWeight = Objects.toString(old.weight(), "").equals(weight.getText()) ? old.weight() : weight.getText();
            String nextVolume = Objects.toString(old.volume(), "").equals(volume.getText()) ? old.volume() : volume.getText();
            if (Objects.equals(old.weight(), nextWeight) && Objects.equals(old.volume(), nextVolume)) return;
            settingsTask(lease, "measurementunitsfailed", () -> {
                lease.saveCompanyMeasurementUnits(review, nextWeight, nextVolume);
                return true;
            }, saved -> status.setText(text("measurementunitssaved")));
        });
    }

    private void editOutgoingMail() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "outgoingmailfailed", lease::outgoingMail, review -> {
            if (review.authenticated()) {
                status.setText(text("outgoingmailauth"));
                return;
            }
            var current = review.settings();
            var host = new javax.swing.JTextField(current.host(), 26);
            var port = new javax.swing.JTextField(Objects.toString(current.port(), ""), 8);
            var bcc = new javax.swing.JTextField(current.bcc(), 26);
            var security = new JComboBox<>(new String[] {"STARTTLS", "SSL_TLS"});
            security.setSelectedItem(current.security());
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("outgoingmailhelp"),
                    text("outgoingmailhost"), host, "Port", port, "TLS", security, "Bcc", bcc},
                    outgoingMail.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !available() || selected != lease) return;
            String hostValue = host.getText(), portValue = port.getText(), bccValue = bcc.getText();
            String mode = (String) security.getSelectedItem();
            settingsTask(lease, "outgoingmailfailed", () -> {
                lease.saveOutgoingMail(review, new Selection.OutgoingMail(hostValue,
                        Integer.valueOf(portValue.strip()), mode, bccValue));
                return true;
            }, saved -> status.setText(text("outgoingmailsaved")));
        });
    }

    private void editCompanyPaymentDetails() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "paymentdetailsfailed", lease::companyPaymentDetails, review -> {
            var current = review.details();
            String[] keys = {"bank", "bankaccount", "plusaccount", "iban", "swiftcode"};
            String[] values = {current.bank(), current.bankgiro(), current.plusgiro(), current.iban(), current.bic()};
            var fields = new JPanel(new GridLayout(keys.length, 2));
            var inputs = new javax.swing.JTextField[keys.length];
            for (int i = 0; i < keys.length; i++) {
                var label = new JLabel(SSBundle.getBundle().getString("companypanel.bank." + keys[i]));
                inputs[i] = new javax.swing.JTextField(values[i], 26);
                label.setLabelFor(inputs[i]);
                fields.add(label);
                fields.add(inputs[i]);
            }
            if (javax.swing.JOptionPane.showConfirmDialog(this, fields, paymentDetails.getText(),
                    javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            for (int i = 0; i < values.length; i++) {
                if (!Objects.toString(values[i], "").equals(inputs[i].getText())) values[i] = inputs[i].getText();
            }
            var next = new Selection.CompanyPaymentDetails(values[0], values[1], values[2], values[3], values[4]);
            if (next.equals(current)) return;
            settingsTask(lease, "paymentdetailsfailed", () -> {
                lease.saveCompanyPaymentDetails(review, next);
                return next;
            }, saved -> status.setText(text("paymentdetailssaved")));
        });
    }

    private void editStandardText() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "standardtextfailed", lease::standardTexts, review -> {
            var kinds = se.swedsoft.bookkeeping.data.SSStandardText.values();
            var labels = java.util.Arrays.stream(kinds).map(kind -> SSBundle.getBundle()
                    .getString("companypanel.standardtext." + (kind.ordinal() + 1))).toArray(String[]::new);
            var picker = new JComboBox<>(labels);
            var editor = new JTextArea(8, 40);
            editor.setLineWrap(true);
            editor.setWrapStyleWord(true);
            Runnable load = () -> editor.setText(review.texts().get(kinds[picker.getSelectedIndex()]));
            picker.addActionListener(event -> load.run());
            load.run();
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {picker, new javax.swing.JScrollPane(editor)},
                    standardText.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            var kind = kinds[picker.getSelectedIndex()];
            var value = editor.getText();
            if (Objects.toString(review.texts().get(kind), "").equals(value)) return;
            settingsTask(lease, "standardtextfailed", () -> { lease.saveStandardText(review, kind, value); return kind; },
                    saved -> status.setText(text("standardtextsaved")));
        });
    }

    private void editCompanyDeliveryDefaults() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "deliverydefaultsfailed", lease::companyDeliveryDefaults, review -> {
            var old = review.defaults();
            var terms = deliveryChoice(review.terms(), old.term());
            var methods = deliveryChoice(review.methods(), old.method());
            var paymentTerms = deliveryChoice(review.paymentTerms(), old.paymentTerm());
            var units = deliveryChoice(review.units(), old.unit());
            var estimate = new javax.swing.JTextField(old.estimate(), 24);
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("deliverydefaultshelp"),
                    text("deliverydefaultsterm"), terms, text("deliverydefaultsmethod"), methods,
                    text("deliverydefaultsestimate"), estimate, text("deliverydefaultspaymentterm"), paymentTerms,
                    text("deliverydefaultsunit"), units}, deliveryDefaults.getText(),
                    javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            var next = new Selection.CompanyDeliveryDefaults(
                    lookupChoice(terms, review.terms()), lookupChoice(methods, review.methods()),
                    Objects.toString(old.estimate(), "").equals(estimate.getText()) ? old.estimate() : estimate.getText(),
                    lookupChoice(paymentTerms, review.paymentTerms()), lookupChoice(units, review.units()));
            if (next.equals(old)) return;
            settingsTask(lease, "deliverydefaultsfailed", () -> {
                lease.saveCompanyDeliveryDefaults(review, next);
                return next;
            }, saved -> status.setText(text("deliverydefaultssaved")));
        });
    }

    private static String lookupChoice(JComboBox<String> combo, List<String> values) {
        return combo.getSelectedIndex() <= 0 ? null : values.get(combo.getSelectedIndex() - 1);
    }

    private static JComboBox<String> deliveryChoice(List<String> values, String current) {
        var combo = new JComboBox<String>();
        combo.addItem(text("deliverydefaultsnone"));
        values.forEach(combo::addItem);
        combo.setSelectedIndex(current == null ? 0 : values.indexOf(current) + 1);
        return combo;
    }

    private void editCompanyPaymentDefaults() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "paymentdefaultsfailed", lease::companyPaymentDefaults, review -> {
            var old = review.defaults();
            var interest = new javax.swing.JTextField(GuiNumbers.display(old.interest()), 24);
            var fee = new javax.swing.JTextField(GuiNumbers.display(old.reminderFee()), 24);
            interest.setName("company-delay-interest");
            fee.setName("company-reminder-fee");
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("paymentdefaultshelp"),
                    text("paymentdefaultsinterest"), interest, text("paymentdefaultsfee"), fee},
                    paymentDefaults.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            Selection.CompanyPaymentDefaults next;
            try {
                next = new Selection.CompanyPaymentDefaults(readPaymentDefault(interest.getText(), old.interest(), 30),
                        readPaymentDefault(fee.getText(), old.reminderFee(), 2));
            } catch (NumberFormatException e) {
                status.setText(text("paymentdefaultsfailed"));
                return;
            }
            if (next.equals(old)) return;
            settingsTask(lease, "paymentdefaultsfailed", () -> {
                lease.saveCompanyPaymentDefaults(review, next);
                return next;
            }, saved -> status.setText(text("paymentdefaultssaved")));
        });
    }

    private static java.math.BigDecimal readPaymentDefault(String input, java.math.BigDecimal old, int decimals) {
        if (input.equals(GuiNumbers.display(old))) return old;
        return input.isBlank() ? null : GuiNumbers.parse(input, decimals);
    }

    private void editCompanyVatRates() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "vatratesfailed", lease::companyVatRates, review -> {
            var stored = review.rates();
            var values = new java.math.BigDecimal[] {stored.first(), stored.second(), stored.third()};
            var fields = new JPanel(new GridLayout(values.length, 2));
            var inputs = new javax.swing.JTextField[values.length];
            for (int i = 0; i < values.length; i++) {
                var label = new JLabel(SSBundle.getBundle().getString("companyframe.taxrate" + (i + 1)) + " (%)");
                inputs[i] = new javax.swing.JTextField(GuiNumbers.display(values[i]), 24);
                inputs[i].setName("company-vat-rate-" + (i + 1));
                label.setLabelFor(inputs[i]);
                fields.add(label);
                fields.add(inputs[i]);
            }
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {text("vatrateshelp"), fields},
                    vatRates.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available()) return;
            try {
                for (int i = 0; i < values.length; i++) {
                    if (!GuiNumbers.display(values[i]).equals(inputs[i].getText())) {
                        values[i] = GuiNumbers.parse(inputs[i].getText(), 30);
                    }
                }
            } catch (NumberFormatException e) {
                status.setText(text("vatratesfailed"));
                return;
            }
            var next = new Selection.CompanyVatRates(values[0], values[1], values[2]);
            if (next.equals(stored)) return;
            settingsTask(lease, "vatratesfailed", () -> {
                lease.saveCompanyVatRates(review, next);
                return next;
            }, saved -> status.setText(text("vatratessaved")));
        });
    }

    private void editVatPeriod() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "vatperiodfailed", lease::vatPeriod, review -> {
            var picker = new JComboBox<>(new Integer[] {1, 3, 12});
            picker.setSelectedIndex(-1);
            if (javax.swing.JOptionPane.showConfirmDialog(this,
                    new Object[] {text("vatperiodcurrent") + " " + java.util.Objects.toString(review.months(), "–"), picker},
                    text("vatperiod"), javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION
                    || !(picker.getSelectedItem() instanceof Integer months) || !available() || selected != lease) return;
            settingsTask(lease, "vatperiodfailed", () -> { lease.saveVatPeriod(review, months); return months; },
                    saved -> status.setText(text("vatperiodsaved") + " " + saved));
        });
    }

    private void lockReconciledYear() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "postinglockfailed", lease::reviewYearEnd, review -> {
            if (!review.differences().isEmpty()) {
                var differences = new JTextArea(10, 48);
                differences.setEditable(false);
                differences.setText(review.differences().stream()
                        .map(row -> row.account() + ": UB " + row.previousClosing().toPlainString()
                                + " / IB " + row.opening().toPlainString())
                        .collect(java.util.stream.Collectors.joining("\n")));
                javax.swing.JOptionPane.showMessageDialog(this, new Object[] {
                        text("yearenddifferences"), new javax.swing.JScrollPane(differences)},
                        yearEndLock.getText(), javax.swing.JOptionPane.WARNING_MESSAGE);
                return;
            }
            var actor = new javax.swing.JTextField(24);
            actor.setName("year-end-lock-actor");
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {
                    text("yearendreconciled"), text("postinglockwarning"),
                    lease.company().name() + " / " + lease.year().to(), text("postinglockactor"), actor},
                    yearEndLock.getText(), javax.swing.JOptionPane.OK_CANCEL_OPTION,
                    javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.OK_OPTION
                    || selected != lease || !available() || !lease.isActive()) return;
            String operator = actor.getText().strip();
            settingsTask(lease, "postinglockfailed", () -> {
                lease.lockReconciledYear(review, operator);
                return lease.year().to();
            }, saved -> status.setText(text("postinglocksaved") + " " + saved));
        });
    }

    private void advancePostingLock() {
        if (!available() || selected == null || !selected.isActive()) return;
        var lease = selected;
        settingsTask(lease, "postinglockfailed", lease::postingLockedThrough, current -> {
            var through = new javax.swing.JTextField(12);
            through.setName("posting-lock-through");
            var actor = new javax.swing.JTextField(24);
            actor.setName("posting-lock-actor");
            if (javax.swing.JOptionPane.showConfirmDialog(this, new Object[] {
                    text("postinglockwarning"),
                    lease.company().name() + " / " + lease.year().from() + " – " + lease.year().to(),
                    text("postinglockcurrent") + " " + Objects.toString(current, "–"),
                    text("postinglockthrough"), through, text("postinglockactor"), actor},
                    text("postinglock"), javax.swing.JOptionPane.OK_CANCEL_OPTION,
                    javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.OK_OPTION
                    || !available() || selected != lease || !lease.isActive()) return;
            final java.time.LocalDate date;
            try {
                date = java.time.LocalDate.parse(through.getText().strip());
            } catch (java.time.format.DateTimeParseException invalid) {
                status.setText(text("postinglockthrough"));
                return;
            }
            String operator = actor.getText().strip();
            settingsTask(lease, "postinglockfailed", () -> {
                lease.advancePostingLock(current, date, operator);
                return date;
            }, saved -> status.setText(text("postinglocksaved") + " " + saved));
        });
    }

    private <T> void settingsTask(Selection lease, String failureKey, java.util.concurrent.Callable<T> action,
            java.util.function.Consumer<T> success) {
        settingsTask(lease, failureKey, action, success, false);
    }

    private <T> void settingsTask(Selection lease, String failureKey, java.util.concurrent.Callable<T> action,
            java.util.function.Consumer<T> success, boolean allowRetired) {
        busy = true;
        controls();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                if (closed || selected != lease) return;
                busy = false;
                checkHealth();
                controls();
                try {
                    T result = get();
                    if (available() && (allowRetired || lease.isActive())) success.accept(result);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failed) {
                    if (!blocked) status.setText(text(failureKey) + " " + failed.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void invalidateVoucherRegister(Object lease) {
        if (!closed && selected != null && selected == lease && selected.isActive() && !selected.isBlocked()) {
            voucherRegister.replaceSelection(selected);
        }
    }

    private void refreshStockViews(Selection lease) {
        if (selected == lease && !closed && lease.isActive()) {
            stockOverview.replaceSelection(lease);
            stockHistory.replaceSelection(lease);
        }
    }

    private void install(Selection lease) {
        selected = lease;
        yearCreation.replaceSelection(lease);
        vouchers.replaceSelection(lease);
        voucherRegister.replaceSelection(lease);
        voucherReversal.replaceSelection(lease);
        reports.replaceSelection(lease);
        openingBalances.replaceSelection(lease);
        budget.replaceSelection(lease);
        accounts.replaceSelection(lease);
        planCatalogue.replaceSelection(lease);
        paymentJournals.replaceSelection(lease);
        accountingDefinitions.replaceSelection(lease);
        supplierContacts.replaceSelection(lease);
        customerContacts.replaceSelection(lease);
        periodicInvoices.replaceSelection(lease);
        productDescriptions.replaceSelection(lease);
        customerOrders.replaceSelection(lease);
        tenders.replaceSelection(lease);
        registerSpreadsheet.replaceSelection(lease);
        purchasing.replaceSelection(lease);
        stockOverview.replaceSelection(lease);
        catalogue.replaceSelection(lease);
        stockHistory.replaceSelection(lease);
        dispatch.replaceSelection(lease);
        inventoryCount.replaceSelection(lease);
        if (customers == null) {
            customers = new CustomerDocumentView(frame, lease.customers());
            suppliers = new SupplierDocumentView(frame, lease.suppliers());
            customers.addPropertyChangeListener("voucherPosted", event -> {
                var current = selected;
                if (current != null && current.customers() == event.getNewValue()) {
                    invalidateVoucherRegister(current);
                }
            });
            suppliers.addPropertyChangeListener("voucherPosted", event -> {
                var current = selected;
                if (current != null && current.suppliers() == event.getNewValue()) {
                    invalidateVoucherRegister(current);
                }
            });
            tabs.addTab(text("customers"), customers);
            tabs.addTab(text("suppliers"), suppliers);
            tabs.addTab(SSBundle.getBundle().getString("normalized.vouchercreate.tab"), vouchers);
            tabs.addTab(
                    SSBundle.getBundle().getString("normalized.voucherregister.tab"),
                    voucherRegister);
            tabs.addTab(
                    SSBundle.getBundle().getString("normalized.voucherreversal.tab"),
                    voucherReversal);
            tabs.addTab(SSBundle.getBundle().getString("normalized.financialreports.tab"), reports);
            tabs.addTab(SSBundle.getBundle().getString("normalized.openingbalances.tab"), openingBalances);
            tabs.addTab(NormalizedBudgetPanel.text("tab"), budget);
            tabs.addTab(NormalizedAccountMaintenancePanel.text("tab"), accounts);
            tabs.addTab(NormalizedPlanCataloguePanel.text("tab"), planCatalogue);
            tabs.addTab(SSBundle.getBundle().getString("normalized.paymentjournal.tab"), paymentJournals);
            tabs.addTab(NormalizedAccountingDefinitionsPanel.text("tab"), accountingDefinitions);
            tabs.addTab(NormalizedSupplierContactsPanel.text("tab"), supplierContacts);
            tabs.addTab(NormalizedCustomerContactsPanel.text("tab"), customerContacts);
            tabs.addTab(SSBundle.getBundle().getString("normalized.periodic.tab"), periodicInvoices);
            tabs.addTab(NormalizedProductDescriptionPanel.text("tab"), productDescriptions);
            tabs.addTab(NormalizedCustomerOrdersPanel.text("tab"), customerOrders);
            tabs.addTab(NormalizedTendersPanel.text("tab"), tenders);
            tabs.addTab(NormalizedRegisterSpreadsheetPanel.text("tab"), registerSpreadsheet);
            tabs.addTab(NormalizedPurchaseReceiptPanel.text("tab"), purchasing);
            tabs.addTab(NormalizedStockOverviewPanel.text("tab"), stockOverview);
            tabs.addTab(NormalizedCataloguePanel.text("tab"), catalogue);
            tabs.addTab(NormalizedStockHistoryPanel.text("tab"), stockHistory);
            tabs.addTab(NormalizedOutboundDeliveryPanel.text("tab"), dispatch);
            tabs.addTab(NormalizedInventoryCountPanel.text("tab"), inventoryCount);
        } else {
            customers.replaceSelection(lease.customers());
            suppliers.replaceSelection(lease.suppliers());
        }
        // Each view installs its existing owner-scoped menu binding and current-context callbacks.
        context.setText(
                MessageFormat.format(
                        text("selected"),
                        Integer.toString(lease.company().id()),
                        literal(lease.company().name()),
                        Integer.toString(lease.year().id()),
                        String.valueOf(lease.year().from()),
                        String.valueOf(lease.year().to())));
        status.setText(text("selectedready"));
    }

    private boolean available() {
        checkHealth();
        return !closed
                && !blocked
                && !failed
                && !busy
                && !yearCreation.isBusy()
                && !companyCreation.isBusy()
                && !vouchers.isBusy()
                && !voucherRegister.isBusy()
                && !voucherReversal.isBusy()
                && !reports.isBusy()
                && !openingBalances.isBusy()
                && !budget.isBusy()
                && !accounts.isBusy()
                && !planCatalogue.isBusy()
                && !paymentJournals.isBusy()
                && !accountingDefinitions.isBusy()
                && !customerContacts.isBusy()
                && !supplierContacts.isBusy()
                && !periodicInvoices.isBusy()
                && !productDescriptions.isBusy()
                && !customerOrders.isBusy()
                && !tenders.isBusy()
                && !registerSpreadsheet.isBusy()
                && !stockOverview.isBusy()
                && !catalogue.isBusy()
                && !stockHistory.isBusy()
                && !dispatch.isBusy()
                && !inventoryCount.isBusy()
                && !purchasing.isBusy();
    }

    private void checkHealth() {
        if (!closed && application.isBlocked()) {
            if (!blocked) {
                blocked = true;
                retire();
                health.stop();
            }
            // A late load/selection failure must never replace the stronger uncertainty warning.
            status.setText(text("uncertain"));
            controls();
        }
    }

    private void retire() {
        companyCreation.close();
        yearCreation.close();
        vouchers.close();
        voucherRegister.close();
        voucherReversal.close();
        reports.close();
        openingBalances.close();
        budget.replaceSelection(null);
        accounts.replaceSelection(null);
        planCatalogue.replaceSelection(null);
        paymentJournals.close();
        accountingDefinitions.replaceSelection(null);
        supplierContacts.close();
        customerContacts.replaceSelection(null);
        periodicInvoices.close();
        productDescriptions.replaceSelection(null);
        customerOrders.replaceSelection(null);
        tenders.replaceSelection(null);
        registerSpreadsheet.replaceSelection(null);
        purchasing.replaceSelection(null);
        stockOverview.replaceSelection(null);
        catalogue.replaceSelection(null);
        stockHistory.replaceSelection(null);
        dispatch.replaceSelection(null);
        inventoryCount.replaceSelection(null);
        if (customers != null) {
            customers.close();
        }
        if (suppliers != null) {
            suppliers.close();
        }
    }

    private void controls() {
        boolean active =
                !closed
                        && !blocked
                        && !failed
                        && !busy
                        && !yearCreation.isBusy()
                        && !companyCreation.isBusy()
                        && !vouchers.isBusy()
                        && !voucherRegister.isBusy()
                        && !voucherReversal.isBusy()
                        && !reports.isBusy()
                        && !openingBalances.isBusy()
                        && !budget.isBusy()
                        && !accounts.isBusy()
                        && !planCatalogue.isBusy()
                        && !paymentJournals.isBusy()
                        && !accountingDefinitions.isBusy()
                        && !customerContacts.isBusy()
                        && !supplierContacts.isBusy()
                        && !periodicInvoices.isBusy()
                        && !productDescriptions.isBusy()
                        && !customerOrders.isBusy()
                        && !tenders.isBusy()
                        && !registerSpreadsheet.isBusy()
                        && !stockOverview.isBusy()
                        && !catalogue.isBusy()
                        && !stockHistory.isBusy()
                        && !dispatch.isBusy()
                        && !inventoryCount.isBusy()
                        && !purchasing.isBusy();
        yearCreation.setHostAvailable(active);
        companyCreation.setHostAvailable(active);
        vouchers.setHostAvailable(active);
        voucherRegister.setHostAvailable(active);
        voucherReversal.setHostAvailable(active);
        reports.setHostAvailable(active);
        openingBalances.setHostAvailable(active);
        budget.setHostAvailable(active);
        accounts.setHostAvailable(active);
        planCatalogue.setHostAvailable(active);
        paymentJournals.setHostAvailable(active);
        accountingDefinitions.setHostAvailable(active);
        supplierContacts.setHostAvailable(active);
        customerContacts.setHostAvailable(active);
        periodicInvoices.setHostAvailable(active);
        productDescriptions.setHostAvailable(active);
        customerOrders.setHostAvailable(active);
        tenders.setHostAvailable(active);
        registerSpreadsheet.setHostAvailable(active);
        purchasing.setHostAvailable(active);
        stockOverview.setHostAvailable(active);
        catalogue.setHostAvailable(active);
        stockHistory.setHostAvailable(active);
        dispatch.setHostAvailable(active);
        inventoryCount.setHostAvailable(active);
        companies.setEnabled(active);
        years.setEnabled(active);
        reload.setEnabled(active);
        backup.setEnabled(active);
        companyContact.setEnabled(active && selected != null && selected.isActive());
        companyIdentity.setEnabled(companyContact.isEnabled());
        companyLogo.setEnabled(companyContact.isEnabled());
        declaration.setEnabled(companyContact.isEnabled());
        registration.setEnabled(companyContact.isEnabled());
        outgoingMail.setEnabled(companyContact.isEnabled());
        paymentDetails.setEnabled(companyContact.isEnabled());
        measurementUnits.setEnabled(companyContact.isEnabled());
        baseCurrency.setEnabled(companyContact.isEnabled());
        rounding.setEnabled(companyContact.isEnabled());
        standardText.setEnabled(companyContact.isEnabled());
        defaultAccounts.setEnabled(companyContact.isEnabled());
        paymentAccounts.setEnabled(companyContact.isEnabled());
        inputVatDefault.setEnabled(companyContact.isEnabled());
        deliveryDefaults.setEnabled(companyContact.isEnabled());
        documentSequences.setEnabled(companyContact.isEnabled());
        paymentDefaults.setEnabled(companyContact.isEnabled());
        vatRates.setEnabled(companyContact.isEnabled());
        vatPeriod.setEnabled(companyContact.isEnabled());
        yearDates.setEnabled(active && selected != null && selected.isActive());
        deleteYear.setEnabled(active && selected != null && selected.isActive());
        postingLock.setEnabled(yearDates.isEnabled());
        yearEndLock.setEnabled(yearDates.isEnabled());
        restoreCopy.setEnabled(active);
        createInvoice.setEnabled(active && selected != null && selected.isActive()
                && (tabs.getSelectedComponent() == customers || tabs.getSelectedComponent() == suppliers));
        var company = (CompanyChoice) companies.getSelectedItem();
        deleteCompany.setEnabled(active && company != null && company.value() != null
                && company.value().years().isEmpty()
                && (selected == null || selected.company().id() != company.value().id()));
        var year = (YearChoice) years.getSelectedItem();
        apply.setEnabled(
                active
                        && company != null
                        && company.value() != null
                        && year != null
                        && year.value() != null);
        tabs.setEnabled(!closed && !blocked && !failed);
    }

    /**
     * Retires both menu/view families and the adopted owner, but never disposes the caller's frame.
     */
    @Override
    public void close() {
        requireEdt();
        if (closed) {
            return;
        }
        closed = true;
        revision++;
        health.stop();
        retire();
        application.close();
        frame.removeWindowListener(window);
        controls();
    }

    private static JTextArea area() {
        var value = new JTextArea(2, 90);
        value.setEditable(false);
        value.setLineWrap(true);
        value.setWrapStyleWord(true);
        return value;
    }

    private static String literal(String value) {
        if (value == null) {
            return "NULL";
        }
        StringBuilder out = new StringBuilder("\"");
        value.codePoints()
                .forEach(
                        code -> {
                            if (code == '\\') {
                                out.append("\\\\");
                            } else if (code == '"') {
                                out.append("\\\"");
                            } else if (Character.isISOControl(code)) {
                                out.append(String.format("\\u%04x", code));
                            } else {
                                out.appendCodePoint(code);
                            }
                        });
        return out.append('"').toString();
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("normalized.workspace." + key);
    }

    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Normalized workspace requires EDT");
        }
    }
}
