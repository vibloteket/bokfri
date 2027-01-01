package org.fribok.bookkeeping.gui.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Properties;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.dataformat.MigrationRecoveryInspector;

/** Explicit desktop host for an existing format-3 catalog. Never initializes or migrates data. */
public final class NormalizedDesktop {
    private NormalizedDesktop() {}

    /** Shows the guarded workspace on the EDT. Its owner validates the catalog off the EDT. */
    public static JFrame show(Path dataDirectory) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Normalized desktop must be shown on the EDT");
        }
        Path data = dataDirectory.toAbsolutePath().normalize();
        Path catalog = data.resolve("db/JFSDB");
        var owner = new NormalizedApplicationOwner(() -> {
            try {
                MigrationRecoveryInspector.requireOpenable(data);
                requireExistingEngineCatalog(catalog);
            } catch (IOException failure) {
                throw new SQLException(failure.getMessage(), failure);
            }
            return DriverManager.getConnection("jdbc:hsqldb:file:" + catalog
                    + ";ifexists=true;shutdown=true", "sa", "");
        }, Clock.systemDefaultZone());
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

    private static void requireExistingEngineCatalog(Path catalog) throws IOException {
        if (catalog.toString().contains(";")) {
            throw new IOException("Datakatalogens sökväg får inte innehålla semikolon.");
        }
        Path properties = catalog.resolveSibling("JFSDB.properties");
        if (!Files.isRegularFile(properties)
                || !Files.isRegularFile(catalog.resolveSibling("JFSDB.script"))) {
            throw new IOException("Ingen befintlig Bokfri-databas hittades i " + catalog.getParent());
        }
        var settings = new Properties();
        try (var input = Files.newInputStream(properties)) {
            settings.load(input);
        }
        if (!settings.getProperty("version", "").startsWith("2.5.")) {
            throw new IOException("Format 3 kräver en redan uppgraderad HSQLDB 2.5-databas.");
        }
    }
}
