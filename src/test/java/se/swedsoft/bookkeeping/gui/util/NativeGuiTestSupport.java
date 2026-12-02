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
            keepOnUsableDesktop(target);
            target.toFront();
            target.requestFocus();
            button.requestFocusInWindow();
            return null;
        });
        activateWindowsApplication();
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
            public void mouseMoved(java.awt.event.MouseEvent event) {
                hovered.set(button.contains(event.getPoint()));
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent event) {
                hovered.set(false);
            }
        };
        edt(() -> {
            button.addMouseListener(entered);
            button.addMouseMotionListener(entered);
            return null;
        });
        // A null getMousePosition may describe the initial state, before the away move
        // has reached AWT. Acknowledge the actual away event so the two native moves
        // cannot be coalesced into a no-op when the pointer starts over the target.
        Point away = edt(() -> {
            Point p = SwingUtilities.getRootPane(button).getContentPane().getLocationOnScreen();
            p.translate(8, 8); // Swing content, not a native title bar.
            if (p.equals(java.awt.MouseInfo.getPointerInfo().getLocation())) p.translate(4, 4);
            return p;
        });
        var receivedAway = new java.util.concurrent.atomic.AtomicBoolean();
        java.awt.event.AWTEventListener awayListener = event -> {
            if (event instanceof java.awt.event.MouseEvent mouse
                    && (mouse.getID() == java.awt.event.MouseEvent.MOUSE_MOVED
                        || mouse.getID() == java.awt.event.MouseEvent.MOUSE_ENTERED)
                    && mouse.getLocationOnScreen().equals(away)) {
                receivedAway.set(true);
            }
        };
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(awayListener,
                java.awt.AWTEvent.MOUSE_EVENT_MASK | java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK);
        try {
            robot.mouseMove(away.x, away.y);
            robot.waitForIdle();
            await(() -> receivedAway.get() && !hovered.get() && button.getMousePosition() == null,
                    "Swing receives native pointer movement away from target");
            robot.mouseMove(point.x, point.y);
            robot.waitForIdle();
            await(() -> hovered.get() && target.isFocused(),
                    "Swing receives native mouse enter/move on " + edt(button::getText) + " at " + point
                            + "; button=" + edt(() -> new java.awt.Rectangle(button.getLocationOnScreen(), button.getSize())));
        } finally {
            java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(awayListener);
            edt(() -> {
                button.removeMouseListener(entered);
                button.removeMouseMotionListener(entered);
                return null;
            });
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

    private static void keepOnUsableDesktop(Window window) {
        var config = window.getGraphicsConfiguration();
        var area = new java.awt.Rectangle(config.getBounds());
        var insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(config);
        area.x += insets.left;
        area.y += insets.top;
        area.width -= insets.left + insets.right;
        area.height -= insets.top + insets.bottom;
        if (window.getWidth() > area.width || window.getHeight() > area.height) {
            throw new AssertionError("Native test window exceeds usable desktop (#279): "
                    + window.getBounds() + " desktop=" + area);
        }
        int x = Math.max(area.x, Math.min(window.getX(), area.x + area.width - window.getWidth()));
        int y = Math.max(area.y, Math.min(window.getY(), area.y + area.height - window.getHeight()));
        if (x != window.getX() || y != window.getY()) {
            System.out.println("Move native test window inside usable desktop (#279): " + x + "," + y);
            window.setLocation(x, y);
        }
    }

    private static void activateWindowsApplication() throws Exception {
        if (!System.getProperty("os.name").startsWith("Windows")) return;
        // Java focus alone did not reflect the foreground desktop in runner screenshots.
        // Activate this JVM through the OS and verify the actual foreground process before input.
        Path log = Files.createTempFile("native-windows-activation-", ".log");
        try {
            // Do not wait on a child while leaving its diagnostic pipe undrained.
            Process process = new ProcessBuilder(windowsActivationCommand(ProcessHandle.current().pid())).redirectErrorStream(true)
                    .redirectOutput(log.toFile()).start();
            boolean finished = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            }
            String output = Files.readString(log, java.nio.charset.StandardCharsets.UTF_8);
            if (!finished) throw new AssertionError("Native Windows activation timed out: " + output);
            if (process.exitValue() != 0) throw new AssertionError("Native Windows activation failed: " + output);
        } finally {
            Files.deleteIfExists(log);
        }
    }

    static java.util.List<String> windowsActivationCommand(long pid) {
        String script = """
                $ErrorActionPreference = 'Stop'
                Add-Type @'
                using System;
                using System.Runtime.InteropServices;
                public static class NativeGuiForeground {
                  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
                  [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
                  private delegate bool EnumWindow(IntPtr h, IntPtr parameter);
                  [DllImport("user32.dll")] private static extern bool EnumWindows(EnumWindow callback, IntPtr parameter);
                  [DllImport("user32.dll")] private static extern bool IsWindowVisible(IntPtr h);
                  [DllImport("user32.dll")] private static extern bool IsIconic(IntPtr h);
                  [DllImport("user32.dll")] private static extern bool ShowWindow(IntPtr h, int command);
                  [DllImport("user32.dll")] private static extern bool IsGUIThread(bool convert);
                  [DllImport("kernel32.dll")] private static extern uint GetCurrentThreadId();
                  [DllImport("user32.dll", SetLastError=true)] private static extern bool AttachThreadInput(uint from, uint to, bool attach);
                  [DllImport("user32.dll")] private static extern bool BringWindowToTop(IntPtr h);
                  [DllImport("user32.dll")] private static extern bool SetForegroundWindow(IntPtr h);
                  public static void Activate(uint wanted) {
                    IntPtr target = IntPtr.Zero;
                    EnumWindows(delegate(IntPtr h, IntPtr parameter) {
                      uint owner;
                      GetWindowThreadProcessId(h, out owner);
                      if (owner != wanted || !IsWindowVisible(h)) return true;
                      target = h;
                      return false;
                    }, IntPtr.Zero);
                    if (target == IntPtr.Zero) throw new Exception("No visible Java window");
                    if (IsIconic(target)) ShowWindow(target, 9);
                    // AppActivate can report success without transferring foreground ownership.
                    // Join the foreground input queue only for the native window activation.
                    if (!IsGUIThread(true)) throw new Exception("Cannot create activation input queue");
                    uint current = GetCurrentThreadId();
                    uint ignored;
                    uint foreground = GetWindowThreadProcessId(GetForegroundWindow(), out ignored);
                    bool attached = false;
                    try {
                      if (foreground != 0 && foreground != current) {
                        attached = AttachThreadInput(current, foreground, true);
                        if (!attached) throw new System.ComponentModel.Win32Exception(Marshal.GetLastWin32Error());
                      }
                      BringWindowToTop(target);
                      SetForegroundWindow(target);
                    } finally {
                      if (attached) AttachThreadInput(current, foreground, false);
                    }
                  }
                }
                '@
                $wanted = [uint32]%d
                $shell = New-Object -ComObject WScript.Shell
                $shell.AppActivate([int]$wanted) | Out-Null
                [NativeGuiForeground]::Activate($wanted)
                for ($i=0; $i -lt 50; $i++) {
                  [uint32]$owner = 0
                  [NativeGuiForeground]::GetWindowThreadProcessId([NativeGuiForeground]::GetForegroundWindow(), [ref]$owner) | Out-Null
                  if ($owner -eq $wanted) { exit 0 }
                  Start-Sleep -Milliseconds 80
                }
                throw "Foreground process is $owner, expected Java GUI $wanted"
                """.formatted(pid);
        String encoded = java.util.Base64.getEncoder().encodeToString(
                script.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
        return java.util.List.of("powershell.exe", "-NoProfile", "-NonInteractive",
                "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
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
