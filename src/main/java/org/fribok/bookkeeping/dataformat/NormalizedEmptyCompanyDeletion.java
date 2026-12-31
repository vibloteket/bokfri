package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.util.HexFormat;
import java.util.Objects;

/** Narrow deletion of a truly empty company. No child records are ever deleted by this service. */
public final class NormalizedEmptyCompanyDeletion {
    /** Immutable display data; the private fingerprint also binds every company setting. */
    public static final class Plan {
        private final long row;
        private final int company;
        private final String name, corporateId, vatNumber, fingerprint;
        private Plan(long row, int company, String name, String corporateId, String vatNumber, String fingerprint) {
            this.row = row; this.company = company; this.name = name;
            this.corporateId = corporateId; this.vatNumber = vatNumber; this.fingerprint = fingerprint;
        }
        public int company() { return company; }
        public String name() { return name; }
        public String corporateId() { return corporateId; }
        public String vatNumber() { return vatNumber; }
        private boolean same(Plan other) {
            return row == other.row && company == other.company && Objects.equals(fingerprint, other.fingerprint);
        }
    }
    private final Connection sql;
    public NormalizedEmptyCompanyDeletion(Connection sql) { this.sql = Objects.requireNonNull(sql); }

    /** Read-only review. Any company-owned row, even a default or future table, blocks deletion. */
    public Plan preview(int company) throws SQLException {
        transaction();
        long row;
        String name, corporateId, vatNumber, fingerprint;
        try (var query = sql.prepareStatement("SELECT * FROM company WHERE legacy_id=?")) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Företaget finns inte längre.");
                row = rows.getLong("id");
                name = rows.getString("name");
                corporateId = rows.getString("corporate_id");
                vatNumber = rows.getString("vat_number");
                var writer = new CanonicalFingerprintWriter().writeBoundary("company");
                var meta = rows.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    writer.writeString(meta.getColumnName(i));
                    int type = meta.getColumnType(i);
                    switch (type) {
                        case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> {
                            byte[] bytes = rows.getBytes(i);
                            writer.writeString(bytes == null ? null : HexFormat.of().formatHex(bytes));
                        }
                        case Types.CHAR, Types.VARCHAR, Types.LONGVARCHAR, Types.NCHAR, Types.NVARCHAR,
                                Types.LONGNVARCHAR, Types.CLOB, Types.NCLOB, Types.TINYINT,
                                Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.NUMERIC, Types.DECIMAL,
                                Types.REAL, Types.FLOAT, Types.DOUBLE, Types.BIT, Types.BOOLEAN,
                                Types.DATE, Types.TIME, Types.TIME_WITH_TIMEZONE, Types.TIMESTAMP,
                                Types.TIMESTAMP_WITH_TIMEZONE -> writer.writeString(rows.getString(i));
                        default -> throw new SQLException("Unsupported company column type; deletion refused");
                    }
                }
                fingerprint = writer.finish();
                if (rows.next()) throw new SQLException("Tvetydig företagsidentitet.");
            }
        }
        // Unlike general company deletion, do not clean child tables. Discover future company-owned
        // tables too; unknown rows fail closed even when their foreign keys were not declared.
        try (var columns = sql.getMetaData().getColumns(null, "PUBLIC", "%", "COMPANY_ID")) {
            while (columns.next()) {
                // Metadata column patterns treat '_' as a wildcard: inspect exact matches only.
                if (!"COMPANY_ID".equals(columns.getString("COLUMN_NAME"))) continue;
                String table = columns.getString("TABLE_NAME");
                if (table == null || !table.matches("[A-Z][A-Z0-9_]*")) throw new SQLException("Unexpected table name");
                try (var query = sql.prepareStatement("SELECT 1 FROM PUBLIC.\"" + table
                        + "\" WHERE company_id=? FETCH FIRST 1 ROWS ONLY")) {
                    query.setLong(1, row);
                    try (var records = query.executeQuery()) {
                        if (records.next()) throw new IllegalArgumentException(
                                "Företaget har år, register, inställningar eller historik och kan inte tas bort här.");
                    }
                }
            }
        }
        return new Plan(row, company, name, corporateId, vatNumber, fingerprint);
    }

    /** Rechecks full company settings and the absence of all company-owned rows before deletion. */
    public void confirm(Plan expected) throws SQLException {
        Objects.requireNonNull(expected, "reviewed company");
        if (!expected.same(preview(expected.company))) {
            throw new IllegalArgumentException("Företaget har ändrats. Granska igen.");
        }
        try (var delete = sql.prepareStatement("DELETE FROM company WHERE id=? AND legacy_id=?")) {
            delete.setLong(1, expected.row); delete.setInt(2, expected.company);
            if (delete.executeUpdate() != 1) throw new SQLException("Företaget har ändrats.");
        }
    }
    private void transaction() throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Company deletion requires a caller-owned serializable transaction");
        }
    }
}
