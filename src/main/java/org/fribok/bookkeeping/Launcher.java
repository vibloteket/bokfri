package org.fribok.bookkeeping;

import java.io.IOException;
import javax.swing.JOptionPane;

import org.fribok.bookkeeping.app.LogFile;
import org.fribok.bookkeeping.app.Path;
import org.fribok.bookkeeping.app.PortableData;
import org.fribok.bookkeeping.cli.BokfriCli;

/** Selects the graphical application or the headless CLI before logging starts. */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        if (args.length == 2 && args[0].equals("--normalized-desktop")) {
            var data = java.nio.file.Path.of(args[1]);
            javax.swing.SwingUtilities.invokeLater(() ->
                    org.fribok.bookkeeping.gui.application.NormalizedDesktop.show(data));
            return;
        }
        if (args.length > 0 && args[0].equals("--gui-smoke-test")
                && (args.length == 1 || args.length == 2 && PortableData.enabled())) {
            if (PortableData.enabled()) {
                // The packaged smoke test must not create data in a fresh extraction.
                System.setProperty("logback.configurationFile", "logback-cli.xml");
            } else {
                LogFile.configure();
            }
            try {
                GuiSmokeTest.main(args.length == 2 ? new String[] {args[1]} : new String[0]);
            } catch (Exception exception) {
                throw new IllegalStateException("Packaged GUI smoke test failed", exception);
            }
            return;
        }
        if (args.length > 0 && java.util.Arrays.stream(args).allMatch(arg ->
                arg.equals("--popup-focus-diagnostics") || arg.equals("--legacy-popup-focus"))) {
            for (String arg : args) {
                System.setProperty(arg.equals("--legacy-popup-focus")
                        ? "bokfri.popup.legacy" : "bokfri.popup.diagnostics", "true");
            }
            args = new String[0];
        }
        if (args.length == 0) {
            boolean createPortableDatabase = false;
            if (PortableData.enabled()) {
                try {
                    java.nio.file.Path data = Path.get(Path.USER_DATA).toPath();
                    LogFile.configure();
                    var startup = PortableStartup.prepare(data);
                    if (startup == PortableStartup.Startup.CANCELLED) {
                        return;
                    }
                    createPortableDatabase = startup == PortableStartup.Startup.NEW;
                } catch (IOException | RuntimeException | ExceptionInInitializerError exception) {
                    Throwable reason = exception instanceof ExceptionInInitializerError
                            ? exception.getCause() : exception;
                    JOptionPane.showMessageDialog(null, reason.getMessage(),
                            "Bokfri Portable kunde inte öppna datamappen", JOptionPane.ERROR_MESSAGE);
                    return;
                }
            }
            if (!PortableData.enabled()) {
                LogFile.configure();
            }
            Bookkeeping.start(args, createPortableDatabase);
            return;
        }
        System.setProperty("java.awt.headless", "true");
        System.setProperty("logback.configurationFile", "logback-cli.xml");
        BokfriCli.main(args);
    }
}
