package org.fribok.bookkeeping.application;

import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedCatalogue;
import org.fribok.bookkeeping.dataformat.NormalizedAccountPlanCatalogStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Distribution;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template;
import org.fribok.bookkeeping.dataformat.NormalizedBudgetStore;

import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Details;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Lookups;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Profile;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.service.creditinvoice.NormalizedCustomerCreditService;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicLifecycle;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.CustomerContact;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductDescription;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductReview;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductSettings;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierContact;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierDraft;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierImportEntry;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfile;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierProfileDetails;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierReview;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierSettings;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierSettingsChoices;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterSpreadsheet;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterSpreadsheet.Register;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryDocument;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryHeader;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryApprovals;
import org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryWriter;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Period;
import org.fribok.bookkeeping.gui.creditinvoice.CustomerDocumentGuiSession;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierDocumentGuiSession;
import org.fribok.bookkeeping.service.order.NormalizedTenders;
import org.fribok.bookkeeping.service.order.NormalizedSaleConversion;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Draft;
import org.fribok.bookkeeping.service.backup.BackupService;
import org.fribok.bookkeeping.service.backup.LiveDatabaseBackupService;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerJournalService;
import org.fribok.bookkeeping.service.invoice.NormalizedCustomerInvoiceCreation;
import org.fribok.bookkeeping.service.invoice.NormalizedPeriodicInvoiceGeneration;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierCreditCreation;
import se.swedsoft.bookkeeping.data.SSSupplierCreditInvoice;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierJournalService;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierInvoiceCreation;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.fribok.bookkeeping.service.payment.NormalizedUnbookedPaymentDeletion;
import org.fribok.bookkeeping.service.payment.NormalizedUnbookedPaymentEdit;
import org.fribok.bookkeeping.service.purchase.NormalizedReceiptInvoicePreview;
import org.fribok.bookkeeping.service.stock.NormalizedStockCorrection;
import org.fribok.bookkeeping.service.stock.NormalizedInventoryCount;
import org.fribok.bookkeeping.service.purchase.NormalizedReceiptInvoiceDraft;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt;
import org.fribok.bookkeeping.service.spreadsheet.SupplierSpreadsheetService;
import org.fribok.bookkeeping.service.stock.NormalizedOutboundDelivery;
import org.fribok.bookkeeping.service.year.AccountingYearService;

import java.io.IOException;
import java.math.BigDecimal;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import org.fribok.bookkeeping.service.vat.VatReportingPeriod;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Explicit normalized application ownership behind the production startup guard. Owns no long-lived
 * connection and never initializes, migrates, seeds or persists a legacy/global selection. Database
 * operations must run off the EDT. All leases share one writer gate and uncertain-commit boundary.
 */
public final class NormalizedApplicationOwner implements AutoCloseable {
    /** Supplies a fresh, exclusively owned auto-commit connection for each action. */
    @FunctionalInterface
    public interface Connections {
        Connection open() throws SQLException;
    }

    /** Immutable accounting-year identity and presentation. */
    public record Year(int id, LocalDate from, LocalDate to) {}

    /** Immutable company identity and its scoped accounting years. */
    public record Company(int id, String name, List<Year> years) {
        public Company {
            years = List.copyOf(years);
        }
    }

    /** One explicit, immutable company/year lease shared by customer and supplier screens. */
    public final class Selection {
        private final Company company;
        private final Year year;
        private final CustomerDocumentGuiSession customers;
        private final SupplierDocumentGuiSession suppliers;
        private final NormalizedManualVoucherCommands vouchers;
        private final NormalizedVoucherRegister voucherRegister;
        private final NormalizedFinancialReports reports;
        private final NormalizedOpeningBalanceCommands openingBalances;

        private Selection(Company company, Year year) {
            this.company = company;
            this.year = year;
            customers =
                    new CustomerDocumentGuiSession(
                            () -> openLease(this), gate, company.id(), year.id(), clock);
            suppliers =
                    new SupplierDocumentGuiSession(
                            () -> openLease(this), gate, company.id(), year.id(), clock);
            vouchers =
                    new NormalizedManualVoucherCommands(() -> openLease(this), gate, clock, this);
            voucherRegister = new NormalizedVoucherRegister(() -> openLease(this), gate, this);
            reports = new NormalizedFinancialReports(() -> openLease(this), gate, clock, this);
            openingBalances = new NormalizedOpeningBalanceCommands(() -> openLease(this), gate, clock, this);
        }

        public Company company() {
            return company;
        }

        public Year year() {
            return year;
        }

        public CustomerDocumentGuiSession customers() {
            return customers;
        }

        public SupplierDocumentGuiSession suppliers() {
            return suppliers;
        }

        /** Manual-voucher commands bound to this immutable company/year lease. */
        public NormalizedManualVoucherCommands vouchers() {
            return vouchers;
        }

        /** Read-only voucher register bound to this immutable company/year lease. */
        public NormalizedVoucherRegister voucherRegister() {
            return voucherRegister;
        }

        /** Financial reports and own-report definition commands bound to this company/year lease. */
        public NormalizedFinancialReports reports() {
            return reports;
        }

        /** Posts a separately confirmed, exact VAT review in the selected year. */
        public int postVatSettlement(NormalizedFinancialReports.VatSettlementReview review, String actor)
                throws SQLException {
            return writeSelection(true, connection -> reports.postVatSettlement(connection, review, actor));
        }

        /** Frozen recorded evidence for this selection; not accepted VAT history. */
        public final class VatEvidenceReview {
            private final NormalizedVatHistoryReader.History history;
            private boolean used;

            private VatEvidenceReview(NormalizedVatHistoryReader.History history) {
                this.history = history;
            }

            public NormalizedVatHistoryReader.History history() { return history; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the company's inclusive posting boundary for explicit review. */
        public LocalDate postingLockedThrough() throws SQLException {
            return readSelection(connection -> org.fribok.bookkeeping.dataformat.NormalizedPostingPeriods
                    .lockedThrough(connection, postingLockCompany(connection)));
        }

        /** Advances the posting boundary; no reopening or shortening is supported. */
        public void advancePostingLock(LocalDate expected, LocalDate through, String actor) throws SQLException {
            if (through == null || year.from() == null || year.to() == null
                    || through.isBefore(year.from()) || through.isAfter(year.to())) {
                throw new IllegalArgumentException("Closing date must be in the selected year");
            }
            writeSelection(true, connection -> {
                org.fribok.bookkeeping.dataformat.NormalizedPostingPeriods.advance(
                        connection, postingLockCompany(connection), expected, through, actor, clock);
                return null;
            });
        }

        public final class YearEndReview {
            private final LocalDate lockedThrough;
            private final List<NormalizedFinancialReports.OpeningDifference> differences;

            private YearEndReview(LocalDate lockedThrough, List<NormalizedFinancialReports.OpeningDifference> differences) {
                this.lockedThrough = lockedThrough;
                this.differences = List.copyOf(differences);
            }

            public List<NormalizedFinancialReports.OpeningDifference> differences() { return differences; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the current boundary and reconciles this year with its adjacent successor. */
        public YearEndReview reviewYearEnd() throws SQLException {
            if (year.to() == null) throw new SQLException("Selected year has no closing date");
            return readSelection(connection -> new YearEndReview(
                    org.fribok.bookkeeping.dataformat.NormalizedPostingPeriods.lockedThrough(
                            connection, postingLockCompany(connection)), reports.successorOpeningDifferences(connection)));
        }

        /** Locks through year-end only if the balances still reconcile, without changing either year. */
        public void lockReconciledYear(YearEndReview review, String actor) throws SQLException {
            if (review.selection() != this || !review.differences().isEmpty()) {
                throw new IllegalArgumentException("A reconciled review from the selected year is required");
            }
            writeSelection(true, connection -> {
                org.fribok.bookkeeping.dataformat.NormalizedPostingPeriods.advance(
                        connection, postingLockCompany(connection), review.lockedThrough, year.to(), actor, clock);
                // The lock insert obtains the same company write lock used by ledger writes.
                // Any failure below rolls back the lock in this transaction.
                if (!reports.successorOpeningDifferences(connection).isEmpty()) {
                    throw new SQLException("Year-end balances changed; reconcile and review again");
                }
                return null;
            });
        }

        private long postingLockCompany(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement("""
                    SELECT c.id FROM company c JOIN accounting_year y ON y.company_id=c.id
                    WHERE c.legacy_id=? AND y.legacy_id=? AND y.starts_on=? AND y.ends_on=?
                    """)) {
                query.setInt(1, company.id());
                query.setInt(2, year.id());
                query.setObject(3, year.from());
                query.setObject(4, year.to());
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Selected year changed");
                    return rows.getLong(1);
                }
            }
        }

        /** Loads existing claims and scope before recording another claim. */
        public VatEvidenceReview reviewVatEvidence() throws SQLException {
            return readSelection(connection -> new VatEvidenceReview(readVatEvidence(connection)));
        }

        /** Appends claims atomically; neither approves them nor writes a settlement voucher. */
        public NormalizedVatHistoryReader.Evidence recordVatEvidence(VatEvidenceReview review,
                String actor, String reference, List<Period> coverage, List<Period> settlements) throws SQLException {
            if (review == null || review.selection() != this) {
                throw new IllegalArgumentException("VAT evidence review belongs to another selection");
            }
            var history = review.history();
            var draft = new NormalizedVatHistoryWriter.Draft(new NormalizedVatHistoryWriter.Target(
                    history.companyRow(), history.yearRow(), history.scope()), actor, reference, coverage, settlements);
            return writeSelection(true, connection -> {
                if (review.used || !history.equals(readVatEvidence(connection))) {
                    throw new IllegalArgumentException("VAT evidence review was used or the underlying claims changed");
                }
                review.used = true;
                return new NormalizedVatHistoryWriter(clock).record(connection, draft);
            });
        }

        /** Lists verified approvals independently of recorded claims. */
        public List<NormalizedVatHistoryApprovals.Approval> vatEvidenceApprovals() throws SQLException {
            return readSelection(connection -> NormalizedVatHistoryApprovals.read(connection, readVatEvidence(connection)));
        }

        /** Approves one expressly selected claim from a fresh review, without posting VAT. */
        public NormalizedVatHistoryApprovals.Approval approveVatEvidence(VatEvidenceReview review,
                long evidenceId, String actor) throws SQLException {
            if (review == null || review.selection() != this) {
                throw new IllegalArgumentException("VAT evidence review belongs to another selection");
            }
            return writeSelection(true, connection -> {
                if (review.used) throw new IllegalArgumentException("VAT evidence review was already used");
                review.used = true;
                return NormalizedVatHistoryApprovals.approve(connection, review.history(), evidenceId, actor, clock);
            });
        }

        private NormalizedVatHistoryReader.History readVatEvidence(Connection connection) throws SQLException {
            var history = new NormalizedVatHistoryReader().read(connection, company.id(), year.id());
            var bounds = history.scope().fiscalYear();
            if (!year.from().equals(bounds.first()) || !year.to().equals(bounds.last())) {
                throw new SQLException("Selected year bounds changed since selection");
            }
            return history;
        }

        /** Assigns voucher numbers and commits the reviewed spreadsheet batch atomically. */
        public void addSpreadsheetVouchers(List<se.swedsoft.bookkeeping.data.SSVoucher> vouchers) throws SQLException {
            if (vouchers.isEmpty()) return;
            writeSelection(true, connection -> {
                var accounting = yearAccounting(connection, this, company.id());
                accounting.setCurrentYear(accounting.getYears().stream().filter(candidate -> candidate.getId() == year.id())
                        .findFirst().orElseThrow(() -> new SQLException("Selected accounting year no longer exists")));
                int next = accounting.nextVoucherNumber();
                if ((long) next + vouchers.size() - 1 > Integer.MAX_VALUE) {
                    throw new SQLException("Voucher numbers exhausted in selected year");
                }
                for (var voucher : vouchers) {
                    var copy = new se.swedsoft.bookkeeping.data.SSVoucher(voucher);
                    copy.setNumber(next++);
                    accounting.addVoucher(copy);
                }
                return null;
            });
        }

        /** Initial-only opening balances bound to this immutable company/year lease. */
        public NormalizedOpeningBalanceCommands openingBalances() {
            return openingBalances;
        }

        /** Reads opening balances in the selected company's fiscal year. */
        public org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan currentOpeningBalances()
                throws SQLException {
            return readSelection(connection -> {
                var accounting = sieAccounting(connection);
                return new org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService(accounting)
                        .current(accounting.getCurrentYear());
            });
        }

        /** Validates and, on explicit request, replaces opening balances before any journal exists. */
        public org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan prepareOpeningBalances(
                java.util.Map<Integer, BigDecimal> values, boolean apply) throws SQLException {
            var requested = new java.util.LinkedHashMap<>(values);
            LeaseOperation<org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan> operation = connection -> {
                var accounting = sieAccounting(connection);
                try (var query = connection.prepareStatement("""
                        SELECT 1 FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id
                        WHERE y.legacy_id=? FETCH FIRST ROW ONLY
                        """)) {
                    query.setInt(1, year.id());
                    try (var rows = query.executeQuery()) {
                        if (rows.next()) throw new IllegalArgumentException("Opening balances require a year without journals");
                    }
                }
                var plan = new org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService(accounting)
                        .validate(accounting.getCurrentYear(), requested);
                if (plan.difference().signum() != 0) {
                    throw new IllegalArgumentException("Opening balances must balance exactly");
                }
                if (apply) {
                    var amounts = new java.util.LinkedHashMap<Integer, BigDecimal>();
                    for (var row : plan.balances()) amounts.put(row.account(), row.amount());
                    new org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter(clock)
                            .replaceOpeningBalances(connection, year.id(), amounts);
                }
                return plan;
            };
            return apply ? writeSelection(true, operation) : readSelection(operation);
        }

        /** Uses the existing CLI calculation and stores it in the same lease transaction. */
        public org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan carryOpeningBalances(
                int predecessorId, boolean apply) throws SQLException {
            LeaseOperation<org.fribok.bookkeeping.service.openingbalance.OpeningBalancePlan> operation = connection -> {
                var accounting = yearAccounting(connection, this, company.id());
                var years = accounting.getYears();
                var target = years.stream().filter(candidate -> candidate.getId() == year.id())
                        .findFirst().orElseThrow(() -> new SQLException("Selected year no longer exists"));
                var source = years.stream().filter(candidate -> candidate.getId() == predecessorId)
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("Source year is not in this company"));
                if (!target.getLocalFrom().minusDays(1).equals(source.getLocalTo())) {
                    throw new IllegalArgumentException("Source year is not the adjacent predecessor");
                }
                try (var query = connection.prepareStatement("""
                        SELECT 1 FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id
                        WHERE y.legacy_id=? FETCH FIRST ROW ONLY
                        """)) {
                    query.setInt(1, year.id());
                    try (var rows = query.executeQuery()) {
                        if (rows.next()) throw new IllegalArgumentException("Opening transfer requires a year without journals");
                    }
                }
                var plan = new org.fribok.bookkeeping.service.openingbalance.OpeningBalanceService(accounting)
                        .carryForward(source, target, false);
                if (apply) {
                    var amounts = new java.util.LinkedHashMap<Integer, BigDecimal>();
                    for (var row : plan.balances()) amounts.put(row.account(), row.amount());
                    new org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter(clock)
                            .replaceOpeningBalances(connection, year.id(), amounts);
                }
                return plan;
            };
            return apply ? writeSelection(true, operation) : readSelection(operation);
        }

        private NormalizedAccountingStore sieAccounting(Connection connection) throws SQLException {
            var accounting = yearAccounting(connection, this, company.id());
            accounting.setCurrentYear(accounting.getYears().stream().filter(candidate -> candidate.getId() == year.id())
                    .findFirst().orElseThrow(() -> new SQLException("Selected accounting year no longer exists")));
            return accounting;
        }

        /** Captures the selected report header and monthly sales inputs together. */
        public SaleValuesSnapshot saleValues() throws SQLException {
            return readSelection(connection -> {
                var accounting = sieAccounting(connection);
                accounting.getCurrentYear().setVouchers(accounting.getVouchers());
                var values = new org.fribok.bookkeeping.dataformat.NormalizedSaleValuesStore(connection)
                        .read(company.id());
                return new SaleValuesSnapshot(accounting.getCurrentCompany(), accounting.getCurrentYear(), values);
            });
        }

        /** Captures the customer report inputs before rendering outside the transaction. */
        public CustomerRevenueSnapshot customerRevenue() throws SQLException {
            return readSelection(connection -> {
                var accounting = sieAccounting(connection);
                accounting.getCurrentYear().setVouchers(accounting.getVouchers());
                var customers = new NormalizedRegisterStore(connection).getCustomers(company.id());
                var invoices = new NormalizedInvoiceStore(connection);
                return new CustomerRevenueSnapshot(accounting.getCurrentCompany(), accounting.getCurrentYear(),
                        customers, invoices.getInvoices(company.id()), invoices.getCreditInvoices(company.id()));
            });
        }

        /** Captures supplier revenue inputs together; rendering happens after the read closes. */
        public SupplierRevenueSnapshot supplierRevenue() throws SQLException {
            return readSelection(connection -> {
                var accounting = sieAccounting(connection);
                accounting.getCurrentYear().setVouchers(accounting.getVouchers());
                var suppliers = new NormalizedRegisterStore(connection).getSuppliers(company.id());
                var invoices = new NormalizedSupplierInvoiceStore(connection);
                return new SupplierRevenueSnapshot(accounting.getCurrentCompany(), accounting.getCurrentYear(),
                        suppliers, invoices.getSupplierInvoices(company.id()), invoices.getSupplierCreditInvoices(company.id()));
            });
        }

        /** Applies the parsed batch under the selected year's posting guards. */
        public void addSieVouchers(List<se.swedsoft.bookkeeping.data.SSVoucher> vouchers) throws SQLException {
            writeSelection(true, connection -> {
                var accounting = sieAccounting(connection);
                for (var voucher : vouchers) accounting.addVoucher(voucher);
                return null;
            });
        }

        /** Replaces an unbooked year and its dimensions in one transaction. */
        public void replaceSieYear(se.swedsoft.bookkeeping.importexport.sie.SSSIEImporter.ReplacementData replacement)
                throws SQLException {
            writeSelection(true, connection -> {
                sieAccounting(connection).replaceAccountingYear(replacement.year());
                new NormalizedRegisterStore(connection).replaceDimensions(company.id(), year.id(),
                        replacement.projects(), replacement.resultUnits());
                return null;
            });
        }

        /** Selection-bound series snapshot for lifecycle edits. */
        public final class PeriodicSeriesReview {
            private final NormalizedPeriodicLifecycle.Review value;
            private PeriodicSeriesReview(NormalizedPeriodicLifecycle.Review value) { this.value = value; }
            public NormalizedPeriodicLifecycle.Review value() { return value; }
            private Selection selection() { return Selection.this; }
        }

        public List<PeriodicSeriesReview> periodicLifecycle() throws SQLException {
            return readSelection(connection -> new NormalizedPeriodicLifecycle(connection, company.id(), year.id())
                    .list().stream().map(PeriodicSeriesReview::new).toList());
        }

        public long savePeriodicSeries(PeriodicSeriesReview expected, NormalizedPeriodicLifecycle.Draft draft)
                throws SQLException {
            if (expected != null) requirePeriodicReview(expected);
            return writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                return new NormalizedPeriodicLifecycle(connection, company.id(), year.id())
                        .save(expected == null ? null : expected.value(), draft);
            });
        }

        /** Single-use review of explicit pending-date changes to a migrated series. */
        public final class PeriodicShiftReview {
            private final org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift.Plan plan;
            private boolean used;
            private PeriodicShiftReview(org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift.Plan plan) { this.plan = plan; }
            public org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift.Plan plan() { return plan; }
            private Selection selection() { return Selection.this; }
        }

        public PeriodicShiftReview previewMigratedPeriodicShift(PeriodicSeriesReview expected, int days) throws SQLException {
            requirePeriodicReview(expected);
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PeriodicShiftReview(new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift(
                        connection, company.id(), year.id()).preview(expected.value(), days));
            });
        }

        /** Previews new dates for existing unissued snapshots without changing the historical series template. */
        public PeriodicShiftReview previewMigratedPeriodicInterval(PeriodicSeriesReview expected, int months) throws SQLException {
            requirePeriodicReview(expected);
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PeriodicShiftReview(new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift(
                        connection, company.id(), year.id()).previewInterval(expected.value(), months));
            });
        }

        public void confirmMigratedPeriodicShift(PeriodicShiftReview expected) throws SQLException {
            if (expected == null || expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            writeSelection(true, connection -> {
                if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                expected.used = true;
                yearAccounting(connection, this, company.id());
                new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift(connection, company.id(), year.id())
                        .confirm(expected.plan);
                return null;
            });
        }

        /** Owner-bound frozen inspection of a migrated template and its pending invoice text. */
        public final class PeriodicTextInspection {
            private final org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText.Inspection value;
            private PeriodicTextInspection(org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText.Inspection value) { this.value = value; }
            public String before() { return value.before(); }
            public java.util.List<org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift.Slot> slots() { return value.slots(); }
            private Selection selection() { return Selection.this; }
        }
        /** Single-use confirmed preview, bound to this exact selected company/year. */
        public final class PeriodicTextReview {
            private final org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText.Plan plan;
            private boolean used;
            private PeriodicTextReview(org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText.Plan plan) { this.plan = plan; }
            public String before() { return plan.inspection().before(); }
            public String after() { return plan.after(); }
            public java.util.List<org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicShift.Slot> slots() { return plan.inspection().slots(); }
            private Selection selection() { return Selection.this; }
        }
        public PeriodicTextInspection inspectMigratedPeriodicText(PeriodicSeriesReview expected) throws SQLException {
            Objects.requireNonNull(expected, "reviewed series");
            requirePeriodicReview(expected);
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PeriodicTextInspection(new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText(
                        connection, company.id(), year.id()).inspect(expected.value()));
            });
        }
        public PeriodicTextReview previewMigratedPeriodicText(PeriodicTextInspection inspected, String after) throws SQLException {
            if (inspected == null || inspected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PeriodicTextReview(new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText(
                        connection, company.id(), year.id()).preview(inspected.value, after));
            });
        }
        public void confirmMigratedPeriodicText(PeriodicTextReview expected) throws SQLException {
            if (expected == null || expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            writeSelection(true, connection -> {
                if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                expected.used = true;
                yearAccounting(connection, this, company.id());
                new org.fribok.bookkeeping.dataformat.NormalizedMigratedPeriodicText(connection, company.id(), year.id())
                        .confirm(expected.plan);
                return null;
            });
        }

        public void finishPeriodicSeries(PeriodicSeriesReview expected, boolean delete) throws SQLException {
            requirePeriodicReview(expected);
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                var service = new NormalizedPeriodicLifecycle(connection, company.id(), year.id());
                if (delete) service.delete(expected.value());
                else service.close(expected.value());
                return null;
            });
        }

        private void requirePeriodicReview(PeriodicSeriesReview expected) {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
        }

        /** Lists stored periodic series in this lease's company. Run off EDT. */
        public List<NormalizedPeriodicInvoiceStore.Series> periodicSeries() throws SQLException {
            return readPeriodic(store -> store.list(company.id()));
        }

        /** Changes only a periodic series description after comparing its scoped header. Run off EDT. */
        public boolean updatePeriodicSeriesDescription(NormalizedPeriodicInvoiceStore.Series expected,
                String description) throws SQLException {
            Objects.requireNonNull(expected, "Expected periodic series");
            synchronized (gate) {
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        var store = new NormalizedPeriodicInvoiceStore(connection);
                        if (!store.list(company.id()).contains(expected)) {
                            connection.rollback();
                            return false;
                        }
                        if (Objects.equals(expected.description(), description)) {
                            connection.rollback();
                            return true;
                        }
                        if (!store.updateDescription(company.id(), expected.id(), expected.description(), description)) {
                            connection.rollback();
                            return false;
                        }
                        connection.commit();
                        committed = true;
                        return true;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) {
                        throw new SQLException(
                                "Periodic series description saved but connection close failed; do not retry", failure);
                    }
                    throw failure;
                }
            }
        }

        /** Lists due candidates in this lease's company; this is not generation authorization. */
        public List<NormalizedPeriodicInvoiceStore.Pending> pendingPeriodicInvoices(LocalDate through)
                throws SQLException {
            Objects.requireNonNull(through, "Due through date");
            return readPeriodic(store -> store.pending(company.id(), through));
        }

        /** Captures the exact source for confirmation; does not reserve a number or write. Run off EDT. */
        public PeriodicGenerationPreview previewPeriodicInvoice(long seriesId, int ordinal, LocalDate issueDate)
                throws SQLException {
            requirePeriodicIssueDate(issueDate);
            return readPeriodic(store -> new PeriodicGenerationPreview(this, issueDate,
                    store.pendingSnapshot(company.id(), seriesId, ordinal, issueDate)
                            .orElseThrow(() -> new SQLException("Periodic installment is not pending"))));
        }

        /** Issues one unbooked invoice under this lease; a failed commit fences the whole owner. Run off EDT. */
        public NormalizedPeriodicInvoiceGeneration.Created generatePeriodicInvoice(PeriodicGenerationPreview token)
                throws SQLException {
            Objects.requireNonNull(token, "periodic confirmation");
            synchronized (gate) {
                requireLease(this);
                if (token.selection != this || token.used) {
                    throw new IllegalArgumentException("Periodic invoice confirmation is no longer valid");
                }
                token.used = true;
                return writeSelection(true,
                        connection -> new NormalizedPeriodicInvoiceGeneration(connection)
                                .generate(company.id(), year.id(), token.issueDate, token.snapshot));
            }
        }

        private void requirePeriodicIssueDate(LocalDate issueDate) {
            Objects.requireNonNull(issueDate, "issue date");
            if (year.from() == null || year.to() == null
                    || issueDate.isBefore(year.from()) || issueDate.isAfter(year.to())) {
                throw new IllegalArgumentException("Invoice date must be within the selected accounting year");
            }
        }

        private <T> T readPeriodic(PeriodicRead<T> read) throws SQLException {
            synchronized (gate) {
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        var result = read.run(new NormalizedPeriodicInvoiceStore(connection));
                        connection.rollback();
                        requireLease(this);
                        return result;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                }
            }
        }

        /** Previews a payment in the selected company/year without reserving any balance. */
        public PaymentRegistrationPreview previewPayment(NormalizedPaymentRegistrationService.Draft draft)
                throws SQLException {
            synchronized (gate) {
                try (var connection = openLease(this)) {
                    connection.setAutoCommit(false);
                    try {
                        var plan = new NormalizedPaymentRegistrationService(connection, clock)
                                .plan(company.id(), year.id(), draft);
                        connection.rollback();
                        requireLease(this);
                        return new PaymentRegistrationPreview(this, plan);
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                }
            }
        }

        /** Resolves CLI invoice numbers and reviews the allocations in one selected-company snapshot. */
        public PaymentRegistrationPreview previewPaymentByNumber(NormalizedPaymentRegistrationService.NumberedDraft draft)
                throws SQLException {
            return readSelection(connection -> new PaymentRegistrationPreview(this,
                    new NormalizedPaymentRegistrationService(connection, clock)
                            .planByNumber(company.id(), year.id(), draft)));
        }

        /** Saves one unbooked payment. The owner fences all writes on an uncertain commit. */
        public NormalizedPaymentRegistrationService.Preview registerPayment(PaymentRegistrationPreview token)
                throws SQLException {
            Objects.requireNonNull(token);
            synchronized (gate) {
                requireLease(this);
                if (token.selection != this || token.used) {
                    throw new IllegalArgumentException("Payment confirmation is no longer valid");
                }
                token.used = true;
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setAutoCommit(false);
                    try {
                        var registered = new NormalizedPaymentRegistrationService(connection, clock).register(token.plan);
                        connection.commit();
                        committed = true;
                        return registered;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) {
                        throw new SQLException("Payment registered but connection close failed; do not retry", failure);
                    }
                    throw failure;
                }
            }
        }

        /** Immutable, company/year-bound selection of deletable payments. */
        public final class PaymentDeletionReview {
            private final NormalizedPaymentRegistrationService.Direction direction;
            private final List<NormalizedUnbookedPaymentDeletion.Payment> payments;
            private PaymentDeletionReview(NormalizedPaymentRegistrationService.Direction direction,
                    List<NormalizedUnbookedPaymentDeletion.Payment> payments) {
                this.direction = direction;
                this.payments = payments;
            }
            public List<NormalizedUnbookedPaymentDeletion.Payment> payments() { return payments; }
            private Selection selection() { return Selection.this; }
        }

        public PaymentDeletionReview unbookedPayments(NormalizedPaymentRegistrationService.Direction direction)
                throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PaymentDeletionReview(direction, new NormalizedUnbookedPaymentDeletion(connection,
                        company.id(), direction).list(year.from(), year.to()));
            });
        }

        public void deleteUnbookedPayment(PaymentDeletionReview review, NormalizedUnbookedPaymentDeletion.Payment payment)
                throws SQLException {
            if (review.selection() != this || !review.payments().contains(payment)) {
                throw new IllegalArgumentException("Betalningen tillhör inte det granskade företagsvalet.");
            }
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                new NormalizedUnbookedPaymentDeletion(connection, company.id(), review.direction)
                        .delete(year.from(), year.to(), payment);
                return null;
            });
        }

        /** Single-use edit proposal bound to its company, year and exact payment graph. */
        public final class PaymentEditReview {
            private final NormalizedUnbookedPaymentEdit.Proposal proposal;
            private boolean used;
            private PaymentEditReview(NormalizedUnbookedPaymentEdit.Proposal proposal) { this.proposal = proposal; }
            public NormalizedPaymentRegistrationService.Preview payment() { return proposal.payment(); }
            private Selection selection() { return Selection.this; }
        }

        public NormalizedPaymentRegistrationService.Draft unbookedPaymentInput(PaymentDeletionReview review,
                NormalizedUnbookedPaymentDeletion.Payment source) throws SQLException {
            requireReviewedPayment(review, source);
            return readSelection(connection -> paymentEditor(connection, review.direction).input(source));
        }

        public PaymentEditReview previewUnbookedPaymentEdit(PaymentDeletionReview review,
                NormalizedUnbookedPaymentDeletion.Payment source, NormalizedPaymentRegistrationService.Draft draft)
                throws SQLException {
            requireReviewedPayment(review, source);
            return readSelection(connection -> new PaymentEditReview(paymentEditor(connection, review.direction)
                    .preview(source, draft)));
        }

        public void confirmUnbookedPaymentEdit(PaymentEditReview expected) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            writeSelection(true, connection -> {
                if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                expected.used = true;
                yearAccounting(connection, this, company.id());
                paymentEditor(connection, expected.proposal.draft().direction()).confirm(expected.proposal);
                return null;
            });
        }

        private void requireReviewedPayment(PaymentDeletionReview review, NormalizedUnbookedPaymentDeletion.Payment source) {
            if (review.selection() != this || !review.payments().contains(source)) {
                throw new IllegalArgumentException("Betalningen tillhör inte det granskade företagsvalet.");
            }
        }

        private NormalizedUnbookedPaymentEdit paymentEditor(Connection connection,
                NormalizedPaymentRegistrationService.Direction direction) throws SQLException {
            yearAccounting(connection, this, company.id());
            return new NormalizedUnbookedPaymentEdit(connection, clock, company.id(), year.id(), year.from(), year.to(), direction);
        }

        /** Selection-bound list of payments with no difference or a supported bank fee. */
        public final class BankFeeListReview {
            private final NormalizedPaymentRegistrationService.Direction direction;
            private final List<org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Entry> entries;
            private BankFeeListReview(NormalizedPaymentRegistrationService.Direction direction,
                    List<org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Entry> entries) {
                this.direction = direction; this.entries = List.copyOf(entries);
            }
            public List<org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Entry> entries() { return entries; }
            private Selection selection() { return Selection.this; }
        }

        public final class BankFeeChangeReview {
            private final NormalizedPaymentRegistrationService.Direction direction;
            private final org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Proposal proposal;
            private boolean used;
            private BankFeeChangeReview(NormalizedPaymentRegistrationService.Direction direction,
                    org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Proposal proposal) {
                this.direction = direction; this.proposal = proposal;
            }
            public org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Proposal proposal() { return proposal; }
            private Selection selection() { return Selection.this; }
        }

        public BankFeeListReview unbookedBankFees(NormalizedPaymentRegistrationService.Direction direction) throws SQLException {
            return readSelection(connection -> new BankFeeListReview(direction, bankFees(connection, direction).list()));
        }

        public BankFeeChangeReview previewBankFee(BankFeeListReview review,
                org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee.Entry entry,
                Integer expenseAccount, java.math.BigDecimal amount) throws SQLException {
            if (review == null || review.selection() != this || !review.entries().contains(entry)) {
                throw new IllegalArgumentException("Betalningen tillhör inte det granskade företagsvalet.");
            }
            return readSelection(connection -> new BankFeeChangeReview(review.direction,
                    bankFees(connection, review.direction).preview(entry, expenseAccount, amount)));
        }

        public void confirmBankFee(BankFeeChangeReview review) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            writeSelection(true, connection -> {
                if (review.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                review.used = true;
                bankFees(connection, review.direction).confirm(review.proposal);
                return null;
            });
        }

        private org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee bankFees(
                Connection connection, NormalizedPaymentRegistrationService.Direction direction) throws SQLException {
            yearAccounting(connection, this, company.id());
            return new org.fribok.bookkeeping.service.payment.NormalizedUnbookedBankFee(
                    connection, company.id(), year.id(), year.from(), year.to(), direction);
        }

        /** Single-use payment reversal review bound to the active selection. */
        public final class PaymentReversalReview {
            private final org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal.Review review;
            private boolean used;
            private PaymentReversalReview(org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal.Review review) {
                this.review = review;
            }
            /** Returns the exact original and proposed journal. */
            public org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal.Review details() { return review; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads explicitly linked journals in the selected year and direction. */
        public List<org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal.Source> paymentReversalSources(
                NormalizedPaymentJournalService.Direction direction) throws SQLException {
            return readSelection(connection -> paymentReversal(connection).sources(direction));
        }

        /** Previews reversing an entire linked payment journal. */
        public PaymentReversalReview previewPaymentReversal(NormalizedPaymentJournalService.Direction direction,
                long id, LocalDate date, String reason) throws SQLException {
            return readSelection(connection -> new PaymentReversalReview(paymentReversal(connection).preview(direction, id, date, reason)));
        }

        /** Appends the reviewed counter-journal and negative payment allocations in one commit. */
        public int confirmPaymentReversal(PaymentReversalReview review) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                if (review.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                review.used = true;
                return paymentReversal(connection).confirm(review.review);
            });
        }

        private org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal paymentReversal(Connection connection) {
            return new org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalReversal(connection, clock, company.id(), year.id());
        }

        /** Previews the exact journal in this lease without persisting any changes. */
        public PaymentJournalPreview previewPaymentJournal(NormalizedPaymentJournalService.Direction direction,
                LocalDate from, LocalDate to) throws SQLException {
            synchronized (gate) {
                try (var connection = openLease(this)) {
                    connection.setAutoCommit(false);
                    try {
                        var plan = new NormalizedPaymentJournalService(connection, clock)
                                .plan(direction, company.id(), year.id(), from, to);
                        connection.rollback();
                        requireLease(this);
                        return new PaymentJournalPreview(this, plan);
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                }
            }
        }

        /** Confirms a single-use token under the shared writer gate and commit uncertainty guard. */
        public NormalizedPaymentJournalService.Preview postPaymentJournal(PaymentJournalPreview token)
                throws SQLException {
            Objects.requireNonNull(token);
            synchronized (gate) {
                requireLease(this);
                if (token.selection != this || token.used) {
                    throw new IllegalArgumentException("Payment journal confirmation is no longer valid");
                }
                token.used = true;
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setAutoCommit(false);
                    try {
                        var posted = new NormalizedPaymentJournalService(connection, clock).post(token.plan);
                        connection.commit();
                        committed = true;
                        return posted;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) {
                        throw new SQLException("Payment journal committed but connection close failed; do not retry", failure);
                    }
                    throw failure;
                }
            }
        }

        /** Reviewed credit draft bound to the selected company and year. */
        public final class CustomerCreditReview {
            private final NormalizedCustomerCreditService.Plan plan;
            private boolean used;

            private CustomerCreditReview(NormalizedCustomerCreditService.Plan plan) { this.plan = plan; }
            private Selection selection() { return Selection.this; }
            public SSCreditInvoice credit() { return plan.credit(); }
        }

        public Optional<CustomerCreditReview> previewCustomerCreditByNumber(
                int number, LocalDate date, BigDecimal amount) throws SQLException {
            return readSelection(connection -> {
                var matches = new NormalizedInvoiceStore(connection).listInvoices(company.id()).stream()
                        .filter(item -> Objects.equals(item.document().getNumber(), number)).toList();
                if (matches.isEmpty()) return Optional.empty();
                if (matches.size() != 1) throw new IllegalArgumentException("Original invoice number is ambiguous");
                var plan = new NormalizedCustomerCreditService(connection, clock)
                        .plan(company.id(), year.id(), matches.getFirst().id(), date, amount);
                return Optional.of(new CustomerCreditReview(plan));
            });
        }

        public SSCreditInvoice createCustomerCredit(CustomerCreditReview review) throws SQLException {
            synchronized (gate) {
                requireLease(this);
                if (review == null || review.selection() != this || review.used) {
                    throw new SQLException("Customer credit requires a fresh review for this selection");
                }
                review.used = true;
                return writeSelection(true, connection -> new NormalizedCustomerCreditService(connection, clock)
                        .create(review.plan).credit());
            }
        }

        /** Reviewed supplier credit draft bound to the selected company and year. */
        public final class SupplierCreditReview {
            private final NormalizedSupplierCreditCreation.Plan plan;
            private boolean used;

            private SupplierCreditReview(NormalizedSupplierCreditCreation.Plan plan) { this.plan = plan; }
            private Selection selection() { return Selection.this; }
            public SSSupplierCreditInvoice credit() { return plan.credit(); }
        }

        public Optional<SupplierCreditReview> previewSupplierCreditByNumber(
                int number, LocalDate date, BigDecimal amount) throws SQLException {
            return readSelection(connection -> {
                var matches = new NormalizedSupplierInvoiceStore(connection).listSupplierInvoices(company.id()).stream()
                        .filter(item -> Objects.equals(item.document().getNumber(), number)).toList();
                if (matches.isEmpty()) return Optional.empty();
                if (matches.size() != 1) throw new IllegalArgumentException("Original supplier invoice number is ambiguous");
                var plan = new NormalizedSupplierCreditCreation(connection, clock)
                        .plan(company.id(), year.id(), matches.getFirst().id(), date, amount);
                return Optional.of(new SupplierCreditReview(plan));
            });
        }

        public SSSupplierCreditInvoice createSupplierCredit(SupplierCreditReview review) throws SQLException {
            synchronized (gate) {
                requireLease(this);
                if (review == null || review.selection() != this || review.used) {
                    throw new SQLException("Supplier credit requires a fresh review for this selection");
                }
                review.used = true;
                return writeSelection(true, connection -> new NormalizedSupplierCreditCreation(connection, clock)
                        .create(review.plan).credit());
            }
        }

        /** One reviewed customer journal, valid only for the lease that prepared it. */
        public final class CustomerJournalReview {
            private final NormalizedCustomerJournalService.Plan plan;
            private boolean consumed;

            private CustomerJournalReview(NormalizedCustomerJournalService.Plan plan) { this.plan = plan; }
            private Selection selection() { return Selection.this; }
            public NormalizedCustomerJournalService.Plan plan() { return plan; }
        }

        public CustomerJournalReview previewCustomerJournal(boolean credit, LocalDate from, LocalDate to)
                throws SQLException {
            return readSelection(connection -> {
                var service = new NormalizedCustomerJournalService(connection, clock);
                return new CustomerJournalReview(credit ? service.planCredits(company.id(), year.id(), from, to)
                        : service.planInvoices(company.id(), year.id(), from, to));
            });
        }

        public NormalizedCustomerJournalService.Posted postCustomerJournal(CustomerJournalReview review)
                throws SQLException {
            synchronized (gate) {
                requireLease(this);
                if (review == null || review.selection() != this || review.consumed) {
                    throw new SQLException("Customer journal requires a fresh review for this selection");
                }
                review.consumed = true;
                return writeSelection(true, connection -> new NormalizedCustomerJournalService(connection, clock)
                        .post(review.plan));
            }
        }

        /** One reviewed supplier journal, valid only for the lease that prepared it. */
        public final class SupplierJournalReview {
            private final NormalizedSupplierJournalService.Plan plan;
            private boolean consumed;

            private SupplierJournalReview(NormalizedSupplierJournalService.Plan plan) { this.plan = plan; }
            private Selection selection() { return Selection.this; }
            public NormalizedSupplierJournalService.Plan plan() { return plan; }
        }

        public SupplierJournalReview previewSupplierJournal(boolean credit, LocalDate from, LocalDate to)
                throws SQLException {
            return readSelection(connection -> {
                var service = new NormalizedSupplierJournalService(connection, clock);
                return new SupplierJournalReview(credit ? service.planCredits(company.id(), year.id(), from, to)
                        : service.planInvoices(company.id(), year.id(), from, to));
            });
        }

        public NormalizedSupplierJournalService.Posted postSupplierJournal(SupplierJournalReview review)
                throws SQLException {
            synchronized (gate) {
                requireLease(this);
                if (review == null || review.selection() != this || review.consumed) {
                    throw new SQLException("Supplier journal requires a fresh review for this selection");
                }
                review.consumed = true;
                return writeSelection(true, connection -> new NormalizedSupplierJournalService(connection, clock)
                        .post(review.plan));
            }
        }

        public NormalizedCustomerInvoiceCreation.Created createCustomerInvoice(NormalizedCustomerInvoiceCreation.Draft draft)
                throws SQLException {
            return createInvoice(connection -> new NormalizedCustomerInvoiceCreation(connection, clock)
                    .create(company.id(), year.id(), draft));
        }

        public NormalizedCustomerInvoiceCreation.Created createPreparedCustomerInvoice(
                se.swedsoft.bookkeeping.data.SSInvoice invoice) throws SQLException {
            return writeSelection(true, connection -> new NormalizedCustomerInvoiceCreation(connection, clock)
                    .createPrepared(company.id(), year.id(), invoice));
        }

        public NormalizedSupplierInvoiceCreation.Created createSupplierInvoice(NormalizedSupplierInvoiceCreation.Draft draft)
                throws SQLException {
            return createInvoice(connection -> new NormalizedSupplierInvoiceCreation(connection, clock)
                    .create(company.id(), year.id(), draft));
        }

        public NormalizedSupplierInvoiceCreation.Created createPreparedSupplierInvoice(
                se.swedsoft.bookkeeping.data.SSSupplierInvoice invoice) throws SQLException {
            return writeSelection(true, connection -> new NormalizedSupplierInvoiceCreation(connection, clock)
                    .createPrepared(company.id(), year.id(), invoice));
        }

        private <T> T createInvoice(LeaseOperation<T> insert) throws SQLException {
            return writeSelection(false, insert);
        }

        private <T> T writeSelection(boolean serializable, LeaseOperation<T> insert) throws SQLException {
            return writeSelection(serializable, insert, () -> {});
        }

        private <T> T writeSelection(boolean serializable, LeaseOperation<T> insert, Runnable afterCommit)
                throws SQLException {
            synchronized (gate) {
                boolean committed = false;
                try (var connection = openLease(this)) {
                    if (serializable) connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        T result = insert.run(connection);
                        connection.commit();
                        committed = true;
                        afterCommit.run();
                        return result;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) throw new SQLException("Changes committed but connection close failed; do not retry", failure);
                    throw failure;
                }
            }
        }

        /** Binds the reviewed definitions to the selection that loaded them. */
        public final class AccountingDefinitionReview {
            private final List<Template> templates;
            private final List<Distribution> distributions;

            private AccountingDefinitionReview(List<Template> templates, List<Distribution> distributions) {
                this.templates = templates;
                this.distributions = distributions;
            }
            public List<Template> templates() { return templates; }
            public List<Distribution> distributions() { return distributions; }
            private Selection selection() { return Selection.this; }
        }

        public AccountingDefinitionReview accountingDefinitions() throws SQLException {
            return readSelection(connection -> {
                var store = new NormalizedAccountingDefinitions(connection, company.id());
                return new AccountingDefinitionReview(store.templates(), store.distributions());
            });
        }

        public void saveVoucherTemplate(AccountingDefinitionReview review, Template expected, Template draft)
                throws SQLException {
            if (review.selection() != this || expected != null && !review.templates().contains(expected)) {
                throw new IllegalArgumentException("Det granskade mallunderlaget tillhör inte detta val.");
            }
            writeSelection(true, connection -> {
                new NormalizedAccountingDefinitions(connection, company.id()).saveTemplate(expected, draft);
                return null;
            });
        }

        /** Expands only a template reviewed for this selection and still present unchanged. */
        public NormalizedVoucherTemplate.Applied previewVoucherTemplate(
                AccountingDefinitionReview review, Template template, java.util.Set<Integer> existingAccounts)
                throws SQLException {
            if (review == null || review.selection() != this || !review.templates().contains(template)) {
                throw new IllegalArgumentException("Den granskade mallen tillhör inte detta val.");
            }
            return readSelection(connection -> {
                if (!new NormalizedAccountingDefinitions(connection, company.id()).templates().contains(template)) {
                    throw new IllegalArgumentException("Mallen har ändrats. Läs in den igen.");
                }
                return NormalizedVoucherTemplate.apply(template, existingAccounts);
            });
        }

        /** Expands only a distribution reviewed for this selection and still present unchanged. */
        public NormalizedAutoDistribution.Applied previewAutoDistribution(
                AccountingDefinitionReview review, Distribution distribution, NormalizedManualVoucherCommands.Row trigger)
                throws SQLException {
            if (review == null || review.selection() != this || !review.distributions().contains(distribution)) {
                throw new IllegalArgumentException("Den granskade fördelningen tillhör inte detta val.");
            }
            return readSelection(connection -> {
                if (!new NormalizedAccountingDefinitions(connection, company.id()).distributions().contains(distribution)) {
                    throw new IllegalArgumentException("Fördelningen har ändrats. Läs in den igen.");
                }
                return NormalizedAutoDistribution.apply(distribution, trigger);
            });
        }

        public void saveAutoDistribution(AccountingDefinitionReview review, Distribution expected, Distribution draft)
                throws SQLException {
            if (review.selection() != this || expected != null && !review.distributions().contains(expected)) {
                throw new IllegalArgumentException("Det granskade konteringsunderlaget tillhör inte detta val.");
            }
            writeSelection(true, connection -> {
                new NormalizedAccountingDefinitions(connection, company.id()).saveDistribution(expected, draft);
                return null;
            });
        }

        /** Budget snapshot bound to the exact active selection. */
        public final class BudgetReview {
            private final List<NormalizedBudgetStore.Row> rows;
            private BudgetReview(List<NormalizedBudgetStore.Row> rows) {
                this.rows = rows;
            }
            public List<NormalizedBudgetStore.Row> rows() { return rows; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads budget rows in the selected company's year. Run off EDT. */
        public BudgetReview budget() throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new BudgetReview(new NormalizedBudgetStore(
                        connection, company.id(), year.id()).rows());
            });
        }

        /** Replaces a reviewed budget without touching booked accounting. Run off EDT. */
        public BudgetReview saveBudget(BudgetReview expected,
                List<NormalizedBudgetStore.Row> rows) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            var draft = List.copyOf(rows);
            return writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                return new BudgetReview(new NormalizedBudgetStore(
                        connection, company.id(), year.id()).replace(expected.rows(), draft, year.from(), year.to()));
            });
        }

        /** Single-use expansion review, bound to the exact selected year. */
        public final class YearDateReview {
            private final LocalDate from;
            private final LocalDate to;
            private boolean used;
            private YearDateReview(LocalDate from, LocalDate to) { this.from = from; this.to = to; }
            public LocalDate from() { return from; }
            public LocalDate to() { return to; }
            private Selection selection() { return Selection.this; }
        }

        public YearDateReview previewYearDateExpansion(LocalDate from, LocalDate to) throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                new org.fribok.bookkeeping.dataformat.NormalizedYearDates(connection, company.id(), year.id(), year.from(), year.to())
                        .validate(from, to);
                return new YearDateReview(from, to);
            });
        }

        /** Commits once and retires the old immutable lease after success or an unknown outcome. */
        public void expandYearDates(YearDateReview review) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Granskningen tillhör inte det aktiva året.");
            synchronized (gate) {
                requireLease(this);
                if (review.used) throw new IllegalArgumentException("Granskningen har redan använts.");
                review.used = true;
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        yearAccounting(connection, this, company.id());
                        new org.fribok.bookkeeping.dataformat.NormalizedYearDates(connection, company.id(), year.id(), year.from(), year.to())
                                .expand(review.from, review.to);
                        connection.commit();
                        committed = true;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) throw new SQLException("Year dates saved but connection close failed; do not retry", failure);
                    throw failure;
                } finally {
                    if (committed || isBlocked()) {
                        synchronized (state) {
                            if (current == this) { current = null; retire(); }
                        }
                    }
                }
            }
        }

        /** A single-use deletion review tied to the exact selected year and account graph. */
        public final class EmptyYearDeletionReview {
            private final org.fribok.bookkeeping.dataformat.NormalizedEmptyYearDeletion.Plan plan;
            private boolean used;
            private EmptyYearDeletionReview(org.fribok.bookkeeping.dataformat.NormalizedEmptyYearDeletion.Plan plan) { this.plan = plan; }
            public int accountCount() { return plan.accountCount(); }
            public String planName() { return plan.planName(); }
            private Selection selection() { return Selection.this; }
        }

        public EmptyYearDeletionReview previewEmptyYearDeletion() throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new EmptyYearDeletionReview(new org.fribok.bookkeeping.dataformat.NormalizedEmptyYearDeletion(
                        connection, company.id(), year.id(), year.from(), year.to()).preview());
            });
        }

        /** Deletes once and retires the old immutable lease after success or an unknown outcome. */
        public void deleteEmptyYear(EmptyYearDeletionReview review) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Granskningen tillhör inte det aktiva året.");
            synchronized (gate) {
                requireLease(this);
                if (review.used) throw new IllegalArgumentException("Granskningen har redan använts.");
                review.used = true;
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        yearAccounting(connection, this, company.id());
                        new org.fribok.bookkeeping.dataformat.NormalizedEmptyYearDeletion(
                                connection, company.id(), year.id(), year.from(), year.to()).confirm(review.plan);
                        connection.commit();
                        committed = true;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) throw new SQLException("Year deleted but connection close failed; do not retry", failure);
                    throw failure;
                } finally {
                    if (committed || isBlocked()) {
                        synchronized (state) {
                            if (current == this) { current = null; retire(); }
                        }
                    }
                }
            }
        }

        /** Editable contact settings; legal identity, tax and financial defaults are untouched. */
        public record CompanyContact(String person, String phone, String email, String website,
                CompanyPostalAddress postalAddress, CompanyPostalAddress deliveryAddress, String phone2, String fax) {}

        /** Address fields used by the separately stored postal and delivery addresses. */
        public record CompanyPostalAddress(String name, String line1, String line2, String postalCode,
                String city, String country) {}

        public final class CompanyContactReview {
            private final CompanyContact contact;
            private CompanyContactReview(CompanyContact contact) { this.contact = contact; }
            public CompanyContact contact() { return contact; }
            private Selection selection() { return Selection.this; }
        }

        public CompanyContactReview companyContact() throws SQLException {
            return readSelection(connection -> new CompanyContactReview(readCompanyContact(connection)));
        }

        public void saveCompanyContact(CompanyContactReview expected, CompanyContact input) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            Objects.requireNonNull(input);
            var draft = new CompanyContact(companyText(input.person(), 255), companyText(input.phone(), 255),
                    companyText(input.email(), 1024), companyText(input.website(), 4096),
                    normalizePostalAddress(input.postalAddress()),
                    normalizePostalAddress(input.deliveryAddress()),
                    Objects.equals(expected.contact().phone2(), input.phone2()) ? input.phone2() : companyText(input.phone2(), 255),
                    Objects.equals(expected.contact().fax(), input.fax()) ? input.fax() : companyText(input.fax(), 255));
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                if (!expected.contact().equals(readCompanyContact(connection))) {
                    throw new IllegalArgumentException("Företagets kontaktuppgifter har ändrats. Läs in dem igen.");
                }
                try (var update = connection.prepareStatement("""
                        UPDATE company SET contact_person=?,phone=?,email=?,web_address=?,phone_2=?,telefax=? WHERE legacy_id=?
                        """)) {
                    update.setString(1, draft.person());
                    update.setString(2, draft.phone());
                    update.setString(3, draft.email());
                    update.setString(4, draft.website());
                    update.setString(5, draft.phone2());
                    update.setString(6, draft.fax());
                    update.setInt(7, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                if (!Objects.equals(expected.contact().postalAddress(), input.postalAddress())) {
                    saveCompanyAddress(connection, "postal", draft.postalAddress());
                }
                if (!Objects.equals(expected.contact().deliveryAddress(), input.deliveryAddress())) {
                    saveCompanyAddress(connection, "delivery", draft.deliveryAddress());
                }
                return null;
            });
        }

        private static CompanyPostalAddress normalizePostalAddress(CompanyPostalAddress address) {
            if (address == null) return null;
            var normalized = new CompanyPostalAddress(companyText(address.name(), 255),
                    companyText(address.line1(), 1024), companyText(address.line2(), 1024),
                    companyText(address.postalCode(), 64), companyText(address.city(), 255),
                    companyText(address.country(), 255));
            return normalized.equals(new CompanyPostalAddress(null, null, null, null, null, null)) ? null : normalized;
        }

        private void saveCompanyAddress(Connection connection, String type, CompanyPostalAddress address) throws SQLException {
            if (address == null) {
                try (var delete = connection.prepareStatement("""
                        DELETE FROM company_address WHERE address_type=?
                        AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                        """)) {
                    delete.setString(1, type);
                    delete.setInt(2, company.id());
                    delete.executeUpdate();
                }
                return;
            }
            try (var merge = connection.prepareStatement("""
                    MERGE INTO company_address a USING (SELECT id, CAST(? AS VARCHAR(16)) AS kind FROM company WHERE legacy_id=?) c
                    ON a.company_id=c.id AND a.address_type=c.kind
                    WHEN MATCHED THEN UPDATE SET name=?, address_line_1=?, address_line_2=?, postal_code=?, city=?, country=?
                    WHEN NOT MATCHED THEN INSERT (company_id,address_type,name,address_line_1,address_line_2,postal_code,city,country)
                    VALUES (c.id,c.kind,?,?,?,?,?,?)
                    """)) {
                merge.setString(1, type);
                merge.setInt(2, company.id());
                String[] fields = {address.name(), address.line1(), address.line2(), address.postalCode(), address.city(), address.country()};
                for (int i = 0; i < fields.length; i++) {
                    merge.setString(i + 3, fields[i]);
                    merge.setString(i + 9, fields[i]);
                }
                if (merge.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
            }
        }

        /** Catalogue review bound to the exact active selection. */
        public final class CatalogueReview {
            private final NormalizedCatalogue.Kind kind;
            private final List<NormalizedCatalogue.Entry> entries;
            private CatalogueReview(NormalizedCatalogue.Kind kind, List<NormalizedCatalogue.Entry> entries) {
                this.kind = kind;
                this.entries = entries;
            }
            public List<NormalizedCatalogue.Entry> entries() { return entries; }
            private Selection selection() { return Selection.this; }
        }

        public CatalogueReview catalogue(NormalizedCatalogue.Kind kind) throws SQLException {
            return readSelection(connection -> new CatalogueReview(kind,
                    new NormalizedCatalogue(connection, company.id()).list(kind)));
        }

        public void saveCatalogue(CatalogueReview review, NormalizedCatalogue.Entry expected,
                NormalizedCatalogue.Entry next) throws SQLException {
            if (review.selection() != this || expected != null && !review.entries.contains(expected)) {
                throw new IllegalArgumentException("Katalogunderlaget tillhör inte detta företagsval.");
            }
            writeSelection(true, connection -> {
                new NormalizedCatalogue(connection, company.id()).save(review.kind, expected, next);
                return null;
            });
        }

        private CompanyContact readCompanyContact(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement("""
                    SELECT c.contact_person,c.phone,c.email,c.web_address,a.company_id,a.name,
                           a.address_line_1,a.address_line_2,a.postal_code,a.city,a.country,
                           d.company_id,d.name,d.address_line_1,d.address_line_2,d.postal_code,d.city,d.country,c.phone_2,c.telefax
                    FROM company c LEFT JOIN company_address a ON a.company_id=c.id AND a.address_type='postal'
                    LEFT JOIN company_address d ON d.company_id=c.id AND d.address_type='delivery'
                    WHERE c.legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Selected company no longer exists");
                    var address = rows.getObject(5) == null ? null : new CompanyPostalAddress(rows.getString(6),
                            rows.getString(7), rows.getString(8), rows.getString(9), rows.getString(10), rows.getString(11));
                    var delivery = rows.getObject(12) == null ? null : new CompanyPostalAddress(rows.getString(13),
                            rows.getString(14), rows.getString(15), rows.getString(16), rows.getString(17), rows.getString(18));
                    return new CompanyContact(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                            address, delivery, rows.getString(19), rows.getString(20));
                }
            }
        }

        public final class RoundingReview {
            private final boolean roundingOff;
            private final boolean editable;

            private RoundingReview(boolean roundingOff, boolean editable) {
                this.roundingOff = roundingOff;
                this.editable = editable;
            }
            public boolean roundingOff() { return roundingOff; }
            public boolean editable() { return editable; }
            private Selection selection() { return Selection.this; }
        }

        public RoundingReview companyRounding() throws SQLException {
            return readSelection(this::readRounding);
        }

        public void saveCompanyRounding(RoundingReview review, boolean roundingOff) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            writeSelection(true, connection -> {
                var current = readRounding(connection);
                if (current.roundingOff() != review.roundingOff()) throw new SQLException("Rounding changed; reload before saving");
                if (!review.editable() || !current.editable()) {
                    throw new SQLException("Rounding cannot change after sales documents or incoming payments exist");
                }
                try (var update = connection.prepareStatement("UPDATE company SET rounding_off=? WHERE legacy_id=?")) {
                    update.setBoolean(1, roundingOff);
                    update.setInt(2, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        private RoundingReview readRounding(Connection connection) throws SQLException {
            // Existing document totals and balances can still consult the live company flag.
            try (var query = connection.prepareStatement("""
                    SELECT c.rounding_off,
                        NOT EXISTS (SELECT 1 FROM customer_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM customer_credit_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM periodic_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM customer_order WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM tender WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM inpayment WHERE company_id=c.id)
                    FROM company c WHERE c.legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Selected company no longer exists");
                    return new RoundingReview(rows.getBoolean(1), rows.getBoolean(2));
                }
            }
        }

        public record CompanyIdentity(String name, String corporateId, String vatNumber) {}

        public final class CompanyIdentityReview {
            private final CompanyIdentity identity;
            private final boolean editable;
            private CompanyIdentityReview(CompanyIdentity identity, boolean editable) {
                this.identity = identity;
                this.editable = editable;
            }
            public CompanyIdentity identity() { return identity; }
            public boolean editable() { return editable; }
            private Selection selection() { return Selection.this; }
        }

        public CompanyIdentityReview companyIdentity() throws SQLException {
            return readSelection(this::readCompanyIdentity);
        }

        private CompanyIdentityReview readCompanyIdentity(Connection connection) throws SQLException {
            // Legacy-compatible renderers supply the company identity at print time.
            try (var query = connection.prepareStatement("""
                    SELECT c.name,c.corporate_id,c.vat_number,
                        NOT EXISTS (SELECT 1 FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id WHERE y.company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM customer_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM customer_credit_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM periodic_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM customer_order WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM tender WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM supplier_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM supplier_credit_invoice WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM purchase_order WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM inpayment WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM outpayment WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM indelivery WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM outdelivery WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM inventory WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM vat_history_evidence WHERE company_id=c.id)
                    FROM company c WHERE c.legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var row = query.executeQuery()) {
                    if (!row.next()) throw new SQLException("Selected company no longer exists");
                    return new CompanyIdentityReview(new CompanyIdentity(row.getString(1), row.getString(2), row.getString(3)),
                            row.getBoolean(4));
                }
            }
        }

        public CompanyIdentity proposeCompanyIdentity(CompanyIdentityReview review, CompanyIdentity input)
                throws SQLException {
            var next = validatedCompanyIdentity(review, input);
            if (!next.equals(review.identity())) {
                readSelection(connection -> {
                    requireIdentityChange(connection, review, next);
                    return null;
                });
            }
            return next;
        }

        private CompanyIdentity validatedCompanyIdentity(CompanyIdentityReview review, CompanyIdentity input) {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            Objects.requireNonNull(input);
            var old = review.identity();
            var next = new CompanyIdentity(identityText(old.name(), input.name(), 255),
                    identityText(old.corporateId(), input.corporateId(), 64), identityText(old.vatNumber(), input.vatNumber(), 64));
            if (next.name() == null || next.name().isBlank()) throw new IllegalArgumentException("Company name is required");
            return next;
        }

        private void requireIdentityChange(Connection connection, CompanyIdentityReview review, CompanyIdentity next)
                throws SQLException {
            var old = review.identity();
            var now = readCompanyIdentity(connection);
            if (!old.equals(now.identity()) || !Objects.equals(old.name(), company.name())) {
                throw new SQLException("Company identity changed; review again");
            }
            if (!review.editable() || !now.editable()) {
                throw new IllegalArgumentException("Existing accounting or documents prevent changing company identity");
            }
            if (!Objects.equals(next.name(), old.name()) && companyIdentities(connection).stream()
                    .anyMatch(other -> other.id() != company.id() && Objects.equals(other.name(), next.name()))) {
                throw new IllegalArgumentException("Company name already exists");
            }
        }

        public void saveCompanyIdentity(CompanyIdentityReview review, CompanyIdentity input) throws SQLException {
            var next = validatedCompanyIdentity(review, input);
            if (next.equals(review.identity())) return;
            writeSelection(true, connection -> {
                requireIdentityChange(connection, review, next);
                try (var update = connection.prepareStatement(
                        "UPDATE company SET name=?,corporate_id=?,vat_number=? WHERE legacy_id=?")) {
                    update.setString(1, next.name());
                    update.setString(2, next.corporateId());
                    update.setString(3, next.vatNumber());
                    update.setInt(4, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            }, () -> {
                synchronized (state) {
                    if (current == this) { current = null; retire(); }
                }
            });
        }

        private static String identityText(String old, String input, int limit) {
            return Objects.equals(old, input) ? old : companyText(input, limit);
        }

        public record DeclarationPreferences(String legalForm, String manualType, boolean recommended) {}

        public final class DeclarationReview {
            private final DeclarationPreferences preferences;
            private DeclarationReview(DeclarationPreferences preferences) { this.preferences = preferences; }
            public DeclarationPreferences preferences() { return preferences; }
            private Selection selection() { return Selection.this; }
        }

        public DeclarationReview companyDeclaration() throws SQLException {
            return readSelection(connection -> new DeclarationReview(readDeclaration(connection)));
        }

        private DeclarationPreferences readDeclaration(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement(
                    "SELECT legal_form,declaration_type,recommended_declaration FROM company WHERE legacy_id=?")) {
                query.setInt(1, company.id());
                try (var row = query.executeQuery()) {
                    if (!row.next()) throw new SQLException("Selected company no longer exists");
                    return new DeclarationPreferences(row.getString(1), row.getString(2), row.getBoolean(3));
                }
            }
        }

        /** Saves preferences only; SRU choices and historic evidence are not rewritten. */
        public void saveCompanyDeclaration(DeclarationReview review, DeclarationPreferences input) throws SQLException {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            Objects.requireNonNull(input);
            var old = review.preferences();
            var next = new DeclarationPreferences(identityText(old.legalForm(), input.legalForm(), 255),
                    identityText(old.manualType(), input.manualType(), 255), input.recommended());
            writeSelection(true, connection -> {
                if (!old.equals(readDeclaration(connection))) throw new SQLException("Declaration preferences changed; review again");
                try (var update = connection.prepareStatement(
                        "UPDATE company SET legal_form=?,declaration_type=?,recommended_declaration=? WHERE legacy_id=?")) {
                    update.setString(1, next.legalForm());
                    update.setString(2, next.manualType());
                    update.setBoolean(3, next.recommended());
                    update.setInt(4, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        public final class BaseCurrencyReview {
            private final String current;
            private final List<String> choices;
            private final boolean editable;

            private BaseCurrencyReview(String current, List<String> choices, boolean editable) {
                this.current = current;
                this.choices = choices;
                this.editable = editable;
            }

            public String current() { return current; }
            public List<String> choices() { return choices; }
            public boolean editable() { return editable; }
            private Selection selection() { return Selection.this; }
        }

        public BaseCurrencyReview companyBaseCurrency() throws SQLException {
            return readSelection(this::readBaseCurrency);
        }

        private BaseCurrencyReview readBaseCurrency(Connection connection) throws SQLException {
            yearAccounting(connection, this, company.id());
            // Every existing amount is left as-is; do not relabel a company that already has financial data.
            boolean noHistory = readCompanyIdentity(connection).editable();
            try (var query = connection.prepareStatement("""
                    SELECT c.currency_code, c.reminder_fee IS NULL
                        AND NOT EXISTS (SELECT 1 FROM opening_balance b JOIN accounting_year y ON y.id=b.accounting_year_id WHERE y.company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM budget_entry b JOIN accounting_year y ON y.id=b.accounting_year_id WHERE y.company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM posting_period_lock WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM product WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM own_report WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM voucher_template WHERE company_id=c.id)
                        AND NOT EXISTS (SELECT 1 FROM auto_distribution WHERE company_id=c.id)
                    FROM company c WHERE c.legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var row = query.executeQuery()) {
                    if (!row.next()) throw new SQLException("Selected company no longer exists");
                    var choices = new ArrayList<String>();
                    try (var currencies = connection.prepareStatement("""
                            SELECT code FROM currency WHERE CHAR_LENGTH(code) BETWEEN 1 AND 16
                            AND exchange_rate > 0 ORDER BY code
                            """); var codes = currencies.executeQuery()) {
                        while (codes.next()) choices.add(codes.getString(1));
                    }
                    return new BaseCurrencyReview(row.getString(1), List.copyOf(choices), noHistory && row.getBoolean(2));
                }
            }
        }

        public void saveCompanyBaseCurrency(BaseCurrencyReview review, String code) throws SQLException {
            if (review == null || review.selection() != this || !review.editable() || !review.choices().contains(code)) {
                throw new IllegalArgumentException("Select a registered currency for a company without financial data");
            }
            writeSelection(true, connection -> {
                var fresh = readBaseCurrency(connection);
                if (!fresh.editable() || !Objects.equals(fresh.current(), review.current()) || !fresh.choices().contains(code)) {
                    throw new IllegalArgumentException("Company currency inputs changed; review again");
                }
                try (var update = connection.prepareStatement("UPDATE company SET currency_code=? WHERE legacy_id=?")) {
                    update.setString(1, code);
                    update.setInt(2, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        public final class CompanyLogoReview {
            private final String path;
            private CompanyLogoReview(String path) { this.path = path; }
            public String path() { return path; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the configured path only; no external file is opened. */
        public CompanyLogoReview companyLogo() throws SQLException {
            return readSelection(connection -> new CompanyLogoReview(
                    yearAccounting(connection, this, company.id()).getCurrentCompany().getLogotype()));
        }

        /** Changes the stored path without touching any other setting or document. */
        public void saveCompanyLogo(CompanyLogoReview review, String path) throws SQLException {
            if (review == null || review.selection() != this) {
                throw new IllegalArgumentException("Company selection changed");
            }
            var next = Objects.equals(review.path(), path) ? path : companyText(path, 4096);
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                try (var update = connection.prepareStatement("""
                        UPDATE company SET logotype_path=? WHERE legacy_id=?
                        AND logotype_path IS NOT DISTINCT FROM CAST(? AS VARCHAR(4096))
                        """)) {
                    update.setString(1, next);
                    update.setInt(2, company.id());
                    update.setString(3, review.path());
                    if (update.executeUpdate() != 1) throw new SQLException("Logo path changed; review again");
                }
                return null;
            });
        }

        public record CompanyRegistration(String residence, boolean taxRegistered) {}

        public final class RegistrationReview {
            private final CompanyRegistration registration;
            private RegistrationReview(CompanyRegistration registration) { this.registration = registration; }
            public CompanyRegistration registration() { return registration; }
            private Selection selection() { return Selection.this; }
        }

        public RegistrationReview companyRegistration() throws SQLException {
            return readSelection(connection -> {
                try (var query = connection.prepareStatement(
                        "SELECT residence, tax_registered FROM company WHERE legacy_id=?")) {
                    query.setInt(1, company.id());
                    try (var rows = query.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Selected company no longer exists");
                        return new RegistrationReview(new CompanyRegistration(rows.getString(1), rows.getBoolean(2)));
                    }
                }
            });
        }

        public CompanyRegistration proposeCompanyRegistration(RegistrationReview review, String residence, boolean taxRegistered) {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            return new CompanyRegistration(Objects.equals(review.registration().residence(), residence)
                    ? residence : companyText(residence, 255), taxRegistered);
        }

        public void saveCompanyRegistration(RegistrationReview review, CompanyRegistration input) throws SQLException {
            Objects.requireNonNull(input);
            var proposed = proposeCompanyRegistration(review, input.residence(), input.taxRegistered());
            var expected = review.registration();
            writeSelection(true, connection -> {
                try (var update = connection.prepareStatement("""
                        UPDATE company SET residence=?, tax_registered=? WHERE legacy_id=?
                        AND residence IS NOT DISTINCT FROM CAST(? AS VARCHAR(255)) AND tax_registered=?
                        """)) {
                    update.setString(1, proposed.residence());
                    update.setBoolean(2, proposed.taxRegistered());
                    update.setInt(3, company.id());
                    update.setString(4, expected.residence());
                    update.setBoolean(5, expected.taxRegistered());
                    if (update.executeUpdate() != 1) throw new SQLException("Company registration changed; reload it before saving");
                }
                return null;
            });
        }

        public record OutgoingMail(String host, Integer port, String security, String bcc) {}

        public final class OutgoingMailReview {
            private final OutgoingMail settings;
            private final boolean authenticated;
            private OutgoingMailReview(OutgoingMail settings, boolean authenticated) {
                this.settings = settings;
                this.authenticated = authenticated;
            }
            public OutgoingMail settings() { return settings; }
            public boolean authenticated() { return authenticated; }
            private Selection selection() { return Selection.this; }
        }

        public OutgoingMailReview outgoingMail() throws SQLException {
            return readSelection(this::readOutgoingMail);
        }

        private OutgoingMailReview readOutgoingMail(Connection connection) throws SQLException {
            yearAccounting(connection, this, company.id());
            try (var query = connection.prepareStatement("""
                    SELECT mail_host,mail_port,mail_security,mail_bcc,
                           COALESCE(mail_auth,FALSE) OR mail_username IS NOT NULL OR mail_password IS NOT NULL
                    FROM company WHERE legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var row = query.executeQuery()) {
                    if (!row.next()) throw new SQLException("Selected company no longer exists");
                    return new OutgoingMailReview(new OutgoingMail(row.getString(1), row.getObject(2, Integer.class),
                            row.getString(3), row.getString(4)), row.getBoolean(5));
                }
            }
        }

        /** Saves connection settings only; never reads or redirects stored credentials. */
        public void saveOutgoingMail(OutgoingMailReview review, OutgoingMail input) throws SQLException {
            if (review == null || review.selection() != this || review.authenticated()) {
                throw new IllegalArgumentException("Authenticated mail settings cannot be changed here");
            }
            var host = companyText(input.host(), 1024);
            var bcc = companyText(input.bcc(), 4096);
            Integer port = input.port();
            if (host == null || port == null || port < 1 || port > 65535
                    || !("SSL_TLS".equals(input.security()) || "STARTTLS".equals(input.security()))
                    || (bcc != null && (bcc.contains("\r") || bcc.contains("\n")))) {
                throw new IllegalArgumentException("Provide a mail host, valid port and TLS mode");
            }
            try {
                if (new java.net.URI(null, null, host, port, null, null, null).getHost() == null) {
                    throw new IllegalArgumentException("Invalid mail host");
                }
            } catch (java.net.URISyntaxException invalid) {
                throw new IllegalArgumentException("Invalid mail host");
            }
            writeSelection(true, connection -> {
                var fresh = readOutgoingMail(connection);
                if (fresh.authenticated() || !fresh.settings().equals(review.settings())) {
                    throw new IllegalArgumentException("Outgoing mail settings changed; review again");
                }
                try (var update = connection.prepareStatement("""
                        UPDATE company SET mail_host=?,mail_port=?,mail_security=?,mail_bcc=? WHERE legacy_id=?
                        """)) {
                    update.setString(1, host);
                    update.setInt(2, port);
                    update.setString(3, input.security());
                    update.setString(4, bcc);
                    update.setInt(5, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        /** Payment instructions for the selected company, not historical document snapshots. */
        public record CompanyPaymentDetails(String bank, String bankgiro, String plusgiro, String iban, String bic) {}

        public final class PaymentDetailsReview {
            private final CompanyPaymentDetails details;
            private PaymentDetailsReview(CompanyPaymentDetails details) { this.details = details; }
            public CompanyPaymentDetails details() { return details; }
            private Selection selection() { return Selection.this; }
        }

        public PaymentDetailsReview companyPaymentDetails() throws SQLException {
            return readSelection(connection -> new PaymentDetailsReview(readPaymentDetails(connection)));
        }

        public CompanyPaymentDetails proposeCompanyPaymentDetails(PaymentDetailsReview review, CompanyPaymentDetails input) {
            if (review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            Objects.requireNonNull(input);
            var old = review.details();
            return new CompanyPaymentDetails(paymentDetail(old.bank(), input.bank()),
                    paymentDetail(old.bankgiro(), input.bankgiro()), paymentDetail(old.plusgiro(), input.plusgiro()),
                    paymentDetail(old.iban(), input.iban()), paymentDetail(old.bic(), input.bic()));
        }

        private static String paymentDetail(String old, String input) {
            return Objects.equals(old, input) ? old : companyText(input, 255);
        }

        public void saveCompanyPaymentDetails(PaymentDetailsReview review, CompanyPaymentDetails input) throws SQLException {
            var proposed = proposeCompanyPaymentDetails(review, input);
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                var expected = review.details();
                try (var update = connection.prepareStatement("""
                        UPDATE company SET bank=?, bank_account_number=?, plus_account_number=?, iban=?, swift_bic=?
                        WHERE legacy_id=? AND bank IS NOT DISTINCT FROM CAST(? AS VARCHAR(255)) AND bank_account_number IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND plus_account_number IS NOT DISTINCT FROM CAST(? AS VARCHAR(255)) AND iban IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND swift_bic IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        """)) {
                    String[] oldValues = {expected.bank(), expected.bankgiro(), expected.plusgiro(), expected.iban(), expected.bic()};
                    String[] newValues = {proposed.bank(), proposed.bankgiro(), proposed.plusgiro(), proposed.iban(), proposed.bic()};
                    for (int i = 0; i < oldValues.length; i++) {
                        update.setString(i + 1, newValues[i]);
                        update.setString(i + 7, oldValues[i]);
                    }
                    update.setInt(6, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Payment details changed; reload them before saving");
                }
                return null;
            });
        }

        private CompanyPaymentDetails readPaymentDetails(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement("""
                    SELECT bank, bank_account_number, plus_account_number, iban, swift_bic FROM company WHERE legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Selected company no longer exists");
                    return new CompanyPaymentDetails(rows.getString(1), rows.getString(2), rows.getString(3),
                            rows.getString(4), rows.getString(5));
                }
            }
        }

        /** Detached defaults, not text already copied onto documents. */
        public final class StandardTextReview {
            private final java.util.Map<se.swedsoft.bookkeeping.data.SSStandardText, String> texts;

            private StandardTextReview(java.util.Map<se.swedsoft.bookkeeping.data.SSStandardText, String> texts) {
                this.texts = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(texts));
            }

            public java.util.Map<se.swedsoft.bookkeeping.data.SSStandardText, String> texts() { return texts; }
            private Selection selection() { return Selection.this; }
        }

        public StandardTextReview standardTexts() throws SQLException {
            return readSelection(connection -> new StandardTextReview(yearAccounting(connection, this, company.id())
                    .getCurrentCompany().getStandardTexts()));
        }

        public void saveStandardText(StandardTextReview expected, se.swedsoft.bookkeeping.data.SSStandardText kind,
                String value) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Company selection changed");
            Objects.requireNonNull(kind);
            if (value != null && value.length() > 16384) throw new IllegalArgumentException("Standard text is too long");
            writeSelection(true, connection -> {
                var saved = yearAccounting(connection, this, company.id()).getCurrentCompany().getStandardTexts();
                if (!Objects.equals(saved.get(kind), expected.texts().get(kind))) {
                    throw new SQLException("Standard text changed; reload it before saving");
                }
                try (var delete = connection.prepareStatement("""
                        DELETE FROM company_standard_text WHERE text_type=?
                        AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                        """)) {
                    delete.setString(1, kind.name());
                    delete.setInt(2, company.id());
                    delete.executeUpdate();
                }
                if (value != null && !value.isEmpty()) {
                    try (var insert = connection.prepareStatement("""
                            INSERT INTO company_standard_text(company_id,text_type,text_value)
                            SELECT id,?,? FROM company WHERE legacy_id=?
                            """)) {
                        insert.setString(1, kind.name());
                        insert.setString(2, value);
                        insert.setInt(3, company.id());
                        if (insert.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                    }
                }
                return null;
            });
        }

        /** Stored default VAT percentages for future documents, not document snapshots. */
        public record CompanyVatRates(BigDecimal first, BigDecimal second, BigDecimal third) {}

        public final class VatRatesReview {
            private final CompanyVatRates rates;
            private VatRatesReview(CompanyVatRates rates) { this.rates = rates; }
            public CompanyVatRates rates() { return rates; }
            private Selection selection() { return Selection.this; }
        }

        public VatRatesReview companyVatRates() throws SQLException {
            return readSelection(connection -> {
                try (var query = connection.prepareStatement(
                        "SELECT tax_rate_1, tax_rate_2, tax_rate_3 FROM company WHERE legacy_id=?")) {
                    query.setInt(1, company.id());
                    try (var row = query.executeQuery()) {
                        if (!row.next()) throw new SQLException("Selected company no longer exists");
                        return new VatRatesReview(new CompanyVatRates(row.getBigDecimal(1),
                                row.getBigDecimal(2), row.getBigDecimal(3)));
                    }
                }
            });
        }

        public CompanyVatRates proposeCompanyVatRates(VatRatesReview review, CompanyVatRates rates) {
            if (review == null || review.selection() != this || rates == null) {
                throw new IllegalArgumentException("Company selection changed");
            }
            var expected = review.rates();
            var proposed = new BigDecimal[] {rates.first(), rates.second(), rates.third()};
            var previous = new BigDecimal[] {expected.first(), expected.second(), expected.third()};
            for (int i = 0; i < proposed.length; i++) {
                var value = proposed[i];
                if (Objects.equals(value, previous[i])) continue;
                if (value == null || value.signum() < 0 || value.compareTo(BigDecimal.valueOf(100)) > 0
                        || value.stripTrailingZeros().scale() > 30) {
                    throw new IllegalArgumentException("VAT percentage must be between 0 and 100 with at most 30 decimals");
                }
                proposed[i] = value.stripTrailingZeros();
            }
            return new CompanyVatRates(proposed[0], proposed[1], proposed[2]);
        }

        public void saveCompanyVatRates(VatRatesReview review, CompanyVatRates rates) throws SQLException {
            var next = proposeCompanyVatRates(review, rates);
            var old = review.rates();
            var proposed = new BigDecimal[] {next.first(), next.second(), next.third()};
            var previous = new BigDecimal[] {old.first(), old.second(), old.third()};
            writeSelection(true, connection -> {
                try (var update = connection.prepareStatement("""
                        UPDATE company SET tax_rate_1=?, tax_rate_2=?, tax_rate_3=? WHERE legacy_id=?
                        AND tax_rate_1 IS NOT DISTINCT FROM CAST(? AS DECIMAL(100,30))
                        AND tax_rate_2 IS NOT DISTINCT FROM CAST(? AS DECIMAL(100,30))
                        AND tax_rate_3 IS NOT DISTINCT FROM CAST(? AS DECIMAL(100,30))
                        """)) {
                    for (int i = 0; i < proposed.length; i++) {
                        update.setBigDecimal(i + 1, proposed[i]);
                        update.setBigDecimal(i + 5, previous[i]);
                    }
                    update.setInt(4, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Company VAT rates changed; review again");
                }
                return null;
            });
        }

        /** Company defaults; changing these does not rewrite issued documents. */
        public record CompanyPaymentDefaults(BigDecimal interest, BigDecimal reminderFee) {}

        public final class PaymentDefaultsReview {
            private final CompanyPaymentDefaults defaults;
            private PaymentDefaultsReview(CompanyPaymentDefaults defaults) { this.defaults = defaults; }
            public CompanyPaymentDefaults defaults() { return defaults; }
            private Selection selection() { return Selection.this; }
        }

        public PaymentDefaultsReview companyPaymentDefaults() throws SQLException {
            return readSelection(connection -> {
                try (var query = connection.prepareStatement(
                        "SELECT delay_interest, reminder_fee FROM company WHERE legacy_id=?")) {
                    query.setInt(1, company.id());
                    try (var row = query.executeQuery()) {
                        if (!row.next()) throw new SQLException("Selected company no longer exists");
                        return new PaymentDefaultsReview(new CompanyPaymentDefaults(row.getBigDecimal(1), row.getBigDecimal(2)));
                    }
                }
            });
        }

        public CompanyPaymentDefaults proposeCompanyPaymentDefaults(PaymentDefaultsReview review,
                CompanyPaymentDefaults proposed) {
            if (review == null || review.selection() != this || proposed == null) {
                throw new IllegalArgumentException("Company selection changed");
            }
            var old = review.defaults();
            return new CompanyPaymentDefaults(
                    paymentDefault(proposed.interest(), old.interest(), 30, BigDecimal.valueOf(100)),
                    paymentDefault(proposed.reminderFee(), old.reminderFee(), 2, null));
        }

        public void saveCompanyPaymentDefaults(PaymentDefaultsReview review, CompanyPaymentDefaults proposed)
                throws SQLException {
            var next = proposeCompanyPaymentDefaults(review, proposed);
            var old = review.defaults();
            writeSelection(true, connection -> {
                try (var update = connection.prepareStatement("""
                        UPDATE company SET delay_interest=?, reminder_fee=? WHERE legacy_id=?
                        AND delay_interest IS NOT DISTINCT FROM CAST(? AS DECIMAL(100,30))
                        AND reminder_fee IS NOT DISTINCT FROM CAST(? AS DECIMAL(100,30))
                        """)) {
                    update.setBigDecimal(1, next.interest());
                    update.setBigDecimal(2, next.reminderFee());
                    update.setInt(3, company.id());
                    update.setBigDecimal(4, old.interest());
                    update.setBigDecimal(5, old.reminderFee());
                    if (update.executeUpdate() != 1) throw new SQLException("Company payment defaults changed; review again");
                }
                return null;
            });
        }

        private static BigDecimal paymentDefault(BigDecimal input, BigDecimal old, int decimals, BigDecimal maximum) {
            if (Objects.equals(input, old) || input == null) return input;
            var value = input.stripTrailingZeros();
            if (value.signum() < 0 || value.scale() > decimals || value.precision() - (long) value.scale() > 70
                    || (maximum != null && value.compareTo(maximum) > 0)) {
                throw new IllegalArgumentException("Invalid company payment default");
            }
            return value;
        }

        public record MeasurementUnits(String weight, String volume, boolean weightEditable, boolean volumeEditable) {}

        public final class MeasurementUnitsReview {
            private final MeasurementUnits units;
            private MeasurementUnitsReview(MeasurementUnits units) { this.units = units; }
            public MeasurementUnits units() { return units; }
            private Selection selection() { return Selection.this; }
        }

        public MeasurementUnitsReview companyMeasurementUnits() throws SQLException {
            return readSelection(connection -> new MeasurementUnitsReview(readMeasurementUnits(connection)));
        }

        private MeasurementUnits readMeasurementUnits(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement("""
                    SELECT c.weight_unit, c.volume_unit,
                        NOT EXISTS (SELECT 1 FROM product WHERE company_id=c.id AND weight<>0),
                        NOT EXISTS (SELECT 1 FROM product WHERE company_id=c.id AND volume<>0)
                    FROM company c WHERE legacy_id=?
                    """)) {
                query.setInt(1, company.id());
                try (var row = query.executeQuery()) {
                    if (!row.next()) throw new SQLException("Selected company no longer exists");
                    return new MeasurementUnits(row.getString(1), row.getString(2), row.getBoolean(3), row.getBoolean(4));
                }
            }
        }

        public MeasurementUnits proposeCompanyMeasurementUnits(MeasurementUnitsReview review, String weight, String volume) {
            if (review == null || review.selection() != this) throw new IllegalArgumentException("Company selection changed");
            var old = review.units();
            var nextWeight = Objects.equals(weight, old.weight()) ? weight : companyText(weight, 255);
            var nextVolume = Objects.equals(volume, old.volume()) ? volume : companyText(volume, 255);
            if ((!old.weightEditable() && !Objects.equals(nextWeight, old.weight()))
                    || (!old.volumeEditable() && !Objects.equals(nextVolume, old.volume()))) {
                throw new IllegalArgumentException("Existing article measurements prevent changing their unit");
            }
            return new MeasurementUnits(nextWeight, nextVolume, old.weightEditable(), old.volumeEditable());
        }

        public void saveCompanyMeasurementUnits(MeasurementUnitsReview review, String weight, String volume)
                throws SQLException {
            var next = proposeCompanyMeasurementUnits(review, weight, volume);
            writeSelection(true, connection -> {
                var current = readMeasurementUnits(connection);
                if (!current.equals(review.units())) throw new SQLException("Measurement units or articles changed; review again");
                try (var update = connection.prepareStatement(
                        "UPDATE company SET weight_unit=?, volume_unit=? WHERE legacy_id=?")) {
                    update.setString(1, next.weight());
                    update.setString(2, next.volume());
                    update.setInt(3, company.id());
                    if (update.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        public record CompanyDeliveryDefaults(String term, String method, String estimate, String paymentTerm, String unit) {}

        public final class DeliveryDefaultsReview {
            private final CompanyDeliveryDefaults defaults;
            private final List<String> terms, methods, paymentTerms, units;

            private DeliveryDefaultsReview(CompanyDeliveryDefaults defaults, List<String> terms, List<String> methods,
                    List<String> paymentTerms, List<String> units) {
                this.defaults = defaults;
                this.terms = terms;
                this.methods = methods;
                this.paymentTerms = paymentTerms;
                this.units = units;
            }
            private Selection selection() { return Selection.this; }
            public CompanyDeliveryDefaults defaults() { return defaults; }
            public List<String> terms() { return terms; }
            public List<String> methods() { return methods; }
            public List<String> paymentTerms() { return paymentTerms; }
            public List<String> units() { return units; }
        }

        public DeliveryDefaultsReview companyDeliveryDefaults() throws SQLException {
            return readSelection(connection -> {
                var register = new NormalizedRegisterStore(connection);
                try (var query = connection.prepareStatement(
                        "SELECT delivery_term_name, delivery_way_name, estimated_delivery, payment_term_name, standard_unit_name FROM company WHERE legacy_id=?")) {
                    query.setInt(1, company.id());
                    try (var row = query.executeQuery()) {
                        if (!row.next()) throw new SQLException("Selected company no longer exists");
                        return new DeliveryDefaultsReview(new CompanyDeliveryDefaults(
                                row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getString(5)),
                                register.getDeliveryTerms().stream().map(term -> term.getName()).toList(),
                                register.getDeliveryWays().stream().map(method -> method.getName()).toList(),
                                register.getPaymentTerms().stream().map(term -> term.getName()).toList(),
                                register.getUnits().stream().map(unit -> unit.getName()).toList());
                    }
                }
            });
        }

        public CompanyDeliveryDefaults proposeCompanyDeliveryDefaults(DeliveryDefaultsReview review, CompanyDeliveryDefaults proposed) {
            if (review == null || review.selection() != this || proposed == null) {
                throw new IllegalArgumentException("Company selection changed");
            }
            if ((proposed.term() != null && !review.terms().contains(proposed.term()))
                    || (proposed.method() != null && !review.methods().contains(proposed.method()))
                    || (proposed.paymentTerm() != null && !review.paymentTerms().contains(proposed.paymentTerm()))
                    || (proposed.unit() != null && !review.units().contains(proposed.unit()))) {
                throw new IllegalArgumentException("Choose reviewed defaults from the register");
            }
            var old = review.defaults();
            var estimate = Objects.equals(old.estimate(), proposed.estimate())
                    ? old.estimate() : companyText(proposed.estimate(), 255);
            return new CompanyDeliveryDefaults(proposed.term(), proposed.method(), estimate,
                    proposed.paymentTerm(), proposed.unit());
        }

        public void saveCompanyDeliveryDefaults(DeliveryDefaultsReview review, CompanyDeliveryDefaults proposed)
                throws SQLException {
            var next = proposeCompanyDeliveryDefaults(review, proposed);
            var old = review.defaults();
            writeSelection(true, connection -> {
                try (var update = connection.prepareStatement("""
                        UPDATE company SET delivery_term_name=?, delivery_way_name=?, estimated_delivery=?,
                            payment_term_name=?, standard_unit_name=? WHERE legacy_id=?
                        AND delivery_term_name IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND delivery_way_name IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND estimated_delivery IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND payment_term_name IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        AND standard_unit_name IS NOT DISTINCT FROM CAST(? AS VARCHAR(255))
                        """)) {
                    update.setString(1, next.term());
                    update.setString(2, next.method());
                    update.setString(3, next.estimate());
                    update.setString(4, next.paymentTerm());
                    update.setString(5, next.unit());
                    update.setInt(6, company.id());
                    update.setString(7, old.term());
                    update.setString(8, old.method());
                    update.setString(9, old.estimate());
                    update.setString(10, old.paymentTerm());
                    update.setString(11, old.unit());
                    if (update.executeUpdate() != 1) throw new SQLException("Company delivery defaults changed; review again");
                }
                return null;
            });
        }

        /** Company VAT reporting interval; null or a historical value may be read but not assigned. */
        public final class VatPeriodReview {
            private final Integer months;
            private VatPeriodReview(Integer months) { this.months = months; }
            public Integer months() { return months; }
            private Selection selection() { return Selection.this; }
        }

        public VatPeriodReview vatPeriod() throws SQLException {
            return readSelection(connection -> new VatPeriodReview(readVatPeriod(connection)));
        }

        /** Suggests a completed period only when it fits the explicitly selected year. */
        public java.util.Optional<VatReportingPeriod.Range> suggestVatDates() throws SQLException {
            return readSelection(connection -> {
                var months = readVatPeriod(connection);
                var years = new org.fribok.bookkeeping.dataformat.NormalizedAccountingReader()
                        .years(connection, company.id()).stream()
                        .map(y -> new VatReportingPeriod.Range(y.getLocalFrom(), y.getLocalTo())).toList();
                var selected = new VatReportingPeriod.Range(year.from(), year.to());
                return VatReportingPeriod.suggest(months,
                        LocalDate.now(clock.withZone(java.time.ZoneId.of("Europe/Stockholm"))), years)
                        .filter(range -> VatReportingPeriod.within(range, selected));
            });
        }

        private Integer readVatPeriod(Connection connection) throws SQLException {
            try (var query = connection.prepareStatement("""
                    SELECT c.vat_period FROM company c JOIN accounting_year y ON y.company_id=c.id
                    WHERE c.legacy_id=? AND y.legacy_id=? AND y.starts_on=? AND y.ends_on=?
                    """)) {
                query.setInt(1, company.id());
                query.setInt(2, year.id());
                query.setObject(3, year.from());
                query.setObject(4, year.to());
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new SQLException("Selected accounting year changed");
                    return rows.getObject(1, Integer.class);
                }
            }
        }

        /** Saves only the VAT reporting interval after revalidating the selected company and year. */
        public void saveVatPeriod(VatPeriodReview review, int months) throws SQLException {
            if (review == null || review.selection() != this || !List.of(1, 3, 12).contains(months)) {
                throw new IllegalArgumentException("Ogiltig momsperiod eller ändrat företagsval.");
            }
            writeSelection(true, connection -> {
                if (!Objects.equals(review.months(), readVatPeriod(connection))) {
                    throw new IllegalArgumentException("Momsperioden har ändrats. Läs in den igen.");
                }
                try (var update = connection.prepareStatement("""
                        UPDATE company SET vat_period=? WHERE legacy_id=? AND vat_period IS NOT DISTINCT FROM CAST(? AS INTEGER)
                        """)) {
                    update.setInt(1, months);
                    update.setInt(2, company.id());
                    update.setObject(3, review.months(), java.sql.Types.INTEGER);
                    if (update.executeUpdate() != 1) throw new SQLException("VAT reporting interval changed");
                }
                return null;
            });
        }

        /** The input VAT default and eligible accounts in the selected year. */
        public final class InputVatDefaultReview {
            private final Integer current;
            private final List<NormalizedAccountMaintenance.Account> accounts;
            private InputVatDefaultReview(Integer current, List<NormalizedAccountMaintenance.Account> accounts) {
                this.current = current;
                this.accounts = accounts;
            }
            public Integer current() { return current; }
            public List<NormalizedAccountMaintenance.Account> accounts() { return accounts; }
            private Selection selection() { return Selection.this; }
        }

        public InputVatDefaultReview inputVatDefault() throws SQLException {
            return readSelection(this::readInputVatDefault);
        }

        private InputVatDefaultReview readInputVatDefault(Connection connection) throws SQLException {
            var accounting = yearAccounting(connection, this, company.id());
            var current = accounting.getCurrentCompany().getDefaultAccount(
                    se.swedsoft.bookkeeping.data.common.SSDefaultAccount.IncommingTax);
            var accounts = new NormalizedAccountMaintenance(connection, company.id(), year.id()).list().stream()
                    .filter(a -> a.active() && !a.projectRequired() && !a.unitRequired() && "I".equals(a.vat())).toList();
            return new InputVatDefaultReview(current, accounts);
        }

        /** Sets only the company input VAT default, not any existing document snapshot. */
        public void saveInputVatDefault(InputVatDefaultReview review, int number) throws SQLException {
            if (review == null || review.selection() != this) {
                throw new IllegalArgumentException("Kontounderlaget tillhör inte detta företagsval.");
            }
            writeSelection(true, connection -> {
                var fresh = readInputVatDefault(connection);
                if (!Objects.equals(review.current(), fresh.current()) || !review.accounts().equals(fresh.accounts())
                        || fresh.accounts().stream().noneMatch(a -> a.number() == number)) {
                    throw new IllegalArgumentException("Kontot kan inte användas eller underlaget har ändrats. Läs in igen.");
                }
                if (Objects.equals(fresh.current(), number)) return null;
                try (var sql = connection.prepareStatement("""
                        MERGE INTO company_default_account a USING (SELECT id FROM company WHERE legacy_id=?) c
                        ON a.company_id=c.id AND a.account_type='IncommingTax'
                        WHEN MATCHED THEN UPDATE SET account_number=?
                        WHEN NOT MATCHED THEN INSERT (company_id,account_type,account_number) VALUES(c.id,'IncommingTax',?)
                        """)) {
                    sql.setInt(1, company.id());
                    sql.setInt(2, number);
                    sql.setInt(3, number);
                    if (sql.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
                }
                return null;
            });
        }

        public final class SequenceReview {
            private final DocumentSequence sequence;
            private final int floor;
            private SequenceReview(DocumentSequence sequence, int floor) {
                this.sequence = sequence;
                this.floor = floor;
            }
            public int floor() { return floor; }
            private Selection selection() { return Selection.this; }
        }

        public SequenceReview documentSequence(DocumentSequence sequence) throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new SequenceReview(sequence, sequence.floor(connection, company.id()));
            });
        }

        /** Raises the effective floor without reusing reserved numbers or altering existing documents. */
        public void raiseDocumentSequence(SequenceReview review, int floor) throws SQLException {
            if (review == null || review.selection() != this || floor <= review.floor() || floor == Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Choose a higher numbering floor below the integer limit");
            }
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                if (review.sequence.floor(connection, company.id()) != review.floor()) {
                    throw new IllegalArgumentException("Numbering floor changed; review again");
                }
                review.sequence.raise(connection, company.id(), floor);
                return null;
            });
        }

        /** Payment defaults apply to new documents; existing payment snapshots are untouched. */
        public final class PaymentAccountReview {
            private final Integer incoming;
            private final Integer outgoing;
            private final List<NormalizedAccountMaintenance.Account> accounts;

            private PaymentAccountReview(Integer incoming, Integer outgoing,
                    List<NormalizedAccountMaintenance.Account> accounts) {
                this.incoming = incoming;
                this.outgoing = outgoing;
                this.accounts = accounts;
            }

            public Integer incoming() { return incoming; }
            public Integer outgoing() { return outgoing; }
            public List<NormalizedAccountMaintenance.Account> accounts() { return accounts; }
            private Selection selection() { return Selection.this; }
        }

        public PaymentAccountReview paymentAccountDefaults() throws SQLException {
            return readSelection(this::readPaymentAccountDefaults);
        }

        private PaymentAccountReview readPaymentAccountDefaults(Connection connection) throws SQLException {
            var accounting = sieAccounting(connection);
            var fiscalYear = accounting.getCurrentYear();
            var balanceAccounts = accounting.getAccounts(fiscalYear).stream()
                    .filter(a -> se.swedsoft.bookkeeping.calc.math.SSAccountMath.isBalanceAccount(a, fiscalYear))
                    .map(a -> a.getNumber()).collect(java.util.stream.Collectors.toSet());
            var accounts = new NormalizedAccountMaintenance(connection, company.id(), year.id()).list().stream()
                    .filter(a -> a.active() && !a.projectRequired() && !a.unitRequired()
                            && balanceAccounts.contains(a.number())).toList();
            var selected = accounting.getCurrentCompany();
            return new PaymentAccountReview(selected.getDefaultAccount(SSDefaultAccount.InPayment),
                    selected.getDefaultAccount(SSDefaultAccount.OutPayment), accounts);
        }

        /** Saves either or both payment defaults after rechecking the selected-year choices. */
        public void savePaymentAccountDefaults(PaymentAccountReview review, Integer incoming, Integer outgoing)
                throws SQLException {
            if (review == null || review.selection() != this || (incoming == null && outgoing == null)) {
                throw new IllegalArgumentException("Select at least one payment account in this company/year");
            }
            writeSelection(true, connection -> {
                var fresh = readPaymentAccountDefaults(connection);
                if (!Objects.equals(review.incoming(), fresh.incoming())
                        || !Objects.equals(review.outgoing(), fresh.outgoing())
                        || !review.accounts().equals(fresh.accounts())) {
                    throw new IllegalArgumentException("Payment account defaults changed; review again");
                }
                if ((incoming != null && fresh.accounts().stream().noneMatch(a -> a.number() == incoming))
                        || (outgoing != null && fresh.accounts().stream().noneMatch(a -> a.number() == outgoing))) {
                    throw new IllegalArgumentException("Payment account must be an eligible selected-year balance account");
                }
                if (incoming != null && !incoming.equals(fresh.incoming())) {
                    saveCompanyDefaultAccount(connection, SSDefaultAccount.InPayment, incoming);
                }
                if (outgoing != null && !outgoing.equals(fresh.outgoing())) {
                    saveCompanyDefaultAccount(connection, SSDefaultAccount.OutPayment, outgoing);
                }
                return null;
            });
        }

        /** One company default and its eligible accounts, bound to the reviewed selection. */
        public final class DefaultAccountReview {
            private final SSDefaultAccount role;
            private final Integer current;
            private final List<NormalizedAccountMaintenance.Account> accounts;

            private DefaultAccountReview(SSDefaultAccount role, Integer current,
                    List<NormalizedAccountMaintenance.Account> accounts) {
                this.role = role;
                this.current = current;
                this.accounts = accounts;
            }

            public Integer current() { return current; }
            public List<NormalizedAccountMaintenance.Account> accounts() { return accounts; }
            private Selection selection() { return Selection.this; }
        }

        public DefaultAccountReview companyDefaultAccount(SSDefaultAccount role) throws SQLException {
            Objects.requireNonNull(role);
            return readSelection(connection -> readCompanyDefaultAccount(connection, role));
        }

        private DefaultAccountReview readCompanyDefaultAccount(Connection connection, SSDefaultAccount role)
                throws SQLException {
            var accounting = sieAccounting(connection);
            var fiscalYear = accounting.getCurrentYear();
            var eligible = accounting.getAccounts(fiscalYear).stream().filter(account -> switch (role) {
                case CustomerClaim, SupplierDebt, Cash, InPayment, OutPayment, IncommingTax, Tax1, Tax2, Tax3 ->
                    se.swedsoft.bookkeeping.calc.math.SSAccountMath.isBalanceAccount(account, fiscalYear);
                default -> se.swedsoft.bookkeeping.calc.math.SSAccountMath.isResultAccount(account, fiscalYear);
            }).map(account -> account.getNumber()).collect(java.util.stream.Collectors.toSet());
            var choices = new NormalizedAccountMaintenance(connection, company.id(), year.id()).list().stream()
                    .filter(a -> a.active() && !a.projectRequired() && !a.unitRequired() && eligible.contains(a.number()))
                    .filter(a -> switch (role) {
                        case IncommingTax -> "I".equals(a.vat());
                        case Tax1 -> "U1".equals(a.vat());
                        case Tax2 -> "U2".equals(a.vat());
                        case Tax3 -> "U3".equals(a.vat());
                        default -> true;
                    }).toList();
            return new DefaultAccountReview(role, accounting.getCurrentCompany().getDefaultAccount(role), choices);
        }

        public void saveReviewedDefaultAccount(DefaultAccountReview review, int number) throws SQLException {
            if (review == null || review.selection() != this) {
                throw new IllegalArgumentException("Account review belongs to another selection");
            }
            writeSelection(true, connection -> {
                var fresh = readCompanyDefaultAccount(connection, review.role);
                if (!Objects.equals(review.current(), fresh.current()) || !review.accounts().equals(fresh.accounts())
                        || fresh.accounts().stream().noneMatch(a -> a.number() == number)) {
                    throw new IllegalArgumentException("Account is ineligible or the review changed");
                }
                if (!Objects.equals(fresh.current(), number)) saveCompanyDefaultAccount(connection, review.role, number);
                return null;
            });
        }

        private void saveCompanyDefaultAccount(Connection connection, SSDefaultAccount type, int number)
                throws SQLException {
            try (var sql = connection.prepareStatement("""
                    MERGE INTO company_default_account a USING (SELECT id FROM company WHERE legacy_id=?) c
                    ON a.company_id=c.id AND a.account_type=CAST(? AS VARCHAR(100))
                    WHEN MATCHED THEN UPDATE SET account_number=?
                    WHEN NOT MATCHED THEN INSERT (company_id,account_type,account_number) VALUES(c.id,?,?)
                    """)) {
                sql.setInt(1, company.id());
                sql.setString(2, type.name());
                sql.setInt(3, number);
                sql.setString(4, type.name());
                sql.setInt(5, number);
                if (sql.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
            }
        }

        /** Company/year-bound review of account definitions. */
        public final class AccountReview {
            private final List<org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account> accounts;
            private AccountReview(List<org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account> accounts) {
                this.accounts = accounts;
            }
            public List<org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account> accounts() { return accounts; }
            private Selection selection() { return Selection.this; }
        }

        public AccountReview accountDefinitions() throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new AccountReview(new org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance(
                        connection, company.id(), year.id()).list());
            });
        }

        public void saveAccount(AccountReview review,
                org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account expected,
                int number, String description) throws SQLException {
            if (review.selection() != this || expected != null && !review.accounts().contains(expected)) {
                throw new IllegalArgumentException("Kontot tillhör inte det granskade företagsvalet.");
            }
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                new org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance(connection, company.id(), year.id())
                        .save(expected, number, description);
                return null;
            });
        }

        public void deleteAccount(AccountReview review,
                org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance.Account expected) throws SQLException {
            if (review == null || review.selection() != this || !review.accounts().contains(expected)) {
                throw new IllegalArgumentException("Kontot tillhör inte det granskade företagsvalet.");
            }
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                new org.fribok.bookkeeping.dataformat.NormalizedAccountMaintenance(connection, company.id(), year.id())
                        .delete(expected);
                return null;
            });
        }

        /** Binds a reviewed global plan catalogue to the active company/year selection. */
        public final class PlanCatalogueReview {
            private final List<org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan> plans;
            private PlanCatalogueReview(List<org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan> plans) {
                this.plans = plans;
            }
            public List<org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan> plans() { return plans; }
            private Selection selection() { return Selection.this; }
        }

        public PlanCatalogueReview planCatalogue() throws SQLException {
            return readSelection(connection -> {
                yearAccounting(connection, this, company.id());
                return new PlanCatalogueReview(new org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance(connection).list());
            });
        }

        public int copyPlanTemplate(PlanCatalogueReview review,
                org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan source, String name) throws SQLException {
            requireReviewedPlan(review, source);
            return writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                return new org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance(connection).copy(source, name);
            });
        }

        public void changePlanTemplate(PlanCatalogueReview review,
                org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan source, String name) throws SQLException {
            requireReviewedPlan(review, source);
            writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                var store = new org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance(connection);
                if (name == null) store.delete(source); else store.rename(source, name);
                return null;
            });
        }

        private void requireReviewedPlan(PlanCatalogueReview review,
                org.fribok.bookkeeping.dataformat.NormalizedPlanCatalogueMaintenance.Plan plan) {
            if (review.selection() != this || !review.plans().contains(plan)) {
                throw new IllegalArgumentException("Kontoplansmallen tillhör inte det granskade valet.");
            }
        }

        /** Lists open orders from the guarded purchasing workflow. Run off EDT. */
        public List<NormalizedPurchaseReceipt.Pending> pendingPurchases() throws SQLException {
            return readSelection(connection -> new NormalizedPurchaseReceipt(connection, company.id()).pending());
        }

        /** Lists saved sources for a new purchase draft. Run off EDT. */
        public List<NormalizedPurchaseReceipt.CopySource> purchaseCopySources() throws SQLException {
            return readSelection(connection -> new NormalizedPurchaseReceipt(connection, company.id()).copySources());
        }

        /** Reads the ordered quantities and prices into an unsaved draft. Run off EDT. */
        public NormalizedPurchaseReceipt.OrderDraft copyPurchaseDraft(long id, LocalDate date) throws SQLException {
            return readSelection(connection -> {
                requireStockDocumentDate(connection, date);
                return new NormalizedPurchaseReceipt(connection, company.id()).copyDraft(id, date);
            });
        }

        /** Lists tracked purchasing orders, including completed orders. Run off EDT. */
        public List<NormalizedPurchaseReceipt.HistoryOrder> purchaseHistoryOrders() throws SQLException {
            return readSelection(connection -> new NormalizedPurchaseReceipt(connection, company.id()).historyOrders());
        }

        /** Reads the recorded receipt history for a scoped order. Run off EDT. */
        public List<NormalizedPurchaseReceipt.HistoryRow> purchaseHistory(long id) throws SQLException {
            return readSelection(connection -> new NormalizedPurchaseReceipt(connection, company.id()).history(id));
        }

        /** Previews received quantities at stored order prices without creating an invoice. Run off EDT. */
        public NormalizedReceiptInvoicePreview.Preview purchaseInvoicePreview(long orderId, long deliveryId)
                throws SQLException {
            return readSelection(connection -> NormalizedReceiptInvoicePreview.read(connection, company.id(), orderId, deliveryId));
        }

        /** Immutable inventory preview bound to its company and accounting year. */
        public final class InventoryCountPreview {
            private final NormalizedInventoryCount.Preview value;

            private InventoryCountPreview(NormalizedInventoryCount.Preview value) { this.value = value; }
            public NormalizedInventoryCount.Preview value() { return value; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the current physical balance without writing. Run off EDT. */
        public InventoryCountPreview previewInventoryCount(NormalizedInventoryCount.Draft draft) throws SQLException {
            return readSelection(connection -> {
                requireStockDocumentDate(connection, draft.date());
                return new InventoryCountPreview(new NormalizedInventoryCount(connection, company.id()).preview(draft));
            });
        }

        /** Confirms the reviewed count only if stock and numbering still match. Run off EDT. */
        public NormalizedInventoryCount.Created createInventoryCount(InventoryCountPreview expected) throws SQLException {
            Objects.requireNonNull(expected, "Expected inventory count");
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                requireStockDocumentDate(connection, expected.value().draft().date());
                return new NormalizedInventoryCount(connection, company.id()).create(expected.value());
            });
        }

        /** Lists stored inventory or outbound delivery headers for the active company. Run off EDT. */
        public List<HistoryHeader> stockHistory(HistoryKind kind) throws SQLException {
            return readSelection(connection -> new NormalizedStockDocumentStore(connection).history(company.id(), kind));
        }

        /** Reads the selected document by type and SQL ID in the active company. Run off EDT. */
        public Optional<HistoryDocument> stockHistoryDocument(HistoryKind kind, long id) throws SQLException {
            return readSelection(connection -> new NormalizedStockDocumentStore(connection)
                    .historyDocument(company.id(), kind, id));
        }

        /** A correction preview may only be confirmed under the selection that created it. */
        public final class StockCorrectionReview {
            private final NormalizedStockCorrection.Preview value;
            private boolean used;

            private StockCorrectionReview(NormalizedStockCorrection.Preview value) { this.value = value; }
            public NormalizedStockCorrection.Preview value() { return value; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the link from either the original or the correction. Run off EDT. */
        public Optional<NormalizedStockCorrection.Link> stockCorrectionLink(HistoryKind kind, long id) throws SQLException {
            return readSelection(connection -> new NormalizedStockCorrection(connection, company.id()).link(kind, id));
        }

        /** Previews an inverse stock movement without editing the original. Run off EDT. */
        public StockCorrectionReview previewStockCorrection(NormalizedStockCorrection.Draft draft) throws SQLException {
            return readSelection(connection -> {
                requireStockDocumentDate(connection, draft.date());
                return new StockCorrectionReview(new NormalizedStockCorrection(connection, company.id()).preview(draft));
            });
        }

        /** Saves one linked correction, rechecking source and balances. Run off EDT. */
        public NormalizedStockCorrection.Link confirmStockCorrection(StockCorrectionReview expected) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                expected.used = true;
                requireStockDocumentDate(connection, expected.value().draft().date());
                return new NormalizedStockCorrection(connection, company.id()).confirm(expected.value());
            });
        }

        /** Immutable preview bound to the exact company/year selection that read it. */
        public final class OutboundDeliveryPreview {
            private final NormalizedOutboundDelivery.Preview value;

            private OutboundDeliveryPreview(NormalizedOutboundDelivery.Preview value) { this.value = value; }
            public NormalizedOutboundDelivery.Preview value() { return value; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads a standalone dispatch preview without writing. Run off EDT. */
        public OutboundDeliveryPreview previewOutboundDelivery(NormalizedOutboundDelivery.Draft draft) throws SQLException {
            return readSelection(connection -> {
                requireStockDocumentDate(connection, draft.date());
                return new OutboundDeliveryPreview(new NormalizedOutboundDelivery(connection, company.id()).preview(draft));
            });
        }

        /** Saves the confirmed dispatch after an exact reread inside the write transaction. Run off EDT. */
        public NormalizedOutboundDelivery.Created createOutboundDelivery(OutboundDeliveryPreview expected) throws SQLException {
            Objects.requireNonNull(expected, "Expected outbound delivery");
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                requireStockDocumentDate(connection, expected.value().draft().date());
                return new NormalizedOutboundDelivery(connection, company.id()).create(expected.value());
            });
        }

        /** Captures the product register and sales report inputs before detached rendering. */
        public ProductRevenueSnapshot productRevenue(boolean includePurchases) throws SQLException {
            return readSelection(connection -> {
                var accounting = sieAccounting(connection);
                accounting.getCurrentYear().setVouchers(accounting.getVouchers());
                var products = new NormalizedRegisterStore(connection).getProducts(company.id());
                var invoices = new NormalizedInvoiceStore(connection);
                return new ProductRevenueSnapshot(accounting.getCurrentCompany(), accounting.getCurrentYear(),
                        products, invoices.getInvoices(company.id()), invoices.getCreditInvoices(company.id()),
                        includePurchases ? new NormalizedSupplierInvoiceStore(connection).getSupplierInvoices(company.id())
                                : List.of());
            });
        }

        /** Reads all-time stock counts for this company without writing. Run off EDT. */
        public List<NormalizedStockStore.OverviewRow> stockOverview() throws SQLException {
            return readSelection(connection -> new NormalizedStockStore(connection).overview(company.id()));
        }

        /** Creates one unbooked, stock-neutral invoice per reviewed delivery. Run off EDT. */
        public NormalizedSupplierInvoiceCreation.Created createReceiptInvoiceDraft(NormalizedReceiptInvoicePreview.Preview expected,
                NormalizedReceiptInvoiceDraft.Input input) throws SQLException {
            return writeSelection(true, connection -> {
                var accounting = yearAccounting(connection, this, company.id());
                return NormalizedReceiptInvoiceDraft.create(connection, accounting, company.id(), year.id(), expected, input);
            });
        }

        /** Reads the selected company's all-time stock projection for one article. Run off EDT. */
        public NormalizedPurchaseReceipt.Stock purchaseStock(String product) throws SQLException {
            return readSelection(connection -> new NormalizedPurchaseReceipt(connection, company.id()).stock(product));
        }

        /** Creates an order with one or more stock lines. Run off EDT. */
        public NormalizedPurchaseReceipt.Pending createPurchase(NormalizedPurchaseReceipt.OrderDraft draft)
                throws SQLException {
            return writeSelection(true, connection -> {
                requireStockDocumentDate(connection, draft.date());
                return new NormalizedPurchaseReceipt(connection, company.id()).create(draft);
            });
        }

        /** Receives the exact order that was shown by the selected company. Run off EDT. */
        public NormalizedPurchaseReceipt.Receipt receivePurchase(NormalizedPurchaseReceipt.Pending expected,
                LocalDate date) throws SQLException {
            return receivePurchase(expected, date, expected.remaining());
        }

        /** Receives selected quantities in reviewed row order. Run off EDT. */
        public NormalizedPurchaseReceipt.Receipt receivePurchase(NormalizedPurchaseReceipt.Pending expected,
                LocalDate date, List<Integer> amounts) throws SQLException {
            var reviewedAmounts = List.copyOf(amounts);
            return writeSelection(true, connection -> {
                requireStockDocumentDate(connection, date);
                return new NormalizedPurchaseReceipt(connection, company.id()).receive(expected, date, reviewedAmounts);
            });
        }

        /** Cancels the reviewed remainder; the order and prior deliveries stay in history. Run off EDT. */
        public List<NormalizedPurchaseReceipt.Stock> cancelPurchaseRemainder(NormalizedPurchaseReceipt.Pending expected)
                throws SQLException {
            return writeSelection(true, connection -> {
                yearAccounting(connection, this, company.id());
                return new NormalizedPurchaseReceipt(connection, company.id()).cancelRemainder(expected);
            });
        }

        private void requireStockDocumentDate(Connection connection, LocalDate date) throws SQLException {
            yearAccounting(connection, this, company.id());
            if (date == null || year.from() == null || year.to() == null || date.isBefore(year.from()) || date.isAfter(year.to())) {
                throw new IllegalArgumentException("Datumet måste ligga i valt räkenskapsår.");
            }
        }

        /** Lists company-scoped customer contacts. Run off EDT. */
        public List<CustomerContact> customerContacts() throws SQLException {
            return readSelection(connection -> new NormalizedRegisterStore(connection).customerContacts(company.id()));
        }

        /** Saves contact fields only if the reviewed customer snapshot is current. Run off EDT. */
        public boolean updateCustomerContact(CustomerContact expected, String phone, String phone2, String email)
                throws SQLException {
            Objects.requireNonNull(expected, "Expected customer contact");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateCustomerContact(company.id(), expected, phone, phone2, email));
        }

        /** Reads the raw profile and address snapshots for a customer in this company. Run off EDT. */
        public Optional<Profile> customerProfile(long id) throws SQLException {
            return readSelection(connection -> new NormalizedCustomerProfileStore(connection, company.id()).find(id));
        }

        /** Reads choices for the guarded customer profile form. Run off EDT. */
        public Lookups customerProfileLookups() throws SQLException {
            return readSelection(connection -> new NormalizedCustomerProfileStore(connection, company.id()).lookups());
        }

        /** Creates a customer in this company, with no inherited defaults. Run off EDT. */
        public void createCustomer(Details details) throws SQLException {
            Objects.requireNonNull(details, "Customer details");
            writeSelection(true, connection -> {
                new NormalizedCustomerProfileStore(connection, company.id()).create(details);
                return null;
            });
        }

        /** Writes a still-current customer profile and its addresses. Run off EDT. */
        public boolean updateCustomerProfile(Profile expected, Details details) throws SQLException {
            Objects.requireNonNull(expected, "Expected customer profile");
            Objects.requireNonNull(details, "Customer details");
            return compareAndSaveRegister(connection -> new NormalizedCustomerProfileStore(connection, company.id())
                    .update(expected, details));
        }

        /** Removes only a still-current, unreferenced customer in this company. Run off EDT. */
        public boolean deleteCustomer(Profile expected) throws SQLException {
            Objects.requireNonNull(expected, "Expected customer profile");
            return compareAndSaveRegister(connection -> new NormalizedCustomerProfileStore(connection, company.id())
                    .delete(expected));
        }

        /** Default date for a new customer order. */
        public LocalDate customerOrderDefaultDate() { return LocalDate.now(clock); }

        /** Lists customer orders for this company. Run off EDT. */
        public List<NormalizedCustomerOrders.Header> customerOrders() throws SQLException {
            return readSelection(connection -> new NormalizedCustomerOrders(connection, company.id()).list());
        }

        /** Binds one exact saved order to the active selection for compare-and-save. */
        public final class CustomerOrderReview {
            private final NormalizedCustomerOrders.Review review;

            private CustomerOrderReview(NormalizedCustomerOrders.Review review) { this.review = review; }

            public NormalizedCustomerOrders.Header header() { return review.header(); }
            public Draft draft() { return review.draft(); }
            private Selection selection() { return Selection.this; }
        }

        /** Loads company-scoped order details by SQL identity. Run off EDT. */
        public Optional<CustomerOrderReview> customerOrder(long id) throws SQLException {
            return readSelection(connection -> new NormalizedCustomerOrders(connection, company.id())
                    .read(id).map(CustomerOrderReview::new));
        }

        /** Assigns the number and creates an order in one guarded transaction. Run off EDT. */
        public NormalizedCustomerOrders.Header createCustomerOrder(Draft draft) throws SQLException {
            return writeSelection(true, connection -> new NormalizedCustomerOrders(connection, company.id()).create(draft));
        }

        /** Saves only the reviewed version under its own company selection. Run off EDT. */
        public NormalizedCustomerOrders.Header updateCustomerOrder(CustomerOrderReview expected, Draft draft)
                throws SQLException {
            Objects.requireNonNull(expected);
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> new NormalizedCustomerOrders(connection, company.id())
                    .update(expected.review, draft));
        }

        /** Default date for a new quotation. */
        public LocalDate tenderDefaultDate() { return LocalDate.now(clock); }

        /** Lists quotations in this company. Run off EDT. */
        public List<NormalizedTenders.Header> tenders() throws SQLException {
            return readSelection(connection -> new NormalizedTenders(connection, company.id()).list());
        }

        /** Exact quotation review bound to the current selection. */
        public final class TenderReview {
            private final NormalizedTenders.Review review;

            private TenderReview(NormalizedTenders.Review review) { this.review = review; }
            public NormalizedTenders.Header header() { return review.header(); }
            public NormalizedTenders.Draft draft() { return review.draft(); }
            private Selection selection() { return Selection.this; }
        }

        /** Loads one scoped quotation by SQL ID. Run off EDT. */
        public Optional<TenderReview> tender(long id) throws SQLException {
            return readSelection(connection -> new NormalizedTenders(connection, company.id())
                    .read(id).map(TenderReview::new));
        }

        /** Creates a numbered quotation atomically. Run off EDT. */
        public NormalizedTenders.Header createTender(NormalizedTenders.Draft draft) throws SQLException {
            return writeSelection(true, connection -> new NormalizedTenders(connection, company.id()).create(draft));
        }

        /** Updates only the reviewed quotation. Run off EDT. */
        public NormalizedTenders.Header updateTender(TenderReview expected, NormalizedTenders.Draft draft)
                throws SQLException {
            requireTenderReview(expected);
            return writeSelection(true, connection -> new NormalizedTenders(connection, company.id())
                    .update(expected.review, draft));
        }

        /** Copies the reviewed quotation and assigns a new number. Run off EDT. */
        public NormalizedTenders.Header copyTender(TenderReview expected) throws SQLException {
            requireTenderReview(expected);
            return writeSelection(true, connection -> new NormalizedTenders(connection, company.id()).copy(expected.review));
        }

        /** Removes only a reviewed, unconverted quotation. Run off EDT. */
        public void deleteTender(TenderReview expected) throws SQLException {
            requireTenderReview(expected);
            writeSelection(true, connection -> {
                new NormalizedTenders(connection, company.id()).delete(expected.review);
                return null;
            });
        }

        private void requireTenderReview(TenderReview expected) {
            Objects.requireNonNull(expected);
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
        }

        /** Binds one conversion confirmation to its exact source and active company/year. */
        public final class SaleConversionReview {
            private final TenderReview tender;
            private final CustomerOrderReview order;
            private final NormalizedSaleConversion.Preview preview;
            private boolean used;

            private SaleConversionReview(TenderReview tender, CustomerOrderReview order,
                    NormalizedSaleConversion.Preview preview) {
                this.tender = tender;
                this.order = order;
                this.preview = preview;
            }

            public NormalizedSaleConversion.Preview value() { return preview; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the target rows and reservation effects without storing an order. Run off EDT. */
        public SaleConversionReview previewTenderOrder(TenderReview source, LocalDate date) throws SQLException {
            requireTenderReview(source);
            return readSelection(connection -> {
                requireStockDocumentDate(connection, date);
                return new SaleConversionReview(source, null,
                        new NormalizedSaleConversion(connection, company.id()).previewOrder(source.review, date));
            });
        }

        /** Reads the draft totals and stock effects without storing an invoice. Run off EDT. */
        public SaleConversionReview previewOrderInvoice(CustomerOrderReview source, LocalDate date) throws SQLException {
            if (source.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return readSelection(connection -> {
                requireStockDocumentDate(connection, date);
                var accounting = yearAccounting(connection, this, company.id());
                var selectedYear = accounting.getYears().stream().filter(y -> y.getId() == year.id()).findFirst().orElseThrow();
                return new SaleConversionReview(null, source, new NormalizedSaleConversion(connection, company.id())
                        .previewInvoice(source.review, date, accounting.getAccounts(selectedYear),
                                accounting.getCurrentCompany().isRoundingOff()));
            });
        }

        /** Creates the unbooked target and sets the source link atomically. Run off EDT. */
        public NormalizedSaleConversion.Created confirmSaleConversion(SaleConversionReview expected) throws SQLException {
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                if (expected.used) throw new IllegalArgumentException("Förhandsgranskningen har redan använts.");
                expected.used = true;
                requireStockDocumentDate(connection, expected.preview.date());
                var service = new NormalizedSaleConversion(connection, company.id());
                if (expected.tender != null) return service.createOrder(expected.tender.review, expected.preview);
                var accounting = yearAccounting(connection, this, company.id());
                var selectedYear = accounting.getYears().stream().filter(y -> y.getId() == year.id()).findFirst().orElseThrow();
                return service.createInvoice(expected.order.review, expected.preview, accounting.getAccounts(selectedYear),
                        accounting.getCurrentCompany().isRoundingOff());
            });
        }

        /** Lists exact base descriptions for the active company. Run off EDT. */
        public List<ProductDescription> productDescriptions() throws SQLException {
            return readSelection(connection -> new NormalizedRegisterStore(connection).productDescriptions(company.id()));
        }

        /** Saves only the reviewed article description. Run off EDT. */
        public boolean updateProductDescription(ProductDescription expected, String value) throws SQLException {
            Objects.requireNonNull(expected, "Expected article description");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateProductDescription(company.id(), expected, value));
        }

        /** Lists editable values for the active company's articles. Run off EDT. */
        public List<ProductReview> productReviews() throws SQLException {
            return readSelection(connection -> new NormalizedRegisterStore(connection).productReviews(company.id()));
        }

        /** Creates an ordinary article in the active company. Run off EDT. */
        public boolean createArticle(String number, ProductSettings settings) throws SQLException {
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .createArticle(company.id(), number, settings));
        }

        /** Validates or inserts a prepared ordinary article within the selected company/year. */
        public void prepareArticle(se.swedsoft.bookkeeping.data.SSProduct article, boolean apply) throws SQLException {
            LeaseOperation<Void> operation = connection -> {
                var store = new NormalizedRegisterStore(connection);
                store.validateImportedArticle(company.id(), article);
                if (apply) store.addProduct(company.id(), article);
                return null;
            };
            if (apply) writeSelection(true, operation);
            else readSelection(operation);
        }

        /** Applies settings only if the reviewed article is still current. Run off EDT. */
        public boolean updateArticle(ProductReview expected, ProductSettings settings) throws SQLException {
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateArticle(company.id(), expected, settings));
        }

        /** Removes only a reviewed, unreferenced article. Run off EDT. */
        public boolean deleteArticle(ProductReview expected) throws SQLException {
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .deleteArticle(company.id(), expected));
        }

        /** Lists this company's supplier contacts in a rollback-only read. Run off the EDT. */
        public List<SupplierContact> supplierContacts() throws SQLException {
            return readSelection(connection -> new NormalizedRegisterStore(connection).supplierContacts(company.id()));
        }

        /** Reads the reviewed profile for the selected company. Run off the EDT. */
        public Optional<SupplierProfile> supplierProfile(long id) throws SQLException {
            return readSelection(connection -> new NormalizedRegisterStore(connection).supplierProfile(company.id(), id));
        }

        private <T> T readSelection(LeaseOperation<T> read) throws SQLException {
            synchronized (gate) {
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        T result = read.run(connection);
                        connection.rollback();
                        requireLease(this);
                        return result;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                }
            }
        }

        /** Opaque company/year-bound preview of one workbook. */
        public final class RegisterImportPreview {
            private final NormalizedRegisterSpreadsheet.Review review;
            private boolean used;

            private RegisterImportPreview(NormalizedRegisterSpreadsheet.Review review) { this.review = review; }

            public List<NormalizedRegisterSpreadsheet.Row> rows() { return review.rows(); }

            private Selection selection() { return Selection.this; }
        }

        /** Reads and reviews the first worksheet. No import is performed. Run off EDT. */
        public RegisterImportPreview previewRegisterImport(Register register, Path input) throws IOException, SQLException {
            return workbookRead(connection -> new RegisterImportPreview(
                    new NormalizedRegisterSpreadsheet(connection, company.id()).preview(register, input)));
        }

        public record ArticleImportPreview(RegisterImportPreview token, int duplicateCount) {}

        /** CLI skips numbers already registered; all new rows use the desktop workbook rules. */
        public ArticleImportPreview previewArticleImport(Path input) throws IOException, SQLException {
            return workbookRead(connection -> {
                var workbook = new NormalizedRegisterSpreadsheet(connection, company.id()).previewArticles(input, true);
                return new ArticleImportPreview(new RegisterImportPreview(workbook.review()), workbook.duplicateCount());
            });
        }

        /** Applies one confirmed preview atomically. Run off EDT. */
        public int applyRegisterImport(RegisterImportPreview preview) throws SQLException {
            Objects.requireNonNull(preview);
            if (preview.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> {
                if (preview.used) throw new IllegalArgumentException("Granska importen igen.");
                preview.used = true;
                return new NormalizedRegisterSpreadsheet(connection, company.id()).apply(preview.review);
            });
        }

        /** Exports this company's register to a new file. Run off EDT. */
        public Path exportRegister(Register register, Path output) throws IOException, SQLException {
            return workbookRead(connection -> new NormalizedRegisterSpreadsheet(connection, company.id())
                    .export(register, output));
        }

        private <T> T workbookRead(WorkbookRead<T> work) throws IOException, SQLException {
            try {
                return readSelection(connection -> {
                    try {
                        return work.run(connection);
                    } catch (IOException failure) {
                        throw new java.io.UncheckedIOException(failure);
                    }
                });
            } catch (java.io.UncheckedIOException failure) {
                throw failure.getCause();
            }
        }

        /** Immutable, lease-bound result of the reviewed workbook. */
        public final class SupplierImportPreview {
            private final List<SupplierImportEntry> entries;

            private SupplierImportPreview(List<SupplierImportEntry> entries) {
                this.entries = entries;
            }

            public List<SupplierImportEntry> entries() { return entries; }
            private Selection selection() { return Selection.this; }
        }

        /** Reads the workbook and checks availability without saving anything. Run off EDT. */
        public SupplierImportPreview previewSupplierImport(Path file) throws IOException, SQLException {
            synchronized (state) {
                requireLease(this);
            }
            var rows = new SupplierSpreadsheetService().readForNormalizedImport(file);
            return readSelection(connection -> new SupplierImportPreview(
                    new NormalizedRegisterStore(connection).previewSupplierImport(company.id(), rows)));
        }

        /** Imports only the reviewed rows, atomically. Run off EDT. */
        public int applySupplierImport(SupplierImportPreview expected) throws SQLException {
            Objects.requireNonNull(expected, "Expected supplier import");
            if (expected.selection() != this) throw new IllegalArgumentException("Aktivt företagsval har ändrats.");
            return writeSelection(true, connection -> new NormalizedRegisterStore(connection)
                    .applySupplierImport(company.id(), expected.entries()));
        }

        /** Creates a supplier only in this lease's company. Empty means the number is already in use. Run off EDT. */
        public Optional<SupplierContact> createSupplier(SupplierDraft draft) throws SQLException {
            Objects.requireNonNull(draft, "Supplier draft");
            synchronized (gate) {
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        var created = new NormalizedRegisterStore(connection).createSupplier(company.id(), draft);
                        if (created.isEmpty()) {
                            connection.rollback();
                            return created;
                        }
                        connection.commit();
                        committed = true;
                        return created;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) throw new SQLException("Supplier created but connection close failed; do not retry", failure);
                    throw failure;
                }
            }
        }

        /** Saves contact fields only if the reviewed snapshot is current. Run off the EDT. */
        public boolean updateSupplierContact(SupplierContact expected, String phone, String phone2, String email)
                throws SQLException {
            Objects.requireNonNull(expected, "Expected supplier contact");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateSupplierContact(company.id(), expected, phone, phone2, email));
        }

        /** Saves name, contact person and address only if the reviewed profile is current. Run off EDT. */
        public boolean updateSupplierProfile(SupplierProfile expected, SupplierProfileDetails details) throws SQLException {
            Objects.requireNonNull(expected, "Expected supplier profile");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateSupplierProfile(company.id(), expected, details));
        }

        /** Read the supplier and available defaults in the same rollback-only transaction. */
        public record SupplierSettingsReview(SupplierReview supplier, SupplierSettingsChoices choices) {}

        /** Loads details for reviewing payment settings or removal. Run off EDT. */
        public Optional<SupplierSettingsReview> supplierSettingsReview(long id) throws SQLException {
            return readSelection(connection -> {
                var store = new NormalizedRegisterStore(connection);
                var supplier = store.supplierReview(company.id(), id);
                if (supplier.isEmpty()) return Optional.empty();
                return Optional.of(new SupplierSettingsReview(supplier.orElseThrow(), store.supplierSettingsChoices()));
            });
        }

        /** Saves the explicitly reviewed payment fields and defaults. Run off EDT. */
        public boolean updateSupplierSettings(SupplierReview expected, SupplierSettings settings) throws SQLException {
            Objects.requireNonNull(expected, "Expected supplier review");
            Objects.requireNonNull(settings, "Supplier settings");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .updateSupplierSettings(company.id(), expected, settings));
        }

        /** Rechecks the reviewed snapshot and references before deleting. Run off EDT. */
        public boolean deleteReviewedSupplier(SupplierReview expected) throws SQLException {
            Objects.requireNonNull(expected, "Expected supplier review");
            return compareAndSaveRegister(connection -> new NormalizedRegisterStore(connection)
                    .deleteReviewedSupplier(company.id(), expected));
        }

        private boolean compareAndSaveRegister(LeaseOperation<Boolean> update) throws SQLException {
            synchronized (gate) {
                boolean committed = false;
                try (var connection = openLease(this)) {
                    connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                    connection.setAutoCommit(false);
                    try {
                        if (!update.run(connection)) {
                            connection.rollback();
                            return false;
                        }
                        connection.commit();
                        committed = true;
                        return true;
                    } catch (SQLException | RuntimeException | Error failure) {
                        rollback(connection, failure);
                        throw failure;
                    }
                } catch (SQLException failure) {
                    if (committed) {
                        throw new SQLException(
                                "Register changes saved but connection close failed; do not retry", failure);
                    }
                    throw failure;
                }
            }
        }

        public boolean isActive() {
            return !closed && current == this && customers.isActive() && suppliers.isActive();
        }

        public boolean isBlocked() {
            return NormalizedApplicationOwner.this.isBlocked();
        }

        private void retire() {
            customers.close();
            suppliers.close();
            vouchers.close();
            voucherRegister.close();
            reports.close();
            openingBalances.close();
        }
    }

    @FunctionalInterface
    private interface PeriodicRead<T> {
        T run(NormalizedPeriodicInvoiceStore store) throws SQLException;
    }

    /** Single-use confirmation bound to the exact company/year lease that issued it. */
    public static final class PeriodicGenerationPreview {
        private final Selection selection;
        private final LocalDate issueDate;
        private final NormalizedPeriodicInvoiceStore.PendingSnapshot snapshot;
        private boolean used;

        private PeriodicGenerationPreview(Selection selection, LocalDate issueDate,
                                          NormalizedPeriodicInvoiceStore.PendingSnapshot snapshot) {
            this.selection = selection;
            this.issueDate = issueDate;
            this.snapshot = snapshot;
        }

        public LocalDate issueDate() { return issueDate; }
        public NormalizedPeriodicInvoiceStore.PendingSnapshot snapshot() { return snapshot; }
    }

    /** Single-use confirmation bound to the exact selection that issued it. */
    public static final class PaymentRegistrationPreview {
        private final Selection selection;
        private final NormalizedPaymentRegistrationService.Plan plan;
        private boolean used;

        private PaymentRegistrationPreview(Selection selection, NormalizedPaymentRegistrationService.Plan plan) {
            this.selection = selection;
            this.plan = plan;
        }

        public NormalizedPaymentRegistrationService.Preview payment() { return plan.preview(); }
    }

    public static final class PaymentJournalPreview {
        private final Selection selection;
        private final NormalizedPaymentJournalService.Plan plan;
        private boolean used;

        private PaymentJournalPreview(Selection selection, NormalizedPaymentJournalService.Plan plan) {
            this.selection = selection;
            this.plan = plan;
        }

        public NormalizedPaymentJournalService.Preview journal() { return plan.preview(); }
        public List<se.swedsoft.bookkeeping.data.SSInpayment> inpaymentPrintSnapshots() {
            return plan.inpaymentPrintSnapshots();
        }
        public List<se.swedsoft.bookkeeping.data.SSOutpayment> outpaymentPrintSnapshots() {
            return plan.outpaymentPrintSnapshots();
        }
    }

    @FunctionalInterface
    private interface WorkbookRead<T> {
        T run(Connection connection) throws IOException, SQLException;
    }

    @FunctionalInterface
    private interface LeaseOperation<T> {
        T run(Connection connection) throws SQLException;
    }

    /** Immutable explicit template choice; duplicate names are distinguished by identity. */
    public record AccountPlan(int id, String name) {}

    /**
     * Opaque owner-bound confirmation token with an explicit target and, for additional years, a
     * document lease.
     */
    public final class YearPreview {
        private final NormalizedApplicationOwner owner = NormalizedApplicationOwner.this;
        private final Selection selection;
        private final Company company;
        private final LocalDate from;
        private final LocalDate to;
        private final AccountPlan plan;
        private final List<List<Object>> snapshot;
        private boolean consumed;

        private YearPreview(
                Selection selection,
                Company company,
                LocalDate from,
                LocalDate to,
                AccountPlan plan,
                List<List<Object>> snapshot) {
            this.selection = selection;
            this.company = company;
            this.from = from;
            this.to = to;
            this.plan = plan;
            this.snapshot = snapshot;
        }

        public Company company() {
            return company;
        }

        public LocalDate from() {
            return from;
        }

        public LocalDate to() {
            return to;
        }

        public AccountPlan plan() {
            return plan;
        }
    }

    /** Reads templates only for the current, explicit application lease. */
    public List<AccountPlan> accountPlans(Selection selection) throws SQLException {
        return accountPlans(selection, selection.company.id());
    }

    /**
     * Lists templates for explicit first-year creation; refuses a company that already has years.
     */
    public List<AccountPlan> firstYearAccountPlans(int companyId) throws SQLException {
        return accountPlans(null, companyId);
    }

    private List<AccountPlan> accountPlans(Selection selection, int companyId) throws SQLException {
        synchronized (gate) {
            requireYearCommand(selection);
            try (var connection = openValidated()) {
                connection.setAutoCommit(false);
                try {
                    if (selection == null) yearAccounting(connection, null, companyId);
                    var result =
                            new NormalizedAccountPlanCatalogStore(connection)
                                    .getAccountPlans().stream()
                                            .map(
                                                    plan ->
                                                            new AccountPlan(
                                                                    plan.getId(), plan.getName()))
                                            .toList();
                    connection.rollback();
                    requireYearCommand(selection);
                    return result;
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /** Validates explicit dates/template and captures the exact SQL inputs without writing. */
    public YearPreview previewYear(Selection selection, LocalDate from, LocalDate to, int planId)
            throws SQLException {
        return previewYear(selection, selection.company.id(), from, to, planId);
    }

    /**
     * Previews a first empty year for an explicit existing company, without changing document
     * context.
     */
    public YearPreview previewFirstYear(int companyId, LocalDate from, LocalDate to, int planId)
            throws SQLException {
        return previewYear(null, companyId, from, to, planId);
    }

    private YearPreview previewYear(
            Selection selection, int companyId, LocalDate from, LocalDate to, int planId)
            throws SQLException {
        synchronized (gate) {
            requireYearCommand(selection);
            try (var connection = openValidated()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var accounting = yearAccounting(connection, selection, companyId);
                    var plan =
                            new NormalizedAccountPlanCatalogStore(connection)
                                    .getAccountPlans().stream()
                                            .filter(value -> value.getId() == planId)
                                            .findFirst()
                                            .orElseThrow(
                                                    () ->
                                                            new SQLException(
                                                                    "Account plan no longer"
                                                                            + " exists"));
                    AccountingYearService.prepare(from, to, plan, accounting.getYears());
                    var result =
                            new YearPreview(
                                    selection,
                                    selection == null
                                            ? new Company(
                                                    companyId,
                                                    accounting.getCurrentCompany().getName(),
                                                    List.of())
                                            : selection.company(),
                                    from,
                                    to,
                                    new AccountPlan(plan.getId(), plan.getName()),
                                    yearInputs(connection, companyId, planId));
                    connection.rollback();
                    requireYearCommand(selection);
                    return result;
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /**
     * Confirms a single-use preview in one transaction, rechecking scope, dates and exact SQL
     * inputs. Creates an empty independent year, without carry-forward or changing the current
     * lease.
     */
    public Year createYear(YearPreview preview) throws SQLException {
        Objects.requireNonNull(preview, "preview");
        synchronized (gate) {
            if (preview.owner != this) {
                throw new SQLException("Year preview belongs to another owner");
            }
            requireYearCommand(preview.selection);
            if (preview.consumed) throw new SQLException("Year preview was already consumed");
            preview.consumed = true;
            var connection = openValidated();
            boolean committing = false;
            boolean committed = false;
            Throwable failure = null;
            try {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                if (!preview.snapshot.equals(
                        yearInputs(connection, preview.company.id(), preview.plan.id()))) {
                    throw new SQLException("Year creation inputs changed; preview again");
                }
                var accounting =
                        yearAccounting(connection, preview.selection, preview.company.id());
                var plan =
                        new NormalizedAccountPlanCatalogStore(connection)
                                .getAccountPlans().stream()
                                        .filter(value -> value.getId() == preview.plan.id())
                                        .findFirst()
                                        .orElseThrow(
                                                () ->
                                                        new SQLException(
                                                                "Account plan no longer exists"));
                var year =
                        AccountingYearService.prepare(
                                preview.from, preview.to, plan, accounting.getYears());
                year.setId(accounting.nextAccountingYearId());
                year.setVouchers(new ArrayList<>());
                accounting.addAccountingYear(year);
                // Closing retires future work; this accepted transaction retains its original
                // company.
                committing = true;
                connection.commit();
                committed = true;
                return new Year(year.getId(), year.getLocalFrom(), year.getLocalTo());
            } catch (SQLException | RuntimeException | Error error) {
                failure = error;
                if (committing && !committed) blocked = true;
                rollback(connection, error);
                throw error;
            } finally {
                try {
                    connection.close();
                } catch (SQLException close) {
                    if (failure != null) failure.addSuppressed(close);
                    else if (committed) {
                        org.slf4j.LoggerFactory.getLogger(NormalizedApplicationOwner.class)
                                .warn(
                                        "Year creation committed but connection close failed; do"
                                                + " not retry",
                                        close);
                    } else throw close;
                }
            }
        }
    }

    private void requireYearCommand(Selection selection) throws SQLException {
        if (selection == null) requireAvailable();
        else requireLease(selection);
    }

    private NormalizedAccountingStore yearAccounting(
            Connection connection, Selection selection, int companyId) throws SQLException {
        var accounting = new NormalizedAccountingStore(connection, clock);
        var company =
                accounting.getCompanies().stream()
                        .filter(value -> value.getId() == companyId)
                        .findFirst()
                        .orElseThrow(() -> new SQLException("Selected company no longer exists"));
        accounting.setCurrentCompany(company);
        if (selection == null) {
            if (!accounting.getYears().isEmpty()) {
                throw new SQLException(
                        "Company already has accounting years; select a year explicitly");
            }
            return accounting;
        }
        if (!Objects.equals(company.getName(), selection.company.name())) {
            throw new SQLException("Selected company changed; select it again");
        }
        if (accounting.getYears().stream()
                .noneMatch(
                        value ->
                                value.getId() == selection.year.id()
                                        && Objects.equals(
                                                value.getLocalFrom(), selection.year.from())
                                        && Objects.equals(
                                                value.getLocalTo(), selection.year.to()))) {
            throw new SQLException("Selected accounting year no longer exists");
        }
        return accounting;
    }

    private static List<List<Object>> yearInputs(Connection connection, int companyId, int planId)
            throws SQLException {
        List<List<Object>> result = new ArrayList<>();
        String[] queries = {
            "SELECT * FROM company WHERE legacy_id = ?",
            "SELECT * FROM accounting_year WHERE company_id = "
                    + "(SELECT id FROM company WHERE legacy_id = ?) ORDER BY legacy_id",
            "SELECT * FROM account_plan_catalog WHERE legacy_id = ?",
            "SELECT * FROM account_plan_catalog_account WHERE plan_legacy_id = ? ORDER BY"
                    + " row_number"
        };
        for (int index = 0; index < queries.length; index++) {
            try (var statement = connection.prepareStatement(queries[index])) {
                statement.setInt(1, index < 2 ? companyId : planId);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        List<Object> row = new ArrayList<>();
                        row.add(index);
                        for (int column = 1;
                                column <= rows.getMetaData().getColumnCount();
                                column++) {
                            row.add(rows.getObject(column));
                        }
                        result.add(row);
                    }
                }
            }
        }
        return result;
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException rollback) {
            failure.addSuppressed(rollback);
        }
    }

    /** Explicit empty-company input; optional legal identifiers are normalized to null. */
    public record CompanyDraft(
            String name,
            String corporateId,
            String vatNumber,
            String currencyCode,
            int vatPeriod,
            boolean roundingOff) {}

    /** Stored currency identity and presentation; unused exchange rates are not imported. */
    public record Currency(String code, String description) {}

    /** Owner-bound, single-use confirmation for an empty company, not a document selection. */
    public final class CompanyPreview {
        private final NormalizedApplicationOwner owner = NormalizedApplicationOwner.this;
        private final CompanyDraft draft;
        private final Currency currency;
        private final List<Company> companies;
        private boolean consumed;

        private CompanyPreview(CompanyDraft draft, Currency currency, List<Company> companies) {
            this.draft = draft;
            this.currency = currency;
            this.companies = companies;
        }

        public CompanyDraft draft() {
            return draft;
        }

        public Currency currency() {
            return currency;
        }
    }

    /** Lists only stored currencies, without seeding defaults or consulting legacy storage. */
    public List<Currency> companyCurrencies() throws SQLException {
        requireAvailable();
        synchronized (gate) {
            requireAvailable();
            try (var connection = openValidated()) {
                connection.setAutoCommit(false);
                try {
                    var result = companyCurrencies(connection);
                    connection.rollback();
                    requireAvailable();
                    return result;
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /** Validates an explicit empty-company draft and captures current identity/currency inputs. */
    public CompanyPreview previewCompany(CompanyDraft input) throws SQLException {
        requireAvailable();
        var draft = validateCompanyDraft(input);
        synchronized (gate) {
            requireAvailable();
            try (var connection = openValidated()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var identities = companyIdentities(connection);
                    requireUniqueCompany(draft, identities);
                    var currency =
                            companyCurrencies(connection).stream()
                                    .filter(value -> value.code().equals(draft.currencyCode()))
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new SQLException(
                                                            "Selected currency no longer exists"));
                    connection.rollback();
                    requireAvailable();
                    return new CompanyPreview(draft, currency, identities);
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /** Creates a company from an explicit CLI draft, including its initial lookup values. */
    public void createPreparedCompany(se.swedsoft.bookkeeping.data.SSNewCompany company) throws SQLException {
        if (company == null || company.getName() == null || company.getName().isBlank()) {
            throw new IllegalArgumentException("Company name is required");
        }
        synchronized (gate) {
            requireAvailable();
            Integer previousId = company.getId();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var identities = companyIdentities(connection);
                    if (identities.stream().anyMatch(existing -> Objects.equals(existing.name(), company.getName()))) {
                        throw new IllegalArgumentException("Company name already exists");
                    }
                    company.setId(Math.addExact(identities.stream().mapToInt(Company::id).max().orElse(-1), 1));
                    new NormalizedAccountingWriter(clock).addCompany(connection, company);
                    connection.commit();
                    committed = true;
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Company created but connection close failed; do not retry", failure);
                throw failure;
            } finally {
                if (!committed) company.setId(previousId);
            }
        }
    }

    /**
     * Creates only an empty company after exact revalidation, preserving all active document
     * leases.
     */
    public Company createCompany(CompanyPreview preview) throws SQLException {
        Objects.requireNonNull(preview, "preview");
        synchronized (gate) {
            requireAvailable();
            if (preview.owner != this) {
                throw new SQLException("Company preview belongs to another owner");
            }
            if (preview.consumed) throw new SQLException("Company preview was already consumed");
            preview.consumed = true;
            var connection = openValidated();
            boolean committing = false;
            boolean committed = false;
            Throwable failure = null;
            try {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                var identities = companyIdentities(connection);
                var currency =
                        companyCurrencies(connection).stream()
                                .filter(value -> value.code().equals(preview.draft.currencyCode()))
                                .findFirst()
                                .orElseThrow(
                                        () ->
                                                new SQLException(
                                                        "Selected currency no longer exists"));
                if (!preview.companies.equals(identities) || !preview.currency.equals(currency)) {
                    throw new SQLException("Company creation inputs changed; preview again");
                }
                var draft = validateCompanyDraft(preview.draft);
                requireUniqueCompany(draft, identities);
                int id =
                        Math.addExact(
                                identities.stream().mapToInt(Company::id).max().orElse(-1), 1);
                // Do not hydrate a legacy model: its tax getters silently supply 25/12/6 defaults.
                try (var insert =
                        connection.prepareStatement(
                                "INSERT INTO company"
                                    + " (legacy_id,name,corporate_id,vat_number,currency_code,vat_period,rounding_off)"
                                    + " VALUES (?,?,?,?,?,?,?)")) {
                    insert.setInt(1, id);
                    insert.setString(2, draft.name());
                    insert.setString(3, draft.corporateId());
                    insert.setString(4, draft.vatNumber());
                    insert.setString(5, currency.code());
                    insert.setInt(6, draft.vatPeriod());
                    insert.setBoolean(7, draft.roundingOff());
                    insert.executeUpdate();
                }
                committing = true;
                connection.commit();
                committed = true;
                return new Company(id, draft.name(), List.of());
            } catch (SQLException | RuntimeException | Error error) {
                failure = error;
                if (committing && !committed) blocked = true;
                rollback(connection, error);
                throw error;
            } finally {
                try {
                    connection.close();
                } catch (SQLException close) {
                    if (failure != null) failure.addSuppressed(close);
                    else if (committed) {
                        org.slf4j.LoggerFactory.getLogger(NormalizedApplicationOwner.class)
                                .warn(
                                        "Company creation committed but connection close failed; do"
                                                + " not retry",
                                        close);
                    } else throw close;
                }
            }
        }
    }

    /** Owner-bound, single-use deletion review for one company without any child rows. */
    public final class EmptyCompanyDeletionReview {
        private final NormalizedApplicationOwner owner = NormalizedApplicationOwner.this;
        private final org.fribok.bookkeeping.dataformat.NormalizedEmptyCompanyDeletion.Plan plan;
        private boolean used;
        private EmptyCompanyDeletionReview(org.fribok.bookkeeping.dataformat.NormalizedEmptyCompanyDeletion.Plan plan) {
            this.plan = plan;
        }
        public int companyId() { return plan.company(); }
        public String name() { return plan.name(); }
        public String corporateId() { return plan.corporateId(); }
        public String vatNumber() { return plan.vatNumber(); }
    }

    /** Reviews an explicit company choice; never changes the active company/year selection. */
    public EmptyCompanyDeletionReview previewEmptyCompanyDeletion(Company choice) throws SQLException {
        Objects.requireNonNull(choice, "explicit company choice");
        synchronized (gate) {
            requireAvailable();
            requireNotCurrentCompany(choice.id());
            if (!choice.years().isEmpty()) throw new IllegalArgumentException("Företaget har räkenskapsår.");
            try (var connection = openValidated()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var plan = new org.fribok.bookkeeping.dataformat.NormalizedEmptyCompanyDeletion(connection)
                            .preview(choice.id());
                    if (!Objects.equals(choice.name(), plan.name())) throw new IllegalArgumentException("Företaget har ändrats. Läs in listan igen.");
                    connection.rollback();
                    requireAvailable();
                    return new EmptyCompanyDeletionReview(plan);
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /** Deletes only a still-empty reviewed company. Uncertain commit blocks the owner. */
    public void deleteEmptyCompany(EmptyCompanyDeletionReview review) throws SQLException {
        synchronized (gate) {
            requireAvailable();
            if (review == null || review.owner != this || review.used)
                throw new IllegalArgumentException("Granskningen tillhör inte denna ägare eller har redan använts.");
            requireNotCurrentCompany(review.companyId());
            review.used = true;
            var connection = openValidated();
            boolean committing = false, committed = false;
            Throwable failure = null;
            try {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                new org.fribok.bookkeeping.dataformat.NormalizedEmptyCompanyDeletion(connection).confirm(review.plan);
                committing = true;
                connection.commit();
                committed = true;
            } catch (SQLException | RuntimeException | Error error) {
                failure = error;
                if (committing && !committed) blocked = true;
                rollback(connection, error);
                throw error;
            } finally {
                try { connection.close(); }
                catch (SQLException close) {
                    if (failure != null) failure.addSuppressed(close);
                    else if (committed) org.slf4j.LoggerFactory.getLogger(NormalizedApplicationOwner.class)
                            .warn("Company deletion committed but connection close failed; do not retry", close);
                    else throw close;
                }
            }
        }
    }

    private void requireNotCurrentCompany(int companyId) throws SQLException {
        synchronized (state) {
            if (current != null && current.company().id() == companyId)
                throw new SQLException("Det aktiva företaget kan inte tas bort.");
        }
    }

    private static CompanyDraft validateCompanyDraft(CompanyDraft input) {
        Objects.requireNonNull(input, "company draft");
        String name = companyText(input.name(), 255);
        String corporate = companyText(input.corporateId(), 64);
        String vat = companyText(input.vatNumber(), 64);
        if (name == null) throw new IllegalArgumentException("Company name is required");
        if (input.currencyCode() == null
                || input.currencyCode().isBlank()
                || input.currencyCode().length() > 16) {
            throw new IllegalArgumentException("Explicit stored company currency is required");
        }
        if (input.vatPeriod() != 1 && input.vatPeriod() != 3 && input.vatPeriod() != 12) {
            throw new IllegalArgumentException("Explicit VAT period must be 1, 3 or 12 months");
        }
        return new CompanyDraft(
                name, corporate, vat, input.currencyCode(), input.vatPeriod(), input.roundingOff());
    }

    private static String companyText(String input, int limit) {
        String value = input == null || input.isBlank() ? null : input.trim();
        if (value != null && value.length() > limit) {
            throw new IllegalArgumentException("Company field is too long");
        }
        return value;
    }

    private static void requireUniqueCompany(CompanyDraft draft, List<Company> identities) {
        if (identities.stream().anyMatch(value -> Objects.equals(value.name(), draft.name()))) {
            throw new IllegalArgumentException("Company name already exists");
        }
    }

    private static List<Company> companyIdentities(Connection connection) throws SQLException {
        List<Company> result = new ArrayList<>();
        try (var query = connection.createStatement();
                var rows =
                        query.executeQuery(
                                "SELECT legacy_id,name FROM company ORDER BY legacy_id")) {
            while (rows.next()) {
                result.add(new Company(rows.getInt(1), rows.getString(2), List.of()));
            }
        }
        return List.copyOf(result);
    }

    private static List<Currency> companyCurrencies(Connection connection) throws SQLException {
        List<Currency> result = new ArrayList<>();
        try (var query = connection.createStatement();
                var rows =
                        query.executeQuery("SELECT code,description FROM currency ORDER BY code")) {
            while (rows.next()) result.add(new Currency(rows.getString(1), rows.getString(2)));
        }
        return List.copyOf(result);
    }

    public record SaleValuesSnapshot(se.swedsoft.bookkeeping.data.SSNewCompany company,
            se.swedsoft.bookkeeping.data.SSNewAccountingYear year,
            org.fribok.bookkeeping.service.SaleValuesData values) {}

    public record CustomerRevenueSnapshot(se.swedsoft.bookkeeping.data.SSNewCompany company,
            se.swedsoft.bookkeeping.data.SSNewAccountingYear year,
            List<se.swedsoft.bookkeeping.data.SSCustomer> customers,
            List<se.swedsoft.bookkeeping.data.SSInvoice> invoices, List<SSCreditInvoice> credits) {}

    public record SupplierRevenueSnapshot(se.swedsoft.bookkeeping.data.SSNewCompany company,
            se.swedsoft.bookkeeping.data.SSNewAccountingYear year,
            List<se.swedsoft.bookkeeping.data.SSSupplier> suppliers,
            List<se.swedsoft.bookkeeping.data.SSSupplierInvoice> invoices,
            List<SSSupplierCreditInvoice> credits) {}

    private final Connections connections;
    private final Clock clock;
    private final Object gate = new Object();
    private final Object state = new Object();
    private volatile Selection current;
    private volatile boolean closed;
    private volatile boolean blocked;

    /** Constructs without opening a database or changing normal application startup. */
    public NormalizedApplicationOwner(Connections connections, Clock clock) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Snapshots committed storage from a fresh session without replacing an archive. */
    public Path backup(Path archive) throws IOException, SQLException {
        synchronized (gate) {
            requireAvailable();
            try (var connection = openValidated()) {
                return new LiveDatabaseBackupService(connection).create(archive, false).path();
            }
        }
    }

    /** Restores separately; the current catalog and its leases are not replaced. */
    public Path restoreCopy(Path archive, Path target) throws IOException, SQLException {
        synchronized (gate) {
            requireAvailable();
            return new BackupService(target).restoreNormalizedCopy(archive, target).targetDataDirectory();
        }
    }

    /** Returns immutable company/year choices from one read-only normalized transaction. */
    public List<Company> companies() throws SQLException {
        requireAvailable();
        synchronized (gate) {
            requireAvailable();
            try (var connection = openValidated()) {
                connection.setAutoCommit(false);
                try {
                    var accounting = new NormalizedAccountingStore(connection, clock);
                    List<Company> result = new ArrayList<>();
                    for (var company : accounting.getCompanies()) {
                        accounting.setCurrentCompany(company);
                        var years =
                                accounting.getYears().stream()
                                        .map(
                                                year ->
                                                        new Year(
                                                                year.getId(),
                                                                year.getLocalFrom(),
                                                                year.getLocalTo()))
                                        .toList();
                        result.add(new Company(company.getId(), company.getName(), years));
                    }
                    connection.rollback();
                    requireAvailable();
                    return List.copyOf(result);
                } catch (SQLException | RuntimeException | Error failure) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollback) {
                        failure.addSuppressed(rollback);
                    }
                    throw failure;
                }
            }
        }
    }

    /** Distinguishes a missing company from a missing or foreign accounting year. */
    public static final class SelectionNotFoundException extends SQLException {
        private final boolean companyMissing;

        private SelectionNotFoundException(boolean companyMissing, String message) {
            super(message);
            this.companyMissing = companyMissing;
        }

        public boolean companyMissing() { return companyMissing; }
    }

    /**
     * Validates both identities before replacing the current lease. Failed selection keeps the old
     * lease usable. Previously accepted writes finish on their original identities; replacement
     * waits for their transaction gate. No saved database/UI selection is modified.
     */
    public Selection select(int companyId, int yearId) throws SQLException {
        requireAvailable();
        synchronized (gate) {
            var company =
                    companies().stream()
                            .filter(value -> value.id() == companyId)
                            .findFirst()
                            .orElseThrow(
                                    () -> new SelectionNotFoundException(true, "Selected company no longer exists"));
            var year =
                    company.years().stream()
                            .filter(value -> value.id() == yearId)
                            .findFirst()
                            .orElseThrow(
                                    () ->
                                            new SelectionNotFoundException(false,
                                                    "Selected year does not belong to company"));
            synchronized (state) {
                requireAvailable();
                var replacement = new Selection(company, year);
                var previous = current;
                current = replacement;
                if (previous != null) previous.retire();
                return replacement;
            }
        }
    }

    /**
     * An uncertain commit blocks all families and selection changes until external reconciliation.
     */
    public boolean isBlocked() {
        return blocked;
    }

    private void requireAvailable() throws SQLException {
        if (closed) {
            throw new SQLException("Normalized application owner is closed");
        }
        if (blocked) {
            throw new SQLException(
                    "Commit outcome is unknown; reconcile externally before opening a new owner");
        }
    }

    private void requireLease(Selection selection) throws SQLException {
        requireAvailable();
        if (current != selection || !selection.isActive()) {
            throw new SQLException("Application selection was replaced or closed");
        }
    }

    public record ProductRevenueSnapshot(se.swedsoft.bookkeeping.data.SSNewCompany company,
            se.swedsoft.bookkeeping.data.SSNewAccountingYear year,
            List<se.swedsoft.bookkeeping.data.SSProduct> products,
            List<se.swedsoft.bookkeeping.data.SSInvoice> invoices, List<SSCreditInvoice> credits,
            List<se.swedsoft.bookkeeping.data.SSSupplierInvoice> purchases) {}

    /** Detached article register and optional stock captured in one company-scoped transaction. */
    public record ProductExport(se.swedsoft.bookkeeping.data.SSNewCompany company,
            List<se.swedsoft.bookkeeping.data.SSProduct> products, se.swedsoft.bookkeeping.data.SSStock stock) {}

    public ProductExport productExport(int companyId, boolean includeStock) throws SQLException {
        synchronized (gate) {
            requireAvailable();
            try (var connection = openValidated()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var company = new NormalizedAccountingStore(connection, clock).getCompanies().stream()
                            .filter(candidate -> candidate.getId() == companyId).findFirst()
                            .orElseThrow(() -> new SelectionNotFoundException(true, "Selected company no longer exists"));
                    var products = new NormalizedRegisterStore(connection).getProducts(companyId).stream()
                            .sorted(java.util.Comparator.comparing(se.swedsoft.bookkeeping.data.SSProduct::getNumber,
                                    java.util.Comparator.nullsLast(String::compareTo))).toList();
                    var stock = includeStock ? new NormalizedStockStore(connection).read(companyId, products) : null;
                    connection.rollback();
                    return new ProductExport(company, products, stock);
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            }
        }
    }

    /** Validates or creates a supplier without requiring a fiscal year. */
    public int prepareSupplier(int company, se.swedsoft.bookkeeping.data.SSSupplier supplier, boolean apply)
            throws SQLException {
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    int number = new NormalizedRegisterStore(connection).prepareSupplier(company, supplier, apply);
                    if (apply) {
                        connection.commit();
                        committed = true;
                    } else {
                        connection.rollback();
                    }
                    return number;
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Supplier created but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    public record SupplierWorkbookResult(int count, int duplicates, List<SupplierImportEntry> entries) {
        public SupplierWorkbookResult { entries = List.copyOf(entries); }
    }

    /** Company-only CLI import; existing register numbers are skipped, as in the legacy CLI. */
    public SupplierWorkbookResult importSupplierWorkbook(int companyId, Path file, boolean apply)
            throws IOException, SQLException {
        var rows = new SupplierSpreadsheetService().readForNormalizedImport(file);
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var store = new NormalizedRegisterStore(connection);
                    var existing = store.supplierContacts(companyId).stream().map(c -> c.number())
                            .collect(java.util.stream.Collectors.toSet());
                    var additions = rows.stream().filter(row -> !existing.contains(row.draft().number())).toList();
                    var entries = store.previewSupplierImport(companyId, additions);
                    if (apply && !entries.isEmpty() && entries.stream().noneMatch(entry -> entry.error() != null)) {
                        store.applySupplierImport(companyId, entries);
                        connection.commit();
                        committed = true;
                    } else {
                        connection.rollback();
                    }
                    return new SupplierWorkbookResult(rows.size(), rows.size() - additions.size(), entries);
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Supplier import committed but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    /** Validates or creates one customer without requiring a fiscal year. */
    public void prepareCustomer(int companyId, Details details, boolean apply) throws SQLException {
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var store = new NormalizedCustomerProfileStore(connection, companyId);
                    if (apply) {
                        store.create(details);
                        connection.commit();
                        committed = true;
                    } else {
                        store.validateNew(details);
                        connection.rollback();
                    }
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Customer created but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    public record CustomerWorkbookResult(int count, int duplicates, List<NormalizedRegisterSpreadsheet.Row> entries) {
        public CustomerWorkbookResult { entries = List.copyOf(entries); }
    }

    /** Company-only CLI import with the desktop customer workbook rules. */
    public CustomerWorkbookResult importCustomerWorkbook(int companyId, Path file, boolean apply)
            throws IOException, SQLException {
        var rows = new org.fribok.bookkeeping.service.spreadsheet.CustomerSpreadsheetService().readForNormalizedImport(file);
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var existing = new NormalizedRegisterStore(connection).getCustomers(companyId).stream()
                            .map(se.swedsoft.bookkeeping.data.SSCustomer::getNumber).collect(java.util.stream.Collectors.toSet());
                    var additions = rows.stream().filter(row -> row.error() != null || !existing.contains(row.number())).toList();
                    var store = new NormalizedRegisterSpreadsheet(connection, companyId);
                    var review = store.previewCustomers(additions);
                    if (apply && !additions.isEmpty() && review.rows().stream().noneMatch(row -> row.error() != null)) {
                        store.apply(review);
                        connection.commit();
                        committed = true;
                    } else {
                        connection.rollback();
                    }
                    return new CustomerWorkbookResult(rows.size(), rows.size() - additions.size(), review.rows());
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Customer import committed but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    public static final class DuplicateAccountPlanException extends SQLException {
        private DuplicateAccountPlanException(String name) {
            super("An account plan named '" + name + "' already exists");
        }
    }

    /** Appends a detached global template without selecting or editing an accounting year. */
    public int importAccountPlan(se.swedsoft.bookkeeping.data.SSAccountPlan plan) throws SQLException {
        var copy = new se.swedsoft.bookkeeping.data.SSAccountPlan(plan);
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var catalog = new NormalizedAccountPlanCatalogStore(connection);
                    if (catalog.getAccountPlans().stream().anyMatch(existing -> Objects.equals(existing.getName(), copy.getName()))) {
                        throw new DuplicateAccountPlanException(copy.getName());
                    }
                    catalog.addAccountPlan(copy);
                    connection.commit();
                    committed = true;
                    return copy.getId();
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Account plan imported but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    public record TemplateWorkbookResult(int count, int additions) {}

    /** Shares the desktop definition writer without requiring an accounting year. */
    public TemplateWorkbookResult importVoucherTemplates(int companyId, List<Template> templates, boolean apply)
            throws SQLException {
        synchronized (gate) {
            requireAvailable();
            boolean committed = false;
            try (var connection = guardCommit(openValidated())) {
                connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
                connection.setAutoCommit(false);
                try {
                    var store = new NormalizedAccountingDefinitions(connection, companyId);
                    var existing = store.templates().stream().map(Template::name)
                            .collect(java.util.stream.Collectors.toSet());
                    var additions = templates.stream().filter(template -> !existing.contains(template.name())).toList();
                    var names = new java.util.HashSet<String>();
                    for (var template : additions) {
                        NormalizedAccountingDefinitions.validateTemplate(template);
                        if (!names.add(template.name())) {
                            throw new IllegalArgumentException("Duplicate voucher template in workbook: " + template.name());
                        }
                    }
                    if (apply && !additions.isEmpty()) {
                        for (var template : additions) store.saveTemplate(null, template);
                        connection.commit();
                        committed = true;
                    } else {
                        connection.rollback();
                    }
                    return new TemplateWorkbookResult(templates.size(), additions.size());
                } catch (SQLException | RuntimeException | Error failure) {
                    rollback(connection, failure);
                    throw failure;
                }
            } catch (SQLException failure) {
                if (committed) throw new SQLException("Voucher templates committed but connection close failed; do not retry", failure);
                throw failure;
            }
        }
    }

    private Connection openLease(Selection selection) throws SQLException {
        synchronized (state) {
            requireLease(selection);
        }
        var connection = openValidated();
        try {
            synchronized (state) {
                requireLease(selection);
            }
            return guardCommit(connection);
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.close();
            } catch (SQLException close) {
                failure.addSuppressed(close);
            }
            throw failure;
        }
    }

    private Connection guardCommit(Connection connection) {
        return (Connection)
                Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class<?>[] {Connection.class},
                        (proxy, method, args) -> {
                            if (method.getDeclaringClass() == Object.class) {
                                return switch (method.getName()) {
                                    case "equals" -> proxy == args[0];
                                    case "hashCode" -> System.identityHashCode(proxy);
                                    default -> "Normalized application connection";
                                };
                            }
                            // Never expose an unguarded connection through JDBC unwrap.
                            if (method.getName().equals("unwrap")) {
                                if (args[0] == Connection.class) {
                                    return proxy;
                                }
                                throw new SQLException(
                                        "Driver-specific connection access is not available"
                                                + " from an application lease");
                            }
                            if (method.getName().equals("isWrapperFor")) {
                                return args[0] == Connection.class;
                            }
                            try {
                                return method.invoke(connection, args);
                            } catch (InvocationTargetException failure) {
                                if (method.getName().equals("commit")) {
                                    blocked = true;
                                }
                                throw failure.getCause();
                            }
                        });
    }

    private Connection openValidated() throws SQLException {
        var connection = connections.open();
        try {
            if (!connection.getAutoCommit()) {
                throw new SQLException("Application factory must supply a fresh session");
            }
            connection.setAutoCommit(false);
            if (DataFormatManager.detect(connection)
                    != DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new SQLException("Application owner requires normalized format 3");
            }
            try {
                var migrations = NormalizedSchemaMigrations.load();
                if (new SchemaMigrationRunner(clock)
                                .validateInstalled(connection, migrations)
                                .size()
                        != migrations.size()) {
                    throw new SQLException(
                            "Complete current normalized schema required; migrate explicitly"
                                    + " first");
                }
            } catch (java.io.IOException failure) {
                throw new SQLException("Cannot load packaged normalized schema history", failure);
            }
            connection.rollback();
            connection.setAutoCommit(true);
            return connection;
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            try {
                connection.close();
            } catch (SQLException close) {
                failure.addSuppressed(close);
            }
            throw failure;
        }
    }

    /**
     * Invalidates future leases without waiting on accepted writes or closing their connections.
     */
    @Override
    public void close() {
        synchronized (state) {
            closed = true;
            var selection = current;
            current = null;
            if (selection != null) selection.retire();
        }
    }
}
