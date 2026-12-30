package se.swedsoft.bookkeeping.gui.util;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/** Swedish display and exact text input for GUI quantities and amounts, not file formats. */
public final class GuiNumbers {
    // Also used for the unsigned literals in voucher arithmetic. A point is never grouping.
    public static final Pattern UNSIGNED_DECIMAL = Pattern.compile(
            "(?:[0-9]{1,3}(?:[ \\u00a0\\u202f][0-9]{3})+|[0-9]+)(?:[,.][0-9]+)?|[,.][0-9]+");
    private static final Pattern GROUP = Pattern.compile("[ \\u00a0\\u202f]");
    private static final Locale SWEDISH = Locale.forLanguageTag("sv-SE");

    private GuiNumbers() {}

    public static DecimalFormat format() {
        return (DecimalFormat) NumberFormat.getNumberInstance(SWEDISH);
    }

    public static DecimalFormat format(int minFractionDigits, int maxFractionDigits) {
        var format = format();
        format.setMinimumFractionDigits(minFractionDigits);
        format.setMaximumFractionDigits(maxFractionDigits);
        return format;
    }

    /** Shows all significant decimals without rounding. */
    public static String display(BigDecimal value) {
        if (value == null) return "";
        return format(0, Math.max(0, value.stripTrailingZeros().scale())).format(value);
    }

    public static BigDecimal parse(String text) {
        return parse(text, Integer.MAX_VALUE);
    }

    public static BigDecimal parse(String text, int maxFractionDigits) {
        String input = text.strip().replace('\u2212', '-');
        String unsigned = input.startsWith("-") || input.startsWith("+") ? input.substring(1) : input;
        if (!UNSIGNED_DECIMAL.matcher(unsigned).matches()) throw new NumberFormatException("Ogiltigt tal");
        var number = new BigDecimal(GROUP.matcher(input).replaceAll("").replace(',', '.'));
        if (number.scale() > maxFractionDigits) throw new NumberFormatException("För många decimaler");
        return number;
    }

    public static int parseInteger(String text) {
        try {
            return parse(text, 0).intValueExact();
        } catch (ArithmeticException ex) {
            throw new NumberFormatException("Heltalet är för stort");
        }
    }
}
