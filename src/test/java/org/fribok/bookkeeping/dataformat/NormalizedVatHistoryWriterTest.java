package org.fribok.bookkeeping.dataformat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryWriter.Draft;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryWriter.Target;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Period;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Scope;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

class NormalizedVatHistoryWriterTest {
    private static final Instant AT = Instant.parse("2026-11-28T21:00:00.123456789Z");
    private static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
    private static final Period YEAR = new Period(LocalDate.of(2024, 7, 1), LocalDate.of(2025, 6, 30));
    private static final Period MONTH = new Period(YEAR.first(), YEAR.first().plusDays(30));
    private static final Object PASS = new Object();
    private final NormalizedVatHistoryWriter writer = new NormalizedVatHistoryWriter(CLOCK);
    private final NormalizedVatHistoryReader reader = new NormalizedVatHistoryReader();

    private static final class Fixture implements AutoCloseable {
        final Connection c;
        final Target target;

        Fixture() throws Exception {
            this("jdbc:hsqldb:mem:evidence_record_" + UUID.randomUUID());
        }

        Fixture(String url) throws Exception {
            c = DriverManager.getConnection(url, "sa", "");
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            new SchemaMigrationRunner(CLOCK).migrate(c, NormalizedSchemaMigrations.load());
            sql(c, "ALTER TABLE company ALTER COLUMN id RESTART WITH 3000000000");
            sql(c, "ALTER TABLE accounting_year ALTER COLUMN id RESTART WITH 4000000000");
            sql(c, "INSERT INTO company(legacy_id,name) VALUES(0,'Original')");
            sql(c, "INSERT INTO accounting_year(company_id,legacy_id,starts_on,ends_on) "
                    + "SELECT id,0,DATE '2024-07-01',DATE '2025-06-30' FROM company");
            var h = new NormalizedVatHistoryReader().read(c, 0, 0);
            target = new Target(h.companyRow(), h.yearRow(), h.scope());
            sql(c, "INSERT INTO voucher(accounting_year_id,number,voucher_date,description) VALUES("
                    + target.yearRow() + ",1,DATE '2024-07-01','VAT settlement - not evidence')");
            c.commit();
        }

        Draft draft() {
            return new Draft(target, " Named reviewer ", "archive:'; DROP TABLE voucher; --",
                    List.of(YEAR), List.of(MONTH, MONTH));
        }

        @Override public void close() throws SQLException {
            c.rollback();
            c.close();
        }
    }

    private static void sql(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private static long count(Connection c, String table) throws SQLException {
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            r.next();
            return r.getLong(1);
        }
    }

    private static void assertNoEvidence(Connection c) throws SQLException {
        for (String table : List.of("vat_history_evidence", "vat_history_coverage", "vat_history_known_settlement")) {
            assertEquals(0, count(c, table), table);
        }
    }

    @FunctionalInterface private interface Hook {
        Object intercept(Method method, Object[] args) throws Throwable;
    }

    private static <T> T wrapped(Class<T> type, T delegate, Hook hook) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    Object intercepted = hook.intercept(method, args);
                    if (intercepted != PASS) return intercepted;
                    try {
                        return method.invoke(delegate, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                }));
    }

    @Test
    void recordsExactAttributionNanosecondsDuplicatesAndBigintScopeWithoutTouchingAccountingTest() throws Exception {
        try (var f = new Fixture()) {
            var draft = f.draft();
            var recorded = writer.record(f.c, draft);
            assertTrue(f.target.companyRow() > Integer.MAX_VALUE);
            assertTrue(f.target.yearRow() > Integer.MAX_VALUE);
            assertEquals(AT, recorded.recordedAt());
            assertEquals(draft.recordedBy(), recorded.recordedBy());
            assertEquals(draft.reference(), recorded.reference());
            assertEquals(List.of(YEAR), recorded.claimedCoverage());
            assertEquals(List.of(MONTH, MONTH), recorded.knownSettlements());
            assertEquals(List.of(recorded), reader.read(f.c, 0, 0).evidence());
            assertEquals(1, count(f.c, "voucher"));
            try (var s = f.c.createStatement(); var r = s.executeQuery("SELECT number,description FROM voucher")) {
                r.next();
                assertEquals(1, r.getInt(1));
                assertEquals("VAT settlement - not evidence", r.getString(2));
            }
            f.c.commit();
            assertEquals(recorded, reader.read(f.c, 0, 0).evidence().getFirst());
        }
    }

    @Test
    void draftAndReturnedClaimsAreImmutableAndIndependentOfCallerListsTest() throws Exception {
        try (var f = new Fixture()) {
            var coverage = new ArrayList<>(List.of(YEAR));
            var known = new ArrayList<>(List.of(MONTH));
            var draft = new Draft(f.target, "actor", "reference", coverage, known);
            coverage.clear();
            known.clear();
            var recorded = writer.record(f.c, draft);
            assertEquals(List.of(YEAR), recorded.claimedCoverage());
            assertEquals(List.of(MONTH), recorded.knownSettlements());
            assertThrows(UnsupportedOperationException.class, () -> draft.claimedCoverage().clear());
            assertThrows(UnsupportedOperationException.class, () -> draft.knownSettlements().clear());
            assertThrows(UnsupportedOperationException.class, () -> recorded.claimedCoverage().clear());
            assertThrows(UnsupportedOperationException.class, () -> recorded.knownSettlements().clear());
        }
    }

    @Test
    void emptyExplicitClaimsStayEmptyDespiteVatLikeVoucherDescriptionTest() throws Exception {
        try (var f = new Fixture()) {
            var recorded = writer.record(f.c, new Draft(f.target, "actor", "unreviewed", List.of(), List.of()));
            assertTrue(recorded.claimedCoverage().isEmpty());
            assertTrue(recorded.knownSettlements().isEmpty());
            assertEquals(1, count(f.c, "vat_history_evidence"));
            assertEquals(0, count(f.c, "vat_history_coverage"));
            assertEquals(0, count(f.c, "vat_history_known_settlement"));
        }
    }

    @Test
    void appendDoesNotMergeReplaceDeduplicateOrAcceptExistingClaimsTest() throws Exception {
        try (var f = new Fixture()) {
            var first = writer.record(f.c, f.draft());
            var second = writer.record(f.c, f.draft());
            assertTrue(first.id() != second.id());
            assertEquals(List.of(first, second), reader.read(f.c, 0, 0).evidence());
            assertEquals(2, count(f.c, "vat_history_coverage"));
            assertEquals(4, count(f.c, "vat_history_known_settlement"));
        }
    }

    @Test
    void rejectsWrongSqlIdentitiesLegacyScopeAndFiscalBoundsBeforeAnyEvidenceWriteTest() throws Exception {
        try (var f = new Fixture()) {
            for (Target target : List.of(
                    new Target(f.target.companyRow() + 1, f.target.yearRow(), f.target.scope()),
                    new Target(f.target.companyRow(), f.target.yearRow() + 1, f.target.scope()),
                    new Target(f.target.companyRow(), f.target.yearRow(), new Scope(1, 0, YEAR)),
                    new Target(f.target.companyRow(), f.target.yearRow(), new Scope(0, 1, YEAR)),
                    new Target(f.target.companyRow(), f.target.yearRow(),
                            new Scope(0, 0, new Period(YEAR.first(), YEAR.last().minusDays(1)))))) {
                assertThrows(SQLException.class, () -> writer.record(f.c,
                        new Draft(target, "actor", "reference", List.of(), List.of())));
                assertNoEvidence(f.c);
            }
            sql(f.c, "UPDATE accounting_year SET ends_on=DATE '2025-06-29'");
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void replacementWithSameLegacyIdsAndDatesCannotReuseOldSqlTargetTest() throws Exception {
        try (var f = new Fixture()) {
            sql(f.c, "DELETE FROM voucher");
            sql(f.c, "DELETE FROM accounting_year");
            sql(f.c, "DELETE FROM company");
            sql(f.c, "INSERT INTO company(legacy_id) VALUES(0)");
            sql(f.c, "INSERT INTO accounting_year(company_id,legacy_id,starts_on,ends_on) "
                    + "SELECT id,0,DATE '2024-07-01',DATE '2025-06-30' FROM company");
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void anotherCompanyAndYearAreUntouchedAndCannotBeCrossWiredTest() throws Exception {
        try (var f = new Fixture()) {
            sql(f.c, "INSERT INTO company(legacy_id) VALUES(-1)");
            sql(f.c, "INSERT INTO accounting_year(company_id,legacy_id,starts_on,ends_on) "
                    + "SELECT id,-1,DATE '2024-07-01',DATE '2025-06-30' FROM company WHERE legacy_id=-1");
            var other = reader.read(f.c, -1, -1);
            var target = new Target(other.companyRow(), other.yearRow(), other.scope());
            var draft = new Draft(target, "other actor", "other reference", List.of(), List.of(MONTH));
            var recorded = writer.record(f.c, draft);
            assertTrue(reader.read(f.c, 0, 0).evidence().isEmpty());
            assertEquals(List.of(recorded), reader.read(f.c, -1, -1).evidence());
            assertThrows(SQLException.class, () -> writer.record(f.c, new Draft(
                    new Target(f.target.companyRow(), target.yearRow(), target.scope()),
                    "actor", "wrong company", List.of(), List.of())));
            assertEquals(List.of(recorded), reader.read(f.c, -1, -1).evidence());
        }
    }

    @Test
    void malformedDraftsRejectNullBlankOversizedOrOutOfYearClaimsBeforeSqlTest() throws Exception {
        try (var f = new Fixture()) {
            assertThrows(NullPointerException.class, () -> new Target(0, 0, null));
            assertThrows(NullPointerException.class, () -> new Draft(null, "actor", "ref", List.of(), List.of()));
            assertThrows(NullPointerException.class, () -> new Draft(f.target, null, "ref", List.of(), List.of()));
            assertThrows(NullPointerException.class, () -> new Draft(f.target, "actor", null, List.of(), List.of()));
            assertThrows(NullPointerException.class, () -> new Draft(f.target, "actor", "ref", null, List.of()));
            assertThrows(NullPointerException.class, () -> new Draft(f.target, "actor", "ref", List.of(), null));
            assertThrows(NullPointerException.class, () -> new Draft(f.target, "actor", "ref",
                    Arrays.asList((Period) null), List.of()));
            for (String actor : List.of(" ", "\t\n", "x".repeat(256))) {
                assertThrows(IllegalArgumentException.class,
                        () -> new Draft(f.target, actor, "reference", List.of(), List.of()));
            }
            for (String reference : List.of(" ", "\t\n", "x".repeat(4097))) {
                assertThrows(IllegalArgumentException.class,
                        () -> new Draft(f.target, "actor", reference, List.of(), List.of()));
            }
            for (Period outside : List.of(new Period(YEAR.first().minusDays(1), YEAR.first()),
                    new Period(YEAR.last(), YEAR.last().plusDays(1)))) {
                assertThrows(IllegalArgumentException.class,
                        () -> new Draft(f.target, "actor", "ref", List.of(outside), List.of()));
                assertThrows(IllegalArgumentException.class,
                        () -> new Draft(f.target, "actor", "ref", List.of(), List.of(outside)));
            }
            assertThrows(NullPointerException.class, () -> new NormalizedVatHistoryWriter(null));
            assertThrows(NullPointerException.class, () -> writer.record(null, f.draft()));
            assertThrows(NullPointerException.class, () -> writer.record(f.c, null));
            assertNoEvidence(f.c);
            var maximum = new Draft(f.target, "x".repeat(255), "y".repeat(4096), List.of(), List.of());
            assertEquals(maximum.reference(), writer.record(f.c, maximum).reference());
        }
    }

    @Test
    void rejectsAutocommitAndWeakerIsolationWithoutChangingConnectionTest() throws Exception {
        try (var f = new Fixture()) {
            f.c.setAutoCommit(true);
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertTrue(f.c.getAutoCommit());
            f.c.setAutoCommit(false);
            f.c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertEquals(Connection.TRANSACTION_READ_COMMITTED, f.c.getTransactionIsolation());
            assertNoEvidence(f.c);
        }
    }

    @Test
    void headerConstraintFailureLeavesNoEvidenceOrChildrenTest() throws Exception {
        try (var f = new Fixture()) {
            sql(f.c, "ALTER TABLE vat_history_evidence ADD CONSTRAINT reject_header CHECK(recorded_by='allowed')");
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void lateCoverageFailureRestoresSavepointAndPreservesEarlierCallerWorkAndSavepointTest() throws Exception {
        try (var f = new Fixture()) {
            var existing = writer.record(f.c, f.draft());
            f.c.commit();
            sql(f.c, "ALTER TABLE vat_history_coverage ADD CONSTRAINT reject_second CHECK(position<2)");
            var callerPoint = f.c.setSavepoint();
            sql(f.c, "UPDATE company SET name='Caller work' WHERE legacy_id=0");
            var draft = new Draft(f.target, "actor", "ref", List.of(MONTH, YEAR), List.of(MONTH));
            assertThrows(SQLException.class, () -> writer.record(f.c, draft));
            assertEquals(List.of(existing), reader.read(f.c, 0, 0).evidence());
            try (var s = f.c.createStatement(); var r = s.executeQuery("SELECT name FROM company")) {
                r.next();
                assertEquals("Caller work", r.getString(1));
            }
            f.c.rollback(callerPoint);
            try (var s = f.c.createStatement(); var r = s.executeQuery("SELECT name FROM company")) {
                r.next();
                assertEquals("Original", r.getString(1));
            }
        }
    }

    @Test
    void lateKnownSettlementFailureRollsBackHeaderAndAllPreviouslyInsertedChildrenTest() throws Exception {
        try (var f = new Fixture()) {
            sql(f.c, "ALTER TABLE vat_history_known_settlement ADD CONSTRAINT reject_second CHECK(position<2)");
            assertThrows(SQLException.class, () -> writer.record(f.c, f.draft()));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void missingGeneratedKeyAndUnexpectedUpdateCountBothRollBackActualHeaderInsertTest() throws Exception {
        for (boolean missingKey : List.of(true, false)) {
            try (var f = new Fixture()) {
                var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                    if (method.getName().equals("prepareStatement")
                            && ((String) args[0]).stripLeading().startsWith("INSERT INTO vat_history_evidence")) {
                        var statement = f.c.prepareStatement((String) args[0], (Integer) args[1]);
                        return wrapped(PreparedStatement.class, statement, (m, a) -> {
                            if (missingKey && m.getName().equals("getGeneratedKeys")) {
                                var keys = statement.getGeneratedKeys();
                                assertTrue(keys.next());
                                return keys;
                            }
                            if (!missingKey && m.getName().equals("executeUpdate")) {
                                assertEquals(1, statement.executeUpdate());
                                return 0;
                            }
                            return PASS;
                        });
                    }
                    return PASS;
                });
                assertThrows(SQLException.class, () -> writer.record(guarded, f.draft()));
                assertNoEvidence(f.c);
            }
        }
    }

    @Test
    void failedReadBackAfterAllInsertsRollsBackTheWholeAppendTest() throws Exception {
        try (var f = new Fixture()) {
            var headerReads = new AtomicInteger();
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                if (method.getName().equals("prepareStatement") && ((String) args[0]).contains(
                        "FROM vat_history_evidence WHERE") && headerReads.incrementAndGet() == 2) {
                    throw new SQLException("Injected read-back failure");
                }
                return PASS;
            });
            assertThrows(SQLException.class, () -> writer.record(guarded, f.draft()));
            assertEquals(2, headerReads.get());
            assertNoEvidence(f.c);
        }
    }

    @Test
    void readBackMismatchFailsClosedAndRollsBackTheAppendTest() throws Exception {
        try (var f = new Fixture()) {
            var reads = new AtomicInteger();
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                if (method.getName().equals("prepareStatement") && ((String) args[0]).contains(
                        "FROM vat_history_evidence WHERE") && reads.incrementAndGet() == 2) {
                    sql(f.c, "UPDATE vat_history_evidence SET evidence_reference='changed after insert'");
                }
                return PASS;
            });
            var failure = assertThrows(SQLException.class, () -> writer.record(guarded, f.draft()));
            assertTrue(failure.getMessage().contains("differs"));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void uncheckedDriverFailureAfterEarlierInsertsAlsoRestoresSavepointTest() throws Exception {
        try (var f = new Fixture()) {
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                if (method.getName().equals("prepareStatement") && ((String) args[0]).startsWith(
                        "INSERT INTO vat_history_known_settlement")) {
                    throw new IllegalStateException("Injected unchecked driver failure");
                }
                return PASS;
            });
            assertThrows(IllegalStateException.class, () -> writer.record(guarded, f.draft()));
            assertNoEvidence(f.c);
        }
    }

    @Test
    void failedSavepointRollbackIsSuppressedAndNeverReportedAsSuccessfulRecordingTest() throws Exception {
        try (var f = new Fixture()) {
            sql(f.c, "ALTER TABLE vat_history_known_settlement ADD CONSTRAINT reject_second CHECK(position<2)");
            var rollbacks = new AtomicInteger();
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                if (method.getName().equals("rollback")) {
                    rollbacks.incrementAndGet();
                    throw new SQLException("Injected unconfirmed savepoint rollback");
                }
                return PASS;
            });
            var failure = assertThrows(SQLException.class, () -> writer.record(guarded, f.draft()));
            assertEquals(1, failure.getSuppressed().length);
            assertTrue(failure.getSuppressed()[0].getMessage().contains("unconfirmed"));
            assertEquals(1, rollbacks.get());
            f.c.rollback();
            assertNoEvidence(f.c);
        }
    }

    @Test
    void releaseFailureAfterActualReleaseRequiresCallerRollbackNotRetryOrSuccessTest() throws Exception {
        try (var f = new Fixture()) {
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                if (method.getName().equals("releaseSavepoint")) {
                    f.c.releaseSavepoint((java.sql.Savepoint) args[0]);
                    throw new SQLException("Injected lost release acknowledgement");
                }
                return PASS;
            });
            var failure = assertThrows(SQLException.class, () -> writer.record(guarded, f.draft()));
            assertEquals(1, failure.getSuppressed().length);
            f.c.rollback();
            assertNoEvidence(f.c);
        }
    }

    @Test
    void successNeverCommitsClosesOrSwitchesConnectionStateAndCallerCanRollItBackTest() throws Exception {
        try (var f = new Fixture()) {
            var points = new AtomicInteger();
            var releases = new AtomicInteger();
            var guarded = wrapped(Connection.class, f.c, (method, args) -> {
                String name = method.getName();
                if (name.equals("commit") || name.equals("close") || name.equals("setAutoCommit")
                        || name.equals("setTransactionIsolation") || name.equals("setReadOnly")
                        || name.equals("rollback")) throw new AssertionError("Caller transaction mutation: " + name);
                if (name.equals("setSavepoint")) {
                    assertTrue(args == null || args.length == 0);
                    points.incrementAndGet();
                }
                if (name.equals("releaseSavepoint")) releases.incrementAndGet();
                return PASS;
            });
            var returned = writer.record(guarded, f.draft());
            assertEquals(1, points.get());
            assertEquals(1, releases.get());
            assertTrue(!f.c.getAutoCommit());
            assertTrue(!f.c.isClosed());
            f.c.rollback();
            assertNoEvidence(f.c);
            assertEquals(List.of(YEAR), returned.claimedCoverage());
        }
    }

    @Test
    void committedRecordingSurvivesFileDatabaseShutdownAndReopenTest(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        String url = "jdbc:hsqldb:file:" + directory.resolve("evidence").toAbsolutePath();
        NormalizedVatHistoryReader.Evidence returned;
        var fixture = new Fixture(url);
        try (var c = fixture.c) {
            returned = writer.record(c, fixture.draft());
            c.commit();
            sql(c, "SHUTDOWN");
        }
        try (var c = DriverManager.getConnection(url, "sa", "")) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            assertEquals(List.of(returned), reader.read(c, 0, 0).evidence());
            c.rollback();
            sql(c, "SHUTDOWN");
        }
    }
}
