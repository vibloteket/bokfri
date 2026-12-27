package org.fribok.bookkeeping.service.backup;

import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.backup.SSBackup;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupFactory;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupType;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupZip;
import se.swedsoft.bookkeeping.data.system.SSDB;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/** Real HSQLDB file databases, not fabricated properties/script files. */
public class LiveDatabaseBackupServiceTest {
    @TempDir Path temporary;
    private Connection connection;
    private Path source;
    private Path output;

    @BeforeEach public void openDatabase() throws Exception {
        source = Files.createDirectory(temporary.resolve("source")).resolve("JFSDB");
        output = temporary.resolve("backup.zip");
        connection = open(source);
        execute("CREATE CACHED TABLE BOOKKEEPING(ID INTEGER PRIMARY KEY, DESCRIPTION VARCHAR(200))");
        execute("CREATE MEMORY TABLE SETTINGS(NAME VARCHAR(100))");
        execute("CREATE CACHED TABLE DOCUMENTS(ID INTEGER PRIMARY KEY, CONTENT BLOB)");
        execute("INSERT INTO BOOKKEEPING VALUES(1, 'Before checkpoint')");
        execute("INSERT INTO SETTINGS VALUES('Swedish company åäö')");
        execute("CHECKPOINT");
        connection.setAutoCommit(false);
    }

    @AfterEach public void closeDatabase() throws Exception {
        if (connection != null && !connection.isClosed()) {
            execute("SHUTDOWN");
            connection.close();
        }
    }

    @Test public void missingOptionalBackupFileStillProducesRestorableArchive() throws Exception {
        assertFalse(Files.exists(Path.of(source + ".backup")),
                "Reproduce #264 with a genuine live HSQLDB database");
        new LiveDatabaseBackupService(connection).create(output);
        assertArchiveComplete(output);
        assertRestored(output, 1, false);
        assertFalse(connection.isClosed());
        assertEquals(1, rowCount(connection));
    }

    @Test public void committedChangesSinceCheckpointAndLobsSurviveRestore() throws Exception {
        addCommittedData();
        assertTrue(Files.exists(Path.of(source + ".log")));
        new LiveDatabaseBackupService(connection).create(output);
        assertArchiveComplete(output);
        assertRestored(output, 2, true);
        // Backup must leave the source usable for subsequent accounting writes.
        execute("INSERT INTO BOOKKEEPING VALUES(3, 'After backup')");
        connection.commit();
        assertEquals(3, rowCount(connection));
    }

    @Test public void repeatedBackupsCaptureNewCommittedStateAndReplaceOnlyCompletedArchive() throws Exception {
        LiveDatabaseBackupService service = new LiveDatabaseBackupService(connection);
        service.create(output);
        Path first = temporary.resolve("first.zip");
        Files.copy(output, first);
        addCommittedData();
        service.create(output);
        assertRestored(first, 1, false);
        assertRestored(output, 2, true);
        assertNoPartialArchives();
    }

    @Test public void uncommittedTransactionIsNeitherPublishedNorCommittedByBackup() throws Exception {
        execute("INSERT INTO BOOKKEEPING VALUES(2, 'Not committed')");
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(output));
        assertFalse(Files.exists(output));
        assertEquals(2, rowCount(connection));
        connection.rollback();
        assertEquals(1, rowCount(connection));
    }

    @Test public void memoryOnlyDatabaseNeedsNoDataBackupLogOrLobFiles() throws Exception {
        Path base = temporary.resolve("memory-only/JFSDB");
        Files.createDirectories(base.getParent());
        try (Connection database = open(base)) {
            try (Statement statement = database.createStatement()) {
                statement.execute("CREATE MEMORY TABLE ONLY_MEMORY(ID INTEGER)");
                statement.execute("INSERT INTO ONLY_MEMORY VALUES(42)");
            }
            new LiveDatabaseBackupService(database).create(output);
            assertArchiveComplete(output);
            Path restored = Files.createTempDirectory(temporary, "memory-restored-");
            new BackupService(temporary).restore(output, restored, false, true);
            try (Connection reopened = open(restored.resolve("db/JFSDB"));
                    Statement statement = reopened.createStatement()) {
                try (ResultSet result = statement.executeQuery("SELECT ID FROM ONLY_MEMORY")) {
                    assertTrue(result.next());
                    assertEquals(42, result.getInt(1));
                }
                statement.execute("SHUTDOWN");
            }
            try (Statement statement = database.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    @Test public void guiFactoryUsesSnapshotAndReturnsMatchingArchiveMetadata() throws Exception {
        addCommittedData();
        SSDB database = SSDB.getInstance();
        Field field = SSDB.class.getDeclaredField("iConnection");
        field.setAccessible(true);
        Object previous = field.get(database);
        try {
            field.set(database, connection);
            SSBackup backup = SSBackupFactory.createBackup(output.toString());
            BackupVerification verification = new BackupService(temporary).verify(output);
            assertEquals(output.toString(), backup.getFilename());
            assertEquals(SSBackupType.FULL, backup.getType());
            assertEquals(verification.createdAt(), backup.getLocalDateTime());
            assertRestored(output, 2, true);
        } finally {
            field.set(database, previous);
        }
    }

    @Test public void liveSnapshotOfCurrentDesktopFormatKeepsLegacyMetadata() throws Exception {
        DataFormatManager.recordVersion(connection, DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION);
        new LiveDatabaseBackupService(connection).create(output);
        var verification = new BackupService(temporary).verify(output);
        assertEquals(DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION, verification.dataFormatVersion());
        assertTrue(verification.entries().contains("backup.info"));
        assertRestored(output, 1, false);
    }

    @Test public void normalizedSnapshotUsesItsOwnFormatAndRestoresCommittedData() throws Exception {
        var migrations = NormalizedSchemaMigrations.load();
        new SchemaMigrationRunner(java.time.Clock.systemUTC()).migrate(connection, migrations);
        DataFormatManager.recordVersion(connection, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
        addCommittedData();
        new LiveDatabaseBackupService(connection).create(output);

        var service = new BackupService(temporary);
        var verification = service.verify(output);
        assertEquals(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION, verification.dataFormatVersion());
        assertTrue(verification.entries().contains("manifest.json"));
        assertFalse(verification.entries().contains("backup.info"));
        assertRestored(output, 2, true);
        byte[] archive = Files.readAllBytes(output);
        Path target = temporary.resolve("normalized-copy");
        var copy = service.restoreNormalizedCopy(output, target);
        assertTrue(copy.committed());
        assertFalse(copy.replacesExistingDatabase());
        try (Connection reopened = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + target.resolve("db/JFSDB") + ";ifexists=true;shutdown=true", "SA", "")) {
            assertEquals(DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION, DataFormatManager.detect(reopened));
            assertContents(reopened, 2, true);
        }
        assertThrows(java.nio.file.FileAlreadyExistsException.class,
                () -> service.restoreNormalizedCopy(output, target));
        assertArrayEquals(archive, Files.readAllBytes(output));
        assertFalse(connection.isClosed());
        assertEquals(2, rowCount(connection));
    }

    @Test public void normalizedRestoreRejectsIncompleteCatalogBeforePublishingCopy() throws Exception {
        DataFormatManager.recordVersion(connection, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION);
        new LiveDatabaseBackupService(connection).create(output);
        Path target = temporary.resolve("incomplete-copy");
        assertThrows(IOException.class, () -> new BackupService(temporary).restoreNormalizedCopy(output, target));
        assertFalse(Files.exists(target));
        try (var files = Files.list(temporary)) {
            assertFalse(files.anyMatch(file -> file.getFileName().toString().startsWith(".bokfri-restore-")));
        }
        assertEquals(1, rowCount(connection));
    }

    @Test public void unsupportedLiveFormatLeavesExistingArchiveUntouched() throws Exception {
        new LiveDatabaseBackupService(connection).create(output);
        byte[] before = Files.readAllBytes(output);
        DataFormatManager.recordVersion(connection, DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION + 1);
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(output));
        assertArrayEquals(before, Files.readAllBytes(output));
    }

    @Test public void failedSnapshotPreservesExistingBackupByteForByte() throws Exception {
        new LiveDatabaseBackupService(connection).create(output);
        byte[] before = Files.readAllBytes(output);
        execute("SHUTDOWN");
        connection.close();
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(output));
        assertArrayEquals(before, Files.readAllBytes(output));
        assertRestored(output, 1, false);
        assertNoPartialArchives();
    }

    @Test public void failedSnapshotDoesNotPublishNewFile() throws Exception {
        execute("SHUTDOWN");
        connection.close();
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(output));
        assertFalse(Files.exists(output));
        assertNoPartialArchives();
    }

    @Test public void outputDirectoryIsNotReplacedAndDatabaseRemainsUsable() throws Exception {
        Files.createDirectory(output);
        Path sentinel = output.resolve("keep.txt");
        Files.writeString(sentinel, "existing data");
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(output));
        assertEquals("existing data", Files.readString(sentinel));
        assertEquals(1, rowCount(connection));
        assertNoPartialArchives();
    }

    @Test public void unwritableDestinationStructureDoesNotPublishOrDamageDatabase() throws Exception {
        Path parentFile = temporary.resolve("not-a-directory");
        Files.writeString(parentFile, "keep");
        Path target = parentFile.resolve("backup.zip");
        assertThrows(IOException.class, () -> new LiveDatabaseBackupService(connection).create(target));
        assertEquals("keep", Files.readString(parentFile));
        assertEquals(1, rowCount(connection));
        assertNoPartialArchives();
    }

    @Test public void legacyGuiExtractorCanRestoreNewArchive() throws Exception {
        addCommittedData();
        new LiveDatabaseBackupService(connection).create(output);
        Path restored = Files.createDirectory(temporary.resolve("legacy-restore"));
        List<SSBackupZip.ArchiveFile> files = SSBackupZip.getFiles(output.toString()).stream()
                .filter(name -> name.startsWith("JFSDB."))
                .map(name -> new SSBackupZip.ArchiveFile(restored.resolve(name).toFile(), name))
                .toList();
        SSBackupZip.extractFiles(output.toString(), files);
        try (Connection reopened = open(restored.resolve("JFSDB"))) {
            assertContents(reopened, 2, true);
            try (Statement statement = reopened.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    @Test
    public void companyIdentitySurvivesActualFullBackupAndRestore() throws Exception {
        execute("CREATE TABLE tbl_company(id INTEGER PRIMARY KEY, company OTHER)");
        var company = new se.swedsoft.bookkeeping.data.SSNewCompany();
        company.setName("Identity backup");
        company.setSruReportChoices(java.util.Map.of("ink2/future/4010", "future-choice"));
        company.setLegalForm("future-company-form");
        company.setDeclarationType("ink3");
        company.setRoundingOff(true);
        company.setVatPeriod(3);
        try (var insert = connection.prepareStatement("INSERT INTO tbl_company VALUES(1,?)")) {
            insert.setObject(1, company);
            insert.executeUpdate();
        }
        connection.commit();
        new LiveDatabaseBackupService(connection).create(output);
        Path restored = Files.createTempDirectory(temporary, "identity-restore-");
        new BackupService(temporary).restore(output, restored, false, true);
        try (Connection reopened = open(restored.resolve("db/JFSDB"))) {
            try (var query = reopened.createStatement(); var rows = query.executeQuery("SELECT company FROM tbl_company")) {
                assertTrue(rows.next());
                var read = (se.swedsoft.bookkeeping.data.SSNewCompany) rows.getObject(1);
                assertEquals("future-company-form", read.getLegalForm());
                assertEquals("ink3", read.getDeclarationType());
                assertEquals("Identity backup", read.getName());
                assertEquals(company.getSruReportChoices(), read.getSruReportChoices());
                assertTrue(read.isRoundingOff());
                assertEquals(3, read.getVatPeriod());
            }
            try (var shutdown = reopened.createStatement()) { shutdown.execute("SHUTDOWN"); }
        }
    }

    private void addCommittedData() throws Exception {
        execute("INSERT INTO BOOKKEEPING VALUES(2, 'Committed after checkpoint åäö')");
        byte[] bytes = new byte[256 * 1024];
        for (int i = 0; i < bytes.length; i++) { bytes[i] = (byte) (i * 31); }
        try (var statement = connection.prepareStatement("INSERT INTO DOCUMENTS VALUES(1, ?)")) {
            statement.setBytes(1, bytes);
            statement.executeUpdate();
        }
        connection.commit();
    }

    private void assertArchiveComplete(Path archive) throws Exception {
        BackupVerification verification = new BackupService(temporary).verify(archive);
        assertTrue(verification.entries().containsAll(List.of("JFSDB.properties", "JFSDB.script", "backup.info")));
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                try (var input = zip.getInputStream(entry)) { crc.update(input.readAllBytes()); }
                assertEquals(entry.getCrc(), crc.getValue(), entry.getName());
            }
        }
    }

    private void assertRestored(Path archive, int rows, boolean lob) throws Exception {
        Path restored = Files.createTempDirectory(temporary, "restored-");
        new BackupService(temporary).restore(archive, restored, false, true);
        try (Connection reopened = open(restored.resolve("db/JFSDB"))) {
            assertContents(reopened, rows, lob);
            try (Statement statement = reopened.createStatement()) { statement.execute("SHUTDOWN"); }
        }
    }

    private void assertContents(Connection database, int rows, boolean lob) throws Exception {
        assertEquals(rows, rowCount(database));
        try (Statement statement = database.createStatement();
                ResultSet result = statement.executeQuery("SELECT NAME FROM SETTINGS")) {
            assertTrue(result.next());
            assertEquals("Swedish company åäö", result.getString(1));
        }
        if (lob) {
            try (Statement statement = database.createStatement();
                    ResultSet result = statement.executeQuery("SELECT CONTENT FROM DOCUMENTS")) {
                assertTrue(result.next());
                byte[] expected = new byte[256 * 1024];
                for (int i = 0; i < expected.length; i++) { expected[i] = (byte) (i * 31); }
                assertArrayEquals(expected, result.getBytes(1));
            }
        }
    }

    private int rowCount(Connection database) throws Exception {
        try (Statement statement = database.createStatement();
                ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM BOOKKEEPING")) {
            result.next();
            return result.getInt(1);
        }
    }

    private Connection open(Path base) throws Exception {
        return DriverManager.getConnection("jdbc:hsqldb:file:" + base, "SA", "");
    }

    private void execute(String sql) throws Exception {
        try (Statement statement = connection.createStatement()) { statement.execute(sql); }
    }

    private void assertNoPartialArchives() throws IOException {
        try (var files = Files.list(temporary)) {
            assertFalse(files.anyMatch(path -> path.getFileName().toString().startsWith(".bokfri-backup-")));
        }
    }
}
