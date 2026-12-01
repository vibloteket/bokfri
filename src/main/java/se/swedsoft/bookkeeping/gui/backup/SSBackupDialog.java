package se.swedsoft.bookkeeping.gui.backup;


import se.swedsoft.bookkeeping.data.backup.SSBackup;
import se.swedsoft.bookkeeping.data.backup.SSBackupDatabase;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupFactory;

import javax.swing.*;
import java.io.File;
import java.io.IOException;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSUnexpectedErrorDialog;
import se.swedsoft.bookkeeping.gui.util.SSBundle;


/**
 * Show the backup dialog.
 * 2006
 * @author Andreas Lago
 * @version $Id$
 */
public class SSBackupDialog {
    private final JFrame parent;
    private final JFileChooser fileChooser;
    private final SSBackupDatabase backupDatabase;

    /**
     * Creates a new instance.
     * @param parent the parent of the dialog
     * @param fileChooser the file chooser object to use
     * @param backupDatabase the backup database instance
     */
    public SSBackupDialog(JFrame parent, JFileChooser fileChooser,
            SSBackupDatabase backupDatabase) {
        this.parent = parent;
        this.fileChooser = fileChooser;
        this.backupDatabase = backupDatabase;
    }

    /**
     * Show the dialog and run the backup.
     * @return true on success, false on error or if the user cancelled the action
     */
    public boolean show() {
        String defaultFileName = SSBackupFactory.getDefaultFileName();

        fileChooser.setSelectedFile(new File(defaultFileName));

        int result = fileChooser.showSaveDialog(parent);

        if (result == JFileChooser.APPROVE_OPTION) {
            String filename = fileChooser.getSelectedFile().getAbsolutePath();
            SSBackup backup;
            try {
                backup = SSBackupFactory.createBackup(filename);
            } catch (IOException exception) {
                SSUnexpectedErrorDialog.showDialog(parent,
                        SSBundle.getBundle().getString("backup.error.title"),
                        SSBundle.getBundle().getString("backup.error.message"), exception);
                return false;
            }

            backupDatabase.add(backup);
            backupDatabase.notifyUpdated();
            return true;
        }
        return false;
    }
}
