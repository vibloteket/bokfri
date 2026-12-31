package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.service.purchase.NormalizedPurchaseReceipt.Pending;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationPurchaseCopyTest {
    @Test
    void copiesMigratedOrderWithoutGuessingOldAllocations(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("purchase-copy");
        LocalDate date = LocalDate.of(2026, 2, 1);
        long copyId;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                NormalizedApplicationOwnerTest.seedPurchases(f);
                var active = owner.select(71, 11);
                var source = active.purchaseCopySources().getFirst();
                assertFalse(source.tracked());
                var incomplete = assertThrows(IllegalArgumentException.class,
                        () -> active.copyPurchaseDraft(source.id(), date));
                assertTrue(incomplete.getMessage().contains("styckpris"));
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("UPDATE purchase_order SET printed=TRUE WHERE legacy_id=8");
                    sql.executeUpdate("UPDATE purchase_order_row SET unit_price=8.125");
                }
                f.anchor.commit();
                var before = f.snapshot();
                var draft = active.copyPurchaseDraft(source.id(), date);
                assertEquals("SUP", draft.supplier());
                assertEquals(date, draft.date());
                assertEquals(3, draft.lines().getFirst().quantity());
                assertEquals(new BigDecimal("8.125"), draft.lines().getFirst().unitPrice());
                assertEquals(before, f.snapshot());
                assertTrue(active.pendingPurchases().isEmpty());
                var forged = new Pending(source.id(), source.number(), source.date(), source.supplier(), List.of(), null);
                var unavailable = assertThrows(IllegalArgumentException.class, () -> active.receivePurchase(forged, date));
                assertTrue(unavailable.getMessage().contains("saknar verifierad"));
                assertThrows(IllegalArgumentException.class, () -> active.purchaseInvoicePreview(source.id(), 1));
                var newOrder = active.createPurchase(draft);
                copyId = newOrder.id();
                assertEquals(41, newOrder.number());
                assertEquals(List.of(3), newOrder.remaining());
                assertEquals("TRUE", f.value("SELECT printed FROM purchase_order WHERE legacy_id=8").toUpperCase());
                assertEquals("FALSE", f.value("SELECT printed FROM purchase_order WHERE id=" + copyId).toUpperCase());
                assertEquals("0", f.value("SELECT COUNT(*) FROM purchase_receipt WHERE purchase_order_id=" + source.id()));
                var other = owner.select(72, 12);
                assertTrue(other.purchaseCopySources().isEmpty());
                assertThrows(IllegalArgumentException.class, () -> other.copyPurchaseDraft(source.id(), date));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                var pending = active.pendingPurchases().getFirst();
                assertEquals(copyId, pending.id());
                active.receivePurchase(pending, date);
                var delivery = active.purchaseHistory(copyId).getFirst();
                assertEquals(new BigDecimal("24.375"),
                        active.purchaseInvoicePreview(copyId, delivery.deliveryId()).subtotal());
                assertEquals(3, active.purchaseStock("ITEM").ordered());
            }
        }
    }
}
