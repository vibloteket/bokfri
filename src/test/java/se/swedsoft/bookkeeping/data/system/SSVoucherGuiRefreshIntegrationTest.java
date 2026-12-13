package se.swedsoft.bookkeeping.data.system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport;
import se.swedsoft.bookkeeping.gui.voucher.SSVoucherDialog;
import se.swedsoft.bookkeeping.gui.voucher.SSVoucherFrame;
import se.swedsoft.bookkeeping.gui.voucher.panel.SSVoucherPanel;

import javax.swing.AbstractButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.Robot;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Regression for #266: the real save action must update the already-open list without a cache reset. */
@Tag("integration")
class SSVoucherGuiRefreshIntegrationTest {
    @TempDir
    Path directory;
    private Connection connection;
    private SSDB database;

    @BeforeEach
    void openDatabase() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Swing regression requires a display/Xvfb");
        resetSingleton(SSDB.class);
        connection = connect();
        database = SSDB.getInstance();
        database.startupLocal(connection);
    }

    @AfterEach
    void closeDatabase() throws Exception {
        if (connection == null) {
            return;
        }
        closeWindows();
        try (var statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        }
        connection.close();
        resetSingleton(SSDB.class);
    }

    @Test
    void savesAppearImmediatelyInDemoAndNewCompanyAndSurviveReopen() throws Exception {
        SSNewCompany demo = database.getCompanies().get(0);
        SwingUtilities.invokeAndWait(() -> database.setCurrentCompany(demo));
        SSNewAccountingYear demoYear = database.getYears().get(1);
        selectYear(demoYear);
        int demoBefore = sqlCount(demoYear.getId());
        saveThroughDialog(demoYear, "GUI demo regression");
        assertCounts(demoYear, demoBefore + 1);

        SSNewCompany exercise = new SSNewCompany();
        exercise.setName("GUI regression exercise");
        exercise.setCorporateID("802000-0001");
        database.addCompany(exercise);
        SwingUtilities.invokeAndWait(() -> database.setCurrentCompany(exercise));
        SSNewAccountingYear year = new SSNewAccountingYear();
        year.setLocalFrom(LocalDate.of(2027, 1, 1));
        year.setLocalTo(LocalDate.of(2027, 12, 31));
        year.setAccountPlan(demoYear.getAccountPlan());
        database.addAccountingYear(year);
        selectYear(year);
        assertCounts(year, 0);
        saveThroughDialog(year, "GUI exercise first");
        assertCounts(year, 1);
        saveThroughDialog(year, "GUI exercise second");
        assertCounts(year, 2);
        assertThat(database.getVouchers()).extracting(SSVoucher::getNumber).containsExactlyInAnyOrder(1, 2);
        assertThat(database.getLastVoucherNumber() + 1).isEqualTo(3);

        // Simulate a fresh runtime: close windows/connection, discard singleton caches and reopen the file database.
        closeWindows();
        try (var statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        }
        connection.close();
        resetSingleton(SSDB.class);
        connection = connect();
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT COUNT(*) FROM tbl_company")) {
            rows.next();
            assertThat(rows.getInt(1)).as("companies persisted before startup").isEqualTo(2);
        }
        database = SSDB.getInstance();
        database.startupLocal(connection);
        assertThat(database.getCompanies()).extracting(SSNewCompany::getId)
                .as("reopened company IDs; exercise=" + exercise.getId()).contains(exercise.getId());
        SSNewCompany reopened = database.getCompanies().stream()
                .filter(company -> company.getId().equals(exercise.getId())).findFirst().orElseThrow();
        SwingUtilities.invokeAndWait(() -> database.setCurrentCompany(reopened));
        SSNewAccountingYear reopenedYear = database.getYears().stream()
                .filter(candidate -> candidate.getId().equals(year.getId())).findFirst().orElseThrow();
        selectYear(reopenedYear);
        assertCounts(reopenedYear, 2);
        saveThroughDialog(reopenedYear, "GUI exercise after reopen");
        assertCounts(reopenedYear, 3);
        assertThat(database.getVouchers()).extracting(SSVoucher::getNumber).containsExactlyInAnyOrder(1, 2, 3);

        AtomicBoolean offEventThread = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> SSVoucherFrame.getInstance().getModel().addTableModelListener(event -> {
            if (!SwingUtilities.isEventDispatchThread()) {
                offEventThread.set(true);
            }
        }));
        SSVoucher edited = database.getVouchers().stream()
                .filter(voucher -> voucher.getNumber() == 3).findFirst().orElseThrow();
        edited.setDescription("Edited from a non-EDT writer");
        database.updateVoucher(edited);
        assertCounts(reopenedYear, 3);
        SwingUtilities.invokeAndWait(() -> {
            var model = SSVoucherFrame.getInstance().getModel();
            boolean found = false;
            for (int row = 0; row < model.getRowCount(); row++) {
                for (int column = 0; column < model.getColumnCount(); column++) {
                    found |= "Edited from a non-EDT writer".equals(model.getValueAt(row, column));
                }
            }
            assertThat(found).as("edited voucher is visible without reload").isTrue();
        });
        database.deleteVoucher(edited);
        assertCounts(reopenedYear, 2);
        assertThat(database.getVouchers()).extracting(SSVoucher::getNumber).containsExactlyInAnyOrder(1, 2);
        assertThat(offEventThread).as("voucher table events must be delivered on the EDT").isFalse();
    }

    private void selectYear(SSNewAccountingYear year) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            database.setCurrentYear(year);
            SSMainFrame main = SSMainFrame.getInstance();
            main.setVisible(true);
            SSVoucherFrame.showFrame(main, 900, 650);
            SSVoucherFrame.getInstance().updateFrame();
        });
    }

    private void saveThroughDialog(SSNewAccountingYear year, String description) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            Timer watchdog = new Timer(10_000, event -> {
                failure.compareAndSet(null, new AssertionError("Voucher dialog save did not complete"));
                disposeDialogs();
            });
            watchdog.setRepeats(false);
            Timer fill = new Timer(150, event -> {
                try {
                    SSVoucherPanel panel = activePanel();
                    SSVoucher voucher = new SSVoucher();
                    voucher.setLocalDate(year.getLocalFrom().plusDays(5));
                    voucher.setDescription(description);
                    for (int account : new int[]{1930, 3987}) {
                        SSVoucherRow row = new SSVoucherRow();
                        row.setAccount(new SSAccount(account));
                        if (account == 1930) {
                            row.setDebet(new BigDecimal("123.00"));
                        } else {
                            row.setCredit(new BigDecimal("123.00"));
                        }
                        voucher.getRows().add(row);
                    }
                    panel.setVoucher(voucher, false, false);
                    ((JCheckBox) field(panel, "iReopenDialog")).setSelected(false);
                    ((AbstractButton) field(panel, "iOkButton")).doClick();
                } catch (Throwable throwable) {
                    failure.set(throwable);
                    disposeDialogs();
                }
            });
            fill.setRepeats(false);
            watchdog.start();
            fill.start();
            try {
                SSVoucherDialog.newDialog(SSMainFrame.getInstance(), SSVoucherFrame.getInstance().getModel());
            } finally {
                watchdog.stop();
                fill.stop();
            }
        });
        if (failure.get() != null) {
            throw new AssertionError("Actual voucher dialog save failed", failure.get());
        }
    }

    @Test
    void amountKeysKeepInvalidEditsAndSaveOnlyCalculatedAmounts() throws Exception {
        var demo = database.getCompanies().getFirst();
        SwingUtilities.invokeAndWait(() -> database.setCurrentCompany(demo));
        var year = database.getYears().get(1);
        selectYear(year);
        int before = sqlCount(year.getId());
        var robot = new Robot();
        var panelRef = new AtomicReference<SSVoucherPanel>();
        SwingUtilities.invokeLater(() -> {
            var open = new Timer(150, event -> {
                try {
                    panelRef.set(activePanel());
                } catch (Exception ex) {
                    throw new AssertionError(ex);
                }
            });
            open.setRepeats(false);
            open.start();
            SSVoucherDialog.newDialog(SSMainFrame.getInstance(), SSVoucherFrame.getInstance().getModel());
        });
        NativeGuiTestSupport.await(() -> panelRef.get() != null, "The new-voucher dialog opened");
        var panel = panelRef.get();
        var table = (JTable) field(panel, "iTable");
        var ok = (AbstractButton) field(panel, "iOkButton");
        SwingUtilities.invokeAndWait(() -> {
            var voucher = new SSVoucher();
            voucher.setLocalDate(year.getLocalFrom().plusDays(5));
            voucher.setDescription("Calculated amounts #174");
            voucher.getRows().add(new SSVoucherRow(new SSAccount(1930), new BigDecimal("123.00"), null));
            voucher.getRows().add(new SSVoucherRow(new SSAccount(3987), null, new BigDecimal("123.00")));
            panel.setVoucher(voucher, false, false);
            try {
                ((JCheckBox) field(panel, "iReopenDialog")).setSelected(false);
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
            table.changeSelection(0, 2, false, false);
            beginAmountEdit(table, 0, 2, "5*");
            ok.doClick();
            assertThat(table.isEditing()).isTrue();
            assertThat(((JTextField) table.getEditorComponent()).getText()).isEqualTo("5*");
        });
        assertThat(sqlCount(year.getId())).isEqualTo(before);
        press(robot, table, KeyEvent.VK_ESCAPE);
        SwingUtilities.invokeAndWait(() -> {
            assertThat(table.isShowing()).isTrue();
            assertThat(table.isEditing()).isFalse();
            assertThat(table.getValueAt(0, 2)).isEqualTo(new BigDecimal("123.00"));
            beginAmountEdit(table, 0, 2, "(100+50)/2");
        });
        press(robot, table, KeyEvent.VK_ENTER);
        SwingUtilities.invokeAndWait(() -> {
            assertThat(table.isEditing()).isFalse();
            assertThat(table.getSelectedColumn()).isEqualTo(3);
            assertThat(table.getValueAt(0, 2)).isEqualTo(new BigDecimal("75.00"));
            table.changeSelection(1, 3, false, false);
            beginAmountEdit(table, 1, 3, "150/0");
        });
        press(robot, table, KeyEvent.VK_TAB);
        SwingUtilities.invokeAndWait(() -> {
            assertThat(table.isEditing()).isTrue();
            assertThat(table.getSelectedColumn()).isEqualTo(3);
            ((JTextField) table.getEditorComponent()).setText("150*0,5");
        });
        press(robot, table, KeyEvent.VK_TAB);
        SwingUtilities.invokeAndWait(() -> {
            assertThat(table.isEditing()).isFalse();
            assertThat(table.getSelectedColumn()).isEqualTo(4);
            assertThat(table.getValueAt(1, 3)).isEqualTo(new BigDecimal("75.00"));
            ok.doClick();
        });
        assertThat(sqlCount(year.getId())).isEqualTo(before + 1);
        var posted = database.getVouchers().stream()
                .filter(v -> v.getDescription().equals("Calculated amounts #174")).findFirst().orElseThrow();
        assertThat(posted.getRows().get(0).getDebet()).isEqualByComparingTo("75.00");
        assertThat(posted.getRows().get(1).getCredit()).isEqualByComparingTo("75.00");
    }

    private static void beginAmountEdit(JTable table, int row, int column, String input) {
        assertThat(table.editCellAt(row, column)).isTrue();
        var editor = (JTextField) table.getEditorComponent();
        editor.setText(input);
        editor.requestFocusInWindow();
    }

    private static void press(Robot robot, JTable table, int key) throws Exception {
        NativeGuiTestSupport.await(() -> table.getEditorComponent() instanceof JTextField field
                && field.isFocusOwner(), "Voucher amount editor has keyboard focus");
        robot.waitForIdle();
        robot.keyPress(key);
        robot.keyRelease(key);
        robot.waitForIdle();
    }

    private void assertCounts(SSNewAccountingYear year, int expected) throws Exception {
        assertThat(sqlCount(year.getId())).isEqualTo(expected);
        // Intentionally no setCurrentYear/resetCaches/reload here: that would hide #266.
        assertThat(database.getVouchers()).hasSize(expected);
        SwingUtilities.invokeAndWait(() ->
                assertThat(SSVoucherFrame.getInstance().getModel().getRowCount()).isEqualTo(expected));
    }

    private int sqlCount(int yearId) throws Exception {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT COUNT(*) FROM tbl_voucher WHERE yearid=" + yearId)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private Connection connect() throws Exception {
        return DriverManager.getConnection("jdbc:hsqldb:file:" + directory.resolve("JFSDB"), "sa", "");
    }

    private static SSVoucherPanel activePanel() throws Exception {
        for (Window window : Window.getWindows()) {
            if (window.isShowing() && window instanceof JDialog dialog) {
                for (Component component : components(dialog)) {
                    if (component instanceof AbstractButton button) {
                        for (var listener : button.getActionListeners()) {
                            for (Field field : listener.getClass().getDeclaredFields()) {
                                if (field.getType() == SSVoucherPanel.class) {
                                    field.setAccessible(true);
                                    return (SSVoucherPanel) field.get(listener);
                                }
                            }
                        }
                    }
                }
            }
        }
        throw new AssertionError("No actual new-voucher dialog found");
    }

    private static List<Component> components(Container container) {
        List<Component> result = new ArrayList<>();
        for (Component component : container.getComponents()) {
            result.add(component);
            if (component instanceof Container child) {
                result.addAll(components(child));
            }
        }
        return result;
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void resetSingleton(Class<?> type) throws Exception {
        Field field = type.getDeclaredField("cInstance");
        field.setAccessible(true);
        field.set(null, null);
    }

    private static void disposeDialogs() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JDialog) {
                window.dispose();
            }
        }
    }

    private static void closeWindows() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
        });
        resetSingleton(SSVoucherFrame.class);
        resetSingleton(SSMainFrame.class);
    }
}
