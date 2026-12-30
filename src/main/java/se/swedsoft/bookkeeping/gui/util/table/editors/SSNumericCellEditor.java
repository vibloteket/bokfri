package se.swedsoft.bookkeeping.gui.util.table.editors;

import java.awt.Component;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseEvent;
import java.util.EventObject;
import javax.swing.AbstractAction;
import javax.swing.AbstractCellEditor;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.table.TableCellEditor;
import se.swedsoft.bookkeeping.gui.util.components.SSNumericTextField;

/** One commit path for Enter, table navigation and clicking out of a numeric cell. */
class SSNumericCellEditor extends AbstractCellEditor implements TableCellEditor {
    private final SSNumericTextField field;

    SSNumericCellEditor(int minDigits, int maxDigits, boolean integer) {
        field = new SSNumericTextField(minDigits, maxDigits, integer, false);
        field.setFocusTraversalKeysEnabled(false);
        field.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "commitNumberCell");
        field.getActionMap().put("commitNumberCell", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { stopCellEditing(); }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent event) {
                if (!event.isTemporary() && event.getOppositeComponent() != null
                        && SwingUtilities.getAncestorOfClass(JTable.class, field) instanceof JTable table
                        && table.getCellEditor() == SSNumericCellEditor.this) {
                    if (!stopCellEditing()) SwingUtilities.invokeLater(field::requestFocusInWindow);
                }
            }
        });
    }

    @Override public boolean stopCellEditing() {
        return field.commitNumber() && super.stopCellEditing();
    }

    @Override public Object getCellEditorValue() {
        return field.getValue();
    }

    @Override public Component getTableCellEditorComponent(JTable table, Object value, boolean selected,
            int row, int column) {
        field.setValue(value instanceof Number ? value : null);
        field.selectAll();
        SSCellEditorFocus.prepare(field);
        return field;
    }

    @Override public boolean isCellEditable(EventObject event) {
        return !(event instanceof MouseEvent mouse) || mouse.getClickCount() >= 2;
    }
}
