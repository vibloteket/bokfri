package org.fribok.bookkeeping.application;

import static org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.CLOCK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.Fixture;
import org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.LegacyGuard;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierDraft;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore.SupplierSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationSupplierSettingsTest {
    private static final SupplierSettings UPDATED = new SupplierSettings("123-4567 ", "", 25,
            "EUR", "30 dagar", "Fritt", "Bud");

    @Test
    void settingsPersistAcrossReopenWithoutChangingExistingInvoicesAndOtherTables(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("supplier-settings");
        long id;
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                seedLookups(f);
                var other = owner.select(72, 12);
                long otherId = create(other, "SAME");
                assertTrue(other.updateSupplierSettings(review(other, otherId), UPDATED));
                var active = owner.select(71, 11);
                id = create(active, "SAME");
                execute(f, "UPDATE supplier_invoice SET supplier_number='SAME',currency_code='SEK' WHERE id=" + f.supplier);
                var original = review(active, id);
                assertNull(original.settings().currency());
                assertNull(original.settings().plusgiro());
                var before = f.snapshot();
                assertTrue(active.updateSupplierSettings(original, UPDATED));
                assertFalse(active.updateSupplierSettings(original, UPDATED));
                var after = f.snapshot();
                after.put("SUPPLIER", before.get("SUPPLIER"));
                assertEquals(before, after);
                assertEquals(original.profile(), review(active, id).profile());
                assertEquals(original.contact(), review(active, id).contact());
                var foreign = owner.select(72, 12);
                assertTrue(foreign.supplierSettingsReview(id).isEmpty());
                assertFalse(foreign.updateSupplierSettings(original, UPDATED));
                assertFalse(foreign.deleteReviewedSupplier(original));
                assertEquals(UPDATED, review(foreign, otherId).settings());
                assertThrows(SQLException.class, () -> active.deleteReviewedSupplier(original));
            }
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
                assertEquals(UPDATED, new NormalizedRegisterStore(db).supplierReview(71, id).orElseThrow().settings());
            }
        }
    }

    @Test
    void validatesSettingsAndRejectsAnExactStaleReview() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedLookups(f);
            var active = owner.select(71, 11);
            long id = create(active, "A");
            long other = create(active, "B");
            var original = review(active, id);
            var before = f.snapshot();
            for (var settings : List.of(
                    new SupplierSettings(null, null, null, null, null, null, null),
                    new SupplierSettings(null, null, 0, null, null, null, null),
                    new SupplierSettings(null, null, review(active, other).settings().outpaymentNumber(), null, null, null, null),
                    new SupplierSettings("x".repeat(256), null, 5, null, null, null, null))) {
                assertThrows(IllegalArgumentException.class, () -> active.updateSupplierSettings(original, settings));
            }
            assertEquals(before, f.snapshot());
            // A lookup shown in the UI is removed before confirmation.
            assertTrue(active.supplierSettingsReview(id).orElseThrow().choices().paymentTerms().contains("30 dagar"));
            execute(f, "DELETE FROM payment_term WHERE name='30 dagar'");
            assertThrows(IllegalArgumentException.class, () -> active.updateSupplierSettings(original, UPDATED));
            execute(f, "UPDATE supplier SET bankgiro='Old ' WHERE id=" + id);
            var reviewed = review(active, id);
            execute(f, "UPDATE supplier SET bankgiro='Old' WHERE id=" + id);
            assertFalse(active.updateSupplierSettings(reviewed, UPDATED));
            var revised = review(active, id);
            execute(f, "UPDATE supplier SET comment='External edit' WHERE id=" + id);
            assertFalse(active.deleteReviewedSupplier(revised));
            assertEquals("Old", f.value("SELECT bankgiro FROM supplier WHERE id=" + id));
        }
    }

    @Test
    void blocksEveryReferenceIncludingNewOnesAndDeletesOnlyTheReviewedRow() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var active = owner.select(71, 11);
            long invoice = create(active, "INV");
            long credit = create(active, "CRED");
            long order = create(active, "ORDER");
            long product = create(active, "PROD");
            long free = create(active, "FREE");
            var invoiceReview = review(active, invoice);
            execute(f, "UPDATE supplier_invoice SET supplier_number='INV ' WHERE id=" + f.supplier, """
                    INSERT INTO supplier(legacy_id,company_id,number,name)
                    SELECT 100,id,'INV','Migrated duplicate' FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO supplier_credit_invoice(legacy_id,company_id,supplier_number,entered,bgc_entered,stock_influencing)
                    SELECT 100,id,'CRED',FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO purchase_order(legacy_id,company_id,supplier_number,printed,stock_influencing)
                    SELECT 100,id,'ORDER',FALSE,FALSE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO product(legacy_id,company_id,number,supplier_number,expired,stock_goods)
                    SELECT 100,id,'article','PROD',FALSE,TRUE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO product(legacy_id,company_id,number,supplier_number,expired,stock_goods)
                    SELECT 101,id,'article','FREE',FALSE,TRUE FROM company WHERE legacy_id=72
                    """);
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.deleteReviewedSupplier(invoiceReview));
            long duplicate = active.supplierContacts().getLast().id();
            for (long id : List.of(duplicate, credit, order, product)) {
                var entry = review(active, id);
                assertThrows(IllegalArgumentException.class, () -> active.deleteReviewedSupplier(entry));
            }
            assertEquals(before, f.snapshot());
            var freeReview = review(active, free);
            execute(f, "UPDATE supplier_address SET city='New' WHERE supplier_id=" + free);
            assertFalse(active.deleteReviewedSupplier(freeReview));
            var fresh = review(active, free);
            assertTrue(active.deleteReviewedSupplier(fresh));
            assertFalse(active.deleteReviewedSupplier(fresh));
            assertEquals("0", f.value("SELECT COUNT(*) FROM supplier_address WHERE supplier_id=" + free));
            assertEquals("1", f.value("SELECT COUNT(*) FROM product WHERE legacy_id=101"));
            assertEquals(5, active.supplierContacts().size());
        }
    }

    @Test
    void deletionRollsBackAddressOnFailureAndFencesAnUncertainCommit() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var active = owner.select(71, 11);
            long id = create(active, "DEL");
            var original = review(active, id);
            execute(f, "CREATE TABLE deletion_test (supplier_id BIGINT REFERENCES supplier(id))",
                    "INSERT INTO deletion_test VALUES (" + id + ")");
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.deleteReviewedSupplier(original));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
            execute(f, "DROP TABLE deletion_test");
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.deleteReviewedSupplier(original));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, active::supplierContacts);
            assertEquals("0", f.value("SELECT COUNT(*) FROM supplier WHERE id=" + id));
            assertEquals("0", f.value("SELECT COUNT(*) FROM supplier_address WHERE supplier_id=" + id));
        }
    }

    private static long create(NormalizedApplicationOwner.Selection active, String number) throws SQLException {
        return active.createSupplier(new SupplierDraft(number, number, null, null, null)).orElseThrow().id();
    }

    private static NormalizedRegisterStore.SupplierReview review(NormalizedApplicationOwner.Selection active, long id)
            throws SQLException {
        return active.supplierSettingsReview(id).orElseThrow().supplier();
    }

    private static void seedLookups(Fixture f) throws SQLException {
        execute(f, "INSERT INTO currency(code) VALUES ('EUR'),('SEK')", "INSERT INTO payment_term(name) VALUES ('30 dagar')",
                "INSERT INTO delivery_term(name) VALUES ('Fritt')", "INSERT INTO delivery_way(name) VALUES ('Bud')");
    }

    private static void execute(Fixture f, String... commands) throws SQLException {
        try (var sql = f.anchor.createStatement()) {
            for (String command : commands) sql.executeUpdate(command);
        }
        f.anchor.commit();
    }
}
