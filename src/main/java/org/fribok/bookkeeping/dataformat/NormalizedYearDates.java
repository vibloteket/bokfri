package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;

/** Guarded date expansion for the latest unposted accounting year. */
public final class NormalizedYearDates {
    private final Connection connection;
    private final int company;
    private final int year;
    private final LocalDate originalFrom;
    private final LocalDate originalTo;

    public NormalizedYearDates(Connection connection, int company, int year, LocalDate originalFrom, LocalDate originalTo) {
        this.connection = connection;
        this.company = company;
        this.year = year;
        this.originalFrom = originalFrom;
        this.originalTo = originalTo;
    }

    /** Validates against all current year boundaries and year-owned evidence; no writes. */
    public long validate(LocalDate from, LocalDate to) throws SQLException {
        if (originalFrom == null || originalTo == null || originalTo.isBefore(originalFrom)
                || from == null || to == null || from.isAfter(originalFrom) || to.isBefore(originalTo)
                || from.isAfter(to) || from.equals(originalFrom) && to.equals(originalTo)) {
            throw new IllegalArgumentException("Ange en utökning av det befintliga räkenskapsåret; förkortning är inte tillåten.");
        }
        long id;
        long companyRow;
        try (var query = connection.prepareStatement("""
                SELECT y.id,y.starts_on,y.ends_on,c.id FROM accounting_year y
                JOIN company c ON c.id=y.company_id WHERE c.legacy_id=? AND y.legacy_id=?
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !originalFrom.equals(rows.getObject(2, LocalDate.class))
                        || !originalTo.equals(rows.getObject(3, LocalDate.class))) {
                    throw new IllegalArgumentException("Räkenskapsåret har ändrats. Välj det igen.");
                }
                id = rows.getLong(1);
                companyRow = rows.getLong(4);
            }
        }
        var locked = NormalizedPostingPeriods.lockedThrough(connection, companyRow);
        if (locked != null && !from.isAfter(locked)) {
            throw new IllegalArgumentException("Året berör en låst bokföringsperiod.");
        }
        try (var query = connection.prepareStatement("""
                SELECT y.starts_on,y.ends_on FROM accounting_year y JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND y.id<>?
                """)) {
            query.setInt(1, company);
            query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var first = rows.getObject(1, LocalDate.class);
                    var last = rows.getObject(2, LocalDate.class);
                    if (first == null || last == null || !last.isBefore(originalFrom)) {
                        throw new IllegalArgumentException("Endast det senaste entydiga året kan ändras.");
                    }
                    if (!last.isBefore(from)) throw new IllegalArgumentException("De nya datumen överlappar ett annat år.");
                }
            }
        }
        for (String table : new String[] {"voucher", "opening_balance", "budget_entry", "vat_history_evidence"}) {
            try (var query = connection.prepareStatement("SELECT 1 FROM " + table
                    + " WHERE accounting_year_id=? FETCH FIRST 1 ROWS ONLY")) {
                query.setLong(1, id);
                try (var rows = query.executeQuery()) {
                    if (rows.next()) throw new IllegalArgumentException("Året har bokföring, budget, ingående balans eller momsevidens och kan inte ändras.");
                }
            }
        }
        return id;
    }

    /** Revalidates, then changes only the two dates in the caller's serializable transaction. */
    public void expand(LocalDate from, LocalDate to) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Year changes require a caller-owned serializable transaction");
        }
        long id = validate(from, to);
        NormalizedPostingPeriods.requireOpen(connection, id, from);
        validate(from, to);
        try (var update = connection.prepareStatement("UPDATE accounting_year SET starts_on=?,ends_on=? "
                + "WHERE id=? AND starts_on=? AND ends_on=?")) {
            update.setObject(1, from);
            update.setObject(2, to);
            update.setLong(3, id);
            update.setObject(4, originalFrom);
            update.setObject(5, originalTo);
            if (update.executeUpdate() != 1) throw new SQLException("Accounting year changed");
        }
    }
}
