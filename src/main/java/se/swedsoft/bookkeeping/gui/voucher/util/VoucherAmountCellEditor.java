package se.swedsoft.bookkeeping.gui.voucher.util;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.EventObject;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javax.swing.AbstractAction;
import javax.swing.AbstractCellEditor;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.TableCellEditor;

import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSCellEditorFocus;

/** Amount editor scoped to the debit and credit cells in manual voucher entry. */
public final class VoucherAmountCellEditor extends AbstractCellEditor implements TableCellEditor {
    private final JTextField field = new JTextField();
    private final Border normalBorder = field.getBorder();
    private final DecimalFormat format = (DecimalFormat) NumberFormat.getNumberInstance();
    private final boolean localized;
    private final Consumer<String> messageReceiver;
    private final Pattern localizedNumber;
    private JTable table;
    private BigDecimal value;

    /**
     * @param localized whether ordinary amounts use the legacy table's locale formatting
     * @param messageReceiver displays help or the current validation error next to the table
     */
    public VoucherAmountCellEditor(boolean localized, Consumer<String> messageReceiver) {
        this.localized = localized;
        this.messageReceiver = messageReceiver;
        format.setParseBigDecimal(true);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        var symbols = format.getDecimalFormatSymbols();
        String group = Pattern.quote(String.valueOf(symbols.getGroupingSeparator()));
        String decimal = Pattern.quote(String.valueOf(symbols.getDecimalSeparator()));
        var digits = "\\p{Nd}";
        String grouped = digits + "{1," + format.getGroupingSize() + "}(?:" + group
                + digits + "{" + format.getGroupingSize() + "})+";
        localizedNumber = Pattern.compile("(?:" + grouped + "|" + digits + "+)(?:" + decimal + digits + "*)?");
        field.setHorizontalAlignment(JTextField.TRAILING);
        // JTextField consumes Enter; delegate to the table (including the legacy custom traversal).
        KeyStroke enter = KeyStroke.getKeyStroke("ENTER");
        field.getInputMap().put(enter, "commitVoucherAmount");
        field.getActionMap().put("commitVoucherAmount", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                Object key = table.getInputMap(JComponent.WHEN_FOCUSED).get(enter);
                if (key == null) key = table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(enter);
                var action = key == null ? null : table.getActionMap().get(key);
                if (action == null) stopCellEditing();
                else action.actionPerformed(new ActionEvent(table, ActionEvent.ACTION_PERFORMED, key.toString()));
            }
        });
        // Tab remains a JTable navigation action rather than moving focus out of the editor.
        field.setFocusTraversalKeysEnabled(false);
        showMessage(null);
    }

    @Override
    public boolean isCellEditable(EventObject event) {
        return !(event instanceof MouseEvent mouse) || mouse.getClickCount() >= 2;
    }

    @Override
    public Component getTableCellEditorComponent(JTable table, Object oldValue, boolean selected, int row, int column) {
        this.table = table;
        value = null;
        if (localized && oldValue instanceof BigDecimal amount) {
            field.setText(format.format(amount));
        } else {
            field.setText(oldValue == null ? "" : oldValue.toString());
        }
        field.selectAll();
        showMessage(null);
        SSCellEditorFocus.prepare(field);
        return field;
    }

    @Override
    public boolean stopCellEditing() {
        String input = field.getText().strip();
        try {
            value = input.isBlank() ? null : parse(input);
        } catch (VoucherAmountExpression.InvalidAmount ex) {
            showMessage(text(ex.error.key));
            SwingUtilities.invokeLater(field::requestFocusInWindow);
            return false;
        }
        showMessage(null);
        return super.stopCellEditing();
    }

    @Override
    public void cancelCellEditing() {
        showMessage(null);
        super.cancelCellEditing();
    }

    private BigDecimal parse(String input) {
        if (!localized) {
            try {
                return new BigDecimal(input); // Preserve the normalized view's ordinary number syntax.
            } catch (NumberFormatException ignored) {
                return VoucherAmountExpression.parse(input);
            }
        }
        // Preserve locale-formatted ordinary legacy amounts (e.g. 1,000 in English),
        // without letting NumberFormat silently accept only part of an expression.
        String unsigned = input.startsWith("-") || input.startsWith("\u2212") ? input.substring(1) : input;
        if (localizedNumber.matcher(unsigned).matches()) {
            var position = new ParsePosition(0);
            if (format.parse(input, position) instanceof BigDecimal amount && position.getIndex() == input.length()) {
                return amount;
            }
        }
        return VoucherAmountExpression.parse(input);
    }

    @Override
    public Object getCellEditorValue() {
        return value;
    }

    private void showMessage(String error) {
        String message = error == null ? text("hint") : error;
        field.setToolTipText(message);
        field.getAccessibleContext().setAccessibleDescription(message);
        Color errorColor = UIManager.getColor("Component.error.focusedBorderColor");
        field.setBorder(error == null ? normalBorder
                : BorderFactory.createLineBorder(errorColor == null ? Color.RED : errorColor, 2));
        messageReceiver.accept(message);
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("voucheramount." + key);
    }
}
