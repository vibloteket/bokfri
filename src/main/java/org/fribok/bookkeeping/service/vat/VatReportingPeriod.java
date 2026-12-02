package org.fribok.bookkeeping.service.vat;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Date suggestions only; never selects an accounting year or changes VAT calculations. */
public final class VatReportingPeriod {
    private VatReportingPeriod() {}

    /** Inclusive accounting/reporting dates. Invalid legacy dates are handled by the resolver. */
    public record Range(LocalDate from, LocalDate to) {}

    /**
     * Suggests the last completed calendar month/quarter or known accounting year.
     * Annual VAT follows actual stored year boundaries, including short/extended years.
     * Missing or ambiguous year history and unsupported settings have no safe suggestion.
     */
    public static Optional<Range> suggest(Integer months, LocalDate today, List<Range> years) {
        Objects.requireNonNull(today, "today");
        if (Integer.valueOf(1).equals(months)) {
            LocalDate end = today.withDayOfMonth(1).minusDays(1);
            return Optional.of(new Range(end.withDayOfMonth(1), end));
        }
        if (Integer.valueOf(3).equals(months)) {
            LocalDate start = today.withMonth(((today.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1);
            return Optional.of(new Range(start.minusMonths(3), start.minusDays(1)));
        }
        if (!Integer.valueOf(12).equals(months) || years == null || years.isEmpty()
                || years.stream().anyMatch(y -> !valid(y))) {
            return Optional.empty();
        }
        List<Range> ordered = years.stream().sorted(Comparator.comparing(Range::from)).toList();
        for (int i = 1; i < ordered.size(); i++) {
            if (!ordered.get(i).from().isAfter(ordered.get(i - 1).to())) {
                return Optional.empty();
            }
        }
        return ordered.stream().filter(y -> y.to().isBefore(today)).max(Comparator.comparing(Range::to));
    }

    /** Whether dates are ordered and entirely inside the explicitly selected accounting year. */
    public static boolean within(Range dates, Range selectedYear) {
        return valid(dates) && valid(selectedYear)
                && !dates.from().isBefore(selectedYear.from()) && !dates.to().isAfter(selectedYear.to());
    }

    private static boolean valid(Range dates) {
        return dates != null && dates.from() != null && dates.to() != null && !dates.from().isAfter(dates.to());
    }
}
