package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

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
}
