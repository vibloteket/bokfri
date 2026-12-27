package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Read-only projection of stored periodic installments, without legacy defaults or JDBC. */
public final class NormalizedPeriodicInvoiceStore {
    public record Pending(long periodicId, int ordinal, Integer seriesNumber, int installmentNumber,
                          LocalDate scheduledDate, String customerNumber, String customerName) {}

    private final Connection connection;

    public NormalizedPeriodicInvoiceStore(Connection connection) {
        this.connection = Objects.requireNonNull(connection);
    }

    /**
     * Lists uniquely identified, explicitly unadded installments due through the supplied date.
     * Indeterminate historical state is preserved, not reinterpreted as permission to generate.
     * The caller owns the read transaction; this projection does not authorize or perform writes.
     */
    public List<Pending> pending(int companyId, LocalDate through) throws SQLException {
        Objects.requireNonNull(through, "through");
        PeriodicInvoiceSnapshots.requireCompleteSnapshots(connection);
        var result = new ArrayList<Pending>();
        try (var query = connection.prepareStatement("""
                SELECT p.id, i.row_number, p.number, i.invoice_number, i.invoice_date,
                       i.customer_number, i.customer_name
                FROM periodic_invoice p
                JOIN company c ON c.id=p.company_id
                JOIN periodic_invoice_instance i ON i.periodic_invoice_id=p.id
                JOIN periodic_invoice_added_state s ON s.periodic_invoice_id=p.id
                     AND s.invoice_number=i.invoice_number
                WHERE c.legacy_id=? AND i.invoice_date<=? AND i.added=FALSE AND s.added=FALSE
                  AND NOT EXISTS (SELECT 1 FROM periodic_invoice_instance other
                      WHERE other.periodic_invoice_id=p.id AND other.invoice_number=i.invoice_number
                        AND other.row_number<>i.row_number)
                ORDER BY p.id, i.row_number
                """)) {
            query.setInt(1, companyId);
            query.setObject(2, through);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    result.add(new Pending(rows.getLong(1), rows.getInt(2),
                            rows.getObject(3, Integer.class), rows.getInt(4),
                            rows.getObject(5, LocalDate.class), rows.getString(6), rows.getString(7)));
                }
            }
        }
        return List.copyOf(result);
    }
}
