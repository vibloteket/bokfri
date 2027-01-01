package org.fribok.bookkeeping.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        Path data = dataDirectory.toAbsolutePath().normalize();
        Path catalog = data.resolve("db/JFSDB");
        return new NormalizedApplicationOwner(() -> {
            try {
                MigrationRecoveryInspector.requireOpenable(data);
                requireExistingEngineCatalog(catalog);
            } catch (IOException failure) {
                throw new SQLException(failure.getMessage(), failure);
            }
            return DriverManager.getConnection("jdbc:hsqldb:file:" + catalog
                    + ";ifexists=true;shutdown=true", "sa", "");
        }, clock);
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
