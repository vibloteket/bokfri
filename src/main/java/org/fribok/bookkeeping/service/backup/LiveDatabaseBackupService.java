package org.fribok.bookkeeping.service.backup;

import org.fribok.bookkeeping.dataformat.DataFormatManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;

/** Makes an engine-coordinated snapshot before packaging an open local HSQLDB database. */
public final class LiveDatabaseBackupService {
    private final Connection connection;

    public LiveDatabaseBackupService(Connection connection) {
        this.connection = connection;
    }

    /**
     * Backs up committed state while leaving the database open. HSQLDB's blocking backup
     * checkpoints and locks the database while copying its files, including LOBs. Merely
     * copying whichever live files happen to exist cannot provide this guarantee.
     */
    public BackupDetails create(Path output) throws IOException {
        return create(output, true);
    }

    public BackupDetails create(Path output, boolean overwrite) throws IOException {
        return create(output, overwrite, null);
    }

    /** Publishes a live snapshot and records it in the supplied data directory's backup history. */
    public BackupDetails create(Path output, boolean overwrite, Path historyDataDirectory) throws IOException {
        Path staging = Files.createTempDirectory("bokfri-snapshot-");
        try {
            Path database = Files.createDirectory(staging.resolve("db"));
            String destination = database.toAbsolutePath() + java.io.File.separator;
            int format;
            try (Statement statement = connection.createStatement()) {
                // BACKUP is a committing HSQLDB command. Never commit an unfinished
                // application write as a side effect of the user requesting a backup.
                try (var result = statement.executeQuery(
                        "SELECT TRANSACTION_SIZE FROM INFORMATION_SCHEMA.SYSTEM_SESSIONS "
                                + "WHERE SESSION_ID = SESSION_ID()")) {
                    if (!result.next() || result.getLong(1) != 0) {
                        throw new IOException("Cannot back up while database writes are uncommitted");
                    }
                }
                format = DataFormatManager.detect(connection);
                if (format > DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                    throw new IOException("Cannot back up unsupported data format " + format);
                }
                statement.execute("BACKUP DATABASE TO '" + destination.replace("'", "''")
                        + "' BLOCKING AS FILES");
            } catch (SQLException exception) {
                throw new IOException("Could not create a consistent database snapshot", exception);
            }
            var publisher = new BackupService(historyDataDirectory == null ? staging : historyDataDirectory);
            return publisher.createFrom(database, output, overwrite, format);
        } finally {
            try (var paths = Files.walk(staging)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }
}
