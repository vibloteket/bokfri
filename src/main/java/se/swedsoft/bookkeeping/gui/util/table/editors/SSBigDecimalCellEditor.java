package se.swedsoft.bookkeeping.gui.util.table.editors;

/** Exact decimal editor with field-specific display and input precision. */
public class SSBigDecimalCellEditor extends SSNumericCellEditor {
    public SSBigDecimalCellEditor(int fractionDigits) {
        this(fractionDigits, fractionDigits);
    }

    public SSBigDecimalCellEditor(int minFractionDigits, int maxFractionDigits) {
        super(minFractionDigits, maxFractionDigits, false);
    }
}
