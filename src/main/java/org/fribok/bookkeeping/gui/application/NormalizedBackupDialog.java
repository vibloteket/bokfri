package org.fribok.bookkeeping.gui.application;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;

/** A backup or restore-to-copy operation; never switches the active catalog. */
final class NormalizedBackupDialog extends JDialog {
    NormalizedBackupDialog(JFrame frame, NormalizedApplicationOwner owner, boolean restore) {
        super(frame, text(restore ? "restore" : "backup"), true);
        setName("normalized-backup-dialog");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var archive = new JTextField(32);
        var target = new JTextField(32);
        var confirm = new JButton(text(restore ? "restore" : "backup"));
        var status = new JTextArea(3, 42);
        archive.setName("backup-archive");
        target.setName("backup-target");
        confirm.setName("backup-confirm");
        status.setName("backup-status");
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setEditable(false);
        status.setText(text(restore ? "restoreHelp" : "backupHelp"));
        var fields = new JPanel(new GridLayout(0, 2, 6, 6));
        fields.add(new JLabel(text("archive")));
        fields.add(archive);
        if (restore) {
            fields.add(new JLabel(text("target")));
            fields.add(target);
        }
        add(fields, BorderLayout.NORTH);
        add(new JScrollPane(status));
        add(confirm, BorderLayout.SOUTH);
        confirm.addActionListener(event -> {
            final Path file, directory;
            try {
                file = path(archive);
                directory = restore ? path(target) : null;
            } catch (IllegalArgumentException failure) {
                status.setText(text("invalid"));
                return;
            }
            confirm.setEnabled(false);
            archive.setEnabled(false);
            target.setEnabled(false);
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
            status.setText(text("working"));
            new SwingWorker<Path, Void>() {
                @Override protected Path doInBackground() throws Exception {
                    return restore ? owner.restoreCopy(file, directory) : owner.backup(file);
                }

                @Override protected void done() {
                    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                    try {
                        status.setText(text("done") + " " + get());
                    } catch (InterruptedException failure) {
                        Thread.currentThread().interrupt();
                        status.setText(text("interrupted"));
                    } catch (ExecutionException failure) {
                        status.setText(text("failed") + " " + failure.getCause().getMessage());
                    }
                }
            }.execute();
        });
        pack();
        setLocationRelativeTo(frame);
    }

    private static Path path(JTextField field) {
        if (field.getText().isBlank()) throw new InvalidPathException("", "Empty path");
        Path result = Path.of(field.getText());
        if (!result.isAbsolute()) throw new InvalidPathException(result.toString(), "Absolute path required");
        return result;
    }

    static String text(String key) {
        return SSBundle.getBundle().getString("normalized.backup." + key);
    }
}
