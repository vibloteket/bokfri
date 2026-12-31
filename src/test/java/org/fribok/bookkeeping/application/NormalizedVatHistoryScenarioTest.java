package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.fribok.bookkeeping.application.NormalizedApplicationVatSettlementPreviewTest.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.application.NormalizedApplicationFinancialReportsTest.Observed;
import org.fribok.bookkeeping.application.NormalizedApplicationYearCreationTest.Fixture;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory;
import org.junit.jupiter.api.Test;

class NormalizedVatHistoryScenarioTest {
    static void evidence(Fixture f) throws Exception {
        try (var db = f.open(); var sql = db.createStatement()) {
            for (String who : List.of("A", "B")) {
                sql.executeUpdate("INSERT INTO vat_history_evidence(company_id,accounting_year_id,fiscal_first,fiscal_last,"
                        + "recorded_at,recorded_by,evidence_reference) SELECT company_id,id,starts_on,ends_on,"
                        + "CURRENT_TIMESTAMP,'" + who + "','Reference' FROM accounting_year WHERE legacy_id=11");
            }
            sql.executeUpdate("INSERT INTO vat_history_coverage SELECT id,1,DATE '2026-06-01',DATE '2026-06-15' "
                    + "FROM vat_history_evidence WHERE recorded_by='A'");
            sql.executeUpdate("INSERT INTO vat_history_coverage SELECT id,1,DATE '2026-06-16',DATE '2026-06-30' "
                    + "FROM vat_history_evidence WHERE recorded_by='B'");
            sql.executeUpdate("INSERT INTO vat_history_known_settlement SELECT id,1,DATE '2026-06-20',DATE '2026-06-25' "
                    + "FROM vat_history_evidence WHERE recorded_by='B'");
        }
    }

    @Test
    void explicitHypotheticalSelectionNeverAcceptsClaimsOrWritesAndWarnsAboutAllOverlaps() throws Exception {
        try (var f = new Fixture(); var setup = f.owner()) {
            prepared(f, setup);
            evidence(f);
            var before = f.snapshot();
            try (var observed = new Observed(f); var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
                var reports = observed.owner.select(71, 11).reports();
                var review = reports.vatSettlementReview(FROM, TO);
                var captured = reports.capturedVatHistory(review);
                assertEquals(2, captured.evidence().size());
                long a = captured.evidence().get(0).id(), b = captured.evidence().get(1).id();
                int opens = observed.opens.get();
                var none = reports.inspectVatHistoryScenario(review, List.of());
                assertEquals(List.of(VatSettlementHistory.Kind.UNREVIEWED_COVERAGE,
                        VatSettlementHistory.Kind.KNOWN_SETTLEMENT_OVERLAP),
                        none.findings().stream().map(VatSettlementHistory.Finding::kind).toList());
                assertEquals(new VatSettlementHistory.Period(FROM, TO), none.findings().getFirst().period());
                var one = reports.inspectVatHistoryScenario(review, List.of(a));
                assertEquals(new VatSettlementHistory.Period(LocalDate.of(2026, 6, 16), TO), one.findings().getFirst().period());
                var both = reports.inspectVatHistoryScenario(review, List.of(a, b));
                assertEquals(List.of(VatSettlementHistory.Kind.KNOWN_SETTLEMENT_OVERLAP),
                        both.findings().stream().map(VatSettlementHistory.Finding::kind).toList());
                assertThrows(UnsupportedOperationException.class, () -> both.findings().clear());
                assertThrows(IllegalArgumentException.class, () -> reports.inspectVatHistoryScenario(review, List.of(a, a)));
                assertThrows(IllegalArgumentException.class, () -> reports.inspectVatHistoryScenario(review, List.of(Long.MAX_VALUE)));
                assertEquals(opens, observed.opens.get());
                assertEquals(0, observed.commits.get());
                assertEquals(before, f.snapshot());
                try (var db = f.open(); var sql = db.createStatement()) {
                    sql.executeUpdate("UPDATE vat_history_evidence SET evidence_reference='Changed' WHERE id=" + a);
                }
                assertEquals(both, reports.inspectVatHistoryScenario(review, List.of(a, b)));
                assertEquals(NormalizedFinancialReports.VatSettlementSourceState.CHANGED, reports.checkVatSettlementSources(review));
                var other = observed.owner.select(72, 12).reports();
                assertThrows(IllegalArgumentException.class, () -> other.inspectVatHistoryScenario(review, List.of(a)));
                assertThrows(SQLException.class, () -> reports.capturedVatHistory(review));
            }
        }
    }
    @Test
    void noEvidenceAndNoFindingsAreOnlyHypothetical() throws Exception {
        try (var f = new Fixture(); var owner = f.owner()) {
            prepared(f, owner);
            var reports = owner.select(71, 11).reports();
            var emptyReview = reports.vatSettlementReview(FROM, TO);
            assertEquals(List.of(VatSettlementHistory.Kind.UNREVIEWED_COVERAGE),
                    reports.inspectVatHistoryScenario(emptyReview, List.of()).findings().stream()
                            .map(VatSettlementHistory.Finding::kind).toList());
            evidence(f);
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("DELETE FROM vat_history_known_settlement");
            }
            var review = reports.vatSettlementReview(FROM, TO);
            var ids = reports.capturedVatHistory(review).evidence().stream()
                    .map(org.fribok.bookkeeping.dataformat.NormalizedVatHistoryReader.Evidence::id).toList();
            var scenario = reports.inspectVatHistoryScenario(review, ids);
            assertTrue(scenario.findings().isEmpty());
            assertEquals(ids, scenario.assumedEvidenceIds());
            assertThrows(UnsupportedOperationException.class, () -> scenario.assumedEvidenceIds().clear());
        }
    }

}
