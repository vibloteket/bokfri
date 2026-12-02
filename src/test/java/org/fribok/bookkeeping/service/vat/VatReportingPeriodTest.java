package org.fribok.bookkeeping.service.vat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.fribok.bookkeeping.service.vat.VatReportingPeriod.Range;
import org.junit.jupiter.api.Test;

class VatReportingPeriodTest {
    @Test
    void previousMonthHandlesYearBoundaryAndLeapDay() {
        expect(1, "2026-01-01", "2025-12-01", "2025-12-31");
        expect(1, "2024-03-01", "2024-02-01", "2024-02-29");
        expect(1, "2025-03-31", "2025-02-01", "2025-02-28");
        expect(1, "2026-12-02", "2026-11-01", "2026-11-30");
    }

    @Test
    void quarterIsLastCompletedCalendarQuarterNotRollingThreeMonths() {
        expect(3, "2026-12-02", "2026-07-01", "2026-09-30");
        expect(3, "2026-10-01", "2026-07-01", "2026-09-30");
        expect(3, "2026-09-30", "2026-04-01", "2026-06-30");
        expect(3, "2026-04-01", "2026-01-01", "2026-03-31");
        expect(3, "2026-01-01", "2025-10-01", "2025-12-31");
    }

    @Test
    void annualUsesKnownCalendarYearNotTwelveRollingMonths() {
        var previous = range("2025-01-01", "2025-12-31");
        var current = range("2026-01-01", "2026-12-31");
        assertEquals(previous, VatReportingPeriod.suggest(12, LocalDate.of(2026, 12, 2),
                List.of(current, previous)).orElseThrow());
        assertEquals(previous, VatReportingPeriod.suggest(12, LocalDate.of(2026, 12, 31),
                List.of(current, previous)).orElseThrow());
        assertEquals(current, VatReportingPeriod.suggest(12, LocalDate.of(2027, 1, 1),
                List.of(current, previous)).orElseThrow());
    }

    @Test
    void annualRespectsBrokenShortAndExtendedAccountingYears() {
        for (Range year : List.of(range("2025-07-01", "2026-06-30"),
                range("2026-01-01", "2026-06-30"), range("2025-01-01", "2026-06-30"))) {
            assertEquals(year, VatReportingPeriod.suggest(12, LocalDate.of(2026, 7, 1),
                    List.of(year)).orElseThrow());
            assertTrue(VatReportingPeriod.suggest(12, LocalDate.of(2026, 6, 30), List.of(year)).isEmpty());
        }
    }

    @Test
    void missingAmbiguousAndInvalidAnnualHistoryHasNoGuess() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        var current = range("2026-01-01", "2026-12-31");
        assertTrue(VatReportingPeriod.suggest(12, today, List.of(current)).isEmpty());
        assertTrue(VatReportingPeriod.suggest(12, today, List.of()).isEmpty());
        assertTrue(VatReportingPeriod.suggest(12, today, List.of(current, current)).isEmpty());
        assertTrue(VatReportingPeriod.suggest(12, today,
                List.of(current, range("2025-07-01", "2026-06-30"))).isEmpty());
        assertTrue(VatReportingPeriod.suggest(12, today, Arrays.asList((Range) null)).isEmpty());
        assertTrue(VatReportingPeriod.suggest(12, today, List.of(new Range(null, today))).isEmpty());
    }

    @Test
    void legacySettingsDoNotSilentlyBecomeMonthly() {
        for (Integer setting : Arrays.asList(null, 0, -1, 2, 999)) {
            assertTrue(VatReportingPeriod.suggest(setting, LocalDate.of(2026, 12, 2), List.of()).isEmpty());
        }
    }

    @Test
    void selectedYearIsNeverSilentlyChangedOrClipped() {
        var year = range("2026-01-01", "2026-12-31");
        assertTrue(VatReportingPeriod.within(year, year));
        assertTrue(VatReportingPeriod.within(range("2026-02-01", "2026-02-28"), year));
        assertFalse(VatReportingPeriod.within(range("2025-10-01", "2025-12-31"), year));
        assertFalse(VatReportingPeriod.within(range("2025-12-01", "2026-01-31"), year));
        assertFalse(VatReportingPeriod.within(range("2026-03-01", "2026-02-28"), year));
        assertFalse(VatReportingPeriod.within(new Range(null, null), year));
    }

    private void expect(int months, String today, String from, String to) {
        assertEquals(range(from, to), VatReportingPeriod.suggest(months, LocalDate.parse(today), List.of())
                .orElseThrow());
    }

    private Range range(String from, String to) {
        return new Range(LocalDate.parse(from), LocalDate.parse(to));
    }
}
