package se.swedsoft.bookkeeping.gui.util.components;

import java.math.BigDecimal;

/** Strict Swedish-formatted decimal input, with configurable precision. */
public class SSBigDecimalTextField extends SSNumericTextField {
    public SSBigDecimalTextField() {
        super(2, 2, false, true);
    }

    public SSBigDecimalTextField(Object value) {
        this();
        setValue(value);
    }

    public void setFractionDigits(int digits) {
        iFormat.setMinimumFractionDigits(digits);
        iFormat.setMaximumFractionDigits(digits);
    }

    public int getFractionDigits() {
        return iFormat.getMaximumFractionDigits();
    }

    @Override public BigDecimal getValue() {
        if (super.getValue() instanceof BigDecimal decimal) return decimal;
        return super.getValue() instanceof Number number ? new BigDecimal(number.toString()) : null;
    }
}
