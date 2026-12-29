package org.fribok.bookkeeping.service.purchase;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Reads one delivery against its stored order prices; does not determine VAT or create documents. */
public final class NormalizedReceiptInvoicePreview {
    private NormalizedReceiptInvoicePreview() {}

    public record Row(int orderRow, String product, int quantity, BigDecimal unitPrice) {
        public BigDecimal amount() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }
    }

    public record Preview(long orderId, long deliveryId, int orderNumber, int deliveryNumber, LocalDate deliveryDate,
            String supplierNumber, String supplierName, String currency, BigDecimal currencyRate, List<Row> rows) {
        public Preview { rows = List.copyOf(rows); }
        public BigDecimal subtotal() {
            return rows.stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    /** Caller owns a consistent read transaction. No historic V23 row associations are inferred. */
    public static Preview read(Connection sql, int company, long orderId, long deliveryId) throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Receipt preview requires a caller-owned serializable transaction");
        }
        try (var query = sql.prepareStatement("""
                SELECT o.number,d.number,d.delivery_date,o.supplier_number,o.supplier_name,o.currency_code,
                       r.product_number,r.change_quantity,l.order_row_number,l.quantity,
                       ol.product_number,ol.unit_price,ol.quantity,
                       (SELECT SUM(a.quantity) FROM purchase_receipt_line a
                          WHERE a.purchase_order_id=o.id AND a.order_row_number=l.order_row_number),o.currency_rate
                FROM purchase_receipt p JOIN purchase_order o ON o.id=p.purchase_order_id
                JOIN company c ON c.id=o.company_id
                JOIN indelivery d ON d.id=? AND d.company_id=c.id
                JOIN indelivery_row r ON r.indelivery_id=d.id
                LEFT JOIN purchase_receipt_line l ON l.indelivery_id=d.id AND l.delivery_row_number=r.row_number
                    AND l.purchase_order_id=o.id AND l.company_id=c.id
                LEFT JOIN purchase_order_row ol ON ol.purchase_order_id=o.id AND ol.row_number=l.order_row_number
                WHERE c.legacy_id=? AND o.id=? AND o.invoice_number IS NULL
                ORDER BY r.row_number
                """)) {
            query.setLong(1, deliveryId);
            query.setInt(2, company);
            query.setLong(3, orderId);
            try (var result = query.executeQuery()) {
                if (!result.next()) throw unavailable();
                int order = result.getInt(1);
                int delivery = result.getInt(2);
                var date = result.getObject(3, LocalDate.class);
                String supplier = result.getString(4);
                String supplierName = result.getString(5);
                String currency = result.getString(6);
                if (order <= 0 || delivery <= 0 || date == null || supplier == null || supplier.isBlank()) {
                    throw unavailable();
                }
                var rate = result.getBigDecimal(15);
                var rows = new ArrayList<Row>();
                do {
                    int received = result.getInt(8);
                    var orderRow = result.getObject(9, Integer.class);
                    String product = result.getString(7);
                    var price = result.getBigDecimal(12);
                    if (orderRow == null || orderRow < 0 || received <= 0 || received != result.getInt(10)
                            || product == null || product.isBlank() || !product.equals(result.getString(11))
                            || price == null || price.signum() < 0 || result.getLong(14) > result.getInt(13)) {
                        throw unavailable();
                    }
                    rows.add(new Row(orderRow, product, received, price.stripTrailingZeros()));
                } while (result.next());
                return new Preview(orderId, deliveryId, order, delivery, date, supplier, supplierName, currency,
                        rate == null ? null : rate.stripTrailingZeros(), rows);
            }
        }
    }

    private static IllegalArgumentException unavailable() {
        return new IllegalArgumentException("Inget fakturaunderlag: inleveransen saknar verifierbara orderrader eller ordern är redan fakturakopplad.");
    }
}
