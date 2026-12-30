package se.swedsoft.bookkeeping.gui.util.components;

/** Strict Swedish-formatted integer input. */
public class SSIntegerTextField extends SSNumericTextField {
    public SSIntegerTextField() {
        super(0, 0, true, true);
    }

    public SSIntegerTextField(Object value) {
        this();
        setValue(value);
    }

    public void dispose() {
        removeAll();
    }

    @Override public Integer getValue() {
        return super.getValue() instanceof Number value ? value.intValue() : null;
    }
}
