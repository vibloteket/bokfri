package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Company-scoped maintenance of unposted accounting definitions, not ledger entries. */
public final class NormalizedAccountingDefinitions {
    public record Template(String name, String description, OffsetDateTime modified, List<TemplateRow> rows) {
        public Template { rows = List.copyOf(rows); }
    }
    public record TemplateRow(int position, Integer account, Boolean debit) {}
    public record Distribution(int number, String description, BigDecimal amount, List<DistributionRow> rows) {
        public Distribution { rows = List.copyOf(rows); }
    }
    public record DistributionRow(int position, Integer account, String description, BigDecimal percentage,
            BigDecimal debit, BigDecimal credit, String project, String resultUnit) {}

    private final Connection connection;
    private final long company;

    public NormalizedAccountingDefinitions(Connection connection, int companyLegacyId) throws SQLException {
        this.connection = connection;
        try (var query = connection.prepareStatement("SELECT id FROM company WHERE legacy_id=?")) {
            query.setInt(1, companyLegacyId);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Selected company no longer exists");
                company = rows.getLong(1);
            }
        }
    }

    public List<Template> templates() throws SQLException {
        var result = new ArrayList<Template>();
        try (var query = connection.prepareStatement("SELECT name,description,modified_at FROM voucher_template "
                + "WHERE company_id=? ORDER BY name")) {
            query.setLong(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Template(rows.getString(1), rows.getString(2),
                        rows.getObject(3, OffsetDateTime.class), templateRows(rows.getString(1))));
            }
        }
        return List.copyOf(result);
    }

    private List<TemplateRow> templateRows(String name) throws SQLException {
        var result = new ArrayList<TemplateRow>();
        try (var query = connection.prepareStatement("SELECT row_number,account_number,debit FROM voucher_template_row "
                + "WHERE company_id=? AND template_name=? ORDER BY row_number")) {
            query.setLong(1, company);
            query.setString(2, name);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new TemplateRow(rows.getInt(1), rows.getObject(2, Integer.class),
                        rows.getObject(3, Boolean.class)));
            }
        }
        return result;
    }

    public List<Distribution> distributions() throws SQLException {
        var result = new ArrayList<Distribution>();
        try (var query = connection.prepareStatement("SELECT number,description,amount FROM auto_distribution "
                + "WHERE company_id=? ORDER BY number")) {
            query.setLong(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Distribution(rows.getInt(1), rows.getString(2),
                        rows.getBigDecimal(3), distributionRows(rows.getInt(1))));
            }
        }
        return List.copyOf(result);
    }

    private List<DistributionRow> distributionRows(int number) throws SQLException {
        var result = new ArrayList<DistributionRow>();
        try (var query = connection.prepareStatement("SELECT row_number,account_number,description,percentage,debit,"
                + "credit,project_number,result_unit_number FROM auto_distribution_row WHERE company_id=? "
                + "AND distribution_number=? ORDER BY row_number")) {
            query.setLong(1, company);
            query.setInt(2, number);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new DistributionRow(rows.getInt(1), rows.getObject(2, Integer.class),
                        rows.getString(3), rows.getBigDecimal(4), rows.getBigDecimal(5), rows.getBigDecimal(6),
                        rows.getString(7), rows.getString(8)));
            }
        }
        return result;
    }

    /** Inserts, replaces or deletes one exact definition; the caller owns the transaction. */
    public void saveTemplate(Template expected, Template draft) throws SQLException {
        requireTransaction();
        Objects.requireNonNull(expected == null ? draft : expected);
        var current = templates();
        if (expected != null && !current.contains(expected)) throw stale();
        if (draft != null) {
            validateTemplate(draft);
            if (current.stream().anyMatch(t -> t.name().equals(draft.name()) && !t.equals(expected))) {
                throw invalid("Mallnamnet används redan.");
            }
        }
        if (expected != null) {
            write("DELETE FROM voucher_template_row WHERE company_id=? AND template_name=?", expected.name());
            write("DELETE FROM voucher_template WHERE company_id=? AND name=?", expected.name());
        }
        if (draft != null) {
            write("INSERT INTO voucher_template(company_id,name,description,modified_at) VALUES(?,?,?,?)",
                    draft.name(), draft.description(), draft.modified());
            for (var row : draft.rows()) write("INSERT INTO voucher_template_row "
                    + "(company_id,template_name,row_number,account_number,debit) VALUES(?,?,?,?,?)",
                    draft.name(), row.position(), row.account(), row.debit());
        }
    }

    public static void validateTemplate(Template draft) {
        if (draft.name() == null || draft.name().isBlank() || draft.name().length() > 255
                || draft.rows().isEmpty()) throw invalid("Ange mallnamn och minst en rad.");
    }

    /** Inserts, replaces or deletes a distribution without applying it to any voucher. */
    public void saveDistribution(Distribution expected, Distribution draft) throws SQLException {
        requireTransaction();
        Objects.requireNonNull(expected == null ? draft : expected);
        var current = distributions();
        if (expected != null && !current.contains(expected)) throw stale();
        if (draft != null) {
            if (draft.number() <= 0 || draft.rows().isEmpty()) throw invalid("Ange nummer och minst en rad.");
            if (current.stream().anyMatch(d -> d.number() == draft.number() && !d.equals(expected))) {
                throw invalid("Automatkonteringens nummer används redan.");
            }
            exact(draft.amount());
            for (var row : draft.rows()) {
                exact(row.percentage());
                exact(row.debit());
                exact(row.credit());
            }
        }
        if (expected != null) {
            write("DELETE FROM auto_distribution_row WHERE company_id=? AND distribution_number=?", expected.number());
            write("DELETE FROM auto_distribution WHERE company_id=? AND number=?", expected.number());
        }
        if (draft != null) {
            write("INSERT INTO auto_distribution(company_id,number,description,amount) VALUES(?,?,?,?)",
                    draft.number(), draft.description(), draft.amount());
            for (var row : draft.rows()) write("INSERT INTO auto_distribution_row "
                    + "(company_id,distribution_number,row_number,account_number,description,percentage,debit,credit,"
                    + "project_number,result_unit_number) VALUES(?,?,?,?,?,?,?,?,?,?)", draft.number(), row.position(),
                    row.account(), row.description(), row.percentage(), row.debit(), row.credit(), row.project(), row.resultUnit());
        }
    }

    private void write(String sql, Object... fields) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, company);
            for (int i = 0; i < fields.length; i++) statement.setObject(i + 2, fields[i]);
            statement.executeUpdate();
        }
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Accounting definitions require a caller-owned serializable transaction");
        }
    }

    private static void exact(BigDecimal value) {
        if (value == null) return;
        var exact = value.stripTrailingZeros();
        if (exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) throw invalid("Beloppet ryms inte exakt.");
    }

    private static IllegalArgumentException stale() { return invalid("Underlaget har ändrats. Läs in det igen."); }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
