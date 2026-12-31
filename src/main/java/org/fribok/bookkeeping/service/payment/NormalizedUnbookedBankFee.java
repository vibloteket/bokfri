package org.fribok.bookkeeping.service.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction;
import org.fribok.bookkeeping.service.payment.NormalizedUnbookedPaymentDeletion.Payment;

/** A balanced, explicit bank-fee difference on one unposted payment. */
public final class NormalizedUnbookedBankFee {
    private static final String MARKER = "Bokfri format 3: bankavgift";
    public record Fee(int expenseAccount, int bankAccount, BigDecimal amount) {}
    public record Entry(Payment payment, Fee fee) {}
    public record Proposal(Entry source, Fee replacement) {}
    private record Loaded(boolean supported, Fee fee) {}
    private final Connection sql;
    private final int company, year;
    private final LocalDate from, to;
    private final Direction direction;
    private final String table, fk;

    public NormalizedUnbookedBankFee(Connection sql, int company, int year, LocalDate from, LocalDate to, Direction direction) {
        this.sql = sql; this.company = company; this.year = year; this.from = from; this.to = to;
        this.direction = Objects.requireNonNull(direction, "direction");
        table = direction == Direction.IN ? "inpayment" : "outpayment";
        fk = table + "_id";
    }

    /** Legacy or manually changed difference vouchers are not guessed or offered for modification. */
    public List<Entry> list() throws SQLException {
        var result = new ArrayList<Entry>();
        for (var payment : new NormalizedUnbookedPaymentDeletion(sql, company, direction).listIncludingDifferences(from, to)) {
            var loaded = loadFee(payment);
            if (loaded.supported()) result.add(new Entry(payment, loaded.fee()));
        }
        return List.copyOf(result);
    }

    /** A null replacement means remove the reviewed fee; account and amount are otherwise explicit. */
    public Proposal preview(Entry source, Integer expenseAccount, BigDecimal amount) throws SQLException {
        requireCurrent(source);
        if (expenseAccount == null && amount == null) {
            if (source.fee() == null) throw invalid("Betalningen har ingen bankavgift att ta bort.");
            return new Proposal(source, null);
        }
        if (expenseAccount == null || expenseAccount < 6000 || expenseAccount > 6999 || amount == null || amount.signum() <= 0) {
            throw invalid("Ange ett kostnadskonto 6000–6999 och en positiv bankavgift.");
        }
        try { amount = amount.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException tooPrecise) { throw invalid("Bankavgiften får inte innehålla delar av ören."); }
        Integer bank = source.payment().accounts().stream()
                .filter(a -> a.type().equals(direction == Direction.IN ? "InPayment" : "OutPayment"))
                .map(a -> a.number()).filter(Objects::nonNull).findFirst().orElse(null);
        if (bank == null || bank.equals(expenseAccount) || source.payment().accounts().stream()
                .anyMatch(a -> Objects.equals(a.number(), expenseAccount))
                || expenseAccount == 1510 || expenseAccount == 2440) {
            throw invalid("Bankkontot måste finnas och kostnadskontot får inte vara ett standard- eller reskontrakonto.");
        }
        requireAccount(bank);
        requireAccount(expenseAccount);
        BigDecimal local = BigDecimal.ZERO;
        for (var row : source.payment().rows()) {
            if (row.invoice() == null || row.amount() == null || row.amount().signum() <= 0
                    || row.paymentRate() != null && row.paymentRate().signum() <= 0) {
                throw invalid("Betalningens fakturarader är ofullständiga.");
            }
            local = local.add(row.amount().multiply(row.paymentRate() == null ? BigDecimal.ONE : row.paymentRate()));
        }
        if (amount.compareTo(local) >= 0) throw invalid("Bankavgiften måste understiga betalningens belopp i lokal valuta.");
        return new Proposal(source, new Fee(expenseAccount, bank, amount));
    }

    /** Revalidates source and account choices before replacing only the marked difference voucher. */
    public void confirm(Proposal expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Bank fee maintenance requires a caller-owned serializable transaction");
        }
        Objects.requireNonNull(expected);
        var replacement = expected.replacement();
        var fresh = preview(expected.source(), replacement == null ? null : replacement.expenseAccount(),
                replacement == null ? null : replacement.amount());
        if (replacement != null && (replacement.bankAccount() != fresh.replacement().bankAccount())) {
            throw invalid("Bankkontot har ändrats. Granska igen.");
        }
        long id = expected.source().payment().id();
        try (var rows = sql.prepareStatement("DELETE FROM " + table + "_voucher_row WHERE " + fk + "=? AND voucher_kind='difference'")) {
            rows.setLong(1, id); rows.executeUpdate();
        }
        try (var header = sql.prepareStatement("DELETE FROM " + table + "_voucher WHERE " + fk + "=? AND voucher_kind='difference'")) {
            header.setLong(1, id); header.executeUpdate();
        }
        if (replacement == null) return;
        try (var insert = sql.prepareStatement("INSERT INTO " + table + "_voucher(" + fk
                + ",voucher_kind,number,voucher_date,description) VALUES(?,'difference',0,?,?)")) {
            insert.setLong(1, id); insert.setObject(2, expected.source().payment().date()); insert.setString(3, MARKER); insert.executeUpdate();
        }
        try (var insert = sql.prepareStatement("INSERT INTO " + table + "_voucher_row(" + fk
                + ",voucher_kind,row_number,account_number,debit,credit,crossed,added) VALUES(?,'difference',?,?,?,?,FALSE,FALSE)")) {
            insert.setLong(1, id); insert.setInt(2, 0); insert.setInt(3, replacement.expenseAccount());
            insert.setBigDecimal(4, replacement.amount()); insert.setNull(5, java.sql.Types.DECIMAL); insert.executeUpdate();
            insert.setLong(1, id); insert.setInt(2, 1); insert.setInt(3, replacement.bankAccount());
            insert.setNull(4, java.sql.Types.DECIMAL); insert.setBigDecimal(5, replacement.amount()); insert.executeUpdate();
        }
    }

    private void requireCurrent(Entry source) throws SQLException {
        if (source == null || !list().contains(source)) throw invalid("Betalningen eller avgiften har ändrats. Läs in igen.");
    }

    private void requireAccount(int number) throws SQLException {
        try (var query = sql.prepareStatement("SELECT a.active,a.project_required,a.result_unit_required FROM account a "
                + "JOIN accounting_year y ON y.id=a.accounting_year_id JOIN company c ON c.id=y.company_id "
                + "WHERE c.legacy_id=? AND y.legacy_id=? AND a.number=?")) {
            query.setInt(1, company); query.setInt(2, year); query.setInt(3, number);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !rows.getBoolean(1) || rows.getBoolean(2) || rows.getBoolean(3)) {
                    throw invalid("Kontot saknas, är inaktivt eller kräver dimensioner.");
                }
            }
        }
    }

    private Loaded loadFee(Payment payment) throws SQLException {
        try (var header = sql.prepareStatement("SELECT number,voucher_date,description FROM " + table
                + "_voucher WHERE " + fk + "=? AND voucher_kind='difference'")) {
            header.setLong(1, payment.id());
            try (var rows = header.executeQuery()) {
                if (!rows.next()) return new Loaded(true, null);
                if (rows.getInt(1) != 0 || !Objects.equals(rows.getObject(2, LocalDate.class), payment.date())
                        || !MARKER.equals(rows.getString(3))) return new Loaded(false, null);
            }
        }
        try (var query = sql.prepareStatement("SELECT row_number,account_number,project_number,result_unit_number,"
                + "debit,credit,edited_at,edited_signature,crossed,added FROM " + table
                + "_voucher_row WHERE " + fk + "=? AND voucher_kind='difference' ORDER BY row_number")) {
            query.setLong(1, payment.id());
            try (var rows = query.executeQuery()) {
                if (!rows.next() || rows.getInt(1) != 0 || rows.getObject(2) == null || rows.getObject(3) != null
                        || rows.getObject(4) != null || rows.getBigDecimal(5) == null || rows.getObject(6) != null
                        || rows.getObject(7) != null || rows.getObject(8) != null || rows.getBoolean(9) || rows.getBoolean(10)) return new Loaded(false, null);
                int expense = rows.getInt(2); var amount = rows.getBigDecimal(5);
                if (!rows.next() || rows.getInt(1) != 1 || rows.getObject(2) == null || rows.getObject(3) != null
                        || rows.getObject(4) != null || rows.getObject(5) != null || rows.getBigDecimal(6) == null
                        || rows.getObject(7) != null || rows.getObject(8) != null || rows.getBoolean(9) || rows.getBoolean(10)
                        || amount.signum() <= 0 || amount.compareTo(rows.getBigDecimal(6)) != 0) return new Loaded(false, null);
                int bank = rows.getInt(2);
                if (rows.next()) return new Loaded(false, null);
                return new Loaded(true, new Fee(expense, bank, amount));
            }
        }
    }

    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
