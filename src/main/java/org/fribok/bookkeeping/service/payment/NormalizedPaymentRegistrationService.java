package org.fribok.bookkeeping.service.payment;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath;
import se.swedsoft.bookkeeping.data.SSInpayment;
import se.swedsoft.bookkeeping.data.SSInpaymentRow;
import se.swedsoft.bookkeeping.data.SSOutpayment;
import se.swedsoft.bookkeeping.data.SSOutpaymentRow;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Registers unbooked payments. Callers own the transaction and serialize normalized writers. */
public final class NormalizedPaymentRegistrationService {
    public enum Direction { IN, OUT }

    /** Amount in invoice currency. Omit exchangeRate to use the invoice's stored rate. */
    public record Allocation(long invoiceId, BigDecimal amount, BigDecimal exchangeRate) {}

    public record Draft(Direction direction, LocalDate date, String text, List<Allocation> allocations) {
        public Draft {
            Objects.requireNonNull(direction);
            allocations = List.copyOf(allocations);
        }
    }

    public record NumberedAllocation(int invoiceNumber, BigDecimal amount, BigDecimal exchangeRate) {}

    public record NumberedDraft(Direction direction, LocalDate date, String text, List<NumberedAllocation> allocations) {
        public NumberedDraft {
            Objects.requireNonNull(direction);
            allocations = List.copyOf(allocations);
        }
    }

    public record Source(long id, int number, LocalDate date, String currency, BigDecimal invoiceRate,
                         BigDecimal outstanding) {}
    public record Line(Source invoice, BigDecimal amount, BigDecimal paymentRate) {}
    public record Preview(int company, int year, Direction direction, LocalDate date, String text,
                          int paymentNumber, List<Line> lines) {
        public Preview { lines = List.copyOf(lines); }
    }

    public static final class Plan {
        private final Draft draft;
        private final Preview preview;
        private final Map<SSDefaultAccount, Integer> accounts;

        private Plan(Draft draft, Preview preview, Map<SSDefaultAccount, Integer> accounts) {
            this.draft = draft;
            this.preview = preview;
            this.accounts = new HashMap<>(accounts);
        }

        public Preview preview() { return preview; }
    }

    private record Candidate(Source source, SSCurrency currency) {}
    private record Built(Plan plan, List<Candidate> candidates) {}
    private final Connection connection;
    private final Clock clock;

    public NormalizedPaymentRegistrationService(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    public Plan plan(int company, int year, Draft draft) throws SQLException {
        return build(company, year, draft).plan();
    }

    public static final class InvoiceNumberNotFoundException extends IllegalArgumentException {
        public InvoiceNumberNotFoundException(int number) { super("No invoice has number " + number); }
    }

    /** Converts external invoice numbers to stable IDs before creating the same plan as desktop. */
    public Plan planByNumber(int company, int year, NumberedDraft numbered) throws SQLException {
        var ids = new HashMap<Integer, Long>();
        var ambiguous = new HashSet<Integer>();
        if (numbered.direction() == Direction.IN) {
            for (var item : new NormalizedInvoiceStore(connection).listInvoices(company)) {
                indexNumber(ids, ambiguous, item.document().getNumber(), item.id());
            }
        } else {
            for (var item : new NormalizedSupplierInvoiceStore(connection).listSupplierInvoices(company)) {
                indexNumber(ids, ambiguous, item.document().getNumber(), item.id());
            }
        }
        var allocations = new ArrayList<Allocation>();
        for (var row : numbered.allocations()) {
            int number = row.invoiceNumber();
            if (ambiguous.contains(number)) throw new IllegalArgumentException("Invoice number is ambiguous: " + number);
            var id = ids.get(number);
            if (id == null) throw new InvoiceNumberNotFoundException(number);
            allocations.add(new Allocation(id, row.amount(), row.exchangeRate()));
        }
        return plan(company, year, new Draft(numbered.direction(), numbered.date(), numbered.text(), allocations));
    }

    private static void indexNumber(Map<Integer, Long> ids, java.util.Set<Integer> ambiguous, Integer number, long id) {
        if (number != null && ids.putIfAbsent(number, id) != null) ambiguous.add(number);
    }

    /** Rechecks sources, reservations, rates, defaults and next number before inserting any rows. */
    public Preview register(Plan expected) throws SQLException {
        Objects.requireNonNull(expected);
        if (connection.getAutoCommit()) throw new SQLException("Payment registration requires a caller-owned transaction");
        var scope = expected.preview;
        var fresh = build(scope.company(), scope.year(), expected.draft);
        if (!scope.equals(fresh.plan().preview) || !expected.accounts.equals(fresh.plan().accounts)) {
            throw new IllegalArgumentException("Payment registration preview is stale; preview it again");
        }
        var savepoint = connection.setSavepoint();
        try {
            if (scope.direction() == Direction.IN) insertIncoming(fresh);
            else insertOutgoing(fresh);
            connection.releaseSavepoint(savepoint);
            return scope;
        } catch (SQLException | RuntimeException | Error failure) {
            try { connection.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private Built build(int companyId, int yearId, Draft draft) throws SQLException {
        var accounting = new NormalizedAccountingStore(connection, clock);
        var company = accounting.getCompanies().stream().filter(c -> c.getId() == companyId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Company not found"));
        accounting.setCurrentCompany(company);
        var year = accounting.getYears().stream().filter(y -> y.getId() == yearId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Accounting year does not belong to company"));
        if (draft.date() == null || draft.date().isBefore(year.getLocalFrom()) || draft.date().isAfter(year.getLocalTo())) {
            throw new IllegalArgumentException("Payment date must be within the selected accounting year");
        }
        if (draft.text() == null || draft.text().isBlank() || draft.text().length() > 4096 || draft.allocations().isEmpty()) {
            throw new IllegalArgumentException("Payment requires text and at least one invoice allocation");
        }
        var ids = new HashSet<Long>();
        var lines = new ArrayList<Line>();
        var candidates = new ArrayList<Candidate>();
        for (var row : draft.allocations()) {
            if (!ids.add(row.invoiceId())) throw new IllegalArgumentException("Duplicate invoice allocation");
            var candidate = draft.direction() == Direction.IN
                    ? incoming(companyId, row.invoiceId(), company.isRoundingOff()) : outgoing(companyId, row.invoiceId());
            var source = candidate.source();
            if (source.date() == null || source.date().isAfter(draft.date())) {
                throw new IllegalArgumentException("Payment cannot predate its invoice");
            }
            var amount = positive(row.amount(), "Payment amount");
            if (amount.compareTo(source.outstanding()) > 0) {
                throw new IllegalArgumentException("Payment exceeds the remaining invoice balance");
            }
            var rate = positive(row.exchangeRate() == null ? source.invoiceRate() : row.exchangeRate(), "Payment exchange rate");
            candidates.add(candidate);
            lines.add(new Line(source, amount, rate));
        }
        int number = draft.direction() == Direction.IN
                ? new NormalizedInpaymentStore(connection).nextInpaymentNumber(companyId)
                : new NormalizedOutpaymentStore(connection).nextOutpaymentNumber(companyId);
        if (number <= 0) throw new IllegalArgumentException("Payment number exhausted");
        return new Built(new Plan(draft, new Preview(companyId, yearId, draft.direction(), draft.date(),
                draft.text(), number, lines), company.getDefaultAccounts()), candidates);
    }

    private Candidate incoming(int company, long id, boolean rounding) throws SQLException {
        var invoices = new NormalizedInvoiceStore(connection);
        var all = invoices.listInvoices(company);
        var invoice = all.stream().filter(s -> s.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found in company")).document();
        Integer number = invoice.getNumber();
        requireNumber(number, all.stream().filter(s -> Objects.equals(s.document().getNumber(), number)).count());
        if (!invoice.isEntered() || invoice.getType() == SSInvoiceType.CASH) {
            throw new IllegalArgumentException("Payment requires a booked non-cash invoice");
        }
        var outstanding = SSSaleMath.getTotalSum(invoice, rounding)
                .subtract(invoices.creditInvoiceSum(company, number, rounding))
                .subtract(invoices.inpaymentSum(company, number));
        return candidate(id, number, invoice.getLocalDate(), invoice.getCurrency(), invoice.getCurrencyRate(), outstanding);
    }

    private Candidate outgoing(int company, long id) throws SQLException {
        var invoices = new NormalizedSupplierInvoiceStore(connection);
        var all = invoices.listSupplierInvoices(company);
        var invoice = all.stream().filter(s -> s.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found in company")).document();
        Integer number = invoice.getNumber();
        requireNumber(number, all.stream().filter(s -> Objects.equals(s.document().getNumber(), number)).count());
        if (!invoice.isEntered()) throw new IllegalArgumentException("Payment requires a booked supplier invoice");
        var outstanding = SSSupplierInvoiceMath.getTotalSum(invoice)
                .subtract(invoices.supplierCreditInvoiceSum(company, number))
                .subtract(new NormalizedOutpaymentStore(connection).outpaymentSum(company, number));
        return candidate(id, number, invoice.getLocalDate(), invoice.getCurrency(), invoice.getCurrencyRate(), outstanding);
    }

    private static void requireNumber(Integer number, long matches) {
        if (number == null || matches != 1) throw new IllegalArgumentException("Invoice number is missing or ambiguous");
    }

    private static Candidate candidate(long id, int number, LocalDate date, SSCurrency currency,
                                       BigDecimal rate, BigDecimal outstanding) {
        return new Candidate(new Source(id, number, date, currency == null ? null : currency.getName(),
                positive(rate, "Invoice exchange rate"), outstanding), currency);
    }

    private static BigDecimal positive(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0) throw new IllegalArgumentException(label + " must be positive");
        var exact = value.stripTrailingZeros();
        if (exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) {
            throw new IllegalArgumentException(label + " cannot be represented in storage without loss");
        }
        return exact.setScale(Math.max(0, exact.scale()), RoundingMode.UNNECESSARY);
    }

    private void insertIncoming(Built built) throws SQLException {
        var preview = built.plan().preview;
        var payment = SSInpayment.forPersistence();
        payment.setNumber(preview.paymentNumber());
        payment.setLocalDate(preview.date());
        payment.setText(preview.text());
        payment.setDefaultAccounts(built.plan().accounts);
        for (int i = 0; i < preview.lines().size(); i++) {
            var line = preview.lines().get(i);
            var row = new SSInpaymentRow();
            row.setInvoiceNr(line.invoice().number());
            row.setInvoiceCurrency(built.candidates().get(i).currency());
            row.setInvoiceCurrencyRate(line.invoice().invoiceRate());
            row.setValue(line.amount());
            row.setCurrencyRate(line.paymentRate());
            payment.getRows().add(row);
        }
        new NormalizedInpaymentStore(connection).addInpayment(preview.company(), payment);
    }

    private void insertOutgoing(Built built) throws SQLException {
        var preview = built.plan().preview;
        var payment = SSOutpayment.forPersistence();
        payment.setNumber(preview.paymentNumber());
        payment.setLocalDate(preview.date());
        payment.setText(preview.text());
        payment.setDefaultAccounts(built.plan().accounts);
        for (int i = 0; i < preview.lines().size(); i++) {
            var line = preview.lines().get(i);
            var row = new SSOutpaymentRow();
            row.setInvoiceNr(line.invoice().number());
            row.setInvoiceCurrency(built.candidates().get(i).currency());
            row.setInvoiceCurrencyRate(line.invoice().invoiceRate());
            row.setValue(line.amount());
            row.setCurrencyRate(line.paymentRate());
            payment.getRows().add(row);
        }
        new NormalizedOutpaymentStore(connection).addOutpayment(preview.company(), payment);
    }
}
