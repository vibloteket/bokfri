package org.fribok.bookkeeping.cli;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.application.NormalizedFileApplication;
import org.fribok.bookkeeping.service.backup.BackupDetails;
import org.fribok.bookkeeping.service.backup.LiveDatabaseBackupService;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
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
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Address;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Details;
import se.swedsoft.bookkeeping.data.SSAddress;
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
    private final NormalizedApplicationOwner applicationOwner;
    private NormalizedApplicationOwner.Selection applicationSelection;

    private BokfriRuntime(SSDB database, int dataFormat) {
        this.database = database;
        this.dataFormat = dataFormat;
        this.connection = null;
        this.applicationOwner = null;
        this.normalizedStore = null;
        this.registerStore = null;
        this.invoiceStore = null;
        this.inpaymentStore = null;
        this.supplierInvoiceStore = null;
        this.outpaymentStore = null;
    }

    private BokfriRuntime(Connection connection, int dataFormat, Path dataDir) {
        this.database = null;
        this.dataFormat = dataFormat;
        this.connection = connection;
        this.applicationOwner = NormalizedFileApplication.openExisting(dataDir, Clock.systemUTC());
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
                return new BokfriRuntime(connection, format, dataDir);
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
        if (hasCurrentSchema()) {
            commitWithOutcome("COMPANY_CREATE_COMMIT_UNKNOWN", () -> {
                applicationOwner.createPreparedCompany(company);
                return null;
            });
            return;
        }
        // Older verified catalogs retain the existing typed creation path without upgrading.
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
        if (hasCurrentSchema()) {
            try {
                plan.setId(applicationOwner.importAccountPlan(plan));
                return;
            } catch (NormalizedApplicationOwner.DuplicateAccountPlanException duplicate) {
                throw new CliException("ACCOUNT_PLAN_EXISTS", duplicate.getMessage(), duplicate);
            } catch (SQLException | RuntimeException failure) {
                if (!applicationOwner.isBlocked()) throw failure;
                throw new CliException("ACCOUNT_PLAN_IMPORT_COMMIT_UNKNOWN",
                        "Account-plan import outcome is unknown; inspect the database before retrying", failure);
            }
        }
        // Recovered older catalogues retain their existing import support without schema changes.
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
        var company = requireCurrentCompany();
        accountPlanCatalog();
        if (!hasCurrentSchema()) return createYearOnOlderSchema(from, to, plan);
        var years = normalizedStore.getYears();
        var current = normalizedStore.getCurrentYear();
        var anchor = current == null ? years.stream().findFirst().orElse(null) : current;
        if (plan == null || plan.getId() == null) throw new IllegalArgumentException("Account plan is required");
        NormalizedApplicationOwner.Year created;
        try {
            var review = anchor == null ? applicationOwner.previewFirstYear(company.getId(), from, to, plan.getId())
                    : applicationOwner.previewYear(applicationOwner.select(company.getId(), anchor.getId()),
                            from, to, plan.getId());
            created = applicationOwner.createYear(review);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("YEAR_CREATE_COMMIT_UNKNOWN",
                    "Year creation outcome is unknown; inspect the database before retrying", failure);
        }
        var stored = normalizedStore.getYears().stream().filter(candidate -> candidate.getId() == created.id())
                .findFirst().orElseThrow(() -> new SQLException("Year created but cannot be reloaded; do not retry"));
        return hydrateYear(stored);
    }

    private boolean hasCurrentSchema() throws SQLException {
        try {
            var migrations = org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations.load();
            return new org.fribok.bookkeeping.dataformat.SchemaMigrationRunner(Clock.systemUTC())
                    .validateInstalled(connection, migrations).size() == migrations.size();
        } catch (IOException failure) {
            throw new SQLException("Cannot load packaged normalized schema history", failure);
        }
    }

    /** Retains recovered V19 catalogue support without silently upgrading the database. */
    private SSNewAccountingYear createYearOnOlderSchema(java.time.LocalDate from, java.time.LocalDate to,
            SSAccountPlan plan) throws SQLException {
        var year = org.fribok.bookkeeping.service.year.AccountingYearService.prepare(
                from, to, plan, normalizedStore.getYears());
        year.setId(normalizedStore.nextAccountingYearId());
        year.setVouchers(new java.util.ArrayList<>());
        try {
            normalizedStore.addAccountingYear(year);
            connection.commit();
            return year;
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            throw failure;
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

    int prepareManualVoucher(org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Draft draft,
            boolean post) throws SQLException {
        var commands = selectApplicationYear().vouchers();
        try {
            var review = commands.preview(draft);
            return post ? commands.post(review) : review.number();
        } catch (IllegalArgumentException invalid) {
            throw new CliException("VOUCHER_INVALID", invalid.getMessage(), invalid);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("VOUCHER_CREATE_COMMIT_UNKNOWN",
                    "Voucher commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    /** Assigns new numbers to a normalized XLSX batch and commits it as one unit. */
    void addSpreadsheetVouchers(List<SSVoucher> vouchers) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Batch import requires normalized storage");
        if (vouchers.isEmpty()) return;
        try {
            selectApplicationYear().addSpreadsheetVouchers(vouchers);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("VOUCHER_IMPORT_COMMIT_UNKNOWN",
                    "Voucher import commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    NormalizedApplicationOwner.CustomerRevenueSnapshot customerRevenueSnapshot(SSNewAccountingYear year)
            throws SQLException {
        if (hasCurrentSchema()) return selectApplicationYear().customerRevenue();
        return new NormalizedApplicationOwner.CustomerRevenueSnapshot(requireCurrentCompany(), hydrateYear(year),
                getCustomers(), getInvoices(), getCreditInvoices());
    }

    /** Lists the customers of the selected company from the active storage. */
    public List<SSCustomer> getCustomers() throws SQLException {
        return isNormalized()
                ? registerStore.getCustomers(requireCurrentCompany().getId())
                : database().getCustomers();
    }

    /** Adds a customer to the selected company. */
    public void addCustomer(SSCustomer customer) throws SQLException {
        if (isNormalized()) {
            prepareCustomer(customer, true);
        } else {
            database().addCustomer(customer);
        }
    }

    void prepareCustomer(SSCustomer customer, boolean apply) throws SQLException {
        var currency = customer.getStoredInvoiceCurrency();
        var payment = customer.getPaymentTerm();
        var term = customer.getDeliveryTerm();
        var way = customer.getDeliveryWay();
        var details = new Details(customer.getNumber(), customer.getName(), customer.getEMail(),
                customer.getPhone1(), customer.getPhone2(), customer.getTelefax(), customer.getRegistrationNumber(),
                customer.getOurContactPerson(), customer.getYourContactPerson(), customer.getVATNumber(),
                customer.getBankgiro(), customer.getPlusgiro(), customer.getAccountNumber(), customer.getClearingNumber(),
                customer.getEuSaleCommodity(), customer.getEuSaleYhirdPartCommodity(), customer.getTaxFree(),
                customer.getHideUnitprice(), currency == null ? null : currency.getName(),
                payment == null ? null : payment.getName(), term == null ? null : term.getName(),
                way == null ? null : way.getName(), customer.getCreditLimit(), customer.getDiscount(),
                customer.getComment(), profileAddress(customer.getInvoiceAddress()), profileAddress(customer.getDeliveryAddress()));
        try {
            applicationOwner.prepareCustomer(requireCurrentCompany().getId(), details, apply);
        } catch (IllegalArgumentException failure) {
            throw new CliException("CUSTOMER_INVALID", failure.getMessage(), failure);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("CUSTOMER_CREATE_COMMIT_UNKNOWN",
                    "Customer create commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    private static Address profileAddress(SSAddress address) {
        return address == null ? null : new Address(address.getName(), address.getAddress1(), address.getAddress2(),
                address.getZipCode(), address.getCity(), address.getCountry());
    }

    NormalizedApplicationOwner.CustomerWorkbookResult importCustomerWorkbook(Path file, boolean apply)
            throws IOException, SQLException {
        try {
            return applicationOwner.importCustomerWorkbook(requireCurrentCompany().getId(), file, apply);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("CUSTOMER_IMPORT_COMMIT_UNKNOWN",
                    "Customer import commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    /** Lists the suppliers of the selected company from the active storage. */
    public List<SSSupplier> getSuppliers() throws SQLException {
        return isNormalized()
                ? registerStore.getSuppliers(requireCurrentCompany().getId())
                : database().getSuppliers();
    }

    /** Adds a supplier to the selected company. */
    public void addSupplier(SSSupplier supplier) throws SQLException {
        if (isNormalized()) prepareSupplier(supplier, true);
        else database().addSupplier(supplier);
    }

    int prepareSupplier(SSSupplier supplier, boolean apply) throws SQLException {
        try {
            return applicationOwner.prepareSupplier(requireCurrentCompany().getId(), supplier, apply);
        } catch (IllegalArgumentException failure) {
            throw new CliException("SUPPLIER_INVALID", failure.getMessage(), failure);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("SUPPLIER_CREATE_COMMIT_UNKNOWN",
                    "Supplier create commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    NormalizedApplicationOwner.SupplierWorkbookResult importSupplierWorkbook(Path file, boolean apply)
            throws IOException, SQLException {
        try {
            return applicationOwner.importSupplierWorkbook(requireCurrentCompany().getId(), file, apply);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("SUPPLIER_IMPORT_COMMIT_UNKNOWN",
                    "Supplier import commit outcome is unknown; inspect the database before retrying", failure);
        }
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

    /** Adds a product to the selected company. */
    public void addProduct(SSProduct product) throws SQLException {
        if (isNormalized()) prepareProduct(product, true);
        else database().addProduct(product);
    }

    void prepareProduct(SSProduct product, boolean apply) throws SQLException {
        try {
            selectApplicationYear().prepareArticle(product, apply);
        } catch (IllegalArgumentException failure) {
            throw new CliException("PRODUCT_INVALID", failure.getMessage(), failure);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("PRODUCT_CREATE_COMMIT_UNKNOWN",
                    "Product create commit outcome is unknown; inspect the database before retrying", failure);
        }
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
            try {
                selectApplicationYear().createPreparedCustomerInvoice(invoice);
            } catch (IllegalArgumentException failure) {
                throw new CliException("INVOICE_INVALID", failure.getMessage(), failure);
            }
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

    /** Resolves a unique business number and reviews the credit in the application lease. */
    NormalizedApplicationOwner.Selection.CustomerCreditReview planCustomerCredit(
            int invoiceNumber, java.time.LocalDate date, java.math.BigDecimal amount) throws SQLException {
        return selectApplicationYear().previewCustomerCreditByNumber(invoiceNumber, date, amount)
                .orElseThrow(() -> new CliException("INVOICE_NOT_FOUND", "No invoice has number " + invoiceNumber));
    }

    SSCreditInvoice commitCustomerCredit(NormalizedApplicationOwner.Selection.CustomerCreditReview review)
            throws SQLException {
        return requireApplicationYear().createCustomerCredit(review);
    }

    private NormalizedApplicationOwner.Selection selectApplicationYear() throws SQLException {
        var company = requireCurrentCompany();
        var year = normalizedStore().getCurrentYear();
        if (year == null) throw new SQLException("No selected accounting year");
        applicationSelection = applicationOwner.select(company.getId(), year.getId());
        return applicationSelection;
    }

    private NormalizedApplicationOwner.Selection requireApplicationYear() throws SQLException {
        var year = normalizedStore().getCurrentYear();
        if (applicationSelection == null || applicationSelection.company().id() != requireCurrentCompany().getId()
                || year == null || applicationSelection.year().id() != year.getId()) {
            throw new SQLException("Review does not match current selection");
        }
        return applicationSelection;
    }

    @FunctionalInterface
    private interface AccountingCommit<T> {
        T run() throws SQLException;
    }

    private <T> T commitWithOutcome(String code, AccountingCommit<T> operation) throws SQLException {
        try {
            return operation.run();
        } catch (SQLException | RuntimeException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException(code,
                    "Commit outcome is unknown; inspect the database before retrying", failure);
        }
    }

    /** Plans a customer journal via the format-3 application owner. */
    NormalizedApplicationOwner.Selection.CustomerJournalReview planCustomerJournal(
            boolean credit, java.time.LocalDate from, java.time.LocalDate to) throws SQLException {
        return selectApplicationYear().previewCustomerJournal(credit, from, to);
    }

    NormalizedCustomerJournalService.Posted commitCustomerJournal(
            NormalizedApplicationOwner.Selection.CustomerJournalReview review) throws SQLException {
        return commitWithOutcome("CUSTOMER_JOURNAL_COMMIT_UNKNOWN",
                () -> requireApplicationYear().postCustomerJournal(review));
    }

    /** Plans a supplier journal via the format-3 application owner. */
    NormalizedApplicationOwner.Selection.SupplierJournalReview planSupplierJournal(
            boolean credit, java.time.LocalDate from, java.time.LocalDate to) throws SQLException {
        return selectApplicationYear().previewSupplierJournal(credit, from, to);
    }

    NormalizedSupplierJournalService.Posted commitSupplierJournal(
            NormalizedApplicationOwner.Selection.SupplierJournalReview review) throws SQLException {
        return commitWithOutcome("SUPPLIER_JOURNAL_COMMIT_UNKNOWN",
                () -> requireApplicationYear().postSupplierJournal(review));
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

    NormalizedApplicationOwner.Selection.ArticleImportPreview previewArticleImport(Path file)
            throws IOException, SQLException {
        return selectApplicationYear().previewArticleImport(file);
    }

    int applyArticleImport(NormalizedApplicationOwner.Selection.ArticleImportPreview preview) throws SQLException {
        try {
            return requireApplicationYear().applyRegisterImport(preview.token());
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("PRODUCT_IMPORT_COMMIT_UNKNOWN",
                    "Product import outcome is unknown; inspect the database before retrying", failure);
        }
    }

    NormalizedApplicationOwner.PaymentRegistrationPreview planPaymentRegistration(
            NormalizedPaymentRegistrationService.NumberedDraft draft) throws SQLException {
        return selectApplicationYear().previewPaymentByNumber(draft);
    }

    NormalizedPaymentRegistrationService.Preview commitPaymentRegistration(
            NormalizedApplicationOwner.PaymentRegistrationPreview token) throws SQLException {
        return commitWithOutcome("PAYMENT_REGISTRATION_COMMIT_UNKNOWN",
                () -> requireApplicationYear().registerPayment(token));
    }

    NormalizedApplicationOwner.PaymentJournalPreview planPaymentJournal(
            NormalizedPaymentJournalService.Direction direction, java.time.LocalDate from,
            java.time.LocalDate to) throws SQLException {
        return selectApplicationYear().previewPaymentJournal(direction, from, to);
    }

    int commitPaymentJournal(NormalizedApplicationOwner.PaymentJournalPreview token) throws SQLException {
        return commitWithOutcome("PAYMENT_JOURNAL_COMMIT_UNKNOWN",
                () -> requireApplicationYear().postPaymentJournal(token).voucherNumber());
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
        return new org.fribok.bookkeeping.service.inpayment.InpaymentService(database())
                .nextNumber();
    }

    /** Adds an inpayment via the legacy runtime. */
    public void addInpayment(SSInpayment inpayment) throws SQLException {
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

    NormalizedApplicationOwner.ProductRevenueSnapshot productRevenueSnapshot(SSNewAccountingYear year,
            boolean includePurchases) throws SQLException {
        if (hasCurrentSchema()) return selectApplicationYear().productRevenue(includePurchases);
        return new NormalizedApplicationOwner.ProductRevenueSnapshot(requireCurrentCompany(), hydrateYear(year),
                getProducts(), getInvoices(), getCreditInvoices(), includePurchases ? getSupplierInvoices() : List.of());
    }

    NormalizedApplicationOwner.ProductExport productExport(boolean stock) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Normalized storage is required");
        var company = requireCurrentCompany();
        if (hasCurrentSchema()) return applicationOwner.productExport(company.getId(), stock);
        var products = getProducts().stream().sorted(java.util.Comparator.comparing(SSProduct::getNumber,
                java.util.Comparator.nullsLast(String::compareTo))).toList();
        return new NormalizedApplicationOwner.ProductExport(company, products, stock ? normalizedStock(products) : null);
    }

    /** Reads all-time stock for the supplied selected-company register without legacy cache access. */
    public SSStock normalizedStock(List<SSProduct> products) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Normalized storage is required");
        return new NormalizedStockStore(connection).read(requireCurrentCompany().getId(), products);
    }

    NormalizedApplicationOwner.SaleValuesSnapshot saleValuesSnapshot(SSNewAccountingYear year) throws SQLException {
        if (hasCurrentSchema()) return selectApplicationYear().saleValues();
        return new NormalizedApplicationOwner.SaleValuesSnapshot(requireCurrentCompany(), hydrateYear(year),
                normalizedSaleValues());
    }

    /** Reads report-only sale projections from the selected normalized company. */
    public SaleValuesData normalizedSaleValues() throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Normalized storage is required");
        return new NormalizedSaleValuesStore(connection)
                .read(requireCurrentCompany().getId());
    }

    NormalizedApplicationOwner.SupplierRevenueSnapshot supplierRevenueSnapshot(SSNewAccountingYear year)
            throws SQLException {
        if (hasCurrentSchema()) return selectApplicationYear().supplierRevenue();
        return new NormalizedApplicationOwner.SupplierRevenueSnapshot(requireCurrentCompany(), hydrateYear(year),
                getSuppliers(), getSupplierInvoices(), getSupplierCreditInvoices());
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
            try {
                selectApplicationYear().createPreparedSupplierInvoice(invoice);
            } catch (IllegalArgumentException failure) {
                throw new CliException("SUPPLIER_INVOICE_INVALID", failure.getMessage(), failure);
            }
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
        var selection = selectApplicationYear();
        var review = selection.previewSupplierCreditByNumber(invoiceNumber, date, amount)
                .orElseThrow(() -> new CliException("SUPPLIER_INVOICE_NOT_FOUND", "No supplier invoice has number " + invoiceNumber));
        if (!persist) return review.credit();
        try {
            return selection.createSupplierCredit(review);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("SUPPLIER_CREDIT_COMMIT_UNKNOWN",
                    "Supplier credit commit outcome is unknown; inspect the database before retrying", failure);
        }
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
        return new org.fribok.bookkeeping.service.outpayment.OutpaymentService(database())
                .nextNumber();
    }

    /** Adds an outpayment via the legacy runtime. */
    public void addOutpayment(SSOutpayment outpayment) throws SQLException {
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

    org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan currentOpeningBalances(
            SSNewAccountingYear year) throws SQLException {
        if (!isNormalized() || !hasCurrentSchema()) return openingBalanceService().current(year);
        return selectApplicationYear().currentOpeningBalances();
    }

    org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan prepareOpeningBalances(
            SSNewAccountingYear year, java.util.Map<Integer, java.math.BigDecimal> values, boolean apply)
            throws SQLException {
        if (!isNormalized() || !hasCurrentSchema()) {
            var service = openingBalanceService();
            return apply ? service.replace(year, values) : service.validate(year, values);
        }
        var selection = selectApplicationYear();
        return commitWithOutcome("OPENING_BALANCE_COMMIT_UNKNOWN", () -> selection.prepareOpeningBalances(values, apply));
    }

    org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan carryOpeningBalances(
            SSNewAccountingYear from, SSNewAccountingYear to, boolean commit) throws SQLException {
        if (!isNormalized() || !hasCurrentSchema()) {
            return openingBalanceService().carryForward(from, to, commit);
        }
        normalizedStore.setCurrentYear(to);
        var selection = selectApplicationYear();
        return commitWithOutcome("OPENING_BALANCE_COMMIT_UNKNOWN",
                () -> selection.carryOpeningBalances(from.getId(), commit));
    }

    /** Atomically replaces the selected year and company dimensions from a detached SIE graph. */
    public void replaceSieYear(
            se.swedsoft.bookkeeping.importexport.sie.SSSIEImporter.ReplacementData replacement) throws SQLException {
        if (!isNormalized()) throw new IllegalStateException("Explicit replacement requires normalized storage");
        try {
            selectApplicationYear().replaceSieYear(replacement);
            normalizedStore.setCurrentYear(replacement.year());
        } catch (SQLException failure) {
            throw sieCommitFailure(failure);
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
            selectApplicationYear().addSieVouchers(vouchers);
        } catch (SQLException failure) {
            throw sieCommitFailure(failure);
        }
    }

    private SQLException sieCommitFailure(SQLException failure) {
        if (!applicationOwner.isBlocked()) return failure;
        throw new CliException("SIE_IMPORT_COMMIT_UNKNOWN",
                "SIE import commit outcome is unknown; inspect the database before retrying", failure);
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

    NormalizedApplicationOwner.TemplateWorkbookResult importVoucherTemplates(
            List<se.swedsoft.bookkeeping.data.SSVoucherTemplate> templates, boolean apply) throws SQLException {
        var definitions = templates.stream().map(template -> {
            var rows = new java.util.ArrayList<org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.TemplateRow>();
            for (var row : template.getRows()) {
                rows.add(new org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.TemplateRow(
                        rows.size(), row.getAccountNr(), row.getDebet() != null));
            }
            var modified = template.getLocalDateTime();
            return new org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template(
                    template.getDescription(), template.getDescription(), modified == null ? null
                            : org.fribok.bookkeeping.dataformat.LegacySwedishTimeResolver.resolve(modified).instant()
                                    .atOffset(java.time.ZoneOffset.UTC), rows);
        }).toList();
        try {
            return applicationOwner.importVoucherTemplates(requireCurrentCompany().getId(), definitions, apply);
        } catch (SQLException failure) {
            if (!applicationOwner.isBlocked()) throw failure;
            throw new CliException("VOUCHER_TEMPLATE_IMPORT_COMMIT_UNKNOWN",
                    "Voucher template import outcome is unknown; inspect the database before retrying", failure);
        }
    }

    public void addVoucherTemplate(se.swedsoft.bookkeeping.data.SSVoucherTemplate template) {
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
        if (applicationOwner != null) applicationOwner.close();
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
