package se.swedsoft.bookkeeping.gui.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.click;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.awt.Robot;
import java.awt.Window;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JCheckBox;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.calc.math.SSSaleMath;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageAdditional;
import se.swedsoft.bookkeeping.gui.company.panel.SSCompanySettingsDialog;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;

@Tag("integration")
class CompanyRoundingGuiTest {
    @BeforeAll
    static void setup() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SSDBTestFixture.setupOnce();
        edt(() -> {
            float scale = Float.parseFloat(System.getProperty("bokfri.vatTest.fontScale", "1"));
            if (scale != 1) {
                for (Object key : List.copyOf(UIManager.getDefaults().keySet())) {
                    if (UIManager.get(key) instanceof FontUIResource font) {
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
                if (w instanceof SSCompanySettingsDialog d && d.isShowing()) buttons(d).getCancelButton().doClick();
                w.dispose();
            }
            return null;
        });
        SSDBTestFixture.drainUncaughtExceptions();
    }

    @Test
    void positiveCheckboxLoadsAndSavesOppositeOfStoredDisableFlag() throws Exception {
        edt(() -> {
            for (boolean storedOff : List.of(false, true)) {
                var company = SSDB.getInstance().getCurrentCompany();
                company.setRoundingOff(storedOff);
                var page = new SSCompanyPageAdditional(null);
                page.setCompany(company);
                var choice = (JCheckBox) field(page, "iRoundingOff");
                assertEquals(!storedOff, choice.isSelected());
                assertEquals("Avrunda slutsumman till hela kronor", choice.getText());
                assertNotNull(choice.getToolTipText());
                assertTrue(choice.getToolTipText().contains("momsrapportens"));
                assertEquals(storedOff, page.getCompany().isRoundingOff());
                choice.doClick();
                assertEquals(!storedOff, page.getCompany().isRoundingOff());
                page.setCompany(company);
                assertEquals(storedOff, choice.isSelected());
            }
            return null;
        });
    }

    @Test
    void nativeSaveWithoutChangesPreservesBothPersistedFlags() throws Exception {
        for (boolean off : List.of(false, true)) nativeEdit(off, false, true);
    }

    @Test
    void nativeToggleAndSavePersistsBothDirectionsAndUpdatesExpectedTotals() throws Exception {
        for (boolean off : List.of(false, true)) nativeEdit(off, true, true);
    }

    @Test
    void nativeToggleAndCancelChangesNeitherPersistedFlagNorTotals() throws Exception {
        for (boolean off : List.of(false, true)) nativeEdit(off, true, false);
    }

    private void nativeEdit(boolean storedOff, boolean toggle, boolean save) throws Exception {
        var db = SSDB.getInstance();
        var company = db.getCurrentCompany();
        company.setRoundingOff(storedOff);
        db.updateCompany(company);
        Integer vatPeriod = company.getVatPeriod();
        int invoiceCount = db.getInvoices().size();
        int voucherCount = db.getVouchers().size();
        var done = new AtomicBoolean();
        var error = new AtomicReference<Throwable>();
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
        SSCompanySettingsDialog dialog = null;
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
        while (dialog == null && !done.get() && System.nanoTime() < deadline) {
            dialog = edt(() -> {
                for (Window w : Window.getWindows()) {
                    if (w instanceof SSCompanySettingsDialog d && d.isShowing()) return d;
                }
                return null;
            });
            Thread.sleep(25);
        }
        if (error.get() != null) throw new AssertionError("Opening settings failed", error.get());
        assertNotNull(dialog, "Actual settings dialog opened");
        final var opened = dialog;
        JCheckBox choice = edt(() -> {
            ((JList<?>) field(opened, "iNavigator")).setSelectedIndex(2);
            var pages = (List<?>) field(opened, "iPages");
            var checkbox = (JCheckBox) field(pages.get(2), "iRoundingOff");
            assertEquals(!storedOff, checkbox.isSelected());
            assertTrue(checkbox.isShowing());
            assertTrue(checkbox.getWidth() >= checkbox.getPreferredSize().width,
                    "Positive checkbox label must fit the production dialog at this font scale");
            // The existing 700x550 dialog can place its buttons outside its window at 2x fonts,
            // including with the original negative label/form. That broader layout defect is #279.
            // Check the new label in the original viewport above, then simulate a user resizing
            // only when necessary so native Save/Cancel and persisted semantics can be tested.
            var button = buttons(opened).getOkButton();
            var buttonBounds = new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize());
            var cancel = buttons(opened).getCancelButton();
            var cancelBounds = new java.awt.Rectangle(cancel.getLocationOnScreen(), cancel.getSize());
            if (!opened.getBounds().contains(buttonBounds) || !opened.getBounds().contains(cancelBounds)
                    || !cancel.getVisibleRect().contains(0, 0, cancel.getWidth(), cancel.getHeight())) {
                var preferred = opened.getPreferredSize();
                System.out.println("Legacy dialog clipping (#279); resize test viewport to " + preferred);
                opened.pack();
                opened.setSize(Math.max(700, preferred.width),
                        Math.max(550, preferred.height));
                opened.validate();
                buttonBounds = new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize());

            }
            return checkbox;
        });
        var controls = edt(() -> buttons(opened));
        await(() -> {
            for (var button : List.of(controls.getOkButton(), controls.getCancelButton())) {
                var bounds = new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize());
                if (!opened.getBounds().contains(bounds)
                        || !button.getVisibleRect().contains(0, 0, button.getWidth(), button.getHeight())) return false;
            }
            return true;
        }, "Settings controls settle visibly after explicit viewport resize (#279)");
        Robot robot = new Robot();
        robot.setAutoDelay(50);
        if (toggle) click(robot, choice);
        click(robot, edt(() -> save ? buttons(opened).getOkButton() : buttons(opened).getCancelButton()));
        deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
        while (!done.get() && System.nanoTime() < deadline) Thread.sleep(25);
        if (!done.get()) {
            edt(() -> {
                for (Window w : Window.getWindows()) if (w.isShowing()) {
                    System.out.println("OPEN WINDOW " + w.getClass().getName() + " bounds=" + w.getBounds());
                }
                System.out.println("SAVE=" + buttons(opened).getOkButton().getLocationOnScreen()
                        + " CANCEL=" + buttons(opened).getCancelButton().getLocationOnScreen());
                return null;
            });
            var screen = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
            var path = java.nio.file.Path.of("target", "rounding-gui-timeout.png");
            javax.imageio.ImageIO.write(robot.createScreenCapture(new java.awt.Rectangle(screen)), "png", path.toFile());
        }
        assertTrue(done.get(), "Settings handler completed");
        if (error.get() != null) throw new AssertionError("Settings handler failed", error.get());
        // getCurrentCompany reloads the serialized company through SQL, not the edited dialog object.
        var reloaded = db.getCurrentCompany();
        boolean expectedOff = toggle && save ? !storedOff : storedOff;
        assertEquals(expectedOff, reloaded.isRoundingOff());
        assertEquals(vatPeriod, reloaded.getVatPeriod());
        assertEquals(invoiceCount, db.getInvoices().size());
        assertEquals(voucherCount, db.getVouchers().size());
        var invoice = new SSInvoice();
        invoice.setTaxRate1(new BigDecimal("25"));
        var row = new SSSaleRow();
        row.setQuantity(BigDecimal.ONE);
        row.setUnitprice(new BigDecimal("100.48"));
        row.setTaxCode(SSTaxCode.TAXRATE_1);
        invoice.getRows().add(row);
        assertEquals(0, new BigDecimal(expectedOff ? "125.60" : "126")
                .compareTo(SSSaleMath.getTotalSum(invoice, reloaded.isRoundingOff())));
        assertEquals(0, new BigDecimal(expectedOff ? "0" : "0.40")
                .compareTo(SSSaleMath.getRounding(invoice, reloaded.isRoundingOff())));
        edt(() -> { opened.dispose(); return null; });
    }

    private static SSButtonPanel buttons(SSCompanySettingsDialog dialog) throws Exception {
        return (SSButtonPanel) field(dialog, "iButtonPanel");
    }

    private static Object field(Object object, String name) throws Exception {
        Field f = object.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(object);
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
