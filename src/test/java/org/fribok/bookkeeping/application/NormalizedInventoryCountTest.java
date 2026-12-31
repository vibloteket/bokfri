package org.fribok.bookkeeping.application;

import org.fribok.bookkeeping.dataformat.NormalizedStockDocumentStore.HistoryKind;
import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt;
import org.fribok.bookkeeping.service.stock.NormalizedInventoryCount.Draft;
import org.fribok.bookkeeping.service.stock.NormalizedInventoryCount.Line;
import org.fribok.bookkeeping.service.stock.NormalizedOutboundDelivery;
import org.fribok.bookkeeping.service.stock.NormalizedStockCorrection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.CLOCK;
import static org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.seedPurchases;
import static org.junit.jupiter.api.Assertions.*;

class NormalizedInventoryCountTest {
    private static final LocalDate DATE = LocalDate.of(2026, 3, 5);

    @Test
    void countRechecksStockRollsBackOnFailureAndSurvivesReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("inventory-count");
        long inventoryId;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE inventory_row ADD CONSTRAINT inventory_test CHECK(change_quantity > 0)");
                    sql.executeUpdate("""
                            INSERT INTO customer_order(legacy_id,company_id,tax_free,eu_sale_commodity,
                                eu_sale_third_party_commodity,printed,hide_unit_price)
                            SELECT 1,id,FALSE,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                            """);
                    sql.executeUpdate("""
                            INSERT INTO customer_order_row(order_id,company_id,row_number,product_number,quantity)
                            SELECT id,company_id,0,'ITEM',1 FROM customer_order
                            """);
                }
                f.anchor.commit();
                var selected = owner.select(71, 11);
                var before = f.snapshot();
                assertThrows(IllegalArgumentException.class,
                        () -> selected.previewInventoryCount(new Draft(DATE, null, "ITEM", -1)));
                assertThrows(IllegalArgumentException.class,
                        () -> selected.previewInventoryCount(new Draft(DATE.minusYears(1), null, "ITEM", 0)));
                var draft = new Draft(DATE, "Counted ", "ITEM", 0);
                var preview = selected.previewInventoryCount(draft);
                assertEquals(List.of(2, 1, 3, -2), List.of(preview.value().balances().getFirst().onHand(), preview.value().balances().getFirst().reserved(),
                        preview.value().balances().getFirst().ordered(), preview.value().balances().getFirst().change()));
                assertEquals(before, f.snapshot());
                assertThrows(SQLException.class, () -> selected.createInventoryCount(preview));
                assertFalse(owner.isBlocked());
                assertEquals(before, f.snapshot());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE inventory_row DROP CONSTRAINT inventory_test");
                    sql.executeUpdate("UPDATE indelivery_row SET change_quantity=4");
                }
                f.anchor.commit();
                assertThrows(IllegalArgumentException.class, () -> selected.createInventoryCount(preview));
                var reviewed = selected.previewInventoryCount(draft);
                var other = owner.select(72, 12);
                assertThrows(IllegalArgumentException.class, () -> other.createInventoryCount(reviewed));
                assertThrows(SQLException.class, () -> selected.createInventoryCount(reviewed));
                var active = owner.select(71, 11);
                var fresh = active.previewInventoryCount(draft);
                var beforeSave = f.snapshot();
                var created = active.createInventoryCount(fresh);
                inventoryId = created.id();
                assertEquals(1, created.number());
                assertThrows(IllegalArgumentException.class, () -> active.createInventoryCount(fresh));
                var after = f.snapshot();
                after.put("INVENTORY", beforeSave.get("INVENTORY"));
                after.put("INVENTORY_ROW", beforeSave.get("INVENTORY_ROW"));
                assertEquals(beforeSave, after);
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var active = owner.select(71, 11);
                var document = active.stockHistoryDocument(HistoryKind.INVENTORY, inventoryId).orElseThrow();
                assertEquals("Counted ", document.header().text());
                assertEquals(4, document.lines().getFirst().stockQuantity());
                assertEquals(-4, document.lines().getFirst().changeQuantity());
                var stock = active.stockOverview().stream().filter(row -> "ITEM".equals(row.number())).findFirst().orElseThrow();
                assertEquals(List.of(0, 1, -1, 3), List.of(stock.onHand(), stock.reserved(), stock.available(), stock.ordered()));
                assertTrue(owner.select(72, 12).stockHistoryDocument(HistoryKind.INVENTORY, inventoryId).isEmpty());
            }
        }
    }

    @Test
    void multiCountAndCorrectionsPersistAfterReopenWithoutOverwritingSources(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("stock-correction");
        long inventoryId;
        long auditId;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE inventory_row ADD CONSTRAINT late_test CHECK(row_number=0)");
                    sql.executeUpdate("""
                            INSERT INTO customer_order(legacy_id,company_id,tax_free,eu_sale_commodity,
                                eu_sale_third_party_commodity,printed,hide_unit_price)
                            SELECT 1,id,FALSE,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                            """);
                    sql.executeUpdate("""
                            INSERT INTO customer_order_row(order_id,company_id,row_number,product_number,quantity)
                            SELECT id,company_id,0,'ITEM',1 FROM customer_order
                            """);
                }
                f.anchor.commit();
                var active = owner.select(71, 11);
                var draft = new Draft(DATE, "Both aisles", List.of(new Line("ITEM", 7), new Line("ITEM-2", 4)));
                assertThrows(IllegalArgumentException.class, () -> active.previewInventoryCount(
                        new Draft(DATE, null, List.of(new Line("ITEM", 7), new Line("ITEM", 8)))));
                var preview = active.previewInventoryCount(draft);
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> active.createInventoryCount(preview));
                assertEquals(before, f.snapshot());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE inventory_row DROP CONSTRAINT late_test");
                }
                f.anchor.commit();
                inventoryId = active.createInventoryCount(preview).id();
                var original = active.stockHistoryDocument(HistoryKind.INVENTORY, inventoryId).orElseThrow();
                assertEquals(List.of(5, 4), original.lines().stream().map(row -> row.changeQuantity()).toList());
                var out = active.createOutboundDelivery(active.previewOutboundDelivery(new NormalizedOutboundDelivery.Draft(
                        DATE, "Dispatch", List.of(new NormalizedOutboundDelivery.Line("ITEM", 2)))));
                var outDraft = new NormalizedStockCorrection.Draft(HistoryKind.OUTDELIVERY, out.id(), DATE, "Returned");
                var oldDispatchReview = active.previewStockCorrection(outDraft);
                var reversalDraft = new NormalizedStockCorrection.Draft(HistoryKind.INVENTORY, inventoryId, DATE, "Wrong aisle");
                var reversal = active.previewStockCorrection(reversalDraft);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE stock_correction ADD CONSTRAINT fail_link CHECK (correction_id < 0)");
                }
                f.anchor.commit();
                var beforeCorrection = f.snapshot();
                assertThrows(SQLException.class, () -> active.confirmStockCorrection(reversal));
                assertEquals(beforeCorrection, f.snapshot());
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("ALTER TABLE stock_correction DROP CONSTRAINT fail_link");
                }
                f.anchor.commit();
                auditId = active.confirmStockCorrection(active.previewStockCorrection(reversalDraft)).correctionId();
                assertEquals(original, active.stockHistoryDocument(HistoryKind.INVENTORY, inventoryId).orElseThrow());
                assertThrows(IllegalArgumentException.class, () -> active.confirmStockCorrection(oldDispatchReview));
                var fresh = active.previewStockCorrection(outDraft);
                active.confirmStockCorrection(fresh);
                assertThrows(IllegalArgumentException.class, () -> active.confirmStockCorrection(fresh));
                assertThrows(IllegalArgumentException.class, () -> active.previewStockCorrection(outDraft));
                assertThrows(IllegalArgumentException.class, () -> active.previewStockCorrection(
                        new NormalizedStockCorrection.Draft(HistoryKind.INVENTORY, auditId, DATE, "Not allowed")));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""), CLOCK)) {
                var active = owner.select(71, 11);
                var source = active.stockCorrectionLink(HistoryKind.INVENTORY, inventoryId).orElseThrow();
                assertEquals(auditId, source.correctionId());
                assertEquals(source, active.stockCorrectionLink(HistoryKind.INVENTORY, auditId).orElseThrow());
                assertEquals("Wrong aisle", active.stockHistoryDocument(HistoryKind.INVENTORY, auditId)
                        .orElseThrow().header().text());
                var balances = active.stockOverview();
                assertEquals(List.of(2, 1, 3), balances.stream().filter(row -> "ITEM".equals(row.number()))
                        .map(row -> List.of(row.onHand(), row.reserved(), row.ordered())).findFirst().orElseThrow());
                assertEquals(List.of(0, 0, 0), balances.stream().filter(row -> "ITEM-2".equals(row.number()))
                        .map(row -> List.of(row.onHand(), row.reserved(), row.ordered())).findFirst().orElseThrow());
                assertTrue(owner.select(72, 12).stockCorrectionLink(HistoryKind.INVENTORY, auditId).isEmpty());
            }
        }
    }

    @Test
    void standaloneInboundMayBeReversedButNotAnAllocatedPurchaseDelivery() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedPurchases(f);
            var active = owner.select(71, 11);
            var order = active.createPurchase(new NormalizedPurchaseReceipt.OrderDraft("SUP", DATE, List.of(
                    new NormalizedPurchaseReceipt.Line("ITEM", 2, java.math.BigDecimal.ONE))));
            active.receivePurchase(order, DATE);
            var delivery = active.purchaseHistory(order.id()).getFirst();
            var forbidden = assertThrows(IllegalArgumentException.class, () -> active.previewStockCorrection(
                    new NormalizedStockCorrection.Draft(HistoryKind.INDELIVERY, delivery.deliveryId(), DATE, "No")));
            assertTrue(forbidden.getMessage().contains("kvitterad orderinleverans"));
            var standalone = active.stockHistory(HistoryKind.INDELIVERY).stream()
                    .filter(header -> header.id() != delivery.deliveryId()).findFirst().orElseThrow();
            var correction = active.confirmStockCorrection(active.previewStockCorrection(
                    new NormalizedStockCorrection.Draft(HistoryKind.INDELIVERY, standalone.id(), DATE, "Wrong in")));
            assertEquals(2, active.purchaseStock("ITEM").onHand());
            assertEquals(3, active.purchaseStock("ITEM").ordered());
            assertEquals(correction, active.stockCorrectionLink(HistoryKind.INDELIVERY, standalone.id()).orElseThrow());
            assertEquals(2, active.purchaseHistory(order.id()).getFirst().quantity());
        }
    }

    @Test
    void unknownCommitFencesFurtherCountsBeforeAndAfterDurability() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture();
                    var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                    var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedPurchases(f);
                var active = owner.select(71, 11);
                var preview = active.previewInventoryCount(new Draft(DATE, null, "ITEM", 5));
                assertEquals(3, preview.value().balances().getFirst().change());
                f.failure.set(failure);
                assertThrows(SQLException.class, () -> active.createInventoryCount(preview));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> active.createInventoryCount(preview));
                assertEquals(failure.equals("after") ? "1" : "0", f.value("SELECT COUNT(*) FROM inventory_row"));
            }
        }
    }
}
