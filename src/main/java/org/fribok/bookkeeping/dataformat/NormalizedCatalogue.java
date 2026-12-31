package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maintains scope-specific identifiers without rewriting references. */
public final class NormalizedCatalogue {
    public enum Kind {
        PROJECT("project", true), RESULT_UNIT("result_unit", true), PAYMENT_TERM("payment_term", false),
        DELIVERY_TERM("delivery_term", false), DELIVERY_WAY("delivery_way", false), UNIT("unit_definition", false);
        private final String table;
        private final boolean companyOwned;
        Kind(String table, boolean companyOwned) { this.table = table; this.companyOwned = companyOwned; }
        public boolean companyOwned() { return companyOwned; }
    }

    public record Entry(String key, String name, String description, boolean closed, LocalDate closedOn) {}
    private final Connection sql;
    private final int company;

    public NormalizedCatalogue(Connection sql, int company) { this.sql = sql; this.company = company; }

    public List<Entry> list(Kind kind) throws SQLException {
        String columns = kind.companyOwned ? "number,name,description" : "name,CAST(NULL AS VARCHAR(255)),description";
        columns += kind == Kind.PROJECT ? ",concluded,concluded_on" : ",FALSE,CAST(NULL AS DATE)";
        try (var query = sql.prepareStatement("SELECT " + columns + " FROM " + kind.table
                + (kind.companyOwned ? " WHERE company_id=(SELECT id FROM company WHERE legacy_id=?)" : "")
                + " ORDER BY 1")) {
            if (kind.companyOwned) query.setInt(1, company);
            var entries = new ArrayList<Entry>();
            try (var rows = query.executeQuery()) {
                while (rows.next()) entries.add(new Entry(rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getBoolean(4), rows.getObject(5, LocalDate.class)));
            }
            return List.copyOf(entries);
        }
    }

    /** Compares the exact reviewed row before saving or deleting. Keys are immutable. */
    public void save(Kind kind, Entry expected, Entry next) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Catalogue changes require a caller-owned serializable transaction");
        }
        Objects.requireNonNull(expected == null ? next : expected);
        var entries = list(kind);
        String key = expected == null ? next.key() : expected.key();
        if (expected != null && !entries.contains(expected)) throw invalid("Katalogposten har ändrats. Läs in den igen.");
        if (next != null) validate(kind, expected, next);
        if (expected == null && entries.stream().anyMatch(e -> e.key().equals(key))) throw invalid("Identiteten används redan.");
        if (next == null && kind.companyOwned) requireNoSnapshotReference(kind, key);
        String id = kind.companyOwned ? "number" : "name";
        String target = " WHERE " + id + "=?" + (kind.companyOwned
                ? " AND company_id=(SELECT id FROM company WHERE legacy_id=?)" : "");
        try {
            if (next == null) {
                if (kind.companyOwned) write("DELETE FROM " + kind.table + target, key, company);
                else write("DELETE FROM " + kind.table + target, key);
            } else if (expected == null) {
                if (!kind.companyOwned) write("INSERT INTO " + kind.table + "(name,description) VALUES(?,?)", key, next.description());
                else if (kind == Kind.PROJECT) write("INSERT INTO project VALUES((SELECT id FROM company WHERE legacy_id=?),?,?,?,?,?)",
                        company, key, next.name(), next.description(), next.closed(), next.closedOn());
                else write("INSERT INTO result_unit VALUES((SELECT id FROM company WHERE legacy_id=?),?,?,?)",
                        company, key, next.name(), next.description());
            } else if (kind == Kind.PROJECT) {
                write("UPDATE project SET name=?,description=?,concluded=?,concluded_on=?" + target,
                        next.name(), next.description(), next.closed(), next.closedOn(), key, company);
            } else if (kind.companyOwned) {
                write("UPDATE result_unit SET name=?,description=?" + target, next.name(), next.description(), key, company);
            } else write("UPDATE " + kind.table + " SET description=?" + target, next.description(), key);
        } catch (SQLException failure) {
            if (next == null && failure.getSQLState() != null && failure.getSQLState().startsWith("23")) throw invalid("Posten används och kan inte tas bort.");
            throw failure;
        }
    }

    private static void validate(Kind kind, Entry previous, Entry next) {
        if (next.key() == null || next.key().isBlank() || next.key().length() > 255
                || previous != null && !previous.key().equals(next.key())
                || next.name() != null && next.name().length() > 255
                || next.description() != null && next.description().length() > (kind.companyOwned ? 4096 : 1024)) {
            throw invalid("Kontrollera identitet, namn och beskrivning. Sparad identitet kan inte ändras.");
        }
        if (kind != Kind.PROJECT && (next.closed() || next.closedOn() != null)
                || kind == Kind.PROJECT && next.closed() != (next.closedOn() != null)
                && (previous == null || previous.closed() != next.closed() || !Objects.equals(previous.closedOn(), next.closedOn()))) {
            throw invalid("Ett avslutat projekt behöver ett avslutsdatum.");
        }
        if (kind == Kind.PAYMENT_TERM && previous == null) {
            try {
                int days = Integer.parseInt(next.key());
                if (days < 0 || !Integer.toString(days).equals(next.key())) throw new NumberFormatException();
            } catch (NumberFormatException invalid) { throw invalid("Betalningsvillkorets kod ska vara antal dagar (heltal, minst noll)."); }
        }
    }

    private void requireNoSnapshotReference(Kind kind, String key) throws SQLException {
        // These historical fields retain numbers without FKs. Other references are checked by the database.
        String column = kind == Kind.PROJECT ? "project_number" : "result_unit_number";
        for (String table : List.of("periodic_invoice_template_row", "periodic_invoice_instance_row", "periodic_invoice_voucher_row")) {
            try (var query = sql.prepareStatement("SELECT 1 FROM " + table + " r JOIN periodic_invoice p "
                    + "ON p.id=r.periodic_invoice_id JOIN company c ON c.id=p.company_id WHERE c.legacy_id=? AND r." + column + "=?")) {
                query.setInt(1, company);
                query.setString(2, key);
                try (var rows = query.executeQuery()) {
                    if (rows.next()) throw invalid("Posten används i sparad fakturahistorik och kan inte tas bort.");
                }
            }
        }
        rejectReference("SELECT 1 FROM voucher_row r JOIN accounting_year y ON y.id=r.accounting_year_id "
                + "JOIN company c ON c.id=y.company_id WHERE c.legacy_id=? AND r." + column + "=?", key);
        for (String parent : List.of("customer_invoice", "customer_credit_invoice", "supplier_invoice",
                "supplier_credit_invoice", "inpayment", "outpayment")) {
            String parentKey = switch (parent) {
                case "customer_invoice" -> "invoice_id";
                case "customer_credit_invoice" -> "credit_invoice_id";
                default -> parent + "_id";
            };
            rejectReference("SELECT 1 FROM " + parent + "_voucher_row r JOIN " + parent
                    + " p ON p.id=r." + parentKey + " JOIN company c ON c.id=p.company_id "
                    + "WHERE c.legacy_id=? AND r." + column + "=?", key);
        }
    }

    private void rejectReference(String statement, String key) throws SQLException {
        try (var query = sql.prepareStatement(statement)) {
            query.setInt(1, company);
            query.setString(2, key);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw invalid("Posten används i sparad bokföring och kan inte tas bort.");
            }
        }
    }

    private void write(String statement, Object... args) throws SQLException {
        try (var update = sql.prepareStatement(statement)) {
            for (int i = 0; i < args.length; i++) update.setObject(i + 1, args[i]);
            if (update.executeUpdate() != 1) throw new SQLException("Catalogue row no longer exists");
        }
    }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
