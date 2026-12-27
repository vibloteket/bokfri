package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Company-scoped reads of stored own-report definitions, not calculations or edits. */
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

    private final Connection connection;

    /** The caller owns the connection and transaction. */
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

    private static Summary summary(ResultSet row) throws SQLException {
        return new Summary(row.getLong("id"), row.getInt("legacy_id"), row.getObject("number", Integer.class),
                row.getString("name"), row.getString("project_number"), row.getString("result_unit_number"));
    }
}
