package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Selected-year account maintenance without changing postings or catalogue templates. */
public final class NormalizedAccountMaintenance {
    public record Account(long id, int number, String description, String sru, String vat, String report,
            boolean active, boolean projectRequired, boolean unitRequired) {}
    private final Connection sql;
    private final int company;
    private final int year;

    public NormalizedAccountMaintenance(Connection sql, int company, int year) {
        this.sql = sql;
        this.company = company;
        this.year = year;
    }

    public List<Account> list() throws SQLException {
        var result = new ArrayList<Account>();
        try (var query = sql.prepareStatement("""
                SELECT a.id,a.number,a.description,a.sru_code,a.vat_code,a.report_code,a.active,
                       a.project_required,a.result_unit_required
                FROM account a JOIN accounting_year y ON y.id=a.accounting_year_id
                JOIN company c ON c.id=y.company_id WHERE c.legacy_id=? AND y.legacy_id=? ORDER BY a.number
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Account(rows.getLong(1), rows.getInt(2), rows.getString(3),
                        rows.getString(4), rows.getString(5), rows.getString(6), rows.getBoolean(7),
                        rows.getBoolean(8), rows.getBoolean(9)));
            }
        }
        return List.copyOf(result);
    }

    /** Creates an account or changes its description; number and accounting codes stay unchanged. */
    public void save(Account expected, int number, String description) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Account maintenance requires a caller-owned serializable transaction");
        }
        if (number < 1000 || number > 9999 || description == null || description.isBlank() || description.length() > 1024) {
            throw new IllegalArgumentException("Ange ett fyrsiffrigt kontonummer och en beskrivning på högst 1024 tecken.");
        }
        var accounts = list();
        if (expected != null && (!accounts.contains(expected) || expected.number() != number)) {
            throw new IllegalArgumentException("Kontot har ändrats. Läs in kontoplanen igen.");
        }
        if (expected == null && accounts.stream().anyMatch(a -> a.number() == number)) {
            throw new IllegalArgumentException("Kontonumret används redan i räkenskapsåret.");
        }
        if (expected == null) {
            try (var insert = sql.prepareStatement("""
                    INSERT INTO account(accounting_year_id,number,description,active,project_required,result_unit_required)
                    SELECT y.id,?,?,TRUE,FALSE,FALSE FROM accounting_year y JOIN company c ON c.id=y.company_id
                    WHERE c.legacy_id=? AND y.legacy_id=?
                    """)) {
                insert.setInt(1, number);
                insert.setString(2, description);
                insert.setInt(3, company);
                insert.setInt(4, year);
                if (insert.executeUpdate() != 1) throw new SQLException("Selected year no longer exists");
            }
        } else {
            try (var update = sql.prepareStatement("UPDATE account SET description=? WHERE id=? AND accounting_year_id="
                    + "(SELECT y.id FROM accounting_year y JOIN company c ON c.id=y.company_id "
                    + "WHERE c.legacy_id=? AND y.legacy_id=?)")) {
                update.setString(1, description);
                update.setLong(2, expected.id());
                update.setInt(3, company);
                update.setInt(4, year);
                if (update.executeUpdate() != 1) throw new SQLException("Selected account no longer exists");
            }
        }
    }
    /**
     * Deletes only an exact reviewed account in a completely unposted year. Number-based
     * references are checked conservatively across the whole database because migrated document
     * snapshots do not all carry a reliable year. Global account-plan templates are independent.
     */
    public void delete(Account expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Account deletion requires a caller-owned serializable transaction");
        }
        try (var query = sql.prepareStatement("""
                SELECT y.id,y.starts_on FROM accounting_year y JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND y.legacy_id=?
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Selected year no longer exists");
                NormalizedPostingPeriods.requireOpen(sql, rows.getLong(1), rows.getObject(2, java.time.LocalDate.class));
            }
        }
        if (expected == null || !list().contains(expected)) {
            throw new IllegalArgumentException("Kontot har ändrats. Läs in kontoplanen igen.");
        }
        try (var query = sql.prepareStatement("""
                SELECT 1 FROM accounting_year y JOIN company c ON c.id=y.company_id
                WHERE c.legacy_id=? AND y.legacy_id=? AND (
                  y.starts_on IS NULL OR y.ends_on IS NULL
                  OR EXISTS (SELECT 1 FROM voucher v WHERE v.accounting_year_id=y.id)
                  OR EXISTS (SELECT 1 FROM vat_history_evidence e WHERE e.accounting_year_id=y.id)
                  OR EXISTS (SELECT 1 FROM accounting_year later WHERE later.company_id=y.company_id
                       AND later.id<>y.id AND (later.starts_on IS NULL OR later.ends_on IS NULL
                           OR later.ends_on>=y.starts_on))) FETCH FIRST 1 ROWS ONLY
                """)) {
            query.setInt(1, company);
            query.setInt(2, year);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("Konton kan inte tas bort från bokförda, osäkra eller historiska år.");
            }
        }
        for (String column : List.of("ACCOUNT_ID", "ACCOUNT_NUMBER")) {
            try (var columns = sql.getMetaData().getColumns(null, "PUBLIC", "%", column)) {
                while (columns.next()) {
                    String table = columns.getString("TABLE_NAME");
                    if (!table.matches("[A-Z][A-Z0-9_]*")) throw new SQLException("Unexpected table name");
                    try (var query = sql.prepareStatement("SELECT 1 FROM PUBLIC.\"" + table
                            + "\" WHERE \"" + column + "\"=? FETCH FIRST 1 ROWS ONLY")) {
                        if (column.equals("ACCOUNT_ID")) query.setLong(1, expected.id());
                        else query.setInt(1, expected.number());
                        try (var rows = query.executeQuery()) {
                            if (rows.next()) throw new IllegalArgumentException("Kontot har referenser och kan inte tas bort.");
                        }
                    }
                }
            }
        }
        // Distribution identifiers are themselves account numbers, not ACCOUNT_NUMBER columns.
        try (var query = sql.prepareStatement("SELECT 1 FROM auto_distribution WHERE number=? FETCH FIRST 1 ROWS ONLY")) {
            query.setInt(1, expected.number());
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("Kontot har referenser och kan inte tas bort.");
            }
        }
        try (var delete = sql.prepareStatement("DELETE FROM account WHERE id=? AND accounting_year_id="
                + "(SELECT y.id FROM accounting_year y JOIN company c ON c.id=y.company_id "
                + "WHERE c.legacy_id=? AND y.legacy_id=?)")) {
            delete.setLong(1, expected.id());
            delete.setInt(2, company);
            delete.setInt(3, year);
            if (delete.executeUpdate() != 1) throw new SQLException("Selected account no longer exists");
        }
    }

}
