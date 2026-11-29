package org.fribok.bookkeeping.dataformat;

import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader.Evidence;
import org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader.History;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Period;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Scope;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/** Records explicit history claims only; never accepts coverage or authorizes settlement posting. */
public final class NormalizedVatHistoryWriter {
    private final Clock clock;
    private final NormalizedVatHistoryReader reader = new NormalizedVatHistoryReader();

    /** Explicit expected SQL identities and legacy selection/fiscal bounds, not a capability. */
    public record Target(long companyRow, long yearRow, Scope scope) {
        public Target {
            Objects.requireNonNull(scope, "explicit scope");
        }
    }

    /** Immutable explicit claims. Actor/reference text is attribution, not authenticated authority. */
    public record Draft(
            Target target, String recordedBy, String reference,
            List<Period> claimedCoverage, List<Period> knownSettlements) {
        public Draft {
            Objects.requireNonNull(target, "explicit target");
            requireText(recordedBy, 255);
            requireText(reference, 4096);
            claimedCoverage = List.copyOf(claimedCoverage);
            knownSettlements = List.copyOf(knownSettlements);
            for (Period period : claimedCoverage) {
                requireWithin(target.scope().fiscalYear(), period);
            }
            for (Period period : knownSettlements) {
                requireWithin(target.scope().fiscalYear(), period);
            }
        }
    }

    /**
     * Creates a recorder with an explicit timestamp source. The clock conveys no review authority.
     * @param clock timestamp source, read once per attempted record after scope validation
     */
    public NormalizedVatHistoryWriter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "explicit clock");
    }

    /**
     * Appends one evidence header and its ordered child claims in the caller's serializable
     * transaction. Revalidates SQL identities and fiscal bounds, then reads back exact stored facts.
     * Empty/overlapping/duplicate claims are allowed; no accepted baseline or voucher is created.
     *
     * <p>An unnamed savepoint protects earlier caller work from a failed append. There is no commit,
     * full rollback, connection close or state change. On ANY exception the caller must roll back its
     * transaction before reuse and must not automatically retry. Cleanup failures are suppressed on
     * the original exception; they never imply successful restoration. Returned evidence is still
     * uncommitted, not an acknowledgement of durable recording or posting permission.
     *
     * @param connection caller-owned transaction, autocommit off and SERIALIZABLE
     * @param draft explicit scope, attribution and period claims; never inferred from vouchers
     * @return immutable exact read-back evidence, pending the caller's commit
     * @throws SQLException if scope/schema/read/write/savepoint validation fails
     */
    public Evidence record(Connection connection, Draft draft) throws SQLException {
        Objects.requireNonNull(connection, "explicit connection");
        Objects.requireNonNull(draft, "explicit draft");
        Target target = draft.target();
        requireTarget(target, reader.read(connection, target.scope().company(), target.scope().year()));
        var recordedAt = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        var savepoint = connection.setSavepoint();
        try {
            long id;
            try (var statement = connection.prepareStatement("""
                    INSERT INTO vat_history_evidence(company_id,accounting_year_id,fiscal_first,fiscal_last,
                      recorded_at,recorded_by,evidence_reference) VALUES(?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS)) {
                statement.setLong(1, target.companyRow());
                statement.setLong(2, target.yearRow());
                statement.setObject(3, target.scope().fiscalYear().first());
                statement.setObject(4, target.scope().fiscalYear().last());
                statement.setObject(5, recordedAt);
                statement.setString(6, draft.recordedBy());
                statement.setString(7, draft.reference());
                requireOne(statement.executeUpdate());
                try (var keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Missing history evidence identity");
                    }
                    id = keys.getLong(1);
                    if (keys.wasNull() || keys.next()) {
                        throw new SQLException("Invalid history evidence identity");
                    }
                }
            }
            insertPeriods(connection, id, draft.claimedCoverage(), true);
            insertPeriods(connection, id, draft.knownSettlements(), false);
            History after = reader.read(connection, target.scope().company(), target.scope().year());
            requireTarget(target, after);
            Evidence stored = after.evidence().stream().filter(e -> e.id() == id).findFirst()
                    .orElseThrow(() -> new SQLException("Recorded history evidence is missing"));
            var expected = new Evidence(id, recordedAt.toInstant(), draft.recordedBy(), draft.reference(),
                    draft.claimedCoverage(), draft.knownSettlements());
            if (!expected.equals(stored)) {
                throw new SQLException("Recorded history evidence differs from explicit claims");
            }
            connection.releaseSavepoint(savepoint);
            return stored;
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback(savepoint);
                connection.releaseSavepoint(savepoint);
            } catch (SQLException | RuntimeException cleanup) {
                if (cleanup != failure) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    private static void insertPeriods(Connection connection, long id, List<Period> periods, boolean coverage)
            throws SQLException {
        if (periods.isEmpty()) {
            return;
        }
        String table = coverage ? "vat_history_coverage" : "vat_history_known_settlement";
        try (var statement = connection.prepareStatement("INSERT INTO " + table
                + "(evidence_id,position,period_first,period_last) VALUES(?,?,?,?)")) {
            for (int position = 0; position < periods.size(); position++) {
                Period period = periods.get(position);
                statement.setLong(1, id);
                statement.setInt(2, position + 1);
                statement.setObject(3, period.first());
                statement.setObject(4, period.last());
                requireOne(statement.executeUpdate());
            }
        }
    }

    private static void requireOne(int count) throws SQLException {
        if (count != 1) {
            throw new SQLException("Expected one recorded history row");
        }
    }

    private static void requireTarget(Target target, History current) throws SQLException {
        if (target.companyRow() != current.companyRow() || target.yearRow() != current.yearRow()
                || !target.scope().equals(current.scope())) {
            throw new SQLException("History recording target no longer matches");
        }
    }

    private static void requireText(String text, int maximum) {
        Objects.requireNonNull(text, "explicit attribution");
        if (text.isBlank() || text.length() > maximum) {
            throw new IllegalArgumentException("Missing or oversized history attribution");
        }
    }

    private static void requireWithin(Period bounds, Period period) {
        if (period.first().isBefore(bounds.first()) || period.last().isAfter(bounds.last())) {
            throw new IllegalArgumentException("Claimed history period outside fiscal year");
        }
    }
}
