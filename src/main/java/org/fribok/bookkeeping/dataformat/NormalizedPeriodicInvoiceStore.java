package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Company-scoped periodic invoice operations without legacy defaults or JDBC. */
public final class NormalizedPeriodicInvoiceStore {
    public record Series(long id, Integer number, LocalDate startDate, Integer count, Integer periodMonths,
                         String description, boolean templatePresent) {}
    public record Pending(long periodicId, int ordinal, Integer seriesNumber, int installmentNumber,
                          LocalDate scheduledDate, String customerNumber, String customerName) {}

    private final Connection connection;

    public NormalizedPeriodicInvoiceStore(Connection connection) {
        this.connection = Objects.requireNonNull(connection);
    }

    /** Lists series by stable SQL identity, retaining nullable and duplicate business numbers. */
    public List<Series> list(int companyId) throws SQLException {
        PeriodicInvoiceSnapshots.requireCompleteSnapshots(connection);
        var result = new ArrayList<Series>();
        try (var query = connection.prepareStatement("""
                SELECT p.id,p.number,p.start_date,p.count,p.period_months,p.description,s.present
                FROM periodic_invoice p JOIN company c ON c.id=p.company_id
                JOIN periodic_invoice_snapshot s ON s.periodic_invoice_id=p.id AND s.invoice_index=-1
                WHERE c.legacy_id=? ORDER BY p.id
                """)) {
            query.setInt(1, companyId);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    result.add(new Series(rows.getLong(1), rows.getObject(2, Integer.class),
                            rows.getObject(3, LocalDate.class), rows.getObject(4, Integer.class),
                            rows.getObject(5, Integer.class), rows.getString(6), rows.getBoolean(7)));
                }
            }
        }
        return List.copyOf(result);
    }

    /**
     * Changes only the series description using a null-safe compare-and-set. The caller owns
     * the transaction. A false result means the scoped series or expected text no longer matches.
     * The schedule and all template, installment, voucher and added-state snapshots stay intact.
     */
    public boolean updateDescription(int companyId, long id, String expected, String description)
            throws SQLException {
        if (connection.getAutoCommit()) {
            throw new SQLException("Periodic series editing requires a caller-owned transaction");
        }
        if (expected != null && expected.length() > 4096) {
            return false;
        }
        if (description != null && description.length() > 4096) {
            throw new IllegalArgumentException("Periodic series description exceeds 4096 characters");
        }
        PeriodicInvoiceSnapshots.requireCompleteSnapshots(connection);
        try (var update = connection.prepareStatement("""
                UPDATE periodic_invoice SET description=?
                WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                  AND description IS NOT DISTINCT FROM CAST(? AS VARCHAR(4096))
                  AND CHAR_LENGTH(description) IS NOT DISTINCT FROM CHAR_LENGTH(CAST(? AS VARCHAR(4096)))
                """)) {
            update.setString(1, description);
            update.setLong(2, id);
            update.setInt(3, companyId);
            update.setString(4, expected);
            update.setString(5, expected);
            return update.executeUpdate() == 1;
        }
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
