package org.fribok.bookkeeping.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Properties;
import org.fribok.bookkeeping.dataformat.MigrationRecoveryInspector;

/** Shared file-backed entry for explicitly normalized desktop and CLI operations. */
public final class NormalizedFileApplication {
    private NormalizedFileApplication() {}

    /** Creates a lazy owner; each lease refuses incomplete migration and never creates a catalog. */
    public static NormalizedApplicationOwner openExisting(Path dataDirectory, Clock clock) {
        return new NormalizedApplicationOwner(() -> {
            try {
                return connectExisting(dataDirectory);
            } catch (IOException failure) {
                throw new SQLException(failure.getMessage(), failure);
            }
        }, clock);
    }

    /** Opens the existing engine catalog without initializing or upgrading it.
     * Callers must validate the data format and schema before accessing domain data. */
    public static Connection connectExisting(Path dataDirectory) throws IOException, SQLException {
        Path data = dataDirectory.toAbsolutePath().normalize();
        MigrationRecoveryInspector.requireOpenable(data);
        Path catalog = data.resolve("db/JFSDB");
        requireExistingEngineCatalog(catalog);
        // Use the ordinary HSQLDB lock, including for callers that set the session read-only.
        return DriverManager.getConnection("jdbc:hsqldb:file:" + catalog
                + ";ifexists=true;shutdown=true", "sa", "");
    }

    public static final class UnsupportedEngineException extends IOException {
        private UnsupportedEngineException() {
            super("Format 3 kräver en redan uppgraderad HSQLDB 2.5-databas.");
        }
    }

    private static void requireExistingEngineCatalog(Path catalog) throws IOException {
        if (catalog.toString().contains(";")) {
            throw new IOException("Datakatalogens sökväg får inte innehålla semikolon.");
        }
        Path properties = catalog.resolveSibling("JFSDB.properties");
        if (!Files.isRegularFile(properties)
                || !Files.isRegularFile(catalog.resolveSibling("JFSDB.script"))) {
            throw new java.nio.file.NoSuchFileException(catalog.toString(), null,
                    "Ingen befintlig Bokfri-databas hittades i " + catalog.getParent());
        }
        var settings = new Properties();
        try (var input = Files.newInputStream(properties)) {
            settings.load(input);
        }
        if (!settings.getProperty("version", "").startsWith("2.5.")) {
            throw new UnsupportedEngineException();
        }
    }
}
