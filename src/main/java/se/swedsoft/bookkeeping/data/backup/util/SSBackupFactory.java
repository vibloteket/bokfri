package se.swedsoft.bookkeeping.data.backup.util;


import org.fribok.bookkeeping.app.Path;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.backup.SSBackup;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSSystemCompany;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.frame.SSInternalFrame;
import se.swedsoft.bookkeeping.util.SSException;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import java.io.File;
import org.fribok.bookkeeping.service.backup.BackupDetails;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static se.swedsoft.bookkeeping.data.backup.util.SSBackupZip.ArchiveFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Date: 2006-mar-03
 * Time: 11:14:09
 */
public class SSBackupFactory {    private static final Logger LOG = LoggerFactory.getLogger(SSBackupFactory.class);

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
     *
     * @param pFilename
     * @throws SSException
     */
    public static void restoreBackup(String pFilename) throws SSException {
        try {
            // Create a new temp file
            File iBackupFile = File.createTempFile("backup", null);

            // Read the backup file, if exists
            if (!SSBackupZip.extractFile(pFilename,
                    new ArchiveFile(iBackupFile, "backup.info"))) {
                throw new SSException(SSBundle.getBundle(),
                        "backupframe.importbackup.invalid");
            }

            // Load the backup
            SSBackup iBackup = SSBackup.loadBackup(iBackupFile);

            if (iBackup.getType() == SSBackupType.FULL) {
                restoreBackup(pFilename, iBackup);
            }

            iBackupFile.delete();

        } catch (IOException ex) {
            LOG.error("Unexpected error", ex);
        } catch (ClassNotFoundException ex) {
            LOG.error("Unexpected error", ex);
        }

    }

    /**
     * Restores a full backup
     *
     * @param pFilename
     * @param iBackup
     * @throws IOException
     */
    private static void restoreBackup(String pFilename, SSBackup iBackup) throws IOException {
        SSInternalFrame.closeAllFrames();

        // Get the database directory
        String iDirectory = new File(Path.get(Path.USER_DATA), "db").getAbsolutePath() + File.separator;

        // Delete all old files
        SSDB.getInstance().delete();

        List<ArchiveFile> iFiles = SSBackupUtils.getFiles(pFilename, iDirectory);

        // Extract all files
        SSBackupZip.extractFiles(pFilename, iFiles);

        try {
            SSDB.getInstance().loadLocalDatabase();
        } catch (RuntimeException e) {
            LOG.error("Unexpected error", e);
        }

    }

    /**
     * Restores a company backup
     *
     * @param pFilename
     * @param iBackup
     * @param iRestoredCompany
     */
    private static void restoreBackup(String pFilename, SSBackup iBackup, SSSystemCompany iRestoredCompany) {
        SSInternalFrame.closeAllFrames();

        // Get the database directory
        // String iDirectory = SSDB.getInstance().getDirectory();

        // SSSystemCompany iCompany = SSDB.getInstance().getCompany(iRestoredCompany);
        // Test if the company exists in the database
        /* if(iCompany != null ){
         iRestoredCompany.setCurrent( iCompany.isCurrent() );

         // Delete the company
         SSDB.getInstance().deleteCompany(iCompany);
         } else {
         iRestoredCompany.setCurrent( false );
         } */

        // List<ArchiveFile> iFiles = SSBackupUtils.getFiles(pFilename, iDirectory);

        // Extract all files
        // SSBackupZip.extractFiles(pFilename, iFiles);

        // Add the company to the database
        // SSDB.getInstance().getSystemCompanies().add(iRestoredCompany);

        if (iRestoredCompany.isCurrent()) {// SSDB.getInstance().setCurrentCompany(iRestoredCompany);
        }
    }

    private static void printFiles(List<ArchiveFile> iFiles) {

        for (ArchiveFile iFile: iFiles) {
            LOG.info(" " + iFile);
        }

    }

}
