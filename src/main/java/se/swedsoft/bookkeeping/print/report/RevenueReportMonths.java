package se.swedsoft.bookkeeping.print.report;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import se.swedsoft.bookkeeping.data.SSMonth;

final class RevenueReportMonths {
    private RevenueReportMonths() {}

    /** Enumerates the buckets for transactions already filtered to the inclusive report period. */
    static List<SSMonth> covering(LocalDate from, LocalDate to) {
        List<SSMonth> months = new ArrayList<>();
        if (from.isAfter(to)) {
            return months;
        }
        YearMonth last = YearMonth.from(to);
        for (YearMonth month = YearMonth.from(from); ; month = month.plusMonths(1)) {
            months.add(new SSMonth(month.atDay(1), month.atEndOfMonth()));
            if (month.equals(last)) {
                return months;
            }
        }
    }
}
