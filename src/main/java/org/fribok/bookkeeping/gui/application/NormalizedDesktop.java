package org.fribok.bookkeeping.gui.application;

import java.nio.file.Path;
import java.time.Clock;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.fribok.bookkeeping.application.NormalizedFileApplication;

/** Explicit desktop host for an existing format-3 catalog. Never initializes or migrates data. */
public final class NormalizedDesktop {
    private NormalizedDesktop() {}

    /** Shows the guarded workspace on the EDT. Its owner validates the catalog off the EDT. */
    public static JFrame show(Path dataDirectory) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Normalized desktop must be shown on the EDT");
        }
        var owner = NormalizedFileApplication.openExisting(dataDirectory, Clock.systemDefaultZone());
        var frame = new JFrame("Bokfri – Format 3");
        try {
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setContentPane(new NormalizedDocumentWorkspace(frame, owner));
            frame.setSize(1450, 900);
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
            return frame;
        } catch (RuntimeException | Error failure) {
            owner.close();
            frame.dispose();
            throw failure;
        }
    }
}
