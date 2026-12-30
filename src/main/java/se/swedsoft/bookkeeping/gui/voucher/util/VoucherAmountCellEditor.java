package se.swedsoft.bookkeeping.gui.voucher.util;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.EventObject;
import java.util.function.Consumer;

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

import se.swedsoft.bookkeeping.gui.util.GuiNumbers;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSCellEditorFocus;

/** Amount editor scoped to the debit and credit cells in manual voucher entry. */
public final class VoucherAmountCellEditor extends AbstractCellEditor implements TableCellEditor {
    private final JTextField field = new JTextField();
    private final Border normalBorder = field.getBorder();
    private final Consumer<String> messageReceiver;
    private JTable table;
    private BigDecimal value;

    /** @param messageReceiver displays help or the current validation error next to the table */
    public VoucherAmountCellEditor(Consumer<String> messageReceiver) {
        this.messageReceiver = messageReceiver;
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
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent event) {
                if (!event.isTemporary() && event.getOppositeComponent() != null && table.getCellEditor()
                        == VoucherAmountCellEditor.this) stopCellEditing();
            }
        });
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
        field.setText(oldValue instanceof BigDecimal amount
                ? (amount.stripTrailingZeros().scale() <= 2 ? GuiNumbers.format(2, 2).format(amount)
                        : GuiNumbers.display(amount))
                : oldValue == null ? "" : oldValue.toString());
        field.selectAll();
        showMessage(null);
        SSCellEditorFocus.prepare(field);
        return field;
    }

    @Override
    public boolean stopCellEditing() {
        String input = field.getText().strip();
        try {
            BigDecimal parsed = input.isBlank() ? null : VoucherAmountExpression.parse(input);
            if (parsed != null && parsed.scale() > 2) {
                showMessage(text("precision"));
                SwingUtilities.invokeLater(field::requestFocusInWindow);
                return false;
            }
            value = parsed;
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
