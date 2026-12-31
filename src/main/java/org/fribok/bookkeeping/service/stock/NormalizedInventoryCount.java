package org.fribok.bookkeeping.service.stock;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;

import se.swedsoft.bookkeeping.data.SSInventory;
import se.swedsoft.bookkeeping.data.SSInventoryRow;
import se.swedsoft.bookkeeping.data.SSProduct;

/** Records one physical count document without changing reservations or purchase orders. */
public final class NormalizedInventoryCount {
    public record Line(String product, int counted) {}
    public record Draft(LocalDate date, String note, List<Line> lines) {
        public Draft { lines = List.copyOf(lines); }
        public Draft(LocalDate date, String note, String product, int counted) {
            this(date, note, List.of(new Line(product, counted)));
        }
    }
    public record Balance(Line line, long productId, String description, int onHand, int reserved, int ordered,
            int change) {}
    public record Preview(Draft draft, int number, List<Balance> balances) {
        public Preview { balances = List.copyOf(balances); }
    }
    public record Created(long id, int number) {}

    private final Connection connection;
    private final int company;

    public NormalizedInventoryCount(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
    }

    /** Reads one consistent balance per distinct article. */
    public Preview preview(Draft draft) throws SQLException {
        requireTransaction(connection);
        if (draft.date() == null || draft.lines().isEmpty() || (draft.note() != null && draft.note().length() > 4096)) {
            throw new IllegalArgumentException("Ange datum och minst en artikelrad. Texten får ha högst 4096 tecken.");
        }
        var register = new NormalizedRegisterStore(connection);
        var products = register.getProducts(company);
        var identities = register.productDescriptions(company);
        var stock = new NormalizedStockStore(connection).read(company, products);
        var seen = new HashSet<String>();
        var balances = new ArrayList<Balance>();
        for (var line : draft.lines()) {
            if (line.counted() < 0 || !seen.add(line.product())) {
                throw new IllegalArgumentException("Ange ett icke-negativt antal och bara en rad per artikel.");
            }
            var product = product(products, line.product());
            var identity = identities.stream().filter(p -> Objects.equals(p.number(), line.product()))
                    .findFirst().orElseThrow();
            int onHand = stock.getQuantity(product);
            balances.add(new Balance(line, identity.id(), identity.description(), onHand,
                    stock.getReserved(product), stock.getOrdered(product), checked((long) line.counted() - onHand)));
        }
        return new Preview(draft, nextNumber(connection, company), balances);
    }

    /** Rechecks the preview and verifies stock effects before the caller commits. */
    public Created create(Preview expected) throws SQLException {
        if (!expected.equals(preview(expected.draft()))) {
            throw new IllegalArgumentException("Lagerunderlaget har ändrats. Granska inventeringen igen.");
        }
        var document = document(expected.number(), expected.draft().date(), expected.draft().note());
        for (var balance : expected.balances()) {
            addRow(document, balance.line().product(), balance.onHand(), balance.change());
        }
        long id = new NormalizedStockDocumentStore(connection).addInventory(company, document);
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var after = new NormalizedStockStore(connection).read(company, products);
        for (var balance : expected.balances()) {
            verify(after, product(products, balance.line().product()), balance.line().counted(), balance.reserved(),
                    balance.ordered());
        }
        return new Created(id, expected.number());
    }

    static void requireTransaction(Connection connection) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Stock adjustment requires a caller-owned serializable transaction");
        }
    }

    static SSProduct product(List<SSProduct> products, String number) {
        var matches = products.stream().filter(p -> Objects.equals(p.getNumber(), number)).toList();
        if (number == null || number.isBlank() || matches.size() != 1 || !matches.getFirst().isStockProduct()
                || matches.getFirst().isExpired() || matches.getFirst().isParcel()) {
            throw new IllegalArgumentException("Välj en unik, aktiv lagerartikel som inte är ett paket: " + number);
        }
        return matches.getFirst();
    }

    static int checked(long quantity) {
        if (quantity < Integer.MIN_VALUE || quantity > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Lagerantalet eller differensen ryms inte i inventeringsraden.");
        }
        return (int) quantity;
    }

    static SSInventory document(int number, LocalDate date, String note) {
        var result = SSInventory.forPersistence();
        result.setNumber(number);
        result.setLocalDate(date);
        result.setText(note);
        return result;
    }

    static void addRow(SSInventory document, String product, int onHand, int change) {
        var row = new SSInventoryRow();
        row.setProductNr(product);
        row.setStockQuantity(onHand);
        row.setChange(change);
        document.getRows().add(row);
    }

    static void verify(se.swedsoft.bookkeeping.data.SSStock stock, SSProduct product, int onHand, int reserved,
            int ordered) throws SQLException {
        if (stock.getQuantity(product) != onHand || stock.getReserved(product) != reserved
                || stock.getOrdered(product) != ordered) {
            throw new SQLException("Lagersaldot kunde inte verifieras efter justeringen.");
        }
    }

    static int nextNumber(Connection connection, int company) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT COALESCE(MAX(i.number), 0) FROM inventory i JOIN company c ON i.company_id=c.id
                WHERE c.legacy_id=?
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                rows.next();
                long next = Math.max(0, rows.getLong(1)) + 1;
                if (next > Integer.MAX_VALUE) throw new IllegalArgumentException("Inga fler inventeringsnummer kan tilldelas.");
                return (int) next;
            }
        }
    }
}
