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
        // Focus may arrive before the native resize/move finishes on Windows/macOS.
        // Sample stable bounds before choosing a screen coordinate, rather than clicking again.
        var previousBounds = new java.util.concurrent.atomic.AtomicReference<java.util.List<java.awt.Rectangle>>();
        var stableSince = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
        await(() -> {
            var bounds = java.util.List.of(target.getBounds(),
                    new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize()));
            if (!bounds.equals(previousBounds.getAndSet(bounds)) || !target.isFocused()) {
                stableSince.set(System.nanoTime());
            }
            return System.nanoTime() - stableSince.get() >= 250_000_000L;
        }, "Native button layout settles: " + edt(button::getText));
        robot.waitForIdle();
        Point point = edt(() -> {
            Point p = button.getLocationOnScreen();
            p.translate(button.getWidth() / 2, button.getHeight() / 2);
            return p;
        });
        // MouseInfo coordinates can update before Swing receives the native enter/move event.
        // Force a real enter, and acknowledge its delivery before pressing (never retry a click).
        var hovered = new java.util.concurrent.atomic.AtomicBoolean();
        var entered = new java.awt.event.MouseAdapter() {
            @Override
            public void mouseEntered(java.awt.event.MouseEvent event) {
                hovered.set(button.contains(event.getPoint()));
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent event) {
                hovered.set(false);
            }
        };
        edt(() -> { button.addMouseListener(entered); return null; });
        try {
            Point away = edt(() -> new Point(target.getX() + 4, target.getY() + 4));
            robot.mouseMove(away.x, away.y);
            robot.waitForIdle();
            await(() -> !hovered.get() && button.getMousePosition() == null,
                    "Pointer leaves target before native enter");
            robot.mouseMove(point.x, point.y);
            robot.waitForIdle();
            await(() -> hovered.get() && target.isFocused(),
                    "Swing receives native mouse enter on " + edt(button::getText) + " at " + point
                            + "; button=" + edt(() -> new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize())));
        } finally {
            edt(() -> { button.removeMouseListener(entered); return null; });
        }
        // A look-and-feel's transient model state is not the native-event contract.
        // Observe the actual single left press delivered to this exact Swing component;
        // the tests still require the resulting dialog transition and SQL values.
        var receivedPress = new java.util.concurrent.atomic.AtomicBoolean();
        var press = new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent event) {
                receivedPress.set(event.getSource() == button
                        && event.getButton() == java.awt.event.MouseEvent.BUTTON1
                        && button.contains(event.getPoint()));
            }
        };
        edt(() -> { button.addMouseListener(press); return null; });
        try {
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
            robot.waitForIdle();
            await(receivedPress::get, "Delivery of the single native left press to " + edt(button::getText)
                    + " at " + point);
        } finally {
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            robot.waitForIdle();
            edt(() -> { button.removeMouseListener(press); return null; });
        }
    }

    /** Waits for an EDT state transition without repeating any user action. */
    public static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            if (edt(condition::getAsBoolean)) return;
            Thread.sleep(80);
        } while (System.nanoTime() < deadline);
        String state = edt(() -> {
            var owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            var result = new StringBuilder("Focus owner: ").append(owner)
                    .append("; pointer=").append(java.awt.MouseInfo.getPointerInfo().getLocation());
            if (owner != null && owner.isShowing()) {
                result.append("; focus identity=").append(System.identityHashCode(owner))
                        .append("; focus text=").append(owner instanceof AbstractButton b ? b.getText() : "")
                        .append("; focus bounds=")
                        .append(new java.awt.Rectangle(owner.getLocationOnScreen(), owner.getSize()));
            }
            for (Window w : Window.getWindows()) if (w.isShowing()) {
                var pointer = java.awt.MouseInfo.getPointerInfo().getLocation();
                result.append("\n").append(w.getClass().getName()).append(" focused=")
                        .append(w.isFocused()).append(" bounds=").append(w.getBounds())
                        .append(" hit=");
                var hit = SwingUtilities.getDeepestComponentAt(w, pointer.x - w.getX(), pointer.y - w.getY());
                result.append(hit).append(" identity=").append(System.identityHashCode(hit))
                        .append(" text=").append(hit instanceof AbstractButton b ? b.getText() : "");
                dumpButtons(w, result);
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

    private static void dumpButtons(java.awt.Container parent, StringBuilder result) {
        for (var component : parent.getComponents()) {
            if (component instanceof AbstractButton button && button.isShowing()
                    && ("Avbryt".equals(button.getText()) || "OK".equals(button.getText()))) {
                result.append("\n BUTTON ").append(button.getText()).append(" identity=")
                        .append(System.identityHashCode(button)).append(" bounds=")
                        .append(new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize()))
                        .append(" visibleRect=").append(button.getVisibleRect())
                        .append(" hover=").append(button.getMousePosition());
                for (java.awt.Container p = button.getParent(); p != null; p = p.getParent()) {
                    result.append("\n  ancestor ").append(p.getClass().getName()).append(" bounds=").append(p.getBounds());
                }
            }
            if (component instanceof java.awt.Container child) dumpButtons(child, result);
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
