package org.fribok.bookkeeping.service.order;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore.Stored;

import se.swedsoft.bookkeeping.data.SSOrder;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;

/** Company-scoped order maintenance over the normalized sale-document store. */
public final class NormalizedCustomerOrders {
    /** List metadata; SQL identity is distinct from the possibly duplicated historical number. */
    public record Header(long id, Integer number, LocalDate date, String customer, String name,
            Integer invoice, Integer periodicInvoice) {
        public boolean linked() { return invoice != null || periodicInvoice != null; }
    }

    /** Editable row. Source is the index of a reviewed stored row, or null for a new row. */
    public record Line(Integer source, String article, String description, BigDecimal quantity, BigDecimal price) {}

    /** Order inputs. A stored order keeps its original customer snapshot. */
    public record Draft(LocalDate date, String customer, String reference, String delivery, String text, List<Line> lines) {
        public Draft { lines = List.copyOf(lines); }
    }

    /** Detached, immutable review. The hidden comparison includes fields not exposed in the editor. */
    public static final class Review {
        private final Header header;
        private final Draft draft;
        private final List<Object> snapshot;

        private Review(Stored<SSOrder> stored) {
            var order = stored.document();
            header = NormalizedCustomerOrders.header(stored.id(), order);
            List<Line> lines = new ArrayList<>();
            for (int i = 0; i < order.getRows().size(); i++) lines.add(line(i, order.getRows().get(i)));
            draft = new Draft(order.getLocalDate(), order.getCustomerNr(), order.getYourOrderNumber(),
                    order.getEstimatedDelivery(), order.getText(), lines);
            snapshot = NormalizedSaleDocumentStore.saleSnapshot(order);
        }

        public Header header() { return header; }
        public Draft draft() { return draft; }
    }

    private final Connection connection;
    private final int company;
    private final NormalizedSaleDocumentStore store;
    private final NormalizedRegisterStore registers;

    public NormalizedCustomerOrders(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
        store = new NormalizedSaleDocumentStore(connection);
        registers = new NormalizedRegisterStore(connection);
    }

    /** Returns a lightweight list without loading all order lines and company lookups. */
    public List<Header> list() throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT d.id,d.number,d.sale_date,d.customer_number,d.customer_name,d.invoice_number,d.periodic_invoice_number
                FROM customer_order d JOIN company c ON d.company_id=c.id WHERE c.legacy_id=? ORDER BY d.id DESC
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                List<Header> headers = new ArrayList<>();
                while (rows.next()) headers.add(new Header(rows.getLong(1), rows.getObject(2, Integer.class),
                        rows.getObject(3, LocalDate.class), rows.getString(4), rows.getString(5),
                        rows.getObject(6, Integer.class), rows.getObject(7, Integer.class)));
                return List.copyOf(headers);
            }
        }
    }

    /** Reads one order only in the active company. */
    public java.util.Optional<Review> read(long id) throws SQLException {
        return store.findOrder(company, id).map(Review::new);
    }

    /** Assigns the next company order number and saves the document together with all rows. */
    public Header create(Draft draft) throws SQLException {
        requireTransaction();
        var order = SSOrder.forPersistence();
        order.setNumber(nextNumber());
        var customer = SaleDraftSupport.populateCustomer(connection, company, registers, order, draft.customer());
        order.setCurrencyRate(order.getCurrency() == null ? null : order.getCurrency().getExchangeRate());
        order.setHideUnitprice(customer.getHideUnitprice());
        applyDraft(order, draft, customer.getDiscount());
        long id = store.addOrder(company, order);
        return header(id, order);
    }

    /** Rechecks the entire review and preserves non-editable snapshots, including historical row values. */
    public Header update(Review expected, Draft draft) throws SQLException {
        requireTransaction();
        var order = current(expected);
        if (expected.header.linked()) throw invalid("En fakturakopplad order kan inte redigeras.");
        if (!Objects.equals(draft.customer(), order.getCustomerNr())) throw invalid("Kunden kan inte bytas på en sparad order.");
        if (expected.draft.equals(draft)) return expected.header;
        applyDraft(order, draft, null);
        order.setPrinted(false);
        store.updateOrder(company, expected.header.id(), order);
        return header(expected.header.id(), order);
    }

    SSOrder current(Review expected) throws SQLException {
        var order = store.findOrder(company, expected.header.id()).orElseThrow(NormalizedCustomerOrders::stale).document();
        if (!expected.snapshot.equals(NormalizedSaleDocumentStore.saleSnapshot(order))) throw stale();
        return order;
    }

    private void applyDraft(SSOrder order, Draft draft, BigDecimal defaultDiscount) throws SQLException {
        if (draft.date() == null) throw invalid("Ange ett orderdatum.");
        checkLength(draft.reference(), 1024);
        checkLength(draft.delivery(), 255);
        checkLength(draft.text(), 16384);
        var updated = SaleDraftSupport.rows(order, draft.lines(), registers.getProducts(company), defaultDiscount, true);
        order.setLocalDate(draft.date());
        order.setYourOrderNumber(draft.reference());
        order.setEstimatedDelivery(draft.delivery());
        order.setText(draft.text());
        order.setRows(updated);
    }

    int nextNumber() throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT MAX(n) FROM (
                  SELECT d.number AS n FROM customer_order d JOIN company c ON c.id=d.company_id WHERE c.legacy_id=?
                  UNION ALL
                  SELECT a.counter_value FROM company_auto_increment a JOIN company c ON c.id=a.company_id
                  WHERE c.legacy_id=? AND a.counter_name='order'
                ) AS numbers
                """)) {
            query.setInt(1, company);
            query.setInt(2, company);
            try (var row = query.executeQuery()) {
                row.next();
                int highest = Math.max(0, row.getInt(1));
                if (highest == Integer.MAX_VALUE) throw invalid("Inga fler ordernummer kan tilldelas.");
                return highest + 1;
            }
        }
    }

    private static Header header(long id, SSOrder order) {
        return new Header(id, order.getNumber(), order.getLocalDate(), order.getCustomerNr(), order.getCustomerName(),
                order.getInvoiceNr(), order.getPeriodicInvoiceNr());
    }

    private static Line line(int index, SSSaleRow row) {
        return new Line(index, row.getProductNr(), row.getDescription(), row.getQuantity(), row.getUnitprice());
    }

    private static void checkLength(String value, int limit) {
        if (value != null && value.length() > limit) throw invalid("Ett orderfält överskrider " + limit + " tecken.");
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Order writes require a caller-owned serializable transaction");
        }
    }

    private static IllegalArgumentException stale() { return invalid("Ordern har ändrats. Läs in den igen."); }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
