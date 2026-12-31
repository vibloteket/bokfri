package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedAccountMaintenanceTest {
    @Test
    void createsAndRenamesAccountsWithoutChangingOtherYearsOrLedger(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("accounts");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var active = owner.select(71, 11);
            var initial = f.snapshot();
            var review = active.accountDefinitions();
            var existing = review.accounts().stream().filter(a -> a.number() == 3010).findFirst().orElseThrow();
            active.saveAccount(review, existing, 3010, "New sales label");
            assertThrows(IllegalArgumentException.class, () -> active.saveAccount(review, existing, 3010, "Stale"));
            var current = active.accountDefinitions();
            active.saveAccount(current, null, 3999, "New account");
            assertThrows(IllegalArgumentException.class, () -> active.saveAccount(active.accountDefinitions(), null, 3999, "Duplicate"));
            assertThrows(IllegalArgumentException.class, () -> active.saveAccount(active.accountDefinitions(), null, 99, "Invalid"));
            var after = f.snapshot();
            after.put("ACCOUNT", initial.get("ACCOUNT"));
            assertEquals(initial, after);
            var other = owner.select(72, 12);
            assertTrue(other.accountDefinitions().accounts().stream().noneMatch(a -> a.number() == 3999));
            assertThrows(IllegalArgumentException.class, () -> other.saveAccount(current, existing, 3010, "Foreign"));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var accounts = owner.select(71, 11).accountDefinitions().accounts();
            assertEquals("New sales label", accounts.stream().filter(a -> a.number() == 3010).findFirst().orElseThrow().description());
            assertEquals("New account", accounts.stream().filter(a -> a.number() == 3999).findFirst().orElseThrow().description());
        }
    }
}
