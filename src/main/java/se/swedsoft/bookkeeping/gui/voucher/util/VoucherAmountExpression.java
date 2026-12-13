package se.swedsoft.bookkeeping.gui.voucher.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

/** Parses only arithmetic in voucher amount fields, without evaluating code. */
final class VoucherAmountExpression {
    private static final int MAX_LENGTH = 256;
    private static final int MAX_INTEGER_DIGITS = 70;
    private static final Pattern NUMBER = Pattern.compile(
            "(?:[0-9]{1,3}(?:[ \\u00a0\\u202f][0-9]{3})+|[0-9]+)(?:[,.][0-9]*)?|[,.][0-9]+");
    private static final Pattern GROUP_SEPARATOR = Pattern.compile("[ \\u00a0\\u202f]");

    enum Error {
        SYNTAX("syntax"), DIVISION_BY_ZERO("divisionbyzero"), RANGE("range");

        final String key;

        Error(String key) {
            this.key = key;
        }
    }

    static final class InvalidAmount extends IllegalArgumentException {
        final Error error;

        InvalidAmount(Error error) {
            this.error = error;
        }
    }

    private final String input;
    private int index;
    private boolean calculation;

    private VoucherAmountExpression(String input) {
        this.input = input;
    }

    static BigDecimal parse(String input) {
        if (input.length() > MAX_LENGTH) throw new InvalidAmount(Error.RANGE);
        var parser = new VoucherAmountExpression(input.replace('\u2212', '-'));
        var value = parser.sum();
        parser.peek();
        if (parser.index != input.length()) throw new InvalidAmount(Error.SYNTAX);
        BigDecimal amount = parser.calculation
                ? value.numerator.divide(value.denominator, 2, RoundingMode.HALF_UP)
                : value.numerator;
        if (amount.precision() - amount.scale() > MAX_INTEGER_DIGITS) throw new InvalidAmount(Error.RANGE);
        return amount;
    }

    private Fraction sum() {
        var result = product();
        while (peek() == '+' || peek() == '-') {
            calculation = true;
            char operator = input.charAt(index++);
            var right = product();
            result = result.add(operator == '+' ? right : right.negate());
        }
        return result;
    }

    private Fraction product() {
        var result = operand();
        while (peek() == '*' || peek() == '/') {
            calculation = true;
            char operator = input.charAt(index++);
            var right = operand();
            if (operator == '/') {
                if (right.numerator.signum() == 0) throw new InvalidAmount(Error.DIVISION_BY_ZERO);
                right = new Fraction(right.denominator, right.numerator);
            }
            result = result.multiply(right);
        }
        return result;
    }

    private Fraction operand() {
        char sign = peek();
        if (sign == '+' || sign == '-') index++;
        Fraction value;
        if (peek() == '(') {
            calculation = true;
            index++;
            value = sum();
            if (peek() != ')') throw new InvalidAmount(Error.SYNTAX);
            index++;
        } else {
            var match = NUMBER.matcher(input).region(index, input.length());
            if (!match.lookingAt()) throw new InvalidAmount(Error.SYNTAX);
            index = match.end();
            var number = GROUP_SEPARATOR.matcher(match.group()).replaceAll("").replace(',', '.');
            value = new Fraction(new BigDecimal(number), BigDecimal.ONE);
        }
        return sign == '-' ? value.negate() : value;
    }

    private char peek() {
        while (index < input.length() && (Character.isWhitespace(input.charAt(index))
                || Character.isSpaceChar(input.charAt(index)))) index++;
        return index == input.length() ? '\0' : input.charAt(index);
    }

    // Keep divisions exact until the final rounding, including cases like (1/3)*3*0,005.
    private record Fraction(BigDecimal numerator, BigDecimal denominator) {
        Fraction add(Fraction other) {
            return new Fraction(numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator));
        }

        Fraction multiply(Fraction other) {
            return new Fraction(numerator.multiply(other.numerator), denominator.multiply(other.denominator));
        }

        Fraction negate() {
            return new Fraction(numerator.negate(), denominator);
        }
    }
}
