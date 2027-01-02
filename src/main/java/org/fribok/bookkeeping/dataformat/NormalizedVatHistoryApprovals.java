package org.fribok.bookkeeping.dataformat;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Stores explicit assent to an exact claim, separately from any posting authorization. */
public final class NormalizedVatHistoryApprovals {
    private NormalizedVatHistoryApprovals() {}

    /** Attribution is operator-supplied, not an authenticated user identity. */
    public record Approval(long evidenceId, Instant at, String actor) {}

    /** Reads approvals scoped by current evidence; changed approved claims fail closed. */
    public static List<Approval> read(Connection connection, NormalizedVatHistoryReader.History history)
            throws SQLException {
        requireTransaction(connection);
        var result = new ArrayList<Approval>();
        try (var query = connection.prepareStatement("""
                SELECT a.evidence_id,a.approved_at,a.approved_by,a.evidence_fingerprint
                FROM vat_history_approval a JOIN vat_history_evidence e ON e.id=a.evidence_id
                WHERE e.company_id=? AND e.accounting_year_id=? ORDER BY a.evidence_id
                """)) {
            query.setLong(1, history.companyRow());
            query.setLong(2, history.yearRow());
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    long id = rows.getLong(1);
                    if (!fingerprint(history, evidence(history, id)).equals(rows.getString(4))) {
                        throw new SQLException("Approved VAT evidence no longer matches the recorded claim");
                    }
                    result.add(new Approval(id, rows.getObject(2, OffsetDateTime.class).toInstant(), rows.getString(3)));
                }
            }
        }
        return List.copyOf(result);
    }

    /** Appends approval in the caller's transaction; never writes a ledger entry. */
    public static Approval approve(Connection connection, NormalizedVatHistoryReader.History expected,
            long evidenceId, String actor, Clock clock) throws SQLException {
        requireTransaction(connection);
        if (actor == null || actor.isBlank() || actor.length() > 255) {
            throw new IllegalArgumentException("Enter the approving operator's name");
        }
        var current = new NormalizedVatHistoryReader().read(connection, expected.scope().company(), expected.scope().year());
        if (!expected.equals(current)) throw new IllegalArgumentException("VAT evidence changed; review again");
        var claim = evidence(current, evidenceId);
        if (claim.claimedCoverage().isEmpty() && claim.knownSettlements().isEmpty()) {
            throw new IllegalArgumentException("Empty claims cannot be approved");
        }
        if (read(connection, current).stream().anyMatch(a -> a.evidenceId() == evidenceId)) {
            throw new IllegalArgumentException("VAT evidence is already approved");
        }
        var now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        try (var insert = connection.prepareStatement("""
                INSERT INTO vat_history_approval(evidence_id,approved_at,approved_by,evidence_fingerprint)
                VALUES(?,?,?,?)
                """)) {
            insert.setLong(1, evidenceId);
            insert.setObject(2, now);
            insert.setString(3, actor);
            insert.setString(4, fingerprint(current, claim));
            if (insert.executeUpdate() != 1) throw new SQLException("VAT evidence approval not saved");
        }
        return new Approval(evidenceId, now.toInstant(), actor);
    }

    private static NormalizedVatHistoryReader.Evidence evidence(NormalizedVatHistoryReader.History history, long id) {
        return history.evidence().stream().filter(e -> e.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("VAT evidence not found in the selected year"));
    }

    private static String fingerprint(NormalizedVatHistoryReader.History history, NormalizedVatHistoryReader.Evidence claim) {
        var bounds = history.scope().fiscalYear();
        var writer = new CanonicalFingerprintWriter().writeBoundary("VAT evidence approval v1")
                .writeLong(history.companyRow()).writeLong(history.yearRow()).writeDate(bounds.first()).writeDate(bounds.last())
                .writeLong(claim.id()).writeInstant(claim.recordedAt()).writeString(claim.recordedBy()).writeString(claim.reference())
                .writeBoundary("coverage");
        claim.claimedCoverage().forEach(p -> writer.writeDate(p.first()).writeDate(p.last()));
        writer.writeBoundary("known settlements");
        claim.knownSettlements().forEach(p -> writer.writeDate(p.first()).writeDate(p.last()));
        return writer.finish();
    }

    private static void requireTransaction(Connection connection) throws SQLException {
        if (Objects.requireNonNull(connection).getAutoCommit()
                || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("VAT evidence approvals require a caller-owned serializable transaction");
        }
    }
}
