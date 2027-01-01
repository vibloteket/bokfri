package org.fribok.bookkeeping.application;

import static org.fribok.bookkeeping.application.NormalizedApplicationVatSettlementPreviewTest.*;
import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.util.List;
import org.fribok.bookkeeping.application.NormalizedApplicationYearCreationTest.Fixture;
import org.fribok.bookkeeping.service.vat.VatSettlementHistory.Period;
import org.junit.jupiter.api.Test;

class NormalizedVatSettlementPostingTest {
    @Test
    void settlementAndOverlapProtectionSurviveFileReopen(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws Exception {
        var url = "jdbc:hsqldb:file:" + temp.resolve("vat");
        try (var f = new Fixture(true, url); var owner = f.owner()) {
            prepared(f, owner);
            var selection = owner.select(71, 11);
            var claim = selection.recordVatEvidence(selection.reviewVatEvidence(), "Recorder", "Archive",
                    List.of(new Period(FROM, TO)), List.of());
            selection.approveVatEvidence(selection.reviewVatEvidence(), claim.id(), "Reviewer");
            assertEquals(2, selection.postVatSettlement(selection.reports().vatSettlementReview(FROM, TO), "Operator"));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> java.sql.DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                java.time.Clock.systemUTC())) {
            var selection = owner.select(71, 11);
            assertEquals(4, selection.voucherRegister().detail(selection.voucherRegister().byNumber(2).id()).rows().size());
            var review = selection.reports().vatSettlementReview(FROM, TO);
            assertTrue(assertThrows(SQLException.class, () -> selection.postVatSettlement(review, "Operator"))
                    .getMessage().contains("overlaps"));
            assertEquals(2, selection.voucherRegister().page(null).headers().size());
        }
    }

    @Test
    void requiresFreshApprovedCoverageAndPostsOneImmutableSettlement() throws Exception {
        try (var f = new Fixture(); var owner = f.owner();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            prepared(f, owner);
            var selection = owner.select(71, 11);
            var reports = selection.reports();
            var original = selection.voucherRegister().byNumber(1);
            var originalRows = selection.voucherRegister().detail(original.id()).rows();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> selection.postVatSettlement(reports.vatSettlementReview(FROM, TO), "Operator"));
            assertEquals(before, f.snapshot());
            var evidence = selection.recordVatEvidence(selection.reviewVatEvidence(), "Recorder", "Archive",
                    List.of(new Period(FROM, TO)), List.of());
            var stale = reports.vatSettlementReview(FROM, TO);
            selection.approveVatEvidence(selection.reviewVatEvidence(), evidence.id(), "Reviewer");
            assertThrows(SQLException.class, () -> selection.postVatSettlement(stale, "Operator"));
            var review = reports.vatSettlementReview(FROM, TO);
            assertEquals(2, selection.postVatSettlement(review, "Operator"));
            assertEquals(originalRows, selection.voucherRegister().detail(original.id()).rows());
            assertThrows(SQLException.class, () -> selection.postVatSettlement(review, "Operator"));
            assertThrows(SQLException.class, () -> selection.postVatSettlement(reports.vatSettlementReview(FROM.plusDays(1), TO), "Operator"));
            var posted = f.snapshot();
            assertThrows(SQLException.class, () -> selection.vouchers().post(selection.vouchers().preview(draft(FROM))));
            assertThrows(SQLException.class, () -> selection.vouchers().post(selection.vouchers().preview(draft(TO))));
            assertEquals(posted, f.snapshot());
            assertEquals(3, selection.vouchers().post(selection.vouchers().preview(draft(TO.plusDays(1)))));
            var settlement = selection.voucherRegister().byNumber(2);
            assertThrows(SQLException.class, () -> selection.vouchers().previewReversal(settlement.id(), TO.plusDays(1), "Wrong flow"));
            assertTrue(f.snapshot().stream().anyMatch(row -> row.startsWith("VAT_SETTLEMENT_POSTING|") && row.endsWith("|Operator")));
        }
    }

    @Test
    void lockedDatesAndLateReceiptFailureLeaveNoVoucher() throws Exception {
        try (var f = new Fixture(); var owner = f.owner()) {
            prepared(f, owner);
            var selection = owner.select(71, 11);
            var reports = selection.reports();
            var evidence = selection.recordVatEvidence(selection.reviewVatEvidence(), "Recorder", "Archive",
                    List.of(new Period(FROM, TO)), List.of());
            selection.approveVatEvidence(selection.reviewVatEvidence(), evidence.id(), "Reviewer");
            try (var db = f.open(); var sql = db.createStatement()) {
                sql.executeUpdate("ALTER TABLE vat_settlement_posting ADD CHECK(posted_by<>'Refuse')");
            }
            var before = f.snapshot();
            var review = reports.vatSettlementReview(FROM, TO);
            var failure = assertThrows(SQLException.class, () -> selection.postVatSettlement(review, "Refuse"));
            assertTrue(failure.getMessage().contains("check constraint"), failure::getMessage);
            assertEquals(before, f.snapshot());
            assertThrows(SQLException.class, () -> selection.postVatSettlement(review, "Other"));
            selection.advancePostingLock(null, FROM, "Operator");
            var locked = f.snapshot();
            assertThrows(SQLException.class, () -> selection.postVatSettlement(reports.vatSettlementReview(FROM, TO), "Operator"));
            assertThrows(IllegalArgumentException.class, () -> reports.vatSettlementReview(FROM.minusYears(1), TO));
            assertEquals(locked, f.snapshot());
        }
    }
}
