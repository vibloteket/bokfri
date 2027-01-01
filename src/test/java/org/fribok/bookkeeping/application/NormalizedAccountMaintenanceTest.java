package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedAccountMaintenanceTest {
    @Test
    void periodLockPreventsDeletingAnUnreferencedAccountAfterReview() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            selection.saveAccount(selection.accountDefinitions(), null, 3999, "Unreferenced");
            var review = selection.accountDefinitions();
            var account = review.accounts().stream().filter(a -> a.number() == 3999).findFirst().orElseThrow();
            selection.advancePostingLock(null, selection.year().from(), "Operator");
            var before = f.snapshot();
            var failure = assertThrows(java.sql.SQLException.class, () -> selection.deleteAccount(review, account));
            assertTrue(failure.getMessage().contains("Posting period locked"));
            assertEquals(before, f.snapshot());
        }
    }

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
    @Test
    void deletesOnlyUnreferencedAccountsInUnpostedYearAndSurvivesReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("delete-account");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            active.saveAccount(active.accountDefinitions(), null, 3999, "Temporary");
            var review = active.accountDefinitions();
            var account = review.accounts().stream().filter(a -> a.number() == 3999).findFirst().orElseThrow();
            active.deleteAccount(review, account);
            assertEquals(before, f.snapshot());
            assertThrows(IllegalArgumentException.class, () -> active.deleteAccount(review, account));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.deleteAccount(review, account));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            assertTrue(owner.select(71, 11).accountDefinitions().accounts().stream().noneMatch(a -> a.number() == 3999));
        }
    }

    @Test
    void referencedAndPostedAccountsAreProtectedAndLateForeignKeyFailureRollsBack() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            active.saveAccount(active.accountDefinitions(), null, 3999, "Temporary");
            var review = active.accountDefinitions();
            var account = review.accounts().stream().filter(a -> a.number() == 3999).findFirst().orElseThrow();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO company_default_account(company_id,account_type,account_number) "
                        + "SELECT id,'TEST',3999 FROM company WHERE legacy_id=72");
            }
            f.anchor.commit();
            var referenced = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.deleteAccount(review, account));
            assertEquals(referenced, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM company_default_account WHERE account_type='TEST'");
                sql.executeUpdate("INSERT INTO auto_distribution(company_id,number,description) "
                        + "SELECT id,3999,'Other company' FROM company WHERE legacy_id=72");
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class, () -> active.deleteAccount(review, account));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM auto_distribution WHERE number=3999");
                sql.executeUpdate("CREATE TABLE account_test_lock(account_key BIGINT REFERENCES account(id))");
                sql.executeUpdate("INSERT INTO account_test_lock(account_key) VALUES(" + account.id() + ")");
            }
            f.anchor.commit();
            var locked = f.snapshot();
            assertThrows(java.sql.SQLException.class, () -> active.deleteAccount(review, account));
            assertEquals(locked, f.snapshot());
            try (var sql = f.anchor.createStatement()) { sql.executeUpdate("DROP TABLE account_test_lock"); }
            f.anchor.commit();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO accounting_year(legacy_id,company_id,starts_on,ends_on) "
                        + "SELECT 99,id,DATE '2027-01-01',DATE '2027-12-31' FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            var historical = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.deleteAccount(review, account));
            assertEquals(historical, f.snapshot());
            try (var sql = f.anchor.createStatement()) { sql.executeUpdate("DELETE FROM accounting_year WHERE legacy_id=99"); }
            f.anchor.commit();
            var commands = active.vouchers();
            var draft = new NormalizedManualVoucherCommands.Draft(java.time.LocalDate.of(2026, 6, 15), "Posted",
                    java.util.List.of(new NormalizedManualVoucherCommands.Row(1930, new java.math.BigDecimal("10"), null),
                            new NormalizedManualVoucherCommands.Row(3010, null, new java.math.BigDecimal("10"))));
            commands.post(commands.preview(draft));
            var posted = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.deleteAccount(review, account));
            assertEquals(posted, f.snapshot());
        }
    }

}
