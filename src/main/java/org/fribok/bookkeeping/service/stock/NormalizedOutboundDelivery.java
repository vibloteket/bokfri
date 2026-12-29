package org.fribok.bookkeeping.service.stock;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;
import se.swedsoft.bookkeeping.data.SSOutdelivery;
import se.swedsoft.bookkeeping.data.SSOutdeliveryRow;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/** Standalone dispatches, without order links or accounting entries. */
public final class NormalizedOutboundDelivery {
    public record Line(String product, int quantity) {}
    public record Draft(LocalDate date, String note, List<Line> lines) {
        public Draft { lines = List.copyOf(lines); }
    }
    public record Balance(long productId, String product, String description, int onHand, int reserved,
            int ordered, int dispatch) {
        public long available() { return (long) onHand - reserved; }
    }
    public record Preview(Draft draft, int number, List<Balance> balances) {
        public Preview { balances = List.copyOf(balances); }
    }
    public record Created(long id, int number) {}

    private final Connection connection;
    private final int company;

    public NormalizedOutboundDelivery(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
    }

    public Preview preview(Draft draft) throws SQLException {
        requireTransaction();
        if (draft.date() == null || draft.lines().isEmpty() || (draft.note() != null && draft.note().length() > 4096)) {
            throw new IllegalArgumentException("Ange datum och minst en artikelrad. Texten får ha högst 4096 tecken.");
        }
        var quantities = new LinkedHashMap<String, Long>();
        for (var line : draft.lines()) {
            if (line.product() == null || line.product().isBlank() || line.quantity() <= 0) {
                throw new IllegalArgumentException("Ange artikelnummer och ett positivt heltalsantal på varje rad.");
            }
            quantities.merge(line.product(), (long) line.quantity(), Long::sum);
        }
        var register = new NormalizedRegisterStore(connection);
        var products = register.getProducts(company);
        var identities = register.productDescriptions(company);
        var totals = new NormalizedStockStore(connection).read(company, products);
        var balances = new ArrayList<Balance>();
        for (var entry : quantities.entrySet()) {
            String number = entry.getKey();
            var matches = products.stream().filter(p -> Objects.equals(p.getNumber(), number)).toList();
            if (matches.size() != 1 || !matches.getFirst().isStockProduct()
                    || matches.getFirst().isExpired() || matches.getFirst().isParcel()) {
                throw new IllegalArgumentException("Välj en unik, aktiv lagerartikel som inte är ett paket: " + number);
            }
            var product = matches.getFirst();
            var identity = identities.stream().filter(p -> Objects.equals(p.number(), number)).findFirst().orElseThrow();
            int onHand = totals.getQuantity(product);
            int reserved = totals.getReserved(product);
            long amount = entry.getValue();
            if (amount > Integer.MAX_VALUE || amount > onHand || amount > (long) onHand - reserved) {
                throw new IllegalArgumentException("Otillräckligt fysiskt eller disponibelt lager för artikel " + number);
            }
            balances.add(new Balance(identity.id(), number, identity.description(), onHand, reserved,
                    totals.getOrdered(product), (int) amount));
        }
        return new Preview(draft, nextNumber(), balances);
    }

    /** Rechecks the entire preview and verifies stock effects before the caller commits. */
    public Created create(Preview expected) throws SQLException {
        if (!expected.equals(preview(expected.draft()))) {
            throw new IllegalArgumentException("Lagerunderlaget har ändrats. Granska utleveransen igen.");
        }
        var delivery = SSOutdelivery.forPersistence();
        delivery.setNumber(expected.number());
        delivery.setLocalDate(expected.draft().date());
        delivery.setText(expected.draft().note());
        for (var line : expected.draft().lines()) {
            var row = new SSOutdeliveryRow();
            row.setProductNr(line.product());
            row.setChange(line.quantity());
            delivery.getRows().add(row);
        }
        long id = new NormalizedStockDocumentStore(connection).addOutdelivery(company, delivery);
        var products = new NormalizedRegisterStore(connection).getProducts(company);
        var after = new NormalizedStockStore(connection).read(company, products);
        for (var balance : expected.balances()) {
            var product = products.stream().filter(p -> balance.product().equals(p.getNumber())).findFirst().orElseThrow();
            if (after.getQuantity(product) != balance.onHand() - balance.dispatch()
                    || after.getReserved(product) != balance.reserved() || after.getOrdered(product) != balance.ordered()) {
                throw new SQLException("Lagersaldot kunde inte verifieras efter utleverans.");
            }
        }
        return new Created(id, expected.number());
    }

    private int nextNumber() throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT COALESCE(MAX(d.number), 0) FROM outdelivery d JOIN company c ON d.company_id=c.id
                WHERE c.legacy_id=?
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                rows.next();
                long next = Math.max(0, rows.getLong(1)) + 1;
                if (next > Integer.MAX_VALUE) throw new IllegalArgumentException("Inga fler utleveransnummer kan tilldelas.");
                return (int) next;
            }
        }
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Outbound delivery requires a caller-owned serializable transaction");
        }
    }
}
