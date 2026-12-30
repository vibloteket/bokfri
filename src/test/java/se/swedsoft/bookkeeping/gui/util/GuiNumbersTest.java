package se.swedsoft.bookkeeping.gui.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSCurrencyTextField;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellEditor;
import se.swedsoft.bookkeeping.gui.voucher.util.VoucherAmountCellEditor;
import org.junit.jupiter.api.Test;

class GuiNumbersTest {
    @Test
    void acceptsBothSeparatorsAndDisplaysSwedish() throws Exception {
        for (String tag : new String[] {"sv-SE", "en-US"}) checkAcceptsBothSeparatorsAndDisplaysSwedish(tag);
    }

    private void checkAcceptsBothSeparatorsAndDisplaysSwedish(String tag) throws Exception {
        Locale previous = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag(tag));
            for (String input : new String[] {"1234,56", "1 234.56", "1\u00a0234,56", "1\u202f234.56"}) {
                assertEquals(new BigDecimal("1234.56"), GuiNumbers.parse(input, 2));
            }
            assertEquals(new BigDecimal("-1234.56"), GuiNumbers.parse("−1 234,56", 2));
            assertEquals(BigDecimal.ZERO, GuiNumbers.parse("0", 2));
            assertEquals(1234, GuiNumbers.parseInteger("1 234"));
            assertEquals("1\u00a0234,56", GuiNumbers.format(2, 2).format(GuiNumbers.parse("1234.56")));
            SwingUtilities.invokeAndWait(() -> {
                var field = new SSCurrencyTextField();
                field.setText("123.45");
                enter(field);
                assertEquals(new BigDecimal("123.45"), field.getValue());
                assertEquals("123,45", field.getText());
                field.setText("123,45kr");
                enter(field);
                assertEquals(new BigDecimal("123.45"), field.getValue());
                assertEquals("123,45kr", field.getText());
                assertNotNull(field.getToolTipText());
                var rate = new SSBigDecimalTextField();
                rate.setFractionDigits(5);
                rate.setText("1.23456");
                enter(rate);
                assertEquals(new BigDecimal("1.23456"), rate.getValue());
                assertEquals("1,23456", rate.getText());
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous);
        }
    }

    @Test
    void rejectsMalformedInputAndExcessPrecisionInFull() {
        for (String input : new String[] {"1,234.56", "1.234,56", "12 34,56", "123,45kr", "1e3",
                "1.2.3", "1  234", "1\t234", "NaN", "1,", "1.234", "1,234"}) {
            assertThrows(NumberFormatException.class, () -> GuiNumbers.parse(input, 2), input);
        }
        assertThrows(NumberFormatException.class, () -> GuiNumbers.parseInteger("1,0"));
        assertThrows(NumberFormatException.class, () -> GuiNumbers.parseInteger("2 147 483 648"));
    }

    @Test
    void enterCannotReplaceTableValueWithInvalidText() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var table = new JTable(new Object[][] {{new BigDecimal("1.00")}}, new String[] {"Belopp"});
            for (var editor : new javax.swing.table.TableCellEditor[] {new SSBigDecimalCellEditor(2),
                    new VoucherAmountCellEditor(message -> {})}) {
                table.getColumnModel().getColumn(0).setCellEditor(editor);
                assertTrue(table.editCellAt(0, 0));
                var field = (JTextField) table.getEditorComponent();
                var old = table.getValueAt(0, 0);
                field.setText("1.234");
                enter(field);
                assertTrue(table.isEditing());
                assertEquals(old, table.getValueAt(0, 0));
                assertNotNull(field.getToolTipText());
                field.setText("123,45");
                enter(field);
                assertFalse(table.isEditing());
                assertEquals(new BigDecimal("123.45"), table.getValueAt(0, 0));
            }
        });
    }

    @Test
    void realFocusChangeUsesTheSameCommitPath() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var frame = new AtomicReference<JFrame>();
        var field = new AtomicReference<JTextField>();
        var button = new JButton("Next");
        var table = new JTable(new Object[][] {{new BigDecimal("1.00")}}, new String[] {"Belopp"});
        try {
            SwingUtilities.invokeAndWait(() -> {
                table.getColumnModel().getColumn(0).setCellEditor(new SSBigDecimalCellEditor(2));
                frame.set(new JFrame());
                frame.get().add(new JScrollPane(table));
                frame.get().add(button, BorderLayout.SOUTH);
                frame.get().pack();
                frame.get().setVisible(true);
                assertTrue(table.editCellAt(0, 0));
                field.set((JTextField) table.getEditorComponent());
                field.get().requestFocusInWindow();
            });
            await(() -> KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() == field.get());
            SwingUtilities.invokeAndWait(() -> {
                field.get().setText("123,45kr");
                button.requestFocusInWindow();
            });
            await(() -> table.isEditing() && field.get().getToolTipText() != null && field.get().isFocusOwner());
            SwingUtilities.invokeAndWait(() -> {
                assertEquals(new BigDecimal("1.00"), table.getValueAt(0, 0));
                field.get().setText("123.45");
                button.requestFocusInWindow();
            });
            await(() -> !table.isEditing());
            SwingUtilities.invokeAndWait(() -> assertEquals(new BigDecimal("123.45"), table.getValueAt(0, 0)));
        } finally {
            SwingUtilities.invokeAndWait(() -> { if (frame.get() != null) frame.get().dispose(); });
        }
    }

    private static void enter(JTextField field) {
        var key = field.getInputMap().get(KeyStroke.getKeyStroke("ENTER"));
        field.getActionMap().get(key).actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, "enter"));
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long stop = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < stop) {
            var result = new java.util.concurrent.atomic.AtomicBoolean();
            SwingUtilities.invokeAndWait(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(25);
        }
        fail("Focus/commit did not reach expected state");
    }
}
