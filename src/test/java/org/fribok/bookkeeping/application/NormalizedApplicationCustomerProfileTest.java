package org.fribok.bookkeeping.application;

import static org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.CLOCK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.Fixture;
import org.fribok.bookkeeping.application.NormalizedApplicationOwnerTest.LegacyGuard;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Address;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Details;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationCustomerProfileTest {
    private static final Address INVOICE = new Address("Mottagare", "Gatan 1", "", "12345", "Uppsala", "SE");
    private static final Address DELIVERY = new Address(null, "Lagergatan 2", null, null, "Lund", null);

    @Test
    void createsAndEditsAllFieldsAcrossReopenWithoutChangingDocumentSnapshots(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("customer-profiles");
        long createdId;
        long existingId;
        var edited = details("DUP", "Ny historikoberoende profil", null, DELIVERY);
        var created = details("NEW", "Ny kund", INVOICE, DELIVERY);
        try (var guard = new LegacyGuard()) {
            try (var f = new Fixture(url); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
                NormalizedApplicationOwnerTest.seedCustomerContacts(f);
                seedLookups(f);
                var active = owner.select(71, 11);
                existingId = active.customerContacts().getFirst().id();
                var expected = active.customerProfile(existingId).orElseThrow();
                var before = f.snapshot();
                assertTrue(active.updateCustomerProfile(expected, edited));
                assertFalse(active.updateCustomerProfile(expected, edited));
                active.createCustomer(created);
                createdId = active.customerContacts().getLast().id();
                assertThrows(IllegalArgumentException.class, () -> active.createCustomer(details("NEW ", "Dubblett", null, null)));
                assertThrows(IllegalArgumentException.class, () -> active.updateCustomerProfile(
                        active.customerProfile(createdId).orElseThrow(), details("DUP", "Dubblett", null, null)));
                var after = f.snapshot();
                for (String table : List.of("CUSTOMER", "CUSTOMER_ADDRESS")) after.put(table, before.get(table));
                assertEquals(before, after, "No other table, including historical invoices and addresses, changes");
                var other = owner.select(72, 12);
                assertTrue(other.customerProfile(existingId).isEmpty());
                assertFalse(other.updateCustomerProfile(expected, edited));
                assertFalse(other.deleteCustomer(expected));
                assertThrows(SQLException.class, () -> active.createCustomer(created));
                assertEquals("Company 72", other.customerContacts().getFirst().name());
                other.createCustomer(created); // Independent number space.
            }
            try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
                var store = new NormalizedCustomerProfileStore(db, 71);
                assertEquals(edited, store.find(existingId).orElseThrow().details());
                assertEquals(created, store.find(createdId).orElseThrow().details());
                assertNull(store.find(existingId).orElseThrow().details().invoice());
            }
        }
    }

    @Test
    void deletesOnlyExactUnreferencedProfileAndRechecksNewReferences() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            NormalizedApplicationOwnerTest.seedCustomerContacts(f);
            seedLookups(f);
            var active = owner.select(71, 11);
            for (var contact : active.customerContacts()) {
                var profile = active.customerProfile(contact.id()).orElseThrow();
                assertThrows(IllegalArgumentException.class, () -> active.deleteCustomer(profile));
                assertThrows(IllegalArgumentException.class, () -> active.updateCustomerProfile(
                        profile, details("RENAMED", contact.name(), null, null)));
            }
            active.createCustomer(details("FREE", "Unreferenced", INVOICE, DELIVERY));
            long id = active.customerContacts().getLast().id();
            var original = active.customerProfile(id).orElseThrow();
            execute(f, "UPDATE customer_address SET city='Lund ' WHERE customer_id=" + id + " AND address_type='delivery'");
            assertFalse(active.deleteCustomer(original));
            assertFalse(active.updateCustomerProfile(original, original.details()));
            var current = active.customerProfile(id).orElseThrow();
            assertTrue(active.updateCustomerProfile(current, details("RENAMED", "Changed", INVOICE, DELIVERY)));
            current = active.customerProfile(id).orElseThrow();
            execute(f, "UPDATE customer_invoice SET customer_number='RENAMED ' WHERE id=" + f.customer);
            var reviewed = current;
            assertThrows(IllegalArgumentException.class, () -> active.deleteCustomer(reviewed));
            execute(f, "UPDATE customer_invoice SET customer_number='DUP' WHERE id=" + f.customer);
            assertTrue(active.deleteCustomer(reviewed));
            assertFalse(active.deleteCustomer(reviewed));
            assertEquals("0", f.value("SELECT COUNT(*) FROM customer_address WHERE customer_id=" + id));
            assertTrue(active.customerProfile(id).isEmpty());
            assertEquals(2, active.customerContacts().size());
        }
    }

    @Test
    void reservesNumbersFromEveryDocumentKindOnlyInThatCompany() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedLookups(f);
            execute(f, "UPDATE customer_invoice SET customer_number='INVOICE' WHERE id=" + f.customer, """
                    INSERT INTO customer_credit_invoice(legacy_id,company_id,customer_number,tax_free,eu_sale_commodity,
                        eu_sale_third_party_commodity,printed,entered,reminder_count,interest_invoiced,stock_influencing)
                    SELECT 100,id,'CREDIT',FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO customer_order(legacy_id,company_id,customer_number,tax_free,eu_sale_commodity,
                        eu_sale_third_party_commodity,printed,hide_unit_price)
                    SELECT 100,id,'ORDER',FALSE,FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO tender(legacy_id,company_id,customer_number,tax_free,eu_sale_commodity,
                        eu_sale_third_party_commodity,printed)
                    SELECT 100,id,'TENDER',FALSE,FALSE,FALSE,FALSE FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO periodic_invoice(legacy_id,company_id,template_customer_number,append_period,
                        append_information,template_tax_free,template_eu_sale_commodity,template_eu_sale_third_party_commodity,
                        template_printed,template_entered,template_reminder_count,template_interest_invoiced,template_stock_influencing)
                    SELECT 100,id,'TEMPLATE',FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE
                    FROM company WHERE legacy_id=71
                    """, """
                    INSERT INTO periodic_invoice_instance(periodic_invoice_id,row_number,customer_number,tax_free,
                        eu_sale_commodity,eu_sale_third_party_commodity,printed,entered,reminder_count,interest_invoiced,
                        stock_influencing,added)
                    SELECT id,0,'INSTANCE',FALSE,FALSE,FALSE,FALSE,FALSE,0,FALSE,FALSE,FALSE
                    FROM periodic_invoice WHERE legacy_id=100
                    """);
            var numbers = List.of("INVOICE", "CREDIT", "ORDER", "TENDER", "TEMPLATE", "INSTANCE");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            for (String number : numbers) {
                assertThrows(IllegalArgumentException.class, () -> active.createCustomer(details(number, number, null, null)));
            }
            assertEquals(before, f.snapshot());
            var other = owner.select(72, 12);
            for (String number : numbers) other.createCustomer(details(number, number, null, null));
            assertEquals(numbers, other.customerContacts().stream().map(row -> row.number()).toList());
        }
    }

    @Test
    void rejectsInvalidInputAndFencesAnUncertainCommit() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.createCustomer(details(" ", "Name", null, null)));
            assertThrows(IllegalArgumentException.class, () -> active.createCustomer(details("OK", " ", null, null)));
            assertThrows(IllegalArgumentException.class, () -> active.createCustomer(details("OK", "Name", INVOICE, DELIVERY)));
            seedLookups(f);
            assertEquals(before.get("CUSTOMER"), f.snapshot().get("CUSTOMER"));
            assertEquals(before.get("CUSTOMER_ADDRESS"), f.snapshot().get("CUSTOMER_ADDRESS"));
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.createCustomer(details("OK", "Name", INVOICE, DELIVERY)));
            assertTrue(owner.isBlocked());
            assertThrows(SQLException.class, active::customerContacts);
            assertThrows(SQLException.class, () -> active.createCustomer(details("OK2", "Name", null, null)));
            assertEquals("1", f.value("SELECT COUNT(*) FROM customer WHERE number='OK'"));
            assertEquals("2", f.value("SELECT COUNT(*) FROM customer_address"));
        }
    }

    @Test
    void rollsBackProfileAndFirstAddressWhenWritingSecondAddressFails() throws Exception {
        try (var f = new Fixture(); var guard = new LegacyGuard(); var owner = new NormalizedApplicationOwner(f::open, CLOCK)) {
            seedLookups(f);
            execute(f, "ALTER TABLE customer_address ADD CONSTRAINT fixture_city CHECK (city <> 'Lund')");
            var active = owner.select(71, 11);
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.createCustomer(details("ROLLBACK", "Name", INVOICE, DELIVERY)));
            assertEquals(before, f.snapshot());
            active.createCustomer(details("ROLLBACK", "Initial", INVOICE, null));
            var reviewed = active.customerProfile(active.customerContacts().getFirst().id()).orElseThrow();
            var saved = f.snapshot();
            assertThrows(SQLException.class, () -> active.updateCustomerProfile(
                    reviewed, details("ROLLBACK", "Changed", null, DELIVERY)));
            assertEquals(saved, f.snapshot());
            assertFalse(owner.isBlocked(), "Failure before commit leaves the workspace usable");
        }
    }

    private static Details details(String number, String name, Address invoice, Address delivery) {
        return new Details(number, name, "mail\r\nline2", "0123 ", "", "Fax", "Reg", "Our", "Their", "VAT",
                "BG", "PG", "Account", "Clearing", true, false, true, true, "SEK", "30 dagar", "Fritt", "Bud",
                new BigDecimal("10000.25").setScale(30), new BigDecimal("7.125").setScale(30), "Kommentar", invoice, delivery);
    }

    private static void seedLookups(Fixture f) throws SQLException {
        execute(f, "INSERT INTO currency(code) VALUES ('SEK')", "INSERT INTO payment_term(name) VALUES ('30 dagar')",
                "INSERT INTO delivery_term(name) VALUES ('Fritt')", "INSERT INTO delivery_way(name) VALUES ('Bud')");
    }

    private static void execute(Fixture f, String... commands) throws SQLException {
        try (var sql = f.anchor.createStatement()) {
            for (String command : commands) sql.executeUpdate(command);
        }
        f.anchor.commit();
    }
}
