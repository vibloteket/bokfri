package se.swedsoft.bookkeeping.data.backup.util;


import org.fribok.bookkeeping.app.Path;
import org.fribok.bookkeeping.service.backup.BackupDetails;
import org.fribok.bookkeeping.service.backup.BackupService;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.backup.SSBackup;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSSystemCompany;
import se.swedsoft.bookkeeping.gui.util.frame.SSInternalFrame;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;


/**
 * Date: 2006-mar-03
 * Time: 11:14:09
 */
public class SSBackupFactory {

    private SSBackupFactory() {}

    /**
     *
     * @return
     */
    public static String getDefaultFileName() {
        return "Bokfri_backup_" + formatBackupTimestamp(SSDateUtil.now()) + ".zip";
    }

    /**
     *
     * @param iCompany
     * @return
     */
    public static String getDefaultFileName(SSNewCompany iCompany) {
        return "Bokfri_backup_" + sanitizeFilenamePart(iCompany.getName()) + '_'
                + formatBackupTimestamp(SSDateUtil.now()) + ".zip";
    }

    private static String formatBackupTimestamp(LocalDateTime pDateTime) {
        return pDateTime.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
    }

    private static String sanitizeFilenamePart(String pName) {
        if (pName == null || pName.isBlank()) {
            return "foretag";
        }
        return pName.replaceAll("[^A-Za-z0-9._-]+", "_");
    }

    /**
     * Creates a full backup
     *
     * @param pFilename
     *
     * @return the backup
     */
    public static SSBackup createBackup(String pFilename) throws IOException {
        BackupDetails details = SSDB.getInstance().createBackup(new File(pFilename).toPath());
        SSBackup backup = new SSBackup(SSBackupType.FULL);
        backup.setFilename(details.path().toString());
        backup.setLocalDateTime(details.createdAt());
        return backup;
    }

    /**
     * Creates a backup for the supplied company
     *
     * @param pFilename
     * @param pCompany
     *
     * @return the backup
     */
    public static SSBackup createBackup(String pFilename, SSSystemCompany pCompany) {

        return null;
    }

    /**
     * Restores a full archive and reopens the database before reporting success.
     * @param filename selected full database backup
     * @throws IOException if verification, replacement, or reopening fails
     * @throws SQLException if the active database cannot be shut down
     */
    public static void restoreBackup(String filename) throws IOException, SQLException {
        var dataDirectory = Path.get(Path.USER_DATA).toPath();
        var archive = new File(filename).toPath();
        var service = new BackupService(dataDirectory);
        // Reject unreadable or unsupported backups before closing the current database.
        service.restore(archive, dataDirectory, true, false);

        SSInternalFrame.closeAllFrames();
        SSDB database = SSDB.getInstance();
        database.shutdownForRestore();
        try {
            service.restore(archive, dataDirectory, true, true, () -> {
                try {
                    database.loadLocalDatabase();
                } catch (SQLException exception) {
                    throw new IOException("Could not open the restored database", exception);
                }
            });
        } catch (IOException | RuntimeException exception) {
            try {
                database.loadLocalDatabase();
            } catch (SQLException | RuntimeException reopenException) {
                exception.addSuppressed(reopenException);
            }
            throw exception;
        }
    }
}
