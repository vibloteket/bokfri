import java.awt.Frame;
import java.awt.Window;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import org.fribok.bookkeeping.Launcher;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSInitDialog;

/** Exercise the real desktop in a disposable profile and let the tracing agent flush at exit. */
public final class NativeDesktopTrace {
    private NativeDesktopTrace() {}

    public static void main(String[] args) throws Exception {
        Launcher.main(new String[0]);
        // Database warm-up runs on a worker even after Launcher.main returns.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        AtomicBoolean busy = new AtomicBoolean(true);
        while (busy.get()) {
            SwingUtilities.invokeAndWait(() -> busy.set(Arrays.stream(Window.getWindows())
                    .anyMatch(window -> window instanceof SSInitDialog && window.isDisplayable())));
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Database initialization timed out");
            }
            if (busy.get()) {
                Thread.sleep(50);
            }
        }
        SwingUtilities.invokeAndWait(() -> {
            if (Arrays.stream(Frame.getFrames()).noneMatch(Window::isShowing)) {
                throw new AssertionError("No visible desktop");
            }
        });
        System.exit(0);
    }
}
