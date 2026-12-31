package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Draft;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationCustomerOrdersTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 1);

    @Test
    void numberingRowsAndReservationSurviveReopenAndStayCompanyScoped(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("orders");
        long id;
        try (var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                seed(f);
                var active = owner.select(71, 11);
                var created = active.createCustomerOrder(draft(line(null, "ITEM", 3), line(null, "ITEM-2", 2)));
                id = created.id();
                assertEquals(41, created.number());
                assertEquals(3, reserved(active, "ITEM"));
                assertEquals(2, reserved(active, "ITEM-2"));
                var other = owner.select(72, 12);
                assertTrue(other.customerOrder(id).isEmpty());
                assertTrue(other.customerOrders().isEmpty());
                assertEquals(0, reserved(other, "ITEM"));
                assertEquals(1, other.createCustomerOrder(draft(line(null, "ITEM", 1))).number());
                assertThrows(SQLException.class, () -> active.createCustomerOrder(draft(line(null, "ITEM", 1))));
            }
            String existing = url + ";ifexists=true;shutdown=true";
            try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(existing, "SA", ""),
                    NormalizedApplicationOwnerTest.CLOCK)) {
                var active = owner.select(71, 11);
                var review = active.customerOrder(id).orElseThrow();
                assertEquals(41, review.header().number());
                assertEquals(List.of("ITEM", "ITEM-2"), review.draft().lines().stream().map(Line::article).toList());
                assertEquals(0, new BigDecimal("8.125").compareTo(review.draft().lines().getFirst().price()));
                assertEquals(3, reserved(active, "ITEM"));
                assertEquals(2, reserved(active, "ITEM-2"));
                assertEquals(42, active.createCustomerOrder(draft(line(null, null, 1))).number());
            }
        }
    }

    @Test
    void rejectsStaleAndLinkedOrdersAndDoesNotRewriteHistoryOrStock() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seed(f);
            var active = owner.select(71, 11);
            var created = active.createCustomerOrder(draft(line(null, "ITEM", 3), line(null, "ITEM-2", 2)));
            long id = created.id();
            var old = active.customerOrder(id).orElseThrow();
            // A register change must not change the stored customer or old row price.
            execute(f, "UPDATE customer SET name='New register name'", "UPDATE product SET selling_price=300");
            var first = old.draft().lines().getFirst();
            var changed = new Line(first.source(), first.article(), first.description(), BigDecimal.valueOf(4), first.price());
            active.updateCustomerOrder(old, draft(changed));
            assertEquals(4, reserved(active, "ITEM"));
            assertEquals(0, reserved(active, "ITEM-2"));
            assertEquals(2, active.stockOverview().stream().filter(r -> "ITEM".equals(r.number())).findFirst().orElseThrow().onHand());
            var saved = active.customerOrder(id).orElseThrow();
            assertEquals("First customer", saved.header().name());
            assertEquals(41, saved.header().number());
            assertThrows(IllegalArgumentException.class, () -> active.updateCustomerOrder(old, draft(changed)));
            execute(f, "UPDATE customer_order_row SET discount=6 WHERE order_id=" + id);
            assertThrows(IllegalArgumentException.class, () -> active.updateCustomerOrder(saved, draft(changed)));
            var unlinked = active.customerOrder(id).orElseThrow();
            execute(f, "UPDATE customer_order SET invoice_number=1 WHERE id=" + id);
            var linked = active.customerOrder(id).orElseThrow();
            assertTrue(linked.header().linked());
            assertEquals(0, reserved(active, "ITEM"));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.updateCustomerOrder(linked, draft(changed)));
            assertThrows(SQLException.class, () -> active.updateCustomerOrder(linked, draft(changed)));
            var reselected = owner.select(71, 11);
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> reselected.updateCustomerOrder(unlinked, draft(changed)));
            var frozen = reselected.customerOrder(id).orElseThrow();
            assertThrows(IllegalArgumentException.class, () -> reselected.updateCustomerOrder(frozen, draft(changed)));
            assertEquals(before, f.snapshot());
            execute(f, "UPDATE customer_order SET invoice_number=NULL,periodic_invoice_number=9 WHERE id=" + id);
            var periodic = reselected.customerOrder(id).orElseThrow();
            assertTrue(periodic.header().linked());
            assertThrows(IllegalArgumentException.class, () -> reselected.updateCustomerOrder(periodic, draft(changed)));
            // Legacy stock semantics release only an ordinary invoice's reservation, not a series link.
            assertEquals(4, reserved(reselected, "ITEM"));
        }
    }

    @Test
    void failedRowWriteRollsBackHeaderRowsAndNumber() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            seed(f);
            execute(f, "ALTER TABLE customer_order_row ADD CONSTRAINT order_test CHECK(description <> 'FAIL')");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var failure = new Line(null, "ITEM-2", "FAIL", BigDecimal.ONE, BigDecimal.TEN);
            assertThrows(SQLException.class, () -> active.createCustomerOrder(draft(line(null, "ITEM", 1), failure)));
            assertThrows(IllegalArgumentException.class, () -> active.createCustomerOrder(draft(line(null, "ITEM", 0))));
            assertEquals(before, f.snapshot());
            assertEquals(41, active.createCustomerOrder(draft(line(null, "ITEM", 1))).number());
        }
    }

    static void seed(NormalizedApplicationOwnerTest.Fixture f) throws SQLException {
        NormalizedApplicationOwnerTest.seedPurchases(f);
        execute(f, "INSERT INTO customer(legacy_id,company_id,number,name,eu_sale_commodity,eu_sale_third_party_commodity,"
                + "vat_free_sale,hide_unit_price) SELECT legacy_id,id,'C1','First customer',FALSE,FALSE,FALSE,FALSE FROM company",
                "INSERT INTO company_auto_increment SELECT id,'order',40 FROM company WHERE legacy_id=71");
    }

    private static int reserved(NormalizedApplicationOwner.Selection active, String number) throws SQLException {
        return active.stockOverview().stream().filter(row -> number.equals(row.number())).findFirst().orElseThrow().reserved();
    }

    private static Draft draft(Line... lines) { return new Draft(DATE, "C1", "REF", null, "Notes", List.of(lines)); }

    private static Line line(Integer source, String article, int quantity) {
        return new Line(source, article, "Order row", BigDecimal.valueOf(quantity), new BigDecimal("8.125"));
    }

    private static void execute(NormalizedApplicationOwnerTest.Fixture f, String... commands) throws SQLException {
        try (var statement = f.anchor.createStatement()) {
            for (String command : commands) statement.executeUpdate(command);
        }
        f.anchor.commit();
    }
}
