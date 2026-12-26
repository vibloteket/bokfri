package org.fribok.bookkeeping.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Data location and startup checks shared by the Windows Portable launchers. */
public final class PortableData {
    private PortableData() {}

    public static boolean enabled() {
        return Boolean.getBoolean("bokfri.portable");
    }

    static Path directory(String launcherPath) {
        try {
            if (launcherPath != null && !launcherPath.isBlank()) {
                Path launcher = Path.of(launcherPath).normalize();
                if (launcher.isAbsolute() && launcher.getParent() != null) {
                    return launcher.getParent().resolve("data");
                }
            }
        } catch (InvalidPathException exception) {
            throw new IllegalStateException("Ogiltig sökväg till Bokfri Portable.", exception);
        }
        throw new IllegalStateException("Starta Bokfri Portable med ett av de uppackade startprogrammen.");
    }

    /** Returns true only for an existing database; refuses incomplete or inaccessible data. */
    public static boolean hasDatabase(Path data) throws IOException {
        try {
            if (Files.notExists(data)) {
                requireDirectory(data.getParent());
                return false;
            }
            requireDirectory(data);
            Path db = data.resolve("db");
            if (Files.isRegularFile(db.resolve("JFSDB.properties"))
                    && Files.isRegularFile(db.resolve("JFSDB.script"))) {
                requireDirectory(db);
                return true;
            }
            try (var entries = Files.newDirectoryStream(data)) {
                if (!entries.iterator().hasNext()) {
                    return false;
                }
            }
            throw new IOException("Databasen saknas eller är ofullständig i " + db
                    + ". Kontrollera mappen eller återställ en säkerhetskopia i en ny portabel mapp.");
        } catch (IOException exception) {
            throw new IOException("Kan inte öppna Bokfri Portables datamapp: " + data
                    + "\n" + exception.getMessage(), exception);
        }
    }

    private static void requireDirectory(Path directory) throws IOException {
        if (!Files.isDirectory(directory) || !Files.isReadable(directory) || !Files.isWritable(directory)) {
            throw new IOException("Mappen är inte tillgänglig för läsning och skrivning: " + directory);
        }
    }
}
