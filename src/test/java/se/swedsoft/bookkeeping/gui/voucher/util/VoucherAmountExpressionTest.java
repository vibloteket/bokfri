package se.swedsoft.bookkeeping.gui.voucher.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class VoucherAmountExpressionTest {
    @Test
    void evaluatesWithOrdinaryPrecedenceAndRoundsOnlyTheResult() {
        String[] cases = {
            "5*3;15.00", "(100+50)/2;75.00", "5+3*2;11.00", "(5+3)*2;16.00", "5-3-1;1.00",
            "24/3/2;4.00", "1250/1,25;1000.00", "-(5-(2+1))*-3;6.00", "(1/3)*3*0,005;0.01",
            "-1/8;-0.13", "1 234,50+0.5;1235.00", "1\u00a0234+1\u202f234;2468.00", "-125,50;-125.50",
            "0.001;0.001", "12;12", "99999999999999999999+0,01;99999999999999999999.01"
        };
        for (String example : cases) {
            String[] parts = example.split(";");
            assertEquals(new BigDecimal(parts[1]), VoucherAmountExpression.parse(parts[0]), parts[0]);
        }
    }

    @Test
    void rejectsMalformedInputInFull() {
        String[] invalid = {
            "5*", "(5+3", "5+3)", "1,2.3", "1 2", "=5*3", "5%,", "2(3)", "2+3xyz", "5\0*3"
        };
        for (String expression : invalid) assertInvalid(VoucherAmountExpression.Error.SYNTAX, expression);
    }

    @Test
    void rejectsZeroDivisorAndOverlongOrOversizedResults() {
        assertInvalid(VoucherAmountExpression.Error.DIVISION_BY_ZERO, "5/(2-2)");
        assertInvalid(VoucherAmountExpression.Error.RANGE, "9".repeat(70) + "+1");
        assertInvalid(VoucherAmountExpression.Error.RANGE, "(".repeat(129) + "1" + ")".repeat(129));
    }

    private static void assertInvalid(VoucherAmountExpression.Error expected, String expression) {
        assertEquals(expected, assertThrows(VoucherAmountExpression.InvalidAmount.class,
                () -> VoucherAmountExpression.parse(expression)).error);
    }
}
