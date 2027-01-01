package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedBudgetStore.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSBudget;
import se.swedsoft.bookkeeping.data.SSMonth;

class NormalizedApplicationBudgetTest {
    private static final LocalDate FROM = LocalDate.of(2026, 3, 1);
    private static final LocalDate TO = FROM.plusMonths(1).minusDays(1);
    private static final BigDecimal EXACT = new BigDecimal("123.456789012345678901234567890123");

    @Test
    void monthlyAndYearlyTotalsMatchLegacyBudgetAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("budget-parity");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        LocalDate april = FROM.plusMonths(1);
        LocalDate aprilEnd = april.plusMonths(1).minusDays(1);
        var aprilAmount = new BigDecimal("-40.123456789012345678901234567890");
        var entries = List.of(new Row(3010, FROM, TO, EXACT), new Row(3010, april, aprilEnd, aprilAmount));
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            var active = owner.select(71, 11);
            active.saveBudget(active.budget(), entries);
        }
        try (var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var store = new NormalizedAccountingStore(connection, clock);
            store.setCurrentCompany(store.getCompanies().getFirst());
            var year = store.getYears().getFirst();
            year.getAccountPlan().setAccounts(store.getAccounts(year));
            var account = year.getAccountPlan().getAccount(3010);
            var legacy = new SSBudget();
            legacy.setYear(year);
            var march = new SSMonth(FROM, TO);
            var aprilMonth = new SSMonth(april, aprilEnd);
            legacy.setSaldoForAccountAndMonth(account, march, EXACT);
            legacy.setSaldoForAccountAndMonth(account, aprilMonth, aprilAmount);
            var reopened = store.getBudget(year);
            assertEquals(legacy.getMonths(), reopened.getMonths());
            for (var month : legacy.getMonths()) {
                assertEquals(legacy.getValueForAccountAndMonth(account, month),
                        reopened.getValueForAccountAndMonth(account, month));
            }
            assertEquals(legacy.getSumForAccount(account), reopened.getSumForAccount(account));
            assertEquals(legacy.getSumForAccount(account, april, aprilEnd),
                    reopened.getSumForAccount(account, april, aprilEnd));
        }
    }

    @Test
    void editsBudgetAtomicallyAndPreservesExactAmountAfterReopen(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("budget");
        var entry = new Row(3010, FROM, TO, EXACT);
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var empty = active.budget();
            var saved = active.saveBudget(empty, List.of(entry));
            assertEquals(EXACT, saved.rows().getFirst().amount());
            assertThrows(IllegalArgumentException.class, () -> active.saveBudget(empty, List.of()));
            assertThrows(IllegalArgumentException.class, () -> active.saveBudget(saved, List.of(entry, entry)));
            assertThrows(IllegalArgumentException.class, () -> active.saveBudget(saved,
                    List.of(new Row(9999, FROM, TO, EXACT))));
            var after = f.snapshot();
            after.put("BUDGET_ENTRY", before.get("BUDGET_ENTRY"));
            assertEquals(before, after);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE budget_entry ADD CONSTRAINT late_budget_test CHECK(amount > 0)");
            }
            f.anchor.commit();
            var stored = f.snapshot();
            assertThrows(SQLException.class, () -> active.saveBudget(saved,
                    List.of(entry, new Row(4010, FROM, TO, BigDecimal.ONE.negate()))));
            assertEquals(stored, f.snapshot());
            var other = owner.select(72, 12);
            assertTrue(other.budget().rows().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> other.saveBudget(saved, List.of()));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var active = owner.select(71, 11);
            var review = active.budget();
            assertEquals(List.of(entry), review.rows());
            assertTrue(active.saveBudget(review, List.of()).rows().isEmpty());
        }
    }
}
