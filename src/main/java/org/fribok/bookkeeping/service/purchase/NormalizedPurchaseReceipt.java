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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Multi-line purchase orders and partial receipts; no accounting or invoice writes. */
public final class NormalizedPurchaseReceipt {
    public record Line(String product, int quantity, BigDecimal unitPrice) {
        public Line {
            if (unitPrice != null) unitPrice = unitPrice.stripTrailingZeros();
        }
    }
    public record OrderDraft(String supplier, LocalDate date, List<Line> lines) {
        public OrderDraft { lines = List.copyOf(lines); }
    }
    public record Progress(int rowNumber, Line line, int received) {
        public int remaining() { return line.quantity() - received; }
    }
    public record Pending(long id, int number, LocalDate date, String supplier, List<Progress> lines,
            LocalDate lastReceiptDate) {
        public Pending { lines = List.copyOf(lines); }
        public List<Integer> remaining() { return lines.stream().map(Progress::remaining).toList(); }
        @Override public String toString() { return number + " / " + date + " / " + supplier; }
    }
    public record Stock(String product, int onHand, int ordered) {}
    public record Receipt(int number, List<Stock> stock, Pending remainingOrder) {
        public Receipt { stock = List.copyOf(stock); }
    }

    /** Tracked orders remain selectable after their final delivery. */
    public record HistoryOrder(long id, Integer number, LocalDate date, String supplier, boolean remainderCancelled) {
        @Override public String toString() { return id + " : " + number + " / " + date + " / " + supplier; }
    }

    /** The order row is null for a V23 receipt without recorded allocations. */
    public record HistoryRow(long deliveryId, Integer number, LocalDate date, Integer orderRow,
            String product, Integer quantity, InvoiceLink invoice) {}

    /** The stable SQL identity is retained even if a linked invoice has no display number. */
    public record InvoiceLink(long id, Integer number) {}

    public record CopySource(long id, Integer number, LocalDate date, String supplier, boolean tracked) {
        @Override public String toString() { return "ID " + id + " / " + number + " / " + date + " / " + supplier; }
    }

    private final Connection sql;
    private final int company;
    private final NormalizedRegisterStore registers;

    public NormalizedPurchaseReceipt(Connection sql, int company) {
        this.sql = sql;
        this.company = company;
        registers = new NormalizedRegisterStore(sql);
    }

    /** Shows only active orders from this workflow, never inferred historical orders. */
    public List<Pending> pending() throws SQLException {
        return pending(null);
    }

    private List<Pending> pending(Long id) throws SQLException {
        var result = new ArrayList<Pending>();
        String sqlText = """
                SELECT o.id,o.number,o.order_date,o.supplier_number,r.product_number,r.quantity,r.unit_price,r.row_number,
                       COALESCE((SELECT SUM(l.quantity) FROM purchase_receipt_line l
                           WHERE l.purchase_order_id=o.id AND l.order_row_number=r.row_number),0),
                       (SELECT MAX(d.delivery_date) FROM purchase_receipt_line l
                           JOIN indelivery d ON d.id=l.indelivery_id WHERE l.purchase_order_id=o.id)
                FROM purchase_receipt p JOIN purchase_order o ON o.id=p.purchase_order_id
                JOIN company c ON c.id=p.company_id
                JOIN purchase_order_row r ON r.purchase_order_id=o.id
                WHERE c.legacy_id=? AND p.indelivery_id IS NULL AND o.invoice_number IS NULL
                  AND o.stock_influencing AND o.number>0 AND o.order_date IS NOT NULL
                  AND o.supplier_number IS NOT NULL
                  AND NOT EXISTS (SELECT 1 FROM purchase_order_row invalid WHERE invalid.purchase_order_id=o.id
                    AND (invalid.product_number IS NULL OR TRIM(invalid.product_number)='' OR invalid.quantity IS NULL
                         OR invalid.quantity<=0 OR invalid.unit_price IS NULL OR invalid.unit_price<0))
                """ + (id == null ? "" : " AND o.id=?") + " ORDER BY o.id,r.row_number";
        try (var query = sql.prepareStatement(sqlText)) {
            query.setInt(1, company);
            if (id != null) query.setLong(2, id);
            try (var row = query.executeQuery()) {
                boolean hasRow = row.next();
                while (hasRow) {
                    long orderId = row.getLong(1);
                    int number = row.getInt(2);
                    var date = row.getObject(3, LocalDate.class);
                    String supplier = row.getString(4);
                    var lastReceipt = row.getObject(10, LocalDate.class);
                    var lines = new ArrayList<Progress>();
                    boolean valid = true;
                    do {
                        var line = new Line(row.getString(5), row.getInt(6), row.getBigDecimal(7));
                        long received = row.getLong(9);
                        if (received < 0 || received > line.quantity()) valid = false;
                        else lines.add(new Progress(row.getInt(8), line, (int) received));
                        hasRow = row.next();
                    } while (hasRow && row.getLong(1) == orderId);
                    if (valid && lines.stream().anyMatch(line -> line.remaining() > 0)) {
                        result.add(new Pending(orderId, number, date, supplier, lines, lastReceipt));
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    /** Lists both tracked and migrated orders without assigning receipt eligibility to migrated rows. */
    public List<CopySource> copySources() throws SQLException {
        var result = new ArrayList<CopySource>();
        try (var query = sql.prepareStatement("""
                SELECT o.id,o.number,o.order_date,o.supplier_number,p.purchase_order_id IS NOT NULL
                FROM purchase_order o JOIN company c ON c.id=o.company_id
                LEFT JOIN purchase_receipt p ON p.purchase_order_id=o.id AND p.company_id=o.company_id
                WHERE c.legacy_id=? ORDER BY o.id DESC
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new CopySource(rows.getLong(1), rows.getObject(2, Integer.class),
                        rows.getObject(3, LocalDate.class), rows.getString(4), rows.getBoolean(5)));
            }
        }
        return List.copyOf(result);
    }

    /** Copies supplier and ordered lines, not dates, printed state, links or receipt progress. Does not write. */
    public OrderDraft copyDraft(long id, LocalDate newDate) throws SQLException {
        var order = new NormalizedPurchaseOrderStore(sql).findPurchaseOrder(company, id)
                .orElseThrow(() -> new IllegalArgumentException("Inköpsordern finns inte i valt företag.")).document();
        var lines = new ArrayList<Line>();
        for (var row : order.getRows()) {
            if (row.getQuantity() == null || row.getProductNr() == null || row.getProductNr().isBlank()) {
                throw new IllegalArgumentException("Ordern saknar artikel eller antal på en rad och kan inte kopieras.");
            }
            lines.add(new Line(row.getProductNr(), row.getQuantity(), row.getUnitPrice()));
        }
        quantities(lines);
        var products = registers.getProducts(company);
        for (var line : lines) product(products, line.product());
        requireSupplier(order.getSupplierNr());
        return new OrderDraft(order.getSupplierNr(), newDate, lines);
    }

    private void requireTracked(long id) throws SQLException {
        try (var query = sql.prepareStatement("""
                SELECT p.purchase_order_id FROM purchase_order o JOIN company c ON c.id=o.company_id
                LEFT JOIN purchase_receipt p ON p.purchase_order_id=o.id AND p.company_id=o.company_id
                WHERE c.legacy_id=? AND o.id=?
                """)) {
            query.setInt(1, company);
            query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Inköpsordern finns inte i valt företag.");
                if (rows.getObject(1) == null) throw new IllegalArgumentException(
                        "Ordern saknar verifierad inleveranshistorik. Kopiera den till ett nytt utkast i stället.");
            }
        }
    }

    /** Reads all tracked orders in this company, including completed orders. */
    public List<HistoryOrder> historyOrders() throws SQLException {
        var result = new ArrayList<HistoryOrder>();
        try (var query = sql.prepareStatement("""
                SELECT o.id,o.number,o.order_date,o.supplier_number,
                       (p.indelivery_id IS NULL AND o.invoice_number IS NULL AND NOT o.stock_influencing)
                FROM purchase_receipt p JOIN purchase_order o ON o.id=p.purchase_order_id
                JOIN company c ON c.id=p.company_id WHERE c.legacy_id=? ORDER BY o.id DESC
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new HistoryOrder(rows.getLong(1), rows.getObject(2, Integer.class),
                        rows.getObject(3, LocalDate.class), rows.getString(4), rows.getBoolean(5)));
            }
        }
        return List.copyOf(result);
    }

    /** Reads recorded allocation rows, or the linked V23 delivery as stored without guessing its order rows. */
    public List<HistoryRow> history(long orderId) throws SQLException {
        var result = new ArrayList<HistoryRow>();
        try (var query = sql.prepareStatement("""
                SELECT d.id,d.number,d.delivery_date,l.order_row_number,r.product_number,l.quantity,r.row_number,i.id,i.number
                FROM purchase_receipt_line l JOIN company c ON c.id=l.company_id
                JOIN indelivery d ON d.id=l.indelivery_id AND d.company_id=l.company_id
                JOIN indelivery_row r ON r.indelivery_id=d.id AND r.row_number=l.delivery_row_number
                LEFT JOIN purchase_receipt_invoice link ON link.indelivery_id=d.id
                    AND link.company_id=c.id AND link.purchase_order_id=l.purchase_order_id
                LEFT JOIN supplier_invoice i ON i.id=link.supplier_invoice_id AND i.company_id=c.id
                WHERE c.legacy_id=? AND l.purchase_order_id=?
                UNION ALL
                SELECT d.id,d.number,d.delivery_date,CAST(NULL AS INTEGER),r.product_number,r.change_quantity,r.row_number,CAST(NULL AS BIGINT),CAST(NULL AS INTEGER)
                FROM purchase_receipt p JOIN company c ON c.id=p.company_id
                JOIN indelivery d ON d.id=p.indelivery_id AND d.company_id=p.company_id
                LEFT JOIN indelivery_row r ON r.indelivery_id=d.id
                WHERE c.legacy_id=? AND p.purchase_order_id=?
                  AND NOT EXISTS (SELECT 1 FROM purchase_receipt_line l WHERE l.indelivery_id=d.id)
                ORDER BY 3,1,7
                """)) {
            query.setInt(1, company);
            query.setLong(2, orderId);
            query.setInt(3, company);
            query.setLong(4, orderId);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var invoiceId = rows.getObject(8, Long.class);
                    var invoice = invoiceId == null ? null : new InvoiceLink(invoiceId, rows.getObject(9, Integer.class));
                    result.add(new HistoryRow(rows.getLong(1), rows.getObject(2, Integer.class),
                            rows.getObject(3, LocalDate.class), rows.getObject(4, Integer.class), rows.getString(5),
                            rows.getObject(6, Integer.class), invoice));
                }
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
        var quantities = quantities(draft.lines());
        var products = registers.getProducts(company);
        var selected = new LinkedHashMap<String, SSProduct>();
        for (String number : quantities.keySet()) selected.put(number, product(products, number));
        var totals = new NormalizedStockStore(sql).read(company, products);
        for (var entry : quantities.entrySet()) {
            checkedSum(totals.getOrdered(selected.get(entry.getKey())), entry.getValue());
        }
        var supplier = requireSupplier(draft.supplier());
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
        for (var line : draft.lines()) {
            var product = selected.get(line.product());
            var row = new SSPurchaseOrderRow();
            row.setProductNr(product.getNumber());
            row.setDescription(product.getDescription());
            row.setUnit(product.getUnit());
            row.setQuantity(line.quantity());
            row.setUnitPrice(line.unitPrice());
            order.getRows().add(row);
        }
        long id = new NormalizedPurchaseOrderStore(sql).addPurchaseOrder(company, order);
        try (var insert = sql.prepareStatement("INSERT INTO purchase_receipt(purchase_order_id,company_id) "
                + "SELECT id,company_id FROM purchase_order WHERE id=?")) {
            insert.setLong(1, id);
            if (insert.executeUpdate() != 1) throw new SQLException("Inköpsordern kunde inte registreras för inleverans.");
        }
        return pending(id).stream().findFirst().orElseThrow(() -> new SQLException("Inköpsordern kunde inte läsas tillbaka."));
    }

    /** Receives the requested quantities in reviewed row order and verifies stock for every affected article. */
    public Receipt receive(Pending expected, LocalDate date, List<Integer> amounts) throws SQLException {
        requireTransaction();
        requireTracked(expected.id());
        if (!pending(expected.id()).contains(expected)) {
            throw new IllegalArgumentException("Ordern har ändrats eller är redan inlevererad. Läs in igen.");
        }
        if (date.isBefore(expected.date()) || (expected.lastReceiptDate() != null && date.isBefore(expected.lastReceiptDate()))) {
            throw new IllegalArgumentException("Inleveransdatum får inte vara före orderdatum eller tidigare inleverans.");
        }
        if (amounts.size() != expected.lines().size()) throw new IllegalArgumentException("Ange antal för varje orderrad.");
        var quantities = new LinkedHashMap<String, Integer>();
        boolean complete = true;
        for (int i = 0; i < amounts.size(); i++) {
            int amount = amounts.get(i);
            var line = expected.lines().get(i);
            if (amount < 0 || amount > line.remaining()) {
                throw new IllegalArgumentException("Mottaget antal får inte överstiga kvarstående antal på raden.");
            }
            if (amount != line.remaining()) complete = false;
            if (amount > 0) quantities.merge(line.line().product(), amount, NormalizedPurchaseReceipt::checkedSum);
        }
        if (quantities.isEmpty()) throw new IllegalArgumentException("Ange ett positivt antal på minst en rad.");
        var products = registers.getProducts(company);
        var selected = new LinkedHashMap<String, SSProduct>();
        for (String number : quantities.keySet()) selected.put(number, product(products, number));
        var before = new NormalizedStockStore(sql).read(company, products);
        var expectedStock = new ArrayList<Stock>();
        for (var entry : quantities.entrySet()) {
            var product = selected.get(entry.getKey());
            int quantity = entry.getValue();
            expectedStock.add(new Stock(entry.getKey(), checkedSum(before.getQuantity(product), quantity),
                    checkedSum(before.getOrdered(product), -quantity)));
        }
        var delivery = SSIndelivery.forPersistence();
        delivery.setNumber(nextNumber("indelivery", null));
        delivery.setLocalDate(date);
        delivery.setText("Inköpsorder " + expected.number());
        for (int i = 0; i < amounts.size(); i++) {
            if (amounts.get(i) == 0) continue;
            var row = new SSIndeliveryRow();
            row.setProductNr(expected.lines().get(i).line().product());
            row.setChange(amounts.get(i));
            delivery.getRows().add(row);
        }
        long id = new NormalizedStockDocumentStore(sql).addIndelivery(company, delivery);
        try (var insert = sql.prepareStatement("""
                INSERT INTO purchase_receipt_line(purchase_order_id,order_row_number,company_id,indelivery_id,
                    delivery_row_number,quantity) SELECT ?,?,id,?,?,? FROM company WHERE legacy_id=?
                """)) {
            int deliveryRow = 0;
            for (int i = 0; i < amounts.size(); i++) {
                int amount = amounts.get(i);
                if (amount == 0) continue;
                insert.setLong(1, expected.id());
                insert.setInt(2, expected.lines().get(i).rowNumber());
                insert.setLong(3, id);
                insert.setInt(4, deliveryRow++);
                insert.setInt(5, amount);
                insert.setInt(6, company);
                if (insert.executeUpdate() != 1) throw new SQLException("Inleveransraden kunde inte kopplas till ordern.");
            }
        }
        if (complete) closeOrder(expected.id(), id);
        var after = new NormalizedStockStore(sql).read(company, products);
        for (var stock : expectedStock) {
            var product = selected.get(stock.product());
            if (after.getQuantity(product) != stock.onHand() || after.getOrdered(product) != stock.ordered()) {
                throw new SQLException("Lagersaldot kunde inte verifieras för artikel " + stock.product());
            }
        }
        Pending remaining = complete ? null : pending(expected.id()).stream().findFirst()
                .orElseThrow(() -> new SQLException("Orderns kvarstående antal kunde inte verifieras."));
        return new Receipt(delivery.getNumber(), expectedStock, remaining);
    }

    /** Cancels only the outstanding quantities on the reviewed order; no delivery or ledger writes. */
    public List<Stock> cancelRemainder(Pending expected) throws SQLException {
        requireTransaction();
        requireTracked(expected.id());
        if (!pending(expected.id()).contains(expected)) {
            throw new IllegalArgumentException("Ordern har ändrats eller är redan avslutad. Läs in igen.");
        }
        var quantities = new LinkedHashMap<String, Integer>();
        for (var row : expected.lines()) {
            if (row.remaining() > 0) {
                quantities.merge(row.line().product(), row.remaining(), NormalizedPurchaseReceipt::checkedSum);
            }
        }
        var products = registers.getProducts(company);
        var selected = new LinkedHashMap<String, SSProduct>();
        for (var number : quantities.keySet()) selected.put(number, product(products, number));
        var stock = new NormalizedStockStore(sql);
        var before = stock.read(company, products);
        disableOrderedStock(expected.id());
        var after = stock.read(company, products);
        var result = new ArrayList<Stock>();
        for (var entry : quantities.entrySet()) {
            var product = selected.get(entry.getKey());
            int onHand = before.getQuantity(product);
            int ordered = checkedSum(before.getOrdered(product), -entry.getValue());
            if (after.getQuantity(product) != onHand || after.getOrdered(product) != ordered) {
                throw new SQLException("Lagersaldot kunde inte verifieras efter annullering.");
            }
            result.add(new Stock(entry.getKey(), onHand, ordered));
        }
        return List.copyOf(result);
    }

    private void closeOrder(long orderId, long deliveryId) throws SQLException {
        try (var link = sql.prepareStatement("UPDATE purchase_receipt SET indelivery_id=? WHERE purchase_order_id=? "
                    + "AND indelivery_id IS NULL AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            link.setLong(1, deliveryId);
            link.setLong(2, orderId);
            link.setInt(3, company);
            if (link.executeUpdate() != 1) throw new SQLException("Ordern kunde inte avslutas.");
        }
        disableOrderedStock(orderId);
    }

    private void disableOrderedStock(long orderId) throws SQLException {
        // A tracked, unlinked order with stock influencing disabled has a cancelled remainder.
        try (var close = sql.prepareStatement("UPDATE purchase_order SET stock_influencing=FALSE WHERE id=? "
                + "AND stock_influencing AND invoice_number IS NULL AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            close.setLong(1, orderId);
            close.setInt(2, company);
            if (close.executeUpdate() != 1) throw new SQLException("Ordern kunde inte avslutas.");
        }
    }

    private static Map<String, Integer> quantities(List<Line> lines) {
        if (lines.isEmpty()) throw new IllegalArgumentException("Lägg till minst en artikelrad.");
        var quantities = new LinkedHashMap<String, Integer>();
        for (var line : lines) {
            var price = line.unitPrice();
            if (line.quantity() <= 0 || price == null || price.signum() < 0 || price.scale() > 30
                    || (long) price.precision() - price.scale() > 70) {
                throw new IllegalArgumentException("Ange ett positivt heltalsantal och ett giltigt styckpris per rad.");
            }
            quantities.merge(line.product(), line.quantity(), NormalizedPurchaseReceipt::checkedSum);
        }
        return quantities;
    }

    private static int checkedSum(int first, int second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException failure) {
            throw new IllegalArgumentException("Antalet ryms inte i lagersaldot.", failure);
        }
    }

    private se.swedsoft.bookkeeping.data.SSSupplier requireSupplier(String number) throws SQLException {
        var matches = registers.getSuppliers(company).stream().filter(s -> Objects.equals(s.getNumber(), number)).toList();
        if (number == null || number.isBlank() || matches.size() != 1) {
            throw new IllegalArgumentException("Leverantörsnumret saknas eller är inte unikt i företaget.");
        }
        return matches.getFirst();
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
