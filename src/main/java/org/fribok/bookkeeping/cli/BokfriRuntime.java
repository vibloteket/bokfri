package org.fribok.bookkeeping.cli;

import org.fribok.bookkeeping.service.backup.BackupDetails;
import org.fribok.bookkeeping.service.backup.LiveDatabaseBackupService;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierCreditCreation;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService;
import org.fribok.bookkeeping.dataformat.DataFormatException;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.HsqlEngineMigrationService;
import org.fribok.bookkeeping.dataformat.MigrationRecoveryInspector;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountPlanCatalogStore;
import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSaleValuesStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;
import org.fribok.bookkeeping.service.SaleValuesData;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSInpayment;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSOutpayment;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSStock;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.SSSupplierCreditInvoice;
import se.swedsoft.bookkeeping.data.SSSupplierInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSUnit;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * Headless database lifecycle used by command-line operations.
 *
 * <p>The runtime dispatches on the recorded data format: a normalized database (format 3)
 * is served by the normalized stores over a plain JDBC connection without starting the
 * legacy object storage, while legacy formats start SSDB exactly as before. Commands that
 * still require SSDB fail fast with {@code NORMALIZED_STORAGE_UNSUPPORTED} on a normalized
 * database instead of reading missing legacy tables.
 */
public final class BokfriRuntime implements AutoCloseable {
    private final SSDB database;
    private final Connection connection;
    private final NormalizedAccountingStore normalizedStore;
    private final NormalizedRegisterStore registerStore;
    private final NormalizedInvoiceStore invoiceStore;
    private final NormalizedInpaymentStore inpaymentStore;
    private final NormalizedSupplierInvoiceStore supplierInvoiceStore;
    private final NormalizedOutpaymentStore outpaymentStore;
    private final int dataFormat;

    private BokfriRuntime(SSDB database, int dataFormat) {
        this.database = database;
        this.dataFormat = dataFormat;
        this.connection = null;
        this.normalizedStore = null;
        this.registerStore = null;
        this.invoiceStore = null;
        this.inpaymentStore = null;
        this.supplierInvoiceStore = null;
        this.outpaymentStore = null;
    }

    private BokfriRuntime(Connection connection, int dataFormat) {
        this.database = null;
        this.dataFormat = dataFormat;
        this.connection = connection;
        this.normalizedStore = new NormalizedAccountingStore(connection, Clock.systemDefaultZone());
        this.registerStore = new NormalizedRegisterStore(connection);
        this.invoiceStore = new NormalizedInvoiceStore(connection);
        this.inpaymentStore = new NormalizedInpaymentStore(connection);
        this.supplierInvoiceStore = new NormalizedSupplierInvoiceStore(connection);
        this.outpaymentStore = new NormalizedOutpaymentStore(connection);
    }

    public static BokfriRuntime open(Path dataDir)
            throws IOException, SQLException, ClassNotFoundException {
        return open(dataDir, false);
    }

    static BokfriRuntime open(Path dataDir, boolean requireExisting)
            throws IOException, SQLException, ClassNotFoundException {
        MigrationRecoveryInspector.requireOpenable(dataDir);
        HsqlEngineMigrationService.migrateIfRequired(dataDir);
        Path databaseDirectory = dataDir.toAbsolutePath().normalize().resolve("db");
        if (!requireExisting) {
            Files.createDirectories(databaseDirectory);
        }
        boolean databaseExisted = Files.exists(databaseDirectory.resolve("JFSDB.properties"));
        Class.forName("org.hsqldb.jdbcDriver");
        String databasePath = databaseDirectory.resolve("JFSDB").toString();
        // If startup refuses the format, closing the last connection must also release the file catalog.
        String flags = requireExisting ? ";ifexists=true;shutdown=true" : ";shutdown=true";
        Connection connection = DriverManager.getConnection("jdbc:hsqldb:file:" + databasePath + flags, "sa", "");
        try {
            connection.setAutoCommit(false);
            int format = DataFormatManager.detect(connection);
            if (format > DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new DataFormatException(format, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
            }
            if (format == DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                // Domain-object constructors read defaults from the global SSDB singleton;
                // a normalized runtime must not observe stale legacy selection state since
                // the legacy store is never started. Both calls are safe without a legacy
                // connection (null selection short-circuits before any database access).
                SSDB stale = SSDB.getInstance();
                stale.setCurrentYear(null);
                stale.setCurrentCompany(null);
                return new BokfriRuntime(connection, format);
            }
            format = DataFormatManager.checkAndInitialize(connection, databaseExisted);
            SSDB database = SSDB.getInstance();
            database.startupLocal(connection);
            return new BokfriRuntime(database, format);
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                exception.addSuppressed(closeFailure);
            }
            throw exception;
        }
    }

    /** Returns whether this runtime serves the normalized schema (data format 3). */
    public boolean isNormalized() {
        return normalizedStore != null;
    }

    /** Captures committed format-3 data without releasing the engine lock before the snapshot. */
    BackupDetails backupNormalized(Path output, boolean overwrite, Path historyDirectory) throws IOException {
        if (!isNormalized()) throw new IllegalStateException("Normalized backup requires format 3");
        Path target = output.toAbsolutePath().normalize();
        Path databaseDirectory = historyDirectory.resolve("db").toRealPath();
        // Check the existing ancestor too, so a symbolic link cannot route output into the catalog.
        Path ancestor = target.getParent();
        while (ancestor != null && !Files.exists(ancestor, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            ancestor = ancestor.getParent();
        }
        if (target.startsWith(historyDirectory.toAbsolutePath().normalize().resolve("db"))
                || (ancestor != null && ancestor.toRealPath().startsWith(databaseDirectory))) {
            throw new IOException("Backup output must be outside the active database directory");
        }
        return new LiveDatabaseBackupService(connection).create(target, overwrite, historyDirectory);
    }

    /** Returns the detected data format version of the opened database. */
    public int dataFormat() {
        return dataFormat;
    }

    /**
     * Returns the legacy object storage.
     *
     * @throws CliException with code {@code NORMALIZED_STORAGE_UNSUPPORTED} when the database
     *         is normalized and the calling command has not been ported to the normalized stores
     */
    public SSDB database() {
        if (database == null) {
            throw new CliException("NORMALIZED_STORAGE_UNSUPPORTED",
                    "This command does not yet support normalized storage (data format " + dataFormat
                            + "); the accounting core is available through ported commands");
        }
        return database;
    }

    /** Returns the normalized accounting-core store. */
    public NormalizedAccountingStore normalizedStore() {
        if (normalizedStore == null) {
            throw new CliException("LEGACY_STORAGE",
                    "Normalized storage is not active for this database (data format " + dataFormat + ")");
        }
        return normalizedStore;
    }

    /** Returns the normalized register store (customers, suppliers, products). */
    public NormalizedRegisterStore registerStore() {
        if (registerStore == null) {
            throw new CliException("LEGACY_STORAGE",
                    "Normalized storage is not active for this database (data format " + dataFormat + ")");
        }
        return registerStore;
    }

    /** Returns the normalized customer invoice store. */
    public NormalizedInvoiceStore invoiceStore() {
        if (invoiceStore == null) {
            throw new CliException("LEGACY_STORAGE",
                    "Normalized storage is not active for this database (data format " + dataFormat + ")");
        }
        return invoiceStore;
    }

    /** Lists all companies from the active storage. */
    public List<SSNewCompany> getCompanies() throws SQLException {
        return isNormalized() ? normalizedStore.getCompanies() : database().getCompanies();
    }

    /** Lists only companies matching both a recognized demo name and corporate ID. */
    public List<SSNewCompany> findDemoCompanies() throws SQLException {
        return getCompanies().stream()
                .filter(org.fribok.bookkeeping.service.demo.DemoCompanyService::isRecognizedDemo).toList();
    }

    /** Replaces recognized demos; normalized removal and creation commit in one transaction. */
    public org.fribok.bookkeeping.service.demo.DemoCompanyResult recreateDemo() throws SQLException {
        if (!isNormalized()) {
            return new org.fribok.bookkeeping.service.demo.DemoCompanyService(database()).recreate();
        }
        accountPlanCatalog();
        var result = new org.fribok.bookkeeping.service.demo.NormalizedDemoCompanyService(connection).recreate();
        normalizedStore.setCurrentCompany(result.company());
        normalizedStore.setCurrentYear(normalizedStore.getYears().stream()
                .max(java.util.Comparator.comparing(SSNewAccountingYear::getLocalTo)).orElseThrow());
        return result;
    }

    /**
     * Creates a company in the active storage; normalized settings and lookup defaults commit atomically.
     * @param company validated company creation settings
     * @throws SQLException if normalized persistence fails
     * @throws IllegalArgumentException if the name is missing or already exists
     */
    public void createCompany(SSNewCompany company) throws SQLException {
        if (!isNormalized()) {
            new org.fribok.bookkeeping.service.company.CompanyService(database()).create(company);
            return;
        }
        if (company == null || company.getName() == null || company.getName().isBlank()) {
            throw new IllegalArgumentException("Company name is required");
        }
        List<SSNewCompany> companies = getCompanies();
        if (companies.stream().anyMatch(existing -> company.getName().equals(existing.getName()))) {
            throw new IllegalArgumentException("Company name already exists");
        }
        Integer previousId = company.getId();
        company.setId(Math.addExact(companies.stream().mapToInt(SSNewCompany::getId).max().orElse(-1), 1));
        try {
            normalizedStore.addCompany(company);
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                exception.addSuppressed(rollback);
            }
            company.setId(previousId);
            throw exception;
        }
    }

    private NormalizedAccountPlanCatalogStore accountPlanCatalog() throws SQLException {
        var catalog = new NormalizedAccountPlanCatalogStore(connection);
        if (!catalog.isAvailable()) {
            throw new CliException("NORMALIZED_ACCOUNT_PLAN_CATALOG_REQUIRED",
                    "This normalized database lacks the V19 account-plan catalogue. "
                            + "Recovery needs its retained legacy source/backup; "
                            + "no templates were created and no schema was changed.");
        }
        return catalog;
    }

    /** Lists global reusable account-plan templates without requiring a company or accounting year. */
    public List<SSAccountPlan> getAccountPlans() throws SQLException {
        return isNormalized() ? accountPlanCatalog().getAccountPlans() : database().getAccountPlans();
    }

    /**
     * Imports a global template, committing its header/accounts together in normalized storage.
     * @param plan template to append; normalized imports reject duplicate names
     * @throws SQLException if persistence fails
     */
    public void addAccountPlan(SSAccountPlan plan) throws SQLException {
        if (!isNormalized()) {
            database().addAccountPlan(plan);
            return;
        }
        var catalog = accountPlanCatalog();
        if (catalog.getAccountPlans().stream()
                .anyMatch(existing -> Objects.equals(existing.getName(), plan.getName()))) {
            throw new CliException("ACCOUNT_PLAN_EXISTS",
                    "An account plan named '" + plan.getName() + "' already exists");
        }
        Integer previousId = plan.getId();
        try {
            catalog.addAccountPlan(plan);
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                exception.addSuppressed(rollback);
            }
            plan.setId(previousId);
            throw exception;
        }
    }

    /**
     * Creates a year for the selected company without changing the year selection or global template.
     * @param from first day, inclusive
     * @param to last day, inclusive
     * @param plan selected reusable template
     * @return persisted year with its own account-plan copy
     * @throws SQLException if normalized persistence fails
     * @throws IllegalArgumentException if dates/template are invalid or the period overlaps
     */
    public SSNewAccountingYear createAccountingYear(java.time.LocalDate from, java.time.LocalDate to,
            SSAccountPlan plan) throws SQLException {
        if (!isNormalized()) {
            return new org.fribok.bookkeeping.service.year.AccountingYearService(database()).create(from, to, plan);
        }
        requireCurrentCompany();
        accountPlanCatalog();
        SSNewAccountingYear year = org.fribok.bookkeeping.service.year.AccountingYearService.prepare(
                from, to, plan, normalizedStore.getYears());
        year.setId(normalizedStore.nextAccountingYearId());
        year.setVouchers(new java.util.ArrayList<>());
        try {
            normalizedStore.addAccountingYear(year);
            connection.commit();
            return year;
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                exception.addSuppressed(rollback);
            }
            throw exception;
        }
    }

    /** Lists the accounting years of a company from the active storage. */
    public List<SSNewAccountingYear> getYears(SSNewCompany company) throws SQLException {
        if (isNormalized()) {
            normalizedStore.setCurrentCompany(company);
            return normalizedStore.getYears();
        }
        return database().getYearsForCompany(company);
    }

    /** Lists the accounts of the selected accounting year from the active storage. */
    public List<SSAccount> getAccounts() throws SQLException {
        return isNormalized() ? normalizedStore.getAccounts() : database().getAccounts();
    }

    /** Lists the vouchers of the selected accounting year from the active storage. */
    public List<SSVoucher> getVouchers() throws SQLException {
        return isNormalized() ? normalizedStore.getVouchers() : database().getVouchers();
    }

    /** Returns the next free voucher number in the selected accounting year. */
    public int nextVoucherNumber() throws SQLException {
        if (isNormalized()) {
            return normalizedStore.nextVoucherNumber();
        }
        return database().getLastVoucherNumber() + 1;
    }

    /**
     * Adds a voucher to the selected accounting year, assigning the next free number and
     * committing, mirroring the legacy {@code SSDB.addVoucher(voucher, false)} contract.
     */
    public void addVoucher(SSVoucher voucher) throws SQLException {
        if (isNormalized()) {
            voucher.setNumber(nextVoucherNumber());
            normalizedStore.addVoucher(voucher);
            connection.commit();
            return;
        }
        database().addVoucher(voucher, false);
    }

    /** Assigns new numbers to a normalized XLSX batch and commits it as one unit. */
    void addSpreadsheetVouchers(List<SSVoucher> vouchers) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Batch import requires normalized storage");
        if (vouchers.isEmpty()) return;
        try {
            int number = nextVoucherNumber();
            if ((long) number + vouchers.size() - 1 > Integer.MAX_VALUE) {
                throw new SQLException("Voucher numbers exhausted in selected year");
            }
            for (var voucher : vouchers) {
                voucher.setNumber(number++);
                normalizedStore.addVoucher(voucher);
            }
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            throw failure;
        }
    }

    /** Lists the customers of the selected company from the active storage. */
    public List<SSCustomer> getCustomers() throws SQLException {
        return isNormalized()
                ? registerStore.getCustomers(requireCurrentCompany().getId())
                : database().getCustomers();
    }

    /**
     * Adds a customer to the selected company, committing in normalized mode, mirroring the
     * legacy internal-commit contract of {@code SSDB.addCustomer}.
     */
    public void addCustomer(SSCustomer customer) throws SQLException {
        if (isNormalized()) {
            registerStore.addCustomer(requireCurrentCompany().getId(), customer);
            connection.commit();
            return;
        }
        database().addCustomer(customer);
    }

    /** Lists the suppliers of the selected company from the active storage. */
    public List<SSSupplier> getSuppliers() throws SQLException {
        return isNormalized()
                ? registerStore.getSuppliers(requireCurrentCompany().getId())
                : database().getSuppliers();
    }

    /** Adds a supplier to the selected company, committing in normalized mode. */
    public void addSupplier(SSSupplier supplier) throws SQLException {
        if (isNormalized()) {
            registerStore.addSupplier(requireCurrentCompany().getId(), supplier);
            connection.commit();
            return;
        }
        database().addSupplier(supplier);
    }

    /** Returns the next free outpayment number across the selected company's suppliers. */
    public int nextOutpaymentNumber() throws SQLException {
        return getSuppliers().stream().map(SSSupplier::getOutpaymentNumber)
                .filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(0) + 1;
    }

    /** Lists the products of the selected company from the active storage. */
    public List<SSProduct> getProducts() throws SQLException {
        return isNormalized()
                ? registerStore.getProducts(requireCurrentCompany().getId())
                : database().getProducts();
    }

    /** Adds a product to the selected company, committing in normalized mode. */
    public void addProduct(SSProduct product) throws SQLException {
        if (isNormalized()) {
            registerStore.addProduct(requireCurrentCompany().getId(), product);
            connection.commit();
            return;
        }
        database().addProduct(product);
    }

    /** Lists the customer invoices of the selected company from the active storage. */
    public List<SSInvoice> getInvoices() throws SQLException {
        return isNormalized()
                ? invoiceStore.getInvoices(requireCurrentCompany().getId())
                : database().getInvoices();
    }

    /**
     * Returns the number the next created invoice receives, mirroring the legacy contract:
     * one above the greater of the highest existing number and the company's "invoice"
     * auto-increment counter.
     */
    public int nextInvoiceNumber() throws SQLException {
        if (isNormalized()) {
            return invoiceStore.nextInvoiceNumber(requireCurrentCompany().getId());
        }
        SSDB database = database();
        return database.getInvoices().stream()
                .map(SSInvoice::getNumber)
                .filter(java.util.Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(database.getCurrentCompany().getAutoIncrement().getNumber("invoice")) + 1;
    }

    /** Adds an unbooked invoice to the selected company, committing in normalized mode. */
    public void addInvoice(SSInvoice invoice) throws SQLException {
        if (isNormalized()) {
            invoice.setNumber(invoiceStore.nextInvoiceNumber(requireCurrentCompany().getId()));
            invoiceStore.addInvoice(requireCurrentCompany().getId(), invoice);
            connection.commit();
            return;
        }
        database().addInvoice(invoice);
    }

    /** Returns the normalized inpayment store. */
    public NormalizedInpaymentStore inpaymentStore() {
        if (inpaymentStore == null) {
            throw new CliException("LEGACY_STORAGE",
                    "Normalized storage is not active for this database (data format " + dataFormat + ")");
        }
        return inpaymentStore;
    }

    /** Compresses a journal using the selected normalized context or the legacy compatibility path. */
    public SSVoucher compressVoucher(SSVoucher voucher) throws SQLException {
        return isNormalized()
                ? se.swedsoft.bookkeeping.calc.math.SSVoucherMath.compress(
                        voucher, getAccounts(), getProjects(), getResultUnits())
                : se.swedsoft.bookkeeping.calc.math.SSVoucherMath.compress(voucher);
    }

    /** Finds an invoice of the selected company by number in the active storage. */
    public java.util.Optional<SSInvoice> findInvoice(int number) throws SQLException {
        return getInvoices().stream()
                .filter(java.util.Objects::nonNull)
                .filter(invoice -> invoice.getNumber() != null && invoice.getNumber() == number)
                .findFirst();
    }

    /** Outstanding invoice balance in the active storage. */
    public java.math.BigDecimal invoiceBalance(SSInvoice invoice) throws SQLException {
        if (!isNormalized()) {
            return se.swedsoft.bookkeeping.calc.math.SSInvoiceMath.getSaldo(invoice);
        }
        if (invoice.getType() == se.swedsoft.bookkeeping.data.common.SSInvoiceType.CASH) {
            return java.math.BigDecimal.ZERO;
        }
        boolean roundingOff = currentCompany().isRoundingOff();
        int companyId = currentCompany().getId();
        return se.swedsoft.bookkeeping.calc.math.SSSaleMath.getTotalSum(invoice, roundingOff)
                .subtract(invoiceStore.creditInvoiceSum(companyId, invoice.getNumber(), roundingOff))
                .subtract(invoiceStore.inpaymentSum(companyId, invoice.getNumber()))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    /** Builds an account-plan view for the selected year from the active storage. */
    public se.swedsoft.bookkeeping.data.SSAccountPlan currentAccountPlan() throws SQLException {
        if (isNormalized()) {
            se.swedsoft.bookkeeping.data.SSAccountPlan plan =
                    new se.swedsoft.bookkeeping.data.SSAccountPlan();
            plan.setAccounts(getAccounts());
            return plan;
        }
        return database().getCurrentAccountPlan();
    }

    /** Returns the current value of a company auto-increment counter (0 when absent). */
    public int counterValue(String counter) throws SQLException {
        if (isNormalized()) {
            return registerStore.autoIncrementValue(requireCurrentCompany().getId(), counter);
        }
        return database().getCurrentCompany().getAutoIncrement().getNumber(counter);
    }

    /** Increments a company auto-increment counter, mirroring the legacy company update. */
    public void bumpCounter(String counter) throws SQLException {
        if (isNormalized()) {
            registerStore.bumpAutoIncrement(requireCurrentCompany().getId(), counter);
            return;
        }
        SSNewCompany company = database().getCurrentCompany();
        company.getAutoIncrement().doAutoIncrement(counter);
        database().updateCompany(company);
    }

    /** Plans a normalized booked-invoice credit using a unique business number and stable source identity. */
    public org.fribok.bookkeeping.service.creditinvoice.NormalizedCustomerCreditService.Plan planCustomerCredit(
            int invoiceNumber, java.time.LocalDate date, java.math.BigDecimal amount) throws SQLException {
        int company = requireCurrentCompany().getId();
        var year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        var matches = invoiceStore.listInvoices(company).stream()
                .filter(item -> java.util.Objects.equals(item.document().getNumber(), invoiceNumber)).toList();
        if (matches.isEmpty()) throw new CliException("INVOICE_NOT_FOUND", "No invoice has number " + invoiceNumber);
        if (matches.size() != 1) throw new CliException("CREDIT_INVOICE_INVALID", "Original invoice number is ambiguous");
        return new org.fribok.bookkeeping.service.creditinvoice.NormalizedCustomerCreditService(connection, Clock.systemUTC())
                .plan(company, year.getId(), matches.get(0).id(), date, amount);
    }

    /** Creates and commits a normalized credit correction once, without posting or changing the original. */
    public SSCreditInvoice commitCustomerCredit(
            org.fribok.bookkeeping.service.creditinvoice.NormalizedCustomerCreditService.Plan plan) throws SQLException {
        if (plan.companyId() != requireCurrentCompany().getId() || normalizedStore().getCurrentYear() == null
                || plan.yearId() != normalizedStore().getCurrentYear().getId()) {
            throw new SQLException("Credit plan does not match current selection");
        }
        var created = new org.fribok.bookkeeping.service.creditinvoice.NormalizedCustomerCreditService(
                connection, Clock.systemUTC()).create(plan);
        try { connection.commit(); }
        catch (SQLException failure) {
            try { connection.rollback(); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
        return created.credit();
    }

    /** Plans a normalized customer journal without legacy globals or SQL writes. */
    public NormalizedCustomerJournalService.Plan planCustomerJournal(
            boolean credit, java.time.LocalDate from, java.time.LocalDate to) throws SQLException {
        SSNewCompany company = requireCurrentCompany();
        SSNewAccountingYear year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        var service = new NormalizedCustomerJournalService(
                connection, Clock.systemUTC());
        return credit ? service.planCredits(company.getId(), year.getId(), from, to)
                : service.planInvoices(company.getId(), year.getId(), from, to);
    }

    /** Posts and commits a validated normalized customer journal as one application operation. */
    public NormalizedCustomerJournalService.Posted commitCustomerJournal(
            NormalizedCustomerJournalService.Plan plan) throws SQLException {
        if (plan.companyId() != requireCurrentCompany().getId()
                || normalizedStore().getCurrentYear() == null
                || plan.yearId() != normalizedStore().getCurrentYear().getId()) {
            throw new SQLException("Journal plan does not match current selection");
        }
        var posted = new NormalizedCustomerJournalService(
                connection, Clock.systemUTC()).post(plan);
        try {
            connection.commit();
        } catch (SQLException failure) {
            try { connection.rollback(); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
        return posted;
    }

    /** Plans a normalized supplier journal without legacy globals or SQL writes. */
    public NormalizedSupplierJournalService.Plan planSupplierJournal(
            boolean credit, java.time.LocalDate from, java.time.LocalDate to) throws SQLException {
        SSNewCompany company = requireCurrentCompany();
        SSNewAccountingYear year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        var service = new NormalizedSupplierJournalService(
                connection, Clock.systemUTC());
        return credit ? service.planCredits(company.getId(), year.getId(), from, to)
                : service.planInvoices(company.getId(), year.getId(), from, to);
    }

    /** Posts and commits a validated normalized supplier journal as one application operation. */
    public NormalizedSupplierJournalService.Posted commitSupplierJournal(
            NormalizedSupplierJournalService.Plan plan) throws SQLException {
        if (plan.companyId() != requireCurrentCompany().getId()
                || normalizedStore().getCurrentYear() == null
                || plan.yearId() != normalizedStore().getCurrentYear().getId()) {
            throw new SQLException("Journal plan does not match current selection");
        }
        var posted = new NormalizedSupplierJournalService(
                connection, Clock.systemUTC()).post(plan);
        try {
            connection.commit();
        } catch (SQLException failure) {
            try { connection.rollback(); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
        return posted;
    }

    /** Marks an invoice as booked and stores its voucher snapshot in the active storage. */
    public void markInvoiceEntered(SSInvoice invoice) throws SQLException {
        if (isNormalized()) {
            invoiceStore.markInvoiceEntered(requireCurrentCompany().getId(),
                    invoice.getNumber(), invoice.getStoredVoucher());
            return;
        }
        database().updateInvoice(invoice);
    }

    /** Generates the booking voucher for an invoice or credit invoice in the active storage. */
    public SSVoucher generateInvoiceVoucher(SSInvoice invoice) throws SQLException {
        if (isNormalized()) {
            return invoice.generateVoucher(currentAccountPlan(),
                    currentCompany().isRoundingOff(), getProjects(), getResultUnits());
        }
        return invoice.generateVoucher();
    }

    /** Generates the booking voucher for a supplier invoice or credit in the active storage. */
    public SSVoucher generateSupplierInvoiceVoucher(SSSupplierInvoice invoice)
            throws SQLException {
        if (isNormalized()) {
            return invoice.generateVoucher(currentAccountPlan(), getProjects(), getResultUnits());
        }
        return invoice.generateVoucher();
    }

    NormalizedPaymentJournalService.Plan planPaymentJournal(NormalizedPaymentJournalService.Direction direction,
            java.time.LocalDate from, java.time.LocalDate to) throws SQLException {
        var year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        return new NormalizedPaymentJournalService(connection, Clock.systemUTC())
                .plan(direction, requireCurrentCompany().getId(), year.getId(), from, to);
    }

    int commitPaymentJournal(NormalizedPaymentJournalService.Plan plan) throws SQLException {
        var year = normalizedStore().getCurrentYear();
        if (year == null || year.getId() != plan.preview().year()
                || requireCurrentCompany().getId() != plan.preview().company()) {
            throw new SQLException("Payment journal plan does not match current selection");
        }
        var posted = new NormalizedPaymentJournalService(connection, Clock.systemUTC()).post(plan);
        connection.commit();
        return posted.voucherNumber();
    }

    /** Marks a credit invoice as booked and stores its voucher snapshot. */
    public void markCreditInvoiceEntered(SSCreditInvoice invoice) throws SQLException {
        if (isNormalized()) {
            invoiceStore.markCreditInvoiceEntered(requireCurrentCompany().getId(),
                    invoice.getNumber(), invoice.getStoredVoucher());
            return;
        }
        database().updateCreditInvoice(invoice);
    }

    /** Marks a supplier invoice as booked and stores its voucher snapshot. */
    public void markSupplierInvoiceEntered(SSSupplierInvoice invoice) throws SQLException {
        if (isNormalized()) {
            supplierInvoiceStore.markSupplierInvoiceEntered(requireCurrentCompany().getId(),
                    invoice.getNumber(), invoice.getVoucher());
            return;
        }
        database().updateSupplierInvoice(invoice);
    }

    /** Marks a supplier credit invoice as booked and stores its voucher snapshot. */
    public void markSupplierCreditInvoiceEntered(SSSupplierCreditInvoice invoice)
            throws SQLException {
        if (isNormalized()) {
            supplierInvoiceStore.markSupplierCreditInvoiceEntered(requireCurrentCompany().getId(),
                    invoice.getNumber(), invoice.getVoucher());
            return;
        }
        database().updateSupplierCreditInvoice(invoice);
    }

    /** Lists the credit invoices of the selected company from the active storage. */
    public List<SSCreditInvoice> getCreditInvoices() throws SQLException {
        return isNormalized()
                ? invoiceStore.getCreditInvoices(requireCurrentCompany().getId())
                : database().getCreditInvoices();
    }

    /** Returns the number the next created credit invoice receives in the active storage. */
    public int nextCreditInvoiceNumber() throws SQLException {
        if (isNormalized()) {
            return invoiceStore.nextCreditInvoiceNumber(requireCurrentCompany().getId());
        }
        return new org.fribok.bookkeeping.service.creditinvoice.CreditInvoiceService(database())
                .nextNumber();
    }

    /** Adds a credit invoice to the selected company, committing in normalized mode. */
    public void addCreditInvoice(SSCreditInvoice creditInvoice) throws SQLException {
        if (isNormalized()) {
            creditInvoice.setNumber(
                    invoiceStore.nextCreditInvoiceNumber(requireCurrentCompany().getId()));
            invoiceStore.addCreditInvoice(requireCurrentCompany().getId(), creditInvoice);
            connection.commit();
            return;
        }
        database().addCreditInvoice(creditInvoice);
    }

    /** Lists the inpayments of the selected company from the active storage. */
    public List<SSInpayment> getInpayments() throws SQLException {
        return isNormalized()
                ? inpaymentStore.getInpayments(requireCurrentCompany().getId())
                : database().getInpayments();
    }

    /** Returns the number the next created inpayment receives in the active storage. */
    public int nextInpaymentNumber() throws SQLException {
        if (isNormalized()) {
            return inpaymentStore.nextInpaymentNumber(requireCurrentCompany().getId());
        }
        return new org.fribok.bookkeeping.service.inpayment.InpaymentService(database())
                .nextNumber();
    }

    /** Adds an inpayment to the selected company, committing in normalized mode. */
    public void addInpayment(SSInpayment inpayment) throws SQLException {
        if (isNormalized()) {
            inpayment.setNumber(
                    inpaymentStore.nextInpaymentNumber(requireCurrentCompany().getId()));
            inpaymentStore.addInpayment(requireCurrentCompany().getId(), inpayment);
            connection.commit();
            return;
        }
        database().addInpayment(inpayment);
    }

    /** Returns the normalized outpayment store. */
    public NormalizedOutpaymentStore outpaymentStore() {
        if (outpaymentStore == null) {
            throw new CliException("LEGACY_STORAGE",
                    "Normalized storage is not active for this database (data format " + dataFormat + ")");
        }
        return outpaymentStore;
    }

    /** Reads all-time stock for the supplied selected-company register without legacy cache access. */
    public SSStock normalizedStock(List<SSProduct> products) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Normalized storage is required");
        return new NormalizedStockStore(connection).read(requireCurrentCompany().getId(), products);
    }

    /** Reads report-only sale projections from the selected normalized company. */
    public SaleValuesData normalizedSaleValues() throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Normalized storage is required");
        return new NormalizedSaleValuesStore(connection)
                .read(requireCurrentCompany().getId());
    }

    /** Lists the supplier invoices of the selected company from the active storage. */
    public List<SSSupplierInvoice> getSupplierInvoices() throws SQLException {
        return isNormalized()
                ? supplierInvoiceStore.getSupplierInvoices(requireCurrentCompany().getId())
                : database().getSupplierInvoices();
    }

    /** Finds a supplier invoice of the selected company by number in the active storage. */
    public java.util.Optional<SSSupplierInvoice> findSupplierInvoice(int number)
            throws SQLException {
        return getSupplierInvoices().stream()
                .filter(java.util.Objects::nonNull)
                .filter(invoice -> invoice.getNumber() != null && invoice.getNumber() == number)
                .findFirst();
    }

    /** Returns the next supplier invoice number in the active storage. */
    public int nextSupplierInvoiceNumber() throws SQLException {
        if (isNormalized()) {
            return supplierInvoiceStore.nextSupplierInvoiceNumber(
                    requireCurrentCompany().getId());
        }
        return new org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceService(
                database()).nextNumber();
    }

    /** Adds a supplier invoice to the selected company, committing in normalized mode. */
    public void addSupplierInvoice(SSSupplierInvoice invoice) throws SQLException {
        if (isNormalized()) {
            invoice.setNumber(supplierInvoiceStore.nextSupplierInvoiceNumber(
                    requireCurrentCompany().getId()));
            supplierInvoiceStore.addSupplierInvoice(requireCurrentCompany().getId(), invoice);
            connection.commit();
            return;
        }
        database().addSupplierInvoice(invoice);
    }

    /** Outstanding supplier invoice balance in the active storage. */
    public java.math.BigDecimal supplierInvoiceBalance(SSSupplierInvoice invoice)
            throws SQLException {
        if (!isNormalized()) {
            return se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.getSaldo(invoice);
        }
        int companyId = requireCurrentCompany().getId();
        return se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath.getTotalSum(invoice)
                .subtract(supplierInvoiceStore.supplierCreditInvoiceSum(companyId,
                        invoice.getNumber()))
                .subtract(outpaymentStore.outpaymentSum(companyId, invoice.getNumber()));
    }

    /** Lists the supplier credit invoices of the selected company from the active storage. */
    public List<SSSupplierCreditInvoice> getSupplierCreditInvoices() throws SQLException {
        return isNormalized()
                ? supplierInvoiceStore.getSupplierCreditInvoices(requireCurrentCompany().getId())
                : database().getSupplierCreditInvoices();
    }

    /** Plans against the selected normalized company/year and commits only for create. */
    SSSupplierCreditInvoice normalizedSupplierCredit(int invoiceNumber, java.time.LocalDate date,
            java.math.BigDecimal amount, boolean persist) throws SQLException {
        int company = requireCurrentCompany().getId();
        var year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        // The CLI has only read selection data so far; start a fresh snapshot for the operation.
        connection.rollback();
        connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        var matches = supplierInvoiceStore.listSupplierInvoices(company).stream()
                .filter(item -> Objects.equals(item.document().getNumber(), invoiceNumber)).toList();
        if (matches.isEmpty()) {
            throw new CliException("SUPPLIER_INVOICE_NOT_FOUND", "No supplier invoice has number " + invoiceNumber);
        }
        if (matches.size() != 1) throw new IllegalArgumentException("Original supplier invoice number is ambiguous");
        var service = new NormalizedSupplierCreditCreation(connection, Clock.systemUTC());
        var plan = service.plan(company, year.getId(), matches.getFirst().id(), date, amount);
        if (!persist) {
            connection.rollback();
            return plan.credit();
        }
        var saved = service.create(plan);
        try {
            connection.commit();
        } catch (SQLException failure) {
            throw new CliException("SUPPLIER_CREDIT_COMMIT_UNKNOWN",
                    "Supplier credit commit outcome is unknown; inspect the database before retrying", failure);
        }
        return saved.credit();
    }

    /** Returns the next supplier credit invoice number in legacy storage. */
    public int nextSupplierCreditInvoiceNumber() {
        return new org.fribok.bookkeeping.service.suppliercreditinvoice
                .SupplierCreditInvoiceService(database()).nextNumber();
    }

    /** Adds a supplier credit invoice through legacy storage only. */
    public void addSupplierCreditInvoice(SSSupplierCreditInvoice creditInvoice) {
        database().addSupplierCreditInvoice(creditInvoice);
    }

    /** Lists the outpayments of the selected company from the active storage. */
    public List<SSOutpayment> getOutpayments() throws SQLException {
        return isNormalized()
                ? outpaymentStore.getOutpayments(requireCurrentCompany().getId())
                : database().getOutpayments();
    }

    /** Returns the number the next created outpayment receives in the active storage. */
    public int nextOutpaymentVoucherNumber() throws SQLException {
        if (isNormalized()) {
            return outpaymentStore.nextOutpaymentNumber(requireCurrentCompany().getId());
        }
        return new org.fribok.bookkeeping.service.outpayment.OutpaymentService(database())
                .nextNumber();
    }

    /** Adds an outpayment to the selected company, committing in normalized mode. */
    public void addOutpayment(SSOutpayment outpayment) throws SQLException {
        if (isNormalized()) {
            outpayment.setNumber(
                    outpaymentStore.nextOutpaymentNumber(requireCurrentCompany().getId()));
            outpaymentStore.addOutpayment(requireCurrentCompany().getId(), outpayment);
            connection.commit();
            return;
        }
        database().addOutpayment(outpayment);
    }

    /** Finds a customer of the selected company by number in the active storage. */
    public java.util.Optional<SSCustomer> findCustomer(String number) throws SQLException {
        if (isNormalized()) {
            return getCustomers().stream()
                    .filter(customer -> java.util.Objects.equals(number, customer.getNumber()))
                    .findFirst();
        }
        return database().getCustomer(number);
    }

    /** Finds a supplier of the selected company by number in the active storage. */
    public java.util.Optional<SSSupplier> findSupplier(String number) throws SQLException {
        // SSDB has no by-number supplier lookup, so both modes filter the company list.
        return getSuppliers().stream()
                .filter(supplier -> java.util.Objects.equals(number, supplier.getNumber()))
                .findFirst();
    }

    /** Finds a product of the selected company by number in the active storage. */
    public java.util.Optional<SSProduct> findProduct(String number) throws SQLException {
        if (isNormalized()) {
            return getProducts().stream()
                    .filter(product -> java.util.Objects.equals(number, product.getNumber()))
                    .findFirst();
        }
        return database().getProduct(number);
    }

    /** Returns the selected company in the active storage. */
    public SSNewCompany currentCompany() {
        return isNormalized()
                ? normalizedStore.getCurrentCompany()
                : database().getCurrentCompany();
    }

    /** Lists the projects of the selected company from the active storage. */
    public List<SSNewProject> getProjects() throws SQLException {
        return isNormalized()
                ? registerStore.getProjects(requireCurrentCompany().getId())
                : database().getProjects();
    }

    /** Lists the result units of the selected company from the active storage. */
    public List<SSNewResultUnit> getResultUnits() throws SQLException {
        return isNormalized()
                ? registerStore.getResultUnits(requireCurrentCompany().getId())
                : database().getResultUnits();
    }

    /** Returns the opening-balance service bound to the active storage. */
    public org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService openingBalanceService() {
        return isNormalized()
                ? new org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService(
                        normalizedStore())
                : new org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService(
                        database());
    }

    /** Atomically replaces the selected year and company dimensions from a detached SIE graph. */
    public void replaceSieYear(
            se.swedsoft.bookkeeping.importexport.sie.SSSIEImporter.ReplacementData replacement) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Explicit replacement requires normalized storage");
        try {
            normalizedStore.replaceAccountingYear(replacement.year());
            registerStore.replaceDimensions(normalizedStore.getCurrentCompany().getId(), replacement.year().getId(),
                    replacement.projects(), replacement.resultUnits());
            connection.commit();
            normalizedStore.setCurrentYear(replacement.year());
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                exception.addSuppressed(rollbackFailure);
            }
            throw exception;
        }
    }

    /** Builds singleton-free voucher-import inputs for the selected normalized year. */
    public se.swedsoft.bookkeeping.importexport.sie.SSSIEImporter.ImportContext sieImportContext(
            SSNewAccountingYear year) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Explicit import requires normalized storage");
        return new se.swedsoft.bookkeeping.importexport.sie.SSSIEImporter.ImportContext(
                hydrateYear(year), getProjects(), getResultUnits());
    }

    /** Persists pre-numbered SIE vouchers atomically, rolling back the entire batch on failure. */
    public void addSieVouchers(List<SSVoucher> vouchers) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Batch import requires normalized storage");
        try {
            for (SSVoucher voucher : vouchers) normalizedStore.addVoucher(voucher);
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            try {
                connection.rollback();
            } catch (SQLException rollbackFailure) {
                exception.addSuppressed(rollbackFailure);
            }
            throw exception;
        }
    }

    /** Builds the explicit, hydrated context used by normalized SIE exports. */
    public se.swedsoft.bookkeeping.importexport.sie.SSSIEExporter.ExportContext sieExportContext(
            SSNewCompany company, SSNewAccountingYear year) throws SQLException {
        if (!isNormalized()) {
            throw new IllegalStateException("Explicit SIE context is only needed for normalized storage");
        }
        hydrateYear(year);
        year.setBudget(normalizedStore.getBudget(year));
        SSNewAccountingYear previous = normalizedStore.getYears().stream()
                .filter(candidate -> candidate.getLocalTo().plusDays(1).equals(year.getLocalFrom()))
                .findFirst().orElse(null);
        if (previous != null) {
            hydrateYear(previous);
            previous.setBudget(normalizedStore.getBudget(previous));
        }
        return new se.swedsoft.bookkeeping.importexport.sie.SSSIEExporter.ExportContext(
                company, year, previous, getProjects(), getResultUnits());
    }

    /**
     * Hydrates company-scoped years and the selected budget for normalized income PDFs.
     * All company years are retained to preserve legacy calendar-date comparison semantics,
     * including fiscal years that do not align with January and December.
     * @param year selected accounting year
     * @return explicit result-calculation inputs
     * @throws SQLException if reading fails
     */
    public se.swedsoft.bookkeeping.calc.SSResultCalculator.Context resultReportContext(
            SSNewAccountingYear year) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Explicit result context requires normalized storage");
        hydrateYear(year);
        year.setBudget(normalizedStore.getBudget(year));
        List<SSNewAccountingYear> years = new java.util.ArrayList<>();
        for (SSNewAccountingYear candidate : normalizedStore.getYears()) {
            years.add(candidate.getId().equals(year.getId()) ? year : hydrateYear(candidate));
        }
        return new se.swedsoft.bookkeeping.calc.SSResultCalculator.Context(years, getProjects(), getResultUnits());
    }

    /** Creates a VAT service bound to the selected storage backend. */
    public org.fribok.bookkeeping.service.vat.VatService vatService(SSNewAccountingYear year)
            throws SQLException {
        if (isNormalized()) {
            return new org.fribok.bookkeeping.service.vat.VatService(hydrateYear(year), voucher -> {
                throw new CliException("VAT_SETTLEMENT_APPROVAL_REQUIRED",
                        "Format 3 VAT settlement posting requires reviewed history and overlap protection. "
                                + "Preview remains available; no voucher was written.");
            });
        }
        database().init(false);
        return new org.fribok.bookkeeping.service.vat.VatService(database());
    }

    /** Lists the voucher templates of the selected company from the active storage. */
    public List<se.swedsoft.bookkeeping.data.SSVoucherTemplate> getVoucherTemplates()
            throws SQLException {
        return isNormalized()
                ? normalizedStore.getVoucherTemplates()
                : database().getVoucherTemplates();
    }

    /**
     * Adds or replaces a voucher template of the selected company, committing in normalized
     * mode, mirroring the legacy internal-commit contract of {@code SSDB.addVoucherTemplate}.
     */
    public void addVoucherTemplate(se.swedsoft.bookkeeping.data.SSVoucherTemplate template)
            throws SQLException {
        if (isNormalized()) {
            normalizedStore.addVoucherTemplate(template);
            connection.commit();
            return;
        }
        database().addVoucherTemplate(template);
    }

    /** Lists the shared currency lookup from the active storage. */
    public List<SSCurrency> getCurrencies() throws SQLException {
        return isNormalized() ? registerStore.getCurrencies() : database().getCurrencies();
    }

    /** Lists the shared unit lookup from the active storage. */
    public List<SSUnit> getUnits() throws SQLException {
        return isNormalized() ? registerStore.getUnits() : database().getUnits();
    }

    /** Lists the shared payment term lookup from the active storage. */
    public List<SSPaymentTerm> getPaymentTerms() throws SQLException {
        return isNormalized() ? registerStore.getPaymentTerms() : database().getPaymentTerms();
    }

    private SSNewCompany requireCurrentCompany() {
        SSNewCompany company = normalizedStore().getCurrentCompany();
        if (company == null) {
            throw new CliException("COMPANY_REQUIRED", "No company is selected");
        }
        return company;
    }

    public SSNewCompany selectCompany(int companyId) throws SQLException {
        if (isNormalized()) {
            SSNewCompany company = getCompanies().stream()
                    .filter(candidate -> candidate.getId().equals(companyId))
                    .findFirst()
                    .orElseThrow(() -> new CliException("COMPANY_NOT_FOUND",
                            "No company has id " + companyId));
            normalizedStore.setCurrentCompany(company);
            return normalizedStore.getCurrentCompany();
        }
        SSNewCompany company = database.getCompanies().stream()
                .filter(candidate -> candidate.getId().equals(companyId))
                .findFirst()
                .orElseThrow(() -> new CliException("COMPANY_NOT_FOUND",
                        "No company has id " + companyId));
        database.setCurrentCompany(company);
        return database.getCurrentCompany();
    }

    public SSNewAccountingYear selectYear(SSNewCompany company, int yearId) throws SQLException {
        if (isNormalized()) {
            normalizedStore.setCurrentCompany(company);
            SSNewAccountingYear year = normalizedStore.getYears().stream()
                    .filter(candidate -> candidate.getId().equals(yearId))
                    .findFirst()
                    .orElseThrow(() -> new CliException("YEAR_NOT_FOUND",
                            "Company " + company.getId()
                                    + " has no accounting year with id " + yearId));
            normalizedStore.setCurrentYear(year);
            return normalizedStore.getCurrentYear();
        }
        List<SSNewAccountingYear> years = database.getYearsForCompany(company);
        SSNewAccountingYear year = years.stream()
                .filter(candidate -> candidate.getId().equals(yearId))
                .findFirst()
                .orElseThrow(() -> new CliException("YEAR_NOT_FOUND",
                        "Company " + company.getId() + " has no accounting year with id " + yearId));
        database.setCurrentYear(year);
        return database.getCurrentYear();
    }

    /**
     * Loads the year's account plan, opening balances and vouchers onto the domain object
     * in normalized mode, where years are read without their object graph. Voucher rows get
     * their account objects bound from the year's accounts so {@code SSVoucherRow.getAccount()}
     * never touches the legacy singleton. Legacy years arrive fully populated through SSDB and
     * are returned unchanged.
     */
    public SSNewAccountingYear hydrateYear(SSNewAccountingYear year) throws SQLException {
        if (!isNormalized()) {
            return year;
        }
        if (year.getAccountPlan().getAccounts().isEmpty()) {
            year.getAccountPlan().setAccounts(normalizedStore.getAccounts(year));
        }
        List<SSAccount> accounts = year.getAccountPlan().getAccounts();
        java.util.Map<SSAccount, java.math.BigDecimal> inBalance = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<Integer, java.math.BigDecimal> entry
                : normalizedStore.getOpeningBalances(year).entrySet()) {
            SSAccount account = year.getAccountPlan().getAccount(entry.getKey());
            if (account != null) {
                inBalance.put(account, entry.getValue());
            }
        }
        year.setInBalance(inBalance);
        List<SSVoucher> vouchers = normalizedStore.getVouchers(year);
        for (SSVoucher voucher : vouchers) {
            for (se.swedsoft.bookkeeping.data.SSVoucherRow row : voucher.getRows()) {
                row.getAccount(accounts);
            }
        }
        year.setVouchers(vouchers);
        return year;
    }

    @Override
    public void close() {
        if (database != null) {
            database.setCurrentYear(null);
            database.setCurrentCompany(null);
            database.clearLists();
            database.shutdown();
            return;
        }
        if (connection != null) {
            // Discard uncommitted work, then shut the HSQLDB file database down cleanly.
            // Cleanup failures are intentionally swallowed here, matching the legacy
            // SSDB.shutdown() behaviour; HSQLDB recovers from its log on the next open.
            try {
                connection.rollback();
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SHUTDOWN");
                }
                connection.close();
            } catch (SQLException ignored) {
                // nothing sensible to do while the process is shutting down
            }
        }
    }
}
