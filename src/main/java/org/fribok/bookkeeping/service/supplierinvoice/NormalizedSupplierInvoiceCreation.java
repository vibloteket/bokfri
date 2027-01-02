package org.fribok.bookkeeping.service.supplierinvoice;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSSupplierCreditInvoice;
import se.swedsoft.bookkeeping.data.SSSupplierInvoice;
import se.swedsoft.bookkeeping.data.SSSupplierInvoiceRow;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Creates unbooked supplier invoices with manual rows. Numbering and scope come from the selected catalog. */
public final class NormalizedSupplierInvoiceCreation {
    public record Row(String description, int quantity, BigDecimal price, int account) {}
    public record Draft(String supplierNumber, LocalDate date, LocalDate dueDate, String reference,
                        BigDecimal vat, BigDecimal rounding, List<Row> rows) {
        public Draft { rows = List.copyOf(rows); }
    }
    public record Created(long id, int number, BigDecimal total) {}

    private final Connection connection;
    private final Clock clock;

    public NormalizedSupplierInvoiceCreation(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    /** The caller owns commit and serializes writers; the repository atomically inserts the graph. */
    public Created create(int companyId, int yearId, Draft draft) throws SQLException {
        var scope = scope(companyId, yearId, draft.date());
        var company = scope.company();
        if (draft.supplierNumber() == null || draft.supplierNumber().isBlank()) {
            throw new IllegalArgumentException("Supplier number is required");
        }
        var suppliers = new NormalizedRegisterStore(connection).getSuppliers(companyId).stream()
                .filter(supplier -> draft.supplierNumber().equals(supplier.getNumber())).toList();
        if (suppliers.size() != 1) throw new IllegalArgumentException("Supplier number is missing or ambiguous in company");
        var supplier = suppliers.getFirst();
        var invoice = SupplierInvoiceFactory.create(company, draft.date());
        invoice.setSupplier(supplier);
        invoice.setPaymentTerm(supplier.getPaymentTerm());
        invoice.setLocalDueDate(draft.dueDate());
        invoice.setReferencenumber(draft.reference());
        invoice.setTaxSum(draft.vat() == null ? BigDecimal.ZERO : exact(draft.vat()));
        invoice.setRoundingSum(draft.rounding() == null ? BigDecimal.ZERO : exact(draft.rounding()));
        if (invoice.getCurrency() != null) {
            var rate = exact(invoice.getCurrency().getExchangeRate());
            if (rate == null || rate.signum() <= 0) throw new IllegalArgumentException("Invoice exchange rate must be positive");
            invoice.setCurrencyRate(rate);
        }
        for (var input : draft.rows()) {
            var row = new SSSupplierInvoiceRow();
            row.setDescription(input.description());
            row.setQuantity(input.quantity());
            row.setUnitprice(exact(input.price()));
            row.setAccountNr(input.account());
            invoice.getRows().add(row);
        }
        return insert(companyId, invoice, scope.accounts());
    }

    /** Inserts the full CLI draft through the same writer as the desktop manual form. */
    public Created createPrepared(int companyId, int yearId, SSSupplierInvoice invoice) throws SQLException {
        var scope = scope(companyId, yearId, invoice.getLocalDate());
        if (invoice.getNumber() != null || invoice.isEntered() || invoice.getVoucher() != null
                || invoice instanceof SSSupplierCreditInvoice) {
            throw new IllegalArgumentException("Only a new unbooked supplier invoice may be created");
        }
        if (new NormalizedRegisterStore(connection).getSuppliers(companyId).stream()
                .filter(supplier -> Objects.equals(supplier.getNumber(), invoice.getSupplierNr())).count() != 1) {
            throw new IllegalArgumentException("Supplier number is missing or ambiguous in company");
        }
        return insert(companyId, invoice, scope.accounts());
    }

    private record Scope(SSNewCompany company, List<SSAccount> accounts) {}

    private Scope scope(int companyId, int yearId, LocalDate date) throws SQLException {
        if (connection.getAutoCommit()) throw new SQLException("Invoice creation requires a caller-owned transaction");
        var accounting = new NormalizedAccountingStore(connection, clock);
        var company = accounting.getCompanies().stream().filter(c -> c.getId() == companyId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Company not found"));
        accounting.setCurrentCompany(company);
        var year = accounting.getYears().stream().filter(y -> y.getId() == yearId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Accounting year does not belong to company"));
        if (date == null || date.isBefore(year.getLocalFrom()) || date.isAfter(year.getLocalTo())) {
            throw new IllegalArgumentException("Invoice date must be within the selected accounting year");
        }
        return new Scope(company, accounting.getAccounts(year));
    }

    private Created insert(int companyId, SSSupplierInvoice invoice, List<SSAccount> accounts) throws SQLException {
        var validation = SupplierInvoiceValidator.validate(invoice);
        if (!validation.valid()) throw new IllegalArgumentException(validation.issues().getFirst().message());
        if (invoice.getCurrencyRate() == null || exact(invoice.getCurrencyRate()).signum() <= 0) {
            throw new IllegalArgumentException("Invoice exchange rate must be positive");
        }
        exact(invoice.getTaxSum());
        exact(invoice.getRoundingSum());
        for (var row : invoice.getRows()) {
            if (accounts.stream().noneMatch(account -> Objects.equals(account.getNumber(), row.getAccountNr()))) {
                throw new IllegalArgumentException("Cost account does not exist in selected accounting year");
            }
            exact(row.getUnitprice());
            exact(row.getUnitFreight());
        }
        var total = SSSupplierInvoiceMath.getTotalSum(invoice);
        var store = new NormalizedSupplierInvoiceStore(connection);
        int number = store.nextSupplierInvoiceNumber(companyId);
        if (number <= 0) throw new IllegalArgumentException("Invoice number exhausted");
        invoice.setNumber(number);
        return new Created(store.addSupplierInvoice(companyId, invoice), number, total);
    }

    private static BigDecimal exact(BigDecimal value) {
        if (value == null) return null;
        var stripped = value.stripTrailingZeros();
        if (stripped.scale() > 30 || (long) stripped.precision() - stripped.scale() > 70) {
            throw new IllegalArgumentException("Invoice value cannot be represented without loss");
        }
        return value;
    }
}
