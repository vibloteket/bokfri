package org.fribok.bookkeeping.service.stock;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryDocument;
import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind;
import org.fribok.bookkeeping.dataformat.NormalizedStockStore;

/** Appends a linked inverse stock movement; never rewrites the original document. */
public final class NormalizedStockCorrection {
    public record Draft(HistoryKind kind, long sourceId, LocalDate date, String reason) {}
    public record Balance(long productId, String product, int onHand, int after, int reserved, int ordered, int change) {}
    public record Preview(Draft draft, HistoryDocument source, int number, List<Balance> balances) {
        public Preview { balances = List.copyOf(balances); }
    }
    public record Link(HistoryKind kind, long sourceId, long correctionId, Integer number) {}

    private final Connection sql;
    private final int company;

    public NormalizedStockCorrection(Connection sql, int company) {
        this.sql = sql;
        this.company = company;
    }

    /** Finds the original or its linked correction for stock history. */
    public Optional<Link> link(HistoryKind kind, long id) throws SQLException {
        try (var query = sql.prepareStatement("""
                SELECT l.inventory_id,l.indelivery_id,l.outdelivery_id,l.correction_id,i.number
                FROM stock_correction l JOIN company c ON c.id=l.company_id
                JOIN inventory i ON i.id=l.correction_id AND i.company_id=c.id
                WHERE c.legacy_id=? AND (
                """ + "l." + column(kind) + "=?" + (kind == HistoryKind.INVENTORY ? " OR l.correction_id=?" : "") + ")")) {
            query.setInt(1, company);
            query.setLong(2, id);
            if (kind == HistoryKind.INVENTORY) query.setLong(3, id);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                for (var type : HistoryKind.values()) {
                    var source = rows.getObject(column(type), Long.class);
                    if (source != null) return Optional.of(new Link(type, source, rows.getLong(4),
                            rows.getObject(5, Integer.class)));
                }
                throw new SQLException("Missing stock correction source");
            }
        }
    }

    /** Reviews the exact original, signed inverse quantities and current stock. */
    public Preview preview(Draft draft) throws SQLException {
        NormalizedInventoryCount.requireTransaction(sql);
        if (draft.date() == null || draft.reason() == null || draft.reason().isBlank() || draft.reason().length() > 4096) {
            throw new IllegalArgumentException("Ange rättelsedatum och en orsak på högst 4096 tecken.");
        }
        var source = new NormalizedStockDocumentStore(sql).historyDocument(company, draft.kind(), draft.sourceId())
                .orElseThrow(() -> new IllegalArgumentException("Lagerdokumentet finns inte i valt företag."));
        if (source.header().date() == null || draft.date().isBefore(source.header().date()) || source.lines().isEmpty()) {
            throw new IllegalArgumentException("Källan måste ha datum och rader. Rättelsedatum får inte ligga före källdatum.");
        }
        if (link(draft.kind(), draft.sourceId()).isPresent()) {
            throw new IllegalArgumentException("Dokumentet är redan rättat eller är självt en rättelse.");
        }
        if (draft.kind() == HistoryKind.INDELIVERY) requireStandalone(draft.sourceId());
        var quantities = new LinkedHashMap<String, Long>();
        for (var row : source.lines()) {
            if (row.changeQuantity() == null) {
                throw new IllegalArgumentException("Källdokumentet har en rad utan ändringsantal.");
            }
            long delta = draft.kind() == HistoryKind.OUTDELIVERY ? row.changeQuantity() : -(long) row.changeQuantity();
            quantities.merge(row.product(), delta, Math::addExact);
        }
        var register = new NormalizedRegisterStore(sql);
        var products = register.getProducts(company);
        var identities = register.productDescriptions(company);
        var stock = new NormalizedStockStore(sql).read(company, products);
        var balances = new ArrayList<Balance>();
        for (var entry : quantities.entrySet()) {
            String number = entry.getKey();
            var product = NormalizedInventoryCount.product(products, number);
            int onHand = stock.getQuantity(product);
            int change = NormalizedInventoryCount.checked(entry.getValue());
            int after = NormalizedInventoryCount.checked((long) onHand + change);
            int reserved = stock.getReserved(product);
            if (draft.kind() != HistoryKind.INVENTORY && change < 0 && after < Math.max(0, reserved)) {
                throw new IllegalArgumentException("Rättelsen skulle ta lager som inte är disponibelt: " + number);
            }
            long identity = identities.stream().filter(p -> number.equals(p.number())).findFirst().orElseThrow().id();
            balances.add(new Balance(identity, number, onHand, after, reserved, stock.getOrdered(product), change));
        }
        return new Preview(draft, source, NormalizedInventoryCount.nextNumber(sql, company), balances);
    }

    /** Saves the inverse movement and its source link in the same transaction. */
    public Link confirm(Preview expected) throws SQLException {
        if (!expected.equals(preview(expected.draft()))) {
            throw new IllegalArgumentException("Lagerunderlaget har ändrats. Granska rättelsen igen.");
        }
        var draft = expected.draft();
        var correction = NormalizedInventoryCount.document(expected.number(), draft.date(), draft.reason());
        for (var balance : expected.balances()) {
            NormalizedInventoryCount.addRow(correction, balance.product(), balance.onHand(), balance.change());
        }
        long id = new NormalizedStockDocumentStore(sql).addInventory(company, correction);
        try (var add = sql.prepareStatement("INSERT INTO stock_correction(correction_id,company_id,"
                + column(draft.kind()) + ") SELECT ?,id,? FROM company WHERE legacy_id=?")) {
            add.setLong(1, id);
            add.setLong(2, draft.sourceId());
            add.setInt(3, company);
            if (add.executeUpdate() != 1) throw new SQLException("Rättelsen kunde inte länkas till källdokumentet.");
        }
        var products = new NormalizedRegisterStore(sql).getProducts(company);
        var stock = new NormalizedStockStore(sql).read(company, products);
        for (var balance : expected.balances()) {
            NormalizedInventoryCount.verify(stock, NormalizedInventoryCount.product(products, balance.product()),
                    balance.after(), balance.reserved(), balance.ordered());
        }
        return new Link(draft.kind(), draft.sourceId(), id, expected.number());
    }

    private void requireStandalone(long id) throws SQLException {
        try (var query = sql.prepareStatement("""
                SELECT indelivery_id FROM purchase_receipt WHERE indelivery_id=?
                UNION ALL SELECT indelivery_id FROM purchase_receipt_line WHERE indelivery_id=?
                UNION ALL SELECT indelivery_id FROM purchase_receipt_invoice WHERE indelivery_id=?
                """)) {
            for (int i = 1; i <= 3; i++) query.setLong(i, id);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("En kvitterad orderinleverans kan inte lagerrättas här.");
            }
        }
    }

    private static String column(HistoryKind kind) {
        return switch (kind) {
            case INVENTORY -> "inventory_id";
            case INDELIVERY -> "indelivery_id";
            case OUTDELIVERY -> "outdelivery_id";
        };
    }
}
