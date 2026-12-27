package org.fribok.bookkeeping.service.supplierinvoice;

import org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSSupplierCreditInvoice;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/** Plans a supplier credit by stable invoice identity. The caller serializes writes and owns commit. */
public final class NormalizedSupplierCreditCreation {
    public record Preview(int company, int year, long sourceId, int sourceNumber, int creditNumber,
                          LocalDate date, BigDecimal balance, BigDecimal amount) {}
    public record Created(long id, Preview preview, SSSupplierCreditInvoice credit) {}

    public static final class Plan {
        private final Preview preview;
        private final BigDecimal requested;
        private final String signature;
        private final SSSupplierCreditInvoice credit;

        private Plan(Preview preview, BigDecimal requested, String signature, SSSupplierCreditInvoice credit) {
            this.preview = preview;
            this.requested = requested;
            this.signature = signature;
            this.credit = credit;
        }

        public Preview preview() { return preview; }

        /** Detached presentation only; creation rebuilds the credit from the persisted source. */
        public SSSupplierCreditInvoice credit() { return credit; }
    }
    private final Connection connection;
    private final Clock clock;

    public NormalizedSupplierCreditCreation(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    /** A null amount credits the remaining balance, including reservations from unbooked documents. */
    public Plan plan(int company, int year, long source, LocalDate date, BigDecimal amount) throws SQLException {
        return build(company, year, source, date, amount);
    }

    public Created create(Plan expected) throws SQLException {
        Objects.requireNonNull(expected);
        if (connection.getAutoCommit()) throw new SQLException("Supplier credit requires a caller-owned transaction");
        var scope = expected.preview;
        var fresh = build(scope.company(), scope.year(), scope.sourceId(), scope.date(), expected.requested);
        if (!expected.signature.equals(fresh.signature)) {
            throw new IllegalArgumentException("Supplier credit preview is stale; preview it again");
        }
        var savepoint = connection.setSavepoint();
        try {
            var store = new NormalizedSupplierInvoiceStore(connection);
            long id = store.addSupplierCreditInvoice(scope.company(), fresh.credit());
            var saved = store.findSupplierCreditInvoice(scope.company(), id).orElseThrow().document();
            if (!Objects.equals(saved.getCreditingNr(), scope.sourceNumber())
                    || SSSupplierInvoiceMath.getTotalSum(saved).compareTo(scope.amount()) != 0) {
                throw new SQLException("Stored supplier credit changed its amount or source link");
            }
            connection.releaseSavepoint(savepoint);
            return new Created(id, scope, saved);
        } catch (SQLException | RuntimeException | Error failure) {
            try { connection.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private Plan build(int companyId, int yearId, long sourceId, LocalDate date, BigDecimal requested)
            throws SQLException {
        var accounting = new NormalizedAccountingStore(connection, clock);
        accounting.setCurrentCompany(accounting.getCompanies().stream().filter(c -> c.getId() == companyId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Company not found")));
        var year = accounting.getYears().stream().filter(y -> y.getId() == yearId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Accounting year does not belong to company"));
        if (date == null || date.isBefore(year.getLocalFrom()) || date.isAfter(year.getLocalTo())) {
            throw new IllegalArgumentException("Credit date must be within the selected accounting year");
        }
        var store = new NormalizedSupplierInvoiceStore(connection);
        var sources = store.listSupplierInvoices(companyId);
        var original = sources.stream().filter(s -> s.id() == sourceId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Original supplier invoice not found in company")).document();
        Integer number = original.getNumber();
        if (number == null || sources.stream().filter(s -> Objects.equals(s.document().getNumber(), number)).count() != 1) {
            throw new IllegalArgumentException("Original supplier invoice number is missing or ambiguous");
        }
        if (!original.isEntered() || original.getLocalDate() == null || date.isBefore(original.getLocalDate())) {
            throw new IllegalArgumentException("Credit requires a booked supplier invoice and cannot predate it");
        }
        if (original.getCorrection() != null && !original.getCorrection().getRows().isEmpty()) {
            throw new IllegalArgumentException("Supplier invoice with manual booking corrections requires review");
        }
        var total = SSSupplierInvoiceMath.getTotalSum(original);
        var balance = total.subtract(store.supplierCreditInvoiceSum(companyId, number))
                .subtract(new NormalizedOutpaymentStore(connection).outpaymentSum(companyId, number));
        var amount = requested == null ? balance : requested;
        if (total.signum() <= 0 || amount.signum() <= 0 || amount.compareTo(balance) > 0) {
            throw new IllegalArgumentException("Credit amount must be positive and not exceed the remaining invoice balance");
        }
        int creditNumber = store.nextSupplierCreditInvoiceNumber(companyId);
        if (creditNumber <= 0) throw new IllegalArgumentException("Supplier credit number exhausted");
        var credit = SSSupplierCreditInvoice.forPersistence();
        credit.copyFrom(original);
        credit.setCreditingNr(number);
        credit.setNumber(creditNumber);
        credit.setLocalDate(date);
        credit.setEntered(false);
        credit.setBGCEntered(false);
        credit.setVoucher(null);
        credit.setCorrection(null);
        if (amount.compareTo(total) != 0) {
            if (original.isStockInfluencing() && original.getRows().stream().anyMatch(r -> r.getProductNr() != null)) {
                throw new IllegalArgumentException("Partial stock credit requires an explicit quantity workflow");
            }
            for (var row : credit.getRows()) {
                if (row.getUnitprice() != null) row.setUnitprice(proportion(row.getUnitprice(), amount, total));
            }
            credit.setTaxSum(proportion(original.getTaxSum(), amount, total));
            credit.setRoundingSum(proportion(original.getRoundingSum(), amount, total));
        }
        if (SSSupplierInvoiceMath.getTotalSum(credit).compareTo(amount) != 0) {
            throw new IllegalArgumentException("Credit amount cannot be represented exactly by proportional rows");
        }
        var accounts = new SSAccountPlan();
        accounts.setAccounts(accounting.getAccounts(year));
        requireAccount(accounts, credit.getDefaultAccounts().get(SSDefaultAccount.SupplierDebt));
        if (credit.getTaxSum().signum() != 0) requireAccount(accounts, credit.getDefaultAccounts().get(SSDefaultAccount.IncommingTax));
        if (credit.getRoundingSum().signum() != 0) requireAccount(accounts, credit.getDefaultAccounts().get(SSDefaultAccount.Rounding));
        for (var row : credit.getRows()) {
            if (row.getSum().orElse(BigDecimal.ZERO).signum() != 0) requireAccount(accounts, row.getAccountNr());
        }
        var registers = new NormalizedRegisterStore(connection);
        var voucher = credit.generateVoucher(accounts, registers.getProjects(companyId), registers.getResultUnits(companyId));
        credit.setVoucher(null);
        var signature = new CanonicalFingerprintWriter().writeInteger(companyId).writeInteger(yearId)
                .writeLong(sourceId).writeInteger(creditNumber).writeDate(date).writeDecimal(balance).writeDecimal(amount);
        SupplierDocumentFingerprint.write(signature, connection, false, sourceId);
        BigDecimal net = BigDecimal.ZERO;
        for (var row : voucher.getRows()) {
            net = net.add(row.getValue());
            signature.writeBoundary("posting").writeInteger(row.getAccountNr()).writeString(row.getProjectNr())
                    .writeString(row.getResultUnitNr()).writeDecimal(row.getDebet()).writeDecimal(row.getCredit());
        }
        if (voucher.getRows().isEmpty() || net.signum() != 0) {
            throw new IllegalArgumentException("Supplier credit would not create a balanced journal");
        }
        return new Plan(new Preview(companyId, yearId, sourceId, number, creditNumber, date, balance, amount),
                requested, signature.finish(), credit);
    }

    private static BigDecimal proportion(BigDecimal value, BigDecimal amount, BigDecimal total) {
        return value.multiply(amount).divide(total, 30, RoundingMode.HALF_UP);
    }

    private static void requireAccount(SSAccountPlan accounts, Integer number) {
        if (number == null || accounts.getAccount(number) == null) {
            throw new IllegalArgumentException("Supplier credit posting account is missing from selected year");
        }
    }
}
