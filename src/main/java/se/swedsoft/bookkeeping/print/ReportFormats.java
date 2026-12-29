package se.swedsoft.bookkeeping.print;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/** Presentation formats for Bokfri reports, independent of the process locale. */
public final class ReportFormats {
    public static final Locale SWEDISH = Locale.forLanguageTag("sv-SE");

    private ReportFormats() {}

    /** Formats a report date, retaining the chosen language for foreign documents. */
    public static String date(LocalDate date, Locale locale) {
        if (date == null) return null;
        return SWEDISH.getLanguage().equals(locale.getLanguage())
                ? DateTimeFormatter.ISO_LOCAL_DATE.format(date)
                : DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).format(date);
    }

    /** Returns the Swedish month name and year for a monthly report. */
    public static String month(LocalDate date) {
        return date.getMonth().getDisplayName(java.time.format.TextStyle.FULL, SWEDISH) + ", " + date.getYear();
    }

    /** Formats a decimal without losing any significant fractional digits. */
    public static String decimal(BigDecimal value, Locale locale) {
        if (value == null) return null;
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(Math.max(0, value.stripTrailingZeros().scale()));
        return format.format(value);
    }
}
