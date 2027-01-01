package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Draft;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSVoucher;

class NormalizedPostingPeriodTest {
    @Test
    void locksInclusiveBoundaryAndAllowsAnAppendOnlyCorrectionInOpenPeriod() throws Exception {
        var date = LocalDate.of(2026, 6, 16);
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            var commands = selection.vouchers();
            commands.post(commands.preview(draft(date.minusDays(1))));
            var original = selection.voucherRegister().byNumber(1);
            var originalRows = selection.voucherRegister().detail(original.id()).rows();
            assertNull(selection.postingLockedThrough());
            selection.advancePostingLock(null, date, "Operator");
            assertEquals(date, selection.postingLockedThrough());
            assertThrows(SQLException.class, () -> selection.advancePostingLock(null, date.plusDays(2), "Operator"));
            assertThrows(SQLException.class, () -> selection.advancePostingLock(date, date.minusDays(1), "Operator"));
            var before = fixture.snapshot();
            for (var closed : List.of(date.minusDays(1), date)) {
                assertThrows(SQLException.class, () -> commands.post(commands.preview(draft(closed))));
            }
            var writer = new NormalizedAccountingWriter(NormalizedApplicationOwnerTest.CLOCK);
            assertThrows(SQLException.class, () -> writer.updateVoucher(fixture.anchor, 11, new SSVoucher(1, date.plusDays(1))));
            assertThrows(SQLException.class, () -> writer.deleteVoucher(fixture.anchor, 11, 1));
            assertThrows(SQLException.class, () -> writer.deleteCompany(fixture.anchor, 71));
            fixture.anchor.rollback();
            assertEquals(before, fixture.snapshot());
            assertEquals(2, commands.postReversal(commands.previewReversal(original.id(), date.plusDays(1), "Correction")));
            assertEquals(originalRows, selection.voucherRegister().detail(original.id()).rows());
            assertNull(owner.select(72, 12).postingLockedThrough());
        }
    }

    private static Draft draft(LocalDate date) {
        return new Draft(date, "Test", List.of(new Row(1930, BigDecimal.TEN, null), new Row(3010, null, BigDecimal.TEN)));
    }
}
