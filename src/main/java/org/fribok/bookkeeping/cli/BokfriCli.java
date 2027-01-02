package org.fribok.bookkeeping.cli;

import static org.fribok.bookkeeping.cli.CliArguments.DATE;
import static org.fribok.bookkeeping.cli.CliArguments.FLAG;
import static org.fribok.bookkeeping.cli.CliArguments.INTEGER;
import static org.fribok.bookkeeping.cli.CliArguments.Mode.HIDDEN_INHERITED;
import static org.fribok.bookkeeping.cli.CliArguments.Mode.INHERITED;
import static org.fribok.bookkeeping.cli.CliArguments.Mode.REQUIRED;
import static org.fribok.bookkeeping.cli.CliArguments.PATH;
import static org.fribok.bookkeeping.cli.CliArguments.STRING;
import static org.fribok.bookkeeping.cli.CliArguments.choices;
import static org.fribok.bookkeeping.cli.CliCommandTree.command;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.fribok.bookkeeping.app.Path;
import org.fribok.bookkeeping.app.PortableData;
import org.fribok.bookkeeping.app.Version;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.DataMigrationService;
import org.fribok.bookkeeping.dataformat.MigrationRecoveryInspector;
import org.fribok.bookkeeping.dataformat.NormalizedMigrationService;
import org.fribok.bookkeeping.dataformat.NormalizedCatalogRecoveryService;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicRecoveryService;
import org.fribok.bookkeeping.service.backup.BackupDetails;
import org.fribok.bookkeeping.service.backup.BackupRestorePlan;
import org.fribok.bookkeeping.service.backup.BackupService;
import org.fribok.bookkeeping.service.backup.BackupVerification;
import org.fribok.bookkeeping.service.creditinvoice.CreditInvoiceJournalPlan;
import org.fribok.bookkeeping.service.creditinvoice.CreditInvoiceJournalResult;
import org.fribok.bookkeeping.service.creditinvoice.CreditInvoiceService;
import org.fribok.bookkeeping.service.customer.CustomerService;
import org.fribok.bookkeeping.service.customer.CustomerValidationIssue;
import org.fribok.bookkeeping.service.customer.CustomerValidationResult;
import org.fribok.bookkeeping.service.customer.CustomerValidator;
import org.fribok.bookkeeping.service.demo.DemoCompanyResult;
import org.fribok.bookkeeping.service.demo.DemoCompanyService;
import org.fribok.bookkeeping.service.inpayment.InpaymentJournalPlan;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.fribok.bookkeeping.service.inpayment.InpaymentJournalResult;
import org.fribok.bookkeeping.service.inpayment.InpaymentService;
import org.fribok.bookkeeping.service.inpayment.InpaymentValidationIssue;
import org.fribok.bookkeeping.service.inpayment.InpaymentValidationResult;
import org.fribok.bookkeeping.service.inpayment.InpaymentValidator;
import org.fribok.bookkeeping.service.invoice.InvoiceJournalPlan;
import org.fribok.bookkeeping.service.invoice.InvoiceJournalResult;
import org.fribok.bookkeeping.service.invoice.InvoiceService;
import org.fribok.bookkeeping.service.invoice.InvoiceValidationIssue;
import org.fribok.bookkeeping.service.invoice.InvoiceValidationResult;
import org.fribok.bookkeeping.service.invoice.InvoiceValidator;
import org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan;
import org.fribok.bookkeeping.service.outpayment.OutpaymentJournalPlan;
import org.fribok.bookkeeping.service.outpayment.OutpaymentJournalResult;
import org.fribok.bookkeeping.service.outpayment.OutpaymentService;
import org.fribok.bookkeeping.service.outpayment.OutpaymentValidationIssue;
import org.fribok.bookkeeping.service.outpayment.OutpaymentValidationResult;
import org.fribok.bookkeeping.service.outpayment.OutpaymentValidator;
import org.fribok.bookkeeping.service.product.ProductService;
import org.fribok.bookkeeping.service.report.FinancialReportService;
import org.fribok.bookkeeping.service.sie.SieExportService;
import org.fribok.bookkeeping.service.sie.SieImportPlan;
import org.fribok.bookkeeping.service.sie.SieImportService;
import org.fribok.bookkeeping.service.supplier.SupplierService;
import org.fribok.bookkeeping.service.supplier.SupplierValidationIssue;
import org.fribok.bookkeeping.service.supplier.SupplierValidationResult;
import org.fribok.bookkeeping.service.supplier.SupplierValidator;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceJournalPlan;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceService;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceValidationIssue;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceValidationResult;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceValidator;
import org.fribok.bookkeeping.service.spreadsheet.AccountPlanSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.CustomerSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.ProductSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.SupplierSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.VoucherSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.VoucherTemplateSpreadsheetService;
import org.fribok.bookkeeping.service.suppliercreditinvoice.SupplierCreditInvoiceJournalPlan;
import org.fribok.bookkeeping.service.suppliercreditinvoice.SupplierCreditInvoiceService;
import org.fribok.bookkeeping.service.product.ProductValidationIssue;
import org.fribok.bookkeeping.service.product.ProductValidationResult;
import org.fribok.bookkeeping.service.product.ProductValidator;
import org.fribok.bookkeeping.service.vat.VatService;
import org.fribok.bookkeeping.service.vat.VatSettlementPlan;
import org.fribok.bookkeeping.service.voucher.VoucherService;
import org.fribok.bookkeeping.service.voucher.VoucherValidator;
import org.fribok.bookkeeping.service.voucher.VoucherValidationIssue;
import org.fribok.bookkeeping.service.voucher.VoucherValidationResult;
import se.swedsoft.bookkeeping.calc.SSOCRNumber;
import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSInpayment;
import se.swedsoft.bookkeeping.data.SSInpaymentRow;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSOrder;
import se.swedsoft.bookkeeping.data.SSOutpayment;
import se.swedsoft.bookkeeping.data.SSOutpaymentRow;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.SSSupplierCreditInvoice;
import se.swedsoft.bookkeeping.data.SSSupplierInvoice;
import se.swedsoft.bookkeeping.data.SSSupplierInvoiceRow;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.SSVoucherTemplate;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.system.SSDBConfig;
import se.swedsoft.bookkeeping.importexport.sie.util.SIEType;
import se.swedsoft.bookkeeping.print.ReportService;
import se.swedsoft.bookkeeping.print.SSPrinter;
import se.swedsoft.bookkeeping.print.report.SSAccountsPayablePrinter;
import se.swedsoft.bookkeeping.print.report.SSAccountsRecievablePrinter;
import se.swedsoft.bookkeeping.print.report.SSAccountPlanPrinter;
import se.swedsoft.bookkeeping.print.report.SSCreditInvoiceListPrinter;
import se.swedsoft.bookkeeping.print.report.SSCustomerclaimPrinter;
import se.swedsoft.bookkeeping.print.report.SSCustomerListPrinter;
import se.swedsoft.bookkeeping.print.report.SSCustomerRevenuePrinter;
import se.swedsoft.bookkeeping.print.report.SSInpaymentListPrinter;
import se.swedsoft.bookkeeping.print.report.SSInvoiceListPrinter;
import se.swedsoft.bookkeeping.print.report.SSMainBookPrinter;
import se.swedsoft.bookkeeping.print.report.SSBalancePrinter;
import se.swedsoft.bookkeeping.print.report.SSOutpaymentListPrinter;
import se.swedsoft.bookkeeping.print.report.SSProductListPrinter;
import se.swedsoft.bookkeeping.print.report.SSProductRevenuePrinter;
import se.swedsoft.bookkeeping.print.report.SSResultPrinter;
import se.swedsoft.bookkeeping.print.report.SSSaleReportPrinter;
import se.swedsoft.bookkeeping.print.report.SSSalevaluesPrinter;
import se.swedsoft.bookkeeping.print.report.SSSupplierCreditInvoiceListPrinter;
import se.swedsoft.bookkeeping.print.report.SSSupplierInvoiceListPrinter;
import se.swedsoft.bookkeeping.print.report.SSSupplierListPrinter;
import se.swedsoft.bookkeeping.print.report.SSSupplierRevenuePrinter;
import se.swedsoft.bookkeeping.print.report.SSVATControl2015Printer;
import se.swedsoft.bookkeeping.print.report.SSVATReport2015Printer;
import se.swedsoft.bookkeeping.print.report.SSVoucherListPrinter;
import se.swedsoft.bookkeeping.print.report.SSSupplierdebtPrinter;
import se.swedsoft.bookkeeping.print.report.SSVoucherPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSInpaymentjournalPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSOutpaymentjournalPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSSupplierInvoicejournalPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSSuppliercreditinvoicejournalPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSInvoicejournalPrinter;
import se.swedsoft.bookkeeping.print.report.journals.SSCreditinvoicejournalPrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSCreditinvoicePrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSDeliverynotePrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSOCRInvoicePrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSInvoicePrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSPickingslipPrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSReminderPrinter;

import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

/** Headless command-line interface for Bokfri. */
public class BokfriCli implements Runnable {
    static CliCommandTree.Definition<?> definition() {
        return command("bokfri", "Inspect and configure Bokfri without starting the Swing interface.",
                BokfriCli::new, BokfriCli::bindArguments,
                VersionCommand::definition,
                StatusCommand::definition,
                DatabaseCommand::definition,
                CompanyCommand::definition,
                DemoCommand::definition,
                AccountPlanCommand::definition,
                YearCommand::definition,
                AccountCommand::definition,
                TrialBalanceCommand::definition,
                BalanceSheetCommand::definition,
                IncomeStatementCommand::definition,
                OwnReportCommand::definition,
                GeneralLedgerCommand::definition,
                AccountsReceivableCommand::definition,
                CustomerClaimsCommand::definition,
                AccountsPayableCommand::definition,
                SupplierDebtsCommand::definition,
                CustomerRevenueCommand::definition,
                ProductRevenueCommand::definition,
                SaleValuesCommand::definition,
                SupplierRevenueCommand::definition,
                SalesReportCommand::definition,
                OpeningBalanceCommand::definition,
                BackupCommand::definition,
                SieCommand::definition,
                CustomerCommand::definition,
                ProductCommand::definition,
                SupplierCommand::definition,
                SupplierInvoiceCommand::definition,
                SupplierCreditInvoiceCommand::definition,
                InvoiceCommand::definition,
                CreditInvoiceCommand::definition,
                InpaymentCommand::definition,
                OutpaymentCommand::definition,
                VatCommand::definition,
                VoucherCommand::definition,
                VoucherTemplateCommand::definition);
    }

    void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
        args.option("--config", "configPath", PATH, value -> this.configPath = value,
                "Override the shared GUI/CLI selection file", HIDDEN_INHERITED);
        args.option("--data-dir", "dataDir", PATH, value -> this.dataDir = value,
                "Override the Bokfri data directory", INHERITED);
        args.option("--company-id", "companyId", INTEGER, value -> this.companyId = value,
                "Override the company id", INHERITED);
        args.option("--year-id", "yearId", INTEGER, value -> this.yearId = value,
                "Override the accounting year id", INHERITED);
        this.format = OutputFormat.text;
        args.option("--format", "format", choices(OutputFormat.values()), value -> this.format = value,
                "Output format: ${COMPLETION-CANDIDATES}", INHERITED);
        args.option("--verbose", "verbose", FLAG, value -> this.verbose = value,
                "Print diagnostic details for unexpected errors", INHERITED);
        this.spec = cliContext;
    }


    enum OutputFormat { text, json }

    java.nio.file.Path configPath;

    java.nio.file.Path dataDir;

    Integer companyId;

    Integer yearId;

    OutputFormat format;

    boolean verbose;

    @Override
    public void run() {
        throw new CliSyntaxException(spec, "A command is required");
    }

    CliContext spec;

    File selectionFile() {
        return (configPath != null ? configPath
                : Path.get(Path.USER_CONF).toPath().resolve("database.config")).toFile();
    }

    ResolvedContext resolveContext(boolean requireCompany, boolean requireYear) {
        File selection = selectionFile();
        boolean readSelection = !PortableData.enabled() || selection.isFile();
        Integer selectedCompany = companyId != null ? companyId
                : readSelection ? SSDBConfig.getCompanyId(selection) : null;
        Integer selectedYear = yearId;
        if (selectedYear == null && selectedCompany != null && readSelection) {
            selectedYear = SSDBConfig.getYearId(selection, selectedCompany);
            if (selectedYear == null && companyId == null) {
                selectedYear = SSDBConfig.getYearId(selection);
            }
        }
        java.nio.file.Path selectedDataDir = (dataDir != null
                ? dataDir : Path.get(Path.USER_DATA).toPath()).toAbsolutePath().normalize();

        if (requireCompany && selectedCompany == null) {
            throw new CliException("COMPANY_REQUIRED",
                    "Select a company with 'company use' or provide --company-id");
        }
        if (requireYear && selectedYear == null) {
            throw new CliException("YEAR_REQUIRED",
                    "Select an accounting year with 'year use' or provide --year-id");
        }
        return new ResolvedContext(selectedDataDir, selectedCompany, selectedYear);
    }

    BokfriRuntime openRuntime(java.nio.file.Path selectedDataDir) throws Exception {
        boolean portableDefault = isPortableData(selectedDataDir);
        if (portableDefault && !hasPortableDatabase(selectedDataDir)) {
            throw new CliException("PORTABLE_DATABASE_MISSING",
                    "Ingen databas i " + selectedDataDir
                    + ". Starta Bokfri Portable för att börja från början eller återställa en säkerhetskopia.");
        }
        return BokfriRuntime.open(selectedDataDir, portableDefault);
    }

    private static boolean isPortableData(java.nio.file.Path data) {
        return PortableData.enabled() && data.equals(Path.get(Path.USER_DATA).toPath());
    }

    private static boolean hasPortableDatabase(java.nio.file.Path data) {
        try {
            return PortableData.hasDatabase(data);
        } catch (java.io.IOException exception) {
            throw new CliException("PORTABLE_DATA_UNAVAILABLE", exception.getMessage(), exception);
        }
    }

    static ObjectMapper jsonMapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule())
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    void output(Object value, String text) {
        if (format == OutputFormat.json) {
            try {
                spec.out().println(jsonMapper().writeValueAsString(value));
            } catch (JsonProcessingException exception) {
                throw new CliException("OUTPUT_FAILED", "Could not encode JSON output", exception);
            }
        } else {
            spec.out().println(text);
        }
    }

    record ResolvedContext(java.nio.file.Path dataDir, Integer companyId, Integer yearId) {
        Map<String, Object> asMap() {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("dataDir", dataDir.toString());
            result.put("companyId", companyId);
            result.put("yearId", yearId);
            return result;
        }
    }

    abstract static class CliCommand {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.parent = (BokfriCli) parentCommand;
        }

        BokfriCli parent;
    }

    static class VersionCommand extends CliCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("version", "Print version and build information",
                    VersionCommand::new, VersionCommand::bindArguments);
        }

        @Override
        public Integer call() {
            Map<String, Object> result = Map.of(
                    "title", Version.APP_TITLE,
                    "version", Version.APP_VERSION,
                    "build", Version.APP_BUILD);
            parent.output(result, Version.APP_TITLE + " " + Version.APP_VERSION
                    + " (built " + Version.APP_BUILD + ")");
            return 0;
        }
    }

    static class StatusCommand extends CliCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("status", "Show Bokfri's database and current selection",
                    StatusCommand::new, StatusCommand::bindArguments);
        }

        @Override
        public Integer call() {
            ResolvedContext context = parent.resolveContext(false, false);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("application", Map.of("version", Version.APP_VERSION, "build", Version.APP_BUILD));
            result.put("paths", Map.of("dataDir", context.dataDir().toString(),
                    "selectionConfig", parent.selectionFile().toString(),
                    "cliLog", CliLog.file(context.dataDir()).toString()));

            String state = "ready";
            String problem = null;
            String databaseText = "unavailable";
            Map<String, Object> companyResult = null;
            Map<String, Object> yearResult = null;
            try {
                if (isPortableData(context.dataDir())) {
                    hasPortableDatabase(context.dataDir());
                }
                DataFormatManager.DataFormatStatus database = DataFormatManager.inspect(context.dataDir());
                result.put("database", databaseStatus(database));
                databaseText = database.exists()
                        ? "format " + database.format()
                                + (database.migrationRequired() ? " (migration required)" : "")
                        : "not created";
                if (!database.exists()) {
                    state = "incomplete";
                    problem = "Database has not been created";
                } else if (database.migrationRequired()) {
                    state = "broken";
                    problem = "Database migration is required";
                } else if (context.companyId() == null) {
                    state = "incomplete";
                    problem = "No company is selected";
                } else {
                    try (BokfriRuntime runtime = parent.openRuntime(context.dataDir())) {
                        SSNewCompany company = runtime.selectCompany(context.companyId());
                        companyResult = Map.of("id", company.getId(), "name", company.getName());
                        if (context.yearId() == null) {
                            state = "incomplete";
                            problem = "No accounting year is selected";
                        } else {
                            SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                            yearResult = Map.of("id", year.getId(), "from", year.getLocalFrom(),
                                    "to", year.getLocalTo());
                        }
                    }
                }
            } catch (CliException exception) {
                state = "broken";
                problem = exception.getMessage();
            } catch (Exception exception) {
                state = "broken";
                problem = databaseFailure(exception).getMessage();
            }

            Map<String, Object> selection = new LinkedHashMap<>();
            selection.put("companyId", context.companyId());
            selection.put("company", companyResult);
            selection.put("yearId", context.yearId());
            selection.put("year", yearResult);
            result.put("selection", selection);
            result.put("status", state);
            if (problem != null) {
                result.put("problem", problem);
            }

            String text = "Bokfri " + Version.APP_VERSION + " (built " + Version.APP_BUILD + ")"
                    + "\nData directory: " + context.dataDir()
                    + "\nCLI log: " + CliLog.file(context.dataDir())
                    + "\nDatabase: " + databaseText
                    + "\nCompany: " + selectionText(context.companyId(), companyResult)
                    + "\nAccounting year: " + selectionText(context.yearId(), yearResult)
                    + "\nStatus: " + state
                    + (problem == null ? "" : "\nProblem: " + problem);
            parent.output(result, text);
            return "ready".equals(state) ? 0 : 1;
        }

        private static Map<String, Object> databaseStatus(DataFormatManager.DataFormatStatus status) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("exists", status.exists());
            result.put("format", status.format());
            result.put("supportedFormat", status.supportedFormat());
            result.put("migrationRequired", status.migrationRequired());
            return result;
        }

        private static String selectionText(Integer id, Map<String, Object> resolved) {
            if (id == null) {
                return "not selected";
            }
            if (resolved == null) {
                return id + " - not found";
            }
            if (resolved.containsKey("name")) {
                return id + " - " + resolved.get("name");
            }
            return id + " - " + resolved.get("from") + " - " + resolved.get("to");
        }
    }

    static class DatabaseCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("database", "Inspect and migrate the database format",
                    DatabaseCommand::new, DatabaseCommand::bindArguments,
                    DatabaseStatus::definition,
                    DatabaseMigrate::definition,
                    DatabaseNormalize::definition,
                    DatabaseRecoverAccountPlans::definition,
                    DatabaseRecoverPeriodicInvoices::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A database command is required");
        }
    }

    abstract static class DatabaseSubcommand implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (DatabaseCommand) parentCommand;
        }

        DatabaseCommand command;
        BokfriCli root() { return command.parent; }
    }

    static class DatabaseStatus extends DatabaseSubcommand {
        static CliCommandTree.Definition<?> definition() {
            return command("status", "Show the database format and migration status",
                    DatabaseStatus::new, DatabaseStatus::bindArguments);
        }

        @Override public Integer call() {
            BokfriCli root = root();
            java.nio.file.Path data = root.resolveContext(false, false).dataDir();
            try {
                if (isPortableData(data)) {
                    hasPortableDatabase(data);
                }
                DataFormatManager.DataFormatStatus status = DataFormatManager.inspect(data);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("exists", status.exists());
                result.put("format", status.format());
                result.put("supportedFormat", status.supportedFormat());
                result.put("migrationRequired", status.migrationRequired());
                String text = "Database: " + (status.exists() ? "exists" : "not created")
                        + "\nDatabase format: " + status.format()
                        + "\nSupported format: " + status.supportedFormat()
                        + "\nMigration required: " + (status.migrationRequired() ? "yes" : "no");
                root.output(result, text);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class DatabaseMigrate extends DatabaseSubcommand {
        static CliCommandTree.Definition<?> definition() {
            return command("migrate", "Back up and migrate an older database",
                    DatabaseMigrate::new, DatabaseMigrate::bindArguments);
        }

        @Override public Integer call() {
            BokfriCli root = root();
            java.nio.file.Path data = root.resolveContext(false, false).dataDir();
            try {
                DataFormatManager.DataFormatStatus before = DataFormatManager.inspect(data);
                if (!before.exists()) {
                    throw new CliException("DATABASE_NOT_FOUND",
                            "No database exists in " + data);
                }
                if (!before.migrationRequired()) {
                    Map<String, Object> result = Map.of("migrated", false,
                            "format", before.format(), "supportedFormat", before.supportedFormat());
                    root.output(result, "Database already uses format " + before.format()
                            + "; no migration was needed");
                    return 0;
                }
                java.nio.file.Path backup = DataMigrationService.migrate(data);
                DataFormatManager.DataFormatStatus after = DataFormatManager.inspect(data);
                if (after.migrationRequired()
                        || after.format() != DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION) {
                    throw new CliException("DATABASE_MIGRATION_FAILED",
                            "Database migration did not produce format "
                                    + DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("migrated", true);
                result.put("fromFormat", before.format());
                result.put("toFormat", after.format());
                result.put("backup", backup.toString());
                root.output(result, "Database migrated from format " + before.format()
                        + " to format " + after.format() + "\nBackup: " + backup);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class DatabaseNormalize extends DatabaseSubcommand {
        static CliCommandTree.Definition<?> definition() {
            return command("normalize",
                    "Convert the database to the normalized schema (explicit, one-way)",
                            DatabaseNormalize::new, DatabaseNormalize::bindArguments);
        }

        @Override public Integer call() {
            BokfriCli root = root();
            java.nio.file.Path data = root.resolveContext(false, false).dataDir();
            try {
                MigrationRecoveryInspector.requireOpenable(data);
                DataFormatManager.DataFormatStatus before = DataFormatManager.inspect(data);
                if (!before.exists()) {
                    throw new CliException("DATABASE_NOT_FOUND",
                            "No database exists in " + data);
                }
                if (before.format() == DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                    Map<String, Object> result = Map.of("normalized", false,
                            "format", before.format());
                    root.output(result, "Database is already normalized (format "
                            + before.format() + "); nothing was done");
                    return 0;
                }
                NormalizedMigrationService.MigrationResult result =
                        new NormalizedMigrationService(java.time.Clock.systemUTC()).migrate(data);
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("normalized", true);
                out.put("fromFormat", before.format());
                out.put("toFormat", DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
                out.put("backup", result.activation().rollbackArchive().toString());
                out.put("retainedSource", result.activation().retainedSource().toString());
                out.put("accountPlanCatalog", Map.of("plans", result.staging().accountPlanCatalog().plans(),
                        "accounts", result.staging().accountPlanCatalog().accounts()));
                root.output(out, "Database normalized from format " + before.format()
                        + " to format " + DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION
                        + "\nBackup: " + result.activation().rollbackArchive()
                        + "\nRetained source: " + result.activation().retainedSource());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class DatabaseRecoverAccountPlans extends DatabaseSubcommand {
        static CliCommandTree.Definition<?> definition() {
            return command("recover-account-plans",
                    "Offline V18 catalogue recovery from a trusted legacy rollback ZIP (requires --commit)",
                            DatabaseRecoverAccountPlans::new, DatabaseRecoverAccountPlans::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--trusted-legacy-backup", "trustedBackup", PATH, value -> this.trustedBackup = value,
                    "Trusted legacy rollback ZIP; requires Java object deserialization", REQUIRED);
            args.option("--sha256", "sha256", STRING, value -> this.sha256 = value,
                    "Expected SHA-256 of the trusted ZIP; integrity is not proof of provenance", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Confirm offline recovery and database replacement");
            super.bindArguments(args, parentCommand, cliContext);
        }

        java.nio.file.Path trustedBackup;
        String sha256;
        boolean commit;

        @Override public Integer call() {
            if (!commit) {
                throw new CliException("COMMIT_REQUIRED", "Catalogue recovery requires explicit --commit; "
                        + "close Bokfri and verify the legacy backup's provenance first");
            }
            BokfriCli root = root();
            try {
                var result = new NormalizedCatalogRecoveryService(java.time.Clock.systemUTC())
                        .recover(root.resolveContext(false, false).dataDir(), trustedBackup, sha256);
                root.output(Map.of("recovered", true,
                        "legacyBackupSha256", result.legacyBackupSha256(),
                        "plans", result.catalogue().plans(), "accounts", result.catalogue().accounts(),
                        "backup", result.activation().rollbackArchive().toString(),
                        "retainedSource", result.activation().retainedSource().toString()),
                        "Account-plan catalogue recovered; current normalized data preserved. Backup: "
                                + result.activation().rollbackArchive());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class DatabaseRecoverPeriodicInvoices extends DatabaseSubcommand {
        static CliCommandTree.Definition<?> definition() {
            return command("recover-periodic-invoices",
                    "Offline V19 periodic snapshot recovery from a trusted legacy ZIP (requires --commit)",
                            DatabaseRecoverPeriodicInvoices::new, DatabaseRecoverPeriodicInvoices::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--trusted-legacy-backup", "trustedBackup", PATH, value -> this.trustedBackup = value,
                    "Trusted legacy rollback ZIP; requires Java object deserialization", REQUIRED);
            args.option("--sha256", "sha256", STRING, value -> this.sha256 = value,
                    "Expected ZIP SHA-256; integrity is not proof of provenance", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Confirm offline recovery and database replacement");
            super.bindArguments(args, parentCommand, cliContext);
        }

        java.nio.file.Path trustedBackup;
        String sha256;
        boolean commit;

        @Override public Integer call() {
            if (!commit) throw new CliException("COMMIT_REQUIRED", "Periodic recovery requires explicit --commit; "
                    + "close Bokfri and verify the legacy backup's provenance first");
            BokfriCli root = root();
            try {
                var result = new NormalizedPeriodicRecoveryService(java.time.Clock.systemUTC())
                        .recover(root.resolveContext(false, false).dataDir(), trustedBackup, sha256);
                root.output(Map.of("recovered", true, "legacyBackupSha256", result.legacyBackupSha256(),
                        "periodics", result.periodics(), "snapshots", result.snapshots(),
                        "backup", result.activation().rollbackArchive().toString(),
                        "retainedSource", result.activation().retainedSource().toString()),
                        "Periodic snapshots recovered; current normalized data preserved. Backup: "
                                + result.activation().rollbackArchive());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CompanyCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("company", "Inspect, create, and select companies",
                    CompanyCommand::new, CompanyCommand::bindArguments,
                    CompanyList::definition,
                    CompanyUse::definition,
                    CompanyCreate::definition,
                    CompanyInputVat::definition,
                    CompanyDefaultAccount::definition,
                    CompanyVatPeriod::definition,
                    CompanyVatRates::definition,
                    CompanyRegistration::definition,
                    CompanyIdentityCommand::definition,
                    CompanyDocumentDefaults::definition,
                    CompanyPaymentDefaults::definition,
                    CompanyMeasurementUnits::definition,
                    CompanyPaymentDetails::definition,
                    CompanyRounding::definition,
                    CliInputSchemas.Company::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A company command is required");
        }
    }

    static class CompanyIdentityCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("identity", "Show or preview format 3 company identity",
                    CompanyIdentityCommand::new, CompanyIdentityCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--name", "name", STRING, value -> name = value, "Proposed company name");
            args.option("--corporate-id", "corporateId", STRING, value -> corporateId = value,
                    "Proposed corporate ID; an empty value clears it");
            args.option("--vat-number", "vatNumber", STRING, value -> vatNumber = value,
                    "Proposed VAT number; an empty value clears it");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed changes");
        }

        CompanyCommand command;
        String name;
        String corporateId;
        String vatNumber;
        boolean commit;

        @Override public Integer call() {
            boolean proposed = name != null || corporateId != null || vatNumber != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_IDENTITY_INVALID", "Provide at least one identity field with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyIdentity();
                var current = review.identity();
                var next = proposed ? selection.proposeCompanyIdentity(review,
                        new org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyIdentity(
                                name == null ? current.name() : name,
                                corporateId == null ? current.corporateId() : corporateId,
                                vatNumber == null ? current.vatNumber() : vatNumber)) : null;
                if (commit) {
                    try {
                        selection.saveCompanyIdentity(review, next);
                    } catch (java.sql.SQLException failure) {
                        if (!owner.isBlocked()) throw failure;
                        throw new CliException("COMPANY_IDENTITY_COMMIT_UNKNOWN",
                                "Commit outcome is unknown; inspect the database before retrying", failure);
                    }
                }
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("editable", review.editable());
                result.put("current", current);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company identity: " + current + (next == null ? "" :
                        " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_IDENTITY_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyRegistration implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("registration", "Show or preview format 3 company registration details",
                    CompanyRegistration::new, CompanyRegistration::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--residence", "residence", STRING, value -> residence = value,
                    "Proposed registered office; an empty value clears it");
            args.option("--f-tax", "registered", STRING, value -> fTax = value,
                    "F-tax registration: true or false");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed changes");
        }

        CompanyCommand command;
        String residence;
        String fTax;
        boolean commit;

        @Override public Integer call() {
            if (fTax != null && !fTax.equals("true") && !fTax.equals("false")) {
                throw new CliException("COMPANY_REGISTRATION_INVALID", "--f-tax must be true or false");
            }
            boolean proposed = residence != null || fTax != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_REGISTRATION_INVALID", "Provide --residence or --f-tax with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyRegistration();
                var current = review.registration();
                var next = proposed ? selection.proposeCompanyRegistration(review,
                        residence == null ? current.residence() : residence,
                        fTax == null ? current.taxRegistered() : Boolean.parseBoolean(fTax)) : null;
                if (commit) selection.saveCompanyRegistration(review, next);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", current);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company registration: " + current + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_REGISTRATION_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyMeasurementUnits implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("measurement-units", "Show or preview format 3 article measurement labels",
                    CompanyMeasurementUnits::new, CompanyMeasurementUnits::bindArguments);
        }

        CompanyCommand command;
        String weight, volume;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--weight", "label", STRING, value -> weight = value, "Weight unit; empty clears");
            args.option("--volume", "label", STRING, value -> volume = value, "Volume unit; empty clears");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed labels");
        }

        @Override public Integer call() {
            boolean proposed = weight != null || volume != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_MEASUREMENT_UNITS_INVALID", "Provide a unit with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyMeasurementUnits();
                var old = review.units();
                var next = proposed ? selection.proposeCompanyMeasurementUnits(review,
                        weight == null ? old.weight() : weight, volume == null ? old.volume() : volume) : null;
                if (commit) {
                    try {
                        selection.saveCompanyMeasurementUnits(review, next.weight(), next.volume());
                    } catch (java.sql.SQLException failure) {
                        if (!owner.isBlocked()) throw failure;
                        throw new CliException("COMPANY_MEASUREMENT_UNITS_COMMIT_UNKNOWN",
                                "Unit change outcome is unknown; inspect the database before retrying", failure);
                    }
                }
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", old);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company measurement units: " + old + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_MEASUREMENT_UNITS_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyPaymentDefaults implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("payment-defaults", "Show or preview format 3 late interest and reminder fee",
                    CompanyPaymentDefaults::new, CompanyPaymentDefaults::bindArguments);
        }

        CompanyCommand command;
        String interest, fee;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--interest", "percent", STRING, value -> interest = value, "Late interest percentage; empty clears");
            args.option("--reminder-fee", "amount", STRING, value -> fee = value, "Reminder fee; empty clears");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed defaults");
        }

        private static BigDecimal value(String supplied, BigDecimal old) {
            return supplied == null ? old : supplied.isEmpty() ? null : new BigDecimal(supplied);
        }

        @Override public Integer call() {
            boolean proposed = interest != null || fee != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_PAYMENT_DEFAULTS_INVALID", "Provide at least one default with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyPaymentDefaults();
                var old = review.defaults();
                var next = proposed ? selection.proposeCompanyPaymentDefaults(review,
                        new org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyPaymentDefaults(
                                value(interest, old.interest()), value(fee, old.reminderFee()))) : null;
                if (commit) selection.saveCompanyPaymentDefaults(review, next);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", old);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company payment defaults: " + old + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (NumberFormatException failure) {
                throw new CliException("COMPANY_PAYMENT_DEFAULTS_INVALID", "Provide decimal values", failure);
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_PAYMENT_DEFAULTS_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyDocumentDefaults implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("document-defaults", "Show or preview format 3 company document defaults",
                    CompanyDocumentDefaults::new, CompanyDocumentDefaults::bindArguments);
        }

        CompanyCommand command;
        String term, method, estimate, paymentTerm, unit;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--delivery-term", "name", STRING, value -> term = value, "Registered delivery term; empty clears");
            args.option("--delivery-method", "name", STRING, value -> method = value, "Registered delivery method; empty clears");
            args.option("--estimated-delivery", "text", STRING, value -> estimate = value, "Delivery estimate; empty clears");
            args.option("--payment-term", "name", STRING, value -> paymentTerm = value, "Registered payment term; empty clears");
            args.option("--standard-unit", "name", STRING, value -> unit = value, "Registered standard unit; empty clears");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed changes");
        }

        private static String value(String supplied, String previous) {
            return supplied == null ? previous : supplied.isEmpty() ? null : supplied;
        }

        @Override public Integer call() {
            boolean proposed = term != null || method != null || estimate != null || paymentTerm != null || unit != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_DOCUMENT_DEFAULTS_INVALID", "Provide at least one setting with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyDeliveryDefaults();
                var old = review.defaults();
                var next = proposed ? selection.proposeCompanyDeliveryDefaults(review,
                        new org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyDeliveryDefaults(
                                value(term, old.term()), value(method, old.method()), value(estimate, old.estimate()),
                                value(paymentTerm, old.paymentTerm()), value(unit, old.unit()))) : null;
                if (commit) selection.saveCompanyDeliveryDefaults(review, next);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", old);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company document defaults: " + old + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_DOCUMENT_DEFAULTS_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyPaymentDetails implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("payment-details", "Show or preview format 3 company payment details",
                    CompanyPaymentDetails::new, CompanyPaymentDetails::bindArguments);
        }

        CompanyCommand command;
        String bank, bankgiro, plusgiro, iban, bic;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--bank", "name", STRING, value -> bank = value, "Bank name; empty clears");
            args.option("--bankgiro", "number", STRING, value -> bankgiro = value, "Bankgiro number; empty clears");
            args.option("--plusgiro", "number", STRING, value -> plusgiro = value, "Plusgiro number; empty clears");
            args.option("--iban", "number", STRING, value -> iban = value, "IBAN; empty clears");
            args.option("--bic", "code", STRING, value -> bic = value, "BIC/SWIFT code; empty clears");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed changes");
        }

        @Override public Integer call() {
            boolean proposed = bank != null || bankgiro != null || plusgiro != null || iban != null || bic != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_PAYMENT_DETAILS_INVALID", "Provide at least one field with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyPaymentDetails();
                var old = review.details();
                var next = proposed ? selection.proposeCompanyPaymentDetails(review,
                        new org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyPaymentDetails(
                                bank == null ? old.bank() : bank, bankgiro == null ? old.bankgiro() : bankgiro,
                                plusgiro == null ? old.plusgiro() : plusgiro, iban == null ? old.iban() : iban,
                                bic == null ? old.bic() : bic)) : null;
                if (commit) selection.saveCompanyPaymentDetails(review, next);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", old);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company payment details: " + old + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_PAYMENT_DETAILS_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyRounding implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("rounding", "Show or preview format 3 company rounding",
                    CompanyRounding::new, CompanyRounding::bindArguments);
        }

        CompanyCommand command;
        String wholeKronor;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--whole-kronor", "enabled", STRING, value -> wholeKronor = value,
                    "Round sales totals to whole kronor: true or false");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed rounding");
        }

        @Override public Integer call() {
            if ((wholeKronor != null && !List.of("true", "false").contains(wholeKronor))
                    || (commit && wholeKronor == null)) {
                throw new CliException("COMPANY_ROUNDING_INVALID", "Provide --whole-kronor true or false with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyRounding();
                Boolean proposed = wholeKronor == null ? null : Boolean.valueOf(wholeKronor);
                boolean current = !review.roundingOff();
                if (proposed != null && proposed != current && !review.editable()) {
                    throw new CliException("COMPANY_ROUNDING_LOCKED",
                            "Rounding cannot change after sales documents or incoming payments exist");
                }
                boolean changed = commit && proposed != current;
                if (changed) selection.saveCompanyRounding(review, !proposed);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("currentWholeKronor", current);
                result.put("proposedWholeKronor", proposed);
                result.put("editable", review.editable());
                result.put("committed", changed);
                root.output(result, "Round to whole kronor: " + current + (proposed == null ? ""
                        : " → " + proposed + (changed ? " (saved)" : commit ? " (unchanged)" : " (preview)")));
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyVatRates implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("vat-rates", "Show or preview format 3 company VAT rates",
                    CompanyVatRates::new, CompanyVatRates::bindArguments);
        }

        CompanyCommand command;
        String first, second, third;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext context) {
            command = (CompanyCommand) parentCommand;
            args.option("--first", "percent", STRING, value -> first = value, "First VAT percentage");
            args.option("--second", "percent", STRING, value -> second = value, "Second VAT percentage");
            args.option("--third", "percent", STRING, value -> third = value, "Third VAT percentage");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed rates");
        }

        private static BigDecimal value(String supplied, BigDecimal old) {
            return supplied == null ? old : new BigDecimal(supplied);
        }

        @Override public Integer call() {
            boolean proposed = first != null || second != null || third != null;
            if (commit && !proposed) {
                throw new CliException("COMPANY_VAT_RATES_INVALID", "Provide at least one VAT rate with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyVatRates();
                var old = review.rates();
                var next = proposed ? selection.proposeCompanyVatRates(review,
                        new org.fribok.bookkeeping.application.NormalizedApplicationOwner.Selection.CompanyVatRates(
                                value(first, old.first()), value(second, old.second()), value(third, old.third()))) : null;
                if (commit) selection.saveCompanyVatRates(review, next);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", old);
                result.put("proposed", next);
                result.put("committed", commit);
                root.output(result, "Company VAT rates: " + old + (next == null ? ""
                        : " → " + next + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (NumberFormatException failure) {
                throw new CliException("COMPANY_VAT_RATES_INVALID", "VAT rates must be decimal percentages", failure);
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_VAT_RATES_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyVatPeriod implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("vat-period", "Show or change the format 3 company VAT reporting interval",
                    CompanyVatPeriod::new, CompanyVatPeriod::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CompanyCommand) parentCommand;
            args.option("--months", "months", INTEGER, value -> this.months = value,
                    "Proposed reporting interval: 1, 3 or 12 months");
            args.option("--commit", "commit", FLAG, value -> this.commit = value, "Save the proposed interval");
        }

        CompanyCommand command;
        Integer months;
        boolean commit;

        @Override public Integer call() {
            if (commit && months == null) {
                throw new CliException("VAT_PERIOD_REQUIRED", "Provide --months with --commit");
            }
            if (months != null && !List.of(1, 3, 12).contains(months)) {
                throw new CliException("VAT_PERIOD_INVALID", "Choose 1, 3 or 12 months");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemDefaultZone())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.vatPeriod();
                if (commit) selection.saveVatPeriod(review, months);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("currentMonths", review.months());
                result.put("proposedMonths", months);
                result.put("committed", commit);
                root.output(result, "VAT reporting interval: " + Objects.toString(review.months(), "unspecified")
                        + (months == null ? "" : " → " + months + " months" + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyDefaultAccount implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("default-account", "Show or preview a format 3 company default account by role",
                    CompanyDefaultAccount::new, CompanyDefaultAccount::bindArguments);
        }

        CompanyCommand command;
        String roleName;
        Integer account;
        boolean commit;

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            command = (CompanyCommand) parentCommand;
            args.option("--role", "role", STRING, value -> roleName = value, "Account role (e.g. Tax1 or Sales)");
            args.option("--account", "account", INTEGER, value -> account = value, "Proposed account number");
            args.option("--commit", "commit", FLAG, value -> commit = value, "Save the proposed account");
        }

        @Override public Integer call() {
            if (roleName == null || (commit && account == null)) {
                throw new CliException("COMPANY_DEFAULT_ACCOUNT_INVALID", "Provide --role and, to save, --account");
            }
            SSDefaultAccount role;
            try {
                role = SSDefaultAccount.valueOf(roleName);
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_DEFAULT_ACCOUNT_INVALID",
                        "Choose a role from " + java.util.Arrays.toString(SSDefaultAccount.values()));
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemDefaultZone())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.companyDefaultAccount(role);
                var eligible = review.accounts().stream().map(a -> a.number()).toList();
                if (account != null && !eligible.contains(account)) {
                    throw new IllegalArgumentException("Account is not eligible for the role in the selected year");
                }
                if (commit) {
                    try {
                        selection.saveReviewedDefaultAccount(review, account);
                    } catch (java.sql.SQLException failure) {
                        if (!owner.isBlocked()) throw failure;
                        throw new CliException("COMPANY_DEFAULT_ACCOUNT_COMMIT_UNKNOWN",
                                "Commit outcome is unknown; inspect the database before retrying", failure);
                    }
                }
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("role", role.name());
                result.put("current", review.current());
                result.put("proposed", account);
                result.put("eligibleAccounts", eligible);
                result.put("committed", commit);
                root.output(result, "Company default account " + role + ": " + review.current()
                        + (account == null ? "" : " → " + account + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (IllegalArgumentException failure) {
                throw new CliException("COMPANY_DEFAULT_ACCOUNT_INVALID", failure.getMessage(), failure);
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyInputVat implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("input-vat",
                    "Show or preview a change to the format 3 company input VAT account",
                            CompanyInputVat::new, CompanyInputVat::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CompanyCommand) parentCommand;
            args.option("--account", "account", INTEGER, value -> this.account = value,
                    "Proposed input VAT account");
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Save the proposed account");
        }

        CompanyCommand command;
        Integer account;
        boolean commit;

        @Override public Integer call() {
            if (commit && account == null) {
                throw new CliException("INPUT_VAT_ACCOUNT_REQUIRED", "Provide --account with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemDefaultZone())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var review = selection.inputVatDefault();
                if (account != null && review.accounts().stream().noneMatch(a -> a.number() == account)) {
                    throw new CliException("INPUT_VAT_ACCOUNT_INVALID", "Account is not eligible in the selected year");
                }
                if (commit) selection.saveInputVatDefault(review, account);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("current", review.current());
                result.put("proposed", account);
                result.put("committed", commit);
                result.put("eligibleAccounts", review.accounts().stream().map(a -> a.number()).toList());
                root.output(result, "Input VAT account: " + review.current()
                        + (account == null ? "" : " → " + account + (commit ? " (saved)" : " (preview)")));
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class CompanyUse implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("use", "Select the company shared with the graphical interface",
                    CompanyUse::new, CompanyUse::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CompanyCommand) parentCommand;
            args.position(0, "id", INTEGER, value -> this.id = value, "Company id");
        }

        CompanyCommand command;
        int id;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(id);
                Integer selectedYear = SSDBConfig.getYearId(root.selectionFile(), id);
                SSDBConfig.setCompanyId(root.selectionFile(), id);
                SSDBConfig.setYearId(root.selectionFile(), id, selectedYear);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("id", id);
                result.put("name", company.getName());
                result.put("yearId", selectedYear);
                root.output(result, "Current company is now " + id + " - " + company.getName()
                        + (selectedYear == null ? "" : " (year " + selectedYear + ")"));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CompanyCreate implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a company from JSON", CompanyCreate::new, CompanyCreate::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CompanyCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }

        CompanyCommand command;
        String file;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            CompanyInput input = readCompanyInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = new SSNewCompany();
                company.setName(normalized(input.getName()));
                company.setCorporateID(normalized(input.getCorporateId()));
                company.setVATNumber(normalized(input.getVatNumber()));
                company.setEMail(normalized(input.getEmail()));
                company.setPhone(normalized(input.getPhone()));
                company.setContactPerson(normalized(input.getContactPerson()));
                company.setBankGiroNumber(normalized(input.getBankgiro()));
                company.setLogotype(normalized(input.getLogotype()));
                company.setVatPeriod(input.getVatPeriod());
                company.setReminderfee(input.getReminderFee());
                company.setDelayInterest(input.getDelayInterest());
                Map<SSDefaultAccount, Integer> defaults = new LinkedHashMap<>();
                for (SSDefaultAccount account : SSDefaultAccount.values()) {
                    defaults.put(account, account.getDefaultAccountNumber());
                }
                company.setDefaultAccounts(defaults);
                company.setCurrency(java.util.stream.Stream.concat(runtime.getCurrencies().stream(),
                        se.swedsoft.bookkeeping.data.common.SSCurrency.getDefaultCurrencies().stream())
                        .filter(value -> input.getCurrency().equalsIgnoreCase(value.getName())).findFirst()
                        .orElseThrow(() -> new CliException("COMPANY_CURRENCY_NOT_FOUND",
                                "No currency has code " + input.getCurrency())));
                company.setPaymentTerm(java.util.stream.Stream.concat(runtime.getPaymentTerms().stream(),
                        se.swedsoft.bookkeeping.data.common.SSPaymentTerm.getDefaultPaymentTerms().stream())
                        .filter(value -> input.getPaymentTerms().equals(value.getName())).findFirst()
                        .orElseThrow(() -> new CliException("COMPANY_PAYMENT_TERMS_NOT_FOUND",
                                "No payment terms have code " + input.getPaymentTerms())));
                company.setStandardUnit(java.util.stream.Stream.concat(runtime.getUnits().stream(),
                        se.swedsoft.bookkeeping.data.common.SSUnit.getDefaultUnits().stream())
                        .filter(value -> input.getStandardUnit().equals(value.getName())).findFirst()
                        .orElseThrow(() -> new CliException("COMPANY_UNIT_NOT_FOUND",
                                "No unit has code " + input.getStandardUnit())));
                runtime.createCompany(company);
                root.output(Map.of("id", company.getId(), "name", company.getName()),
                        "Created company " + company.getId() + " - " + company.getName());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CompanyList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List companies", CompanyList::new, CompanyList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CompanyCommand) parentCommand;
        }

        CompanyCommand command;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                List<Map<String, Object>> companies = runtime.getCompanies().stream().map(company -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("selected", Objects.equals(context.companyId(), company.getId()));
                    item.put("id", company.getId());
                    item.put("name", company.getName());
                    item.put("corporateId", company.getCorporateID());
                    return item;
                }).toList();
                String text = selectionTable(companies, "No companies found",
                        left("Id", "id"), left("Name", "name"),
                        left("Corporate id", "corporateId"));
                root.output(Map.of("selection", context.asMap(), "companies", companies), text);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class DemoCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("demo", "Manage the bundled demo company", DemoCommand::new, DemoCommand::bindArguments,
                    DemoRecreate::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A demo command is required");
        }
    }

    static class DemoRecreate implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("recreate", "Replace the bundled demo company",
                    DemoRecreate::new, DemoRecreate::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (DemoCommand) parentCommand;
            args.option("--commit", "commit", FLAG, value -> this.commit = value, "Apply the replacement");
        }

        DemoCommand command;
        boolean commit;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                List<SSNewCompany> matches = runtime.findDemoCompanies();
                boolean selectedDemoWillBeRemoved = context.companyId() != null
                        && matches.stream().anyMatch(company -> company.getId().equals(context.companyId()));
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("commit", commit);
                result.put("remove", matches.stream().map(company -> Map.of(
                        "id", company.getId(), "name", company.getName(),
                        "corporateId", company.getCorporateID())).toList());
                result.put("create", Map.of("name", DemoCompanyService.NAME,
                        "corporateId", DemoCompanyService.CORPORATE_ID,
                        "accountingYears", 2));
                if (!commit) {
                    root.output(result, "Would remove " + matches.size()
                            + " recognized demo company/companies and create "
                            + DemoCompanyService.NAME + ". Use --commit to apply.");
                    return 0;
                }
                DemoCompanyResult created = runtime.recreateDemo();
                Integer selectedYearId = runtime.getYears(created.company()).stream()
                        .max(java.util.Comparator.comparing(SSNewAccountingYear::getLocalTo))
                        .map(SSNewAccountingYear::getId).orElse(null);
                if (selectedDemoWillBeRemoved && root.companyId == null) {
                    SSDBConfig.setCompanyId(root.selectionFile(), created.company().getId());
                    SSDBConfig.setYearId(root.selectionFile(), created.company().getId(), selectedYearId);
                }
                result.put("companyId", created.company().getId());
                result.put("yearId", selectedYearId);
                result.put("selectionUpdated", selectedDemoWillBeRemoved && root.companyId == null);
                result.put("removedCompanies", created.removedCompanies());
                result.put("vouchers", created.vouchers());
                result.put("invoices", created.invoices());
                root.output(result, "Recreated " + created.company().getName() + " (company "
                        + created.company().getId() + ") with " + created.accountingYears()
                        + " accounting years");
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class AccountPlanCommand extends CliCommand implements Runnable{
        static CliCommandTree.Definition<?> definition() {
            return command("account-plan", "Inspect and exchange account plans",
                    AccountPlanCommand::new, AccountPlanCommand::bindArguments,
                    AccountPlanList::definition,
                    AccountPlanPdf::definition,
                    AccountPlanExport::definition,
                    AccountPlanImport::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }
        CliContext spec;public void run(){throw new CliSyntaxException(spec,"An account-plan command is required");}}
    static class AccountPlanList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "", AccountPlanList::new, AccountPlanList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountPlanCommand) parentCommand;
        }

        AccountPlanCommand command;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                List<Map<String, Object>> plans = runtime.getAccountPlans().stream()
                        .map(plan -> {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("id", plan.getId());
                            item.put("name", plan.getName());
                            item.put("assessmentYear",
                                    plan.getAssessementYear() == null ? "" : plan.getAssessementYear());
                            item.put("accountCount", plan.getAccounts().size());
                            return item;
                        }).toList();
                root.output(Map.of("accountPlans", plans, "count", plans.size()),
                        table(plans, "No account plans found", right("Id", "id"), left("Name", "name"),
                                right("Assessment year", "assessmentYear"), right("Accounts", "accountCount")));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class AccountPlanExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export an account plan as Excel XLSX",
                    AccountPlanExport::new, AccountPlanExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountPlanCommand) parentCommand;
            args.option("--id", "id", INTEGER, value -> this.id = value, "Account-plan id", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        AccountPlanCommand command;
        int id;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSAccountPlan accountPlan = runtime.getAccountPlans().stream()
                        .filter(candidate -> Objects.equals(candidate.getId(), id)).findFirst()
                        .orElseThrow(() -> new CliException("ACCOUNT_PLAN_NOT_FOUND",
                                "No account plan has id " + id));
                java.nio.file.Path file = new AccountPlanSpreadsheetService()
                        .write(accountPlan, output, overwrite);
                Map<String, Object> result = accountPlanSpreadsheetDetails(accountPlan);
                result.put("output", file.toString());
                result.put("bytes", Files.size(file));
                root.output(result, "Created account-plan XLSX " + file);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("ACCOUNT_PLAN_EXPORT_FAILED", exception);
            }
        }
    }

    static class AccountPlanImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import an Excel XLSX account plan",
                    AccountPlanImport::new, AccountPlanImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountPlanCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store the imported account plan");
        }

        AccountPlanCommand command;
        java.nio.file.Path file;
        boolean apply;
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSAccountPlan accountPlan = new AccountPlanSpreadsheetService().read(file);
                boolean duplicate = runtime.getAccountPlans().stream()
                        .anyMatch(existing -> Objects.equals(existing.getName(), accountPlan.getName()));
                if (apply && duplicate) {
                    throw new CliException("ACCOUNT_PLAN_EXISTS",
                            "An account plan named '" + accountPlan.getName() + "' already exists");
                }
                if (apply) {
                    runtime.addAccountPlan(accountPlan);
                }
                Map<String, Object> result = accountPlanSpreadsheetDetails(accountPlan);
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("duplicate", duplicate);
                result.put("applied", apply);
                root.output(result, apply ? "Imported account plan " + accountPlan.getName()
                        : "Account-plan import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("ACCOUNT_PLAN_IMPORT_FAILED", exception);
            }
        }
    }

    static class AccountPlanPdf implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("pdf", "Generate the selected accounting year's account plan as PDF",
                    AccountPlanPdf::new, AccountPlanPdf::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountPlanCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        AccountPlanCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSPrinter printer;
                if (runtime.isNormalized()) {
                    runtime.hydrateYear(year);
                    printer = new SSAccountPlanPrinter(year.getAccountPlan(), company, year);
                } else {
                    runtime.database().init(false);
                    printer = new SSAccountPlanPrinter(year.getAccountPlan());
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("accountPlan", year.getAccountPlan().getName());
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created account-plan PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class YearCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("year", "Inspect, create, and select accounting years",
                    YearCommand::new, YearCommand::bindArguments,
                    YearList::definition,
                    YearUse::definition,
                    YearCreate::definition,
                    YearPostingLock::definition,
                    CliInputSchemas.Year::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A year command is required");
        }
    }

    static class YearPostingLock implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("posting-lock",
                    "Show or advance the company-wide format 3 posting lock",
                            YearPostingLock::new, YearPostingLock::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (YearCommand) parentCommand;
            args.option("--through", "through", DATE, value -> this.through = value,
                    "Inclusive closing date (YYYY-MM-DD)");
            args.option("--actor", "actor", STRING, value -> this.actor = value,
                    "Operator name recorded with the lock");
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Advance the lock; this cannot be undone");
        }

        YearCommand command;
        java.time.LocalDate through;
        String actor;
        boolean commit;

        @Override public Integer call() {
            if (commit && (through == null || actor == null || actor.isBlank())) {
                throw new CliException("POSTING_LOCK_CONFIRMATION_REQUIRED", "Provide --through and --actor with --commit");
            }
            var root = command.parent;
            var context = root.resolveContext(true, true);
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemDefaultZone())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var current = selection.postingLockedThrough();
                if (through != null && (selection.year().from() == null || selection.year().to() == null
                        || through.isBefore(selection.year().from()) || through.isAfter(selection.year().to())
                        || current != null && !through.isAfter(current))) {
                    throw new CliException("POSTING_LOCK_DATE_INVALID", "Closing date must advance the lock and be in the selected year");
                }
                if (commit) selection.advancePostingLock(current, through, actor);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("previousLockedThrough", current);
                result.put("proposedLockedThrough", through);
                result.put("lockedThrough", commit ? through : current);
                result.put("committed", commit);
                root.output(result, "Company posting lock through: " + (commit ? through : current)
                        + (through != null && !commit ? " (preview: " + through + ")" : ""));
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class YearUse implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("use", "Select the accounting year shared with the graphical interface",
                    YearUse::new, YearUse::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (YearCommand) parentCommand;
            args.position(0, "id", INTEGER, value -> this.id = value, "Accounting year id");
        }

        YearCommand command;
        int id;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, id);
                SSDBConfig.setYearId(root.selectionFile(), company.getId(), id);
                root.output(Map.of("id", id, "companyId", company.getId(),
                                "from", year.getLocalFrom(), "to", year.getLocalTo()),
                        "Current accounting year is now " + year.getLocalFrom()
                                + " - " + year.getLocalTo());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class YearCreate implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create an accounting year from JSON", YearCreate::new, YearCreate::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (YearCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }

        YearCommand command;
        String file;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            AccountingYearInput input = readAccountingYearInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSAccountPlan> matches = runtime.getAccountPlans().stream()
                        .filter(plan -> (input.getAccountPlanId() != null
                                && input.getAccountPlanId().equals(plan.getId()))
                                || (input.getAccountPlanName() != null
                                && input.getAccountPlanName().equals(plan.getName())))
                        .toList();
                if (matches.size() != 1) {
                    throw new CliException("ACCOUNT_PLAN_NOT_FOUND", "Account plan must match exactly one plan");
                }
                SSNewAccountingYear year = runtime.createAccountingYear(input.getFrom(), input.getTo(), matches.get(0));
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("id", year.getId());
                result.put("from", year.getLocalFrom());
                result.put("to", year.getLocalTo());
                result.put("accountPlan", year.getAccountPlan().getName());
                result.put("companyId", company.getId());
                root.output(result, "Created accounting year " + year.toRenderString());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class YearList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List accounting years for the selected company",
                    YearList::new, YearList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (YearCommand) parentCommand;
        }

        YearCommand command;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<Map<String, Object>> years = runtime.getYears(company).stream()
                        .sorted(Comparator.comparing(SSNewAccountingYear::getLocalFrom)
                                .thenComparing(SSNewAccountingYear::getLocalTo)
                                .thenComparing(SSNewAccountingYear::getId)
                                .reversed())
                        .map(year -> {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("selected", Objects.equals(context.yearId(), year.getId()));
                            item.put("id", year.getId());
                            item.put("from", year.getLocalFrom().toString());
                            item.put("to", year.getLocalTo().toString());
                            return item;
                        }).toList();
                String text = selectionTable(years, "No accounting years found",
                        left("Id", "id"), left("From", "from"), left("To", "to"));
                Map<String, Object> selected = context.asMap();
                selected.put("companyName", company.getName());
                root.output(Map.of("selection", selected, "years", years), text);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class AccountCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("account", "Inspect accounts", AccountCommand::new, AccountCommand::bindArguments,
                    AccountList::definition,
                    AccountBalanceCommand::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "An account command is required");
        }
    }

    static class AccountList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List accounts for the selected year", AccountList::new, AccountList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountCommand) parentCommand;
            args.option("--filter", "filter", STRING, value -> this.filter = value,
                    "Filter by account number or description");
        }

        AccountCommand command;
        String filter;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                String normalizedFilter = filter == null ? null : filter.strip().toLowerCase(Locale.ROOT);
                List<Map<String, Object>> accounts = runtime.getAccounts().stream()
                        .filter(account -> normalizedFilter == null || normalizedFilter.isEmpty()
                                || Integer.toString(account.getNumber()).contains(normalizedFilter)
                                || Objects.toString(account.getDescription(), "")
                                        .toLowerCase(Locale.ROOT).contains(normalizedFilter))
                        .map(account -> {
                            Map<String, Object> item = new LinkedHashMap<>();
                            item.put("number", account.getNumber());
                            item.put("description", account.getDescription());
                            item.put("active", account.isActive());
                            item.put("balanceAccount", se.swedsoft.bookkeeping.calc.math.SSAccountMath
                                    .isBalanceAccount(account, year));
                            return item;
                        }).toList();
                String text = table(accounts, filter == null || filter.isBlank()
                                ? "No accounts found" : "No accounts found for \"" + filter + "\"",
                        right("Number", "number"), left("Description", "description"));
                Map<String, Object> selected = context.asMap();
                selected.put("companyName", company.getName());
                selected.put("yearFrom", year.getLocalFrom().toString());
                selected.put("yearTo", year.getLocalTo().toString());
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selected);
                result.put("filter", filter);
                result.put("accounts", accounts);
                root.output(result, text);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class TrialBalanceCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("trial-balance",
                    "Show account opening, movement, and closing balances",
                            TrialBalanceCommand::new, TrialBalanceCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        public Integer call() {
            return withReport(root, (service, context, company, year, runtime) -> {
                ReportPeriod period = reportPeriod(year, from, to);
                var report = service.trialBalance(period.from(), period.to());
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", period.from());
                result.put("to", period.to());
                result.put("rows", trialBalanceRows(report.rows()));
                result.put("openingTotal", money(report.openingTotal()));
                result.put("debitTotal", money(report.debitTotal()));
                result.put("creditTotal", money(report.creditTotal()));
                result.put("closingTotal", money(report.closingTotal()));
                result.put("difference", money(report.debitTotal().subtract(report.creditTotal())));
                result.put("selection", context);
                return result;
            }, BokfriCli::trialBalanceText);
        }
    }

    static class AccountsReceivableCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("accounts-receivable",
                    "Generate the customer accounts-receivable report",
                            AccountsReceivableCommand::new, AccountsReceivableCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--date", "date", DATE, value -> this.date = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate date;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSAccountsRecievablePrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSAccountsRecievablePrinter(company, runtime.hydrateYear(year),
                            runtime.getCustomers(), runtime.getInvoices(), runtime.getCreditInvoices(), runtime.getInpayments(), date);
                } else {
                    runtime.database().init(false);
                    printer = new SSAccountsRecievablePrinter(date);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("date", date);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created accounts-receivable PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class CustomerClaimsCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("customer-claims",
                    "Generate the outstanding customer-claims report",
                            CustomerClaimsCommand::new, CustomerClaimsCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--date", "date", DATE, value -> this.date = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate date;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSCustomerclaimPrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSCustomerclaimPrinter(company, runtime.hydrateYear(year),
                            runtime.getInvoices(), runtime.getCreditInvoices(), runtime.getInpayments(), date);
                } else {
                    runtime.database().init(false);
                    printer = new SSCustomerclaimPrinter(date);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("date", date);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created customer-claims PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class AccountsPayableCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("accounts-payable",
                    "Generate the supplier accounts-payable report",
                            AccountsPayableCommand::new, AccountsPayableCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--date", "date", DATE, value -> this.date = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate date;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSAccountsPayablePrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSAccountsPayablePrinter(company, runtime.hydrateYear(year),
                            runtime.getSuppliers(), runtime.getSupplierInvoices(), runtime.getSupplierCreditInvoices(), runtime.getOutpayments(), date);
                } else {
                    runtime.database().init(false);
                    printer = new SSAccountsPayablePrinter(date);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("date", date); result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created accounts-payable PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class SupplierDebtsCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("supplier-debts", "Generate the outstanding supplier-debts report",
                    SupplierDebtsCommand::new, SupplierDebtsCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--date", "date", DATE, value -> this.date = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate date;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSSupplierdebtPrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSSupplierdebtPrinter(company, runtime.hydrateYear(year),
                            runtime.getSupplierInvoices(), runtime.getSupplierCreditInvoices(), runtime.getOutpayments(), date);
                } else {
                    runtime.database().init(false);
                    printer = new SSSupplierdebtPrinter(date);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("date", date); result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created supplier-debts PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class CustomerRevenueCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("customer-revenue", "Generate customer revenue for a period",
                    CustomerRevenueCommand::new, CustomerRevenueCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;

        public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSCustomerRevenuePrinter printer;
                var order = Comparator.comparing(SSCustomer::getNumber, Comparator.nullsLast(String::compareTo));
                if (runtime.isNormalized()) {
                    var snapshot = runtime.customerRevenueSnapshot(year);
                    company = snapshot.company();
                    year = snapshot.year();
                    printer = new SSCustomerRevenuePrinter(company, year,
                            snapshot.customers().stream().sorted(order).toList(), snapshot.invoices(), snapshot.credits(), from, to);
                } else {
                    runtime.database().init(false);
                    var customers = new java.util.ArrayList<>(runtime.getCustomers());
                    customers.sort(order);
                    printer = new SSCustomerRevenuePrinter(customers, from, to);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", from);
                result.put("to", to);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created customer-revenue PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class ProductRevenueCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("product-revenue", "Generate product revenue for a period",
                    ProductRevenueCommand::new, ProductRevenueCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSProductRevenuePrinter printer;
                var order = Comparator.comparing(SSProduct::getNumber, Comparator.nullsLast(String::compareTo));
                if (runtime.isNormalized()) {
                    var snapshot = runtime.productRevenueSnapshot(year, false);
                    company = snapshot.company();
                    year = snapshot.year();
                    printer = new SSProductRevenuePrinter(company, year,
                            snapshot.products().stream().sorted(order).toList(), snapshot.invoices(), snapshot.credits(), from, to);
                } else {
                    runtime.database().init(false);
                    var products = new ArrayList<>(runtime.getProducts());
                    products.sort(order);
                    printer = new SSProductRevenuePrinter(products, from, to);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", from);
                result.put("to", to);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created product-revenue PDF " + pdf);
                return 0;
            } catch (Exception e) {
                throw databaseFailure(e);
            }
        }
    }

    static class SaleValuesCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("sale-values", "Generate monthly sales values",
                    SaleValuesCommand::new, SaleValuesCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSSalevaluesPrinter printer;
                if (runtime.isNormalized()) {
                    var snapshot = runtime.saleValuesSnapshot(year);
                    company = snapshot.company();
                    year = snapshot.year();
                    printer = new SSSalevaluesPrinter(company, year, snapshot.values(), from, to);
                } else {
                    runtime.database().init(false);
                    printer = new SSSalevaluesPrinter(from, to);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", from);
                result.put("to", to);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created sale-values PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class SupplierRevenueCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("supplier-revenue", "Generate supplier revenue for a period",
                    SupplierRevenueCommand::new, SupplierRevenueCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;

        public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSSupplierRevenuePrinter printer;
                var order = Comparator.comparing(SSSupplier::getNumber, Comparator.nullsLast(String::compareTo));
                if (runtime.isNormalized()) {
                    var snapshot = runtime.supplierRevenueSnapshot(year);
                    company = snapshot.company();
                    year = snapshot.year();
                    printer = new SSSupplierRevenuePrinter(company, year,
                            snapshot.suppliers().stream().sorted(order).toList(), snapshot.invoices(), snapshot.credits(), from, to);
                } else {
                    runtime.database().init(false);
                    var suppliers = new java.util.ArrayList<>(runtime.getSuppliers());
                    suppliers.sort(order);
                    printer = new SSSupplierRevenuePrinter(suppliers, from, to);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", from);
                result.put("to", to);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created supplier-revenue PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class SalesReportCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("sales-report", "Generate the sales report for a period",
                    SalesReportCommand::new, SalesReportCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            this.sorting = SSSaleReportPrinter.SortingMode.Product;
            args.option("--sort", "sorting", choices(SSSaleReportPrinter.SortingMode.values()),
                    value -> this.sorting = value);
            args.option("--descending", "descending", FLAG, value -> this.descending = value);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        SSSaleReportPrinter.SortingMode sorting;
        boolean descending;
        java.nio.file.Path output;
        boolean overwrite;

        @Override public Integer call() {
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSSaleReportPrinter printer;
                if (runtime.isNormalized()) {
                    var snapshot = runtime.productRevenueSnapshot(year, true);
                    company = snapshot.company();
                    year = snapshot.year();
                    printer = new SSSaleReportPrinter(company, year, snapshot.products(), snapshot.invoices(),
                            snapshot.credits(), snapshot.purchases(), from, to, sorting, !descending);
                } else {
                    runtime.database().init(false);
                    printer = new SSSaleReportPrinter(from, to, sorting, !descending);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", from);
                result.put("to", to);
                result.put("sorting", sorting.name());
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created sales report PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class BalanceSheetCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("balance-sheet",
                    "Show balance accounts and current result at a date",
                            BalanceSheetCommand::new, BalanceSheetCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--date", "date", DATE, value -> this.date = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI balance report as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        BokfriCli root;
        java.time.LocalDate date;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            return withReport(root, (service, context, company, year, runtime) -> {
                java.time.LocalDate selectedDate = date == null ? year.getLocalTo() : date;
                var report = service.balanceSheet(selectedDate);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("date", selectedDate);
                result.put("rows", balanceSheetRows(report.rows()));
                result.put("assets", money(report.assets()));
                result.put("liabilitiesAndEquity", money(report.liabilitiesAndEquity()));
                result.put("currentResult", money(report.currentResult()));
                result.put("difference", money(report.difference()));
                result.put("selection", context);
                if (output != null) {
                    addPdf(result, exportPdf(new SSBalancePrinter(company, year,
                            year.getLocalFrom(), selectedDate), output, overwrite));
                }
                return result;
            }, BokfriCli::balanceSheetText);
        }
    }

    static class IncomeStatementCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("income-statement",
                    "Show income, expenses, and result for a period",
                            IncomeStatementCommand::new, IncomeStatementCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI income statement as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        BokfriCli root;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            return withReport(root, (service, context, company, year, runtime) -> {
                ReportPeriod period = reportPeriod(year, from, to);
                var report = service.incomeStatement(period.from(), period.to());
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", period.from());
                result.put("to", period.to());
                result.put("rows", incomeStatementRows(report.rows()));
                result.put("result", money(report.result()));
                result.put("selection", context);
                if (output != null) {
                    SSResultPrinter printer = runtime.isNormalized()
                            ? new SSResultPrinter(company, year, period.from(), period.to(), false, false,
                                    runtime.resultReportContext(year))
                            : new SSResultPrinter(year, period.from(), period.to(), false, false);
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                return result;
            }, BokfriCli::incomeStatementText);
        }
    }

    static class GeneralLedgerCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("general-ledger",
                    "Show transactions and running balance for an account",
                            GeneralLedgerCommand::new, GeneralLedgerCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.root = (BokfriCli) parentCommand;
            args.option("--account", "account", INTEGER, value -> this.account = value, "", REQUIRED);
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI general ledger as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        BokfriCli root;
        int account;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            return withReport(root, (service, context, company, year, runtime) -> {
                ReportPeriod period = reportPeriod(year, from, to);
                var report = service.accountLedger(account, period.from(), period.to());
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("account", account);
                result.put("description", report.description());
                result.put("from", period.from());
                result.put("to", period.to());
                result.put("opening", money(report.opening()));
                result.put("rows", ledgerRows(report.rows()));
                result.put("closing", money(report.closing()));
                result.put("selection", context);
                if (output != null) {
                    SSAccount selectedAccount = year.getAccounts().stream()
                            .filter(item -> item.getNumber() == account).findFirst()
                            .orElseThrow(() -> new CliException("ACCOUNT_NOT_FOUND",
                                    "No account has number " + account));
                    addPdf(result, exportPdf(new SSMainBookPrinter(company, year, selectedAccount,
                            selectedAccount, period.from(), period.to(), null, null),
                            output, overwrite));
                }
                return result;
            }, BokfriCli::generalLedgerText);
        }
    }

    static class AccountBalanceCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("balance", "Show an account balance at a date",
                    AccountBalanceCommand::new, AccountBalanceCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (AccountCommand) parentCommand;
            args.position(0, "account", INTEGER, value -> this.account = value, "");
            args.option("--date", "date", DATE, value -> this.date = value);
        }

        AccountCommand command;
        int account;
        java.time.LocalDate date;
        public Integer call() {
            BokfriCli root = command.parent;
            return withReport(root, (service, context, company, year, runtime) -> {
                java.time.LocalDate selectedDate = date == null ? year.getLocalTo() : date;
                var report = service.accountBalance(account, selectedDate);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("account", account);
                result.put("description", report.description());
                result.put("date", selectedDate);
                result.put("balance", money(report.balance()));
                result.put("selection", context);
                return result;
            }, BokfriCli::accountBalanceText);
        }
    }

    record ReportPeriod(java.time.LocalDate from, java.time.LocalDate to) {}

    private static ReportPeriod reportPeriod(SSNewAccountingYear year, java.time.LocalDate from,
            java.time.LocalDate to) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException(
                    "Provide both --from and --to, or omit both to report the full accounting year");
        }
        return from == null ? new ReportPeriod(year.getLocalFrom(), year.getLocalTo())
                : new ReportPeriod(from, to);
    }

    @FunctionalInterface
    interface ReportOperation {
        Map<String, Object> run(FinancialReportService service, Map<String, Object> context,
                SSNewCompany company, SSNewAccountingYear year, BokfriRuntime runtime) throws Exception;
    }

    @FunctionalInterface
    interface ReportTextFormatter {
        String format(Map<String, Object> result);
    }

    private static int withReport(BokfriCli root, ReportOperation operation,
            ReportTextFormatter textFormatter) {
        ResolvedContext context = root.resolveContext(true, true);
        try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
            SSNewCompany company = runtime.selectCompany(context.companyId());
            SSNewAccountingYear year = runtime.hydrateYear(
                    runtime.selectYear(company, context.yearId()));
            FinancialReportService service = runtime.isNormalized()
                    ? FinancialReportService.withExplicitAccounts(year) : new FinancialReportService(year);
            Map<String, Object> result = operation.run(service,
                    selectedContext(context, company, year), company, year, runtime);
            root.output(result, textFormatter.format(result));
            return 0;
        } catch (IllegalArgumentException exception) {
            throw new CliException("REPORT_INVALID", exception.getMessage(), exception);
        } catch (Exception exception) {
            throw databaseFailure(exception);
        }
    }

    private static String trialBalanceText(Map<String, Object> result) {
        List<Map<String, Object>> rows = new java.util.ArrayList<>(reportMaps(result));
        Map<String, Object> total = new LinkedHashMap<>();
        total.put("description", "TOTAL");
        total.put("opening", result.get("openingTotal"));
        total.put("debit", result.get("debitTotal"));
        total.put("credit", result.get("creditTotal"));
        total.put("closing", result.get("closingTotal"));
        rows.add(total);
        return "Trial balance " + result.get("from") + " - " + result.get("to") + "\n"
                + table(rows, "No accounts found", right("Account", "account"),
                        left("Description", "description"), right("Opening", "opening"),
                        right("Debit", "debit"), right("Credit", "credit"),
                        right("Closing", "closing"))
                + "\nDifference: " + result.get("difference");
    }

    private static String balanceSheetText(Map<String, Object> result) {
        return "Balance sheet " + result.get("date") + "\n"
                + table(reportMaps(result), "No accounts found", right("Account", "account"),
                        left("Description", "description"), right("Balance", "balance"))
                + "\nAssets: " + result.get("assets")
                + "\nLiabilities and equity: " + result.get("liabilitiesAndEquity")
                + "\nCurrent result: " + result.get("currentResult")
                + "\nDifference: " + result.get("difference");
    }

    private static String incomeStatementText(Map<String, Object> result) {
        return "Income statement " + result.get("from") + " - " + result.get("to") + "\n"
                + table(reportMaps(result), "No accounts found", right("Account", "account"),
                        left("Description", "description"), right("Amount", "amount"))
                + "\nResult: " + result.get("result");
    }

    private static String generalLedgerText(Map<String, Object> result) {
        return result.get("account") + "  " + result.get("description")
                + "\nPeriod: " + result.get("from") + " - " + result.get("to")
                + "\nOpening: " + result.get("opening") + "\n"
                + table(reportMaps(result), "No transactions found",
                        right("Voucher", "voucherNumber"), left("Date", "date"),
                        left("Description", "description"), right("Debit", "debit"),
                        right("Credit", "credit"), right("Balance", "balance"))
                + "\nClosing: " + result.get("closing");
    }

    private static String accountBalanceText(Map<String, Object> result) {
        return table(List.of(result), "", right("Account", "account"),
                left("Description", "description"), left("Date", "date"),
                right("Balance", "balance"));
    }

    private static Map<String, Object> accountPlanSpreadsheetDetails(SSAccountPlan accountPlan) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", accountPlan.getId());
        result.put("name", accountPlan.getName());
        result.put("type", accountPlan.getType().toString());
        result.put("assessmentYear", accountPlan.getAssessementYear());
        result.put("accountCount", accountPlan.getAccounts().size());
        return result;
    }

    private static CliException spreadsheetFailure(String code, Exception exception) {
        if (exception instanceof CliException cliException) {
            return cliException;
        }
        if (exception instanceof java.nio.file.FileAlreadyExistsException fileExists) {
            return new CliException("OUTPUT_EXISTS",
                    "Output file already exists: " + fileExists.getFile(), exception);
        }
        return new CliException(code, exception.getMessage(), exception);
    }

    private static java.nio.file.Path exportPdf(SSPrinter printer, java.nio.file.Path output,
            boolean overwrite) throws Exception {
        ReportService reports = new ReportService();
        return reports.exportPdf(reports.render(() -> printer), output, overwrite);
    }

    private static void addPdf(Map<String, Object> result, java.nio.file.Path output)
            throws IOException {
        result.put("output", output.toString());
        result.put("bytes", Files.size(output));
    }

    private static List<SSVoucher> filteredVouchers(List<SSVoucher> vouchers,
            java.time.LocalDate from, java.time.LocalDate to, Integer limit) {
        java.util.stream.Stream<SSVoucher> filtered = vouchers.stream()
                .filter(voucher -> from == null || !voucher.getLocalDate().isBefore(from))
                .filter(voucher -> to == null || !voucher.getLocalDate().isAfter(to));
        if (limit != null) {
            filtered = filtered.limit(limit);
        }
        return filtered.toList();
    }

    private static String table(List<? extends Map<String, ?>> rows, String emptyMessage,
            CliTableFormatter.Column... columns) {
        return CliTableFormatter.format(rows, emptyMessage, columns);
    }

    static String selectionTable(List<? extends Map<String, ?>> rows, String emptyMessage,
            CliTableFormatter.Column... columns) {
        if (rows.isEmpty()) {
            return emptyMessage;
        }
        String[] lines = table(rows, emptyMessage, columns).split("\\R", -1);
        StringBuilder result = new StringBuilder("  ").append(lines[0]);
        for (int index = 0; index < rows.size(); index++) {
            result.append('\n')
                    .append(Boolean.TRUE.equals(rows.get(index).get("selected")) ? "* " : "  ")
                    .append(lines[index + 1]);
        }
        return result.toString();
    }

    private static CliTableFormatter.Column left(String heading, String key) {
        return CliTableFormatter.Column.left(heading, key);
    }

    private static CliTableFormatter.Column right(String heading, String key) {
        return CliTableFormatter.Column.right(heading, key);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> reportMaps(Map<String, Object> result) {
        return (List<Map<String, Object>>) result.get("rows");
    }

    private static List<Map<String, Object>> trialBalanceRows(
            List<FinancialReportService.TrialBalanceRow> rows) {
        return rows.stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("account", row.account());
            item.put("description", row.description());
            item.put("opening", money(row.opening()));
            item.put("debit", money(row.debit()));
            item.put("credit", money(row.credit()));
            item.put("closing", money(row.closing()));
            return item;
        }).toList();
    }

    private static List<Map<String, Object>> balanceSheetRows(
            List<FinancialReportService.BalanceSheetRow> rows) {
        return rows.stream().map(row -> Map.<String, Object>of(
                "account", row.account(), "description", row.description(),
                "balance", money(row.balance()))).toList();
    }

    private static List<Map<String, Object>> incomeStatementRows(
            List<FinancialReportService.IncomeStatementRow> rows) {
        return rows.stream().map(row -> Map.<String, Object>of(
                "account", row.account(), "description", row.description(),
                "amount", money(row.amount()))).toList();
    }

    private static List<Map<String, Object>> ledgerRows(
            List<FinancialReportService.LedgerRow> rows) {
        return rows.stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("voucherNumber", row.voucherNumber());
            item.put("date", row.date());
            item.put("description", row.description());
            item.put("debit", money(row.debit()));
            item.put("credit", money(row.credit()));
            item.put("balance", money(row.balance()));
            return item;
        }).toList();
    }

    static class OpeningBalanceCommand extends CliCommand implements Runnable{
        static CliCommandTree.Definition<?> definition() {
            return command("opening-balance", "Inspect and manage opening balances",
                    OpeningBalanceCommand::new, OpeningBalanceCommand::bindArguments,
                    OpeningBalanceShow::definition,
                    OpeningBalanceValidate::definition,
                    OpeningBalanceSet::definition,
                    OpeningBalanceCarryForward::definition,
                    CliInputSchemas.OpeningBalance::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }
        CliContext spec;public void run(){throw new CliSyntaxException(spec,"An opening-balance command is required");}}
    static class OpeningBalanceShow implements Callable<Integer>{
        static CliCommandTree.Definition<?> definition() {
            return command("show", "", OpeningBalanceShow::new, OpeningBalanceShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OpeningBalanceCommand) parentCommand;
        }
        OpeningBalanceCommand command;public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,true);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());SSNewAccountingYear y=r.selectYear(co,c.yearId());OpeningBalancePlan p=r.currentOpeningBalances(y);Map<String,Object>x=openingBalanceDetails(p);x.put("selection",selectedContext(c,co,y));root.output(x,"Opening balance\nDebit: "+money(p.debitTotal())+"\nCredit: "+money(p.creditTotal()));return 0;}catch(Exception e){throw databaseFailure(e);}}}
    abstract static class OpeningBalanceFileCommand implements Callable<Integer>{
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OpeningBalanceCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }
        OpeningBalanceCommand command;String file;abstract boolean persist();public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,true);OpeningBalanceInput in=readOpeningBalanceInput(file);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());SSNewAccountingYear y=r.selectYear(co,c.yearId());Map<Integer,java.math.BigDecimal> values=new LinkedHashMap<>();for(var row:in.getBalances()){if(values.put(row.getAccount(),row.getAmount())!=null)throw new CliException("OPENING_BALANCE_INVALID","Duplicate account: "+row.getAccount());}OpeningBalancePlan p=r.prepareOpeningBalances(y,values,persist());Map<String,Object>x=openingBalanceDetails(p);x.put("written",persist());x.put("selection",selectedContext(c,co,y));root.output(x,persist()?"Opening balance updated":"Opening balance is valid; no changes written");return 0;}catch(IllegalArgumentException e){throw new CliException("OPENING_BALANCE_INVALID",e.getMessage(),e);}catch(Exception e){throw databaseFailure(e);}}}
    static class OpeningBalanceValidate extends OpeningBalanceFileCommand{
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "", OpeningBalanceValidate::new, OpeningBalanceValidate::bindArguments);
        }
        boolean persist(){return false;}}
    static class OpeningBalanceSet extends OpeningBalanceFileCommand{
        static CliCommandTree.Definition<?> definition() {
            return command("set", "", OpeningBalanceSet::new, OpeningBalanceSet::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }
        boolean dryRun;boolean persist(){return !dryRun;}}
    static class OpeningBalanceCarryForward implements Callable<Integer>{
        static CliCommandTree.Definition<?> definition() {
            return command("carry-forward", "",
                    OpeningBalanceCarryForward::new, OpeningBalanceCarryForward::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OpeningBalanceCommand) parentCommand;
            args.option("--from-year-id", "fromYearId", INTEGER, value -> this.fromYearId = value,
                    "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
        }
        OpeningBalanceCommand command;int fromYearId;boolean commit;public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,true);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());SSNewAccountingYear to=r.selectYear(co,c.yearId());SSNewAccountingYear from=r.getYears(co).stream().filter(y->y.getId()==fromYearId).findFirst().orElseThrow(()->new CliException("YEAR_NOT_FOUND","No source year has id "+fromYearId));OpeningBalancePlan p=r.carryOpeningBalances(from,to,commit);Map<String,Object>x=openingBalanceDetails(p);x.put("fromYearId",fromYearId);x.put("toYearId",to.getId());x.put("committed",commit);x.put("selection",selectedContext(c,co,to));String adjustment=p.adjustment()==null?"":"\nAdjusted account "+p.adjustment().account()+" by "+money(p.adjustment().amount())+" to preserve balance";root.output(x,(commit?"Opening balances carried forward":"Carry-forward preview; no changes written")+adjustment);return 0;}catch(IllegalArgumentException e){throw new CliException("OPENING_BALANCE_INVALID",e.getMessage(),e);}catch(Exception e){throw databaseFailure(e);}}}

    static class BackupCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("backup", "Create, list, verify, and restore full backups",
                    BackupCommand::new, BackupCommand::bindArguments,
                    BackupCreate::definition,
                    BackupList::definition,
                    BackupVerify::definition,
                    BackupRestore::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A backup command is required");
        }
    }

    static class BackupCreate implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a full backup archive", BackupCreate::new, BackupCreate::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (BackupCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        BackupCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try {
                BackupDetails backup;
                int dataFormat;
                try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                    dataFormat = runtime.dataFormat();
                    backup = runtime.isNormalized()
                            ? runtime.backupNormalized(output, overwrite, context.dataDir())
                            : null;
                }
                if (backup == null) {
                    // Preserve the legacy clean-shutdown backup path.
                    backup = new BackupService(context.dataDir()).create(output, overwrite, dataFormat);
                }
                root.output(backupDetails(backup), "Created backup " + backup.path()
                        + " (" + backup.size() + " bytes)");
                return 0;
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                throw new CliException("OUTPUT_EXISTS",
                        "Output file already exists: " + exception.getFile(), exception);
            } catch (Exception exception) {
                throw new CliException("BACKUP_CREATE_FAILED", exception.getMessage(), exception);
            }
        }
    }

    static class BackupList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List backups created by this data directory",
                    BackupList::new, BackupList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (BackupCommand) parentCommand;
        }

        BackupCommand command;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try {
                List<BackupDetails> backups = new BackupService(context.dataDir()).list();
                List<Map<String, Object>> rows = backups.stream().map(BokfriCli::backupDetails).toList();
                String text = table(rows, "No backups found", left("Created", "createdAt"),
                        right("Size", "size"), left("Exists", "exists"), left("Path", "path"));
                root.output(Map.of("backups", rows, "count", rows.size()), text);
                return 0;
            } catch (Exception exception) {
                throw new CliException("BACKUP_LIST_FAILED", exception.getMessage(), exception);
            }
        }
    }

    static class BackupVerify implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("verify", "Verify a full backup archive", BackupVerify::new, BackupVerify::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (BackupCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--normalized-only", "normalizedOnly", FLAG, value -> this.normalizedOnly = value,
                    "Accept only format 3 without reading legacy metadata");
        }

        BackupCommand command;
        java.nio.file.Path file;
        boolean normalizedOnly;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(false, false);
            try {
                var service = new BackupService(context.dataDir());
                BackupVerification verification = normalizedOnly ? service.verifyNormalized(file) : service.verify(file);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("valid", true);
                result.put("path", verification.path().toString());
                result.put("createdAt", verification.createdAt());
                result.put("size", verification.size());
                result.put("legacy", verification.legacy());
                result.put("backupFormatVersion", verification.backupFormatVersion());
                result.put("dataFormatVersion", verification.dataFormatVersion());
                result.put("applicationVersion", verification.applicationVersion());
                result.put("entries", verification.entries());
                root.output(result, "Backup is valid: " + verification.path());
                return 0;
            } catch (Exception exception) {
                throw new CliException("BACKUP_INVALID", exception.getMessage(), exception);
            }
        }
    }

    static class BackupRestore implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("restore", "Preview or restore a full backup to a data directory",
                    BackupRestore::new, BackupRestore::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (BackupCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--target-data-dir", "targetDataDirectory", PATH,
                    value -> this.targetDataDirectory = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing target database");
            args.option("--normalized-only", "normalizedOnly", FLAG, value -> this.normalizedOnly = value,
                    "Accept only format 3 and require a new target directory");
            args.option("--commit", "commit", FLAG, value -> this.commit = value, "Perform the restore");
        }

        BackupCommand command;
        java.nio.file.Path file;
        java.nio.file.Path targetDataDirectory;
        boolean overwrite;
        boolean normalizedOnly;
        boolean commit;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            if (normalizedOnly && overwrite) {
                throw new CliException("BACKUP_RESTORE_FAILED", "--normalized-only cannot be combined with --overwrite");
            }
            ResolvedContext context = root.resolveContext(false, false);
            try {
                var service = new BackupService(context.dataDir());
                BackupRestorePlan plan = normalizedOnly
                        ? service.restoreNormalizedCopy(file, targetDataDirectory, commit)
                        : service.restore(file, targetDataDirectory, overwrite, commit);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("archive", plan.archive().toString());
                result.put("targetDataDirectory", plan.targetDataDirectory().toString());
                result.put("createdAt", plan.createdAt());
                result.put("databaseFiles", plan.databaseFiles());
                result.put("replacesExistingDatabase", plan.replacesExistingDatabase());
                result.put("committed", plan.committed());
                root.output(result, commit ? "Backup restored to " + plan.targetDataDirectory()
                        : "Backup restore preview; no changes written");
                return 0;
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                throw new CliException("BACKUP_RESTORE_TARGET_EXISTS", normalizedOnly
                        ? "Target directory already exists; choose a new directory"
                        : "Target database already exists; use --overwrite to replace it", exception);
            } catch (Exception exception) {
                throw new CliException("BACKUP_RESTORE_FAILED", exception.getMessage(), exception);
            }
        }
    }

    static class SieCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("sie", "Import and export Swedish SIE files", SieCommand::new, SieCommand::bindArguments,
                    SieExport::definition,
                    SieImport::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A SIE command is required");
        }
    }

    static class SieExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export the selected accounting year", SieExport::new, SieExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SieCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            this.type = "4E";
            args.option("--type", "type", STRING, value -> this.type = value, "SIE type: 1, 2, 3, or 4E");
            args.option("--comment", "comment", STRING, value -> this.comment = value,
                    "Optional SIE comment");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
            args.option("--allow-rounding-adjustments", "allowRoundingAdjustments", FLAG,
                    value -> this.allowRoundingAdjustments = value,
                    "Add disclosed SIE-only rounding rows when two-decimal output needs them");
        }

        SieCommand command;
        java.nio.file.Path output;
        String type;
        String comment;
        boolean overwrite;
        boolean allowRoundingAdjustments;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            SIEType sieType = parseSieType(type);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                var exported = new SieExportService().export(output, sieType, comment, overwrite,
                        allowRoundingAdjustments, runtime.isNormalized()
                                ? runtime.sieExportContext(company, year) : null);
                java.nio.file.Path file = exported.path();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", file.toString());
                result.put("size", Files.size(file));
                result.put("type", type.toUpperCase(java.util.Locale.ROOT));
                result.put("roundingAdjustments", exported.adjustments().stream().map(adjustment ->
                        Map.<String, Object>of("voucherNumber", adjustment.voucherNumber(),
                                "account", adjustment.account(),
                                "amount", money(adjustment.amount()))).toList());
                result.put("selection", selectedContext(context, company, year));
                result.put("balanceMismatches", exported.balanceMismatches().stream().map(row ->
                        Map.<String, Object>of("account", row.account(),
                                "previousClosing", money(row.previousClosing()),
                                "opening", money(row.opening()))).toList());
                StringBuilder warnings = new StringBuilder();
                for (var row : exported.balanceMismatches()) {
                    warnings.append("\nWarning: account ").append(row.account())
                            .append(" previous closing balance ").append(money(row.previousClosing()))
                            .append(" differs from opening balance ").append(money(row.opening()));
                }
                String adjustmentText = exported.adjustments().isEmpty() ? ""
                        : "\nAdded " + exported.adjustments().size()
                                + " SIE-only rounding adjustment(s)";
                root.output(result, "Created SIE export " + file + " (" + Files.size(file)
                        + " bytes)" + adjustmentText + warnings);
                return 0;
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                throw new CliException("OUTPUT_EXISTS",
                        "Output file already exists: " + exception.getFile(), exception);
            } catch (Exception exception) {
                throw new CliException("SIE_EXPORT_FAILED", exception.getMessage(), exception);
            }
        }
    }

    static class SieImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import into the selected accounting year",
                    SieImport::new, SieImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SieCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Apply the import; preview is the default");
            args.option("--vouchers-only", "vouchersOnly", FLAG, value -> this.vouchersOnly = value,
                    "Import only SIE type 4 vouchers");
            args.option("--allow-already-imported", "allowAlreadyImported", FLAG,
                    value -> this.allowAlreadyImported = value, "Allow a file marked with #FLAGGA 1");
        }

        SieCommand command;
        java.nio.file.Path file;
        boolean commit;
        boolean vouchersOnly;
        boolean allowAlreadyImported;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SieImportService service = new SieImportService(context.dataDir());
                SieImportPlan plan = service.inspect(file, vouchersOnly);
                if (plan.previouslyImported() && !allowAlreadyImported) {
                    throw new CliException("SIE_ALREADY_IMPORTED",
                            "Identical SIE content was already imported (SHA-256 " + plan.sha256() + ")");
                }
                if (commit) {
                    if (!runtime.isNormalized()) {
                        plan = service.importFile(file, vouchersOnly, allowAlreadyImported);
                    } else if (vouchersOnly) {
                        plan = service.importFile(file, true, allowAlreadyImported,
                                runtime.sieImportContext(year), runtime::addSieVouchers);
                    } else {
                        plan = service.importReplacement(file, allowAlreadyImported,
                                runtime.sieImportContext(year), runtime::replaceSieYear);
                    }
                }
                Map<String, Object> result = sieImportDetails(plan);
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (commit) {
                    result.put("voucherCountAfter", runtime.getVouchers().size());
                    result.put("accountCountAfter", runtime.getAccounts().size());
                }
                root.output(result, commit ? "SIE import completed" : "SIE import preview; no changes written");
                return 0;
            } catch (CliException exception) {
                throw exception;
            } catch (Exception exception) {
                String message = exception.getMessage() == null
                        ? exception.getClass().getSimpleName() : exception.getMessage();
                throw new CliException("SIE_IMPORT_FAILED", message, exception);
            }
        }
    }

    static class CustomerCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("customer", "Inspect and create customers",
                    CustomerCommand::new, CustomerCommand::bindArguments,
                    CustomerList::definition,
                    CustomerShow::definition,
                    CustomerSpreadsheetExport::definition,
                    CustomerSpreadsheetImport::definition,
                    CustomerValidate::definition,
                    CustomerCreate::definition,
                    CliInputSchemas.Customer::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A customer command is required");
        }
    }

    static class CustomerList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List customers", CustomerList::new, CustomerList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CustomerCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI customer list as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        CustomerCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSCustomer> listedCustomers = runtime.isNormalized()
                        ? runtime.getCustomers().stream()
                                .sorted(Comparator.comparing(SSCustomer::getNumber,
                                        Comparator.nullsLast(String::compareTo))).toList()
                        : new CustomerService(runtime.database()).list();
                List<Map<String, Object>> customers = listedCustomers.stream()
                        .map(BokfriCli::customerSummary).toList();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selectedCompanyContext(context, company));
                result.put("count", customers.size());
                result.put("customers", customers);
                if (output != null) {
                    SSCustomerListPrinter printer = runtime.isNormalized()
                            ? new SSCustomerListPrinter(company, listedCustomers)
                            : new SSCustomerListPrinter(new java.util.ArrayList<>(listedCustomers));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result, table(customers, "No customers found",
                        left("Number", "number"), left("Name", "name"), left("Email", "email")));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CustomerSpreadsheetExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export customers as Excel XLSX",
                    CustomerSpreadsheetExport::new, CustomerSpreadsheetExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CustomerCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        CustomerCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSCustomer> customers = runtime.isNormalized()
                        ? runtime.getCustomers().stream()
                                .sorted(Comparator.comparing(SSCustomer::getNumber,
                                        Comparator.nullsLast(String::compareTo))).toList()
                        : new CustomerService(runtime.database()).list();
                java.nio.file.Path exported = new CustomerSpreadsheetService()
                        .write(customers, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", exported.toString()); result.put("bytes", Files.size(exported));
                result.put("count", customers.size());
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Created customer XLSX " + exported);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("CUSTOMER_EXPORT_FAILED", exception);
            }
        }
    }

    static class CustomerSpreadsheetImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import customers from Excel XLSX",
                    CustomerSpreadsheetImport::new, CustomerSpreadsheetImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CustomerCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store valid, non-duplicate customers");
        }

        CustomerCommand command;
        java.nio.file.Path file;
        boolean apply;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (runtime.isNormalized()) {
                    var reviewed = runtime.importCustomerWorkbook(file, apply);
                    var issues = reviewed.entries().stream().filter(row -> row.error() != null)
                            .map(row -> Map.of("row", row.line(), "message", row.error())).toList();
                    if (apply && !issues.isEmpty()) {
                        throw new CliException("CUSTOMER_IMPORT_INVALID",
                                issues.size() + " imported customers failed validation", Map.of("issues", issues));
                    }
                    var result = new LinkedHashMap<String, Object>();
                    result.put("file", file.toAbsolutePath().normalize().toString());
                    result.put("count", reviewed.count());
                    result.put("newCount", reviewed.entries().size());
                    result.put("duplicateCount", reviewed.duplicates());
                    result.put("invalidCount", issues.size());
                    result.put("issues", issues);
                    result.put("applied", apply);
                    result.put("selection", selectedCompanyContext(context, company));
                    root.output(result, apply ? "Imported " + reviewed.entries().size() + " customers"
                            : "Customer import preview; no changes written");
                    return 0;
                }
                List<SSCustomer> existing = runtime.getCustomers();
                List<SSCustomer> customers = new CustomerSpreadsheetService().read(file);
                java.util.Set<String> existingNumbers = existing.stream()
                        .map(SSCustomer::getNumber).collect(java.util.stream.Collectors.toSet());
                List<SSCustomer> additions = customers.stream()
                        .filter(customer -> !existingNumbers.contains(customer.getNumber())).toList();
                List<SSCustomer> invalid = additions.stream()
                        .filter(customer -> !CustomerValidator.validate(customer, existing).valid())
                        .toList();
                if (apply && !invalid.isEmpty()) {
                    throw new CliException("CUSTOMER_IMPORT_INVALID",
                            invalid.size() + " imported customers failed validation");
                }
                if (apply) {
                    for (SSCustomer customer : additions) {
                        runtime.addCustomer(customer);
                    }
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("count", customers.size()); result.put("newCount", additions.size());
                result.put("duplicateCount", customers.size() - additions.size());
                result.put("invalidCount", invalid.size()); result.put("applied", apply);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, apply ? "Imported " + additions.size() + " customers"
                        : "Customer import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("CUSTOMER_IMPORT_FAILED", exception);
            }
        }
    }

    static class CustomerShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one customer by number", CustomerShow::new, CustomerShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CustomerCommand) parentCommand;
            args.position(0, "number", STRING, value -> this.number = value, "");
        }

        CustomerCommand command;
        String number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSCustomer customer = runtime.findCustomer(number)
                        .orElseThrow(() -> new CliException("CUSTOMER_NOT_FOUND",
                                "No customer has number " + number));
                Map<String, Object> result = customerDetails(customer);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, customer.getNumber() + "\t" + customer.getName()
                        + "\nEmail: " + customer.getEMail() + "\nVAT number: " + customer.getVATNumber());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    abstract static class CustomerOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CustomerCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Customer JSON file, or - for stdin", REQUIRED);
        }

        CustomerCommand command;
        String file;

        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            CustomerInput input = readCustomerInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSCustomer customer = toCustomer(input, runtime, company);
                CustomerValidationResult validation =
                        CustomerValidator.validate(customer, runtime.getCustomers());
                if (!validation.valid()) {
                    throw customerValidationFailure(validation);
                }
                if (runtime.isNormalized()) {
                    runtime.prepareCustomer(customer, persist());
                } else if (persist()) {
                    runtime.addCustomer(customer);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("valid", true);
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("selection", selectedCompanyContext(context, company));
                result.put("customer", customerDetails(customer));
                root.output(result, persist()
                        ? "Created customer " + customer.getNumber() + " - " + customer.getName()
                        : "Customer is valid; no changes written\n" + customer.getNumber()
                                + "\t" + customer.getName());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CustomerValidate extends CustomerOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate customer JSON without writing",
                    CustomerValidate::new, CustomerValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class CustomerCreate extends CustomerOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a customer from JSON", CustomerCreate::new, CustomerCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value,
                    "Validate and preview without writing");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class ProductCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("product", "Inspect and create products", ProductCommand::new, ProductCommand::bindArguments,
                    ProductList::definition,
                    ProductShow::definition,
                    ProductSpreadsheetExport::definition,
                    ProductSpreadsheetImport::definition,
                    ProductValidate::definition,
                    ProductCreate::definition,
                    CliInputSchemas.Product::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A product command is required");
        }
    }

    static class ProductList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List products", ProductList::new, ProductList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (ProductCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the product list as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        ProductCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                var snapshot = runtime.isNormalized() ? runtime.productExport(output != null) : null;
                if (snapshot != null) company = snapshot.company();
                var renderedCompany = snapshot == null ? null : snapshot.company();
                List<SSProduct> listedProducts = snapshot == null
                        ? new ProductService(runtime.database()).list() : snapshot.products();
                List<Map<String, Object>> products = listedProducts.stream()
                        .map(product -> productDetails(product, renderedCompany)).toList();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selectedCompanyContext(context, company));
                result.put("count", products.size()); result.put("products", products);
                if (output != null) {
                    SSProductListPrinter printer = runtime.isNormalized()
                            ? new SSProductListPrinter(company, listedProducts, snapshot.stock())
                            : new SSProductListPrinter(new java.util.ArrayList<>(listedProducts));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result,
                        table(products, "No products found", left("Number", "number"),
                                left("Description", "description"), right("Selling price", "sellingPrice")));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class ProductSpreadsheetExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export products as Excel XLSX",
                    ProductSpreadsheetExport::new, ProductSpreadsheetExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (ProductCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        ProductCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                var snapshot = runtime.isNormalized() ? runtime.productExport(true) : null;
                if (snapshot != null) company = snapshot.company();
                List<SSProduct> products = snapshot == null
                        ? new ProductService(runtime.database()).list() : snapshot.products();
                se.swedsoft.bookkeeping.data.SSStock stock = snapshot == null
                        ? new se.swedsoft.bookkeeping.data.SSStock(true) : snapshot.stock();
                java.nio.file.Path exported = new ProductSpreadsheetService().write(products,
                        stock, company, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", exported.toString()); result.put("bytes", Files.size(exported));
                result.put("count", products.size());
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created product XLSX " + exported);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("PRODUCT_EXPORT_FAILED", exception);
            }
        }
    }

    static class ProductSpreadsheetImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import products from Excel XLSX",
                    ProductSpreadsheetImport::new, ProductSpreadsheetImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (ProductCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store valid, non-duplicate products");
        }

        ProductCommand command;
        java.nio.file.Path file;
        boolean apply;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) {
                    var preview = runtime.previewArticleImport(file);
                    var rows = preview.token().rows();
                    var issues = rows.stream().filter(row -> row.error() != null)
                            .map(row -> Map.of("row", row.line(), "message", row.error())).toList();
                    if (apply && !issues.isEmpty()) {
                        throw new CliException("PRODUCT_IMPORT_INVALID",
                                issues.size() + " imported products failed validation", Map.of("issues", issues));
                    }
                    if (apply && !rows.isEmpty()) runtime.applyArticleImport(preview);
                    var result = new LinkedHashMap<String, Object>();
                    result.put("file", file.toAbsolutePath().normalize().toString());
                    result.put("count", rows.size() + preview.duplicateCount());
                    result.put("newCount", rows.size());
                    result.put("duplicateCount", preview.duplicateCount());
                    result.put("invalidCount", issues.size());
                    result.put("issues", issues);
                    result.put("applied", apply);
                    result.put("selection", selectedContext(context, company, year));
                    root.output(result, apply ? "Imported " + rows.size() + " products"
                            : "Product import preview; no changes written");
                    return 0;
                }
                runtime.database().init(false);
                List<SSProduct> existing = runtime.getProducts();
                List<SSProduct> products = new ProductSpreadsheetService().read(file, company,
                        runtime.getUnits());
                java.util.Set<String> existingNumbers = existing.stream()
                        .map(SSProduct::getNumber).collect(java.util.stream.Collectors.toSet());
                List<SSProduct> additions = products.stream()
                        .filter(product -> !existingNumbers.contains(product.getNumber())).toList();
                List<SSProduct> invalid = additions.stream()
                        .filter(product -> !ProductValidator.validate(product, existing).valid())
                        .toList();
                if (apply && !invalid.isEmpty()) {
                    throw new CliException("PRODUCT_IMPORT_INVALID",
                            invalid.size() + " imported products failed validation");
                }
                if (apply) {
                    for (SSProduct product : additions) {
                        runtime.addProduct(product);
                    }
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("count", products.size()); result.put("newCount", additions.size());
                result.put("duplicateCount", products.size() - additions.size());
                result.put("invalidCount", invalid.size()); result.put("applied", apply);
                result.put("selection", selectedContext(context, company, year));
                root.output(result, apply ? "Imported " + additions.size() + " products"
                        : "Product import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("PRODUCT_IMPORT_FAILED", exception);
            }
        }
    }

    static class ProductShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one product by number", ProductShow::new, ProductShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (ProductCommand) parentCommand;
            args.position(0, "number", STRING, value -> this.number = value, "");
        }

        ProductCommand command;
        String number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSProduct product = runtime.findProduct(number)
                        .orElseThrow(() -> new CliException("PRODUCT_NOT_FOUND",
                                "No product has number " + number));
                Map<String, Object> result = productDetails(product, runtime.isNormalized() ? company : null);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, product.getNumber() + "\t" + product.getDescription()
                        + "\nSelling price: " + product.getSellingPrice());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    abstract static class ProductOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (ProductCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Product JSON file, or - for stdin", REQUIRED);
        }

        ProductCommand command;
        String file;

        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            ProductInput input = readProductInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSProduct product = toProduct(input, runtime, company);
                ProductValidationResult validation =
                        ProductValidator.validate(runtime.isNormalized() ? new SSProduct(product) : product,
                                runtime.getProducts());
                if (!validation.valid()) {
                    throw productValidationFailure(validation);
                }
                if (runtime.isNormalized()) {
                    runtime.prepareProduct(product, persist());
                } else if (persist()) {
                    runtime.addProduct(product);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("valid", true);
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("selection", selectedContext(context, company, year));
                result.put("product", productDetails(product, runtime.isNormalized() ? company : null));
                root.output(result, persist()
                        ? "Created product " + product.getNumber() + " - " + product.getDescription()
                        : "Product is valid; no changes written\n" + product.getNumber()
                                + "\t" + product.getDescription());
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class ProductValidate extends ProductOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate product JSON without writing",
                    ProductValidate::new, ProductValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class ProductCreate extends ProductOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a product from JSON", ProductCreate::new, ProductCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value,
                    "Validate and preview without writing");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class SupplierCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("supplier", "Inspect and create suppliers",
                    SupplierCommand::new, SupplierCommand::bindArguments,
                    SupplierList::definition,
                    SupplierShow::definition,
                    SupplierSpreadsheetExport::definition,
                    SupplierSpreadsheetImport::definition,
                    SupplierValidate::definition,
                    SupplierCreate::definition,
                    CliInputSchemas.Supplier::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A supplier command is required");
        }
    }

    static class SupplierList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List suppliers", SupplierList::new, SupplierList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the supplier list as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        SupplierCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSSupplier> listedSuppliers = runtime.isNormalized()
                        ? runtime.getSuppliers().stream()
                                .sorted(Comparator.comparing(SSSupplier::getNumber,
                                        Comparator.nullsLast(String::compareTo))).toList()
                        : new SupplierService(runtime.database()).list();
                List<Map<String, Object>> suppliers = listedSuppliers.stream()
                        .map(BokfriCli::supplierDetails).toList();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selectedCompanyContext(context, company));
                result.put("count", suppliers.size());
                result.put("suppliers", suppliers);
                if (output != null) {
                    SSSupplierListPrinter printer = runtime.isNormalized()
                            ? new SSSupplierListPrinter(company, listedSuppliers)
                            : new SSSupplierListPrinter(new java.util.ArrayList<>(listedSuppliers));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result,
                        table(suppliers, "No suppliers found", left("Number", "number"),
                                left("Name", "name"), left("Email", "email")));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class SupplierSpreadsheetExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export suppliers as Excel XLSX",
                    SupplierSpreadsheetExport::new, SupplierSpreadsheetExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        SupplierCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSSupplier> suppliers = runtime.isNormalized()
                        ? runtime.getSuppliers().stream()
                                .sorted(Comparator.comparing(SSSupplier::getNumber,
                                        Comparator.nullsLast(String::compareTo))).toList()
                        : new SupplierService(runtime.database()).list();
                java.nio.file.Path exported = new SupplierSpreadsheetService()
                        .write(suppliers, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", exported.toString());
                result.put("bytes", Files.size(exported));
                result.put("count", suppliers.size());
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Created supplier XLSX " + exported);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("SUPPLIER_EXPORT_FAILED", exception);
            }
        }
    }

    static class SupplierSpreadsheetImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import suppliers from Excel XLSX",
                    SupplierSpreadsheetImport::new, SupplierSpreadsheetImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store valid, non-duplicate suppliers");
        }

        SupplierCommand command;
        java.nio.file.Path file;
        boolean apply;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (runtime.isNormalized()) {
                    var reviewed = runtime.importSupplierWorkbook(file, apply);
                    var invalid = reviewed.entries().stream().filter(entry -> entry.error() != null).toList();
                    var issues = invalid.stream().map(entry -> Map.of("row", entry.row().spreadsheetRow(),
                            "message", entry.error())).toList();
                    if (apply && !invalid.isEmpty()) {
                        throw new CliException("SUPPLIER_IMPORT_INVALID",
                                invalid.size() + " imported suppliers failed validation", Map.of("issues", issues));
                    }
                    var result = new LinkedHashMap<String, Object>();
                    result.put("file", file.toAbsolutePath().normalize().toString());
                    result.put("count", reviewed.count());
                    result.put("newCount", reviewed.entries().size());
                    result.put("duplicateCount", reviewed.duplicates());
                    result.put("invalidCount", invalid.size());
                    result.put("issues", issues);
                    result.put("applied", apply);
                    result.put("selection", selectedCompanyContext(context, company));
                    root.output(result, apply ? "Imported " + reviewed.entries().size() + " suppliers"
                            : "Supplier import preview; no changes written");
                    return 0;
                }
                List<SSSupplier> existing = runtime.getSuppliers();
                List<SSSupplier> suppliers = new SupplierSpreadsheetService().read(file);
                java.util.Set<String> existingNumbers = existing.stream()
                        .map(SSSupplier::getNumber).collect(java.util.stream.Collectors.toSet());
                List<SSSupplier> additions = suppliers.stream()
                        .filter(supplier -> !existingNumbers.contains(supplier.getNumber())).toList();
                int nextOutpaymentNumber = runtime.nextOutpaymentNumber();
                for (SSSupplier supplier : additions) {
                    supplier.setOutpaymentNumber(nextOutpaymentNumber++);
                }
                List<SSSupplier> invalid = additions.stream()
                        .filter(supplier -> !SupplierValidator.validate(supplier, existing).valid())
                        .toList();
                if (apply && !invalid.isEmpty()) {
                    throw new CliException("SUPPLIER_IMPORT_INVALID",
                            invalid.size() + " imported suppliers failed validation");
                }
                if (apply) {
                    for (SSSupplier supplier : additions) {
                        runtime.addSupplier(supplier);
                    }
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("count", suppliers.size());
                result.put("newCount", additions.size());
                result.put("duplicateCount", suppliers.size() - additions.size());
                result.put("invalidCount", invalid.size());
                result.put("applied", apply);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, apply ? "Imported " + additions.size() + " suppliers"
                        : "Supplier import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("SUPPLIER_IMPORT_FAILED", exception);
            }
        }
    }

    static class SupplierShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one supplier by number", SupplierShow::new, SupplierShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCommand) parentCommand;
            args.position(0, "number", STRING, value -> this.number = value, "");
        }

        SupplierCommand command;
        String number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSSupplier supplier = runtime.findSupplier(number)
                        .orElseThrow(() -> new CliException("SUPPLIER_NOT_FOUND",
                                "No supplier has number " + number));
                Map<String, Object> result = supplierDetails(supplier);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, supplier.getNumber() + "\t" + supplier.getName()
                        + "\nEmail: " + supplier.getEMail());
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    abstract static class SupplierOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Supplier JSON file, or - for stdin", REQUIRED);
        }

        SupplierCommand command;
        String file;
        abstract boolean persist();
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            SupplierInput input = readSupplierInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSSupplier supplier = toSupplier(input, runtime, company);
                if (runtime.isNormalized()) {
                    supplier.setOutpaymentNumber(runtime.prepareSupplier(supplier, persist()));
                } else {
                    SupplierValidationResult validation = SupplierValidator.validate(supplier, runtime.getSuppliers());
                    if (!validation.valid()) throw supplierValidationFailure(validation);
                    if (persist()) runtime.addSupplier(supplier);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("valid", true);
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("supplier", supplierDetails(supplier));
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, persist()
                        ? "Created supplier " + supplier.getNumber() + " - " + supplier.getName()
                        : "Supplier is valid; no changes written\n" + supplier.getNumber()
                                + "\t" + supplier.getName());
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class SupplierValidate extends SupplierOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate supplier JSON without writing",
                    SupplierValidate::new, SupplierValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class SupplierCreate extends SupplierOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a supplier from JSON", SupplierCreate::new, SupplierCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class SupplierInvoiceCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("supplier-invoice",
                    "Inspect, create, and book supplier invoices",
                            SupplierInvoiceCommand::new, SupplierInvoiceCommand::bindArguments,
                    SupplierInvoiceList::definition,
                    SupplierInvoiceShow::definition,
                    SupplierInvoiceJournal::definition,
                    SupplierInvoiceValidate::definition,
                    SupplierInvoiceCreate::definition,
                    CliInputSchemas.SupplierInvoice::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }
        CliContext spec;public void run(){throw new CliSyntaxException(spec,"A supplier-invoice command is required");}}
    static class SupplierInvoiceList implements Callable<Integer>{
        static CliCommandTree.Definition<?> definition() {
            return command("list", "", SupplierInvoiceList::new, SupplierInvoiceList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierInvoiceCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }
        SupplierInvoiceCommand command;java.nio.file.Path output;boolean overwrite;public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,false);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());if(!r.isNormalized())r.database().init(false);List<SSSupplierInvoice> items=r.getSupplierInvoices().stream().sorted(Comparator.comparing(SSSupplierInvoice::getNumber,Comparator.nullsLast(Integer::compareTo))).toList();List<Map<String,Object>> x=items.stream().map(i->supplierInvoiceDetails(i,r)).toList();Map<String,Object> result=new LinkedHashMap<>();result.put("selection",selectedCompanyContext(c,co));result.put("count",x.size());result.put("supplierInvoices",x);if(output!=null)addPdf(result,exportPdf(r.isNormalized()
                        ? new SSSupplierInvoiceListPrinter(r.currentCompany(), items)
                        : new SSSupplierInvoiceListPrinter(new java.util.ArrayList<>(items)),output,overwrite));root.output(result,table(x,"No supplier invoices found",right("Number","number"),left("Date","date"),left("Supplier","supplierName"),right("Total","total")));return 0;}catch(Exception e){throw databaseFailure(e);}}}
    static class SupplierInvoiceShow implements Callable<Integer>{
        static CliCommandTree.Definition<?> definition() {
            return command("show", "", SupplierInvoiceShow::new, SupplierInvoiceShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierInvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }
        SupplierInvoiceCommand command;int number;public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,false);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());if(!r.isNormalized())r.database().init(false);SSSupplierInvoice i=r.findSupplierInvoice(number).orElseThrow(()->new CliException("SUPPLIER_INVOICE_NOT_FOUND","No supplier invoice has number "+number));Map<String,Object>x=supplierInvoiceDetails(i,r);x.put("selection",selectedCompanyContext(c,co));root.output(x,"Supplier invoice "+number+"\nSupplier: "+i.getSupplierName()+"\nTotal: "+x.get("total"));return 0;}catch(Exception e){throw databaseFailure(e);}}}
    abstract static class SupplierInvoiceOperation implements Callable<Integer>{
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierInvoiceCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }
        SupplierInvoiceCommand command;
        String file;
        abstract boolean persist();

        @Override public Integer call() {
            var root = command.parent;
            var context = root.resolveContext(true, true);
            var input = readSupplierInvoiceInput(file);
            try (var runtime = root.openRuntime(context.dataDir())) {
                var company = runtime.selectCompany(context.companyId());
                var year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized() && (input.getDate().isBefore(year.getLocalFrom())
                        || input.getDate().isAfter(year.getLocalTo()))) {
                    throw new CliException("SUPPLIER_INVOICE_INVALID",
                            "Invoice date must be within the selected accounting year");
                }
                if (!runtime.isNormalized()) runtime.database().init(false);
                var invoice = toSupplierInvoice(input, runtime);
                var validation = SupplierInvoiceValidator.validate(invoice);
                if (!validation.valid()) throw supplierInvoiceValidationFailure(validation);
                var result = supplierInvoiceDetails(invoice, runtime);
                result.put("number", runtime.nextSupplierInvoiceNumber());
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("selection", selectedContext(context, company, year));
                if (persist()) {
                    runtime.addSupplierInvoice(invoice);
                    result.put("number", invoice.getNumber());
                }
                root.output(result, persist() ? "Created supplier invoice " + invoice.getNumber()
                        : "Supplier invoice is valid; no changes written");
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }
    static class SupplierInvoiceValidate extends SupplierInvoiceOperation{
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "", SupplierInvoiceValidate::new, SupplierInvoiceValidate::bindArguments);
        }
        boolean persist(){return false;}}
    static class SupplierInvoiceCreate extends SupplierInvoiceOperation{
        static CliCommandTree.Definition<?> definition() {
            return command("create", "", SupplierInvoiceCreate::new, SupplierInvoiceCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }
        boolean dryRun;boolean persist(){return !dryRun;}}
    static class SupplierInvoiceJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "", SupplierInvoiceJournal::new, SupplierInvoiceJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierInvoiceCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        SupplierInvoiceCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                var review = runtime.isNormalized() ? runtime.planSupplierJournal(false, from, to) : null;
                var normalizedPlan = review == null ? null : review.plan();
                SupplierInvoiceJournalPlan plan = normalizedPlan == null
                        ? planSupplierInvoiceJournal(runtime, from, to) : normalizedPlan.invoicePlan();
                if (plan.invoices().isEmpty()) throw new CliException("SUPPLIER_INVOICE_JOURNAL_EMPTY",
                        "No unbooked supplier invoices exist in the selected period");
                Map<String, Object> result = supplierInvoiceJournalDetails(plan, normalizedPlan == null ? null : runtime.getAccounts());
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    SSSupplierInvoicejournalPrinter printer = runtime.isNormalized()
                            ? new SSSupplierInvoicejournalPrinter(company, runtime.hydrateYear(year), plan.invoices(),
                                    plan.journalNumber(), plan.to(), runtime.getProjects(), runtime.getResultUnits())
                            : new SSSupplierInvoicejournalPrinter(new java.util.ArrayList<>(plan.invoices()),
                                    plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    if (normalizedPlan != null) {
                        result.put("voucherNumber", runtime.commitSupplierJournal(review).voucherNumber());
                    } else {
                        for (SSSupplierInvoice invoice : plan.invoices()) {
                            if (invoice.isEntered()) throw new CliException("SUPPLIER_INVOICE_JOURNAL_INVALID",
                                    "Supplier document " + invoice.getNumber() + " is already entered");
                        }
                        for (SSSupplierInvoice invoice : plan.invoices()) {
                            invoice.setEntered(); runtime.markSupplierInvoiceEntered(invoice);
                        }
                        runtime.bumpCounter("supplierinvoicejournal"); runtime.addVoucher(plan.voucher());
                        result.put("voucherNumber", plan.voucher().getNumber());
                    }
                }
                root.output(result, commit ? "Committed supplier invoice journal " + plan.journalNumber()
                        : "supplier invoice journal preview; no changes written");
                return 0;
            } catch (org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService.EmptyJournalException e) {
                throw new CliException("SUPPLIER_INVOICE_JOURNAL_EMPTY", e.getMessage(), e);
            } catch (IllegalArgumentException e) {
                throw new CliException("SUPPLIER_INVOICE_JOURNAL_INVALID", e.getMessage(), e);
            } catch (Exception e) { throw databaseFailure(e); }
        }
    }

    static class SupplierCreditInvoiceCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("supplier-credit-invoice",
                    "Credit booked supplier invoices",
                            SupplierCreditInvoiceCommand::new, SupplierCreditInvoiceCommand::bindArguments,
                    SupplierCreditInvoiceList::definition,
                    SupplierCreditInvoiceShow::definition,
                    SupplierCreditInvoiceValidate::definition,
                    SupplierCreditInvoiceCreate::definition,
                    SupplierCreditInvoiceJournal::definition,
                    CliInputSchemas.SupplierCreditInvoice::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        public void run() { throw new CliSyntaxException(spec,
                "A supplier-credit-invoice command is required"); }
    }

    static class SupplierCreditInvoiceList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "", SupplierCreditInvoiceList::new, SupplierCreditInvoiceList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCreditInvoiceCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        SupplierCreditInvoiceCommand command;
        java.nio.file.Path output; boolean overwrite; public Integer call() { BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,false);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());if(!r.isNormalized())r.database().init(false);List<SSSupplierCreditInvoice> items=r.getSupplierCreditInvoices().stream().sorted(Comparator.comparing(SSSupplierCreditInvoice::getNumber,Comparator.nullsLast(Integer::compareTo))).toList();List<Map<String,Object>> rows=items.stream().map(i->supplierCreditInvoiceDetails(i,r)).toList();Map<String,Object> result=new LinkedHashMap<>();result.put("selection",selectedCompanyContext(c,co));result.put("supplierCreditInvoices",rows);result.put("count",rows.size());if(output!=null)addPdf(result,exportPdf(r.isNormalized()
                        ? new SSSupplierCreditInvoiceListPrinter(r.currentCompany(), items)
                        : new SSSupplierCreditInvoiceListPrinter(new java.util.ArrayList<>(items)),output,overwrite));root.output(result,table(rows,"No supplier credit invoices found",right("Number","number"),left("Date","date"),left("Supplier","supplierName"),right("Total","total")));return 0;}catch(Exception e){throw databaseFailure(e);} }
    }

    static class SupplierCreditInvoiceShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "", SupplierCreditInvoiceShow::new, SupplierCreditInvoiceShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCreditInvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }

        SupplierCreditInvoiceCommand command; int number;
        public Integer call(){BokfriCli root=command.parent;ResolvedContext c=root.resolveContext(true,false);try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());if(!r.isNormalized())r.database().init(false);SSSupplierCreditInvoice invoice=r.getSupplierCreditInvoices().stream().filter(i->i.getNumber()!=null&&i.getNumber()==number).findFirst().orElseThrow(()->new CliException("SUPPLIER_CREDIT_INVOICE_NOT_FOUND","No supplier credit invoice has number "+number));Map<String,Object>x=supplierCreditInvoiceDetails(invoice,r);x.put("selection",selectedCompanyContext(c,co));root.output(x,"Supplier credit invoice "+number);return 0;}catch(Exception e){throw databaseFailure(e);} }
    }

    abstract static class SupplierCreditInvoiceOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCreditInvoiceCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }

        SupplierCreditInvoiceCommand command;
        String file;
        abstract boolean persist();
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext c = root.resolveContext(true, true);
            SupplierCreditInvoiceInput input = readSupplierCreditInvoiceInput(file);
            try (BokfriRuntime r = root.openRuntime(c.dataDir())) {
                SSNewCompany co = r.selectCompany(c.companyId());
                SSNewAccountingYear y = r.selectYear(co, c.yearId());
                SSSupplierCreditInvoice credit;
                if (r.isNormalized()) {
                    try {
                        credit = r.normalizedSupplierCredit(input.getSupplierInvoiceNumber(), input.getDate(),
                                input.getAmount(), persist());
                    } catch (IllegalArgumentException invalid) {
                        throw new CliException("SUPPLIER_CREDIT_INVOICE_INVALID", invalid.getMessage(), invalid);
                    }
                } else {
                    credit = legacyCredit(r, input);
                }
                Map<String, Object> x = supplierCreditInvoiceDetails(credit, r);
                x.put("created", persist());
                x.put("dryRun", !persist());
                x.put("selection", selectedContext(c, co, y));
                root.output(x, persist()
                        ? "Created supplier credit invoice " + credit.getNumber()
                        : "Supplier credit invoice is valid; no changes written");
                return 0;
            } catch (CliException e) {
                throw e;
            } catch (Exception e) {
                throw databaseFailure(e);
            }
        }

        private SSSupplierCreditInvoice legacyCredit(BokfriRuntime r, SupplierCreditInvoiceInput input)
                throws java.sql.SQLException {
            r.database().init(false);
            SSSupplierInvoice original = r.findSupplierInvoice(input.getSupplierInvoiceNumber())
                    .orElseThrow(() -> new CliException("SUPPLIER_INVOICE_NOT_FOUND",
                            "No supplier invoice has number "
                                    + input.getSupplierInvoiceNumber()));
            if (!original.isEntered()) {
                throw new CliException("SUPPLIER_CREDIT_INVOICE_INVALID",
                        "Original supplier invoice must be entered before crediting");
            }
            java.math.BigDecimal balance = r.supplierInvoiceBalance(original);
            if (balance.signum() <= 0) {
                throw new CliException("SUPPLIER_CREDIT_INVOICE_INVALID",
                        "Original supplier invoice has no remaining balance to credit");
            }
            if (input.getAmount() != null && (input.getAmount().signum() <= 0
                    || input.getAmount().compareTo(balance) > 0)) {
                throw new CliException("SUPPLIER_CREDIT_INVOICE_INVALID",
                        "Credit amount must be positive and not exceed supplier invoice balance");
            }
            SSSupplierCreditInvoice credit = new SSSupplierCreditInvoice(original);
            credit.setNumber(r.nextSupplierCreditInvoiceNumber());
            credit.setEntered(false);
            credit.setLocalDate(input.getDate() == null
                    ? java.time.LocalDate.now() : input.getDate());
            if (input.getAmount() != null) {
                java.math.BigDecimal total =
                        se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath
                                .getTotalSum(original);
                java.math.BigDecimal factor = input.getAmount().divide(total, 12,
                        java.math.RoundingMode.HALF_UP);
                for (SSSupplierInvoiceRow row : credit.getRows()) {
                    row.setUnitprice(row.getUnitprice().multiply(factor));
                }
                credit.setTaxSum(original.getTaxSum().multiply(factor));
                credit.setRoundingSum(original.getRoundingSum().multiply(factor));
            }
            credit.generateVoucher();
            if (persist()) {
                credit.setNumber(null);
                r.addSupplierCreditInvoice(credit);
            }
            return credit;
        }
    }

    static class SupplierCreditInvoiceValidate extends SupplierCreditInvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "",
                    SupplierCreditInvoiceValidate::new, SupplierCreditInvoiceValidate::bindArguments);
        }
        boolean persist(){return false;}}
    static class SupplierCreditInvoiceCreate extends SupplierCreditInvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "", SupplierCreditInvoiceCreate::new, SupplierCreditInvoiceCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }
        boolean dryRun;boolean persist(){return !dryRun;}}

    static class SupplierCreditInvoiceJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "",
                    SupplierCreditInvoiceJournal::new, SupplierCreditInvoiceJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (SupplierCreditInvoiceCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        SupplierCreditInvoiceCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                var review = runtime.isNormalized() ? runtime.planSupplierJournal(true, from, to) : null;
                var normalizedPlan = review == null ? null : review.plan();
                SupplierCreditInvoiceJournalPlan plan = normalizedPlan == null
                        ? planSupplierCreditInvoiceJournal(runtime, from, to) : normalizedPlan.creditPlan();
                if (plan.invoices().isEmpty()) throw new CliException("SUPPLIER_CREDIT_INVOICE_JOURNAL_EMPTY",
                        "No unbooked supplier credit invoices exist in the selected period");
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("journalNumber", plan.journalNumber());
                result.put("supplierCreditInvoiceNumbers", plan.invoices().stream()
                        .map(SSSupplierCreditInvoice::getNumber).toList());
                var totals = voucherSummary(plan.voucher(), normalizedPlan == null ? null : runtime.getAccounts());
                result.put("debitTotal", totals.get("debitTotal"));
                result.put("creditTotal", totals.get("creditTotal"));
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    SSSuppliercreditinvoicejournalPrinter printer = runtime.isNormalized()
                            ? new SSSuppliercreditinvoicejournalPrinter(company, runtime.hydrateYear(year), plan.invoices(),
                                    plan.journalNumber(), plan.to(), runtime.getProjects(), runtime.getResultUnits())
                            : new SSSuppliercreditinvoicejournalPrinter(new java.util.ArrayList<>(plan.invoices()),
                                    plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    if (normalizedPlan != null) {
                        result.put("voucherNumber", runtime.commitSupplierJournal(review).voucherNumber());
                    } else {
                        for (SSSupplierCreditInvoice invoice : plan.invoices()) {
                            if (invoice.isEntered()) throw new CliException("SUPPLIER_CREDIT_INVOICE_JOURNAL_INVALID",
                                    "Supplier document " + invoice.getNumber() + " is already entered");
                        }
                        for (SSSupplierCreditInvoice invoice : plan.invoices()) {
                            invoice.setEntered(); runtime.markSupplierCreditInvoiceEntered(invoice);
                        }
                        runtime.bumpCounter("suppliercreditinvoicejournal"); runtime.addVoucher(plan.voucher());
                        result.put("voucherNumber", plan.voucher().getNumber());
                    }
                }
                root.output(result, commit ? "Committed supplier credit invoice journal " + plan.journalNumber()
                        : "supplier credit invoice journal preview; no changes written");
                return 0;
            } catch (org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService.EmptyJournalException e) {
                throw new CliException("SUPPLIER_CREDIT_INVOICE_JOURNAL_EMPTY", e.getMessage(), e);
            } catch (IllegalArgumentException e) {
                throw new CliException("SUPPLIER_CREDIT_INVOICE_JOURNAL_INVALID", e.getMessage(), e);
            } catch (Exception e) { throw databaseFailure(e); }
        }
    }

    static class InvoiceCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("invoice", "Inspect and create customer invoices",
                    InvoiceCommand::new, InvoiceCommand::bindArguments,
                    InvoiceList::definition,
                    InvoiceShow::definition,
                    InvoicePdf::definition,
                    InvoiceReminder::definition,
                    InvoiceDeliveryNote::definition,
                    InvoicePickingList::definition,
                    InvoiceJournal::definition,
                    InvoiceValidate::definition,
                    InvoiceCreate::definition,
                    CliInputSchemas.Invoice::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "An invoice command is required");
        }
    }

    static class InvoiceList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List customer invoices", InvoiceList::new, InvoiceList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the invoice list as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        InvoiceCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                java.time.LocalDate filterFrom = from;
                java.time.LocalDate filterTo = to;
                List<SSInvoice> listedInvoices = runtime.getInvoices().stream()
                        .filter(java.util.Objects::nonNull)
                        .filter(invoice -> filterFrom == null || invoice.getLocalDate() == null
                                || !invoice.getLocalDate().isBefore(filterFrom))
                        .filter(invoice -> filterTo == null || invoice.getLocalDate() == null
                                || !invoice.getLocalDate().isAfter(filterTo))
                        .sorted(Comparator.comparing(SSInvoice::getNumber,
                                Comparator.nullsLast(Integer::compareTo)))
                        .toList();
                List<Map<String, Object>> invoices = listedInvoices.stream()
                        .map(invoice -> {
                            try {
                                return invoiceSummary(invoice, runtime);
                            } catch (java.sql.SQLException exception) {
                                throw new RuntimeException(exception);
                            }
                        }).toList();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selectedCompanyContext(context, company));
                result.put("count", invoices.size());
                result.put("invoices", invoices);
                if (output != null) {
                    SSInvoiceListPrinter printer = runtime.isNormalized()
                            ? new SSInvoiceListPrinter(company, listedInvoices)
                            : new SSInvoiceListPrinter(new java.util.ArrayList<>(listedInvoices));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result,
                        table(invoices, "No invoices found", right("Number", "number"),
                                left("Date", "date"), left("Customer", "customerName"),
                                right("Total", "total")));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoiceShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one customer invoice by number", InvoiceShow::new, InvoiceShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }

        InvoiceCommand command;
        int number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                SSInvoice invoice = runtime.getInvoices().stream()
                        .filter(java.util.Objects::nonNull)
                        .filter(candidate -> candidate.getNumber() != null
                                && candidate.getNumber() == number)
                        .findFirst()
                        .orElseThrow(() -> new CliException("INVOICE_NOT_FOUND",
                                "No invoice has number " + number));
                Map<String, Object> result = invoiceDetails(invoice, runtime);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Invoice " + invoice.getNumber() + "\nCustomer: "
                        + invoice.getCustomerName() + "\nTotal: "
                        + invoiceTotal(invoice, runtime));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoiceJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "Preview or commit an invoice journal for a period",
                    InvoiceJournal::new, InvoiceJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Persist the voucher and mark invoices entered");
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the invoice journal as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        InvoiceCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                var review = runtime.isNormalized() ? runtime.planCustomerJournal(false, from, to) : null;
                var normalizedPlan = review == null ? null : review.plan();
                InvoiceJournalPlan plan = normalizedPlan == null
                        ? planInvoiceJournal(runtime, company, from, to) : normalizedPlan.invoicePlan();
                if (plan.invoices().isEmpty()) {
                    throw new CliException("INVOICE_JOURNAL_EMPTY",
                            "No unbooked invoices exist in the selected period");
                }
                Map<String, Object> result = invoiceJournalDetails(plan, normalizedPlan);
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    SSInvoicejournalPrinter printer = runtime.isNormalized()
                            ? new SSInvoicejournalPrinter(company, runtime.hydrateYear(year), plan.invoices(),
                                    plan.journalNumber(), plan.to(), runtime.getProjects(), runtime.getResultUnits())
                            : new SSInvoicejournalPrinter(new java.util.ArrayList<>(plan.invoices()),
                                    plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    if (normalizedPlan != null) {
                        var posted = runtime.commitCustomerJournal(review);
                        result.put("voucherNumber", posted.voucherNumber());
                    } else {
                        for (SSInvoice invoice : plan.invoices()) {
                            if (invoice.isEntered()) {
                                throw new CliException("INVOICE_JOURNAL_INVALID", "Invoice "
                                        + invoice.getNumber() + " is already entered");
                            }
                        }
                        for (SSInvoice invoice : plan.invoices()) {
                            invoice.setEntered();
                            runtime.markInvoiceEntered(invoice);
                        }
                        runtime.bumpCounter("invoicejournal");
                        runtime.addVoucher(plan.voucher());
                        result.put("voucherNumber", plan.voucher().getNumber());
                    }
                }
                root.output(result, commit
                        ? "Committed invoice journal " + plan.journalNumber() + " with voucher "
                                + result.get("voucherNumber") + " for " + plan.invoices().size() + " invoices"
                        : "Invoice journal " + plan.journalNumber() + " preview\nInvoices: "
                                + plan.invoices().size() + "\nDebit: "
                                + result.get("debitTotal")
                                + "\nCredit: " + result.get("creditTotal")
                                + "\nNo changes written");
                return 0;
            } catch (org.fribok.bookkeeping.service.invoice.NormalizedCustomerJournalService.EmptyJournalException exception) {
                throw new CliException("INVOICE_JOURNAL_EMPTY", exception.getMessage(), exception);
            } catch (IllegalArgumentException exception) {
                throw new CliException("INVOICE_JOURNAL_INVALID", exception.getMessage(), exception);
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoicePdf implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("pdf", "Generate a PDF for an existing invoice", InvoicePdf::new, InvoicePdf::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "Invoice number");
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Destination PDF file", REQUIRED);
            this.language = "sv-SE";
            args.option("--language", "language", STRING, value -> this.language = value, "Invoice language");
            args.option("--ocr", "ocr", FLAG, value -> this.ocr = value, "Generate the OCR invoice variant");
            args.option("--ocr-background", "ocrBackground", FLAG, value -> this.ocrBackground = value,
                    "Include the OCR form background");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        InvoiceCommand command;
        int number;
        java.nio.file.Path output;
        String language;
        boolean ocr;
        boolean ocrBackground;
        boolean overwrite;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                SSInvoice invoice = runtime.findInvoice(number).orElseThrow(() ->
                        new CliException("INVOICE_NOT_FOUND", "No invoice has number " + number));
                java.util.Locale locale = java.util.Locale.forLanguageTag(language);
                java.nio.file.Path pdf;
                if (ocr) invoice.setOCRNumber(SSOCRNumber.getOCRNumber(invoice));
                if (runtime.isNormalized()) {
                    SSCustomer customer = runtime.findCustomer(invoice.getCustomerNr()).orElse(null);
                    List<SSProduct> products = runtime.getProducts();
                    SSPrinter printer = ocr
                            ? new SSOCRInvoicePrinter(invoice, locale, ocrBackground, company, customer, products)
                            : new SSInvoicePrinter(invoice, locale, company, customer, products);
                    pdf = exportPdf(printer, output, overwrite);
                } else if (ocr) {
                    pdf = exportPdf(new SSOCRInvoicePrinter(invoice, locale, ocrBackground), output, overwrite);
                } else {
                    pdf = new InvoiceService(runtime.database()).exportPdf(invoice, output, locale, overwrite);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("invoiceNumber", number);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("language", language);
                result.put("ocr", ocr);
                if (ocr) result.put("ocrNumber", invoice.getOCRNumber());
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Created invoice PDF " + pdf + " (" + Files.size(pdf) + " bytes)");
                return 0;
            } catch (java.nio.file.FileAlreadyExistsException exception) {
                throw new CliException("OUTPUT_EXISTS",
                        "Output file already exists: " + exception.getFile(), exception);
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoiceReminder implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("reminder", "Generate a payment reminder for an outstanding invoice",
                    InvoiceReminder::new, InvoiceReminder::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
            args.option("--date", "date", DATE, value -> this.date = value, "", REQUIRED);
            this.language = "sv-SE";
            args.option("--language", "language", STRING, value -> this.language = value);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        InvoiceCommand command;
        int number;
        java.time.LocalDate date;
        String language;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                SSInvoice invoice = runtime.findInvoice(number)
                        .orElseThrow(() -> new CliException("INVOICE_NOT_FOUND",
                                "No invoice has number " + number));
                java.math.BigDecimal balance = runtime.invoiceBalance(invoice);
                if (!invoice.isEntered()) {
                    throw new CliException("REMINDER_INVOICE_NOT_ENTERED",
                            "Invoice " + number + " must be entered before a reminder is generated");
                }
                if (balance.signum() <= 0) {
                    throw new CliException("REMINDER_INVOICE_SETTLED",
                            "Invoice " + number + " has no outstanding balance");
                }
                if (invoice.getLocalDueDate() == null || !date.isAfter(invoice.getLocalDueDate())) {
                    throw new CliException("REMINDER_INVOICE_NOT_OVERDUE",
                            "Reminder date must be after the invoice due date");
                }
                SSCustomer customer = runtime.findCustomer(invoice.getCustomerNr())
                        .orElseThrow(() -> new CliException("INVOICE_CUSTOMER_NOT_FOUND",
                                "No customer has number " + invoice.getCustomerNr()));
                java.util.Locale locale = java.util.Locale.forLanguageTag(language);
                SSReminderPrinter printer = runtime.isNormalized()
                        ? new SSReminderPrinter(List.of(invoice), customer, locale, date, company,
                                Map.of(invoice.getNumber(), balance))
                        : new SSReminderPrinter(List.of(invoice), customer, locale, date);
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("invoiceNumber", number); result.put("date", date);
                result.put("dueDate", invoice.getLocalDueDate()); result.put("balance", money(balance));
                result.put("output", pdf.toString()); result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created payment-reminder PDF " + pdf);
                return 0;
            } catch (CliException exception) { throw exception; }
            catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    abstract static class InvoiceSalesDocument implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "Invoice number");
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            this.language = "sv-SE";
            args.option("--language", "language", STRING, value -> this.language = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        InvoiceCommand command;
        int number;
        java.nio.file.Path output;
        String language;
        boolean overwrite;

        abstract SSPrinter printer(SSOrder order, java.util.Locale locale);
        abstract SSPrinter printer(SSOrder order, java.util.Locale locale, BokfriRuntime runtime)
                throws java.sql.SQLException;
        abstract String documentName();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                SSInvoice invoice = runtime.findInvoice(number)
                        .orElseThrow(() -> new CliException("INVOICE_NOT_FOUND",
                                "No invoice has number " + number));
                SSOrder order = new SSOrder(invoice);
                java.util.Locale locale = java.util.Locale.forLanguageTag(language);
                java.nio.file.Path pdf = exportPdf(runtime.isNormalized() ? printer(order, locale, runtime)
                        : printer(order, locale), output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("invoiceNumber", number);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Created " + documentName() + " PDF " + pdf);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoiceDeliveryNote extends InvoiceSalesDocument {
        static CliCommandTree.Definition<?> definition() {
            return command("delivery-note", "Generate a delivery note from an invoice",
                    InvoiceDeliveryNote::new, InvoiceDeliveryNote::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--hide-unit-price", "hideUnitPrice", FLAG, value -> this.hideUnitPrice = value,
                    "Use the delivery-note layout without prices");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean hideUnitPrice;
        @Override SSPrinter printer(SSOrder order, java.util.Locale locale) {
            order.setHideUnitprice(hideUnitPrice);
            return new SSDeliverynotePrinter(order, locale);
        }
        @Override SSPrinter printer(SSOrder order, java.util.Locale locale, BokfriRuntime runtime)
                throws java.sql.SQLException {
            order.setHideUnitprice(hideUnitPrice);
            return new SSDeliverynotePrinter(order, locale, runtime.currentCompany(),
                    runtime.findCustomer(order.getCustomerNr()).orElse(null), runtime.getProducts());
        }
        @Override String documentName() { return "delivery note"; }
    }

    static class InvoicePickingList extends InvoiceSalesDocument {
        static CliCommandTree.Definition<?> definition() {
            return command("picking-list", "Generate a picking list from an invoice",
                    InvoicePickingList::new, InvoicePickingList::bindArguments);
        }

        @Override SSPrinter printer(SSOrder order, java.util.Locale locale) {
            return new SSPickingslipPrinter(order, locale);
        }
        @Override SSPrinter printer(SSOrder order, java.util.Locale locale, BokfriRuntime runtime)
                throws java.sql.SQLException {
            return new SSPickingslipPrinter(order, locale, runtime.currentCompany(), runtime.getProducts());
        }
        @Override String documentName() { return "picking list"; }
    }

    abstract static class InvoiceOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InvoiceCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Invoice JSON file, or - for stdin", REQUIRED);
        }

        InvoiceCommand command;
        String file;

        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            InvoiceInput input = readInvoiceInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                var year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized() && (input.getDate().isBefore(year.getLocalFrom())
                        || input.getDate().isAfter(year.getLocalTo()))) {
                    throw new CliException("INVOICE_INVALID", "Invoice date must be within the selected accounting year");
                }
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                SSInvoice invoice = toInvoice(input, runtime);
                InvoiceValidationResult validation = runtime.isNormalized()
                        ? InvoiceValidator.validateWithProducts(invoice, runtime.getAccounts(), runtime.getProducts())
                        : InvoiceValidator.validate(invoice, runtime.getAccounts());
                if (!validation.valid()) {
                    throw invoiceValidationFailure(validation);
                }
                Map<String, Object> result = invoiceDetails(invoice, runtime);
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("number", runtime.nextInvoiceNumber());
                result.put("selection", selectedCompanyContext(context, company));
                if (persist()) {
                    runtime.addInvoice(invoice);
                    result.put("number", invoice.getNumber());
                }
                root.output(result, persist()
                        ? "Created invoice " + invoice.getNumber() + " for " + invoice.getCustomerName()
                        : "Invoice is valid; no changes written\nNumber: " + result.get("number")
                                + "\nTotal: " + result.get("total"));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class InvoiceValidate extends InvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate invoice JSON without writing",
                    InvoiceValidate::new, InvoiceValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class InvoiceCreate extends InvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create an unbooked customer invoice from JSON",
                    InvoiceCreate::new, InvoiceCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value,
                    "Validate and preview without writing");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class CreditInvoiceCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("credit-invoice", "Credit booked customer invoices",
                    CreditInvoiceCommand::new, CreditInvoiceCommand::bindArguments,
                    CreditInvoiceList::definition,
                    CreditInvoiceShow::definition,
                    CreditInvoicePdf::definition,
                    CreditInvoiceValidate::definition,
                    CreditInvoiceCreate::definition,
                    CreditInvoiceJournal::definition,
                    CliInputSchemas.CreditInvoice::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() { throw new CliSyntaxException(spec, "A credit-invoice command is required"); }
    }

    static class CreditInvoiceList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "", CreditInvoiceList::new, CreditInvoiceList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CreditInvoiceCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        CreditInvoiceCommand command;
        java.nio.file.Path output; boolean overwrite; public Integer call() { BokfriCli root=command.parent; ResolvedContext c=root.resolveContext(true,false); try(BokfriRuntime r=root.openRuntime(c.dataDir())){SSNewCompany co=r.selectCompany(c.companyId());if(!r.isNormalized())r.database().init(false);List<SSCreditInvoice> items=r.getCreditInvoices().stream().sorted(java.util.Comparator.comparing(SSCreditInvoice::getNumber,java.util.Comparator.nullsLast(Integer::compareTo))).toList();List<Map<String,Object>> rows=items.stream().map(i->{try{return creditInvoiceDetails(i,r);}catch(java.sql.SQLException e){throw new RuntimeException(e);}}).toList();Map<String,Object> result=new LinkedHashMap<>();result.put("selection",selectedCompanyContext(c,co));result.put("creditInvoices",rows);result.put("count",rows.size());if (output != null) {
                    SSCreditInvoiceListPrinter printer = r.isNormalized()
                            ? new SSCreditInvoiceListPrinter(co, items)
                            : new SSCreditInvoiceListPrinter(new java.util.ArrayList<>(items));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }root.output(result,table(rows,"No credit invoices found",right("Number","number"),left("Date","date"),left("Customer","customerName"),right("Total","total")));return 0;}catch(Exception e){throw databaseFailure(e);}}
    }

    static class CreditInvoiceShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "", CreditInvoiceShow::new, CreditInvoiceShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CreditInvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }

        CreditInvoiceCommand command;
        int number;

        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                SSCreditInvoice invoice = runtime.getCreditInvoices().stream()
                        .filter(credit -> Objects.equals(credit.getNumber(), number)).findFirst()
                        .orElseThrow(() -> new CliException("CREDIT_INVOICE_NOT_FOUND",
                                "No credit invoice has number " + number));
                Map<String, Object> result = creditInvoiceDetails(invoice, runtime);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Credit invoice " + number + " for invoice " + invoice.getCreditingNr());
                return 0;
            } catch (CliException exception) {
                throw exception;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class CreditInvoicePdf implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("pdf", "Generate a PDF for an existing credit invoice",
                    CreditInvoicePdf::new, CreditInvoicePdf::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CreditInvoiceCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "Credit invoice number");
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Destination PDF file", REQUIRED);
            this.language = "sv-SE";
            args.option("--language", "language", STRING, value -> this.language = value,
                    "Document language");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        CreditInvoiceCommand command;
        int number;
        java.nio.file.Path output;
        String language;
        boolean overwrite;

        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                SSCreditInvoice invoice = runtime.getCreditInvoices().stream()
                        .filter(credit -> Objects.equals(credit.getNumber(), number)).findFirst()
                        .orElseThrow(() -> new CliException("CREDIT_INVOICE_NOT_FOUND",
                                "No credit invoice has number " + number));
                Map<String, Object> result = creditInvoiceDetails(invoice, runtime);
                result.put("selection", selectedCompanyContext(context, company));
                var locale = java.util.Locale.forLanguageTag(language);
                SSCreditinvoicePrinter printer = runtime.isNormalized()
                        ? new SSCreditinvoicePrinter(invoice, locale, company,
                                runtime.findCustomer(invoice.getCustomerNr()).orElse(null),
                                invoice.getCreditingNr() == null ? null : runtime.findInvoice(invoice.getCreditingNr()).orElse(null),
                                runtime.getProducts())
                        : new SSCreditinvoicePrinter(invoice, locale);
                addPdf(result, exportPdf(printer, output, overwrite));
                root.output(result, "Created credit invoice PDF " + result.get("output"));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    abstract static class CreditInvoiceOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CreditInvoiceCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value, "", REQUIRED);
        }

        CreditInvoiceCommand command;
        String file;
        abstract boolean persist();
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext c = root.resolveContext(true, true);
            CreditInvoiceInput input = readCreditInvoiceInput(file);
            try (BokfriRuntime r = root.openRuntime(c.dataDir())) {
                SSNewCompany co = r.selectCompany(c.companyId());
                SSNewAccountingYear y = r.selectYear(co, c.yearId());
                if (!r.isNormalized()) {
                    r.database().init(false);
                }
                SSCreditInvoice credit;
                if (r.isNormalized()) {
                    try {
                        var plan = r.planCustomerCredit(input.getInvoiceNumber(), input.getDate(), input.getAmount());
                        credit = persist() ? r.commitCustomerCredit(plan) : plan.credit();
                    } catch (IllegalArgumentException invalid) {
                        throw new CliException("CREDIT_INVOICE_INVALID", invalid.getMessage(), invalid);
                    }
                } else {
                    SSInvoice original = r.findInvoice(input.getInvoiceNumber())
                            .orElseThrow(() -> new CliException("INVOICE_NOT_FOUND",
                                    "No invoice has number " + input.getInvoiceNumber()));
                    if (!original.isEntered()) {
                        throw new CliException("CREDIT_INVOICE_INVALID",
                                "Original invoice must be entered before crediting");
                    }
                    java.math.BigDecimal balance = r.invoiceBalance(original);
                    if (balance.signum() <= 0) {
                        throw new CliException("CREDIT_INVOICE_INVALID",
                                "Original invoice has no remaining balance to credit");
                    }
                    if (input.getAmount() != null && (input.getAmount().signum() <= 0
                            || input.getAmount().compareTo(balance) > 0)) {
                        throw new CliException("CREDIT_INVOICE_INVALID",
                                "Credit amount must be positive and not exceed invoice balance");
                    }
                    credit = new SSCreditInvoice(original);
                    credit.setNumber(r.nextCreditInvoiceNumber());
                    credit.setLocalDate(input.getDate() == null
                            ? java.time.LocalDate.now() : input.getDate());
                    if (input.getAmount() != null) {
                        java.math.BigDecimal total = SSSaleMath.getTotalSum(original);
                        java.math.BigDecimal factor = input.getAmount().divide(total, 12,
                                java.math.RoundingMode.HALF_UP);
                        credit.getRows().forEach(row -> row.setUnitprice(
                                row.getUnitprice().multiply(factor)));
                    }
                    // The booked voucher snapshot is generated by the journal flow; the
                    // singleton-backed generation path is unavailable in normalized mode.
                    if (!r.isNormalized()) {
                        credit.generateVoucher();
                    }
                    if (persist()) {
                        credit.setNumber(null);
                        r.addCreditInvoice(credit);
                    }
                }
                Map<String, Object> x = creditInvoiceDetails(credit, r);
                x.put("created", persist());
                x.put("dryRun", !persist());
                x.put("selection", selectedContext(c, co, y));
                root.output(x, persist()
                        ? "Created credit invoice " + credit.getNumber()
                        : "Credit invoice is valid; no changes written");
                return 0;
            } catch (CliException e) {
                throw e;
            } catch (Exception e) {
                throw databaseFailure(e);
            }
        }
    }
    static class CreditInvoiceValidate extends CreditInvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "", CreditInvoiceValidate::new, CreditInvoiceValidate::bindArguments);
        }
        boolean persist(){return false;}}
    static class CreditInvoiceCreate extends CreditInvoiceOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "", CreditInvoiceCreate::new, CreditInvoiceCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }
        boolean dryRun;boolean persist(){return !dryRun;}}

    static class CreditInvoiceJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "Preview or commit a credit-invoice journal",
                    CreditInvoiceJournal::new, CreditInvoiceJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (CreditInvoiceCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the credit-invoice journal as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        CreditInvoiceCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) runtime.database().init(false);
                var review = runtime.isNormalized() ? runtime.planCustomerJournal(true, from, to) : null;
                var normalizedPlan = review == null ? null : review.plan();
                CreditInvoiceJournalPlan plan = normalizedPlan == null
                        ? planCreditInvoiceJournal(runtime, from, to) : normalizedPlan.creditPlan();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("journalNumber", plan.journalNumber());
                result.put("from", from);
                result.put("to", to);
                result.put("creditInvoiceNumbers", plan.invoices().stream().map(SSCreditInvoice::getNumber).toList());
                result.put("invoiceCount", plan.invoices().size());
                result.put("rows", voucherRows(plan.voucher()));
                result.put("debitTotal", money(normalizedPlan == null ? voucherDebit(plan.voucher()) : normalizedPlan.debit()));
                result.put("creditTotal", money(normalizedPlan == null ? voucherCredit(plan.voucher()) : normalizedPlan.credit()));
                result.put("committed", commit);
                if (output != null) {
                    SSCreditinvoicejournalPrinter printer = runtime.isNormalized()
                            ? new SSCreditinvoicejournalPrinter(company, runtime.hydrateYear(year), plan.invoices(),
                                    plan.journalNumber(), plan.to(), runtime.getProjects(), runtime.getResultUnits())
                            : new SSCreditinvoicejournalPrinter(new java.util.ArrayList<>(plan.invoices()),
                                    plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    if (normalizedPlan != null) {
                        var posted = runtime.commitCustomerJournal(review);
                        result.put("voucherNumber", posted.voucherNumber());
                    } else {
                        for (SSCreditInvoice invoice : plan.invoices()) {
                            if (invoice.isEntered()) throw new CliException("CREDIT_INVOICE_JOURNAL_INVALID",
                                    "Credit invoice " + invoice.getNumber() + " is already entered");
                        }
                        for (SSCreditInvoice invoice : plan.invoices()) {
                            invoice.setEntered();
                            runtime.markCreditInvoiceEntered(invoice);
                        }
                        runtime.bumpCounter("creditinvoicejournal");
                        runtime.addVoucher(plan.voucher());
                        result.put("voucherNumber", plan.voucher().getNumber());
                    }
                }
                result.put("selection", selectedContext(context, company, year));
                root.output(result, commit ? "Credit invoice journal committed"
                        : "Credit invoice journal preview; no changes written");
                return 0;
            } catch (IllegalArgumentException exception) {
                throw new CliException("CREDIT_INVOICE_JOURNAL_EMPTY", exception.getMessage(), exception);
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class InpaymentCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("inpayment", "Inspect, create, and book customer inpayments",
                    InpaymentCommand::new, InpaymentCommand::bindArguments,
                    InpaymentList::definition,
                    InpaymentShow::definition,
                    InpaymentJournal::definition,
                    InpaymentPdfList::definition,
                    InpaymentValidate::definition,
                    InpaymentCreate::definition,
                    CliInputSchemas.Inpayment::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "An inpayment command is required");
        }
    }

    static class InpaymentList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List customer inpayments", InpaymentList::new, InpaymentList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InpaymentCommand) parentCommand;
        }

        InpaymentCommand command;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                List<Map<String, Object>> items = runtime.getInpayments().stream()
                        .sorted(Comparator.comparing(SSInpayment::getNumber,
                                Comparator.nullsLast(Integer::compareTo)))
                        .map(BokfriCli::inpaymentDetails).toList();
                root.output(Map.of("selection", selectedCompanyContext(context, company),
                                "count", items.size(), "inpayments", items),
                        table(items, "No inpayments found", right("Number", "number"),
                                left("Date", "date"), left("Text", "text"), right("Total", "total")));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class InpaymentPdfList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("pdf-list", "Generate the customer inpayment list as PDF",
                    InpaymentPdfList::new, InpaymentPdfList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InpaymentCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        InpaymentCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSInpaymentListPrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSInpaymentListPrinter(company, runtime.hydrateYear(year),
                            runtime.getInpayments());
                } else {
                    runtime.database().init(false);
                    printer = new SSInpaymentListPrinter();
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created inpayment-list PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class InpaymentShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one customer inpayment", InpaymentShow::new, InpaymentShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InpaymentCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }

        InpaymentCommand command;
        int number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                SSInpayment item = runtime.getInpayments().stream()
                        .filter(candidate -> candidate.getNumber() != null
                                && candidate.getNumber() == number)
                        .findFirst()
                        .orElseThrow(() -> new CliException("INPAYMENT_NOT_FOUND",
                                "No inpayment has number " + number));
                Map<String, Object> result = inpaymentDetails(item);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Inpayment " + number + "\nDate: " + item.getLocalDate()
                        + "\nText: " + item.getText() + "\nTotal: " + result.get("total"));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    abstract static class InpaymentOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InpaymentCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Inpayment JSON file, or - for stdin", REQUIRED);
        }

        InpaymentCommand command;
        String file;
        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            InpaymentInput input = readInpaymentInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) {
                    return registerNormalizedPayment(root, runtime, selectedContext(context, company, year),
                            new NormalizedPaymentRegistrationService.NumberedDraft(
                                    NormalizedPaymentRegistrationService.Direction.IN, input.getDate(),
                                    normalized(input.getText()), input.getRows().stream().map(row ->
                                            new NormalizedPaymentRegistrationService.NumberedAllocation(row.getInvoiceNumber(),
                                                    row.getAmount(), row.getCurrencyRate())).toList()), persist());
                }
                runtime.database().init(false);
                SSInpayment item = toInpayment(input, runtime);
                InpaymentValidationResult validation = InpaymentValidator.validate(item,
                        runtime.getInvoices(), invoice -> {
                            try {
                                return runtime.invoiceBalance(invoice);
                            } catch (java.sql.SQLException exception) {
                                throw new IllegalStateException(exception);
                            }
                        });
                if (!validation.valid()) { throw inpaymentValidationFailure(validation); }
                Map<String, Object> result = inpaymentDetails(item);
                result.put("number", runtime.nextInpaymentNumber());
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("selection", selectedContext(context, company, year));
                if (persist()) {
                    runtime.addInpayment(item);
                    result.put("number", item.getNumber());
                }
                root.output(result, persist()
                        ? "Created inpayment " + item.getNumber() + " - " + item.getText()
                        : "Inpayment is valid; no changes written\nNumber: " + result.get("number")
                                + "\nTotal: " + result.get("total"));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class InpaymentValidate extends InpaymentOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate inpayment JSON without writing",
                    InpaymentValidate::new, InpaymentValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class InpaymentCreate extends InpaymentOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create an unbooked customer inpayment",
                    InpaymentCreate::new, InpaymentCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class InpaymentJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "Preview or commit an inpayment journal",
                    InpaymentJournal::new, InpaymentJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (InpaymentCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the inpayment journal as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        InpaymentCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) {
                    var token = runtime.planPaymentJournal(NormalizedPaymentJournalService.Direction.IN, from, to);
                    var preview = token.journal();
                    var result = normalizedPaymentJournalDetails(preview, "inpayment");
                    result.put("committed", commit);
                    result.put("selection", selectedContext(context, company, year));
                    if (output != null) {
                        addPdf(result, exportPdf(new SSInpaymentjournalPrinter(company, runtime.hydrateYear(year),
                                token.inpaymentPrintSnapshots(), preview.journalNumber(), preview.to(),
                                runtime.getProjects(), runtime.getResultUnits()), output, overwrite));
                    }
                    if (commit) result.put("voucherNumber", runtime.commitPaymentJournal(token));
                    root.output(result, commit
                            ? "Committed inpayment journal " + preview.journalNumber() + " with voucher "
                                    + result.get("voucherNumber") + " for " + preview.payments().size() + " inpayments"
                            : "Inpayment journal " + preview.journalNumber() + " preview\nInpayments: "
                                    + preview.payments().size() + "\nNo changes written");
                    return 0;
                }
                runtime.database().init(false);
                InpaymentJournalPlan plan = planInpaymentJournal(runtime, from, to);
                if (plan.inpayments().isEmpty()) {
                    throw new CliException("INPAYMENT_JOURNAL_EMPTY",
                            "No unbooked inpayments exist in the selected period");
                }
                Map<String, Object> result = inpaymentJournalDetails(plan);
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    var printer = new SSInpaymentjournalPrinter(new ArrayList<>(plan.inpayments()), plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    for (SSInpayment item : plan.inpayments()) {
                        if (item.isEntered()) {
                            throw new CliException("INPAYMENT_JOURNAL_INVALID", "Inpayment "
                                    + item.getNumber() + " is already entered");
                        }
                    }
                    for (SSInpayment item : plan.inpayments()) {
                        item.setEntered();
                        runtime.database().updateInpayment(item);
                    }
                    runtime.bumpCounter("inpaymentjournal");
                    runtime.addVoucher(plan.voucher());
                    result.put("voucherNumber", plan.voucher().getNumber());
                }
                root.output(result, commit
                        ? "Committed inpayment journal " + plan.journalNumber() + " with voucher "
                                + result.get("voucherNumber") + " for " + plan.inpayments().size()
                                + " inpayments"
                        : "Inpayment journal " + plan.journalNumber() + " preview\nInpayments: "
                                + plan.inpayments().size() + "\nNo changes written");
                return 0;
            } catch (NormalizedPaymentJournalService.EmptyJournalException exception) {
                throw new CliException("INPAYMENT_JOURNAL_EMPTY", "No unbooked inpayments exist in the selected period", exception);
            } catch (IllegalArgumentException exception) {
                throw new CliException("INPAYMENT_JOURNAL_INVALID", exception.getMessage(), exception);
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class OutpaymentCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("outpayment", "Inspect, create, and book supplier outpayments",
                    OutpaymentCommand::new, OutpaymentCommand::bindArguments,
                    OutpaymentList::definition,
                    OutpaymentShow::definition,
                    OutpaymentJournal::definition,
                    OutpaymentPdfList::definition,
                    OutpaymentValidate::definition,
                    OutpaymentCreate::definition,
                    CliInputSchemas.Outpayment::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "An outpayment command is required");
        }
    }

    static class OutpaymentList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List supplier outpayments", OutpaymentList::new, OutpaymentList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OutpaymentCommand) parentCommand;
        }

        OutpaymentCommand command;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                List<Map<String, Object>> items = runtime.getOutpayments().stream()
                        .sorted(Comparator.comparing(SSOutpayment::getNumber,
                                Comparator.nullsLast(Integer::compareTo)))
                        .map(BokfriCli::outpaymentDetails).toList();
                root.output(Map.of("selection", selectedCompanyContext(context, company),
                                "count", items.size(), "outpayments", items),
                        table(items, "No outpayments found", right("Number", "number"),
                                left("Date", "date"), left("Text", "text"), right("Total", "total")));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class OutpaymentPdfList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("pdf-list", "Generate the supplier outpayment list as PDF",
                    OutpaymentPdfList::new, OutpaymentPdfList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OutpaymentCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        OutpaymentCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                SSOutpaymentListPrinter printer;
                if (runtime.isNormalized()) {
                    printer = new SSOutpaymentListPrinter(company, runtime.hydrateYear(year),
                            runtime.getOutpayments());
                } else {
                    runtime.database().init(false);
                    printer = new SSOutpaymentListPrinter();
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", pdf.toString()); result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created outpayment-list PDF " + pdf);
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class OutpaymentShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one supplier outpayment", OutpaymentShow::new, OutpaymentShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OutpaymentCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "");
        }

        OutpaymentCommand command;
        int number;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                SSOutpayment item = runtime.getOutpayments().stream()
                        .filter(candidate -> candidate.getNumber() != null
                                && candidate.getNumber() == number)
                        .findFirst()
                        .orElseThrow(() -> new CliException("INPAYMENT_NOT_FOUND",
                                "No outpayment has number " + number));
                Map<String, Object> result = outpaymentDetails(item);
                result.put("selection", selectedCompanyContext(context, company));
                root.output(result, "Outpayment " + number + "\nDate: " + item.getLocalDate()
                        + "\nText: " + item.getText() + "\nTotal: " + result.get("total"));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    abstract static class OutpaymentOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OutpaymentCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Outpayment JSON file, or - for stdin", REQUIRED);
        }

        OutpaymentCommand command;
        String file;
        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            OutpaymentInput input = readOutpaymentInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) {
                    return registerNormalizedPayment(root, runtime, selectedContext(context, company, year),
                            new NormalizedPaymentRegistrationService.NumberedDraft(
                                    NormalizedPaymentRegistrationService.Direction.OUT, input.getDate(),
                                    normalized(input.getText()), input.getRows().stream().map(row ->
                                            new NormalizedPaymentRegistrationService.NumberedAllocation(row.getInvoiceNumber(),
                                                    row.getAmount(), row.getCurrencyRate())).toList()), persist());
                }
                runtime.database().init(false);
                SSOutpayment item = toOutpayment(input, runtime);
                OutpaymentValidationResult validation = OutpaymentValidator.validate(item,
                        runtime.getSupplierInvoices(), invoice -> supplierInvoiceBalance(invoice,
                                runtime));
                if (!validation.valid()) { throw outpaymentValidationFailure(validation); }
                Map<String, Object> result = outpaymentDetails(item);
                result.put("number", runtime.nextOutpaymentVoucherNumber());
                result.put("dryRun", !persist());
                result.put("created", persist());
                result.put("selection", selectedContext(context, company, year));
                if (persist()) {
                    runtime.addOutpayment(item);
                    result.put("number", item.getNumber());
                }
                root.output(result, persist()
                        ? "Created outpayment " + item.getNumber() + " - " + item.getText()
                        : "Outpayment is valid; no changes written\nNumber: " + result.get("number")
                                + "\nTotal: " + result.get("total"));
                return 0;
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class OutpaymentValidate extends OutpaymentOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate outpayment JSON without writing",
                    OutpaymentValidate::new, OutpaymentValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class OutpaymentCreate extends OutpaymentOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create an unbooked supplier outpayment",
                    OutpaymentCreate::new, OutpaymentCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value);
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class OutpaymentJournal implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("journal", "Preview or commit an outpayment journal",
                    OutpaymentJournal::new, OutpaymentJournal::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OutpaymentCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--output", "output", PATH, value -> this.output = value);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        OutpaymentCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        boolean commit;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) {
                    var token = runtime.planPaymentJournal(NormalizedPaymentJournalService.Direction.OUT, from, to);
                    var preview = token.journal();
                    var result = normalizedPaymentJournalDetails(preview, "outpayment");
                    result.put("committed", commit);
                    result.put("selection", selectedContext(context, company, year));
                    if (output != null) {
                        addPdf(result, exportPdf(new SSOutpaymentjournalPrinter(company, runtime.hydrateYear(year),
                                token.outpaymentPrintSnapshots(), preview.journalNumber(), preview.to(),
                                runtime.getProjects(), runtime.getResultUnits()), output, overwrite));
                    }
                    if (commit) result.put("voucherNumber", runtime.commitPaymentJournal(token));
                    root.output(result, commit
                            ? "Committed outpayment journal " + preview.journalNumber() + " with voucher "
                                    + result.get("voucherNumber") + " for " + preview.payments().size() + " outpayments"
                            : "Outpayment journal " + preview.journalNumber() + " preview\nOutpayments: "
                                    + preview.payments().size() + "\nNo changes written");
                    return 0;
                }
                runtime.database().init(false);
                OutpaymentJournalPlan plan = planOutpaymentJournal(runtime, from, to);
                if (plan.outpayments().isEmpty()) {
                    throw new CliException("INPAYMENT_JOURNAL_EMPTY",
                            "No unbooked outpayments exist in the selected period");
                }
                Map<String, Object> result = outpaymentJournalDetails(plan);
                result.put("committed", commit);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    var printer = new SSOutpaymentjournalPrinter(new ArrayList<>(plan.outpayments()), plan.journalNumber(), plan.to());
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                if (commit) {
                    for (SSOutpayment item : plan.outpayments()) {
                        if (item.isEntered()) {
                            throw new CliException("INPAYMENT_JOURNAL_INVALID", "Outpayment "
                                    + item.getNumber() + " is already entered");
                        }
                    }
                    for (SSOutpayment item : plan.outpayments()) {
                        item.setEntered();
                        runtime.database().updateOutpayment(item);
                    }
                    runtime.bumpCounter("outpaymentjournal");
                    runtime.addVoucher(plan.voucher());
                    result.put("voucherNumber", plan.voucher().getNumber());
                }
                root.output(result, commit
                        ? "Committed outpayment journal " + plan.journalNumber() + " with voucher "
                                + result.get("voucherNumber") + " for " + plan.outpayments().size()
                                + " outpayments"
                        : "Outpayment journal " + plan.journalNumber() + " preview\nOutpayments: "
                                + plan.outpayments().size() + "\nNo changes written");
                return 0;
            } catch (NormalizedPaymentJournalService.EmptyJournalException exception) {
                throw new CliException("INPAYMENT_JOURNAL_EMPTY", "No unbooked outpayments exist in the selected period", exception);
            } catch (IllegalArgumentException exception) {
                throw new CliException("INPAYMENT_JOURNAL_INVALID", exception.getMessage(), exception);
            } catch (Exception exception) { throw databaseFailure(exception); }
        }
    }

    static class VatCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("vat", "Calculate and settle VAT", VatCommand::new, VatCommand::bindArguments,
                    VatReportCommand::definition,
                    VatControlCommand::definition,
                    VatSettle::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        public void run() {
            throw new CliSyntaxException(spec, "A VAT command is required");
        }
    }

    abstract static class VatPeriodCommand implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VatCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
        }

        VatCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        BokfriCli root() { return command.parent; }
    }

    static class VatReportCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("report", "Calculate VAT for a period or the selected accounting year",
                    VatReportCommand::new, VatReportCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VatCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the VAT report as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        VatCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        java.nio.file.Path output;
        boolean overwrite;

        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            if ((from == null) != (to == null)) {
                throw new CliException("VAT_REPORT_PERIOD_INVALID",
                        "Provide both --from and --to, or omit both to report the full accounting year");
            }
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                java.time.LocalDate selectedFrom = from == null ? year.getLocalFrom() : from;
                java.time.LocalDate selectedTo = to == null ? year.getLocalTo() : to;
                if (selectedFrom.isBefore(year.getLocalFrom()) || selectedTo.isAfter(year.getLocalTo())) {
                    throw new CliException("VAT_REPORT_PERIOD_INVALID",
                            "VAT report period must be within the selected accounting year "
                                    + year.getLocalFrom() + " - " + year.getLocalTo());
                }
                var report = runtime.vatService(year).report(selectedFrom, selectedTo);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", selectedFrom);
                result.put("to", selectedTo);
                result.put("boxes", vatBoxes(report.boxes()));
                result.put("vatToPayOrRefund", money(report.vatToPayOrRefund()));
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    SSVATReport2015Printer printer = runtime.isNormalized()
                            ? new SSVATReport2015Printer(company, runtime.hydrateYear(year),
                                    selectedFrom, selectedTo, 1)
                            : new SSVATReport2015Printer(year, selectedFrom, selectedTo, 1);
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result, "VAT report " + selectedFrom + " - " + selectedTo
                        + "\nVAT to pay/refund: " + report.vatToPayOrRefund());
                return 0;
            } catch (CliException exception) {
                throw exception;
            } catch (IllegalArgumentException exception) {
                throw new CliException("VAT_REPORT_PERIOD_INVALID", exception.getMessage(), exception);
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class VatControlCommand implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("control", "Generate the VAT control report",
                    VatControlCommand::new, VatControlCommand::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VatCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value);
            args.option("--to", "to", DATE, value -> this.to = value);
            this.startVoucher = 1;
            args.option("--start-voucher", "startVoucher", INTEGER, value -> this.startVoucher = value);
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        VatCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        int startVoucher;
        java.nio.file.Path output;
        boolean overwrite;
        public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                java.time.LocalDate selectedFrom = from == null ? year.getLocalFrom() : from;
                java.time.LocalDate selectedTo = to == null ? year.getLocalTo() : to;
                if ((from == null) != (to == null)) {
                    throw new CliException("VAT_CONTROL_PERIOD_INVALID",
                            "Provide both --from and --to, or omit both");
                }
                SSVATControl2015Printer printer;
                if (runtime.isNormalized()) {
                    printer = new SSVATControl2015Printer(company, runtime.hydrateYear(year),
                            selectedFrom, selectedTo, startVoucher);
                } else {
                    runtime.database().init(false);
                    printer = new SSVATControl2015Printer(year, selectedFrom, selectedTo, startVoucher);
                }
                java.nio.file.Path pdf = exportPdf(printer, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("from", selectedFrom);
                result.put("to", selectedTo);
                result.put("startVoucher", startVoucher);
                result.put("output", pdf.toString());
                result.put("bytes", Files.size(pdf));
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created VAT control PDF " + pdf);
                return 0;
            } catch (CliException exception) {
                throw exception;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class VatSettle extends VatPeriodCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("settle", "", VatSettle::new, VatSettle::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--commit", "commit", FLAG, value -> this.commit = value);
            args.option("--reviewed", "reviewed", FLAG, value -> this.reviewed = value,
                    "Use the guarded format 3 settlement workflow");
            args.option("--review-id", "reviewId", STRING, value -> this.reviewId = value,
                    "Exact review ID from an earlier guarded preview");
            args.option("--actor", "actor", STRING, value -> this.actor = value, "Posting operator");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean commit;
        boolean reviewed;
        String reviewId;
        String actor;
        public Integer call() {
            BokfriCli root = root();
            ResolvedContext c = root.resolveContext(true, true);
            if (reviewed) return reviewedSettlement(root, c);
            if (reviewId != null || actor != null) {
                throw new CliException("VAT_SETTLEMENT_REVIEW_REQUIRED", "Use --reviewed with --review-id or --actor");
            }
            try (BokfriRuntime r = root.openRuntime(c.dataDir())) {
                SSNewCompany co = r.selectCompany(c.companyId());
                SSNewAccountingYear y = r.selectYear(co, c.yearId());
                VatService s = r.vatService(y);
                VatSettlementPlan p = s.plan(from, to);
                Map<String, Object> x = vatSettlementDetails(p, r.isNormalized() ? y.getAccounts() : null);
                x.put("committed", commit);
                x.put("selection", selectedContext(c, co, y));
                if (commit) x.put("voucherNumber", s.commit(p).voucherNumber());
                root.output(x, commit ? "Committed VAT settlement voucher " + x.get("voucherNumber")
                        : "VAT settlement preview; no changes written");
                return 0;
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new CliException("VAT_SETTLEMENT_INVALID", e.getMessage(), e);
            } catch (Exception e) {
                throw databaseFailure(e);
            }
        }
        private int reviewedSettlement(BokfriCli root, ResolvedContext context) {
            if (commit && (reviewId == null || actor == null || actor.isBlank())) {
                throw new CliException("VAT_SETTLEMENT_REVIEW_REQUIRED", "Provide the preview's --review-id and an --actor");
            }
            try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                    .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                var selection = owner.select(context.companyId(), context.yearId());
                var reports = selection.reports();
                var review = reports.vatSettlementReview(from, to);
                var result = new LinkedHashMap<String, Object>();
                result.put("selection", context.asMap());
                result.put("reviewId", review.reviewId());
                result.put("proposal", review.preview());
                result.put("historyFindings", reports.inspectApprovedVatHistory(review).findings());
                result.put("committed", commit);
                if (commit) {
                    if (!review.reviewId().equals(reviewId)) {
                        throw new CliException("VAT_SETTLEMENT_REVIEW_CHANGED", "Settlement sources changed; generate a new preview");
                    }
                    result.put("voucherNumber", selection.postVatSettlement(review, actor));
                }
                root.output(result, commit ? "Posted VAT settlement voucher " + result.get("voucherNumber")
                        : "VAT settlement review " + review.reviewId() + "\n" + jsonMapper().writeValueAsString(result));
                return 0;
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    static class VoucherCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("voucher", "Inspect, validate, and create manual vouchers",
                    VoucherCommand::new, VoucherCommand::bindArguments,
                    VoucherList::definition,
                    VoucherShow::definition,
                    VoucherSpreadsheetExport::definition,
                    VoucherSpreadsheetImport::definition,
                    VoucherValidate::definition,
                    VoucherCreate::definition,
                    VoucherCorrect::definition,
                    CliInputSchemas.Voucher::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec, "A voucher command is required");
        }
    }

    static class VoucherList implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List vouchers in the selected accounting year",
                    VoucherList::new, VoucherList::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.option("--from", "from", DATE, value -> this.from = value,
                    "Only vouchers on or after this date");
            args.option("--to", "to", DATE, value -> this.to = value, "Only vouchers on or before this date");
            args.option("--limit", "limit", INTEGER, value -> this.limit = value,
                    "Maximum results; by default all are returned");
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI voucher list as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        VoucherCommand command;
        java.time.LocalDate from;
        java.time.LocalDate to;
        Integer limit;
        java.nio.file.Path output;
        boolean overwrite;

        @Override public Integer call() {
            if (limit != null && limit < 1) {
                throw new CliException("LIMIT_INVALID", "--limit must be at least 1");
            }
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                VoucherService service = runtime.isNormalized() ? null : new VoucherService(runtime.database());
                if (runtime.isNormalized()) runtime.hydrateYear(year);
                List<SSAccount> accounts = runtime.isNormalized() ? year.getAccounts() : null;
                List<SSVoucher> listed = runtime.isNormalized()
                        ? year.getVouchers().stream()
                                .sorted(Comparator.comparingInt(SSVoucher::getNumber)).toList()
                        : service.list();
                java.util.stream.Stream<SSVoucher> filtered = listed.stream()
                        .filter(voucher -> from == null || !voucher.getLocalDate().isBefore(from))
                        .filter(voucher -> to == null || !voucher.getLocalDate().isAfter(to));
                if (limit != null) {
                    filtered = filtered.limit(limit);
                }
                List<Map<String, Object>> vouchers = filtered.map(voucher -> voucherSummary(voucher, accounts)).toList();
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("selection", selectedContext(context, company, year));
                result.put("count", vouchers.size());
                result.put("vouchers", vouchers);
                if (output != null) {
                    List<SSVoucher> selectedVouchers = filteredVouchers(listed, from, to, limit);
                    SSVoucherListPrinter printer = runtime.isNormalized()
                            ? new SSVoucherListPrinter(new ArrayList<>(selectedVouchers), company, year)
                            : new SSVoucherListPrinter(new ArrayList<>(selectedVouchers));
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                String text = table(vouchers, "No vouchers found", right("Number", "number"),
                        left("Date", "date"), left("Description", "description"),
                        right("Debit", "debitTotal"), right("Credit", "creditTotal"));
                root.output(result, text);
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class VoucherSpreadsheetExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export vouchers as Excel XLSX",
                    VoucherSpreadsheetExport::new, VoucherSpreadsheetExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        VoucherCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                List<SSVoucher> vouchers = runtime.isNormalized()
                        ? runtime.getVouchers()
                        : new VoucherService(runtime.database()).list();
                java.nio.file.Path exported = new VoucherSpreadsheetService()
                        .write(vouchers, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", exported.toString());
                result.put("bytes", Files.size(exported));
                result.put("count", vouchers.size());
                result.put("selection", selectedContext(context, company, year));
                root.output(result, "Created voucher XLSX " + exported);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("VOUCHER_EXPORT_FAILED", exception);
            }
        }
    }

    static class VoucherSpreadsheetImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import vouchers from Excel XLSX",
                    VoucherSpreadsheetImport::new, VoucherSpreadsheetImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store valid, non-duplicate vouchers");
        }

        VoucherCommand command;
        java.nio.file.Path file;
        boolean apply;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                // Legacy loads shared lookup lists into the singleton so voucher-row
                // accounts resolve lazily; normalized mode resolves them explicitly below.
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                List<SSVoucher> vouchers = new VoucherSpreadsheetService().read(file);
                var catalogue = runtime.isNormalized() ? VoucherCatalogue.load(runtime) : null;
                java.util.Set<Integer> existingNumbers = runtime.getVouchers().stream()
                        .map(SSVoucher::getNumber).collect(java.util.stream.Collectors.toSet());
                List<SSVoucher> additions = vouchers.stream()
                        .filter(voucher -> !existingNumbers.contains(voucher.getNumber())).toList();
                List<SSVoucher> invalid = additions.stream()
                        .filter(voucher -> !validateVoucher(voucher, year, catalogue).valid())
                        .toList();
                if (apply && !invalid.isEmpty()) {
                    throw new CliException("VOUCHER_IMPORT_INVALID",
                            invalid.size() + " imported vouchers failed validation");
                }
                if (apply) {
                    if (runtime.isNormalized()) {
                        runtime.addSpreadsheetVouchers(additions);
                    } else {
                        for (SSVoucher voucher : additions) runtime.addVoucher(voucher);
                    }
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("count", vouchers.size());
                result.put("newCount", additions.size());
                result.put("duplicateCount", vouchers.size() - additions.size());
                result.put("invalidCount", invalid.size());
                result.put("applied", apply);
                result.put("selection", selectedContext(context, company, year));
                root.output(result, apply ? "Imported " + additions.size() + " vouchers"
                        : "Voucher import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("VOUCHER_IMPORT_FAILED", exception);
            }
        }
    }

    static class VoucherShow implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show", "Show one voucher by number", VoucherShow::new, VoucherShow::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "Voucher number");
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Write the GUI voucher as PDF");
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value,
                    "Replace an existing output file");
        }

        VoucherCommand command;
        int number;
        java.nio.file.Path output;
        boolean overwrite;

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (runtime.isNormalized()) runtime.hydrateYear(year);
                List<SSAccount> accounts = runtime.isNormalized() ? year.getAccounts() : null;
                List<SSVoucher> vouchers = runtime.isNormalized() ? year.getVouchers() : runtime.getVouchers();
                SSVoucher voucher = vouchers.stream().filter(candidate -> candidate.getNumber() == number)
                        .findFirst().orElseThrow(() ->
                                new CliException("VOUCHER_NOT_FOUND", "No voucher has number " + number));
                Map<String, Object> result = voucherDetails(voucher, accounts);
                result.put("selection", selectedContext(context, company, year));
                if (output != null) {
                    String title = se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle()
                            .getString("voucherreport.title");
                    SSPrinter printer = runtime.isNormalized()
                            ? new SSVoucherPrinter(voucher, title, company, year,
                                    runtime.getProjects(), runtime.getResultUnits())
                            : new SSVoucherPrinter(voucher, title);
                    addPdf(result, exportPdf(printer, output, overwrite));
                }
                root.output(result, voucherDetailsText(voucher, accounts));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class VoucherCorrect implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("correct",
                    "Preview or explicitly post a linked correction of a standalone format 3 voucher",
                            VoucherCorrect::new, VoucherCorrect::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.position(0, "number", INTEGER, value -> this.number = value, "Original voucher number in the selected year");
            args.option("--date", "date", STRING, value -> this.date = value,
                    "Correction date (YYYY-MM-DD)", REQUIRED);
            args.option("--reason", "reason", STRING, value -> this.reason = value,
                    "Reason stored on the correction", REQUIRED);
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Voucher JSON with adjustment rows; omit for an exact reversal");
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value, "Preview only (default)");
            args.option("--commit", "commit", FLAG, value -> this.commit = value,
                    "Explicitly post the linked correction");
        }

        VoucherCommand command;
        int number;
        String date;
        String reason;
        String file;
        boolean dryRun;
        boolean commit;

        @Override public Integer call() {
            if (commit && dryRun) throw new CliException("CORRECTION_MODE_CONFLICT", "Choose --commit or --dry-run, not both");
            if (reason.isBlank()) throw new CliException("CORRECTION_REASON_REQUIRED", "Enter a nonblank correction reason");
            final java.time.LocalDate postingDate;
            try {
                postingDate = java.time.LocalDate.parse(date);
            } catch (java.time.format.DateTimeParseException invalid) {
                throw new CliException("CORRECTION_DATE_INVALID", "Expected a date in YYYY-MM-DD format");
            }
            var adjustment = file == null ? null : readVoucherInput(file);
            if (adjustment != null && (!postingDate.equals(adjustment.getDate())
                    || !reason.equals(adjustment.getDescription()))) {
                throw new CliException("CORRECTION_INPUT_MISMATCH", "Voucher JSON date and description must match --date and --reason");
            }
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            try {
                try (var owner = org.fribok.bookkeeping.application.NormalizedFileApplication
                        .openExisting(context.dataDir(), java.time.Clock.systemUTC())) {
                    var selection = owner.select(context.companyId(), context.yearId());
                    long originalId = selection.voucherRegister().byNumber(number).id();
                    var commands = selection.vouchers();
                    var preview = adjustment == null ? commands.previewReversal(originalId, postingDate, reason)
                            : commands.previewAdjustment(originalId,
                                    new NormalizedManualVoucherCommands.Draft(
                                            postingDate, reason, adjustment.getRows().stream().map(row ->
                                                    new NormalizedManualVoucherCommands.Row(
                                                            row.getAccount(), row.getDebit(), row.getCredit(),
                                                            row.getProject(), row.getResultUnit())).toList()));
                    var net = new java.util.TreeMap<Integer, BigDecimal>();
                    for (var row : preview.draft().rows()) {
                        var debit = row.debit() == null ? BigDecimal.ZERO : row.debit();
                        var credit = row.credit() == null ? BigDecimal.ZERO : row.credit();
                        net.merge(row.account(), debit.subtract(credit), BigDecimal::add);
                    }
                    int target = commit ? commands.postReversal(preview) : preview.number();
                    var result = new LinkedHashMap<String, Object>();
                    result.put("companyId", context.companyId());
                    result.put("yearId", context.yearId());
                    result.put("original", preview.source());
                    result.put(adjustment == null ? "reversal" : "adjustment", preview.draft());
                    result.put("netDebitByAccount", net);
                    result.put("number", target);
                    result.put("posted", commit);
                    String label = adjustment == null ? "reversal" : "adjustment";
                    root.output(result, commit ? "Posted linked " + label + " " + target
                            : "Preview of linked " + label + " for voucher " + number
                                    + "; use --format json for rows and net effect");
                    return 0;
                }
            } catch (Exception failure) {
                throw databaseFailure(failure);
            }
        }
    }

    abstract static class VoucherOperation implements Callable<Integer> {
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherCommand) parentCommand;
            args.option("--file", "file", STRING, value -> this.file = value,
                    "Voucher JSON file, or - for stdin", REQUIRED);
        }

        VoucherCommand command;
        String file;

        abstract boolean persist();

        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, true);
            VoucherInput input = readVoucherInput(file);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                SSNewAccountingYear year = runtime.selectYear(company, context.yearId());
                if (!runtime.isNormalized()) {
                    runtime.database().init(false);
                }
                var catalogue = VoucherCatalogue.load(runtime);
                SSVoucher voucher = toVoucher(input, catalogue);
                VoucherValidationResult validation = validateVoucher(voucher, year,
                        runtime.isNormalized() ? catalogue : null);
                if (!validation.valid()) {
                    throw validationFailure(validation);
                }
                int number;
                if (runtime.isNormalized()) {
                    var draft = new NormalizedManualVoucherCommands.Draft(input.getDate(), input.getDescription(),
                            input.getRows().stream().map(row -> new NormalizedManualVoucherCommands.Row(
                                    row.getAccount(), row.getDebit(), row.getCredit(), row.getProject(),
                                    row.getResultUnit())).toList());
                    number = runtime.prepareManualVoucher(draft, persist());
                } else {
                    number = runtime.nextVoucherNumber();
                    if (persist()) {
                        runtime.addVoucher(voucher);
                        number = voucher.getNumber();
                    }
                }
                Map<String, Object> result = voucherResult(context, company, year, voucher,
                        validation, persist(), number);
                if (persist()) result.put("created", true);
                root.output(result, voucherText(result, validation));
                return 0;
            } catch (Exception exception) {
                throw databaseFailure(exception);
            }
        }
    }

    static class VoucherValidate extends VoucherOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("validate", "Validate a voucher JSON file without writing",
                    VoucherValidate::new, VoucherValidate::bindArguments);
        }

        @Override boolean persist() { return false; }
    }

    static class VoucherCreate extends VoucherOperation {
        static CliCommandTree.Definition<?> definition() {
            return command("create", "Create a validated manual voucher",
                    VoucherCreate::new, VoucherCreate::bindArguments);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            args.option("--dry-run", "dryRun", FLAG, value -> this.dryRun = value,
                    "Validate and preview without writing");
            super.bindArguments(args, parentCommand, cliContext);
        }

        boolean dryRun;
        @Override boolean persist() { return !dryRun; }
    }

    static class VoucherTemplateCommand extends CliCommand implements Runnable {
        static CliCommandTree.Definition<?> definition() {
            return command("voucher-template", "Exchange voucher templates",
                    VoucherTemplateCommand::new, VoucherTemplateCommand::bindArguments,
                    VoucherTemplateExport::definition,
                    VoucherTemplateImport::definition);
        }

        @Override
        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.spec = cliContext;
            super.bindArguments(args, parentCommand, cliContext);
        }

        CliContext spec;
        @Override public void run() {
            throw new CliSyntaxException(spec,
                    "A voucher-template command is required");
        }
    }

    static class VoucherTemplateExport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("export", "Export voucher templates as Excel XLSX",
                    VoucherTemplateExport::new, VoucherTemplateExport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherTemplateCommand) parentCommand;
            args.option("--output", "output", PATH, value -> this.output = value, "", REQUIRED);
            args.option("--overwrite", "overwrite", FLAG, value -> this.overwrite = value);
        }

        VoucherTemplateCommand command;
        java.nio.file.Path output;
        boolean overwrite;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSVoucherTemplate> templates = runtime.getVoucherTemplates();
                java.nio.file.Path exported = new VoucherTemplateSpreadsheetService()
                        .write(templates, output, overwrite);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("output", exported.toString());
                result.put("bytes", Files.size(exported));
                result.put("count", templates.size());
                result.put("companyId", company.getId());
                root.output(result, "Created voucher-template XLSX " + exported);
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("VOUCHER_TEMPLATE_EXPORT_FAILED", exception);
            }
        }
    }

    static class VoucherTemplateImport implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("import", "Preview or import voucher templates from Excel XLSX",
                    VoucherTemplateImport::new, VoucherTemplateImport::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (VoucherTemplateCommand) parentCommand;
            args.option("--file", "file", PATH, value -> this.file = value, "", REQUIRED);
            args.option("--apply", "apply", FLAG, value -> this.apply = value,
                    "Store non-duplicate voucher templates");
        }

        VoucherTemplateCommand command;
        java.nio.file.Path file;
        boolean apply;
        @Override public Integer call() {
            BokfriCli root = command.parent;
            ResolvedContext context = root.resolveContext(true, false);
            try (BokfriRuntime runtime = root.openRuntime(context.dataDir())) {
                SSNewCompany company = runtime.selectCompany(context.companyId());
                List<SSVoucherTemplate> templates = new VoucherTemplateSpreadsheetService().read(file);
                int newCount;
                if (runtime.isNormalized()) {
                    newCount = runtime.importVoucherTemplates(templates, apply).additions();
                } else {
                    var existingNames = runtime.getVoucherTemplates().stream()
                            .map(SSVoucherTemplate::getDescription).collect(java.util.stream.Collectors.toSet());
                    var additions = templates.stream()
                            .filter(template -> !existingNames.contains(template.getDescription())).toList();
                    if (apply) for (var template : additions) runtime.addVoucherTemplate(template);
                    newCount = additions.size();
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("file", file.toAbsolutePath().normalize().toString());
                result.put("count", templates.size());
                result.put("newCount", newCount);
                result.put("duplicateCount", templates.size() - newCount);
                result.put("applied", apply);
                result.put("companyId", company.getId());
                root.output(result, apply ? "Imported " + newCount + " voucher templates"
                        : "Voucher-template import preview; no changes written");
                return 0;
            } catch (Exception exception) {
                throw spreadsheetFailure("VOUCHER_TEMPLATE_IMPORT_FAILED", exception);
            }
        }
    }

    private static OutpaymentInput readOutpaymentInput(String file) {
        try {
            OutpaymentInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, OutpaymentInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), OutpaymentInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported outpayment schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) { throw exception; }
        catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read outpayment JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSOutpayment toOutpayment(OutpaymentInput input, BokfriRuntime runtime)
            throws java.sql.SQLException {
        SSOutpayment item = new SSOutpayment();
        item.setLocalDate(input.getDate());
        item.setText(normalized(input.getText()));
        List<SSOutpaymentRow> rows = new java.util.ArrayList<>();
        for (OutpaymentInput.Row inputRow : input.getRows()) {
            SSSupplierInvoice invoice = runtime.findSupplierInvoice(inputRow.getInvoiceNumber())
                    .orElseThrow(() -> new CliException("OUTPAYMENT_INVOICE_NOT_FOUND",
                            "No invoice has number " + inputRow.getInvoiceNumber()));
            // See toInpayment: build the row field by field to avoid the static saldo map.
            SSOutpaymentRow row = new SSOutpaymentRow();
            row.setInvoiceNr(invoice.getNumber());
            row.setInvoiceCurrency(invoice.getCurrency());
            row.setInvoiceCurrencyRate(invoice.getCurrencyRate());
            row.setValue(inputRow.getAmount());
            row.setCurrencyRate(inputRow.getCurrencyRate() != null
                    ? inputRow.getCurrencyRate() : invoice.getCurrencyRate());
            rows.add(row);
        }
        item.setRows(rows);
        item.generateVoucher();
        return item;
    }

    private static CliException outpaymentValidationFailure(OutpaymentValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        OutpaymentValidationIssue first = validation.issues().get(0);
        return new CliException("OUTPAYMENT_INVALID", first.message(), details);
    }

    private static Map<String, Object> outpaymentDetails(SSOutpayment item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", item.getNumber());
        result.put("date", item.getLocalDate());
        result.put("text", item.getText());
        result.put("entered", item.isEntered());
        result.put("total", money(se.swedsoft.bookkeeping.calc.math.SSOutpaymentMath.getSum(item)));
        result.put("rows", item.getRows().stream().map(row -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("invoiceNumber", row.getInvoiceNr());
            value.put("amount", money(row.getValue()));
            value.put("currencyRate", decimal(row.getCurrencyRate()));
            return value;
        }).toList());
        return result;
    }

    private static Map<String, Object> outpaymentJournalDetails(OutpaymentJournalPlan plan) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("journalNumber", plan.journalNumber());
        result.put("from", plan.from());
        result.put("to", plan.to());
        result.put("outpaymentNumbers", plan.outpayments().stream().map(SSOutpayment::getNumber).toList());
        result.put("outpaymentCount", plan.outpayments().size());
        result.put("debitTotal", money(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(plan.voucher())));
        result.put("creditTotal", money(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(plan.voucher())));
        return result;
    }

    private static Map<String, Object> backupDetails(BackupDetails backup) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", backup.path().toString());
        result.put("createdAt", backup.createdAt());
        result.put("size", backup.size());
        result.put("exists", backup.exists());
        return result;
    }

    private static Map<String, Object> sieImportDetails(SieImportPlan plan) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("file", plan.file().toString());
        result.put("type", plan.type());
        result.put("sourceMarkedImported", plan.sourceMarkedImported());
        result.put("previouslyImported", plan.previouslyImported());
        result.put("sha256", plan.sha256());
        result.put("accounts", plan.accounts());
        result.put("vouchers", plan.vouchers());
        result.put("transactions", plan.transactions());
        result.put("vouchersOnly", plan.vouchersOnly());
        return result;
    }

    private static SIEType parseSieType(String value) {
        return switch (value.toUpperCase(java.util.Locale.ROOT)) {
            case "1" -> SIEType.SIE_1;
            case "2" -> SIEType.SIE_2;
            case "3" -> SIEType.SIE_3;
            case "4E", "4" -> SIEType.SIE_4E;
            default -> throw new CliException("SIE_TYPE_INVALID", "SIE type must be 1, 2, 3, or 4E");
        };
    }

    private static OpeningBalanceInput readOpeningBalanceInput(String file){try{OpeningBalanceInput i="-".equals(file)?jsonMapper().readValue(System.in,OpeningBalanceInput.class):jsonMapper().readValue(Paths.get(file).toFile(),OpeningBalanceInput.class);if(i.getSchemaVersion()!=1)throw new CliException("INPUT_SCHEMA_UNSUPPORTED","Unsupported opening balance schemaVersion: "+i.getSchemaVersion());return CliInputValidator.validate(i);}catch(CliException e){throw e;}catch(IOException e){throw new CliException("INPUT_INVALID","Could not read opening balance JSON: "+e.getMessage(),e);}}
    private static Map<String,Object> openingBalanceDetails(OpeningBalancePlan p){Map<String,Object>x=new LinkedHashMap<>();x.put("balances",p.balances().stream().map(b->Map.<String,Object>of("account",b.account(),"description",b.description(),"amount",money(b.amount()))).toList());x.put("debitTotal",money(p.debitTotal()));x.put("creditTotal",money(p.creditTotal()));x.put("difference",money(p.difference()));x.put("adjustment",p.adjustment()==null?null:Map.of("account",p.adjustment().account(),"description",p.adjustment().description(),"before",money(p.adjustment().before()),"after",money(p.adjustment().after()),"amount",money(p.adjustment().amount())));return x;}

    private static CompanyInput readCompanyInput(String file){try{CompanyInput i="-".equals(file)?jsonMapper().readValue(System.in,CompanyInput.class):jsonMapper().readValue(Paths.get(file).toFile(),CompanyInput.class);if(i.getSchemaVersion()!=1)throw new CliException("INPUT_SCHEMA_UNSUPPORTED","Unsupported company schemaVersion: "+i.getSchemaVersion());return CliInputValidator.validate(i);}catch(CliException e){throw e;}catch(IOException e){throw new CliException("INPUT_INVALID","Could not read company JSON: "+e.getMessage(),e);}}
    private static AccountingYearInput readAccountingYearInput(String file){try{AccountingYearInput i="-".equals(file)?jsonMapper().readValue(System.in,AccountingYearInput.class):jsonMapper().readValue(Paths.get(file).toFile(),AccountingYearInput.class);if(i.getSchemaVersion()!=1)throw new CliException("INPUT_SCHEMA_UNSUPPORTED","Unsupported accounting year schemaVersion: "+i.getSchemaVersion());return CliInputValidator.validate(i);}catch(CliException e){throw e;}catch(IOException e){throw new CliException("INPUT_INVALID","Could not read accounting year JSON: "+e.getMessage(),e);}}

    private static SupplierInvoiceInput readSupplierInvoiceInput(String file){try{SupplierInvoiceInput i="-".equals(file)?jsonMapper().readValue(System.in,SupplierInvoiceInput.class):jsonMapper().readValue(Paths.get(file).toFile(),SupplierInvoiceInput.class);if(i.getSchemaVersion()!=1)throw new CliException("INPUT_SCHEMA_UNSUPPORTED","Unsupported supplier invoice schemaVersion: "+i.getSchemaVersion());return CliInputValidator.validate(i);}catch(CliException e){throw e;}catch(IOException e){throw new CliException("INPUT_INVALID","Could not read supplier invoice JSON: "+e.getMessage(),e);}}
    private static SupplierCreditInvoiceInput readSupplierCreditInvoiceInput(String file){try{SupplierCreditInvoiceInput i="-".equals(file)?jsonMapper().readValue(System.in,SupplierCreditInvoiceInput.class):jsonMapper().readValue(Paths.get(file).toFile(),SupplierCreditInvoiceInput.class);if(i.getSchemaVersion()!=1)throw new CliException("INPUT_SCHEMA_UNSUPPORTED","Unsupported supplier credit invoice schemaVersion: "+i.getSchemaVersion());if(i.getSupplierInvoiceNumber()==null)throw new CliException("SUPPLIER_CREDIT_INVOICE_INVALID","supplierInvoiceNumber is required");return CliInputValidator.validate(i);}catch(CliException e){throw e;}catch(IOException e){throw new CliException("INPUT_INVALID","Could not read supplier credit invoice JSON: "+e.getMessage(),e);}}
    private static SSSupplierInvoice toSupplierInvoice(SupplierInvoiceInput in,BokfriRuntime r) throws java.sql.SQLException {SSSupplierInvoice i=r.isNormalized()?org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceFactory.create(r.currentCompany(),in.getDate()):new SSSupplierInvoice();SSSupplier s=r.getSuppliers().stream().filter(su->in.getSupplierNumber().equals(su.getNumber())).findFirst().orElseThrow(()->new CliException("SUPPLIER_INVOICE_SUPPLIER_NOT_FOUND","No supplier has number "+in.getSupplierNumber()));i.setSupplier(s);i.setPaymentTerm(s.getPaymentTerm());i.setLocalDate(in.getDate());if(in.getDueDate()!=null)i.setLocalDueDate(in.getDueDate());else i.setDueDate();i.setReferencenumber(normalized(in.getReference()));i.setTaxSum(in.getVat()==null?java.math.BigDecimal.ZERO:in.getVat());i.setRoundingSum(in.getRounding()==null?java.math.BigDecimal.ZERO:in.getRounding());i.setCurrencyRate(i.getCurrency()==null?java.math.BigDecimal.ONE:i.getCurrency().getExchangeRate());List<SSSupplierInvoiceRow> rows=new java.util.ArrayList<>();for(var x:in.getRows()){SSSupplierInvoiceRow row=new SSSupplierInvoiceRow();if(x.getProductNumber()!=null)row.setProduct(r.findProduct(x.getProductNumber()).orElseThrow(()->new CliException("SUPPLIER_INVOICE_PRODUCT_NOT_FOUND","No product has number "+x.getProductNumber())));if(x.getDescription()!=null)row.setDescription(normalized(x.getDescription()));if(x.getQuantity()!=null)row.setQuantity(x.getQuantity());else if(row.getQuantity()==null)row.setQuantity(1);if(x.getUnitPrice()!=null)row.setUnitprice(x.getUnitPrice());if(x.getFreight()!=null)row.setUnitFreight(x.getFreight());if(x.getAccount()!=null)row.setAccount(r.getAccounts().stream().filter(a->x.getAccount().equals(a.getNumber())).findFirst().orElseThrow(()->new CliException("SUPPLIER_INVOICE_ACCOUNT_NOT_FOUND","No account has number "+x.getAccount())));rows.add(row);}i.setRows(rows);if(!r.isNormalized())i.generateVoucher();return i;}
    private static CliException supplierInvoiceValidationFailure(SupplierInvoiceValidationResult v){Map<String,Object>d=new LinkedHashMap<>();d.put("valid",false);d.put("issues",v.issues());SupplierInvoiceValidationIssue f=v.issues().get(0);return new CliException("SUPPLIER_INVOICE_INVALID",f.message(),d);}

    private static SupplierInput readSupplierInput(String file) {
        try {
            SupplierInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, SupplierInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), SupplierInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported supplier schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) { throw exception; }
        catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read supplier JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSSupplier toSupplier(SupplierInput input, BokfriRuntime runtime,
            SSNewCompany company) throws java.sql.SQLException {
        SSSupplier supplier = runtime.isNormalized() ? SSSupplier.forPersistence() : new SSSupplier();
        if (runtime.isNormalized()) {
            supplier.setAddress(new SSAddress());
            supplier.setOurContact(company.getContactPerson());
            supplier.setCurrency(company.getCurrency());
            supplier.setPaymentTerm(company.getPaymentTerm());
            supplier.setDeliveryTerm(company.getDeliveryTerm());
            supplier.setDeliveryWay(company.getDeliveryWay());
        }
        supplier.setNumber(normalized(input.getNumber()));
        supplier.setName(normalized(input.getName()));
        supplier.setRegistrationNumber(normalized(input.getRegistrationNumber()));
        supplier.setEMail(normalized(input.getEmail()));
        supplier.setPhone1(normalized(input.getPhone()));
        supplier.setHomepage(normalized(input.getHomepage()));
        if (input.getOurContact() != null) { supplier.setOurContact(normalized(input.getOurContact())); }
        supplier.setYourContact(normalized(input.getYourContact()));
        supplier.setOurCustomerNr(normalized(input.getOurCustomerNumber()));
        supplier.setBankGiro(normalized(input.getBankgiro()));
        supplier.setPlusGiro(normalized(input.getPlusgiro()));
        supplier.setComment(normalized(input.getComment()));
        supplier.setOutpaymentNumber(!runtime.isNormalized() && input.getOutpaymentNumber() == null
                ? Integer.valueOf(runtime.nextOutpaymentNumber()) : input.getOutpaymentNumber());
        if (input.getAddress() != null) {
            SSAddress address = toAddress(input.getAddress());
            if (address.getName().isBlank()) { address.setName(orEmpty(input.getName())); }
            supplier.setAddress(address);
        }
        if (input.getCurrency() != null) {
            supplier.setCurrency(runtime.getCurrencies().stream()
                    .filter(item -> input.getCurrency().equalsIgnoreCase(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("SUPPLIER_CURRENCY_NOT_FOUND",
                            "No currency has code " + input.getCurrency())));
        }
        if (input.getPaymentTerms() != null) {
            supplier.setPaymentTerm(runtime.getPaymentTerms().stream()
                    .filter(item -> input.getPaymentTerms().equals(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("SUPPLIER_PAYMENT_TERMS_NOT_FOUND",
                            "No payment terms have code " + input.getPaymentTerms())));
        }
        return supplier;
    }

    private static CliException supplierValidationFailure(SupplierValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        SupplierValidationIssue first = validation.issues().get(0);
        return new CliException("SUPPLIER_INVALID", first.message(), details);
    }

    private static InpaymentInput readInpaymentInput(String file) {
        try {
            InpaymentInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, InpaymentInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), InpaymentInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported inpayment schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) { throw exception; }
        catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read inpayment JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSInpayment toInpayment(InpaymentInput input, BokfriRuntime runtime)
            throws java.sql.SQLException {
        SSInpayment item = new SSInpayment();
        item.setLocalDate(input.getDate());
        item.setText(normalized(input.getText()));
        List<SSInpaymentRow> rows = new java.util.ArrayList<>();
        for (InpaymentInput.Row inputRow : input.getRows()) {
            SSInvoice invoice = runtime.findInvoice(inputRow.getInvoiceNumber())
                    .orElseThrow(() -> new CliException("OUTPAYMENT_INVOICE_NOT_FOUND",
                            "No invoice has number " + inputRow.getInvoiceNumber()));
            // Note: SSInpaymentRow(SSInvoice) reads the static saldo map; build the row
            // field by field so the flow works without the legacy singleton. The amount is
            // required input, so the constructor's saldo default never applies here.
            SSInpaymentRow row = new SSInpaymentRow();
            row.setInvoiceNr(invoice.getNumber());
            row.setInvoiceCurrency(invoice.getCurrency());
            row.setInvoiceCurrencyRate(invoice.getCurrencyRate());
            row.setValue(inputRow.getAmount());
            row.setCurrencyRate(inputRow.getCurrencyRate() != null
                    ? inputRow.getCurrencyRate() : invoice.getCurrencyRate());
            rows.add(row);
        }
        item.setRows(rows);
        item.generateVoucher();
        return item;
    }

    private static CliException inpaymentValidationFailure(InpaymentValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        InpaymentValidationIssue first = validation.issues().get(0);
        return new CliException("OUTPAYMENT_INVALID", first.message(), details);
    }

    private static ProductInput readProductInput(String file) {
        try {
            ProductInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, ProductInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), ProductInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported product schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read product JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSProduct toProduct(ProductInput input, BokfriRuntime runtime, SSNewCompany company)
            throws java.sql.SQLException {
        SSProduct product = runtime.isNormalized() ? SSProduct.forPersistence() : new SSProduct();
        if (runtime.isNormalized()) {
            product.setSellingPrice(BigDecimal.ZERO);
            product.setPurchasePrice(BigDecimal.ZERO);
            product.setStockPrice(BigDecimal.ZERO);
            product.setUnitFreight(BigDecimal.ZERO);
            product.setTaxCode(se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_1);
            product.setStockProduct(true);
            product.setUnit(company.getStandardUnit());
            product.setDefaultAccount(SSDefaultAccount.Sales, company.getDefaultAccount(SSDefaultAccount.Sales));
            product.setDefaultAccount(SSDefaultAccount.Purchases, company.getDefaultAccount(SSDefaultAccount.Purchases));
        }
        product.setNumber(normalized(input.getNumber()));
        product.setDescription(normalized(input.getDescription()));
        if (input.getSellingPrice() != null) {
            product.setSellingPrice(input.getSellingPrice());
        }
        if (input.getVatRate() != null) {
            product.setTaxCode(taxCode(input.getVatRate(), runtime.currentCompany()));
        }
        if (input.getUnit() != null) {
            product.setUnit(runtime.getUnits().stream()
                    .filter(item -> input.getUnit().equals(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("PRODUCT_UNIT_NOT_FOUND",
                            "No unit has code " + input.getUnit())));
        }
        if (input.getSalesAccount() != null) {
            SSAccount account = runtime.getAccounts().stream()
                    .filter(item -> input.getSalesAccount().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("PRODUCT_ACCOUNT_NOT_FOUND",
                            "No account has number " + input.getSalesAccount()));
            product.setDefaultAccount(SSDefaultAccount.Sales, account);
        }
        if (input.getProject() != null) {
            product.setProject(runtime.getProjects().stream()
                    .filter(item -> input.getProject().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("PRODUCT_PROJECT_NOT_FOUND",
                            "No project has number " + input.getProject())));
        }
        if (input.getResultUnit() != null) {
            product.setResultUnit(runtime.getResultUnits().stream()
                    .filter(item -> input.getResultUnit().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("PRODUCT_RESULT_UNIT_NOT_FOUND",
                            "No result unit has number " + input.getResultUnit())));
        }
        if (input.getStockProduct() != null) {
            product.setStockProduct(input.getStockProduct());
        }
        if (input.getExpired() != null) {
            product.setExpired(input.getExpired());
        }
        if (input.getWeight() != null) {
            product.setWeight(input.getWeight());
        }
        if (input.getVolume() != null) {
            product.setVolume(input.getVolume());
        }
        return product;
    }

    private static CliException productValidationFailure(ProductValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        ProductValidationIssue first = validation.issues().get(0);
        return new CliException("PRODUCT_INVALID", first.message(), details);
    }

    private static CreditInvoiceInput readCreditInvoiceInput(String file) {
        try {
            CreditInvoiceInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, CreditInvoiceInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), CreditInvoiceInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported credit invoice schemaVersion: " + input.getSchemaVersion());
            }
            if (input.getInvoiceNumber() == null) {
                throw new CliException("CREDIT_INVOICE_INVALID", "invoiceNumber is required");
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new CliException("INPUT_INVALID", exception.getMessage(), exception);
        }
    }

    private static InvoiceInput readInvoiceInput(String file) {
        try {
            InvoiceInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, InvoiceInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), InvoiceInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported invoice schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read invoice JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSInvoice toInvoice(InvoiceInput input, BokfriRuntime runtime)
            throws java.sql.SQLException {
        SSInvoice invoice = runtime.isNormalized()
                ? org.fribok.bookkeeping.service.invoice.CustomerInvoiceFactory.create(runtime.currentCompany(), input.getDate())
                : new SSInvoice(se.swedsoft.bookkeeping.data.common.SSInvoiceType.NORMAL);
        SSCustomer customer = runtime.findCustomer(input.getCustomerNumber())
                .orElseThrow(() -> new CliException("INVOICE_CUSTOMER_NOT_FOUND",
                        "No customer has number " + input.getCustomerNumber()));
        invoice.setCustomer(customer);
        invoice.setLocalDate(input.getDate());
        if (input.getDueDate() != null) {
            invoice.setLocalDueDate(input.getDueDate());
        } else if (input.getDate() != null) {
            invoice.setDueDate();
        }
        invoice.setYourOrderNumber(normalized(input.getYourOrderNumber()));
        if (input.getText() != null) {
            invoice.setText(normalized(input.getText()));
        }
        invoice.setCurrencyRate(invoice.getCurrency() == null
                ? java.math.BigDecimal.ONE : invoice.getCurrency().getExchangeRate());
        List<SSSaleRow> rows = new java.util.ArrayList<>();
        for (int index = 0; index < input.getRows().size(); index++) {
            rows.add(toInvoiceRow(input.getRows().get(index), index + 1, runtime));
        }
        invoice.setRows(rows);
        // The voucher snapshot is only needed when booking; the journal flow regenerates it.
        // In normalized mode the singleton-backed generation path is unavailable by design.
        if (!runtime.isNormalized()) {
            invoice.generateVoucher();
        }
        return invoice;
    }

    private static SSSaleRow toInvoiceRow(InvoiceInput.Row input, int rowNumber,
            BokfriRuntime runtime) throws java.sql.SQLException {
        SSSaleRow row = new SSSaleRow();
        if (input.getProductNumber() != null) {
            SSProduct product = runtime.findProduct(input.getProductNumber())
                    .orElseThrow(() -> new CliException("INVOICE_PRODUCT_NOT_FOUND",
                            "No product has number " + input.getProductNumber()));
            row.setProduct(product);
        }
        if (input.getDescription() != null) {
            row.setDescription(normalized(input.getDescription()));
        }
        if (input.getQuantity() != null) {
            row.setQuantity(input.getQuantity());
        } else if (row.getQuantity() == null) {
            row.setQuantity(1);
        }
        if (input.getUnitPrice() != null) {
            row.setUnitprice(input.getUnitPrice());
        }
        if (input.getDiscount() != null) {
            row.setDiscount(input.getDiscount());
        }
        if (input.getSalesAccount() != null) {
            SSAccount account = runtime.getAccounts().stream()
                    .filter(item -> input.getSalesAccount().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("INVOICE_ACCOUNT_NOT_FOUND",
                            "No account has number " + input.getSalesAccount()));
            row.setAccount(account);
        }
        if (input.getVatRate() != null) {
            row.setTaxCode(taxCode(input.getVatRate(), runtime.currentCompany()));
        }
        if (input.getUnit() != null) {
            se.swedsoft.bookkeeping.data.common.SSUnit unit = runtime.getUnits().stream()
                    .filter(item -> input.getUnit().equals(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("INVOICE_UNIT_NOT_FOUND",
                            "No unit has code " + input.getUnit()));
            row.setUnit(unit);
        }
        if (input.getProject() != null) {
            SSNewProject project = runtime.getProjects().stream()
                    .filter(item -> input.getProject().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("INVOICE_PROJECT_NOT_FOUND",
                            "No project has number " + input.getProject()));
            row.setProject(project);
        }
        if (input.getResultUnit() != null) {
            SSNewResultUnit resultUnit = runtime.getResultUnits().stream()
                    .filter(item -> input.getResultUnit().equals(item.getNumber()))
                    .findFirst().orElseThrow(() -> new CliException("INVOICE_RESULT_UNIT_NOT_FOUND",
                            "No result unit has number " + input.getResultUnit()));
            row.setResultUnit(resultUnit);
        }
        if (row.getDescription() == null && input.getProductNumber() == null) {
            throw new CliException("INVOICE_ROW_INVALID",
                    "Invoice row " + rowNumber + " needs productNumber or description");
        }
        return row;
    }

    private static se.swedsoft.bookkeeping.data.common.SSTaxCode taxCode(
            java.math.BigDecimal rate, SSNewCompany company) {
        if (rate.compareTo(java.math.BigDecimal.ZERO) == 0) {
            return se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_0;
        }
        if (rate.compareTo(company.getTaxRate1()) == 0) {
            return se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_1;
        }
        if (rate.compareTo(company.getTaxRate2()) == 0) {
            return se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_2;
        }
        if (rate.compareTo(company.getTaxRate3()) == 0) {
            return se.swedsoft.bookkeeping.data.common.SSTaxCode.TAXRATE_3;
        }
        throw new CliException("INVOICE_VAT_RATE_NOT_FOUND",
                "Company has no VAT rate " + rate.toPlainString());
    }

    private static CliException invoiceValidationFailure(InvoiceValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        InvoiceValidationIssue first = validation.issues().get(0);
        return new CliException("INVOICE_INVALID", first.message(), details);
    }

    private static CustomerInput readCustomerInput(String file) {
        try {
            CustomerInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, CustomerInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), CustomerInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported customer schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read customer JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private static SSCustomer toCustomer(CustomerInput input, BokfriRuntime runtime, SSNewCompany company)
            throws java.sql.SQLException {
        SSCustomer customer = runtime.isNormalized() ? SSCustomer.forPersistence() : new SSCustomer();
        if (runtime.isNormalized()) {
            customer.setInvoiceAddress(new SSAddress());
            customer.setDeliveryAddress(new SSAddress());
            customer.setOurContactPerson(company.getContactPerson());
            customer.setInvoiceCurrency(company.getCurrency());
            customer.setPaymentTerm(company.getPaymentTerm());
            customer.setDeliveryTerm(company.getDeliveryTerm());
            customer.setDeliveryWay(company.getDeliveryWay());
        }
        customer.setNumber(normalized(input.getNumber()));
        customer.setName(normalized(input.getName()));
        customer.setRegistrationNumber(normalized(input.getRegistrationNumber()));
        customer.setVATNumber(normalized(input.getVatNumber()));
        customer.setEMail(normalized(input.getEmail()));
        customer.setPhone1(normalized(input.getPhone()));
        if (input.getOurContact() != null) {
            customer.setOurContactPerson(normalized(input.getOurContact()));
        }
        customer.setYourContactPerson(normalized(input.getYourContact()));
        customer.setComment(normalized(input.getComment()));
        customer.setDiscount(input.getDiscount());
        customer.setTaxFree(Boolean.TRUE.equals(input.getTaxFree()));
        if (input.getInvoiceAddress() != null) {
            customer.setInvoiceAddress(toAddress(input.getInvoiceAddress()));
        }
        if (input.getDeliveryAddress() != null) {
            customer.setDeliveryAddress(toAddress(input.getDeliveryAddress()));
        }
        if (input.getCurrency() != null) {
            SSCurrency currency = runtime.getCurrencies().stream()
                    .filter(item -> input.getCurrency().equalsIgnoreCase(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("CUSTOMER_CURRENCY_NOT_FOUND",
                            "No currency has code " + input.getCurrency()));
            customer.setInvoiceCurrency(currency);
        }
        if (input.getPaymentTerms() != null) {
            SSPaymentTerm paymentTerm = runtime.getPaymentTerms().stream()
                    .filter(item -> input.getPaymentTerms().equals(item.getName()))
                    .findFirst().orElseThrow(() -> new CliException("CUSTOMER_PAYMENT_TERMS_NOT_FOUND",
                            "No payment terms have code " + input.getPaymentTerms()));
            customer.setPaymentTerm(paymentTerm);
        }
        return customer;
    }

    private static SSAddress toAddress(CustomerInput.Address input) {
        SSAddress address = new SSAddress();
        address.setName(orEmpty(input.getName()));
        address.setAddress1(orEmpty(input.getAddress1()));
        address.setAddress2(orEmpty(input.getAddress2()));
        address.setZipCode(orEmpty(input.getPostalCode()));
        address.setCity(orEmpty(input.getCity()));
        address.setCountry(orEmpty(input.getCountry()));
        return address;
    }

    private static String normalized(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String orEmpty(String value) {
        String normalized = normalized(value);
        return normalized == null ? "" : normalized;
    }

    private static CliException customerValidationFailure(CustomerValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("issues", validation.issues());
        CustomerValidationIssue first = validation.issues().get(0);
        return new CliException("CUSTOMER_INVALID", first.message(), details);
    }

    private static VoucherInput readVoucherInput(String file) {
        try {
            VoucherInput input = "-".equals(file)
                    ? jsonMapper().readValue(System.in, VoucherInput.class)
                    : jsonMapper().readValue(Paths.get(file).toFile(), VoucherInput.class);
            if (input.getSchemaVersion() != 1) {
                throw new CliException("INPUT_SCHEMA_UNSUPPORTED",
                        "Unsupported voucher schemaVersion: " + input.getSchemaVersion());
            }
            return CliInputValidator.validate(input);
        } catch (CliException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new CliException("INPUT_INVALID", "Could not read voucher JSON: "
                    + exception.getMessage(), exception);
        }
    }

    private record VoucherCatalogue(List<SSAccount> accounts, List<SSNewProject> projects,
            List<SSNewResultUnit> units) {
        static VoucherCatalogue load(BokfriRuntime runtime) throws java.sql.SQLException {
            return new VoucherCatalogue(runtime.getAccounts(), runtime.getProjects(), runtime.getResultUnits());
        }
    }

    private static VoucherValidationResult validateVoucher(SSVoucher voucher, SSNewAccountingYear year,
            VoucherCatalogue catalogue) {
        return catalogue == null ? VoucherValidator.validate(voucher, year)
                : VoucherValidator.validate(voucher, year, catalogue.accounts(), catalogue.projects(), catalogue.units());
    }

    private static SSVoucher toVoucher(VoucherInput input, VoucherCatalogue catalogue) {
        SSVoucher voucher = new SSVoucher(0, input.getDate());
        voucher.setDescription(input.getDescription());
        for (VoucherInput.Row inputRow : input.getRows()) {
            SSVoucherRow row = new SSVoucherRow();
            row.setAccount(catalogue.accounts().stream()
                    .filter(account -> account.getNumber().equals(inputRow.getAccount()))
                    .findFirst().orElse(null));
            row.setDebet(inputRow.getDebit());
            row.setCredit(inputRow.getCredit());
            if (inputRow.getProject() != null) {
                row.setProject(catalogue.projects().stream()
                        .filter(project -> inputRow.getProject().equals(project.getNumber()))
                        .findFirst().orElse(null));
            }
            if (inputRow.getResultUnit() != null) {
                row.setResultUnit(catalogue.units().stream()
                        .filter(unit -> inputRow.getResultUnit().equals(unit.getNumber()))
                        .findFirst().orElse(null));
            }
            voucher.addVoucherRow(row);
        }
        return voucher;
    }

    private static Map<String, Object> selectedCompanyContext(ResolvedContext context,
            SSNewCompany company) {
        Map<String, Object> selected = context.asMap();
        selected.put("companyName", company.getName());
        return selected;
    }

    private static Map<String, Object> customerSummary(SSCustomer customer) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", customer.getNumber());
        result.put("name", customer.getName());
        result.put("email", customer.getEMail());
        result.put("registrationNumber", customer.getRegistrationNumber());
        result.put("vatNumber", customer.getVATNumber());
        return result;
    }

    private static Map<String, Object> customerDetails(SSCustomer customer) {
        Map<String, Object> result = customerSummary(customer);
        result.put("phone", customer.getPhone1());
        result.put("ourContact", customer.getOurContactPerson());
        result.put("yourContact", customer.getYourContactPerson());
        result.put("discount", decimal(customer.getDiscount()));
        result.put("currency", customer.getStoredInvoiceCurrency() == null
                ? null : customer.getStoredInvoiceCurrency().getName());
        result.put("comment", customer.getComment());
        result.put("invoiceAddress", customer.getInvoiceAddress());
        result.put("deliveryAddress", customer.getDeliveryAddress());
        return result;
    }

    private static Map<String, Object> productDetails(SSProduct product, SSNewCompany company) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", product.getNumber());
        result.put("description", product.getDescription());
        result.put("sellingPrice", money(product.getSellingPrice()));
        result.put("taxCode", product.getTaxCode() == null ? null : product.getTaxCode().name());
        result.put("taxRate", (company == null ? product.getTaxRate() : company.getTaxRate(product.getTaxCode()))
                .map(BokfriCli::decimal).orElse(null));
        result.put("unit", product.getUnit() == null ? null : product.getUnit().getName());
        result.put("salesAccount", product.getDefaultAccount(SSDefaultAccount.Sales));
        result.put("project", product.getProjectNr());
        result.put("resultUnit", product.getResultUnitNr());
        result.put("expired", product.isExpired());
        return result;
    }

    private static Map<String,Object> supplierInvoiceDetails(SSSupplierInvoice i,BokfriRuntime runtime){Map<String,Object>x=new LinkedHashMap<>();x.put("number",i.getNumber());x.put("date",i.getLocalDate());x.put("dueDate",i.getLocalDueDate());x.put("supplierNumber",i.getSupplierNr());x.put("supplierName",i.getSupplierName());x.put("reference",i.getReferencenumber());x.put("entered",i.isEntered());x.put("net",money(se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.getNetSum(i)));x.put("vat",money(i.getTaxSum()));x.put("total",money(se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.getTotalSum(i)));x.put("balance",i.getNumber()==null?null:money(supplierInvoiceBalance(i,runtime)));x.put("rows",i.getRows().stream().map(r->Map.of("description",r.getDescription(),"quantity",r.getQuantity(),"unitPrice",money(r.getUnitprice()),"account",r.getAccountNr())).toList());return x;}
    private static java.math.BigDecimal supplierInvoiceBalance(SSSupplierInvoice invoice,BokfriRuntime runtime){try{if(!runtime.isNormalized())return se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.getSaldo(invoice);return runtime.supplierInvoiceBalance(invoice);}catch(java.sql.SQLException e){throw new IllegalStateException(e);}}
    private static Map<String, Object> supplierInvoiceJournalDetails(SupplierInvoiceJournalPlan plan, List<SSAccount> accounts) {
        var totals = voucherSummary(plan.voucher(), accounts);
        var result = new LinkedHashMap<String, Object>();
        result.put("journalNumber", plan.journalNumber());
        result.put("invoiceNumbers", plan.invoices().stream().map(SSSupplierInvoice::getNumber).toList());
        result.put("debitTotal", totals.get("debitTotal"));
        result.put("creditTotal", totals.get("creditTotal"));
        return result;
    }
    private static Map<String,Object> supplierCreditInvoiceDetails(SSSupplierCreditInvoice i,BokfriRuntime r){Map<String,Object>x=supplierInvoiceDetails(i,r);x.put("creditingSupplierInvoiceNumber",i.getCreditingNr());return x;}

    private static Map<String, Object> supplierDetails(SSSupplier supplier) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", supplier.getNumber());
        result.put("name", supplier.getName());
        result.put("registrationNumber", supplier.getRegistrationNumber());
        result.put("email", supplier.getEMail());
        result.put("phone", supplier.getPhone1());
        result.put("homepage", supplier.getHomepage());
        result.put("ourContact", supplier.getOurContact());
        result.put("yourContact", supplier.getYourContact());
        result.put("ourCustomerNumber", supplier.getOurCustomerNr());
        result.put("bankgiro", supplier.getBankgiro());
        result.put("plusgiro", supplier.getPlusgiro());
        result.put("outpaymentNumber", supplier.getOutpaymentNumber());
        result.put("currency", supplier.getStoredCurrency() == null
                ? null : supplier.getStoredCurrency().getName());
        result.put("paymentTerms", supplier.getPaymentTerm() == null
                ? null : supplier.getPaymentTerm().getName());
        result.put("comment", supplier.getComment());
        result.put("address", supplier.getAddress());
        return result;
    }

    private static Map<String, Object> inpaymentDetails(SSInpayment item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", item.getNumber());
        result.put("date", item.getLocalDate());
        result.put("text", item.getText());
        result.put("entered", item.isEntered());
        result.put("total", money(se.swedsoft.bookkeeping.calc.math.SSInpaymentMath.getSum(item)));
        result.put("rows", item.getRows().stream().map(row -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("invoiceNumber", row.getInvoiceNr());
            value.put("amount", money(row.getValue()));
            value.put("currencyRate", decimal(row.getCurrencyRate()));
            return value;
        }).toList());
        return result;
    }

    private static int registerNormalizedPayment(BokfriCli root, BokfriRuntime runtime, Map<String, Object> selection,
            NormalizedPaymentRegistrationService.NumberedDraft draft, boolean persist) throws java.sql.SQLException {
        NormalizedPaymentRegistrationService.Preview payment;
        try {
            var review = runtime.planPaymentRegistration(draft);
            payment = persist ? runtime.commitPaymentRegistration(review) : review.payment();
        } catch (NormalizedPaymentRegistrationService.InvoiceNumberNotFoundException missing) {
            throw new CliException("OUTPAYMENT_INVOICE_NOT_FOUND", missing.getMessage());
        } catch (IllegalArgumentException invalid) {
            throw new CliException("OUTPAYMENT_INVALID", invalid.getMessage(), Map.of("valid", false, "issues",
                    List.of(Map.of("message", invalid.getMessage()))));
        }
        var result = new LinkedHashMap<String, Object>();
        result.put("number", payment.paymentNumber());
        result.put("date", payment.date());
        result.put("text", payment.text());
        result.put("entered", false);
        result.put("total", money(payment.lines().stream().map(line -> line.amount().multiply(line.paymentRate()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
        result.put("rows", payment.lines().stream().map(line -> Map.of("invoiceNumber", line.invoice().number(),
                "amount", money(line.amount()), "currencyRate", decimal(line.paymentRate()))).toList());
        result.put("dryRun", !persist);
        result.put("created", persist);
        result.put("selection", selection);
        String kind = payment.direction() == NormalizedPaymentRegistrationService.Direction.IN
                ? "inpayment" : "outpayment";
        root.output(result, persist ? "Created " + kind + " " + payment.paymentNumber() + " - " + payment.text()
                : kind.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + kind.substring(1)
                        + " is valid; no changes written\nNumber: " + payment.paymentNumber()
                        + "\nTotal: " + result.get("total"));
        return 0;
    }

    private static Map<String, Object> normalizedPaymentJournalDetails(NormalizedPaymentJournalService.Preview preview,
            String kind) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("journalNumber", preview.journalNumber());
        result.put("from", preview.from());
        result.put("to", preview.to());
        result.put(kind + "Numbers", preview.payments().stream().map(NormalizedPaymentJournalService.Payment::number).toList());
        result.put(kind + "Count", preview.payments().size());
        result.put("debitTotal", money(preview.rows().stream().map(NormalizedPaymentJournalService.Row::debit)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)));
        result.put("creditTotal", money(preview.rows().stream().map(NormalizedPaymentJournalService.Row::credit)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)));
        return result;
    }

    private static Map<String, Object> inpaymentJournalDetails(InpaymentJournalPlan plan) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("journalNumber", plan.journalNumber());
        result.put("from", plan.from());
        result.put("to", plan.to());
        result.put("inpaymentNumbers", plan.inpayments().stream().map(SSInpayment::getNumber).toList());
        result.put("inpaymentCount", plan.inpayments().size());
        result.put("debitTotal", money(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(plan.voucher())));
        result.put("creditTotal", money(se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(plan.voucher())));
        return result;
    }

    /** Plans an invoice journal on the active storage, mirroring InvoiceService.planJournal. */
    private static InvoiceJournalPlan planInvoiceJournal(BokfriRuntime runtime,
            SSNewCompany company, java.time.LocalDate from, java.time.LocalDate to)
            throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSInvoice> invoices = runtime.getInvoices().stream()
                .filter(java.util.Objects::nonNull)
                .filter(invoice -> invoice.getLocalDate() == null
                        || (!invoice.getLocalDate().isBefore(from)
                                && !invoice.getLocalDate().isAfter(to)))
                .filter(invoice -> !invoice.isEntered())
                .sorted(Comparator.comparing(SSInvoice::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("invoicejournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        combined.setDescription("Fakturajournal nr " + journalNumber);
        for (SSInvoice invoice : invoices) {
            SSVoucher current = runtime.isNormalized()
                    ? invoice.generateVoucher(runtime.currentAccountPlan(),
                            company.isRoundingOff(), runtime.getProjects(), runtime.getResultUnits())
                    : invoice.generateVoucher();
            for (SSVoucherRow row : current.getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new InvoiceJournalPlan(journalNumber, from, to, invoices,
                runtime.compressVoucher(combined));
    }

    /** Plans an inpayment journal on the active storage, mirroring InpaymentService.planJournal. */
    private static InpaymentJournalPlan planInpaymentJournal(BokfriRuntime runtime,
            java.time.LocalDate from, java.time.LocalDate to) throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSInpayment> inpayments = runtime.getInpayments().stream()
                .filter(item -> !item.isEntered()
                        && se.swedsoft.bookkeeping.calc.math.SSInpaymentMath.inPeriod(item, from, to))
                .sorted(Comparator.comparing(SSInpayment::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("inpaymentjournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        combined.setDescription("Inbetalningsjournal nr " + journalNumber);
        for (SSInpayment item : inpayments) {
            for (SSVoucherRow row : item.generateVoucher().getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new InpaymentJournalPlan(journalNumber, from, to, inpayments,
                runtime.compressVoucher(combined));
    }

    /** Plans an outpayment journal on the active storage, mirroring OutpaymentService.planJournal. */
    private static OutpaymentJournalPlan planOutpaymentJournal(BokfriRuntime runtime,
            java.time.LocalDate from, java.time.LocalDate to) throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSOutpayment> outpayments = runtime.getOutpayments().stream()
                .filter(item -> !item.isEntered()
                        && se.swedsoft.bookkeeping.calc.math.SSOutpaymentMath.inPeriod(item, from, to))
                .sorted(Comparator.comparing(SSOutpayment::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("outpaymentjournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        // Legacy description text kept for output parity.
        combined.setDescription("Inbetalningsjournal nr " + journalNumber);
        for (SSOutpayment item : outpayments) {
            for (SSVoucherRow row : item.generateVoucher().getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new OutpaymentJournalPlan(journalNumber, from, to, outpayments,
                runtime.compressVoucher(combined));
    }

    /** Plans a credit-invoice journal, mirroring CreditInvoiceService.planJournal. */
    private static CreditInvoiceJournalPlan planCreditInvoiceJournal(BokfriRuntime runtime,
            java.time.LocalDate from, java.time.LocalDate to) throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSCreditInvoice> invoices = runtime.getCreditInvoices().stream()
                .filter(invoice -> !invoice.isEntered()
                        && se.swedsoft.bookkeeping.calc.math.SSSaleMath.inPeriod(invoice, from, to))
                .sorted(Comparator.comparing(SSCreditInvoice::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("creditinvoicejournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        combined.setDescription("Kreditfakturajournal nr " + journalNumber);
        for (SSCreditInvoice invoice : invoices) {
            for (SSVoucherRow row : runtime.generateInvoiceVoucher(invoice).getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new CreditInvoiceJournalPlan(journalNumber, from, to, invoices,
                runtime.compressVoucher(combined));
    }

    /** Plans a supplier-invoice journal, mirroring SupplierInvoiceService.planJournal. */
    private static SupplierInvoiceJournalPlan planSupplierInvoiceJournal(BokfriRuntime runtime,
            java.time.LocalDate from, java.time.LocalDate to) throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSSupplierInvoice> invoices = runtime.getSupplierInvoices().stream()
                .filter(invoice -> !invoice.isEntered()
                        && se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.inPeriod(
                                invoice, from, to))
                .sorted(Comparator.comparing(SSSupplierInvoice::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("supplierinvoicejournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        combined.setDescription("Leverantörsfakturajournal nr " + journalNumber);
        for (SSSupplierInvoice invoice : invoices) {
            for (SSVoucherRow row : runtime.generateSupplierInvoiceVoucher(invoice).getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new SupplierInvoiceJournalPlan(journalNumber, from, to, invoices,
                runtime.compressVoucher(combined));
    }

    /** Plans a supplier credit-invoice journal, mirroring the supplier credit service. */
    private static SupplierCreditInvoiceJournalPlan planSupplierCreditInvoiceJournal(
            BokfriRuntime runtime, java.time.LocalDate from, java.time.LocalDate to)
            throws java.sql.SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Journal period is invalid");
        }
        List<SSSupplierCreditInvoice> invoices = runtime.getSupplierCreditInvoices().stream()
                .filter(invoice -> !invoice.isEntered()
                        && se.swedsoft.bookkeeping.calc.math.SSSupplierCreditInvoiceMath.inPeriod(
                                invoice, from, to))
                .sorted(Comparator.comparing(SSSupplierCreditInvoice::getNumber,
                        Comparator.nullsLast(Integer::compareTo)))
                .toList();
        int journalNumber = runtime.counterValue("suppliercreditinvoicejournal") + 1;
        SSVoucher combined = new SSVoucher(0, to);
        combined.setDescription("Leverantörskreditfakturajournal nr " + journalNumber);
        for (SSSupplierCreditInvoice invoice : invoices) {
            for (SSVoucherRow row : runtime.generateSupplierInvoiceVoucher(invoice).getRows()) {
                combined.addVoucherRow(new SSVoucherRow(row));
            }
        }
        return new SupplierCreditInvoiceJournalPlan(journalNumber, from, to, invoices,
                runtime.compressVoucher(combined));
    }

    private static Map<String, Object> invoiceJournalDetails(InvoiceJournalPlan plan,
            org.fribok.bookkeeping.service.invoice.NormalizedCustomerJournalService.Plan normalized) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("journalNumber", plan.journalNumber());
        result.put("from", plan.from());
        result.put("to", plan.to());
        result.put("invoiceNumbers", plan.invoices().stream().map(SSInvoice::getNumber).toList());
        result.put("invoiceCount", plan.invoices().size());
        result.put("debitTotal", money(normalized == null ? voucherDebit(plan.voucher()) : normalized.debit()));
        result.put("creditTotal", money(normalized == null ? voucherCredit(plan.voucher()) : normalized.credit()));
        result.put("voucherRows", plan.voucher().getRows().stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("account", row.getAccountNr());
            item.put("debit", money(row.getDebet()));
            item.put("credit", money(row.getCredit()));
            item.put("project", row.getProjectNr());
            item.put("resultUnit", row.getResultUnitNr());
            return item;
        }).toList());
        return result;
    }

    private static Map<String, Object> invoiceSummary(SSInvoice invoice, BokfriRuntime runtime)
            throws java.sql.SQLException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", invoice.getNumber());
        result.put("date", invoice.getLocalDate());
        result.put("dueDate", invoice.getLocalDueDate());
        result.put("customerNumber", invoice.getCustomerNr());
        result.put("customerName", invoice.getCustomerName());
        result.put("currency", invoice.getCurrency() == null ? null : invoice.getCurrency().getName());
        result.put("type", invoice.getType().name());
        result.put("entered", invoice.isEntered());
        result.put("printed", invoice.isPrinted());
        result.put("net", money(SSSaleMath.getNetSum(invoice)));
        result.put("vat", money(SSSaleMath.getTotalTaxSum(invoice)));
        result.put("total", money(invoiceTotal(invoice, runtime)));
        result.put("balance", money(invoiceBalance(invoice, runtime)));
        result.put("rowCount", invoice.getRows().size());
        return result;
    }

    /** Total with the company's rounding behaviour, without the global singleton when normalized. */
    private static java.math.BigDecimal invoiceTotal(SSInvoice invoice, BokfriRuntime runtime)
            throws java.sql.SQLException {
        if (runtime.isNormalized()) {
            return SSSaleMath.getTotalSum(invoice, runtime.currentCompany().isRoundingOff());
        }
        return SSSaleMath.getTotalSum(invoice);
    }

    /** Outstanding balance, dispatched to the active storage for credit/inpayment sums. */
    private static java.math.BigDecimal invoiceBalance(SSInvoice invoice, BokfriRuntime runtime)
            throws java.sql.SQLException {
        return invoice.getNumber() == null ? null : runtime.invoiceBalance(invoice);
    }

    private static Map<String, Object> creditInvoiceDetails(SSCreditInvoice invoice,
            BokfriRuntime runtime) throws java.sql.SQLException {
        Map<String, Object> result = invoiceDetails(invoice, runtime);
        result.put("creditingInvoiceNumber", invoice.getCreditingNr());
        SSVoucher snapshot = runtime.isNormalized() ? invoice.getStoredVoucher() : invoice.getVoucher();
        result.put("voucher", snapshot == null ? List.of() : voucherRows(snapshot));
        return result;
    }

    private static List<Map<String, Object>> voucherRows(SSVoucher voucher) {
        return voucher.getRows().stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("account", row.getAccountNr());
            item.put("debit", money(row.getDebet()));
            item.put("credit", money(row.getCredit()));
            item.put("project", row.getProjectNr());
            item.put("resultUnit", row.getResultUnitNr());
            return item;
        }).toList();
    }

    private static java.math.BigDecimal voucherDebit(SSVoucher voucher) {
        return se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(voucher);
    }

    private static java.math.BigDecimal voucherCredit(SSVoucher voucher) {
        return se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(voucher);
    }

    private static Map<String, Object> invoiceDetails(SSInvoice invoice, BokfriRuntime runtime)
            throws java.sql.SQLException {
        Map<String, Object> result = invoiceSummary(invoice, runtime);
        List<Map<String, Object>> rows = invoice.getRows().stream()
                .map(BokfriCli::invoiceRow).toList();
        result.put("rows", rows);
        result.put("ocrNumber", invoice.getOCRNumber());
        result.put("yourOrderNumber", invoice.getYourOrderNumber());
        result.put("text", invoice.getText());
        result.put("taxFree", invoice.getTaxFree());
        result.put("rounding", money(runtime.isNormalized()
                ? SSSaleMath.getRounding(invoice, runtime.currentCompany().isRoundingOff())
                : SSSaleMath.getRounding(invoice)));
        return result;
    }

    private static Map<String, Object> invoiceRow(SSSaleRow row) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("productNumber", row.getProductNr());
        result.put("description", row.getDescription());
        result.put("quantity", row.getQuantity());
        result.put("unitPrice", money(row.getUnitprice()));
        result.put("discount", decimal(row.getDiscount()));
        result.put("taxCode", row.getTaxCode() == null ? null : row.getTaxCode().name());
        result.put("account", row.getAccountNr());
        result.put("project", row.getProjectNr());
        result.put("resultUnit", row.getResultUnitNr());
        result.put("sum", row.getSum().map(BokfriCli::money).orElse(null));
        return result;
    }

    private static Map<String, Object> vatSettlementDetails(VatSettlementPlan plan, List<SSAccount> accounts) {
        var result = voucherSummary(plan.voucher(), accounts);
        var details = new LinkedHashMap<String, Object>();
        details.put("from", plan.report().from());
        details.put("to", plan.report().to());
        details.put("boxes", vatBoxes(plan.report().boxes()));
        details.put("vatToPayOrRefund", money(plan.report().vatToPayOrRefund()));
        details.put("debitTotal", result.get("debitTotal"));
        details.put("creditTotal", result.get("creditTotal"));
        details.put("voucherRows", plan.voucher().getRows().stream().map(row -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("account", row.getAccountNr());
            value.put("debit", money(row.getDebet()));
            value.put("credit", money(row.getCredit()));
            return value;
        }).toList());
        return details;
    }

    private static Map<String, Object> voucherSummary(SSVoucher voucher) {
        return voucherSummary(voucher, null);
    }

    private static Map<String, Object> voucherSummary(SSVoucher voucher, List<SSAccount> accounts) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("number", voucher.getNumber());
        result.put("date", voucher.getLocalDate());
        result.put("description", voucher.getDescription());
        result.put("debitTotal", money(accounts == null
                ? se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(voucher)
                : se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(voucher, accounts)));
        result.put("creditTotal", money(accounts == null
                ? se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(voucher)
                : se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(voucher, accounts)));
        result.put("rowCount", voucher.getRows().size());
        return result;
    }

    private static Map<String, Object> voucherDetails(SSVoucher voucher, List<SSAccount> accounts) {
        Map<String, Object> result = voucherSummary(voucher, accounts);
        List<Map<String, Object>> rows = voucher.getRows().stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("account", row.getAccountNr());
            SSAccount account = accounts == null ? row.getAccount() : accounts.stream()
                    .filter(candidate -> Objects.equals(candidate.getNumber(), row.getAccountNr()))
                    .findFirst().orElse(null);
            item.put("accountDescription", account == null ? null : account.getDescription());
            item.put("debit", money(row.getDebet()));
            item.put("credit", money(row.getCredit()));
            item.put("project", row.getProjectNr());
            item.put("resultUnit", row.getResultUnitNr());
            item.put("crossed", row.isCrossed());
            item.put("added", row.isAdded());
            item.put("editedAt", row.getLocalEditedDate());
            item.put("editedSignature", row.getEditedSignature());
            return item;
        }).toList();
        result.put("rows", rows);
        result.put("corrects", voucher.getCorrects() == null ? null : voucher.getCorrects().getNumber());
        result.put("correctedBy", voucher.getCorrectedBy() == null
                ? null : voucher.getCorrectedBy().getNumber());
        return result;
    }

    private static List<Map<String, Object>> vatBoxes(
            List<org.fribok.bookkeeping.service.vat.VatReportBox> boxes) {
        return boxes.stream().map(box -> Map.<String, Object>of(
                "number", box.number(), "vatCodes", box.vatCodes(),
                "amount", money(box.amount()))).toList();
    }

    static String money(java.math.BigDecimal value) {
        return value == null ? null : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    static String decimal(java.math.BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private static Map<String, Object> selectedContext(ResolvedContext context,
            SSNewCompany company, SSNewAccountingYear year) {
        Map<String, Object> selected = context.asMap();
        selected.put("companyName", company.getName());
        selected.put("yearFrom", year.getLocalFrom().toString());
        selected.put("yearTo", year.getLocalTo().toString());
        return selected;
    }

    private static String voucherDetailsText(SSVoucher voucher, List<SSAccount> accounts) {
        List<Map<String, Object>> rows = new java.util.ArrayList<>();
        for (SSVoucherRow row : voucher.getRows()) {
            SSAccount account = accounts == null ? row.getAccount() : accounts.stream()
                    .filter(candidate -> Objects.equals(candidate.getNumber(), row.getAccountNr()))
                    .findFirst().orElse(null);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("account", row.getAccountNr());
            item.put("description", account == null ? "" : account.getDescription());
            item.put("debit", row.getDebet() == null ? "" : money(row.getDebet()));
            item.put("credit", row.getCredit() == null ? "" : money(row.getCredit()));
            rows.add(item);
        }
        Map<String, Object> total = new LinkedHashMap<>();
        total.put("account", "Total");
        total.put("description", "");
        total.put("debit", money(accounts == null ? se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(voucher)
                : se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getDebetSum(voucher, accounts)));
        total.put("credit", money(accounts == null ? se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(voucher)
                : se.swedsoft.bookkeeping.calc.math.SSVoucherMath.getCreditSum(voucher, accounts)));
        rows.add(total);

        return "Voucher " + voucher.getNumber()
                + "\nDate: " + voucher.getLocalDate()
                + "\nDescription: " + voucher.getDescription()
                + "\n" + voucherRowsText(rows);
    }

    static String voucherRowsText(List<? extends Map<String, ?>> rows) {
        return table(rows, "No voucher rows",
                left("Account", "account"), left("Description", "description"),
                right("Debit", "debit"), right("Credit", "credit"));
    }

    private static Map<String, Object> voucherResult(ResolvedContext context,
            SSNewCompany company, SSNewAccountingYear year, SSVoucher voucher,
            VoucherValidationResult validation, boolean persist, int nextNumber) {
        Map<String, Object> selected = selectedContext(context, company, year);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", validation.valid());
        result.put("dryRun", !persist);
        result.put("selection", selected);
        result.put("number", nextNumber);
        result.put("date", voucher.getLocalDate());
        result.put("description", voucher.getDescription());
        result.put("debitTotal", money(validation.debitTotal()));
        result.put("creditTotal", money(validation.creditTotal()));
        result.put("issues", validation.issues());
        return result;
    }

    private static String voucherText(Map<String, Object> result,
            VoucherValidationResult validation) {
        return "Voucher is valid\nNumber: " + result.get("number") + "\nDebit: "
                + money(validation.debitTotal()) + "\nCredit: "
                + money(validation.creditTotal())
                + (Boolean.TRUE.equals(result.get("created")) ? "\nCreated" : "\nNo changes written");
    }

    private static CliException validationFailure(VoucherValidationResult validation) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("valid", false);
        details.put("debitTotal", money(validation.debitTotal()));
        details.put("creditTotal", money(validation.creditTotal()));
        details.put("issues", validation.issues());
        VoucherValidationIssue first = validation.issues().get(0);
        return new CliException("VOUCHER_INVALID", first.message(), details);
    }

    static CliException databaseFailure(Exception exception) {
        if (exception instanceof CliException cliException) {
            return cliException;
        }
        if (exception instanceof java.nio.file.FileAlreadyExistsException fileExists) {
            return new CliException("OUTPUT_EXISTS",
                    "Output file already exists: " + fileExists.getFile(), exception);
        }
        if (exception instanceof org.fribok.bookkeeping.dataformat.DataMigrationRequiredException) {
            return new CliException("DATABASE_MIGRATION_REQUIRED",
                    exception.getMessage() + " Run 'bokfri database migrate' to create a verified "
                            + "backup and migrate the database.", exception);
        }
        return new CliException("DATABASE_FAILED", "Could not inspect the database: "
                + exception.getMessage(), exception);
    }

    public static int execute(String[] args, PrintWriter out, PrintWriter err) {
        if (System.getProperty("logback.configurationFile") == null) {
            System.setProperty("logback.configurationFile", "logback-cli.xml");
        }
        BokfriCli root = new BokfriCli();
        CommonsCliParser parser = new CommonsCliParser(CliCommandTree.root(), root, out, err);
        try {
            return parser.execute(args);
        } catch (CliSyntaxException exception) {
            parser.report(exception);
            return 2;
        } catch (Exception exception) {
            return executionFailure(root, args, exception, err);
        }
    }

    private static int executionFailure(BokfriCli root, String[] args, Exception exception, PrintWriter err) {
        boolean internal = !(exception instanceof CliException);
        CliException failure = internal
                ? new CliException("INTERNAL_ERROR", "An unexpected error occurred.", exception)
                : (CliException) exception;
        ResolvedContext context = root.resolveContext(false, false);
        String diagnostic = null;
        String logFailure = null;
        if (internal) {
            diagnostic = CliLog.diagnostic(context.dataDir(), args, exception);
            try {
                CliLog.append(context.dataDir(), diagnostic);
            } catch (java.io.IOException logException) {
                logFailure = logException.getMessage();
            }
        }
        if (root.format == OutputFormat.json) {
            try {
                Map<String, Object> error = new LinkedHashMap<>();
                error.put("code", failure.getCode());
                error.put("message", failure.getMessage());
                if (failure.getDetails() != null) {
                    error.put("details", failure.getDetails());
                }
                if (internal) {
                    error.put("logFile", CliLog.file(context.dataDir()).toString());
                    if (root.verbose) {
                        error.put("diagnostic", diagnostic);
                    }
                    if (logFailure != null) {
                        error.put("logWriteError", logFailure);
                    }
                }
                err.println(jsonMapper().writeValueAsString(Map.of("error", error)));
            } catch (JsonProcessingException jsonException) {
                err.println(failure.getCode() + ": " + failure.getMessage());
            }
        } else {
            err.println(failure.getCode() + ": " + failure.getMessage());
            if (internal) {
                err.println("Details were written to: " + CliLog.file(context.dataDir()));
                if (logFailure != null) {
                    err.println("Could not write the log file: " + logFailure);
                }
                if (root.verbose) {
                    err.println();
                    err.print(diagnostic);
                } else {
                    err.println("Run the command again with --verbose to print diagnostic details.");
                }
            }
        }
        return internal ? 70 : 1;
    }

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        Charset charset = System.console() == null
                ? StandardCharsets.UTF_8
                : System.console().charset();
        System.setProperty("bokfri.cliCharset", charset.name());
        int exitCode = execute(args,
                new PrintWriter(new OutputStreamWriter(System.out, charset), true),
                new PrintWriter(new OutputStreamWriter(System.err, charset), true));
        System.exit(exitCode);
    }
}
