package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.ProductSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationArticleRegisterTest {
    private static final ProductSettings NEW = settings(true, "21.123456");

    @Test
    void createsEditsAndDeletesInSelectedCompanyAcrossFileReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("articles");
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                assertTrue(active.createArticle("  NEW  ", NEW));
                assertThrows(IllegalArgumentException.class, () -> active.createArticle("NEW", NEW));
                assertThrows(IllegalArgumentException.class, () -> active.createArticle("BAD", settings(true, "1E-31")));
                var original = active.productReviews().getFirst();
                assertEquals("NEW", original.number());
                assertEquals(NEW, original.settings());
                assertEquals(0, active.purchaseStock("NEW").onHand());
                assertTrue(active.updateArticle(original, settings(false, "31.99")));
                assertFalse(active.updateArticle(original, NEW));
                assertFalse(active.deleteArticle(original));
                var other = owner.select(72, 12);
                assertTrue(other.productReviews().isEmpty());
                assertFalse(other.deleteArticle(original));
                assertTrue(other.createArticle("NEW", NEW));
                assertThrows(SQLException.class, () -> active.createArticle("RETIRED", NEW));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                var saved = active.productReviews().getFirst();
                assertEquals("NEW", saved.number());
                assertEquals(settings(false, "31.99"), saved.settings());
                assertTrue(active.deleteArticle(saved));
                assertTrue(active.productReviews().isEmpty());
                assertEquals(NEW, owner.select(72, 12).productReviews().getFirst().settings());
            }
        }
    }

    @Test
    void refusesToBreakReferencesAndPriceEditsLeaveAllHistoryAndStockUntouched() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedApplicationOwnerTest.seedPurchases(f);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE purchase_order_row SET unit_price=7.25,description='Old line'");
                sql.executeUpdate("INSERT INTO product_description SELECT id,'en','Translation' FROM product WHERE legacy_id=71");
                sql.executeUpdate("INSERT INTO product_component SELECT id,0,'PART','Component',1 FROM product WHERE legacy_id=171");
                sql.executeUpdate("INSERT INTO product_component SELECT id,1,'MISSING','Old component',1 FROM product WHERE legacy_id=171");
                sql.executeUpdate("INSERT INTO product_component SELECT id,2,'ITEM-3','Existing component',1 "
                        + "FROM product WHERE legacy_id=171");
                sql.executeUpdate("INSERT INTO product(legacy_id,company_id,number,expired,stock_goods) "
                        + "SELECT 271,id,'ITEM-3',FALSE,TRUE FROM company WHERE legacy_id=71");
                sql.executeUpdate("UPDATE indelivery_row SET product_number='STOCK-HISTORY'");
                sql.executeUpdate("INSERT INTO indelivery_row SELECT id,1,'ITEM',2 FROM indelivery");
            }
            f.anchor.commit();
            var active = owner.select(71, 11);
            for (String number : List.of("PART", "MISSING", "STOCK-HISTORY")) {
                assertThrows(IllegalArgumentException.class, () -> active.createArticle(number, NEW));
            }
            var reviews = active.productReviews();
            var article = reviews.getFirst();
            assertThrows(IllegalArgumentException.class, () -> active.deleteArticle(article));
            assertThrows(IllegalArgumentException.class, () -> active.updateArticle(article, settings(false, "1")));
            assertThrows(IllegalArgumentException.class, () -> active.deleteArticle(reviews.get(1)));
            assertThrows(IllegalArgumentException.class, () -> active.deleteArticle(reviews.getLast()));
            var stock = active.purchaseStock("ITEM");
            var before = f.snapshot();
            var current = article.settings();
            var values = new ProductSettings(current.description(), new BigDecimal("99.99"), current.purchasePrice(),
                    current.stockPrice(), current.stockGoods(), current.location(), current.orderPoint(), current.orderCount());
            assertTrue(active.updateArticle(article, values));
            assertEquals(values, active.productReviews().getFirst().settings());
            assertEquals(stock, active.purchaseStock("ITEM"));
            var after = f.snapshot();
            after.put("PRODUCT", before.get("PRODUCT"));
            assertEquals(before, after);
            // Same number and no references in the other company: removal is scoped.
            var other = owner.select(72, 12);
            assertTrue(other.deleteArticle(other.productReviews().getFirst()));
        }
    }

    private static ProductSettings settings(boolean stock, String price) {
        return new ProductSettings("Article", new BigDecimal(price), new BigDecimal("3.5"),
                new BigDecimal("5.125"), stock, "A1", 2, 4);
    }
}
