package se.swedsoft.bookkeeping.print.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.click;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Robot;
import java.awt.Window;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.SSCompanyDialog;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageTax;
import se.swedsoft.bookkeeping.gui.company.panel.SSCompanySettingsDialog;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;

@Tag("integration")
class VatPeriodGuiTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    @BeforeAll
    static void setup() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SSDBTestFixture.setupOnce();
        edt(() -> {
            String laf = System.getProperty("bokfri.vatTest.laf");
            if (laf != null) UIManager.setLookAndFeel(laf);
            float scale = Float.parseFloat(System.getProperty("bokfri.vatTest.fontScale", "1"));
            if (scale != 1) {
                for (Object key : List.copyOf(UIManager.getDefaults().keySet())) {
                    Object value = UIManager.get(key);
                    if (value instanceof FontUIResource font) {
                        UIManager.put(key, new FontUIResource(font.deriveFont(font.getSize2D() * scale)));
                    }
                }
            }
            return null;
        });
    }

    @AfterEach
    void cleanup() throws Exception {
        edt(() -> {
            for (Window w : Window.getWindows()) {
                // Failure cleanup only: do not leave the modal entrypoint prompting Save-on-close.
                if (w instanceof SSCompanySettingsDialog d && d.isShowing()) buttons(d).getCancelButton().doClick();
                w.dispose();
            }
            return null;
        });
        SSDBTestFixture.drainUncaughtExceptions();
    }

    @Test
    void quarterUsesCompletedCalendarQuarterAndManualDatesStayInsideSelectedYear() throws Exception {
        edt(() -> {
            var dialog = report(3, year("2026-01-01", "2026-12-31"));
            assertEquals(LocalDate.of(2026, 7, 1), dialog.getFrom());
            assertEquals(LocalDate.of(2026, 9, 30), dialog.getTo());
            assertTrue(buttons(dialog).getOkButton().isEnabled());
            dialog.setFrom(LocalDate.of(2026, 8, 1));
            dialog.setTo(LocalDate.of(2026, 8, 31));
            assertTrue(buttons(dialog).getOkButton().isEnabled());
            dialog.setFrom(LocalDate.of(2025, 12, 1));
            assertFalse(buttons(dialog).getOkButton().isEnabled());
            dialog.setFrom(LocalDate.of(2026, 9, 1));
            assertFalse(buttons(dialog).getOkButton().isEnabled());
            return null;
        });
    }

    @Test
    void annualUsesActualExtendedAccountingYear() throws Exception {
        edt(() -> {
            var dialog = report(12, year("2025-01-01", "2026-06-30"));
            assertEquals(LocalDate.of(2025, 1, 1), dialog.getFrom());
            assertEquals(LocalDate.of(2026, 6, 30), dialog.getTo());
            assertTrue(buttons(dialog).getOkButton().isEnabled());
            return null;
        });
    }

    @Test
    void unavailableAnnualHistoryAndInvalidLegacyPeriodsNeedExplicitManualConfirmation() throws Exception {
        edt(() -> {
            for (Integer period : Arrays.asList(12, null, 0, 2, -1)) {
                var dialog = report(period, year("2026-01-01", "2026-12-31"));
                assertFalse(buttons(dialog).getOkButton().isEnabled());
                var confirmation = (JCheckBox) field(dialog, "iManualPeriod");
                assertTrue(confirmation.isVisible());
                confirmation.doClick();
                assertTrue(buttons(dialog).getOkButton().isEnabled());
                confirmation.doClick();
                assertFalse(buttons(dialog).getOkButton().isEnabled());
                dialog.dispose();
            }
            return null;
        });
    }

    @Test
    void completedPeriodOutsideActiveYearIsNotClippedOrSilentlyAccepted() throws Exception {
        edt(() -> {
            var selected = year("2026-01-01", "2026-12-31");
            var previous = year("2025-01-01", "2025-12-31");
            var company = new SSNewCompany();
            company.setVatPeriod(12);
            var dialog = new SSVATReportDialog(null, TODAY, company, selected, List.of(selected, previous));
            assertEquals(previous.getLocalFrom(), dialog.getFrom());
            assertEquals(previous.getLocalTo(), dialog.getTo());
            assertFalse(buttons(dialog).getOkButton().isEnabled());
            return null;
        });
    }

    @Test
    void realSettingsPagesRoundTripValidAndLegacyValuesWithoutSilentConversion() throws Exception {
        edt(() -> {
            for (Integer value : Arrays.asList(1, 3, 12, null, 0, 2, -1)) {
                var company = SSDB.getInstance().getCurrentCompany();
                company.setVatPeriod(value);
                var dialog = new SSCompanySettingsDialog(null, "VAT period test");
                dialog.setCompany(company);
                var pages = (List<?>) field(dialog, "iPages");
                var tax = pages.stream().filter(p -> p instanceof SSCompanyPageTax).findFirst().orElseThrow();
                var choice = (JComboBox<?>) field(tax, "iVatPeriod");
                assertFalse(choice.isEditable());
                assertEquals(value, dialog.getCompany().getVatPeriod());
                var additional = pages.get(2);
                assertFalse(containsCombo(((se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPage) additional)
                        .getPanel()));
                choice.setSelectedIndex(choice.getItemCount() - 1);
                assertEquals(12, dialog.getCompany().getVatPeriod());
                dialog.dispose();
            }
            return null;
        });
    }

    @Test
    void nativeSaveAndCancelInActualSettingsDialogPreserveTheirSemantics() throws Exception {
        Robot robot = new Robot();
        robot.setAutoDelay(50);
        for (boolean save : List.of(false, true)) {
            var db = SSDB.getInstance();
            var company = db.getCurrentCompany();
            company.setVatPeriod(3);
            db.updateCompany(company);
            var opened = new java.util.concurrent.atomic.AtomicReference<SSCompanySettingsDialog>();
            var error = new java.util.concurrent.atomic.AtomicReference<Throwable>();
            var done = new java.util.concurrent.atomic.AtomicBoolean();
            SwingUtilities.invokeLater(() -> {
                try {
                    var frame = SSMainFrame.getInstance();
                    frame.setVisible(true);
                    SSCompanyDialog.editCurrentDialog(frame, db.getCurrentCompany(), null);
                } catch (Throwable failure) {
                    error.set(failure);
                } finally {
                    done.set(true);
                }
            });
            await(() -> {
                for (Window w : Window.getWindows()) {
                    if (w instanceof SSCompanySettingsDialog d && d.isShowing()) opened.set(d);
                }
                return opened.get() != null || error.get() != null;
            }, "Actual modal company settings opens");
            if (error.get() != null) throw new AssertionError("Opening company settings", error.get());
            var dialog = opened.get();
            edt(() -> {
                ((JList<?>) field(dialog, "iNavigator")).setSelectedIndex(5);
                var pages = (List<?>) field(dialog, "iPages");
                var choice = (JComboBox<?>) field(pages.get(5), "iVatPeriod");
                choice.setSelectedIndex(2);
                assertTrue(choice.isShowing());
                assertTrue(choice.getWidth() >= choice.getPreferredSize().width);
                // The unrelated fixed-size layout defect remains #279. As in the rounding test,
                // allow explicit user resizing if native controls are clipped on this platform.
                var cancel = buttons(dialog).getCancelButton();
                var bounds = new java.awt.Rectangle(cancel.getLocationOnScreen(), cancel.getSize());
                if (!dialog.getBounds().contains(bounds)
                        || !cancel.getVisibleRect().contains(0, 0, cancel.getWidth(), cancel.getHeight())) {
                    var preferred = dialog.getPreferredSize();
                    System.out.println("Legacy dialog clipping (#279); resize test viewport to " + preferred);
                    dialog.pack();
                    dialog.setSize(Math.max(700, preferred.width), Math.max(550, preferred.height));
                    dialog.validate();
                }
                return null;
            });
            click(robot, edt(() -> save ? buttons(dialog).getOkButton() : buttons(dialog).getCancelButton()));
            await(done::get, "Actual settings handler completes after the single native click");
            if (error.get() != null) throw new AssertionError("Saving company settings", error.get());
            edt(() -> {
                assertFalse(dialog.isVisible());
                assertEquals(save ? JOptionPane.OK_OPTION : JOptionPane.CANCEL_OPTION, dialog.getModalResult());
                return null;
            });
            assertEquals(save ? 12 : 3, db.getCurrentCompany().getVatPeriod());
            edt(() -> { dialog.dispose(); return null; });
        }
    }

    @Test
    void nativeReportDialogShowsReviewedDatesAndAcceptsOnlyTheSelectedYear() throws Exception {
        Robot robot = new Robot();
        robot.setAutoDelay(50);
        var dialog = edt(() -> {
            var frame = SSMainFrame.getInstance();
            frame.setVisible(true);
            var company = new SSNewCompany();
            company.setVatPeriod(3);
            var selected = year("2026-01-01", "2026-12-31");
            var d = new SSVATReportDialog(frame, TODAY, company, selected, List.of(selected));
            d.setModal(false);
            d.setLocationRelativeTo(frame);
            d.setVisible(true);
            assertEquals(LocalDate.of(2026, 7, 1), d.getFrom());
            assertEquals(LocalDate.of(2026, 9, 30), d.getTo());
            assertTrue(d.getWidth() <= frame.getGraphicsConfiguration().getBounds().width);
            return d;
        });
        click(robot, edt(() -> buttons(dialog).getOkButton()));
        await(() -> !dialog.isVisible(), "VAT report dialog closes after the single native click");
        edt(() -> {
            assertFalse(dialog.isVisible());
            assertEquals(JOptionPane.OK_OPTION, dialog.getModalResult());
            return null;
        });
    }

    private static SSVATReportDialog report(Integer months, SSNewAccountingYear year) {
        var company = new SSNewCompany();
        company.setVatPeriod(months);
        return new SSVATReportDialog(null, TODAY, company, year, List.of(year));
    }

    private static SSNewAccountingYear year(String from, String to) {
        var year = new SSNewAccountingYear();
        year.setLocalFrom(LocalDate.parse(from));
        year.setLocalTo(LocalDate.parse(to));
        return year;
    }

    private static SSButtonPanel buttons(Object dialog) throws Exception {
        return (SSButtonPanel) field(dialog, "iButtonPanel");
    }

    private static boolean containsCombo(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JComboBox<?>) return true;
            if (component instanceof Container child && containsCombo(child)) return true;
        }
        return false;
    }

    private static Object field(Object object, String name) throws Exception {
        try {
            Field f = object.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(object);
        } catch (NoSuchFieldException missing) {
            throw new AssertionError("Missing UI field: " + name, missing);
        }
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<T>(action);
        SwingUtilities.invokeAndWait(task);
        try {
            return task.get();
        } catch (java.util.concurrent.ExecutionException failure) {
            if (failure.getCause() instanceof AssertionError assertion) throw assertion;
            if (failure.getCause() instanceof Exception exception) throw exception;
            throw failure;
        }
    }
}
