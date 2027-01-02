package org.fribok.bookkeeping.application;

import java.sql.Connection;
import java.sql.SQLException;

/** Company-wide numbering floors used by the nine document sequences. */
public enum DocumentSequence {
    INVOICE("invoice", "customer_invoice"), ORDER("order", "customer_order"), TENDER("tender", "tender"),
    OUTPAYMENT("outpayment", "outpayment"), SUPPLIER_CREDIT("suppliercreditinvoice", "supplier_credit_invoice"),
    SUPPLIER_INVOICE("supplierinvoice", "supplier_invoice"), INPAYMENT("inpayment", "inpayment"),
    CREDIT("creditinvoice", "customer_credit_invoice"), PURCHASE_ORDER("purchaseorder", "purchase_order");

    private final String key;
    private final String table;

    DocumentSequence(String key, String table) {
        this.key = key;
        this.table = table;
    }

    public String key() { return key; }

    int floor(Connection connection, int company) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT COALESCE(a.counter_value,0), COALESCE((SELECT MAX(d.number) FROM %s d WHERE d.company_id=c.id),0)
                FROM company c LEFT JOIN company_auto_increment a ON a.company_id=c.id AND a.counter_name=?
                WHERE c.legacy_id=?
                """.formatted(table))) {
            query.setString(1, key);
            query.setInt(2, company);
            try (var row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Selected company no longer exists");
                return Math.max(0, Math.max(row.getInt(1), row.getInt(2)));
            }
        }
    }

    void raise(Connection connection, int company, int floor) throws SQLException {
        try (var statement = connection.prepareStatement("""
                MERGE INTO company_auto_increment a
                USING (SELECT id, CAST(? AS VARCHAR(255)) AS k, CAST(? AS INTEGER) AS n FROM company WHERE legacy_id=?) c
                ON a.company_id=c.id AND a.counter_name=c.k
                WHEN MATCHED THEN UPDATE SET counter_value=c.n
                WHEN NOT MATCHED THEN INSERT (company_id,counter_name,counter_value) VALUES(c.id,c.k,c.n)
                """)) {
            statement.setString(1, key);
            statement.setInt(2, floor);
            statement.setInt(3, company);
            if (statement.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
        }
    }
}
