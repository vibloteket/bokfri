package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Company-scoped persistence of own-report definitions, separate from calculations. */
public final class NormalizedOwnReportStore {
    public record Summary(long id, int legacyId, Integer number, String name,
                          String projectNumber, String resultUnitNumber) {}

    public record Definition(Summary summary, List<Heading> headings) {
        public Definition { headings = List.copyOf(headings); }
    }

    public record Heading(int ordinal, String type, String text, List<AccountRow> accounts) {
        public Heading { accounts = List.copyOf(accounts); }
    }

    public record AccountRow(int ordinal, Integer accountNumber, String description, String sruCode,
                             String vatCode, String reportCode, Boolean active, Boolean projectRequired,
                             Boolean resultUnitRequired, List<Budget> budgets) {
        public AccountRow { budgets = List.copyOf(budgets); }
    }

    public record Budget(LocalDate start, LocalDate end, BigDecimal amount) {}

    /** Editable fields; storage identity and report number are not part of an edit. */
    public record Draft(String name, String projectNumber, String resultUnitNumber, List<Heading> headings) {
        public Draft { headings = List.copyOf(headings); }
    }

    private final Connection connection;

    /** The caller owns the connection and transaction. Writes require serializable isolation. */
    public NormalizedOwnReportStore(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public List<Summary> list(int companyId) throws SQLException {
        var summaries = new ArrayList<Summary>();
        try (var query = connection.prepareStatement("""
                SELECT r.id,r.legacy_id,r.number,r.name,r.project_number,r.result_unit_number
                FROM own_report r JOIN company c ON c.id=r.company_id
                WHERE c.legacy_id=? ORDER BY r.id
                """)) {
            query.setInt(1, companyId);
            try (var rows = query.executeQuery()) {
                while (rows.next()) summaries.add(summary(rows));
            }
        }
        return List.copyOf(summaries);
    }

    /** Uses the SQL report identity, never the potentially duplicate or null report number. */
    public Optional<Definition> find(int companyId, long id) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT r.id,r.legacy_id,r.number,r.name,r.project_number,r.result_unit_number,
                       h.row_number AS heading_ordinal,h.heading_type,h.heading,
                       a.row_number AS account_ordinal,a.account_number,a.description,
                       a.sru_code,a.vat_code,a.report_code,a.active,a.project_required,a.result_unit_required,
                       b.period_start,b.period_end,b.amount
                FROM own_report r JOIN company c ON c.id=r.company_id
                LEFT JOIN own_report_heading h ON h.own_report_id=r.id
                LEFT JOIN own_report_account_row a ON a.own_report_id=h.own_report_id
                     AND a.heading_row_number=h.row_number
                LEFT JOIN own_report_account_budget b ON b.own_report_id=a.own_report_id
                     AND b.heading_row_number=a.heading_row_number AND b.account_row_number=a.row_number
                WHERE c.legacy_id=? AND r.id=?
                ORDER BY h.row_number,a.row_number,b.period_start
                """)) {
            query.setInt(1, companyId);
            query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                Summary summary = summary(rows);
                var headings = new ArrayList<Heading>();
                do {
                    Integer headingOrdinal = rows.getObject("heading_ordinal", Integer.class);
                    if (headingOrdinal == null) break;
                    String type = rows.getString("heading_type");
                    String text = rows.getString("heading");
                    var accounts = new ArrayList<AccountRow>();
                    boolean more;
                    do {
                        Integer accountOrdinal = rows.getObject("account_ordinal", Integer.class);
                        if (accountOrdinal == null) {
                            more = rows.next();
                            break;
                        }
                        Integer number = rows.getObject("account_number", Integer.class);
                        String description = rows.getString("description");
                        String sru = rows.getString("sru_code");
                        String vat = rows.getString("vat_code");
                        String reportCode = rows.getString("report_code");
                        Boolean active = rows.getObject("active", Boolean.class);
                        Boolean projectRequired = rows.getObject("project_required", Boolean.class);
                        Boolean resultUnitRequired = rows.getObject("result_unit_required", Boolean.class);
                        var budgets = new ArrayList<Budget>();
                        do {
                            LocalDate start = rows.getObject("period_start", LocalDate.class);
                            if (start != null) {
                                budgets.add(new Budget(start, rows.getObject("period_end", LocalDate.class),
                                        rows.getBigDecimal("amount")));
                            }
                            more = rows.next();
                        } while (more && headingOrdinal.equals(rows.getObject("heading_ordinal", Integer.class))
                                && accountOrdinal.equals(rows.getObject("account_ordinal", Integer.class)));
                        accounts.add(new AccountRow(accountOrdinal, number, description, sru, vat, reportCode,
                                active, projectRequired, resultUnitRequired, budgets));
                    } while (more && headingOrdinal.equals(rows.getObject("heading_ordinal", Integer.class)));
                    headings.add(new Heading(headingOrdinal, type, text, accounts));
                    if (!more) break;
                } while (true);
                return Optional.of(new Definition(summary, headings));
            }
        }
    }

    /** Creates a definition with a new SQL identity and a number matching its migration ID. */
    public Definition create(int companyId, Draft draft) throws SQLException {
        return write(() -> {
            int number;
            try (var query = connection.createStatement();
                 var rows = query.executeQuery("SELECT COALESCE(MAX(legacy_id), -1) FROM own_report")) {
                rows.next();
                int maximum = rows.getInt(1);
                if (maximum == Integer.MAX_VALUE) throw new SQLException("Own-report numbering is exhausted");
                number = maximum + 1;
            }
            long id;
            try (var insert = connection.prepareStatement("""
                    INSERT INTO own_report (legacy_id,company_id,number,name,project_number,result_unit_number)
                    SELECT ?,id,?,?,?,? FROM company WHERE legacy_id=?
                    """, Statement.RETURN_GENERATED_KEYS)) {
                insert.setInt(1, number);
                insert.setInt(2, number);
                insert.setString(3, draft.name());
                insert.setString(4, draft.projectNumber());
                insert.setString(5, draft.resultUnitNumber());
                insert.setInt(6, companyId);
                if (insert.executeUpdate() != 1) throw new SQLException("No company has ID " + companyId);
                try (var keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("Missing generated own-report identity");
                    id = keys.getLong(1);
                }
            }
            insertRows(id, draft);
            return persisted(companyId, id);
        });
    }

    /** Replaces a definition only if the full, company-scoped read snapshot still matches. */
    public Definition replace(int companyId, Definition expected, Draft draft) throws SQLException {
        return write(() -> {
            long id = requireCurrent(companyId, expected);
            try (var update = connection.prepareStatement("""
                    UPDATE own_report SET name=?,project_number=?,result_unit_number=?
                    WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                    """)) {
                update.setString(1, draft.name());
                update.setString(2, draft.projectNumber());
                update.setString(3, draft.resultUnitNumber());
                update.setLong(4, id);
                update.setInt(5, companyId);
                if (update.executeUpdate() != 1) throw changed();
            }
            deleteRows(id);
            insertRows(id, draft);
            return persisted(companyId, id);
        });
    }

    /** Changes only the name, after comparing the full scoped definition. */
    public Definition rename(int companyId, Definition expected, String name) throws SQLException {
        if (name == null || name.isBlank() || name.length() > 255) {
            throw new IllegalArgumentException("Own-report name must contain 1–255 characters and not be blank");
        }
        return write(() -> {
            long id = requireCurrent(companyId, expected);
            try (var update = connection.prepareStatement("""
                    UPDATE own_report SET name=?
                    WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                    """)) {
                update.setString(1, name);
                update.setLong(2, id);
                update.setInt(3, companyId);
                if (update.executeUpdate() != 1) throw changed();
            }
            return persisted(companyId, id);
        });
    }

    /** Deletes a definition and its children only if the full scoped snapshot still matches. */
    public void delete(int companyId, Definition expected) throws SQLException {
        write(() -> {
            long id = requireCurrent(companyId, expected);
            deleteRows(id);
            try (var delete = connection.prepareStatement("""
                    DELETE FROM own_report WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                    """)) {
                delete.setLong(1, id);
                delete.setInt(2, companyId);
                if (delete.executeUpdate() != 1) throw changed();
            }
            return null;
        });
    }

    private long requireCurrent(int companyId, Definition expected) throws SQLException {
        long id = expected.summary().id();
        if (!expected.equals(find(companyId, id).orElse(null))) throw changed();
        return id;
    }

    private Definition persisted(int companyId, long id) throws SQLException {
        return find(companyId, id).orElseThrow(NormalizedOwnReportStore::changed);
    }

    private static SQLException changed() {
        return new SQLException("Own report no longer matches the selected company and definition");
    }

    private void deleteRows(long id) throws SQLException {
        for (String table : List.of("own_report_account_budget", "own_report_account_row", "own_report_heading")) {
            execute("DELETE FROM " + table + " WHERE own_report_id=?", id);
        }
    }

    private void insertRows(long id, Draft draft) throws SQLException {
        for (var heading : draft.headings()) {
            execute("INSERT INTO own_report_heading (own_report_id,row_number,heading_type,heading) VALUES (?,?,?,?)",
                    id, heading.ordinal(), heading.type(), heading.text());
            for (var account : heading.accounts()) {
                execute("""
                        INSERT INTO own_report_account_row (own_report_id,heading_row_number,row_number,account_number,
                            description,sru_code,vat_code,report_code,active,project_required,result_unit_required)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?)
                        """,
                        id, heading.ordinal(), account.ordinal(), account.accountNumber(), account.description(),
                        account.sruCode(), account.vatCode(), account.reportCode(), account.active(),
                        account.projectRequired(), account.resultUnitRequired());
                for (var budget : account.budgets()) {
                    BigDecimal amount = budget.amount();
                    if (amount != null) {
                        var exact = amount.stripTrailingZeros();
                        if (exact.scale() > CanonicalValues.DECIMAL_SCALE
                                || (long) exact.precision() - exact.scale() > 100 - CanonicalValues.DECIMAL_SCALE) {
                            throw new SQLException("Own-report budget exceeds supported precision");
                        }
                    }
                    execute("""
                            INSERT INTO own_report_account_budget (own_report_id,heading_row_number,account_row_number,
                                period_start,period_end,amount) VALUES (?,?,?,?,?,?)
                            """,
                            id, heading.ordinal(), account.ordinal(), budget.start(), budget.end(), amount);
                }
            }
        }
    }

    private void execute(String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            statement.executeUpdate();
        }
    }

    private <T> T write(Write<T> operation) throws SQLException {
        if (connection.getAutoCommit()
                || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Own-report edits require a caller-owned serializable transaction");
        }
        var savepoint = connection.setSavepoint();
        try {
            T result = operation.run();
            connection.releaseSavepoint(savepoint);
            return result;
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.rollback(savepoint);
            } catch (SQLException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            throw failure;
        }
    }

    @FunctionalInterface
    private interface Write<T> {
        T run() throws SQLException;
    }

    private static Summary summary(ResultSet row) throws SQLException {
        return new Summary(row.getLong("id"), row.getInt("legacy_id"), row.getObject("number", Integer.class),
                row.getString("name"), row.getString("project_number"), row.getString("result_unit_number"));
    }
}
