package se.swedsoft.bookkeeping.gui.backup;

import org.fribok.bookkeeping.app.Path;
import org.fribok.bookkeeping.service.backup.BackupService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.backup.SSBackupDatabase;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupFactory;
import se.swedsoft.bookkeeping.data.system.SSDB;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Exercises the actual GUI orchestration, factory, database snapshot and history. */
@Tag("integration")
class SSBackupDialogIntegrationTest {
    private static final String ORIGINAL_SUBDIR = System.getProperty("bokfri.appSubdir");
    private static java.nio.file.Path historyDirectory;
    @TempDir java.nio.file.Path temporary;
    private Connection connection;
    private Object previousConnection;
    private Field connectionField;
    private SSBackupDatabase history;

    @BeforeEach void setup() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "Requires an actual display or Xvfb");
        if (historyDirectory == null) {
            System.setProperty("bokfri.appSubdir", "bokfri-backup-test-" + UUID.randomUUID());
            historyDirectory = Path.get(Path.USER_DATA).toPath();
            Files.createDirectories(historyDirectory);
        }
        history = SSBackupDatabase.getInstance();
        history.getBackups().clear();
        connection = DriverManager.getConnection("jdbc:hsqldb:file:" + temporary.resolve("JFSDB"), "sa", "");
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE CACHED TABLE SAVED_DATA(ID INTEGER)");
            statement.execute("INSERT INTO SAVED_DATA VALUES(42)");
        }
        connectionField = SSDB.class.getDeclaredField("iConnection");
        connectionField.setAccessible(true);
        previousConnection = connectionField.get(SSDB.getInstance());
        connectionField.set(SSDB.getInstance(), connection);
    }

    @AfterEach void cleanup() throws Exception {
        if (connectionField != null) {
            var active = (Connection) connectionField.get(SSDB.getInstance());
            try {
                if (active != null && active != connection && active != previousConnection && !active.isClosed()) {
                    SSDB.getInstance().shutdownForRestore();
                }
            } finally {
                connectionField.set(SSDB.getInstance(), previousConnection);
            }
        }
        if (connection != null && !connection.isClosed()) {
            try (var statement = connection.createStatement()) { statement.execute("SHUTDOWN"); }
            connection.close();
        }
    }

    @AfterAll static void cleanupHistory() throws Exception {
        if (historyDirectory != null) {
            try (var paths = Files.walk(historyDirectory)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) { Files.deleteIfExists(path); }
            }
        }
        if (ORIGINAL_SUBDIR == null) { System.clearProperty("bokfri.appSubdir"); }
        else { System.setProperty("bokfri.appSubdir", ORIGINAL_SUBDIR); }
    }

    @Test void successfulBackupReturnsTrueAndRecordsVerifiedRestorableArchive() throws Exception {
        var output = temporary.resolve("gui.zip");
        AtomicBoolean success = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> success.set(dialog(output.toFile(), JFileChooser.APPROVE_OPTION).show()));
        assertTrue(success.get());
        assertEquals(1, history.getBackups().size());
        assertEquals(output.toString(), history.getBackups().get(0).getFilename());
        new BackupService(temporary).verify(output);
        var restored = temporary.resolve("restored");
        new BackupService(temporary).restore(output, restored, false, true);
        try (var reopened = DriverManager.getConnection("jdbc:hsqldb:file:" + restored.resolve("db/JFSDB"), "sa", "");
                var statement = reopened.createStatement()) {
            try (var result = statement.executeQuery("SELECT ID FROM SAVED_DATA")) {
                assertTrue(result.next());
                assertEquals(42, result.getInt(1));
            }
            statement.execute("SHUTDOWN");
        }
    }

    @Test void failureShowsErrorReturnsFalseAndDoesNotRecordSuccessOrReplaceBackup() throws Exception {
        var output = temporary.resolve("previous.zip");
        byte[] previous = "existing backup must survive".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(output, previous);
        try (var statement = connection.createStatement()) { statement.execute("SHUTDOWN"); }
        connection.close();
        AtomicBoolean success = new AtomicBoolean(true);
        AtomicBoolean errorShown = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            Timer dismissError = new Timer(50, event -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()
                            && "Säkerhetskopieringen misslyckades".equals(dialog.getTitle())) {
                        errorShown.set(true);
                        dialog.dispose();
                    }
                }
            });
            dismissError.start();
            try { success.set(dialog(output.toFile(), JFileChooser.APPROVE_OPTION).show()); }
            finally { dismissError.stop(); }
        });
        assertTrue(errorShown.get());
        assertFalse(success.get());
        assertTrue(history.getBackups().isEmpty());
        assertArrayEquals(previous, Files.readAllBytes(output));
    }

    @Test void cancellationCreatesNeitherArchiveNorHistoryEntry() throws Exception {
        var output = temporary.resolve("cancelled.zip");
        AtomicBoolean success = new AtomicBoolean(true);
        SwingUtilities.invokeAndWait(() -> success.set(dialog(output.toFile(), JFileChooser.CANCEL_OPTION).show()));
        assertFalse(success.get());
        assertFalse(Files.exists(output));
        assertTrue(history.getBackups().isEmpty());
    }

    @Test void cancellingRestoreDoesNotReplaceAnyData() throws Exception {
        var backup = prepareRestore("cancel-restore.zip");
        assertEquals(List.of("Återställ hela databasen?"), runRestore(backup, false, false));
        assertEquals(99, liveData());
    }

    @Test void successfulRestoreAcknowledgesCompletionOnlyAfterOpeningTheRestoredDatabase() throws Exception {
        var backup = prepareRestore("restore.zip");
        assertEquals(List.of("Återställ hela databasen?", "Återställningen är klar"), runRestore(backup, true, true));
        assertEquals(42, liveData());
    }

    @Test void invalidArchiveShowsErrorWithoutReplacingCurrentData() throws Exception {
        prepareRestore("original.zip");
        var broken = Files.writeString(temporary.resolve("not-a-backup.zip"), "not a backup");
        assertEquals(List.of("Återställ hela databasen?", "Återställningen misslyckades"),
                runRestore(broken, true, false));
        assertEquals(99, liveData());
    }

    @Test void failureToOpenRestoredDatabaseShowsErrorAndReopensThePreviousDatabase() throws Exception {
        var backup = prepareRestore("valid.zip");
        var corruptSource = temporary.resolve("corrupt-source");
        new BackupService(temporary).restore(backup, corruptSource, false, true);
        Files.writeString(corruptSource.resolve("db/JFSDB.script"), "INVALID DATABASE SCRIPT\n");
        var corruptBackup = temporary.resolve("cannot-open.zip");
        new BackupService(corruptSource).create(corruptBackup, false);
        assertEquals(List.of("Återställ hela databasen?", "Återställningen misslyckades"),
                runRestore(corruptBackup, true, false));
        assertEquals(99, liveData());
    }

    private java.nio.file.Path prepareRestore(String filename) throws Exception {
        var backup = temporary.resolve(filename);
        SSBackupFactory.createBackup(backup.toString());
        new BackupService(temporary).restore(backup, historyDirectory, true, true);
        SSDB.getInstance().shutdownForRestore();
        SSDB.getInstance().loadLocalDatabase();
        try (var statement = ((Connection) connectionField.get(SSDB.getInstance())).createStatement()) {
            statement.executeUpdate("UPDATE SAVED_DATA SET ID=99");
            statement.getConnection().commit();
        }
        return backup;
    }

    private int liveData() throws Exception {
        var active = (Connection) connectionField.get(SSDB.getInstance());
        try (var statement = active.createStatement(); var rows = statement.executeQuery("SELECT ID FROM SAVED_DATA")) {
            assertTrue(rows.next());
            return rows.getInt(1);
        }
    }

    private static List<String> runRestore(java.nio.file.Path backup, boolean approve, boolean expectedSuccess)
            throws Exception {
        var titles = new ArrayList<String>();
        var restored = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            Timer answer = new Timer(50, event -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()) {
                        titles.add(dialog.getTitle());
                        if ("Återställ hela databasen?".equals(dialog.getTitle())) {
                            JButton button = findButton(dialog, approve ? "Återställ databasen" : "Avbryt");
                            if (button != null) {
                                button.doClick();
                            } else {
                                dialog.dispose();
                            }
                        } else {
                            dialog.dispose();
                        }
                    }
                }
            });
            answer.start();
            try {
                restored.set(SSRestoreDialog.show(null, backup.toString()));
            } finally {
                answer.stop();
            }
        });
        assertEquals(expectedSuccess, restored.get());
        return titles;
    }

    private static JButton findButton(java.awt.Container container, String text) {
        for (var component : container.getComponents()) {
            if (component instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
            if (component instanceof java.awt.Container nested) {
                JButton button = findButton(nested, text);
                if (button != null) {
                    return button;
                }
            }
        }
        return null;
    }

    private SSBackupDialog dialog(File output, int result) {
        JFileChooser chooser = new JFileChooser() {
            @Override public int showSaveDialog(java.awt.Component parent) {
                setSelectedFile(output);
                return result;
            }
        };
        return new SSBackupDialog(null, chooser, history);
    }
}
