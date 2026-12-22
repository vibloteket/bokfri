package se.swedsoft.bookkeeping.importexport.sie;

import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.importexport.util.SSExportException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Calculates non-persistent balancing adjustments for two-decimal SIE output. */
public final class SIERounding {
    private SIERounding() {}

    /** Returns the signed SIE adjustment, or zero when the rounded voucher is balanced. */
    public static BigDecimal voucherAdjustment(SSVoucher voucher) {
        BigDecimal original = BigDecimal.ZERO;
        BigDecimal rounded = BigDecimal.ZERO;
        for (SSVoucherRow row : voucher.getRows()) {
            if (!row.isValid() || row.isCrossed()) {
                continue;
            }
            BigDecimal amount = SSVoucherMath.getDebetMinusCredit(row);
            original = original.add(amount);
            rounded = rounded.add(money(amount));
        }
        if (original.signum() != 0) {
            throw new SSExportException("Verifikation " + voucher.getNumber()
                    + " har en differens på " + original.toPlainString()
                    + " kr före avrundning. Kontrollera verifikationen före SIE-export.");
        }
        return rounded.negate();
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
