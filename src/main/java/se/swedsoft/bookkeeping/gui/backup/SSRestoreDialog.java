package se.swedsoft.bookkeeping.gui.backup;

import java.io.IOException;
import java.sql.SQLException;
import javax.swing.JFrame;
import javax.swing.JOptionPane;

import se.swedsoft.bookkeeping.data.backup.util.SSBackupFactory;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSUnexpectedErrorDialog;

/** Confirmation and outcome dialogs for a full database restore. */
final class SSRestoreDialog {
    private SSRestoreDialog() {}

    /** Returns true only after a successful restore and dismissal of its receipt. */
    static boolean show(JFrame parent, String filename) {
        var bundle = SSBundle.getBundle();
        String restore = bundle.getString("backupframe.restore.confirm.action");
        String cancel = bundle.getString("backupframe.restore.confirm.cancel");
        int choice = JOptionPane.showOptionDialog(parent, bundle.getString("backupframe.restore.confirm.message"),
                bundle.getString("backupframe.restore.confirm.title"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE, null, new Object[]{restore, cancel}, cancel);
        if (choice != JOptionPane.OK_OPTION) {
            return false;
        }

        try {
            SSBackupFactory.restoreBackup(filename);
        } catch (IOException | SQLException | RuntimeException exception) {
            SSUnexpectedErrorDialog.showDialog(parent, bundle.getString("backupframe.restore.error.title"),
                    bundle.getString("backupframe.restore.error.message"), exception);
            return false;
        }
        JOptionPane.showMessageDialog(parent, bundle.getString("backupframe.restore.success.message"),
                bundle.getString("backupframe.restore.success.title"), JOptionPane.INFORMATION_MESSAGE);
        return true;
    }
}
