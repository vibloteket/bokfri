package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import se.swedsoft.bookkeeping.data.SSNewCompany;

/** Stored preferences, not historic declaration approvals or posted data. */
record CompanyDeclarationMetadata(String legalForm, String manualType, boolean recommended,
        Map<String, String> choices) {
    CompanyDeclarationMetadata {
        choices = Collections.unmodifiableMap(new TreeMap<>(choices));
    }

    static CompanyDeclarationMetadata from(SSNewCompany company) {
        return new CompanyDeclarationMetadata(company.getLegalForm(), company.getStoredDeclarationType(),
                company.isUsingRecommendedDeclarationType(), company.getSruReportChoices());
    }

    static boolean available(Connection connection) throws SQLException {
        try (var columns = connection.getMetaData().getColumns(null, "PUBLIC", "COMPANY", "RECOMMENDED_DECLARATION")) {
            while (columns.next()) {
                if ("RECOMMENDED_DECLARATION".equals(columns.getString("COLUMN_NAME"))) return true;
            }
            return false;
        }
    }

    void requireEmpty() throws SQLException {
        if (legalForm != null || manualType != null || recommended || !choices.isEmpty()) {
            throw new SQLException("Company declaration metadata requires normalized schema V33");
        }
    }

    void apply(SSNewCompany company) {
        company.setLegalForm(legalForm);
        company.setDeclarationType(manualType);
        company.setUseRecommendedDeclarationType(recommended);
        company.setSruReportChoices(choices);
    }

    static CompanyDeclarationMetadata read(Connection connection, int company) throws SQLException {
        var choices = new TreeMap<String, String>();
        try (var query = connection.prepareStatement("""
                SELECT s.choice_key,s.choice_value FROM company_sru_choice s JOIN company c ON c.id=s.company_id
                WHERE c.legacy_id=?
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) choices.put(rows.getString(1), rows.getString(2));
            }
        }
        try (var query = connection.prepareStatement(
                "SELECT legal_form,declaration_type,recommended_declaration FROM company WHERE legacy_id=?")) {
            query.setInt(1, company);
            try (var row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Company no longer exists");
                return new CompanyDeclarationMetadata(row.getString(1), row.getString(2), row.getBoolean(3), choices);
            }
        }
    }

    void save(Connection connection, int company) throws SQLException {
        try (var update = connection.prepareStatement(
                "UPDATE company SET legal_form=?,declaration_type=?,recommended_declaration=? WHERE legacy_id=?")) {
            update.setString(1, legalForm);
            update.setString(2, manualType);
            update.setBoolean(3, recommended);
            update.setInt(4, company);
            if (update.executeUpdate() != 1) throw new SQLException("Company no longer exists");
        }
        try (var delete = connection.prepareStatement(
                "DELETE FROM company_sru_choice WHERE company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            delete.setInt(1, company);
            delete.executeUpdate();
        }
        try (var insert = connection.prepareStatement("""
                INSERT INTO company_sru_choice(company_id,choice_key,choice_value)
                SELECT id,?,? FROM company WHERE legacy_id=?
                """)) {
            for (var entry : choices.entrySet()) {
                insert.setString(1, entry.getKey());
                insert.setString(2, entry.getValue());
                insert.setInt(3, company);
                if (insert.executeUpdate() != 1) throw new SQLException("Company no longer exists");
            }
        }
    }
}
