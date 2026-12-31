package org.fribok.bookkeeping.service.payment;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Allocation;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Preview;
import org.fribok.bookkeeping.service.payment.NormalizedUnbookedPaymentDeletion.Payment;

/** Edits unposted payment allocations, retaining their SQL identity, number and account snapshots. */
public final class NormalizedUnbookedPaymentEdit {
    public record Proposal(Payment source, Draft draft, Preview payment) {}
    private final Connection sql;
    private final Clock clock;
    private final int company;
    private final int year;
    private final LocalDate from;
    private final LocalDate to;
    private final Direction direction;
    private final String table;
    private final String fk;

    public NormalizedUnbookedPaymentEdit(Connection sql, Clock clock, int company, int year, LocalDate from,
            LocalDate to, Direction direction) {
        this.sql = sql;
        this.clock = clock;
        this.company = company;
        this.year = year;
        this.from = from;
        this.to = to;
        this.direction = direction;
        this.table = direction == Direction.IN ? "inpayment" : "outpayment";
        this.fk = table + "_id";
    }

    /** Converts stable, uniquely matched invoice numbers to editable SQL identities. */
    public Draft input(Payment source) throws SQLException {
        requireCurrent(source);
        var allocations = new ArrayList<Allocation>();
        for (var row : source.rows()) {
            if (row.invoice() == null || row.amount() == null) {
                throw invalid("Betalningen har en ofullständig fakturarad och kan inte redigeras här.");
            }
            var matches = direction == Direction.IN
                    ? new NormalizedInvoiceStore(sql).listInvoices(company).stream()
                            .filter(i -> Objects.equals(i.document().getNumber(), row.invoice())).map(i -> i.id()).toList()
                    : new NormalizedSupplierInvoiceStore(sql).listSupplierInvoices(company).stream()
                            .filter(i -> Objects.equals(i.document().getNumber(), row.invoice())).map(i -> i.id()).toList();
            if (matches.size() != 1) throw invalid("Betalningens fakturanummer saknas eller är inte unikt.");
            allocations.add(new Allocation(matches.getFirst(), row.amount(), row.paymentRate()));
        }
        return new Draft(direction, source.date(), source.text(), allocations);
    }

    /** Temporarily excludes the source's own reservation inside a rolled-back savepoint. */
    public Proposal preview(Payment source, Draft draft) throws SQLException {
        requireCurrent(source);
        if (draft.direction() != direction) throw invalid("Betalningens riktning kan inte ändras.");
        var savepoint = sql.setSavepoint();
        try {
            removeRows(source.id());
            var plan = new NormalizedPaymentRegistrationService(sql, clock).plan(company, year, draft);
            var fresh = plan.preview();
            var payment = new Preview(fresh.company(), fresh.year(), fresh.direction(), fresh.date(), fresh.text(),
                    source.number(), fresh.lines());
            return new Proposal(source, draft, payment);
        } finally {
            // HSQLDB releases this savepoint when rolling back to it.
            sql.rollback(savepoint);
        }
    }

    /** Rechecks exact source and preview, replaces rows atomically and leaves identity and defaults untouched. */
    public void confirm(Proposal expected) throws SQLException {
        if (!expected.equals(preview(expected.source(), expected.draft()))) {
            throw invalid("Fakturaunderlaget har ändrats. Granska betalningen igen.");
        }
        Payment source = expected.source();
        removeRows(source.id());
        try (var update = sql.prepareStatement("UPDATE " + table + " SET payment_date=?,text=? WHERE id=? AND NOT entered"
                + " AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            update.setObject(1, expected.draft().date());
            update.setString(2, expected.draft().text());
            update.setLong(3, source.id());
            update.setInt(4, company);
            if (update.executeUpdate() != 1) throw new SQLException("Payment changed before update");
        }
        try (var insert = sql.prepareStatement("INSERT INTO " + table + "_row (" + fk
                + ",row_number,invoice_number,invoice_currency_code,invoice_currency_rate,value,currency_rate) "
                + "VALUES(?,?,?,?,?,?,?)")) {
            int position = 0;
            for (var line : expected.payment().lines()) {
                insert.setLong(1, source.id());
                insert.setInt(2, position++);
                insert.setInt(3, line.invoice().number());
                insert.setString(4, line.invoice().currency());
                insert.setBigDecimal(5, line.invoice().invoiceRate());
                insert.setBigDecimal(6, line.amount());
                insert.setBigDecimal(7, line.paymentRate());
                insert.executeUpdate();
            }
        }
    }

    private void requireCurrent(Payment source) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Payment editing requires a caller-owned serializable transaction");
        }
        if (!new NormalizedUnbookedPaymentDeletion(sql, company, direction).list(from, to).contains(source)) {
            throw invalid("Betalningen har ändrats eller bokförts. Läs in den igen.");
        }
    }
    private void removeRows(long id) throws SQLException {
        try (var delete = sql.prepareStatement("DELETE FROM " + table + "_row WHERE " + fk + "=?")) {
            delete.setLong(1, id);
            delete.executeUpdate();
        }
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
