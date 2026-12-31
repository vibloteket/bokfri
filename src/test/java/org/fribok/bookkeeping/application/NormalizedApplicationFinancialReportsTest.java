package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.fribok.bookkeeping.application.NormalizedApplicationYearCreationTest.Fixture;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Draft;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.junit.jupiter.api.Test;

import java.lang.reflect.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

class NormalizedApplicationFinancialReportsTest {
    static final LocalDate FROM = LocalDate.of(2026, 6, 1), TO = LocalDate.of(2026, 6, 30);

    static Draft draft(LocalDate date, String amount) {
        return new Draft(
                date,
                "Explicit report source",
                List.of(
                        new Row(1910, new BigDecimal(amount), null),
                        new Row(3010, null, new BigDecimal(amount))));
    }

    static void accounts(Fixture f) throws Exception {
        NormalizedApplicationManualVoucherTest.accounts(f);
        try (var c = f.open();
                var s = c.createStatement()) {
            s.executeUpdate(
                    "INSERT INTO opening_balance(accounting_year_id,account_id,amount) SELECT"
                        + " accounting_year_id,id,10 FROM account WHERE number=1910 AND"
                        + " accounting_year_id=(SELECT id FROM accounting_year WHERE"
                        + " legacy_id=11)");
            s.executeUpdate(
                    "INSERT INTO opening_balance(accounting_year_id,account_id,amount) SELECT"
                        + " accounting_year_id,id,-10 FROM account WHERE number=3010 AND"
                        + " accounting_year_id=(SELECT id FROM accounting_year WHERE"
                        + " legacy_id=11)");
        }
    }

    static void postedAndReversed(Fixture f, NormalizedApplicationOwner owner) throws Exception {
        accounts(f);
        var lease = owner.select(71, 11);
        var commands = lease.vouchers();
        commands.post(commands.preview(draft(LocalDate.of(2026, 5, 1), "5")));
        commands.post(commands.preview(draft(LocalDate.of(2026, 6, 15), "100.25")));
        long id = lease.voucherRegister().page(null).headers().get(0).id();
        commands.postReversal(
                commands.previewReversal(id, LocalDate.of(2026, 6, 16), "Exact reversal"));
    }

    static void money(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    @Test
    void reportsCombineOpeningPriorPeriodPostingAndReversalWithoutLegacySqlOrWrites()
            throws Exception {
        try (var f = new Fixture();
                var setup = f.owner()) {
            postedAndReversed(f, setup);
            try (var observed = new Observed(f);
                    var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
                var lease = observed.owner.select(71, 11);
                var reports = lease.reports();
                observed.reset();
                var before = f.snapshot();
                var trial = reports.trialBalance(FROM, TO);
                var ledger = reports.accountLedger(1910, FROM, TO);
                assertEquals(71, trial.scope().company());
                assertEquals(11, trial.scope().year());
                assertEquals(3, trial.scope().maximumVoucher());
                var cash =
                        trial.report().rows().stream()
                                .filter(r -> r.account() == 1910)
                                .findFirst()
                                .orElseThrow();
                money("15", cash.opening());
                money("100.25", cash.debit());
                money("100.25", cash.credit());
                money("15", cash.closing());
                money("0", trial.report().openingTotal());
                money("200.50", trial.report().debitTotal());
                money("200.50", trial.report().creditTotal());
                money("0", trial.report().closingTotal());
                money("15", ledger.report().opening());
                money("15", ledger.report().closing());
                assertEquals(
                        List.of(2, 3),
                        ledger.report().rows().stream().map(r -> r.voucherNumber()).toList());
                money("115.25", ledger.report().rows().get(0).balance());
                assertEquals(before, f.snapshot());
                assertEquals(0, observed.commits.get());
                assertEquals(2, observed.closes.get());
                assertEquals(4, observed.rollbacks.get());
                assertTrue(lease.isActive(), "Reads must preserve the current lease");
                assertThrows(
                        UnsupportedOperationException.class, () -> trial.report().rows().clear());
                assertThrows(
                        UnsupportedOperationException.class, () -> ledger.report().rows().clear());
            }
        }
    }

    @Test
    void ownReportsUseStableCompanyScopeAndDetachBeforeRendering() throws Exception {
        final long id = 2147483648L;
        final long foreignId = id + 1;
        try (var f = new Fixture();
                var setup = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            accounts(f);
            var vouchers = setup.select(71, 11).vouchers();
            vouchers.post(vouchers.preview(draft(FROM.plusDays(2), "125.50")));
            try (var c = f.open(); var s = c.createStatement()) {
                s.executeUpdate("""
                        INSERT INTO own_report(id,legacy_id,company_id,number,name)
                        SELECT 2147483648,40,id,7,'Selected sales' FROM company WHERE legacy_id=71
                        UNION ALL
                        SELECT 2147483649,41,id,7,'Other sales' FROM company WHERE legacy_id=72
                        """);
                s.executeUpdate("INSERT INTO own_report_heading VALUES"
                        + " (2147483648,0,'HEADING1','Revenue'),(2147483648,1,'HEADING2','Sales')");
                s.executeUpdate("INSERT INTO own_report_account_row"
                        + " (own_report_id,heading_row_number,row_number,account_number)"
                        + " VALUES (2147483648,1,0,3010)");
                s.executeUpdate("INSERT INTO own_report_account_budget VALUES"
                        + " (2147483648,1,0,DATE '2026-06-01',DATE '2026-06-30',4.000000000000000000000000000001)");
            }
            var before = f.snapshot();
            try (var observed = new Observed(f)) {
                var reports = observed.owner.select(71, 11).reports();
                observed.reset();
                var summaries = reports.ownReports();
                assertEquals(1, summaries.size());
                assertEquals(id, summaries.getFirst().id());
                assertThrows(UnsupportedOperationException.class, summaries::clear);
                assertTrue(reports.ownReport(foreignId, FROM, TO).isEmpty());
                var snapshot = reports.ownReport(id, FROM.minusMonths(12), TO).orElseThrow();
                assertEquals("Company 0", snapshot.company());
                assertEquals(1, snapshot.lastVoucher());
                money("125.50", snapshot.figures().actual().get(3010));
                money("4.000000000000000000000000000001", snapshot.figures().budget().get(3010));
                money("121.499999999999999999999999999999", snapshot.figures().deviation().get(3010));
                assertEquals(0, observed.commits.get());
                assertEquals(3, observed.closes.get());
                assertEquals(6, observed.rollbacks.get());
                var next = observed.owner.select(72, 12).reports();
                assertEquals(foreignId, next.ownReports().getFirst().id());
                assertTrue(next.ownReport(id, FROM, TO).isEmpty());
                int opens = observed.opens.get();
                assertThrows(SQLException.class, reports::ownReports);
                assertThrows(SQLException.class, () -> reports.ownReport(id, FROM, TO));
                observed.owner.close();
                assertTrue(snapshot.render().pageCount() > 0);
                assertEquals(opens, observed.opens.get());
            }
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void ownReportWritesAreScopedAndRejectStaleDefinitionsAndRetiredLeases() throws Exception {
        try (var f = new Fixture(); var owner = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var before = f.snapshot();
            var draft = new NormalizedOwnReportStore.Draft("Sales", null, null, List.of(
                    new NormalizedOwnReportStore.Heading(0, "HEADING1", "Revenue", List.of())));
            var first = owner.select(71, 11).reports();
            var saved = first.createOwnReport(draft);
            long id = saved.summary().id();
            assertEquals(Optional.of(saved), first.ownReportDefinition(id));
            var other = owner.select(72, 12).reports();
            int opens = f.opens.get();
            assertThrows(SQLException.class, () -> first.createOwnReport(draft));
            assertEquals(opens, f.opens.get());
            assertTrue(other.ownReportDefinition(id).isEmpty());
            assertThrows(SQLException.class, () -> other.replaceOwnReport(saved, draft));
            assertThrows(SQLException.class, () -> other.deleteOwnReport(saved));
            assertTrue(other.ownReports().isEmpty());
            var current = owner.select(71, 11).reports();
            var replacement = current.replaceOwnReport(saved,
                    new NormalizedOwnReportStore.Draft("Sales corrected", null, null, saved.headings()));
            assertEquals(id, replacement.summary().id());
            assertThrows(SQLException.class, () -> current.deleteOwnReport(saved));
            assertEquals(Optional.of(replacement), current.ownReportDefinition(id));
            current.deleteOwnReport(replacement);
            assertTrue(current.ownReportDefinition(id).isEmpty());
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void editsAndCopiesMigratedShapeWithoutAffectingOtherDefinitionsAfterReopen(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("report-definitions");
        long originalId;
        long copyId;
        try (var f = new Fixture(true, url); var owner = f.owner()) {
            accounts(f);
            var selected = owner.select(71, 11);
            var vouchers = selected.vouchers();
            vouchers.post(vouchers.preview(draft(FROM.plusDays(2), "125.50")));
            try (var c = f.open(); var sql = c.createStatement()) {
                sql.executeUpdate("INSERT INTO own_report(id,legacy_id,company_id,number,name) "
                        + "SELECT 2147483648,1,id,1,'Migrated report' FROM company WHERE legacy_id=71");
                sql.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,0,'HEADING2','Sales')");
                sql.executeUpdate("INSERT INTO own_report_account_row "
                        + "(own_report_id,heading_row_number,row_number,account_number) VALUES(2147483648,0,0,3010)");
                sql.executeUpdate("INSERT INTO own_report_account_budget VALUES "
                        + "(2147483648,0,0,DATE '2026-06-01',DATE '2026-06-30',4)");
            }
            var reports = selected.reports();
            var original = reports.ownReports().getFirst();
            originalId = original.id();
            var source = reports.ownReportDefinition(originalId).orElseThrow();
            var copy = reports.copyOwnReport(source, new NormalizedOwnReportStore.Draft("Copy", null, null,
                    source.headings()));
            copyId = copy.summary().id();
            var adjusted = new NormalizedOwnReportStore.AccountRow(0, 3010, "Sales corrected", null, null, null,
                    null, null, null, List.of(new NormalizedOwnReportStore.Budget(FROM, TO, new BigDecimal("15.125"))));
            reports.replaceOwnReport(source, new NormalizedOwnReportStore.Draft("Updated", null, null,
                    List.of(new NormalizedOwnReportStore.Heading(0, "HEADING2", "Different heading", List.of(adjusted)))));
            assertThrows(SQLException.class, () -> reports.copyOwnReport(source,
                    new NormalizedOwnReportStore.Draft("Stale", null, null, source.headings())));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var reports = owner.select(71, 11).reports();
            var updated = reports.ownReport(originalId, FROM, TO).orElseThrow().figures();
            var original = reports.ownReport(copyId, FROM, TO).orElseThrow().figures();
            money("125.50", updated.actual().get(3010));
            money("15.125", updated.budget().get(3010));
            money("110.375", updated.deviation().get(3010));
            money("4", original.budget().get(3010));
            reports.deleteOwnReport(reports.ownReportDefinition(copyId).orElseThrow());
            assertTrue(reports.ownReportDefinition(originalId).isPresent());
        }
    }

    @Test
    void uncertainOwnReportCommitBlocksAllActionsBeforeAndAfterDurability() throws Exception {
        var draft = new NormalizedOwnReportStore.Draft("Sales", null, null, List.of());
        for (String failure : List.of("before", "after")) {
            try (var f = new Fixture(); var owner = f.owner()) {
                var selected = owner.select(71, 11);
                f.failure = failure;
                assertThrows(SQLException.class, () -> selected.reports().createOwnReport(draft));
                assertTrue(owner.isBlocked());
                int opens = f.opens.get();
                assertThrows(SQLException.class, () -> selected.reports().createOwnReport(draft));
                assertThrows(SQLException.class, selected.customers()::documents);
                assertEquals(opens, f.opens.get());
                try (var c = f.open()) {
                    var store = new NormalizedOwnReportStore(c);
                    assertEquals(failure.equals("after") ? 1 : 0, store.list(71).size());
                    assertTrue(store.list(72).isEmpty());
                }
            }
        }
    }

    @Test
    void changedSelectedYearMakesOwnReportReadsFailWithoutRetargeting() throws Exception {
        try (var f = new Fixture(); var owner = f.owner()) {
            var reports = owner.select(71, 11).reports();
            try (var c = f.open(); var s = c.createStatement()) {
                s.executeUpdate("UPDATE accounting_year SET ends_on=DATE '2026-11-30' WHERE legacy_id=11");
            }
            assertThrows(SQLException.class, reports::ownReports);
            assertThrows(SQLException.class, () -> reports.ownReport(0, FROM, TO));
            var draft = new NormalizedOwnReportStore.Draft("Refused", null, null, List.of());
            assertThrows(SQLException.class, () -> reports.createOwnReport(draft));
            assertFalse(owner.isBlocked());
            assertTrue(owner.select(71, 11).reports().ownReports().isEmpty());
        }
    }

    @Test
    void rawDecimalsAddedRowsInactiveAccountsAndNullReferencesFollowExistingReportSemantics()
            throws Exception {
        try (var f = new Fixture();
                var owner = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            accounts(f);
            long id =
                    NormalizedApplicationVoucherRegisterTest.insert(f, 11, 5, "<html>Literal\nrow");
            try (var c = f.open();
                    var s = c.createStatement()) {
                s.executeUpdate(
                        "UPDATE account SET active=FALSE,description=NULL WHERE number=1910 AND"
                            + " accounting_year_id=(SELECT id FROM accounting_year WHERE"
                            + " legacy_id=11)");
                for (String values :
                        List.of(
                                "0,a.id,1.234567890123,NULL,FALSE,TRUE",
                                "1,a.id,999,NULL,TRUE,FALSE",
                                "2,NULL,88,NULL,FALSE,FALSE",
                                "3,a.id,NULL,NULL,FALSE,FALSE"))
                    s.executeUpdate(
                            "INSERT INTO"
                                + " voucher_row(voucher_id,accounting_year_id,row_number,account_id,debit,credit,crossed,added)"
                                + " SELECT "
                                    + id
                                    + ",a.accounting_year_id,"
                                    + values
                                    + " FROM account a WHERE number=1910 AND"
                                    + " accounting_year_id=(SELECT id FROM accounting_year WHERE"
                                    + " legacy_id=11)");
                s.executeUpdate(
                        "INSERT INTO voucher(accounting_year_id,number,voucher_date) SELECT"
                            + " id,99,NULL FROM accounting_year WHERE legacy_id=11");
                s.executeUpdate(
                        "INSERT INTO"
                            + " voucher_row(voucher_id,accounting_year_id,row_number,account_id,debit,crossed,added)"
                            + " SELECT v.id,v.accounting_year_id,0,a.id,900,FALSE,FALSE FROM"
                            + " voucher v JOIN account a ON"
                            + " a.accounting_year_id=v.accounting_year_id AND a.number=1910 WHERE"
                            + " v.number=99");
            }
            var reports = owner.select(71, 11).reports();
            var before = f.snapshot();
            var ledger = reports.accountLedger(1910, FROM, TO);
            assertEquals(1, ledger.report().rows().size());
            money("11.234567890123", ledger.report().closing());
            assertNull(ledger.report().description());
            assertEquals("<html>Literal\nrow", ledger.report().rows().get(0).description());
            assertEquals(99, ledger.scope().maximumVoucher());
            assertTrue(reports.accounts().stream().anyMatch(a -> a.number() == 1910));
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void invalidDatesForeignAccountsAndCompanyIsolationCannotBorrowOtherYearData()
            throws Exception {
        try (var f = new Fixture();
                var owner = f.owner()) {
            accounts(f);
            var reports = owner.select(71, 11).reports();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> reports.trialBalance(null, TO));
            assertThrows(IllegalArgumentException.class, () -> reports.trialBalance(TO, FROM));
            assertThrows(
                    IllegalArgumentException.class, () -> reports.accountLedger(8010, FROM, TO));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> reports.trialBalance(FROM, LocalDate.of(2027, 1, 1)));
            assertEquals(before, f.snapshot());
            assertFalse(owner.isBlocked());
            var foreign = owner.select(72, 12).reports();
            assertTrue(foreign.trialBalance(FROM, TO).report().rows().isEmpty());
            assertTrue(foreign.accounts().stream().noneMatch(a -> a.number() == 3010));
            assertThrows(
                    IllegalArgumentException.class, () -> foreign.accountLedger(3010, FROM, TO));
        }
    }

    @Test
    void explicitRefreshUsesNewPostingsWhileEarlierImmutableResultsRemainSnapshots()
            throws Exception {
        try (var f = new Fixture();
                var owner = f.owner()) {
            accounts(f);
            var lease = owner.select(71, 11);
            var old = lease.reports().accountLedger(1910, FROM, TO);
            money("10", old.report().closing());
            assertNull(old.scope().maximumVoucher());
            lease.vouchers()
                    .post(lease.vouchers().preview(draft(LocalDate.of(2026, 6, 15), "25.75")));
            var current = lease.reports().accountLedger(1910, FROM, TO);
            money("35.75", current.report().closing());
            assertEquals(1, current.report().rows().size());
            assertEquals(1, current.scope().maximumVoucher());
            money("10", old.report().closing());
            assertTrue(old.report().rows().isEmpty());
        }
    }

    @Test
    void changedOrUnknownYearBoundsAreRefusedWithoutFallbackDefaults() throws Exception {
        try (var f = new Fixture();
                var owner = f.owner()) {
            var reports = owner.select(71, 11).reports();
            try (var c = f.open()) {
                c.createStatement()
                        .executeUpdate(
                                "UPDATE accounting_year SET ends_on=DATE '2026-12-30' WHERE"
                                    + " legacy_id=11");
            }
            assertThrows(SQLException.class, () -> reports.trialBalance(FROM, TO));
            try (var c = f.open()) {
                c.createStatement()
                        .executeUpdate(
                                "UPDATE accounting_year SET starts_on=NULL WHERE legacy_id=11");
            }
            var unknown = owner.select(71, 11).reports();
            assertThrows(SQLException.class, unknown::accounts);
            assertFalse(owner.isBlocked());
        }
    }

    @Test
    void replacedAndClosedReadersRefuseBeforeOpeningSql() throws Exception {
        try (var f = new Fixture();
                var observed = new Observed(f)) {
            var old = observed.owner.select(71, 11).reports();
            observed.owner.select(72, 12);
            int opens = observed.opens.get();
            assertThrows(SQLException.class, old::accounts);
            assertThrows(SQLException.class, () -> old.trialBalance(FROM, TO));
            assertEquals(opens, observed.opens.get());
            var current = observed.owner.select(71, 11).reports();
            current.close();
            opens = observed.opens.get();
            assertThrows(SQLException.class, current::accounts);
            assertEquals(opens, observed.opens.get());
            var last = observed.owner.select(71, 11).reports();
            observed.owner.close();
            opens = observed.opens.get();
            assertThrows(SQLException.class, () -> last.accountLedger(1910, FROM, TO));
            assertEquals(opens, observed.opens.get());
        }
    }

    @Test
    void uncertainManualCommitBlocksReportsBeforeOpeningAnyConnection() throws Exception {
        try (var f = new Fixture();
                var owner = f.owner()) {
            accounts(f);
            var lease = owner.select(71, 11);
            var reports = lease.reports();
            var token = lease.vouchers().preview(draft(LocalDate.of(2026, 6, 15), "25"));
            f.failure = "after";
            assertThrows(SQLException.class, () -> lease.vouchers().post(token));
            int opens = f.opens.get();
            assertThrows(SQLException.class, reports::accounts);
            assertThrows(SQLException.class, () -> reports.trialBalance(FROM, TO));
            assertThrows(SQLException.class, () -> reports.accountLedger(1910, FROM, TO));
            assertThrows(SQLException.class, reports::ownReports);
            assertThrows(SQLException.class, () -> reports.ownReport(0, FROM, TO));
            assertEquals(opens, f.opens.get());
        }
    }

    @Test
    void readQueryRollbackAndCloseFailuresDoNotBecomeUncertainCommitsAndCanRecover()
            throws Exception {
        try (var f = new Fixture();
                var observed = new Observed(f)) {
            var reports = observed.owner.select(71, 11).reports();
            for (String mode : List.of("query", "rollback", "close")) {
                observed.reset();
                observed.failure = mode;
                assertThrows(SQLException.class, () -> reports.trialBalance(FROM, TO));
                assertFalse(observed.owner.isBlocked());
                assertEquals(0, observed.commits.get());
                assertEquals(1, observed.closes.get());
                observed.failure = "";
                assertTrue(reports.trialBalance(FROM, TO).report().rows().isEmpty());
            }
        }
    }

    @Test
    void sharedGateSerializesSelectionAndOwnerClosureDiscardsPendingReadPayload() throws Exception {
        try (var f = new Fixture();
                var observed = new Observed(f);
                var executor = Executors.newFixedThreadPool(2)) {
            var reader = observed.owner.select(71, 11).reports();
            observed.entered = new CountDownLatch(1);
            observed.release = new CountDownLatch(1);
            var reading = executor.submit(() -> reader.trialBalance(FROM, TO));
            assertTrue(observed.entered.await(5, TimeUnit.SECONDS));
            var selecting = executor.submit(() -> observed.owner.select(72, 12));
            Thread.sleep(100);
            assertFalse(selecting.isDone());
            observed.release.countDown();
            reading.get(5, TimeUnit.SECONDS);
            selecting.get(5, TimeUnit.SECONDS);
            var next = observed.owner.select(71, 11).reports();
            observed.entered = new CountDownLatch(1);
            observed.release = new CountDownLatch(1);
            var pending =
                    executor.submit(
                            () ->
                                    assertThrows(
                                            SQLException.class, () -> next.trialBalance(FROM, TO)));
            assertTrue(observed.entered.await(5, TimeUnit.SECONDS));
            observed.owner.close();
            observed.release.countDown();
            pending.get(5, TimeUnit.SECONDS);
            assertEquals(0, observed.commits.get());
        }
    }

    static final class Observed implements AutoCloseable {
        final AtomicInteger opens = new AtomicInteger(),
                commits = new AtomicInteger(),
                rollbacks = new AtomicInteger(),
                closes = new AtomicInteger();
        final NormalizedApplicationOwner owner;
        volatile String failure = "";
        volatile CountDownLatch entered, release;

        Observed(Fixture f) {
            owner =
                    new NormalizedApplicationOwner(
                            () -> {
                                assertFalse(javax.swing.SwingUtilities.isEventDispatchThread());
                                opens.incrementAndGet();
                                var c = f.open();
                                boolean[] report = {false};
                                return (Connection)
                                        Proxy.newProxyInstance(
                                                Connection.class.getClassLoader(),
                                                new Class<?>[] {Connection.class},
                                                (p, m, a) -> {
                                                    try {
                                                        if (m.getName().equals("commit")) {
                                                            commits.incrementAndGet();
                                                            fail("Reports must never commit");
                                                        }
                                                        if (m.getName().equals("rollback")) {
                                                            rollbacks.incrementAndGet();
                                                            if (report[0]
                                                                    && failure.equals("rollback"))
                                                                throw new SQLException(
                                                                        "report rollback");
                                                        }
                                                        if (m.getName().equals("close")) {
                                                            closes.incrementAndGet();
                                                            c.close();
                                                            if (failure.equals("close"))
                                                                throw new SQLException(
                                                                        "report close");
                                                            return null;
                                                        }
                                                        if (m.getName()
                                                                .equals("prepareStatement")) {
                                                            String sql = (String) a[0];
                                                            assertFalse(
                                                                    sql.matches(
                                                                            "(?is)\\s*(INSERT|UPDATE|DELETE|MERGE|CREATE|ALTER|DROP|TRUNCATE)\\b.*"));
                                                            if (sql.toLowerCase(Locale.ROOT)
                                                                    .contains("from voucher ")) {
                                                                report[0] = true;
                                                                if (failure.equals("query"))
                                                                    throw new SQLException(
                                                                            "report query");
                                                                var signal = entered;
                                                                var wait = release;
                                                                if (signal != null) {
                                                                    signal.countDown();
                                                                    if (!wait.await(
                                                                            5, TimeUnit.SECONDS))
                                                                        throw new SQLException(
                                                                                "report timeout");
                                                                }
                                                            }
                                                        }
                                                        return m.invoke(c, a);
                                                    } catch (InvocationTargetException e) {
                                                        throw e.getCause();
                                                    }
                                                });
                            },
                            Clock.systemUTC());
        }

        void reset() {
            commits.set(0);
            rollbacks.set(0);
            closes.set(0);
        }

        public void close() {
            if (release != null) release.countDown();
            owner.close();
        }
    }
}
