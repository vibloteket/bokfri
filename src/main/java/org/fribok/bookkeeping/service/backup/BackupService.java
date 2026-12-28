package org.fribok.bookkeeping.service.backup;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.fribok.bookkeeping.app.Version;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.slf4j.LoggerFactory;
import se.swedsoft.bookkeeping.data.backup.SSBackup;
import se.swedsoft.bookkeeping.data.backup.util.SSBackupType;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Creates, lists, and verifies full Bokfri database backups. */
public final class BackupService {
    private static final String INFO_ENTRY = "backup.info";
    private static final String MANIFEST_ENTRY = "manifest.json";
    private static final String HISTORY_FILE = "backup.history.cli";
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());
    private static final List<String> DATABASE_SUFFIXES = List.of(
            ".properties", ".script", ".data", ".backup", ".log", ".lobs");

    private final Path dataDirectory;

    public BackupService(Path dataDirectory) {
        this.dataDirectory = dataDirectory.toAbsolutePath().normalize();
    }

    public BackupDetails create(Path output, boolean overwrite) throws IOException {
        return create(output, overwrite, DataFormatManager.SERIALIZED_DATA_FORMAT_VERSION);
    }

    /** Creates a backup carrying the supplied, already detected database format version. */
    public BackupDetails create(Path output, boolean overwrite, int dataFormatVersion) throws IOException {
        return createFrom(dataDirectory.resolve("db"), output, overwrite, dataFormatVersion);
    }

    /** Publishes files from a detached engine snapshot and keeps history in this service's data root. */
    BackupDetails createFrom(Path databaseDirectory, Path output, boolean overwrite, int dataFormatVersion)
            throws IOException {
        Path target = output.toAbsolutePath().normalize();
        if (Files.exists(target) && !overwrite) {
            throw new FileAlreadyExistsException(target.toString());
        }
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }

        Path temporary = Files.createTempFile(target.getParent(), ".bokfri-backup-", ".zip");
        LocalDateTime createdAt = LocalDateTime.now();
        try {
            writeArchive(databaseDirectory, temporary, target, createdAt, dataFormatVersion);
            moveIntoPlace(temporary, target, overwrite);
        } finally {
            Files.deleteIfExists(temporary);
        }

        BackupDetails details = new BackupDetails(target, createdAt, Files.size(target), true);
        appendHistory(details);
        return details;
    }

    public BackupVerification verify(Path input) throws IOException {
        return verify(input, false);
    }

    /** Checks archive entries and format-3 metadata without opening JDBC or reading Java objects. */
    public BackupVerification verifyNormalized(Path input) throws IOException {
        return verify(input, true);
    }

    private BackupVerification verify(Path input, boolean normalizedOnly) throws IOException {
        Path archive = input.toAbsolutePath().normalize();
        if (!Files.isRegularFile(archive)) {
            throw new IOException("Backup file does not exist: " + archive);
        }

        Set<String> entries = new HashSet<>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            var enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                ZipEntry entry = enumeration.nextElement();
                if (entry.isDirectory() || !entries.add(entry.getName())) {
                    throw new IOException("Invalid or duplicate backup entry: " + entry.getName());
                }
                try (InputStream stream = zip.getInputStream(entry)) {
                    stream.transferTo(OutputStream.nullOutputStream());
                }
            }
            BackupManifest manifest = null;
            ZipEntry manifestEntry = zip.getEntry(MANIFEST_ENTRY);
            if (manifestEntry != null) {
                try (InputStream stream = zip.getInputStream(manifestEntry)) {
                    manifest = JSON.readValue(stream, BackupManifest.class);
                }
                if (!BackupManifest.FORMAT.equals(manifest.format())
                        || manifest.backupFormatVersion() != BackupManifest.CURRENT_BACKUP_FORMAT_VERSION) {
                    throw new IOException("Unsupported backup manifest format");
                }
                if (manifest.dataFormatVersion() < 1) {
                    throw new IOException("Invalid backup data format version: "
                            + manifest.dataFormatVersion());
                }
            }

            boolean normalized = manifest != null && isNormalized(manifest.dataFormatVersion());
            if (normalizedOnly && !normalized) {
                throw new IOException("A format-3 backup is required; restore historical backups through migration");
            }
            LocalDateTime createdAt;
            if (normalized) {
                if (entries.contains(INFO_ENTRY) || manifest.createdAt() == null) {
                    throw new IOException("Invalid normalized backup metadata");
                }
                createdAt = manifest.createdAt();
            } else {
                createdAt = readLegacyMetadata(zip);
            }

            if (!entries.contains("JFSDB.properties") || !entries.contains("JFSDB.script")) {
                throw new IOException("Backup database files are incomplete");
            }
            return new BackupVerification(archive, createdAt, Files.size(archive),
                    entries.stream().sorted().toList(),
                    manifest == null ? null : manifest.backupFormatVersion(),
                    manifest == null ? DataFormatManager.LEGACY_DATA_FORMAT_VERSION
                            : manifest.dataFormatVersion(),
                    manifest == null ? null : manifest.applicationVersion());
        }
    }

    private static LocalDateTime readLegacyMetadata(ZipFile zip) throws IOException {
        ZipEntry info = zip.getEntry(INFO_ENTRY);
        if (info == null) {
            throw new IOException("Backup metadata is missing");
        }
        try (ObjectInputStream stream = new ObjectInputStream(
                new BufferedInputStream(zip.getInputStream(info)))) {
            Object value = stream.readObject();
            if (!(value instanceof SSBackup backup) || backup.getType() != SSBackupType.FULL) {
                throw new IOException("Backup metadata is invalid");
            }
            return backup.getLocalDateTime();
        } catch (ClassNotFoundException exception) {
            throw new IOException("Backup metadata cannot be read", exception);
        }
    }

    private static boolean isNormalized(int format) {
        return format == DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION;
    }

    public BackupRestorePlan restore(Path input, Path targetDataDirectory,
            boolean overwrite, boolean commit) throws IOException {
        return restore(input, targetDataDirectory, overwrite, commit, () -> {});
    }

    /**
     * Restores a format-3 archive to a separate, new data directory. Never reads serialized
     * backup metadata or replaces an existing directory, even an empty one.
     */
    public BackupRestorePlan restoreNormalizedCopy(Path input, Path targetDataDirectory) throws IOException {
        return restoreNormalizedCopy(input, targetDataDirectory, true);
    }

    /** Previews the archive and destination, or validates the staged catalog and restores it on commit. */
    public BackupRestorePlan restoreNormalizedCopy(Path input, Path targetDataDirectory, boolean commit)
            throws IOException {
        var verification = verifyNormalized(input);
        Path target = targetDataDirectory.toAbsolutePath().normalize();
        if (Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        List<String> databaseFiles = databaseFiles(verification);
        for (String name : databaseFiles) {
            if (!DATABASE_SUFFIXES.contains(name.substring("JFSDB".length()))) {
                throw new IOException("Unexpected normalized backup database entry: " + name);
            }
        }
        if (!commit) {
            return new BackupRestorePlan(verification.path(), target, verification.createdAt(),
                    databaseFiles, false, false);
        }
        Path staging = Files.createTempDirectory(target.getParent(), ".bokfri-restore-");
        try {
            Path database = Files.createDirectory(staging.resolve("db"));
            extractDatabaseFiles(verification.path(), database, databaseFiles);
            validateNormalized(database);
            // Claim the destination only after validation, without racing a check-then-rename
            // against another restore creating the same directory.
            Files.createDirectory(target);
            try {
                Files.move(database, target.resolve("db"));
            } catch (IOException failure) {
                try {
                    Files.delete(target); // Never recursively delete a destination on failure.
                } catch (IOException cleanup) {
                    failure.addSuppressed(cleanup);
                }
                throw failure;
            }
        } catch (IOException | RuntimeException failure) {
            try {
                deleteTree(staging);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        try {
            deleteTree(staging);
        } catch (IOException cleanup) {
            LoggerFactory.getLogger(BackupService.class)
                    .warn("Restore copy completed, but could not clean up {}", staging, cleanup);
        }
        return new BackupRestorePlan(verification.path(), target, verification.createdAt(),
                databaseFiles, false, true);
    }

    private static List<String> databaseFiles(BackupVerification verification) {
        return verification.entries().stream().filter(entry -> entry.startsWith("JFSDB.")).sorted().toList();
    }

    /**
     * Restores the backup, retaining the old files until the caller has checked the replacement.
     * The check must release any database handles before throwing.
     */
    public BackupRestorePlan restore(Path input, Path targetDataDirectory,
            boolean overwrite, boolean commit, RestoreCheck check) throws IOException {
        BackupVerification verification = verify(input);
        if (verification.dataFormatVersion() > DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
            throw new IOException("Backup data format " + verification.dataFormatVersion()
                    + " is newer than supported format "
                    + DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION
                    + ". Install a newer version of Bokfri.");
        }
        Path target = targetDataDirectory.toAbsolutePath().normalize();
        Path databaseDirectory = target.resolve("db");
        List<String> databaseFiles = databaseFiles(verification);
        boolean replacesExisting = DATABASE_SUFFIXES.stream()
                .map(suffix -> databaseDirectory.resolve("JFSDB" + suffix))
                .anyMatch(Files::exists);
        if (replacesExisting && !overwrite) {
            throw new FileAlreadyExistsException(
                    databaseDirectory.resolve("JFSDB.properties").toString());
        }
        BackupRestorePlan plan = new BackupRestorePlan(verification.path(), target,
                verification.createdAt(), databaseFiles, replacesExisting, commit);
        if (!commit) {
            return plan;
        }

        Files.createDirectories(target);
        Path staging = Files.createTempDirectory(target, ".bokfri-restore-");
        Path stagedDatabase = staging.resolve("db");
        Path previousDatabase = staging.resolve("previous-db");
        boolean previousMoved = false;
        boolean restoredMoved = false;
        try {
            Files.createDirectories(stagedDatabase);
            extractDatabaseFiles(verification.path(), stagedDatabase, databaseFiles);
            if (isNormalized(verification.dataFormatVersion())) {
                validateNormalized(stagedDatabase);
            }
            if (Files.exists(databaseDirectory)) {
                Files.move(databaseDirectory, previousDatabase);
                previousMoved = true;
            }
            Files.move(stagedDatabase, databaseDirectory);
            restoredMoved = true;
            check.run();
        } catch (IOException | RuntimeException exception) {
            try {
                if (restoredMoved) {
                    deleteTree(databaseDirectory);
                }
                if (previousMoved) {
                    Files.move(previousDatabase, databaseDirectory);
                }
            } catch (IOException rollbackException) {
                exception.addSuppressed(new IOException("Could not roll back restore; see " + staging,
                        rollbackException));
                // Do not remove the only copy of the previous database if rollback failed.
                throw exception;
            }
            try {
                deleteTree(staging);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
        try {
            deleteTree(staging);
        } catch (IOException cleanupException) {
            LoggerFactory.getLogger(BackupService.class)
                    .warn("Restore completed, but could not clean up {}", staging, cleanupException);
        }
        return plan;
    }

    /** Checks the installed files before the previous database is removed. */
    @FunctionalInterface
    public interface RestoreCheck {
        void run() throws IOException;
    }

    public List<BackupDetails> list() throws IOException {
        Path history = dataDirectory.resolve(HISTORY_FILE);
        if (!Files.exists(history)) {
            return List.of();
        }
        List<BackupDetails> backups = new ArrayList<>();
        for (String line : Files.readAllLines(history, StandardCharsets.UTF_8)) {
            String[] fields = line.split("\\t", 3);
            if (fields.length != 3) {
                continue;
            }
            try {
                LocalDateTime createdAt = LocalDateTime.parse(fields[0]);
                Path file = Path.of(new String(Base64.getDecoder().decode(fields[1]), StandardCharsets.UTF_8));
                long recordedSize = Long.parseLong(fields[2]);
                boolean exists = Files.isRegularFile(file);
                backups.add(new BackupDetails(file, createdAt,
                        exists ? Files.size(file) : recordedSize, exists));
            } catch (IllegalArgumentException ignored) {
                // Ignore damaged history rows; archive verification remains authoritative.
            }
        }
        backups.sort(Comparator.comparing(BackupDetails::createdAt).reversed());
        return List.copyOf(backups);
    }

    private void writeArchive(Path databaseDirectory, Path temporary, Path target, LocalDateTime createdAt,
            int dataFormatVersion) throws IOException {
        Path database = databaseDirectory.resolve("JFSDB");
        List<Path> files = DATABASE_SUFFIXES.stream().map(suffix -> Path.of(database + suffix))
                .filter(Files::isRegularFile).toList();
        if (files.stream().noneMatch(path -> path.getFileName().toString().equals("JFSDB.properties"))
                || files.stream().noneMatch(path -> path.getFileName().toString().equals("JFSDB.script"))) {
            throw new IOException("Bokfri database files are incomplete in " + database.getParent());
        }

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
            for (Path file : files) {
                add(zip, file, file.getFileName().toString());
            }
            if (!isNormalized(dataFormatVersion)) {
                writeLegacyMetadata(zip, target, createdAt);
            }
            zip.putNextEntry(new ZipEntry(MANIFEST_ENTRY));
            zip.write(JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(
                    new BackupManifest(BackupManifest.FORMAT,
                            BackupManifest.CURRENT_BACKUP_FORMAT_VERSION,
                            dataFormatVersion, Version.APP_VERSION, createdAt)));
            zip.closeEntry();
        }
    }

    private static void writeLegacyMetadata(ZipOutputStream zip, Path target,
            LocalDateTime createdAt) throws IOException {
        SSBackup metadata = new SSBackup(SSBackupType.FULL);
        metadata.setLocalDateTime(createdAt);
        metadata.setFilename(target.toString());
        Path info = Files.createTempFile("bokfri-backup-info-", ".bin");
        try {
            SSBackup.storeBackup(info.toFile(), metadata);
            add(zip, info, INFO_ENTRY);
        } finally {
            Files.deleteIfExists(info);
        }
    }

    private static void validateNormalized(Path databaseDirectory) throws IOException {
        String url = "jdbc:hsqldb:file:" + databaseDirectory.resolve("JFSDB") + ";ifexists=true;shutdown=true";
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            if (!isNormalized(DataFormatManager.detect(connection))) {
                throw new IOException("Backup manifest does not match the database format");
            }
            var migrations = NormalizedSchemaMigrations.load();
            if (new SchemaMigrationRunner(Clock.systemUTC()).validateInstalled(connection, migrations)
                    .size() != migrations.size()) {
                throw new IOException("Backup requires the complete current normalized schema");
            }
        } catch (SQLException failure) {
            throw new IOException("Could not validate normalized backup database", failure);
        }
    }

    private static void extractDatabaseFiles(Path archive, Path staging, List<String> names)
            throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (String name : names) {
                ZipEntry entry = zip.getEntry(name);
                if (entry == null || entry.isDirectory() || name.contains("/") || name.contains("\\")) {
                    throw new IOException("Invalid backup database entry: " + name);
                }
                Path output = staging.resolve(name).normalize();
                if (!output.getParent().equals(staging)) {
                    throw new IOException("Backup entry escapes restore directory: " + name);
                }
                try (InputStream stream = zip.getInputStream(entry)) {
                    Files.copy(stream, output);
                }
            }
        }
    }

    private static void add(ZipOutputStream zip, Path file, String name) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(file, zip);
        zip.closeEntry();
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException exception) {
                    throw new java.io.UncheckedIOException(exception);
                }
            });
        } catch (java.io.UncheckedIOException exception) {
            throw exception.getCause();
        }
    }

    private static void moveIntoPlace(Path source, Path target, boolean overwrite) throws IOException {
        if (overwrite) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        } else {
            Files.move(source, target);
        }
    }

    private void appendHistory(BackupDetails details) throws IOException {
        Files.createDirectories(dataDirectory);
        String encodedPath = Base64.getEncoder().encodeToString(
                details.path().toString().getBytes(StandardCharsets.UTF_8));
        String row = details.createdAt() + "\t" + encodedPath + "\t" + details.size() + System.lineSeparator();
        Files.writeString(dataDirectory.resolve(HISTORY_FILE), row, StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }
}
