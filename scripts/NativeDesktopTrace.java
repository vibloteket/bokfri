import java.awt.Frame;
import java.awt.Window;
import java.util.Arrays;
import javax.swing.SwingUtilities;
import org.fribok.bookkeeping.Launcher;

/** Exercise the real desktop in a disposable profile and let the tracing agent flush at exit. */
public final class NativeDesktopTrace {
    private NativeDesktopTrace() {}

    public static void main(String[] args) throws Exception {
        Launcher.main(new String[0]);
        SwingUtilities.invokeAndWait(() -> {
            if (Arrays.stream(Frame.getFrames()).noneMatch(Window::isShowing)) {
                throw new AssertionError("No visible desktop");
            }
        });
        System.exit(0);
    }
}
