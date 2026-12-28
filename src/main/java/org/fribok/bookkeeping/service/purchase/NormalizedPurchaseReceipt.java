package org.fribok.bookkeeping.service.purchase;

import org.fribok.bookkeeping.dataformat.NormalizedPurchaseOrderStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;

import se.swedsoft.bookkeeping.data.SSIndelivery;
import se.swedsoft.bookkeeping.data.SSIndeliveryRow;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSPurchaseOrder;
import se.swedsoft.bookkeeping.data.SSPurchaseOrderRow;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Single-line purchase orders and full receipts; no accounting or invoice writes. */
public final class NormalizedPurchaseReceipt {
    public record OrderDraft(String supplier, String product, LocalDate date, int quantity, BigDecimal unitPrice) {}
    public record Pending(long id, int number, LocalDate date, String supplier, String product, int quantity) {
        @Override public String toString() { return number + " / " + date + " / " + supplier + " / " + product + " × " + quantity; }
    }
    public record Stock(String product, int onHand, int ordered) {}
    public record Receipt(int number, Stock stock) {}

    private final Connection sql;
    private final int company;
    private final NormalizedRegisterStore registers;

    public NormalizedPurchaseReceipt(Connection sql, int company) {
        this.sql = sql;
        this.company = company;
        registers = new NormalizedRegisterStore(sql);
    }

    /** Shows only active single-line workflow orders. Historical orders aren't inferred to be unreceived. */
    public List<Pending> pending() throws SQLException {
        var result = new ArrayList<Pending>();
        try (var query = sql.prepareStatement("""
                SELECT o.id,o.number,o.order_date,o.supplier_number,r.product_number,r.quantity
                FROM purchase_receipt p JOIN purchase_order o ON o.id=p.purchase_order_id
                JOIN company c ON c.id=p.company_id
                JOIN purchase_order_row r ON r.purchase_order_id=o.id
                WHERE c.legacy_id=? AND p.indelivery_id IS NULL AND o.invoice_number IS NULL
                  AND o.stock_influencing AND o.number>0 AND o.order_date IS NOT NULL
                  AND o.supplier_number IS NOT NULL AND r.product_number IS NOT NULL AND r.quantity>0
                  AND NOT EXISTS (SELECT 1 FROM purchase_order_row extra
                                  WHERE extra.purchase_order_id=o.id AND extra.row_number<>r.row_number)
                ORDER BY o.id
                """)) {
            query.setInt(1, company);
            try (var row = query.executeQuery()) {
                while (row.next()) result.add(new Pending(row.getLong(1), row.getInt(2), row.getObject(3, LocalDate.class),
                        row.getString(4), row.getString(5), row.getInt(6)));
            }
        }
        return List.copyOf(result);
    }

    /** Reads the same all-time projection as the stock register. */
    public Stock stock(String number) throws SQLException {
        var products = registers.getProducts(company);
        var product = product(products, number);
        return stock(products, product);
    }

    private Stock stock(List<SSProduct> products, SSProduct product) throws SQLException {
        var totals = new NormalizedStockStore(sql).read(company, products);
        return new Stock(product.getNumber(), totals.getQuantity(product), totals.getOrdered(product));
    }

    /** Creates one order and opts it into the receipt workflow in the same transaction. */
    public Pending create(OrderDraft draft) throws SQLException {
        requireTransaction();
        if (draft.quantity() <= 0 || draft.unitPrice() == null || draft.unitPrice().signum() < 0
                || draft.unitPrice().stripTrailingZeros().scale() > 30
                || (long) draft.unitPrice().precision() - draft.unitPrice().scale() > 70) {
            throw new IllegalArgumentException("Ange ett positivt heltalsantal och ett giltigt styckpris.");
        }
        var products = registers.getProducts(company);
        var product = product(products, draft.product());
        var stock = stock(products, product);
        Math.addExact(stock.ordered(), draft.quantity());
        var suppliers = registers.getSuppliers(company).stream().filter(s -> Objects.equals(s.getNumber(), draft.supplier())).toList();
        if (draft.supplier() == null || draft.supplier().isBlank() || suppliers.size() != 1) {
            throw new IllegalArgumentException("Leverantörsnumret saknas eller är inte unikt i företaget.");
        }
        var supplier = suppliers.getFirst();
        var order = SSPurchaseOrder.forPersistence();
        order.setNumber(nextNumber("purchase_order", "purchaseorder"));
        order.setLocalDate(Objects.requireNonNull(draft.date()));
        order.setSupplierNr(supplier.getNumber());
        order.setSupplierName(supplier.getName());
        order.setSupplierAddress(supplier.getAddress());
        order.setOurContact(supplier.getOurContact());
        order.setYourContact(supplier.getYourContact());
        order.setCurrency(supplier.getStoredCurrency());
        order.setCurrencyRate(supplier.getStoredCurrency() == null ? null : supplier.getStoredCurrency().getExchangeRate());
        order.setPaymentTerm(supplier.getPaymentTerm());
        order.setDeliveryTerm(supplier.getDeliveryTerm());
        order.setDeliveryWay(supplier.getDeliveryWay());
        order.setStockInfluencing(true);
        var row = new SSPurchaseOrderRow();
        row.setProductNr(product.getNumber());
        row.setDescription(product.getDescription());
        row.setUnit(product.getUnit());
        row.setQuantity(draft.quantity());
        row.setUnitPrice(draft.unitPrice());
        order.getRows().add(row);
        long id = new NormalizedPurchaseOrderStore(sql).addPurchaseOrder(company, order);
        try (var insert = sql.prepareStatement("INSERT INTO purchase_receipt(purchase_order_id,company_id) "
                + "SELECT id,company_id FROM purchase_order WHERE id=?")) {
            insert.setLong(1, id);
            if (insert.executeUpdate() != 1) throw new SQLException("Inköpsordern kunde inte registreras för inleverans.");
        }
        return new Pending(id, order.getNumber(), draft.date(), supplier.getNumber(), product.getNumber(), draft.quantity());
    }

    /** Receives the full reviewed quantity exactly once and verifies the resulting stock projection. */
    public Receipt receive(Pending expected, LocalDate date) throws SQLException {
        requireTransaction();
        if (!pending().contains(expected)) {
            throw new IllegalArgumentException("Ordern har ändrats eller är redan inlevererad. Läs in igen.");
        }
        if (date.isBefore(expected.date())) throw new IllegalArgumentException("Inleveransdatum får inte vara före orderdatum.");
        var before = stock(expected.product());
        int onHand = Math.addExact(before.onHand(), expected.quantity());
        int ordered = Math.subtractExact(before.ordered(), expected.quantity());
        var delivery = SSIndelivery.forPersistence();
        delivery.setNumber(nextNumber("indelivery", null));
        delivery.setLocalDate(date);
        delivery.setText("Inköpsorder " + expected.number());
        var row = new SSIndeliveryRow();
        row.setProductNr(expected.product());
        row.setChange(expected.quantity());
        delivery.getRows().add(row);
        long id = new NormalizedStockDocumentStore(sql).addIndelivery(company, delivery);
        try (var link = sql.prepareStatement("UPDATE purchase_receipt SET indelivery_id=? WHERE purchase_order_id=? "
                    + "AND indelivery_id IS NULL AND company_id=(SELECT id FROM company WHERE legacy_id=?)");
             var close = sql.prepareStatement("UPDATE purchase_order SET stock_influencing=FALSE WHERE id=? "
                    + "AND stock_influencing AND invoice_number IS NULL AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            link.setLong(1, id);
            link.setLong(2, expected.id());
            link.setInt(3, company);
            close.setLong(1, expected.id());
            close.setInt(2, company);
            if (link.executeUpdate() != 1 || close.executeUpdate() != 1) throw new SQLException("Ordern kunde inte avslutas.");
        }
        var after = stock(expected.product());
        if (after.onHand() != onHand || after.ordered() != ordered) throw new SQLException("Lagersaldot kunde inte verifieras.");
        return new Receipt(delivery.getNumber(), after);
    }

    private static SSProduct product(List<SSProduct> products, String number) {
        var matches = products.stream().filter(p -> Objects.equals(p.getNumber(), number)).toList();
        if (number == null || number.isBlank() || matches.size() != 1 || !matches.getFirst().isStockProduct()
                || matches.getFirst().isExpired() || matches.getFirst().isParcel()) {
            throw new IllegalArgumentException("Välj en unik, aktiv lagerartikel som inte är ett paket.");
        }
        return matches.getFirst();
    }

    private int nextNumber(String table, String counter) throws SQLException {
        try (var query = sql.prepareStatement("SELECT COALESCE(MAX(d.number),0) FROM " + table
                + " d JOIN company c ON c.id=d.company_id WHERE c.legacy_id=?");
             var floor = sql.prepareStatement("SELECT a.counter_value FROM company_auto_increment a "
                + "JOIN company c ON c.id=a.company_id WHERE c.legacy_id=? AND a.counter_name=?")) {
            query.setInt(1, company);
            floor.setInt(1, company);
            floor.setString(2, counter);
            try (var rows = query.executeQuery(); var base = floor.executeQuery()) {
                rows.next();
                return Math.addExact(Math.max(0, Math.max(rows.getInt(1), base.next() ? base.getInt(1) : 0)), 1);
            }
        }
    }

    private void requireTransaction() throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Purchase workflow requires a caller-owned serializable transaction");
        }
    }
}
