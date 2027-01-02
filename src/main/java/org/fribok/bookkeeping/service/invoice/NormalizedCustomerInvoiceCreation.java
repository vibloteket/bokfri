package org.fribok.bookkeeping.service.invoice;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Creates ordinary unbooked customer invoices with manual rows, without legacy selection. */
public final class NormalizedCustomerInvoiceCreation {
    public record Row(String description, BigDecimal quantity, BigDecimal price, int account, SSTaxCode vat) {}
    public record Draft(String customerNumber, LocalDate date, LocalDate dueDate, List<Row> rows) {
        public Draft { rows = List.copyOf(rows); }
    }
    public record Created(long id, int number, BigDecimal total) {}

    private final Connection connection;
    private final Clock clock;

    public NormalizedCustomerInvoiceCreation(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    /** The caller owns commit and serializes writers; the store inserts the graph atomically. */
    public Created create(int companyId, int yearId, Draft draft) throws SQLException {
        var scope = scope(companyId, yearId, draft.date());
        var company = scope.company();
        var customers = new NormalizedRegisterStore(connection).getCustomers(companyId).stream()
                .filter(customer -> Objects.equals(customer.getNumber(), draft.customerNumber())).toList();
        if (customers.size() != 1) throw new IllegalArgumentException("Customer number is missing or ambiguous in company");
        SSInvoice invoice = CustomerInvoiceFactory.create(company, draft.date());
        invoice.setCustomer(customers.getFirst());
        if (invoice.getCurrency() != null) {
            var rate = invoice.getCurrency().getExchangeRate();
            if (rate == null || rate.signum() <= 0) throw new IllegalArgumentException("Invoice exchange rate must be positive");
            invoice.setCurrencyRate(rate);
        }
        invoice.setLocalDueDate(draft.dueDate());
        for (var input : draft.rows()) {
            var row = new SSSaleRow();
            row.setDescription(input.description());
            row.setQuantity(input.quantity());
            row.setUnitprice(input.price());
            row.setAccountNr(input.account());
            row.setTaxCode(input.vat());
            invoice.getRows().add(row);
        }
        return insert(companyId, company, invoice, scope.accounts(), List.of());
    }

    /** Inserts a validated CLI draft, including product rows, in the same writer as desktop. */
    public Created createPrepared(int companyId, int yearId, SSInvoice invoice) throws SQLException {
        var scope = scope(companyId, yearId, invoice.getLocalDate());
        if (invoice.getNumber() != null || invoice.isEntered() || invoice.isPrinted()
                || invoice.getStoredVoucher() != null || invoice instanceof SSCreditInvoice
                || invoice.getType() != SSInvoiceType.NORMAL) {
            throw new IllegalArgumentException("Only a new unbooked ordinary invoice may be created");
        }
        var registers = new NormalizedRegisterStore(connection);
        if (registers.getCustomers(companyId).stream()
                .filter(customer -> Objects.equals(customer.getNumber(), invoice.getCustomerNr())).count() != 1) {
            throw new IllegalArgumentException("Customer number is missing or ambiguous in company");
        }
        return insert(companyId, scope.company(), invoice, scope.accounts(), registers.getProducts(companyId));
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

    private Created insert(int companyId, SSNewCompany company, SSInvoice invoice,
            List<SSAccount> accounts, List<SSProduct> products)
            throws SQLException {
        var validation = InvoiceValidator.validateWithProducts(invoice, accounts, products);
        if (!validation.valid()) throw new IllegalArgumentException(validation.issues().getFirst().message());
        if (invoice.getCurrencyRate() == null || exact(invoice.getCurrencyRate()).signum() <= 0) {
            throw new IllegalArgumentException("Invoice exchange rate must be positive");
        }
        for (var row : invoice.getRows()) {
            exact(row.getQuantity());
            exact(row.getUnitprice());
            exact(row.getDiscount());
        }
        var total = SSSaleMath.getTotalSum(invoice, company.isRoundingOff());
        var store = new NormalizedInvoiceStore(connection);
        int number = store.nextInvoiceNumber(companyId);
        if (number <= 0) throw new IllegalArgumentException("Invoice number exhausted");
        invoice.setNumber(number);
        return new Created(store.addInvoice(companyId, invoice), number, total);
    }

    private static BigDecimal exact(BigDecimal value) {
        if (value == null) return null;
        var exact = value.stripTrailingZeros();
        if (exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) {
            throw new IllegalArgumentException("Invoice row value cannot be represented without loss");
        }
        return value;
    }
}
