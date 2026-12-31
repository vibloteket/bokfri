package org.fribok.bookkeeping.service.order;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Line;

import se.swedsoft.bookkeeping.data.SSTender;

/** Guarded quotation maintenance; never writes orders, stock or accounts. */
public final class NormalizedTenders {
    public record Header(long id, Integer number, LocalDate date, String customer, String name, Integer order) {}

    public record Draft(LocalDate date, LocalDate expires, String customer, String text, List<Line> lines) {
        public Draft { lines = List.copyOf(lines); }
    }

    public static final class Review {
        private final Header header;
        private final Draft draft;
        private final List<Object> snapshot;

        private Review(long id, SSTender tender) {
            header = NormalizedTenders.header(id, tender);
            List<Line> lines = new ArrayList<>();
            for (int i = 0; i < tender.getRows().size(); i++) {
                var row = tender.getRows().get(i);
                lines.add(new Line(i, row.getProductNr(), row.getDescription(), row.getQuantity(), row.getUnitprice()));
            }
            draft = new Draft(tender.getLocalDate(), tender.getLocalExpires(), tender.getCustomerNr(), tender.getText(), lines);
            snapshot = NormalizedSaleDocumentStore.saleSnapshot(tender);
        }

        public Header header() { return header; }
        public Draft draft() { return draft; }
    }

    private final Connection connection;
    private final int company;
    private final NormalizedSaleDocumentStore store;
    private final NormalizedRegisterStore registers;

    public NormalizedTenders(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
        store = new NormalizedSaleDocumentStore(connection);
        registers = new NormalizedRegisterStore(connection);
    }

    /** Lists only company-scoped headers. */
    public List<Header> list() throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT d.id,d.number,d.sale_date,d.customer_number,d.customer_name,d.order_number
                FROM tender d JOIN company c ON d.company_id=c.id WHERE c.legacy_id=? ORDER BY d.id DESC
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                List<Header> headers = new ArrayList<>();
                while (rows.next()) headers.add(new Header(rows.getLong(1), rows.getObject(2, Integer.class),
                        rows.getObject(3, LocalDate.class), rows.getString(4), rows.getString(5),
                        rows.getObject(6, Integer.class)));
                return List.copyOf(headers);
            }
        }
    }

    /** Loads the exact stored values by SQL ID. */
    public Optional<Review> read(long id) throws SQLException {
        return store.findTender(company, id).map(row -> new Review(id, row.document()));
    }

    /** Creates the quotation and advances the number in the caller's transaction. */
    public Header create(Draft draft) throws SQLException {
        requireTransaction();
        var tender = SSTender.forPersistence();
        var customer = SaleDraftSupport.populateCustomer(connection, company, registers, tender, draft.customer());
        tender.setCurrencyRate(tender.getCurrency() == null ? null : tender.getCurrency().getExchangeRate());
        apply(tender, draft, customer.getDiscount());
        return insert(tender);
    }

    /** Edits an unchanged, unconverted quotation, retaining its original number and customer snapshot. */
    public Header update(Review expected, Draft draft) throws SQLException {
        requireTransaction();
        var tender = current(expected);
        requireUnlinked(tender);
        if (!Objects.equals(tender.getCustomerNr(), draft.customer())) {
            throw new IllegalArgumentException("Kunden kan inte bytas på en sparad offert.");
        }
        if (expected.draft.equals(draft)) return expected.header;
        apply(tender, draft, null);
        tender.setPrinted(false);
        store.updateTender(company, expected.header.id(), tender);
        return header(expected.header.id(), tender);
    }

    /** Copies stored values, even from a linked source, without carrying over the link or print status. */
    public Header copy(Review expected) throws SQLException {
        requireTransaction();
        var source = current(expected);
        source.setOrderNr(null);
        source.setPrinted(false);
        return insert(source);
    }

    /** Deletes only an unchanged, unconverted quotation. Its number is not reused. */
    public void delete(Review expected) throws SQLException {
        requireTransaction();
        var tender = current(expected);
        requireUnlinked(tender);
        int highest = highestNumber();
        if (highest > 0) retainNumber(highest);
        store.deleteTender(company, expected.header.id());
    }

    private SSTender current(Review expected) throws SQLException {
        var found = store.findTender(company, expected.header.id());
        if (found.isEmpty() || !expected.snapshot.equals(NormalizedSaleDocumentStore.saleSnapshot(found.get().document()))) {
            throw new IllegalArgumentException("Offerten har ändrats. Läs in den igen.");
        }
        return found.get().document();
    }

    private void apply(SSTender tender, Draft draft, java.math.BigDecimal discount) throws SQLException {
        if (draft.date() == null || draft.expires() != null && draft.expires().isBefore(draft.date())) {
            throw new IllegalArgumentException("Ange ett offertdatum. Giltighetsdatum får inte ligga före offertdatum.");
        }
        if (draft.text() != null && draft.text().length() > 16384) {
            throw new IllegalArgumentException("Offerttexten får ha högst 16384 tecken.");
        }
        tender.setRows(SaleDraftSupport.rows(tender, draft.lines(), registers.getProducts(company), discount, false));
        tender.setLocalDate(draft.date());
        tender.setLocalExpires(draft.expires());
        tender.setText(draft.text());
    }

    private Header insert(SSTender tender) throws SQLException {
        int highest = highestNumber();
        if (highest == Integer.MAX_VALUE) throw new IllegalArgumentException("Inga fler offertnummer kan tilldelas.");
        tender.setNumber(highest + 1);
        long id = store.addTender(company, tender);
        retainNumber(tender.getNumber());
        return header(id, tender);
    }

    private int highestNumber() throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT MAX(n) FROM (
                    SELECT d.number AS n FROM tender d JOIN company c ON c.id=d.company_id WHERE c.legacy_id=?
                    UNION ALL SELECT a.counter_value FROM company_auto_increment a JOIN company c ON c.id=a.company_id
                        WHERE c.legacy_id=? AND a.counter_name='tender'
                ) AS numbers
                """)) {
            query.setInt(1, company);
            query.setInt(2, company);
            try (var row = query.executeQuery()) {
                row.next();
                return Math.max(0, row.getInt(1));
            }
        }
    }

    private void retainNumber(int number) throws SQLException {
        try (var statement = connection.prepareStatement("""
                MERGE INTO company_auto_increment a
                USING (SELECT id, CAST(? AS INTEGER) AS n FROM company WHERE legacy_id=?) c
                ON (a.company_id=c.id AND a.counter_name='tender')
                WHEN MATCHED THEN UPDATE SET a.counter_value=c.n
                WHEN NOT MATCHED THEN INSERT (company_id,counter_name,counter_value) VALUES(c.id,'tender',c.n)
                """)) {
            statement.setInt(1, number);
            statement.setInt(2, company);
            if (statement.executeUpdate() != 1) throw new SQLException("Missing quotation number counter");
        }
    }

    private static Header header(long id, SSTender tender) {
        return new Header(id, tender.getNumber(), tender.getLocalDate(), tender.getCustomerNr(),
                tender.getCustomerName(), tender.getOrderNr());
    }

    private static void requireUnlinked(SSTender tender) {
        if (tender.getOrderNr() != null) throw new IllegalArgumentException("En orderkopplad offert är skrivskyddad.");
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Tender writes require a caller-owned serializable transaction");
        }
    }
}
