package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Company-scoped periodic invoice operations without legacy defaults or JDBC. */
public final class NormalizedPeriodicInvoiceStore {
    public record Series(long id, Integer number, LocalDate startDate, Integer count, Integer periodMonths,
                         String description, boolean templatePresent) {}
    public record Pending(long periodicId, int ordinal, Integer seriesNumber, int installmentNumber,
                          LocalDate scheduledDate, String customerNumber, String customerName) {}

    public record Address(String type, String name, String line1, String line2,
                          String postalCode, String city, String country) {}
    public record DefaultAccount(String type, Integer number) {}
    public record Line(int ordinal, String productNumber, String description, BigDecimal unitPrice,
                       BigDecimal quantity, String unit, BigDecimal discount, String taxCode,
                       Integer account, String project, String resultUnit) {}
    public record VoucherLine(int ordinal, Integer account, String project, String resultUnit,
                              BigDecimal debit, BigDecimal credit, OffsetDateTime editedAt,
                              String signature, boolean crossed, boolean added) {}
    public record Voucher(int number, LocalDate date, String description, List<VoucherLine> lines) {
        public Voucher { lines = List.copyOf(lines); }
    }
    public record InvoiceDetails(LocalDate dueDate, String ourContact, String customerContact,
                                 BigDecimal delayInterest, String currency, String paymentTerm,
                                 String deliveryTerm, String deliveryWay, boolean taxFree, String text,
                                 BigDecimal taxRate1, BigDecimal taxRate2, BigDecimal taxRate3,
                                 boolean euCommodity, boolean euThirdPartyCommodity, boolean printed,
                                 String type, BigDecimal currencyRate, String customerOrderNumber, String ocr,
                                 boolean entered, int reminderCount, boolean interestInvoiced,
                                 boolean stockInfluencing, String orderNumbers) {}
    public record PendingSnapshot(Pending installment, InvoiceDetails details, List<Line> lines,
                                  List<Address> addresses, List<DefaultAccount> defaultAccounts,
                                  Optional<Voucher> voucher) {
        public PendingSnapshot {
            lines = List.copyOf(lines);
            addresses = List.copyOf(addresses);
            defaultAccounts = List.copyOf(defaultAccounts);
            Objects.requireNonNull(voucher);
        }
    }

    private record VoucherHeader(int number, LocalDate date, String description) {}

    private static final String PENDING_SCOPE = """
            FROM periodic_invoice p
            JOIN company c ON c.id=p.company_id
            JOIN periodic_invoice_instance i ON i.periodic_invoice_id=p.id
            JOIN periodic_invoice_added_state s ON s.periodic_invoice_id=p.id
                 AND s.invoice_number=i.invoice_number
            WHERE c.legacy_id=? AND i.invoice_date<=? AND i.added=FALSE AND s.added=FALSE
              AND NOT EXISTS (SELECT 1 FROM periodic_invoice_instance other
                  WHERE other.periodic_invoice_id=p.id AND other.invoice_number=i.invoice_number
                    AND other.row_number<>i.row_number)
            """;

    private String pendingScope() throws SQLException {
        try (var columns = connection.getMetaData().getColumns(null, "PUBLIC", "PERIODIC_INVOICE", "CLOSED")) {
            return PENDING_SCOPE + (columns.next() ? " AND p.closed=FALSE " : " ");
        }
    }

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
                """ + pendingScope() + "ORDER BY p.id, i.row_number")) {
            query.setInt(1, companyId);
            query.setObject(2, through);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    result.add(readPending(rows));
                }
            }
        }
        return List.copyOf(result);
    }

    /**
     * Reads the persisted due installment, not a reconstruction from today's template or registers.
     * The caller owns the serializable transaction covering the header and all children. Absence
     * means the installment is not eligible for this read, not that it can be safely regenerated.
     */
    public Optional<PendingSnapshot> pendingSnapshot(int companyId, long periodicId, int ordinal,
                                                     LocalDate through) throws SQLException {
        Objects.requireNonNull(through, "through");
        if (connection.getAutoCommit()
                || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Periodic snapshot reads require a caller-owned serializable transaction");
        }
        PeriodicInvoiceSnapshots.requireCompleteSnapshots(connection);
        Pending installment;
        InvoiceDetails details;
        try (var query = connection.prepareStatement("""
                SELECT p.id, i.row_number, p.number, i.invoice_number, i.invoice_date,
                       i.customer_number, i.customer_name, i.due_date, i.our_contact_person,
                       i.customer_contact_person, i.delay_interest, i.currency_code, i.payment_term_name,
                       i.delivery_term_name, i.delivery_way_name, i.tax_free, i.invoice_text,
                       i.tax_rate_1, i.tax_rate_2, i.tax_rate_3, i.eu_sale_commodity,
                       i.eu_sale_third_party_commodity, i.printed, i.invoice_type, i.currency_rate,
                       i.customer_order_number, i.ocr_number, i.entered, i.reminder_count,
                       i.interest_invoiced, i.stock_influencing, i.order_numbers
                """ + pendingScope() + "AND p.id=? AND i.row_number=?")) {
            query.setInt(1, companyId);
            query.setObject(2, through);
            query.setLong(3, periodicId);
            query.setInt(4, ordinal);
            try (var row = query.executeQuery()) {
                if (!row.next()) return Optional.empty();
                installment = readPending(row);
                details = new InvoiceDetails(row.getObject("due_date", LocalDate.class),
                        row.getString("our_contact_person"), row.getString("customer_contact_person"),
                        row.getBigDecimal("delay_interest"), row.getString("currency_code"),
                        row.getString("payment_term_name"), row.getString("delivery_term_name"),
                        row.getString("delivery_way_name"), row.getBoolean("tax_free"), row.getString("invoice_text"),
                        row.getBigDecimal("tax_rate_1"), row.getBigDecimal("tax_rate_2"), row.getBigDecimal("tax_rate_3"),
                        row.getBoolean("eu_sale_commodity"), row.getBoolean("eu_sale_third_party_commodity"),
                        row.getBoolean("printed"), row.getString("invoice_type"), row.getBigDecimal("currency_rate"),
                        row.getString("customer_order_number"), row.getString("ocr_number"), row.getBoolean("entered"),
                        row.getInt("reminder_count"), row.getBoolean("interest_invoiced"),
                        row.getBoolean("stock_influencing"), row.getString("order_numbers"));
            }
        }
        var lines = children(periodicId, ordinal, """
                SELECT row_number,product_number,description,unit_price,quantity,unit_name,discount,
                       tax_code,account_number,project_number,result_unit_number
                FROM periodic_invoice_instance_row
                WHERE periodic_invoice_id=? AND instance_row_number=? ORDER BY row_number
                """, r -> new Line(r.getInt(1), r.getString(2), r.getString(3), r.getBigDecimal(4),
                r.getBigDecimal(5), r.getString(6), r.getBigDecimal(7), r.getString(8),
                r.getObject(9, Integer.class), r.getString(10), r.getString(11)));
        var addresses = children(periodicId, ordinal, """
                SELECT address_type,name,address_line_1,address_line_2,postal_code,city,country
                FROM periodic_invoice_address WHERE periodic_invoice_id=? AND invoice_index=? ORDER BY address_type
                """, r -> new Address(r.getString(1), r.getString(2), r.getString(3), r.getString(4),
                r.getString(5), r.getString(6), r.getString(7)));
        var accounts = children(periodicId, ordinal, """
                SELECT account_type,account_number FROM periodic_invoice_default_account
                WHERE periodic_invoice_id=? AND invoice_index=? ORDER BY account_type
                """, r -> new DefaultAccount(r.getString(1), r.getObject(2, Integer.class)));
        var voucher = children(periodicId, ordinal, """
                SELECT number,voucher_date,description FROM periodic_invoice_voucher
                WHERE periodic_invoice_id=? AND invoice_index=?
                """, r -> new VoucherHeader(r.getInt(1), r.getObject(2, LocalDate.class), r.getString(3)));
        Optional<Voucher> nested = Optional.empty();
        if (!voucher.isEmpty()) {
            var saved = voucher.getFirst();
            var voucherLines = children(periodicId, ordinal, """
                    SELECT row_number,account_number,project_number,result_unit_number,debit,credit,
                           edited_at,edited_signature,crossed,added FROM periodic_invoice_voucher_row
                    WHERE periodic_invoice_id=? AND invoice_index=? ORDER BY row_number
                    """, r -> new VoucherLine(r.getInt(1), r.getObject(2, Integer.class), r.getString(3),
                    r.getString(4), r.getBigDecimal(5), r.getBigDecimal(6), r.getObject(7, OffsetDateTime.class),
                    r.getString(8), r.getBoolean(9), r.getBoolean(10)));
            nested = Optional.of(new Voucher(saved.number(), saved.date(), saved.description(), voucherLines));
        }
        return Optional.of(new PendingSnapshot(installment, details, lines, addresses, accounts, nested));
    }

    private static Pending readPending(ResultSet row) throws SQLException {
        return new Pending(row.getLong("id"), row.getInt("row_number"), row.getObject("number", Integer.class),
                row.getInt("invoice_number"), row.getObject("invoice_date", LocalDate.class),
                row.getString("customer_number"), row.getString("customer_name"));
    }

    private <T> List<T> children(long periodicId, int ordinal, String sql, RowReader<T> reader) throws SQLException {
        var values = new ArrayList<T>();
        try (var query = connection.prepareStatement(sql)) {
            query.setLong(1, periodicId);
            query.setInt(2, ordinal);
            try (var rows = query.executeQuery()) {
                while (rows.next()) values.add(reader.read(rows));
            }
        }
        return values;
    }

    @FunctionalInterface
    private interface RowReader<T> {
        T read(ResultSet row) throws SQLException;
    }
}
