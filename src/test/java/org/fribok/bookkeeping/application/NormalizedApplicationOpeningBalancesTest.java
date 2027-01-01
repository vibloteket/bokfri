package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.fribok.bookkeeping.application.NormalizedApplicationYearCreationTest.Fixture;
import org.fribok.bookkeeping.application.NormalizedOpeningBalanceCommands.Draft;
import org.fribok.bookkeeping.application.NormalizedOpeningBalanceCommands.Entry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

class NormalizedApplicationOpeningBalancesTest {
    static Draft draft() {
        return new Draft(
                List.of(
                        new Entry(1910, new BigDecimal("123.45")),
                        new Entry(2010, new BigDecimal("-123.45"))));
    }

    static void accounts(Fixture f) throws Exception {
        try (var c = f.open();
                var s = c.createStatement()) {
            for (String values :
                    List.of(
                            "2010,'Equity <html>',TRUE",
                            "1510,'Inactive balance',FALSE",
                            "3010,'Result account',TRUE"))
                s.executeUpdate(
                        "INSERT INTO"
                            + " account(accounting_year_id,number,description,active,project_required,result_unit_required)"
                            + " SELECT id,"
                                + values
                                + ",FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            s.executeUpdate(
                    "INSERT INTO"
                        + " account(accounting_year_id,number,description,active,project_required,result_unit_required)"
                        + " SELECT id,1210,'Foreign balance',TRUE,FALSE,FALSE FROM accounting_year"
                        + " WHERE legacy_id=12");
        }
    }

    static int count(Fixture f, int year) throws Exception {
        try (var c = f.open();
                var r =
                        c.createStatement()
                                .executeQuery(
                                        "SELECT COUNT(*) FROM opening_balance WHERE"
                                            + " accounting_year_id=(SELECT id FROM accounting_year"
                                            + " WHERE legacy_id="
                                                + year
                                                + ")")) {
            r.next();
            return r.getInt(1);
        }
    }

    @Test
    void explicitClosingBalanceDoesNotResolveAccountsThroughLegacyGetters() {
        var year = new se.swedsoft.bookkeeping.data.SSNewAccountingYear();
        var plan = new se.swedsoft.bookkeeping.data.SSAccountPlan();
        plan.setType("BAS95");
        year.setAccountPlan(plan);
        year.setInBalance(java.util.Map.of());
        var account = new se.swedsoft.bookkeeping.data.SSAccount(1930);
        var voucher = new se.swedsoft.bookkeeping.data.SSVoucher(1);
        var row = new se.swedsoft.bookkeeping.data.SSVoucherRow() {
            @Override public se.swedsoft.bookkeeping.data.SSAccount getAccount() {
                throw new AssertionError("Legacy account lookup");
            }
        };
        row.setAccountNr(1930);
        row.setDebet(BigDecimal.ONE);
        voucher.addVoucherRow(row);
        var balances = se.swedsoft.bookkeeping.calc.SSBalanceCalculator.getOutBalance(
                year, List.of(voucher), List.of(account));
        assertEquals(BigDecimal.ONE, balances.get(account));
    }

    static void seedCarryForward(Fixture f) throws Exception {
        try (var db = f.open(); var sql = db.createStatement()) {
            sql.executeUpdate("INSERT INTO accounting_year(legacy_id,company_id,starts_on,ends_on) "
                    + "SELECT 13,id,DATE '2027-01-01',DATE '2027-12-31' FROM company WHERE legacy_id=71");
            sql.executeUpdate("INSERT INTO account_plan(accounting_year_id,name,plan_type) "
                    + "SELECT id,'Next','BAS95' FROM accounting_year WHERE legacy_id=13");
            for (String year : List.of("11", "13")) {
                for (int account : List.of(1930, 2081, 2099, 6570)) {
                    sql.executeUpdate("INSERT INTO account(accounting_year_id,number,active,project_required,result_unit_required) "
                            + "SELECT id," + account + ",TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=" + year);
                }
            }
            sql.executeUpdate("INSERT INTO opening_balance(accounting_year_id,account_id,amount) "
                    + "SELECT accounting_year_id,id,CASE WHEN number=1930 THEN 9851 ELSE -9851 END FROM account "
                    + "WHERE accounting_year_id=(SELECT id FROM accounting_year WHERE legacy_id=11) AND number IN (1930,2081)");
        }
    }

    @Test
    void detectsBankFeeAfterPreliminaryTransferWithoutChangingOpeningBalances() throws Exception {
        try (var f = new Fixture(); var owner = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var end = LocalDate.of(2026, 12, 31);
            seedCarryForward(f);
            var target = owner.select(71, 13);
            var transfer = target.openingBalances();
            var beforeTransfer = f.snapshot();
            var stale = transfer.previewCarryForward();
            assertEquals(Integer.valueOf(11), stale.sourceYearId());
            assertEquals(beforeTransfer, f.snapshot());
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("UPDATE opening_balance SET amount=amount*2");
            }
            var changed = f.snapshot();
            assertThrows(SQLException.class, () -> transfer.create(stale));
            assertEquals(changed, f.snapshot());
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("UPDATE opening_balance SET amount=amount/2");
            }
            assertEquals(2, transfer.create(transfer.previewCarryForward()));
            assertEquals(null, target.postingLockedThrough());
            assertThrows(SQLException.class, transfer::previewCarryForward);
            assertTrue(target.reports().openingDifferences().orElseThrow().isEmpty());
            var previous = owner.select(71, 11);
            var fee = new NormalizedManualVoucherCommands.Draft(end, "Bank fee", List.of(
                    new NormalizedManualVoucherCommands.Row(6570, BigDecimal.ONE, null),
                    new NormalizedManualVoucherCommands.Row(1930, null, BigDecimal.ONE)));
            var reconciled = previous.reviewYearEnd();
            assertTrue(reconciled.differences().isEmpty());
            previous.vouchers().post(previous.vouchers().preview(fee));
            assertThrows(SQLException.class, () -> previous.lockReconciledYear(reconciled, "Operator"));
            assertEquals(null, previous.postingLockedThrough());
            var before = f.snapshot();
            var diff = owner.select(71, 13).reports().openingDifferences().orElseThrow();
            assertEquals(1, diff.size());
            assertEquals(1930, diff.getFirst().account());
            assertEquals(0, new BigDecimal("9850").compareTo(diff.getFirst().previousClosing()));
            assertEquals(0, new BigDecimal("9851").compareTo(diff.getFirst().opening()));
            assertEquals(before, f.snapshot());
            var close = owner.select(71, 11);
            var unreconciled = close.reviewYearEnd();
            assertEquals(diff, unreconciled.differences());
            assertThrows(IllegalArgumentException.class, () -> close.lockReconciledYear(unreconciled, "Operator"));
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("UPDATE opening_balance SET amount=9850 WHERE accounting_year_id="
                        + "(SELECT id FROM accounting_year WHERE legacy_id=13) AND account_id IN "
                        + "(SELECT id FROM account WHERE number=1930)");
            }
            var matchingButUnbalanced = f.snapshot();
            var refused = assertThrows(SQLException.class, close::reviewYearEnd);
            assertTrue(refused.getMessage().contains("do not balance"));
            assertEquals(matchingButUnbalanced, f.snapshot());
            assertEquals(null, close.postingLockedThrough());

            var commandsForResult = close.vouchers();
            commandsForResult.post(commandsForResult.preview(new NormalizedManualVoucherCommands.Draft(
                    end, "Annual result", List.of(
                            new NormalizedManualVoucherCommands.Row(2099, BigDecimal.ONE, null),
                            new NormalizedManualVoucherCommands.Row(6570, null, BigDecimal.ONE)))));
            var nextYear = owner.select(71, 13);
            var reconcile = nextYear.openingBalances();
            // Return the fixture to the preliminary opening before applying the reviewed refresh.
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("UPDATE opening_balance SET amount=9851 WHERE accounting_year_id="
                        + "(SELECT id FROM accounting_year WHERE legacy_id=13) AND account_id IN "
                        + "(SELECT id FROM account WHERE number=1930)");
            }
            var beforeReconciliation = f.snapshot();
            var review = reconcile.previewReconciliation();
            assertEquals(2, review.existing().size());
            assertEquals(beforeReconciliation, f.snapshot());
            assertEquals(3, reconcile.create(review));
            assertThrows(SQLException.class, () -> reconcile.create(review));
            assertTrue(nextYear.reports().openingDifferences().orElseThrow().isEmpty());
            assertEquals(null, nextYear.postingLockedThrough());
            var finalClose = owner.select(71, 11);
            finalClose.lockReconciledYear(finalClose.reviewYearEnd(), "Operator");
            assertEquals(end, finalClose.postingLockedThrough());
            var commands = finalClose.vouchers();
            assertThrows(SQLException.class, () -> commands.post(commands.preview(fee)));
        }
    }

    @Test
    void openingReconciliationRefusesChangedOpeningAndNewJournal() throws Exception {
        try (var f = new Fixture(); var owner = f.owner()) {
            seedCarryForward(f);
            var lease = owner.select(71, 13);
            var opening = lease.openingBalances();
            assertThrows(SQLException.class, opening::previewReconciliation);
            opening.create(opening.previewCarryForward());
            var stale = opening.previewReconciliation();
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("UPDATE opening_balance SET amount=amount*2 WHERE accounting_year_id="
                        + "(SELECT id FROM accounting_year WHERE legacy_id=13)");
            }
            var changed = f.snapshot();
            assertThrows(SQLException.class, () -> opening.create(stale));
            assertEquals(changed, f.snapshot());
            var preview = opening.previewReconciliation();
            var journal = new NormalizedManualVoucherCommands.Draft(lease.year().from(), "Bank fee", List.of(
                    new NormalizedManualVoucherCommands.Row(6570, BigDecimal.ONE, null),
                    new NormalizedManualVoucherCommands.Row(1930, null, BigDecimal.ONE)));
            lease.vouchers().post(lease.vouchers().preview(journal));
            var posted = f.snapshot();
            assertThrows(SQLException.class, () -> opening.create(preview));
            assertThrows(SQLException.class, opening::previewReconciliation);
            assertEquals(posted, f.snapshot());
        }
    }

    @Test
    void lockAddedAfterReviewPreventsBothDesktopAndDirectOpeningBalanceWrites() throws Exception {
        try (var f = new Fixture(); var owner = f.owner()) {
            accounts(f);
            var lease = owner.select(71, 11);
            var commands = lease.openingBalances();
            var review = commands.preview(draft());
            lease.advancePostingLock(null, lease.year().from(), "Operator");
            assertThrows(SQLException.class, () -> commands.create(review));
            try (var sql = f.open()) {
                sql.setAutoCommit(false);
                var writer = new org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter(java.time.Clock.systemUTC());
                assertThrows(SQLException.class, () -> writer.replaceOpeningBalances(sql, 11, java.util.Map.of()));
                sql.rollback();
            }
            assertEquals(0, count(f, 11));
        }
    }

    @Test
    void
            cataloguePreviewAndAtomicInitialInsertPreserveEveryOldRowAndReopenInReportsWithoutLegacySql()
                    throws Exception {
        try (var f = new Fixture();
                var owner = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            accounts(f);
            var lease = owner.select(71, 11);
            var commands = lease.openingBalances();
            var before = f.snapshot();
            assertEquals(
                    List.of(1910, 2010),
                    commands.accounts().stream()
                            .map(NormalizedOpeningBalanceCommands.Account::number)
                            .toList());
            var token = commands.preview(draft());
            assertEquals(before, f.snapshot());
            assertEquals("BAS95", token.planType());
            assertEquals(0, token.plan().difference().signum());
            assertEquals(0, new BigDecimal("123.45").compareTo(token.plan().debitTotal()));
            assertThrows(
                    UnsupportedOperationException.class, () -> token.plan().balances().clear());
            assertEquals(2, commands.create(token));
            assertTrue(lease.isActive());
            var after = f.snapshot();
            assertTrue(after.containsAll(before));
            assertEquals(before.size() + 2, after.size());
            assertEquals(0, count(f, 12));
            assertThrows(SQLException.class, () -> commands.create(token));
            assertThrows(SQLException.class, commands::accounts);
            assertThrows(SQLException.class, () -> commands.preview(draft()));
            try (var reopened = f.owner()) {
                var ledger =
                        reopened.select(71, 11)
                                .reports()
                                .accountLedger(
                                        1910, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
                assertTrue(ledger.report().rows().isEmpty());
                assertEquals(0, new BigDecimal("123.45").compareTo(ledger.report().opening()));
                assertEquals(ledger.report().opening(), ledger.report().closing());
            }
        }
    }

    @Test
    void resultInactiveForeignDuplicateEmptyZeroImbalancedAndExtremeValuesAreRefusedWithoutWrites()
            throws Exception {
        try (var f = new Fixture();
                var owner = f.owner()) {
            accounts(f);
            var commands = owner.select(71, 11).openingBalances();
            var before = f.snapshot();
            var inputs = new ArrayList<Draft>();
            inputs.add(new Draft(List.of()));
            inputs.add(new Draft(List.of(new Entry(1910, BigDecimal.ONE))));
            for (int account : List.of(3010, 1510, 1210, 9999))
                inputs.add(
                        new Draft(
                                List.of(
                                        new Entry(account, BigDecimal.ONE),
                                        new Entry(1910, BigDecimal.ONE.negate()))));
            for (String amount : List.of("0", "0.001", "1E+2147483647", "1E-2147483647"))
                inputs.add(
                        new Draft(
                                List.of(
                                        new Entry(1910, new BigDecimal(amount)),
                                        new Entry(2010, new BigDecimal(amount).negate()))));
            inputs.add(
                    new Draft(
                            List.of(
                                    new Entry(1910, BigDecimal.ONE),
                                    new Entry(1910, BigDecimal.ONE.negate()))));
            inputs.add(
                    new Draft(
                            List.of(
                                    new Entry(1910, new BigDecimal("1.00")),
                                    new Entry(2010, new BigDecimal("-0.99")))));
            inputs.add(
                    new Draft(
                            List.of(
                                    new Entry(1910, null),
                                    new Entry(2010, BigDecimal.ONE.negate()))));
            for (var input : inputs)
                assertThrows(IllegalArgumentException.class, () -> commands.preview(input));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
        }
    }

    @Test
    void rawMissingOrUnknownPlanTypesAreRefusedInsteadOfLegacyBasDefaults() throws Exception {
        for (String type : Arrays.asList(null, "", "UNKNOWN"))
            try (var f = new Fixture();
                    var owner = f.owner()) {
                accounts(f);
                var commands = owner.select(71, 11).openingBalances();
                try (var c = f.open();
                        var q =
                                c.prepareStatement(
                                        "UPDATE account_plan SET plan_type=? WHERE"
                                            + " accounting_year_id=(SELECT id FROM accounting_year"
                                            + " WHERE legacy_id=11)")) {
                    q.setString(1, type);
                    q.executeUpdate();
                }
                var before = f.snapshot();
                assertThrows(SQLException.class, commands::accounts);
                assertThrows(SQLException.class, () -> commands.preview(draft()));
                assertEquals(before, f.snapshot());
            }
    }

    @Test
    void anyExistingBalanceEvenZeroOrJournalEvenEmptyBlocksInitialSetup() throws Exception {
        for (boolean balance : List.of(true, false))
            try (var f = new Fixture();
                    var owner = f.owner()) {
                accounts(f);
                var commands = owner.select(71, 11).openingBalances();
                if (balance)
                    try (var c = f.open()) {
                        c.createStatement()
                                .executeUpdate(
                                        "INSERT INTO"
                                            + " opening_balance(accounting_year_id,account_id,amount)"
                                            + " SELECT accounting_year_id,id,0 FROM account WHERE"
                                            + " number=1910 AND accounting_year_id=(SELECT id FROM"
                                            + " accounting_year WHERE legacy_id=11)");
                    }
                else NormalizedApplicationVoucherRegisterTest.insert(f, 11, 1, "No rows");
                var before = f.snapshot();
                assertThrows(SQLException.class, commands::accounts);
                assertThrows(SQLException.class, () -> commands.preview(draft()));
                assertEquals(before, f.snapshot());
            }
    }

    @Test
    void staleCataloguesCompanyYearTypeOrNewJournalInvalidateSingleUsePreview() throws Exception {
        for (String sql :
                List.of(
                        "UPDATE account SET description='Changed' WHERE number=2010",
                        "UPDATE account SET active=FALSE WHERE number=2010",
                        "UPDATE account_plan SET plan_type='BAS96' WHERE accounting_year_id=(SELECT"
                                + " id FROM accounting_year WHERE legacy_id=11)",
                        "UPDATE company SET name='Changed' WHERE legacy_id=71",
                        "UPDATE accounting_year SET ends_on=DATE '2026-12-30' WHERE"
                                + " legacy_id=11")) {
            try (var f = new Fixture();
                    var owner = f.owner()) {
                accounts(f);
                var commands = owner.select(71, 11).openingBalances();
                var token = commands.preview(draft());
                try (var c = f.open()) {
                    c.createStatement().executeUpdate(sql);
                }
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> commands.create(token));
                assertEquals(before, f.snapshot());
                assertThrows(SQLException.class, () -> commands.create(token));
            }
        }
        try (var f = new Fixture();
                var owner = f.owner()) {
            accounts(f);
            var commands = owner.select(71, 11).openingBalances();
            var token = commands.preview(draft());
            NormalizedApplicationVoucherRegisterTest.insert(f, 11, 1, "Inserted since preview");
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> commands.create(token));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void lateSecondInsertFailureRollsBackEveryBalanceAndCanRetryOnlyWithFreshPreview()
            throws Exception {
        try (var f = new Fixture()) {
            accounts(f);
            var fail = new AtomicBoolean(true);
            try (var owner = failingOwner(f, fail)) {
                var commands = owner.select(71, 11).openingBalances();
                var token = commands.preview(draft());
                var before = f.snapshot();
                assertThrows(SQLException.class, () -> commands.create(token));
                assertEquals(before, f.snapshot());
                assertFalse(owner.isBlocked());
                assertThrows(SQLException.class, () -> commands.create(token));
                fail.set(false);
                assertEquals(2, commands.create(commands.preview(draft())));
                assertEquals(2, count(f, 11));
            }
        }
    }

    @Test
    void commitUncertaintyBlocksAllFamiliesAndKnownCommitCloseFailureReportsSuccess()
            throws Exception {
        for (String mode : List.of("before", "after", "runtime", "close"))
            try (var f = new Fixture();
                    var owner = f.owner()) {
                accounts(f);
                var lease = owner.select(71, 11);
                var commands = lease.openingBalances();
                var token = commands.preview(draft());
                f.failure = mode;
                if (mode.equals("close")) {
                    assertEquals(2, commands.create(token));
                    assertFalse(owner.isBlocked());
                } else {
                    if (mode.equals("runtime"))
                        assertThrows(IllegalStateException.class, () -> commands.create(token));
                    else assertThrows(SQLException.class, () -> commands.create(token));
                    assertTrue(owner.isBlocked());
                    int opens = f.opens.get();
                    assertThrows(SQLException.class, commands::accounts);
                    assertThrows(SQLException.class, () -> lease.reports().accounts());
                    assertThrows(SQLException.class, () -> lease.voucherRegister().page(null));
                    assertThrows(SQLException.class, () -> lease.vouchers().accounts());
                    assertThrows(SQLException.class, owner::companies);
                    assertEquals(opens, f.opens.get());
                }
                assertEquals(mode.equals("after") || mode.equals("close") ? 2 : 0, count(f, 11));
            }
    }

    @Test
    void foreignReplacedAndClosedTokensRefuseBeforeSqlWhileOtherYearDataIsPreserved()
            throws Exception {
        try (var f = new Fixture();
                var owner = f.owner();
                var other = f.owner()) {
            accounts(f);
            var commands = owner.select(71, 11).openingBalances();
            var token = commands.preview(draft());
            var foreign = other.select(72, 12).openingBalances();
            int opens = f.opens.get();
            assertThrows(SQLException.class, () -> foreign.create(token));
            assertEquals(opens, f.opens.get());
            try (var c = f.open()) {
                c.createStatement()
                        .executeUpdate(
                                "UPDATE account SET description='Foreign changed' WHERE"
                                        + " number=1210");
            }
            assertEquals(2, commands.create(token));
            assertEquals(0, count(f, 12));
            owner.select(72, 12);
            opens = f.opens.get();
            assertThrows(SQLException.class, commands::accounts);
            assertEquals(opens, f.opens.get());
            owner.close();
            opens = f.opens.get();
            assertThrows(SQLException.class, () -> owner.select(71, 11));
            assertEquals(opens, f.opens.get());
        }
    }

    @Test
    void acceptedInsertCompletesOnOriginalLeaseAfterOwnerClosure() throws Exception {
        try (var f = new Fixture();
                var owner = f.owner();
                var executor = Executors.newSingleThreadExecutor()) {
            accounts(f);
            var commands = owner.select(71, 11).openingBalances();
            var token = commands.preview(draft());
            f.entered = new CountDownLatch(1);
            f.release = new CountDownLatch(1);
            var pending = executor.submit(() -> commands.create(token));
            try {
                assertTrue(f.entered.await(5, TimeUnit.SECONDS));
                owner.close();
            } finally {
                f.release.countDown();
            }
            assertEquals(2, pending.get(5, TimeUnit.SECONDS));
            assertEquals(2, count(f, 11));
            assertEquals(0, count(f, 12));
        }
    }

    static NormalizedApplicationOwner failingOwner(Fixture f, AtomicBoolean fail) {
        return new NormalizedApplicationOwner(
                () -> {
                    var c = f.open();
                    var count = new AtomicInteger();
                    return (Connection)
                            Proxy.newProxyInstance(
                                    Connection.class.getClassLoader(),
                                    new Class<?>[] {Connection.class},
                                    (p, m, a) -> {
                                        try {
                                            var value = m.invoke(c, a);
                                            if (m.getName().equals("prepareStatement")
                                                    && ((String) a[0])
                                                            .startsWith(
                                                                    "INSERT INTO"
                                                                            + " opening_balance"
                                                                            + " ")) {
                                                var statement = (PreparedStatement) value;
                                                return Proxy.newProxyInstance(
                                                        PreparedStatement.class.getClassLoader(),
                                                        new Class<?>[] {PreparedStatement.class},
                                                        (sp, sm, sa) -> {
                                                            try {
                                                                var result =
                                                                        sm.invoke(statement, sa);
                                                                if (sm.getName()
                                                                                .equals(
                                                                                        "executeUpdate")
                                                                        && count.incrementAndGet()
                                                                                == 2
                                                                        && fail.get())
                                                                    throw new SQLException(
                                                                            "Late second opening"
                                                                                    + " insert"
                                                                                    + " failure");
                                                                return result;
                                                            } catch (InvocationTargetException e) {
                                                                throw e.getCause();
                                                            }
                                                        });
                                            }
                                            return value;
                                        } catch (InvocationTargetException e) {
                                            throw e.getCause();
                                        }
                                    });
                },
                Clock.systemUTC());
    }
}
