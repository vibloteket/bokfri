package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Period;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedVatEvidenceRecordingTest {
    @Test
    void recordsClaimsOnlyWithFreshScopedReviewAndRollsBackLateFailure(@TempDir Path temp) throws Exception {
        var period = new Period(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30));
        var url = "jdbc:hsqldb:file:" + temp.resolve("evidence");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var selection = owner.select(71, 11);
            var pending = selection.reviewVatEvidence();
            var stale = selection.reviewVatEvidence();
            var stored = selection.recordVatEvidence(pending, "Reviewer", "Archive", List.of(period), List.of());
            assertEquals(List.of(period), stored.claimedCoverage());
            assertEquals(List.of(stored), selection.reports().vatHistoryEvidence().evidence());
            assertThrows(IllegalArgumentException.class,
                    () -> selection.recordVatEvidence(pending, "Reviewer", "Retry", List.of(), List.of()));
            assertThrows(IllegalArgumentException.class,
                    () -> selection.recordVatEvidence(stale, "Reviewer", "Stale", List.of(), List.of()));
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE vat_history_known_settlement ADD CONSTRAINT refuse_claim CHECK (position<>1)");
            }
            fixture.anchor.commit();
            var before = fixture.snapshot();
            var failing = selection.reviewVatEvidence();
            assertThrows(SQLException.class,
                    () -> selection.recordVatEvidence(failing, "Reviewer", "Late fail", List.of(period), List.of(period)));
            assertEquals(before, fixture.snapshot());
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class,
                    () -> other.recordVatEvidence(failing, "Reviewer", "Foreign", List.of(), List.of()));
            assertTrue(other.reviewVatEvidence().history().evidence().isEmpty());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var records = owner.select(71, 11).reports().vatHistoryEvidence().evidence();
            assertEquals(1, records.size());
            assertEquals(List.of(period), records.getFirst().claimedCoverage());
            assertEquals("Archive", records.getFirst().reference());
        }
    }
}
