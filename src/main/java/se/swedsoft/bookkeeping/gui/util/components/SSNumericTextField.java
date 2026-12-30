package se.swedsoft.bookkeeping.gui.util.components;

import java.awt.Color;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.ParseException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.InputVerifier;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.text.DefaultFormatterFactory;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Shared strict Swing number field. Invalid text remains visible until corrected or cancelled. */
public class SSNumericTextField extends JFormattedTextField {
    protected final DecimalFormat iFormat;
    private final Border normalBorder;
    private final boolean integer;

    public SSNumericTextField(int minDigits, int maxDigits, boolean integer, boolean standalone) {
        this.integer = integer;
        normalBorder = getBorder();
        iFormat = GuiNumbers.format(minDigits, maxDigits);
        setHorizontalAlignment(JTextField.TRAILING);
        setFocusLostBehavior(PERSIST);
        setFormatterFactory(new DefaultFormatterFactory(new AbstractFormatter() {
            @Override
            public Object stringToValue(String text) throws ParseException {
                try {
                    if (text.isBlank()) return null;
                    if (integer) return GuiNumbers.parseInteger(text);
                    return GuiNumbers.parse(text, iFormat.getMaximumFractionDigits());
                } catch (NumberFormatException ex) {
                    throw new ParseException(ex.getMessage(), 0);
                }
            }

            @Override
            public String valueToString(Object value) {
                if (value == null) return "";
                // Don't round previously stored values when opening an editor.
                if (value instanceof BigDecimal decimal && decimal.stripTrailingZeros().scale()
                        > iFormat.getMaximumFractionDigits()) return GuiNumbers.display(decimal);
                return iFormat.format(value);
            }
        }));
        if (standalone) {
            setInputVerifier(new InputVerifier() {
                @Override public boolean verify(JComponent input) { return !isEditable() || commitNumber(); }
            });
            addFocusListener(new FocusAdapter() {
                @Override public void focusLost(FocusEvent event) {
                    if (!event.isTemporary() && isEditable()) commitNumber();
                }
            });
            getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "commitNumber");
            getActionMap().put("commitNumber", new AbstractAction() {
                @Override public void actionPerformed(java.awt.event.ActionEvent event) { if (isEditable()) commitNumber(); }
            });
        }
    }

    /** Commits and normalizes text, or leaves the previous committed value untouched. */
    public final boolean commitNumber() {
        try {
            if (!getText().equals(getFormatter().valueToString(getValue()))) commitEdit();
            var normalized = getFormatter().valueToString(getValue());
            if (!getText().equals(normalized)) setText(normalized);
            showError(false);
            return true;
        } catch (ParseException ex) {
            showError(true);
            return false;
        }
    }

    @Override public void setValue(Object value) {
        super.setValue(value);
        if (normalBorder != null) showError(false);
    }

    private void showError(boolean invalid) {
        var error = invalid ? SSBundle.getBundle().getString(integer ? "guinumber.integer" : "guinumber.decimal") : null;
        var color = UIManager.getColor("Component.error.focusedBorderColor");
        setBorder(invalid ? BorderFactory.createLineBorder(color == null ? Color.RED : color, 2) : normalBorder);
        setToolTipText(error);
        getAccessibleContext().setAccessibleDescription(error);
    }
}
