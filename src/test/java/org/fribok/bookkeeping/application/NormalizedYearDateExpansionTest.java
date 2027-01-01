package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedYearDateExpansionTest {
    private static final LocalDate FROM = LocalDate.of(2025, 12, 1);
    private static final LocalDate TO = LocalDate.of(2027, 1, 31);

    @Test
    void lockAddedAfterReviewPreventsChangingFiscalBounds() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            var review = selection.previewYearDateExpansion(FROM, TO);
            selection.advancePostingLock(null, selection.year().from(), "Operator");
            var before = fixture.snapshot();
            assertThrows(IllegalArgumentException.class, () -> selection.expandYearDates(review));
            assertThrows(IllegalArgumentException.class, () -> selection.previewYearDateExpansion(FROM, TO));
            assertEquals(before, fixture.snapshot());
        }
    }

    @Test
    void previewIsReadOnlyAndConfirmedExpansionRetiresSelectionAndPersists(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("year-dates");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var review = active.previewYearDateExpansion(FROM, TO);
            assertEquals(before, f.snapshot());
            assertEquals(FROM, review.from());
            assertEquals(TO, review.to());
            active.expandYearDates(review);
            assertFalse(active.isActive());
            assertThrows(SQLException.class, () -> active.accountDefinitions());
            assertThrows(SQLException.class, () -> active.expandYearDates(review));
            var after = f.snapshot();
            assertNotEquals(before.get("ACCOUNTING_YEAR"), after.get("ACCOUNTING_YEAR"));
            after.put("ACCOUNTING_YEAR", before.get("ACCOUNTING_YEAR"));
            assertEquals(before, after);
            var fresh = owner.select(71, 11);
            assertEquals(FROM, fresh.year().from());
            assertEquals(TO, fresh.year().to());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            assertEquals(FROM, owner.select(71, 11).year().from());
            assertEquals(TO, owner.select(71, 11).year().to());
        }
    }

    @Test
    void refusesShrinkOverlapEvidencePostingAndStaleReviewsWithoutChanges() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class,
                    () -> active.previewYearDateExpansion(LocalDate.of(2026, 2, 1), TO));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO accounting_year(legacy_id,company_id,starts_on,ends_on) "
                        + "SELECT 99,id,DATE '2025-01-01',DATE '2025-12-31' FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            var overlapping = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewYearDateExpansion(FROM, TO));
            assertEquals(overlapping, f.snapshot());
            try (var sql = f.anchor.createStatement()) { sql.executeUpdate("DELETE FROM accounting_year WHERE legacy_id=99"); }
            f.anchor.commit();
            var review = active.previewYearDateExpansion(FROM, TO);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO vat_history_evidence(company_id,accounting_year_id,fiscal_first,fiscal_last,"
                        + "recorded_at,recorded_by,evidence_reference) SELECT company_id,id,starts_on,ends_on,"
                        + "CURRENT_TIMESTAMP,'Tester','reference' FROM accounting_year WHERE legacy_id=11");
            }
            f.anchor.commit();
            var evidence = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.expandYearDates(review));
            assertEquals(evidence, f.snapshot());
            assertTrue(active.isActive());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM vat_history_evidence");
                sql.executeUpdate("INSERT INTO voucher(accounting_year_id,number,voucher_date,description) "
                        + "SELECT id,1,DATE '2026-02-01','Posted' FROM accounting_year WHERE legacy_id=11");
            }
            f.anchor.commit();
            var posted = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewYearDateExpansion(FROM, TO));
            assertEquals(posted, f.snapshot());
        }
    }

    @Test
    void lateSqlFailureRollsBackAndUnknownCommitBlocksAllActions() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var review = active.previewYearDateExpansion(FROM, TO);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE accounting_year ADD CONSTRAINT test_year_limit CHECK(ends_on<=DATE '2026-12-31')");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.expandYearDates(review));
            assertEquals(before, f.snapshot());
            assertTrue(active.isActive());
            assertFalse(owner.isBlocked());
            assertThrows(IllegalArgumentException.class, () -> active.expandYearDates(review));
            try (var sql = f.anchor.createStatement()) { sql.executeUpdate("ALTER TABLE accounting_year DROP CONSTRAINT test_year_limit"); }
            f.anchor.commit();
            var retry = active.previewYearDateExpansion(FROM, TO);
            f.failure.set("before");
            assertThrows(SQLException.class, () -> active.expandYearDates(retry));
            assertTrue(owner.isBlocked());
            assertFalse(active.isActive());
            assertThrows(SQLException.class, () -> owner.select(71, 11));
        }
    }
    @Test
    void postCommitFailureFencesTheLeaseEvenWhenDatesWereDurable(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("uncertain-year");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var active = owner.select(71, 11);
            var review = active.previewYearDateExpansion(FROM, TO);
            f.failure.set("after");
            assertThrows(SQLException.class, () -> active.expandYearDates(review));
            assertTrue(owner.isBlocked());
            assertFalse(active.isActive());
            assertEquals("2027-01-31", f.value("SELECT ends_on FROM accounting_year WHERE legacy_id=11"));
            assertThrows(SQLException.class, () -> owner.select(71, 11));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            assertEquals(TO, owner.select(71, 11).year().to());
        }
    }

    @Test
    void confirmedCommitFollowedByCloseErrorRetiresOldLeaseWithoutClaimingUnknownOutcome() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var review = active.previewYearDateExpansion(FROM, TO);
            f.failure.set("close");
            var failure = assertThrows(SQLException.class, () -> active.expandYearDates(review));
            assertTrue(failure.getMessage().contains("saved"));
            assertFalse(owner.isBlocked());
            assertFalse(active.isActive());
            f.failure.set("");
            assertEquals(TO, owner.select(71, 11).year().to());
        }
    }

    @Test
    void openingBalancesAndBudgetsAddedAfterReviewPreventDateChanges() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var review = active.previewYearDateExpansion(FROM, TO);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO opening_balance(accounting_year_id,account_id,amount) "
                        + "SELECT a.accounting_year_id,a.id,12.34 FROM account a JOIN accounting_year y "
                        + "ON y.id=a.accounting_year_id WHERE y.legacy_id=11 AND a.number=1930");
            }
            f.anchor.commit();
            var balances = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.expandYearDates(review));
            assertEquals(balances, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM opening_balance");
                sql.executeUpdate("INSERT INTO budget_entry(accounting_year_id,account_id,period_start,period_end,amount) "
                        + "SELECT a.accounting_year_id,a.id,DATE '2026-01-01',DATE '2026-01-31',12.34 "
                        + "FROM account a JOIN accounting_year y ON y.id=a.accounting_year_id "
                        + "WHERE y.legacy_id=11 AND a.number=1930");
            }
            f.anchor.commit();
            var budget = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> active.previewYearDateExpansion(FROM, TO));
            assertEquals(budget, f.snapshot());
        }
    }

}
