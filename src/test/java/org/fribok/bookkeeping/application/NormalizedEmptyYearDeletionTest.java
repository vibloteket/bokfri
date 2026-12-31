package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedEmptyYearDeletionTest {
    private static void removeFixtureDocuments(NormalizedApplicationOwnerTest.Fixture f) throws Exception {
        try (var sql = f.anchor.createStatement()) {
            for (String child : new String[] {"voucher_row", "voucher", "row", "default_account", "address"}) {
                sql.executeUpdate("DELETE FROM customer_invoice_" + child + " WHERE invoice_id=" + f.customer);
            }
            sql.executeUpdate("DELETE FROM customer_invoice WHERE id=" + f.customer);
            for (String child : new String[] {"voucher_row", "voucher", "row", "default_account"}) {
                sql.executeUpdate("DELETE FROM supplier_invoice_" + child + " WHERE supplier_invoice_id=" + f.supplier);
            }
            sql.executeUpdate("DELETE FROM supplier_invoice WHERE id=" + f.supplier);
        }
        f.anchor.commit();
    }

    @Test
    void deletesOnlyReviewedEmptyYearAndItsPlanWhileRetainingOtherCompanyAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("delete-year");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            removeFixtureDocuments(f);
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var review = active.previewEmptyYearDeletion();
            assertEquals(7, review.accountCount());
            assertEquals(before, f.snapshot());
            active.deleteEmptyYear(review);
            assertFalse(active.isActive());
            assertThrows(SQLException.class, () -> active.deleteEmptyYear(review));
            assertTrue(owner.companies().stream().filter(c -> c.id() == 71).findFirst().orElseThrow().years().isEmpty());
            assertEquals(12, owner.select(72, 12).year().id());
            var after = f.snapshot();
            for (String table : new String[] {"ACCOUNTING_YEAR", "ACCOUNT_PLAN", "ACCOUNT"}) after.put(table, before.get(table));
            assertEquals(before, after);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            assertTrue(owner.companies().stream().filter(c -> c.id() == 71).findFirst().orElseThrow().years().isEmpty());
            assertEquals(12, owner.select(72, 12).year().id());
        }
    }

    @Test
    void documentsHistoryFutureYearsAndStaleAccountsBlockDeletion() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, active::previewEmptyYearDeletion);
            assertEquals(before, f.snapshot());
            removeFixtureDocuments(f);
            var stale = active.previewEmptyYearDeletion();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE account SET description='Changed' WHERE accounting_year_id="
                        + "(SELECT id FROM accounting_year WHERE legacy_id=11) AND number=1930");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.deleteEmptyYear(stale));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO accounting_year(legacy_id,company_id,starts_on,ends_on) "
                        + "SELECT 99,id,DATE '2027-01-01',DATE '2027-12-31' FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, active::previewEmptyYearDeletion);
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM accounting_year WHERE legacy_id=99");
                sql.executeUpdate("INSERT INTO voucher(accounting_year_id,number,voucher_date,description) "
                        + "SELECT id,1,DATE '2026-03-01','Posted' FROM accounting_year WHERE legacy_id=11");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, active::previewEmptyYearDeletion);
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void lateForeignKeyFailureRollsBackAndForeignReviewsCannotBeUsed() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            removeFixtureDocuments(f);
            var active = owner.select(71, 11);
            var review = active.previewEmptyYearDeletion();
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("CREATE TABLE test_hold_year(year_ref BIGINT REFERENCES accounting_year(id))");
                sql.executeUpdate("INSERT INTO test_hold_year SELECT id FROM accounting_year WHERE legacy_id=11");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.deleteEmptyYear(review));
            assertEquals(before, f.snapshot());
            assertTrue(active.isActive());
            assertFalse(owner.isBlocked());
            var fresh = active.previewEmptyYearDeletion();
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.deleteEmptyYear(fresh));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void unknownCommittedOutcomeBlocksTheOwnerAndRetiresTheOldLease() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            removeFixtureDocuments(f);
            var active = owner.select(71, 11);
            var review = active.previewEmptyYearDeletion();
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.deleteEmptyYear(review));
            assertTrue(owner.isBlocked());
            assertFalse(active.isActive());
            assertEquals("0", f.value("SELECT COUNT(*) FROM accounting_year WHERE legacy_id=11"));
            assertThrows(SQLException.class, () -> owner.select(71, 11));
        }
    }
    @Test
    void openingBalancesBudgetAndRecordedVatHistoryBlockDeletionWithoutWrites() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            removeFixtureDocuments(f);
            var active = owner.select(71, 11);
            for (String kind : java.util.List.of("opening", "budget", "evidence")) {
                try (var sql = f.anchor.createStatement()) {
                    if (kind.equals("opening")) sql.executeUpdate("INSERT INTO opening_balance(accounting_year_id,account_id,amount) "
                            + "SELECT a.accounting_year_id,a.id,12.34 FROM account a JOIN accounting_year y "
                            + "ON y.id=a.accounting_year_id WHERE y.legacy_id=11 AND a.number=1930");
                    if (kind.equals("budget")) sql.executeUpdate("INSERT INTO budget_entry(accounting_year_id,account_id,period_start,period_end,amount) "
                            + "SELECT a.accounting_year_id,a.id,DATE '2026-01-01',DATE '2026-01-31',12.34 "
                            + "FROM account a JOIN accounting_year y ON y.id=a.accounting_year_id WHERE y.legacy_id=11 AND a.number=1930");
                    if (kind.equals("evidence")) sql.executeUpdate("INSERT INTO vat_history_evidence(company_id,accounting_year_id,fiscal_first,fiscal_last,"
                            + "recorded_at,recorded_by,evidence_reference) SELECT company_id,id,starts_on,ends_on,"
                            + "CURRENT_TIMESTAMP,'Tester','reference' FROM accounting_year WHERE legacy_id=11");
                }
                f.anchor.commit();
                var before = f.snapshot();
                assertThrows(IllegalArgumentException.class, active::previewEmptyYearDeletion, kind);
                assertEquals(before, f.snapshot(), kind);
                try (var sql = f.anchor.createStatement()) {
                    sql.executeUpdate("DELETE FROM " + switch (kind) {
                        case "opening" -> "opening_balance";
                        case "budget" -> "budget_entry";
                        default -> "vat_history_evidence";
                    });
                }
                f.anchor.commit();
            }
        }
    }

}
