package org.fribok.bookkeeping.service.payment;

import org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSInpayment;
import se.swedsoft.bookkeeping.data.SSOutpayment;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.common.SSCurrency;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Plans and posts payment journals using only normalized stores. The caller owns the transaction
 * and must serialize writes through the application owner; this is not a concurrent allocator.
 */
public final class NormalizedPaymentJournalService {
    public enum Direction {
        IN("inpaymentjournal"), OUT("outpaymentjournal");
        private final String counter;
        Direction(String counter) { this.counter = counter; }
    }

    public record Payment(long id, Integer number, LocalDate date, String text) {}
    public record Row(Integer account, String project, String resultUnit, BigDecimal debit, BigDecimal credit) {}
    public record Preview(Direction direction, int company, int year, LocalDate from, LocalDate to,
                          int journalNumber, int voucherNumber, List<Payment> payments, List<Row> rows) {
        public Preview { payments = List.copyOf(payments); rows = List.copyOf(rows); }
    }

    public static final class Plan {
        private final Preview preview;
        private final String signature;
        private final List<SSInpayment> incoming;
        private final List<SSOutpayment> outgoing;
        private Plan(Preview preview, String signature, List<SSInpayment> incoming, List<SSOutpayment> outgoing) {
            this.preview = preview;
            this.signature = signature;
            this.incoming = List.copyOf(incoming);
            this.outgoing = List.copyOf(outgoing);
        }
        public List<SSInpayment> inpaymentPrintSnapshots() { return incoming.stream().map(SSInpayment::new).toList(); }
        public List<SSOutpayment> outpaymentPrintSnapshots() { return outgoing.stream().map(SSOutpayment::new).toList(); }
        public Preview preview() { return preview; }
    }

    public static final class EmptyJournalException extends IllegalArgumentException {
        public EmptyJournalException() { super("No unbooked payments exist in the selected period"); }
    }

    private record Entry(Payment payment, SSVoucher main, SSVoucher difference) {}
    private record Built(Plan plan, List<Entry> entries, SSVoucher voucher) {}
    private final Connection connection;
    private final Clock clock;

    public NormalizedPaymentJournalService(Connection connection, Clock clock) {
        this.connection = Objects.requireNonNull(connection);
        this.clock = Objects.requireNonNull(clock);
    }

    public Plan plan(Direction direction, int company, int year, LocalDate from, LocalDate to) throws SQLException {
        return build(direction, company, year, from, to).plan();
    }

    /** Rebuilds the journal, then updates payment snapshots, ledger and counter under one savepoint. */
    public Preview post(Plan expected) throws SQLException {
        Objects.requireNonNull(expected);
        if (connection.getAutoCommit()) throw new SQLException("Payment journal requires a caller-owned transaction");
        var scope = expected.preview();
        var savepoint = connection.setSavepoint();
        try {
            var fresh = build(scope.direction(), scope.company(), scope.year(), scope.from(), scope.to());
            if (!fresh.plan().signature.equals(expected.signature)) {
                throw new IllegalArgumentException("Payment journal plan is stale; preview it again");
            }
            var incoming = new NormalizedInpaymentStore(connection);
            var outgoing = new NormalizedOutpaymentStore(connection);
            for (var entry : fresh.entries()) {
                if (scope.direction() == Direction.IN) {
                    incoming.markEnteredById(scope.company(), entry.payment().id(), entry.main(), entry.difference());
                } else {
                    outgoing.markEnteredById(scope.company(), entry.payment().id(), entry.main(), entry.difference());
                }
            }
            new NormalizedRegisterStore(connection).bumpAutoIncrement(scope.company(), scope.direction().counter);
            long voucherId = new NormalizedAccountingWriter(clock).addVoucher(connection, scope.year(), fresh.voucher());
            for (var entry : fresh.entries()) linkJournal(scope, entry.payment().id(), voucherId);
            connection.releaseSavepoint(savepoint);
            return fresh.plan().preview();
        } catch (SQLException | RuntimeException | Error failure) {
            try { connection.rollback(savepoint); }
            catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private void linkJournal(Preview scope, long paymentId, long voucherId) throws SQLException {
        String payment = scope.direction() == Direction.IN ? "inpayment" : "outpayment";
        try (var insert = connection.prepareStatement("INSERT INTO " + payment + "_journal_link("
                + payment + "_id,company_id,accounting_year_id,voucher_id,journal_number,period_from,period_to) "
                + "SELECT p.id,p.company_id,y.id,v.id,?,?,? FROM " + payment + " p "
                + "JOIN company c ON c.id=p.company_id JOIN accounting_year y ON y.company_id=c.id "
                + "JOIN voucher v ON v.accounting_year_id=y.id "
                + "WHERE p.id=? AND c.legacy_id=? AND y.legacy_id=? AND v.id=? AND p.entered")) {
            insert.setInt(1, scope.journalNumber()); insert.setObject(2, scope.from()); insert.setObject(3, scope.to());
            insert.setLong(4, paymentId); insert.setInt(5, scope.company()); insert.setInt(6, scope.year());
            insert.setLong(7, voucherId);
            if (insert.executeUpdate() != 1) throw new SQLException("Payment journal link scope changed");
        }
    }

    private Built build(Direction direction, int company, int year, LocalDate from, LocalDate to) throws SQLException {
        Objects.requireNonNull(direction);
        if (from == null || to == null || to.isBefore(from)) throw new IllegalArgumentException("Journal period is invalid");
        var accounting = new NormalizedAccountingStore(connection, clock);
        accounting.setCurrentCompany(accounting.getCompanies().stream().filter(c -> c.getId() == company)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Company not found")));
        var selectedYear = accounting.getYears().stream().filter(y -> y.getId() == year).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Accounting year does not belong to company"));
        if (from.isBefore(selectedYear.getLocalFrom()) || to.isAfter(selectedYear.getLocalTo())) {
            throw new IllegalArgumentException("Payment journal period must be within the selected accounting year");
        }
        var registers = new NormalizedRegisterStore(connection);
        int journalNumber = Math.incrementExact(registers.autoIncrementValue(company, direction.counter));
        int voucherNumber = Math.incrementExact(accounting.getVouchers(selectedYear).stream()
                .mapToInt(SSVoucher::getNumber).max().orElse(0));
        var accounts = accounting.getAccounts(selectedYear);
        var projects = registers.getProjects(company);
        var units = registers.getResultUnits(company);
        var accountPlan = new SSAccountPlan();
        accountPlan.setAccounts(accounts);
        var signature = new CanonicalFingerprintWriter().writeString(direction.name()).writeInteger(company)
                .writeInteger(year).writeDate(from).writeDate(to).writeInteger(journalNumber).writeInteger(voucherNumber);
        var entries = new ArrayList<Entry>();
        var incoming = new ArrayList<SSInpayment>();
        var outgoing = new ArrayList<SSOutpayment>();
        if (direction == Direction.IN) {
            for (var item : new NormalizedInpaymentStore(connection).listInpayments(company)) {
                var p = item.payment();
                if (!eligible(p.isEntered(), p.getLocalDate(), from, to)) continue;
                var raw = p.generateUncompressedVoucher(accountPlan);
                validate(raw, accountPlan);
                // Compression groups by account and dimensions, not by crossed status.
                raw.getRows().removeIf(SSVoucherRow::isCrossed);
                for (var row : p.getRows()) fingerprintPaymentRow(signature, row.getInvoiceNr(),
                        row.getValue(), row.getCurrencyRate(), row.getInvoiceCurrencyRate(), row.getInvoiceCurrency());
                entries.add(new Entry(new Payment(item.id(), p.getNumber(), p.getLocalDate(), p.getText()),
                        SSVoucherMath.compress(raw, accounts, projects, units), p.getStoredDifference()));
                fingerprintEntry(signature, entries.getLast());
                p.setVoucher(entries.getLast().main());
                incoming.add(p);
            }
        } else {
            for (var item : new NormalizedOutpaymentStore(connection).listOutpayments(company)) {
                var p = item.payment();
                if (!eligible(p.isEntered(), p.getLocalDate(), from, to)) continue;
                var raw = p.generateUncompressedVoucher(accountPlan);
                validate(raw, accountPlan);
                // Compression groups by account and dimensions, not by crossed status.
                raw.getRows().removeIf(SSVoucherRow::isCrossed);
                for (var row : p.getRows()) fingerprintPaymentRow(signature, row.getInvoiceNr(),
                        row.getValue(), row.getCurrencyRate(), row.getInvoiceCurrencyRate(), row.getInvoiceCurrency());
                entries.add(new Entry(new Payment(item.id(), p.getNumber(), p.getLocalDate(), p.getText()),
                        SSVoucherMath.compress(raw, accounts, projects, units), p.getStoredDifference()));
                fingerprintEntry(signature, entries.getLast());
                p.setVoucher(entries.getLast().main());
                outgoing.add(p);
            }
        }
        if (entries.isEmpty()) throw new EmptyJournalException();
        var combined = new SSVoucher(voucherNumber, to);
        // Both existing CLI journals use this description.
        combined.setDescription("Inbetalningsjournal nr " + journalNumber);
        for (var entry : entries) {
            for (var row : entry.main().getRows()) combined.addVoucherRow(new SSVoucherRow(row));
        }
        var voucher = SSVoucherMath.compress(combined, accounts, projects, units);
        validate(voucher, accountPlan);
        fingerprintVoucher(signature, voucher);
        var preview = new Preview(direction, company, year, from, to, journalNumber, voucherNumber,
                entries.stream().map(Entry::payment).toList(), voucher.getRows().stream().map(r ->
                        new Row(r.getAccountNr(), r.getProjectNr(), r.getResultUnitNr(), r.getDebet(), r.getCredit())).toList());
        return new Built(new Plan(preview, signature.finish(), incoming, outgoing), entries, voucher);
    }

    private static boolean eligible(boolean entered, LocalDate date, LocalDate from, LocalDate to) {
        return !entered && date != null && !date.isBefore(from) && !date.isAfter(to);
    }

    private static void validate(SSVoucher voucher, SSAccountPlan accounts) {
        BigDecimal net = BigDecimal.ZERO;
        for (var row : voucher.getRows()) {
            if (row.isCrossed()) continue;
            var debit = row.getDebet() == null ? BigDecimal.ZERO : row.getDebet();
            var credit = row.getCredit() == null ? BigDecimal.ZERO : row.getCredit();
            if (debit.signum() == 0 && credit.signum() == 0) continue;
            if (accounts.getAccount(row.getAccountNr()) == null) {
                throw new IllegalArgumentException("Payment journal has a posting without an account in the selected year");
            }
            net = net.add(debit).subtract(credit);
        }
        if (net.signum() != 0) throw new IllegalArgumentException("Payment journal does not balance");
    }

    private void fingerprintEntry(CanonicalFingerprintWriter signature, Entry entry) {
        entry.main().setLocalDate(LocalDate.now(clock.withZone(ZoneId.of("Europe/Stockholm"))));
        var p = entry.payment();
        signature.writeBoundary("payment").writeLong(p.id()).writeInteger(p.number()).writeDate(p.date()).writeString(p.text());
        fingerprintVoucher(signature, entry.main());
        fingerprintVoucher(signature, entry.difference());
    }

    private static void fingerprintPaymentRow(CanonicalFingerprintWriter signature, Integer invoice,
            BigDecimal amount, BigDecimal rate, BigDecimal invoiceRate, SSCurrency currency) {
        signature.writeBoundary("allocation").writeInteger(invoice).writeDecimal(amount).writeDecimal(rate)
                .writeDecimal(invoiceRate).writeString(currency == null ? null : currency.getName());
    }

    private static void fingerprintVoucher(CanonicalFingerprintWriter signature, SSVoucher voucher) {
        signature.writeBoundary("voucher").writeBoolean(voucher != null);
        if (voucher == null) return;
        signature.writeInteger(voucher.getNumber()).writeDate(voucher.getLocalDate()).writeString(voucher.getDescription());
        for (var row : voucher.getRows()) {
            signature.writeBoundary("row").writeInteger(row.getAccountNr()).writeString(row.getProjectNr())
                    .writeString(row.getResultUnitNr()).writeDecimal(row.getDebet()).writeDecimal(row.getCredit())
                    .writeString(Objects.toString(row.getLocalEditedDate(), null)).writeString(row.getEditedSignature())
                    .writeBoolean(row.isCrossed()).writeBoolean(row.isAdded());
        }
    }
}
