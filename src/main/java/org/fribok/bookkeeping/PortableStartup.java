package org.fribok.bookkeeping;

import java.io.IOException;
import java.nio.file.Path;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;

import org.fribok.bookkeeping.app.PortableData;
import org.fribok.bookkeeping.service.backup.BackupService;

/** First-run choices for an unpacked Windows Portable copy. */
final class PortableStartup {
    private PortableStartup() {}

    static Startup prepare(Path data) throws IOException {
        if (PortableData.hasDatabase(data)) {
            return Startup.EXISTING;
        }
        String[] choices = {"Återställ säkerhetskopia…", "Börja från början", "Avbryt"};
        int choice = JOptionPane.showOptionDialog(null,
                "Ingen bokföringsdatabas finns i:\n" + data,
                "Första start – Bokfri Portable", JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
        if (choice == 1) {
            return Startup.NEW;
        }
        if (choice != 0) {
            return Startup.CANCELLED;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Välj en fullständig säkerhetskopia");
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) {
            return Startup.CANCELLED;
        }
        restore(chooser.getSelectedFile().toPath(), data);
        return Startup.EXISTING;
    }

    static void restore(Path archive, Path data) throws IOException {
        try {
            new BackupService(data).restore(archive, data, false, true);
        } catch (IOException exception) {
            throw new IOException("Kunde inte återställa säkerhetskopian till " + data
                    + "\n" + exception.getMessage(), exception);
        }
    }

    enum Startup { EXISTING, NEW, CANCELLED }
}
