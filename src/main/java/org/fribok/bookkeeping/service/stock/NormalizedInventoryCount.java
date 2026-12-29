package org.fribok.bookkeeping.service.stock;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;
import se.swedsoft.bookkeeping.data.SSInventory;
import se.swedsoft.bookkeeping.data.SSInventoryRow;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;

/** Records a single physical count as a stock delta, without changing reservations or orders. */
public final class NormalizedInventoryCount {
    public record Draft(LocalDate date, String note, String product, int counted) {}
    public record Preview(Draft draft, int number, long productId, String description,
            int onHand, int reserved, int ordered, int change) {}
    public record Created(long id, int number) {}

    private final Connection connection;
    private final int company;

    public NormalizedInventoryCount(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
    }

    public Preview preview(Draft draft) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Inventory count requires a caller-owned serializable transaction");
        }
        if (draft.date() == null || draft.product() == null || draft.product().isBlank() || draft.counted() < 0
                || (draft.note() != null && draft.note().length() > 4096)) {
            throw new IllegalArgumentException("Ange datum, artikelnummer och ett icke-negativt heltalsantal. Texten får ha högst 4096 tecken.");
        }
        var register = new NormalizedRegisterStore(connection);
        var products = register.getProducts(company);
        var matches = products.stream().filter(p -> Objects.equals(p.getNumber(), draft.product())).toList();
        if (matches.size() != 1 || !matches.getFirst().isStockProduct()
                || matches.getFirst().isExpired() || matches.getFirst().isParcel()) {
            throw new IllegalArgumentException("Välj en unik, aktiv lagerartikel som inte är ett paket.");
        }
        var product = matches.getFirst();
        var identity = register.productDescriptions(company).stream()
                .filter(p -> Objects.equals(p.number(), draft.product())).findFirst().orElseThrow();
        var stock = new NormalizedStockStore(connection).read(company, products);
        int onHand = stock.getQuantity(product);
        long change = (long) draft.counted() - onHand;
        if (change < Integer.MIN_VALUE || change > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Lagerdifferensen ryms inte i inventeringsraden.");
        }
        return new Preview(draft, nextNumber(), identity.id(), identity.description(), onHand,
                stock.getReserved(product), stock.getOrdered(product), (int) change);
    }

    /** Rechecks the preview and verifies stock effects before the caller commits. */
    public Created create(Preview expected) throws SQLException {
        if (!expected.equals(preview(expected.draft()))) {
            throw new IllegalArgumentException("Lagerunderlaget har ändrats. Granska inventeringen igen.");
        }
        var draft = expected.draft();
        var inventory = SSInventory.forPersistence();
        inventory.setNumber(expected.number());
        inventory.setLocalDate(draft.date());
        inventory.setText(draft.note());
        var row = new SSInventoryRow();
        row.setProductNr(draft.product());
        row.setStockQuantity(expected.onHand());
        row.setChange(expected.change());
        inventory.getRows().add(row);
        long id = new NormalizedStockDocumentStore(connection).addInventory(company, inventory);
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var product = products.stream().filter(p -> draft.product().equals(p.getNumber())).findFirst().orElseThrow();
        var after = new NormalizedStockStore(connection).read(company, products);
        if (after.getQuantity(product) != draft.counted() || after.getReserved(product) != expected.reserved()
                || after.getOrdered(product) != expected.ordered()) {
            throw new SQLException("Lagersaldot kunde inte verifieras efter inventering.");
        }
        return new Created(id, expected.number());
    }

    private int nextNumber() throws SQLException {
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
