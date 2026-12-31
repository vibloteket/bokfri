package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maintains global plan templates without mutating accounting-year copies. */
public final class NormalizedPlanCatalogueMaintenance {
    public record Row(int position, int number, String description, String sru, String vat, String report,
            boolean active, boolean projectRequired, boolean unitRequired) {}
    public record Plan(int id, String name, String baseName, String assessmentYear, String type, List<Row> accounts) {
        public Plan { accounts = List.copyOf(accounts); }
    }
    private final Connection sql;

    public NormalizedPlanCatalogueMaintenance(Connection sql) { this.sql = sql; }

    public List<Plan> list() throws SQLException {
        if (!new NormalizedAccountPlanCatalogStore(sql).isAvailable()) throw new SQLException("Kontoplanskatalogen saknas.");
        var result = new ArrayList<Plan>();
        try (var query = sql.prepareStatement("SELECT legacy_id,name,base_name,assessment_year,plan_type "
                + "FROM account_plan_catalog ORDER BY legacy_id")) {
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    int id = rows.getInt(1);
                    result.add(new Plan(id, rows.getString(2), rows.getString(3), rows.getString(4),
                            rows.getString(5), accounts(id)));
                }
            }
        }
        return List.copyOf(result);
    }

    private List<Row> accounts(int id) throws SQLException {
        var result = new ArrayList<Row>();
        try (var query = sql.prepareStatement("SELECT row_number,number,description,sru_code,vat_code,report_code,"
                + "active,project_required,result_unit_required FROM account_plan_catalog_account "
                + "WHERE plan_legacy_id=? ORDER BY row_number")) {
            query.setInt(1, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Row(rows.getInt(1), rows.getInt(2), rows.getString(3),
                        rows.getString(4), rows.getString(5), rows.getString(6), rows.getBoolean(7),
                        rows.getBoolean(8), rows.getBoolean(9)));
            }
        }
        return result;
    }

    /** Duplicates a reviewed template and all ordered account fields under a fresh identity. */
    public int copy(Plan expected, String name) throws SQLException {
        var current = requireCurrent(expected);
        requireName(name, current, null);
        int id;
        try (var query = sql.createStatement(); var rows = query.executeQuery("SELECT MAX(legacy_id) FROM account_plan_catalog")) {
            rows.next();
            id = Math.addExact(rows.getInt(1), 1);
        }
        try (var insert = sql.prepareStatement("""
                INSERT INTO account_plan_catalog(legacy_id,name,base_name,assessment_year,plan_type)
                SELECT ?,?,base_name,assessment_year,plan_type FROM account_plan_catalog WHERE legacy_id=?
                """)) {
            insert.setInt(1, id);
            insert.setString(2, name);
            insert.setInt(3, expected.id());
            if (insert.executeUpdate() != 1) throw changed();
        }
        try (var insert = sql.prepareStatement("""
                INSERT INTO account_plan_catalog_account(plan_legacy_id,row_number,number,description,sru_code,vat_code,
                    report_code,active,project_required,result_unit_required)
                SELECT ?,row_number,number,description,sru_code,vat_code,report_code,active,project_required,result_unit_required
                FROM account_plan_catalog_account WHERE plan_legacy_id=?
                """)) {
            insert.setInt(1, id);
            insert.setInt(2, expected.id());
            if (insert.executeUpdate() != expected.accounts().size()) throw new SQLException("Kontoplansraderna kunde inte kopieras.");
        }
        return id;
    }

    /** Updates only the name; identities, flags, codes and year-owned account plans remain unchanged. */
    public void rename(Plan expected, String name) throws SQLException {
        var current = requireCurrent(expected);
        requireName(name, current, expected.id());
        try (var update = sql.prepareStatement("UPDATE account_plan_catalog SET name=? WHERE legacy_id=?")) {
            update.setString(1, name);
            update.setInt(2, expected.id());
            if (update.executeUpdate() != 1) throw changed();
        }
    }

    /** Removes a reviewed global template; no selected year's copied plan is deleted. */
    public void delete(Plan expected) throws SQLException {
        requireCurrent(expected);
        try (var rows = sql.prepareStatement("DELETE FROM account_plan_catalog_account WHERE plan_legacy_id=?");
             var header = sql.prepareStatement("DELETE FROM account_plan_catalog WHERE legacy_id=?")) {
            rows.setInt(1, expected.id());
            if (rows.executeUpdate() != expected.accounts().size()) throw changed();
            header.setInt(1, expected.id());
            if (header.executeUpdate() != 1) throw changed();
        }
    }

    private List<Plan> requireCurrent(Plan expected) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Catalogue changes require a caller-owned serializable transaction");
        }
        var current = list();
        if (!current.contains(expected)) throw changed();
        return current;
    }

    private static void requireName(String name, List<Plan> plans, Integer except) {
        if (name == null || name.isBlank() || name.length() > 255) throw new IllegalArgumentException("Ange ett namn på högst 255 tecken.");
        if (plans.stream().anyMatch(plan -> Objects.equals(name, plan.name()) && !Objects.equals(plan.id(), except))) {
            throw new IllegalArgumentException("Namnet används redan i den gemensamma katalogen.");
        }
    }

    private static IllegalArgumentException changed() { return new IllegalArgumentException("Kontoplansmallen har ändrats. Läs in den igen."); }
}
