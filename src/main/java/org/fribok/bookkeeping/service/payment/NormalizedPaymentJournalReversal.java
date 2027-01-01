package org.fribok.bookkeeping.service.payment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.CanonicalFingerprintWriter;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedInpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Preview;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Row;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSInpayment;
import se.swedsoft.bookkeeping.data.SSOutpayment;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;

/** Appends a counter-journal and negative payment allocations without rewriting posted amounts. */
public final class NormalizedPaymentJournalReversal {
    /** A linked original journal available for review. */
    public record Source(long id, int voucher, int journal, LocalDate date) {
        @Override public String toString() { return journal + " / " + voucher + " | " + date; }
    }

    /** Exact review of the counter-journal and payment allocations. */
    public record Review(Source source, Preview posting, String reason, String fingerprint) {}

    private record Key(Integer account, String project, String unit) {}
    private record Built(Review review, SSVoucher voucher, List<SSInpayment> incoming, List<SSOutpayment> outgoing) {}
    private final Connection sql;
    private final Clock clock;
    private final int company, year;

    /** Uses the caller's normalized connection and selected company/year. */
    public NormalizedPaymentJournalReversal(Connection sql, Clock clock, int company, int year) {
        this.sql = sql; this.clock = clock; this.company = company; this.year = year;
    }

    /** Lists only unreversed journals with explicit links. Historical guessed matches are never offered. */
    public List<Source> sources(Direction direction) throws SQLException {
        var result = new ArrayList<Source>();
        try (var query = sql.prepareStatement("SELECT DISTINCT v.id,v.number,l.journal_number,v.voucher_date FROM "
                + table(direction) + "_journal_link l JOIN voucher v ON v.id=l.voucher_id"
                + " JOIN accounting_year y ON y.id=l.accounting_year_id JOIN company c ON c.id=l.company_id"
                + " WHERE c.legacy_id=? AND y.legacy_id=? AND v.voucher_date IS NOT NULL"
                + " AND v.corrects_voucher_id IS NULL AND v.corrected_by_voucher_id IS NULL ORDER BY v.number,v.id")) {
            query.setInt(1, company); query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Source(rows.getLong(1), rows.getInt(2), rows.getInt(3), rows.getObject(4, LocalDate.class)));
            }
        }
        return List.copyOf(result);
    }

    /** Reviews an exact reversal in the same year, after the original journal date. */
    public Review preview(Direction direction, long id, LocalDate date, String reason) throws SQLException {
        return build(direction, id, date, reason).review();
    }

    /** Revalidates under a serializable transaction and appends the entire reversal atomically. */
    public int confirm(Review expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE)
            throw new SQLException("Payment reversal requires a caller-owned serializable transaction");
        var p = expected.posting();
        var fresh = build(p.direction(), expected.source().id(), p.to(), expected.reason());
        if (!expected.equals(fresh.review())) throw invalid("Betalningsjournalen har ändrats. Granska igen.");
        var savepoint = sql.setSavepoint();
        try {
            long voucher = new NormalizedAccountingWriter(clock).addVoucher(sql, year, fresh.voucher());
            var journals = new NormalizedPaymentJournalService(sql, clock);
            var in = new NormalizedInpaymentStore(sql);
            var out = new NormalizedOutpaymentStore(sql);
            for (var payment : fresh.incoming()) journals.linkJournal(p, in.addInpayment(company, payment), voucher);
            for (var payment : fresh.outgoing()) journals.linkJournal(p, out.addOutpayment(company, payment), voucher);
            link(voucher, expected.source().id(), "corrects_voucher_id");
            link(expected.source().id(), voucher, "corrected_by_voucher_id");
            new NormalizedRegisterStore(sql).bumpAutoIncrement(company, counter(p.direction()));
            sql.releaseSavepoint(savepoint);
            return p.voucherNumber();
        } catch (SQLException | RuntimeException | Error failure) {
            try { sql.rollback(savepoint); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private Built build(Direction direction, long id, LocalDate date, String reason) throws SQLException {
        var source = sources(direction).stream().filter(s -> s.id() == id).findFirst()
                .orElseThrow(() -> invalid("En entydigt länkad, orättad betalningsjournal krävs."));
        var accounting = new NormalizedAccountingStore(sql, clock);
        accounting.setCurrentCompany(accounting.getCompanies().stream().filter(c -> c.getId() == company).findFirst().orElseThrow());
        var selected = accounting.getYears().stream().filter(y -> y.getId() == year).findFirst().orElseThrow();
        if (date == null || date.isBefore(source.date()) || date.isBefore(selected.getLocalFrom()) || date.isAfter(selected.getLocalTo())
                || reason == null || reason.isBlank() || reason.length() > 4000)
            throw invalid("Ange rättelsedatum inom valt år, tidigast journalens datum, och en motivering.");
        var vouchers = accounting.getVouchers(selected);
        var original = vouchers.stream().filter(v -> v.getNumber() == source.voucher()).findFirst().orElseThrow();
        int nextVoucher = Math.incrementExact(vouchers.stream().mapToInt(SSVoucher::getNumber).max().orElse(0));
        int journal = Math.incrementExact(new NormalizedRegisterStore(sql).autoIncrementValue(company, counter(direction)));
        var accounts = accounting.getAccounts(selected);
        var accountPlan = new SSAccountPlan();
        accountPlan.setAccounts(accounts);
        var fingerprint = new CanonicalFingerprintWriter();
        NormalizedPaymentJournalService.fingerprintVoucher(fingerprint, original);
        var ids = new java.util.HashSet<>(paymentIds(direction, source));
        var contributions = new HashMap<Key, BigDecimal>();
        var in = new ArrayList<SSInpayment>();
        var out = new ArrayList<SSOutpayment>();
        var summaries = new ArrayList<NormalizedPaymentJournalService.Payment>();
        var description = "Rättelse av betalningsjournal " + source.journal() + ": " + reason;
        if (direction == Direction.IN) {
            var store = new NormalizedInpaymentStore(sql);
            int next = store.nextInpaymentNumber(company);
            for (var item : store.listInpayments(company)) {
                if (!ids.contains(item.id())) continue;
                var p = new SSInpayment(item.payment());
                checkPayment(item.id(), p.getNumber(), p.isEntered(), p.getLocalDate(), source, p.getVoucher(), fingerprint);
                requireMatchingContribution(p.getVoucher(), item.payment().generateUncompressedVoucher(accountPlan));
                for (var row : p.getRows()) {
                    checkAllocation(direction, row.getInvoiceNr(), row.getValue(), row.getInvoiceCurrencyRate(), row.getCurrencyRate(), fingerprint);
                    row.setValue(row.getValue().negate());
                }
                if (p.getRows().isEmpty()) throw invalid("Betalningen saknar fakturarader.");
                merge(contributions, p.getVoucher());
                p.setNumber(next); next = Math.incrementExact(next);
                p.setVoucher(invert(p.getVoucher(), 0, date, description));
                p.setDifference(null); p.setLocalDate(date); p.setText(description);
                in.add(p); summaries.add(new NormalizedPaymentJournalService.Payment(item.id(), item.payment().getNumber(), item.payment().getLocalDate(), item.payment().getText()));
            }
        } else {
            var store = new NormalizedOutpaymentStore(sql);
            int next = store.nextOutpaymentNumber(company);
            for (var item : store.listOutpayments(company)) {
                if (!ids.contains(item.id())) continue;
                var p = new SSOutpayment(item.payment());
                checkPayment(item.id(), p.getNumber(), p.isEntered(), p.getLocalDate(), source, p.getVoucher(), fingerprint);
                requireMatchingContribution(p.getVoucher(), item.payment().generateUncompressedVoucher(accountPlan));
                for (var row : p.getRows()) {
                    checkAllocation(direction, row.getInvoiceNr(), row.getValue(), row.getInvoiceCurrencyRate(), row.getCurrencyRate(), fingerprint);
                    row.setValue(row.getValue().negate());
                }
                if (p.getRows().isEmpty()) throw invalid("Betalningen saknar fakturarader.");
                merge(contributions, p.getVoucher());
                p.setNumber(next); next = Math.incrementExact(next);
                p.setVoucher(invert(p.getVoucher(), 0, date, description));
                p.setDifference(null); p.setLocalDate(date); p.setText(description);
                out.add(p); summaries.add(new NormalizedPaymentJournalService.Payment(item.id(), item.payment().getNumber(), item.payment().getLocalDate(), item.payment().getText()));
            }
        }
        var ledger = new HashMap<Key, BigDecimal>();
        merge(ledger, original);
        contributions.values().removeIf(x -> x.signum() == 0);
        ledger.values().removeIf(x -> x.signum() == 0);
        if (summaries.size() != ids.size() || ledger.isEmpty() || !contributions.equals(ledger)
                || ledger.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).signum() != 0)
            throw invalid("Betalningarna stämmer inte av mot originalverifikationen.");
        var registers = new NormalizedRegisterStore(sql);
        var projects = registers.getProjects(company);
        var units = registers.getResultUnits(company);
        var reversed = invert(original, nextVoucher, date, description);
        for (var key : reversed.getRows().stream().map(row -> new Key(row.getAccountNr(), row.getProjectNr(), row.getResultUnitNr())).distinct().toList()) {
            var account = accounts.stream().filter(a -> Objects.equals(a.getNumber(), key.account())).findFirst().orElseThrow();
            if (!account.isActive() || account.isProjectRequired() && key.project() == null
                    || account.isResultUnitRequired() && key.unit() == null
                    || key.project() != null && projects.stream().noneMatch(p -> key.project().equals(p.getNumber())
                        && (!p.getConcluded() || p.getLocalConcludedDate() != null && !p.isConcluded(date)))
                    || key.unit() != null && units.stream().noneMatch(u -> key.unit().equals(u.getNumber())))
                throw invalid("Konto eller dimension kan inte användas på rättelsedatumet.");
        }
        for (var p : in) fingerprint.writeInteger(p.getNumber());
        for (var p : out) fingerprint.writeInteger(p.getNumber());
        var voucher = reversed;
        var rows = voucher.getRows().stream().map(r -> new Row(r.getAccountNr(), r.getProjectNr(), r.getResultUnitNr(), r.getDebet(), r.getCredit())).toList();
        var p = new Preview(direction, company, year, date, date, journal, nextVoucher, summaries, rows);
        return new Built(new Review(source, p, reason, fingerprint.finish()), voucher, in, out);
    }

    private List<Long> paymentIds(Direction direction, Source source) throws SQLException {
        String table = table(direction);
        var ids = new ArrayList<Long>();
        try (var q = sql.prepareStatement("SELECT " + table + "_id,journal_number,period_from,period_to FROM "
                + table + "_journal_link WHERE voucher_id=? ORDER BY " + table + "_id")) {
            q.setLong(1, source.id());
            try (var r = q.executeQuery()) {
                while (r.next()) {
                    if (r.getInt(2) != source.journal() || !source.date().equals(r.getObject(4, LocalDate.class)))
                        throw invalid("Journalens länkar är inkonsekventa.");
                    ids.add(r.getLong(1));
                }
            }
        }
        try (var q = sql.prepareStatement("SELECT 1 FROM " + table(direction == Direction.IN ? Direction.OUT : Direction.IN)
                + "_journal_link WHERE voucher_id=?")) {
            q.setLong(1, source.id());
            try (var r = q.executeQuery()) { if (r.next()) throw invalid("Journalen innehåller blandade betalningsslag."); }
        }
        return ids;
    }

    private static void checkPayment(long id, Integer number, boolean entered, LocalDate date, Source source,
            SSVoucher voucher, CanonicalFingerprintWriter fingerprint) {
        if (!entered || number == null || number <= 0 || date == null || date.isAfter(source.date()) || voucher == null)
            throw invalid("Betalningen saknar en fullständig bokförd ögonblicksbild.");
        fingerprint.writeBoundary("payment").writeLong(id).writeInteger(number).writeDate(date);
        NormalizedPaymentJournalService.fingerprintVoucher(fingerprint, voucher);
    }

    private void checkAllocation(Direction direction, Integer invoice, BigDecimal amount, BigDecimal invoiceRate,
            BigDecimal rate, CanonicalFingerprintWriter fingerprint) throws SQLException {
        if (invoice == null || amount == null || amount.signum() <= 0 || invoiceRate == null || invoiceRate.signum() <= 0
                || rate == null || rate.signum() <= 0) throw invalid("En fakturaallokering är ofullständig eller redan en rättelse.");
        String table = direction == Direction.IN ? "customer_invoice" : "supplier_invoice";
        try (var query = sql.prepareStatement("SELECT id,entered"
                + (direction == Direction.IN ? ",interest_invoiced" : "") + " FROM " + table
                + " WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) AND number=?")) {
            query.setInt(1, company); query.setInt(2, invoice);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !rows.getBoolean(2)) throw invalid("En bokförd fakturareferens saknas.");
                if (direction == Direction.IN && rows.getBoolean(3))
                    throw invalid("Fakturan har räntehistorik. Den måste hanteras före en betalningsrättelse.");
                fingerprint.writeLong(rows.getLong(1));
                if (rows.next()) throw invalid("En bokförd fakturareferens är inte entydig.");
            }
        }
        fingerprint.writeInteger(invoice).writeDecimal(amount).writeDecimal(invoiceRate).writeDecimal(rate);
    }

    private static void requireMatchingContribution(SSVoucher stored, SSVoucher regenerated) {
        var expected = new HashMap<Key, BigDecimal>();
        var actual = new HashMap<Key, BigDecimal>();
        merge(expected, stored);
        regenerated.getRows().removeIf(SSVoucherRow::isCrossed);
        merge(actual, regenerated);
        expected.values().removeIf(amount -> amount.signum() == 0);
        actual.values().removeIf(amount -> amount.signum() == 0);
        if (!expected.equals(actual)) throw invalid("Betalningens fakturarader och bokförda ögonblicksbild stämmer inte av.");
    }

    private static void merge(Map<Key, BigDecimal> values, SSVoucher voucher) {
        for (var r : voucher.getRows()) {
            if (r.getAccountNr() == null || r.isCrossed() || r.isAdded() || r.getLocalEditedDate() != null || r.getEditedSignature() != null
                    || r.getDebet() != null && r.getCredit() != null)
                throw invalid("Verifikationen innehåller rader som inte kan återföras entydigt.");
            values.merge(new Key(r.getAccountNr(), r.getProjectNr(), r.getResultUnitNr()), r.getValue(), BigDecimal::add);
        }
        values.replaceAll((key, value) -> value.stripTrailingZeros());
    }

    private static SSVoucher invert(SSVoucher original, int number, LocalDate date, String description) {
        var voucher = new SSVoucher(number, date);
        voucher.setDescription(description);
        for (var r : original.getRows()) {
            var reversed = new SSVoucherRow();
            reversed.setAccountNr(r.getAccountNr()); reversed.setProjectNr(r.getProjectNr()); reversed.setResultUnitNr(r.getResultUnitNr());
            reversed.setDebet(r.getCredit()); reversed.setCredit(r.getDebet());
            voucher.addVoucherRow(reversed);
        }
        return voucher;
    }

    private void link(long id, long target, String column) throws SQLException {
        try (var sql = this.sql.prepareStatement("UPDATE voucher SET " + column + "=? WHERE id=?"
                + " AND corrects_voucher_id IS NULL AND corrected_by_voucher_id IS NULL")) {
            sql.setLong(1, target); sql.setLong(2, id);
            if (sql.executeUpdate() != 1) throw new SQLException("Payment journal correction links changed");
        }
    }

    private static String table(Direction direction) { return switch (direction) { case IN -> "inpayment"; case OUT -> "outpayment"; }; }
    private static String counter(Direction direction) { return table(direction) + "journal"; }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
