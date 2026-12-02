package se.swedsoft.bookkeeping.gui.company;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.await;

import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSCompanySettingsDialog;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;

/** Exercises the public modal entry point, including its final production sizing. */
@Tag("integration")
class CompanySettingsLayoutGuiTest {
    @Test
    void actualEditDialogKeepsBothActionsInsideTheUsableWindow() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SSDBTestFixture.setupOnce();
        var opened = new AtomicReference<SSCompanySettingsDialog>();
        var finished = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> {
            float scale = Float.parseFloat(System.getProperty("bokfri.vatTest.fontScale", "1"));
            if (scale != 1) {
                for (Object key : List.copyOf(UIManager.getDefaults().keySet())) {
                    if (UIManager.get(key) instanceof FontUIResource font) {
                        UIManager.put(key, new FontUIResource(font.deriveFont(font.getSize2D() * scale)));
                    }
                }
            }
            // A maximized/offscreen owner must not drag a correctly sized dialog below the work area.
            var owner = SSMainFrame.getInstance();
            var screen = owner.getGraphicsConfiguration().getBounds();
            owner.setBounds(screen.x, screen.y, screen.width + 300, screen.height + 300);
            owner.setVisible(true);
        });
        SwingUtilities.invokeLater(() -> {
            try {
                SSCompanyDialog.editCurrentDialog(SSMainFrame.getInstance(), SSDB.getInstance().getCurrentCompany(), null);
            } catch (Throwable problem) {
                failure.set(problem);
            } finally {
                finished.set(true);
            }
        });
        try {
            await(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof SSCompanySettingsDialog dialog && dialog.isShowing()) opened.set(dialog);
                }
                return opened.get() != null || failure.get() != null;
            }, "Actual modal company dialog opens");
            if (failure.get() != null) throw new AssertionError(failure.get());
            var dialog = opened.get();
            await(() -> {
                try {
                    Field field = SSCompanySettingsDialog.class.getDeclaredField("iButtonPanel");
                    field.setAccessible(true);
                    var buttons = (SSButtonPanel) field.get(dialog);
                    var screen = new Rectangle(dialog.getGraphicsConfiguration().getBounds());
                    var insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(dialog.getGraphicsConfiguration());
                    screen.x += insets.left;
                    screen.y += insets.top;
                    screen.width -= insets.left + insets.right;
                    screen.height -= insets.top + insets.bottom;
                    return screen.contains(dialog.getBounds())
                            && List.of(buttons.getOkButton(), buttons.getCancelButton()).stream().allMatch(button -> {
                        Rectangle bounds = new Rectangle(button.getLocationOnScreen(), button.getSize());
                        return dialog.getBounds().contains(bounds)
                                && button.getVisibleRect().contains(0, 0, button.getWidth(), button.getHeight());
                    });
                } catch (ReflectiveOperationException problem) {
                    throw new AssertionError(problem);
                }
            }, "Production Save/Cancel fully fit the actual modal dialog without test resizing");
            assertTrue(dialog.isShowing());
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (opened.get() != null) {
                    try {
                        Field field = SSCompanySettingsDialog.class.getDeclaredField("iButtonPanel");
                        field.setAccessible(true);
                        // Cleanup only, never used to satisfy a functional/native-click assertion.
                        ((SSButtonPanel) field.get(opened.get())).getCancelButton().doClick();
                    } catch (ReflectiveOperationException problem) {
                        throw new AssertionError(problem);
                    }
                }
            });
            await(finished::get, "Modal layout probe closes");
            SwingUtilities.invokeAndWait(() -> {
                for (Window window : Window.getWindows()) window.dispose();
            });
        }
        if (failure.get() != null) throw new AssertionError(failure.get());
        SSDBTestFixture.drainUncaughtExceptions();
    }
}
