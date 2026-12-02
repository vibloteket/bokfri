package se.swedsoft.bookkeeping.gui.util;

import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import javax.swing.AbstractButton;
import javax.swing.SwingUtilities;

/** Native activation/press handshake matching the existing invoice GUI regression harness. */
public final class NativeGuiTestSupport {
    private NativeGuiTestSupport() {}

    /** Sends exactly one native click, acknowledging focus and press before release. */
    public static void click(Robot robot, AbstractButton button) throws Exception {
        Window target = edt(() -> SwingUtilities.getWindowAncestor(button));
        if (target == null) throw new AssertionError("Native button has no window");
        edt(() -> {
            target.toFront();
            target.requestFocus();
            button.requestFocusInWindow();
            return null;
        });
        await(() -> target.isFocused() && button.isShowing() && button.isEnabled()
                && button.getWidth() > 0 && button.getHeight() > 0, "Native button activation");
        robot.waitForIdle();
        Point point = edt(() -> {
            Point p = button.getLocationOnScreen();
            p.translate(button.getWidth() / 2, button.getHeight() / 2);
            return p;
        });
        robot.mouseMove(point.x, point.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        try {
            robot.waitForIdle();
            await(() -> button.getModel().isPressed() && button.getModel().isArmed(),
                    "Acknowledgement of the single native press");
        } finally {
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        }
        robot.waitForIdle();
    }

    /** Waits for an EDT state transition without repeating any user action. */
    public static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            if (edt(condition::getAsBoolean)) return;
            Thread.sleep(80);
        } while (System.nanoTime() < deadline);
        String state = edt(() -> {
            var result = new StringBuilder("Focus owner: ")
                    .append(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
            for (Window w : Window.getWindows()) if (w.isShowing()) {
                result.append("\n").append(w.getClass().getName()).append(" focused=")
                        .append(w.isFocused()).append(" bounds=").append(w.getBounds());
            }
            return result.toString();
        });
        try {
            Path directory = Path.of("target", "native-gui-diagnostics");
            Files.createDirectories(directory);
            var screen = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
            javax.imageio.ImageIO.write(new Robot().createScreenCapture(new java.awt.Rectangle(screen)),
                    "png", directory.resolve("timeout-" + System.nanoTime() + ".png").toFile());
        } catch (Exception failure) {
            System.err.println("Cannot capture native GUI diagnostic: " + failure);
        }
        throw new AssertionError(description + " timed out\n" + state);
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
