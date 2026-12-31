package org.fribok.bookkeeping.service.order;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSaleDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;
import org.fribok.bookkeeping.service.invoice.InvoiceValidator;

import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSOrder;
import se.swedsoft.bookkeeping.data.base.SSSale;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;

/** Converts exactly one reviewed sale document inside a caller-owned serializable transaction. */
public final class NormalizedSaleConversion {
    public record Row(String article, String description, BigDecimal quantity, BigDecimal price, BigDecimal discount) {}
    public record Stock(String article, int before, int after, int reservedBefore, int reservedAfter, int ordered) {}
    public record Preview(long sourceId, int sourceNumber, int number, String customer, LocalDate date,
            LocalDate dueDate, BigDecimal total, List<Row> rows, List<Stock> stock) {
        public Preview { rows = List.copyOf(rows); stock = List.copyOf(stock); }
    }
    public record Created(long id, int number) {}
    private record Prepared<T extends SSSale>(T document, Preview preview) {}

    private final Connection connection;
    private final int company;
    private final NormalizedSaleDocumentStore sales;
    private final NormalizedInvoiceStore invoices;

    public NormalizedSaleConversion(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
        sales = new NormalizedSaleDocumentStore(connection);
        invoices = new NormalizedInvoiceStore(connection);
    }

    public Preview previewOrder(NormalizedTenders.Review source, LocalDate date) throws SQLException {
        return prepareOrder(source, date).preview();
    }

    public Preview previewInvoice(NormalizedCustomerOrders.Review source, LocalDate date, List<SSAccount> accounts,
            boolean rounding) throws SQLException {
        return prepareInvoice(source, date, accounts, rounding).preview();
    }

    public Created createOrder(NormalizedTenders.Review source, Preview expected) throws SQLException {
        var prepared = prepareOrder(source, expected.date());
        requireSame(expected, prepared.preview());
        long id = sales.addOrder(company, prepared.document());
        link("tender", "order_number", expected);
        verifyStock(expected.stock());
        return new Created(id, expected.number());
    }

    public Created createInvoice(NormalizedCustomerOrders.Review source, Preview expected, List<SSAccount> accounts,
            boolean rounding) throws SQLException {
        var prepared = prepareInvoice(source, expected.date(), accounts, rounding);
        requireSame(expected, prepared.preview());
        long id = invoices.addInvoice(company, prepared.document());
        link("customer_order", "invoice_number", expected);
        verifyStock(expected.stock());
        return new Created(id, expected.number());
    }

    private Prepared<SSOrder> prepareOrder(NormalizedTenders.Review source, LocalDate date) throws SQLException {
        requireTransaction();
        var tender = new NormalizedTenders(connection, company).current(source);
        if (tender.getOrderNr() != null) throw invalid("Offerten är redan orderkopplad.");
        requireSource("tender", tender, date);
        var order = SSOrder.forPersistence();
        order.copyFrom(tender);
        order.setNumber(new NormalizedCustomerOrders(connection, company).nextNumber());
        order.setCurrencyRate(tender.getCurrencyRate());
        order.setLocalDate(date);
        order.setPrinted(false);
        return new Prepared<>(order, preview(source.header().id(), tender.getNumber(), order, null, null, false));
    }

    private Prepared<SSInvoice> prepareInvoice(NormalizedCustomerOrders.Review source, LocalDate date,
            List<SSAccount> accounts, boolean rounding) throws SQLException {
        requireTransaction();
        var order = new NormalizedCustomerOrders(connection, company).current(source);
        if (source.header().linked()) throw invalid("Kundordern är redan fakturakopplad.");
        requireSource("customer_order", order, date);
        var invoice = SSInvoice.forPersistence();
        invoice.copyFrom(order);
        invoice.setNumber(invoices.nextInvoiceNumber(company));
        if (invoice.getNumber() <= 0) throw invalid("Inga fler fakturanummer kan tilldelas.");
        invoice.setLocalDate(date);
        invoice.setDueDate();
        invoice.setCurrencyRate(order.getCurrencyRate());
        invoice.setYourOrderNumber(order.getYourOrderNumber());
        invoice.setOrderNumbers(order.getNumber().toString());
        invoice.setType(SSInvoiceType.NORMAL);
        invoice.setPrinted(false);
        invoice.setEntered(false);
        invoice.setStockInfluencing(true);
        for (var row : invoice.getRows()) {
            if (row.getProductNr() == null && row.getAccountNr() == null) {
                row.setAccountNr(invoice.getDefaultAccount(SSDefaultAccount.Sales));
            }
        }
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var validation = InvoiceValidator.validateWithProducts(invoice, accounts, products);
        if (!validation.valid()) throw invalid(validation.issues().getFirst().message());
        return new Prepared<>(invoice, preview(source.header().id(), order.getNumber(), invoice,
                invoice.getLocalDueDate(), SSSaleMath.getTotalSum(invoice, rounding), true));
    }

    private void requireSource(String table, SSSale source, LocalDate date) throws SQLException {
        if (source.getNumber() == null || source.getNumber() <= 0 || source.getLocalDate() == null
                || date == null || date.isBefore(source.getLocalDate()) || source.getRows().isEmpty()) {
            throw invalid("Källan måste ha nummer, datum och rader. Måldatum får inte ligga före källdatum.");
        }
        try (var query = connection.prepareStatement("SELECT COUNT(*) FROM " + table
                + " WHERE number=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            query.setInt(1, source.getNumber());
            query.setInt(2, company);
            try (var rows = query.executeQuery()) {
                rows.next();
                if (rows.getInt(1) != 1) throw invalid("Källans dokumentnummer är inte unikt i företaget.");
            }
        }
    }

    private Preview preview(long sourceId, int sourceNumber, SSSale target, LocalDate due, BigDecimal total,
            boolean invoice) throws SQLException {
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var units = new LinkedHashMap<String, Long>();
        var rows = new ArrayList<Row>();
        for (var row : target.getRows()) {
            String article = row.getProductNr();
            if (row.getQuantity() == null || row.getQuantity().signum() <= 0 || row.getUnitprice() == null
                    || row.getUnitprice().signum() < 0 || row.getDescription() == null || row.getDescription().isBlank()) {
                throw invalid("Källdokumentet har en ofullständig rad.");
            }
            rows.add(new Row(article, row.getDescription(), row.getQuantity(), row.getUnitprice(), row.getDiscount()));
            if (article == null) {
                // The stock projection also reads numeric quantities on free-text order rows.
                whole(row.getQuantity(), row.getDescription());
                continue;
            }
            var matches = products.stream().filter(p -> article.equals(p.getNumber())).toList();
            if (matches.size() != 1 || matches.getFirst().isExpired() || matches.getFirst().isParcel()) {
                throw invalid("Välj unika, aktiva artiklar som inte är paket: " + article);
            }
            units.merge(article, (long) whole(row.getQuantity(), article), Math::addExact);
        }
        var current = new NormalizedStockStore(connection).read(company, products);
        var impact = new ArrayList<Stock>();
        for (var product : products) {
            Long qty = units.get(product.getNumber());
            if (qty == null) continue;
            int onHand = current.getQuantity(product), reserved = current.getReserved(product);
            impact.add(new Stock(product.getNumber(), onHand, checked(onHand - (invoice && product.isStockProduct() ? qty : 0)), reserved,
                    checked(reserved + (invoice ? -qty : qty)), current.getOrdered(product)));
        }
        return new Preview(sourceId, sourceNumber, target.getNumber(), target.getCustomerNr(), target.getLocalDate(),
                due, total, rows, impact);
    }

    private void verifyStock(List<Stock> expected) throws SQLException {
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var current = new NormalizedStockStore(connection).read(company, products);
        for (var balance : expected) {
            var product = products.stream().filter(p -> Objects.equals(balance.article(), p.getNumber()))
                    .findFirst().orElseThrow();
            if (current.getQuantity(product) != balance.after() || current.getReserved(product) != balance.reservedAfter()
                    || current.getOrdered(product) != balance.ordered()) {
                throw new SQLException("Lagersaldot kunde inte verifieras efter konvertering.");
            }
        }
    }

    private void link(String table, String column, Preview expected) throws SQLException {
        try (var update = connection.prepareStatement("UPDATE " + table + " SET " + column + "=? WHERE id=? AND "
                + column + " IS NULL AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            update.setInt(1, expected.number());
            update.setLong(2, expected.sourceId());
            update.setInt(3, company);
            if (update.executeUpdate() != 1) throw new SQLException("Källdokumentet kunde inte kopplas.");
        }
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Conversion requires a caller-owned serializable transaction");
        }
    }

    private static void requireSame(Preview expected, Preview actual) {
        if (!expected.equals(actual)) throw invalid("Underlaget har ändrats. Granska konverteringen igen.");
    }

    private static int whole(BigDecimal qty, String article) {
        try {
            return qty.intValueExact();
        } catch (ArithmeticException ex) {
            throw invalid("Antalet måste vara ett heltal inom tillåtet intervall: " + article);
        }
    }

    private static int checked(long amount) {
        if (amount < Integer.MIN_VALUE || amount > Integer.MAX_VALUE) throw invalid("Lagersaldot ryms inte.");
        return (int) amount;
    }

    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
