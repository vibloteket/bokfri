package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

/** Company-wide, inclusive, append-only lock history for normalized ledger writes. */
public final class NormalizedPostingPeriods {
    private NormalizedPostingPeriods() {}

    public static LocalDate lockedThrough(Connection sql, long company) throws SQLException {
        try (var query = sql.prepareStatement("SELECT MAX(locked_through) FROM posting_period_lock WHERE company_id=?")) {
            query.setLong(1, company);
            try (var rows = query.executeQuery()) {
                rows.next();
                return rows.getObject(1, LocalDate.class);
            }
        }
    }

    public static void advance(Connection sql, long company, LocalDate expected, LocalDate through,
            String actor, Clock clock) throws SQLException {
        if (through == null || actor == null || actor.isBlank() || actor.length() > 255) {
            throw new IllegalArgumentException("Specify a closing date and operator");
        }
        serialize(sql, company);
        var current = lockedThrough(sql, company);
        if (!Objects.equals(current, expected) || current != null && !through.isAfter(current)) {
            throw new SQLException("The closing date has changed or does not advance the lock");
        }
        try (var insert = sql.prepareStatement("INSERT INTO posting_period_lock VALUES(?,?,?,?)")) {
            insert.setLong(1, company);
            insert.setObject(2, through);
            insert.setObject(3, OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
            insert.setString(4, actor);
            if (insert.executeUpdate() != 1) throw new SQLException("Posting period lock not saved");
        }
    }

    public static void requireOpen(Connection sql, long year, LocalDate... dates) throws SQLException {
        Long company = null;
        try (var query = sql.prepareStatement("SELECT company_id FROM accounting_year WHERE id=?")) {
            query.setLong(1, year);
            try (var rows = query.executeQuery()) {
                if (rows.next()) company = rows.getLong(1);
            }
        }
        if (company == null) throw new SQLException("Accounting year not found");
        var through = begin(sql, company);
        if (through == null) return;
        for (var date : dates) {
            if (date == null || !date.isAfter(through)) throw new SQLException("Posting period locked through " + through);
        }
    }

    /** Refuses changes to ledger dates already covered by a posted VAT settlement. */
    static void requireUnsettled(Connection sql, long year, LocalDate... dates) throws SQLException {
        try (var tables = sql.getMetaData().getTables(null, "PUBLIC", "VAT_SETTLEMENT_POSTING", null)) {
            if (!tables.next()) return;
        }
        try (var query = sql.prepareStatement("""
                SELECT 1 FROM vat_settlement_posting WHERE accounting_year_id=?
                AND (CAST(? AS DATE) IS NULL OR (period_first<=? AND period_last>=?)) FETCH FIRST 1 ROWS ONLY
                """)) {
            query.setLong(1, year);
            for (var date : dates) {
                for (int i = 2; i <= 4; i++) query.setObject(i, date, java.sql.Types.DATE);
                try (var rows = query.executeQuery()) {
                    if (rows.next()) throw new SQLException("Voucher date belongs to a posted VAT settlement period");
                }
            }
        }
    }

    static void requireNoLock(Connection sql, long company) throws SQLException {
        if (begin(sql, company) != null) throw new SQLException("Company has a locked posting period");
    }

    private static LocalDate begin(Connection sql, long company) throws SQLException {
        // Pre-V30 compatibility commands can write only where there is no lock feature.
        try (var tables = sql.getMetaData().getTables(null, "PUBLIC", "POSTING_PERIOD_LOCK", null)) {
            if (!tables.next()) {
                try (var query = sql.prepareStatement("SELECT 1 FROM bokfri_schema_history WHERE version>=30");
                        var rows = query.executeQuery()) {
                    if (rows.next()) throw new SQLException("Posting period lock table missing from current schema");
                }
                return null;
            }
        }
        serialize(sql, company);
        return lockedThrough(sql, company);
    }

    private static void serialize(Connection sql, long company) throws SQLException {
        if (sql.getAutoCommit()) throw new SQLException("Posting period checks require a caller-owned transaction");
        // Take the same transactional write lock as the ledger writers before reading the boundary.
        try (var lock = sql.prepareStatement("UPDATE company SET name=name WHERE id=?")) {
            lock.setLong(1, company);
            if (lock.executeUpdate() != 1) throw new SQLException("Company not found");
        }
    }
}
