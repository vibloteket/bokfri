package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormalizedActivationServiceTest {
    private static final Instant AT = Instant.parse("2026-09-26T15:00:00Z");

    @Test
    void activatesStagingWithBackupAndRetainedSource(@TempDir Path data) throws Exception {
        Files.createDirectories(data.resolve("db"));
        writeCatalog(data.resolve("db"), "legacy-data");
        Path staging = data.resolve(".bokfri-normalized-staging-x");
        Files.createDirectories(staging.resolve("db"));
        writeCatalog(staging.resolve("db"), "normalized-data");

        NormalizedActivationService.ActivationResult result =
                new NormalizedActivationService(Clock.fixed(AT, ZoneOffset.UTC)).activate(data, staging);

        assertThat(Files.readString(data.resolve("db/JFSDB.script"))).isEqualTo("normalized-data");
        assertThat(Files.readString(result.retainedSource().resolve("JFSDB.script")))
                .isEqualTo("legacy-data");
        try (ZipFile zip = new ZipFile(result.rollbackArchive().toFile())) {
            assertThat(zip.getEntry("JFSDB.properties")).isNotNull();
            assertThat(zip.getEntry("JFSDB.script")).isNotNull();
        }
        assertThat(staging).doesNotExist();
        assertThat(result.activatedAt()).isEqualTo(AT);
        assertThat(MigrationRecoveryInspector.inspect(data).kind())
                .isEqualTo(MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_WITH_LEFTOVERS);
    }

    @Test
    void rejectsMissingCatalogsAndForeignStaging(@TempDir Path data) throws Exception {
        NormalizedActivationService service =
                new NormalizedActivationService(Clock.fixed(AT, ZoneOffset.UTC));
        Path staging = data.resolve(".bokfri-normalized-staging-x");
        Files.createDirectories(staging.resolve("db"));
        writeCatalog(staging.resolve("db"), "normalized-data");

        assertThatThrownBy(() -> service.activate(data, staging))
                .isInstanceOf(java.io.IOException.class).hasMessageContaining("Active");

        Files.createDirectories(data.resolve("db"));
        writeCatalog(data.resolve("db"), "legacy-data");
        Path outside = Files.createTempDirectory("outside");
        Files.createDirectories(outside.resolve("db"));
        writeCatalog(outside.resolve("db"), "normalized-data");
        assertThatThrownBy(() -> service.activate(data, outside))
                .isInstanceOf(java.io.IOException.class).hasMessageContaining("inside");
        assertThat(Files.readString(data.resolve("db/JFSDB.script"))).isEqualTo("legacy-data");
    }

    @Test
    void failedVerificationKeepsActiveCatalogAndRollbackEvidence(@TempDir Path data) throws Exception {
        Path active = Files.createDirectories(data.resolve("db"));
        writeCatalog(active, "legacy-data");
        Path staging = Files.createDirectories(data.resolve(".bokfri-normalized-staging-x"));
        writeCatalog(Files.createDirectory(staging.resolve("db")), "normalized-data");
        var failure = new java.io.IOException("fingerprint mismatch");
        var service = new NormalizedActivationService(Clock.fixed(AT, ZoneOffset.UTC));
        assertThatThrownBy(() -> service.activate(data, staging, () -> {
            assertThat(Files.readString(active.resolve("JFSDB.script"))).isEqualTo("normalized-data");
            assertThat(staging).isDirectory();
            throw failure;
        })).isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("Activated catalog verification failed").hasCause(failure);

        var state = MigrationRecoveryInspector.inspect(data);
        assertThat(state.stagingDirectories()).containsExactly(staging);
        assertThat(state.retainedSourceDirectories()).hasSize(1);
        assertThat(Files.readString(active.resolve("JFSDB.script"))).isEqualTo("normalized-data");
        assertThat(Files.readString(state.retainedSourceDirectories().getFirst().resolve("JFSDB.script")))
                .isEqualTo("legacy-data");
        assertThat(data.resolve("backups/bokfri-before-normalized-20260926-150000-000.zip")).isRegularFile();
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireClean(data))
                .hasMessageContaining("ACTIVE_DATABASE_WITH_LEFTOVERS");
    }

    @Test
    void failedSwapRestoresOriginalBytes(@TempDir Path data) throws Exception {
        verifyFailedSwap(data, false);
    }

    @Test
    void failedRollbackPreservesBothErrorsAndRecoveryArtifacts(@TempDir Path data) throws Exception {
        verifyFailedSwap(data, true);
    }

    private static void verifyFailedSwap(Path data, boolean rollbackFails) throws Exception {
        Path active = Files.createDirectories(data.resolve("db"));
        writeCatalog(active, "legacy-data");
        Map<String, byte[]> source = Map.of(
                "JFSDB.properties", Files.readAllBytes(active.resolve("JFSDB.properties")),
                "JFSDB.script", Files.readAllBytes(active.resolve("JFSDB.script")),
                "JFSDB.data", Files.readAllBytes(active.resolve("JFSDB.data")));
        Path staging = Files.createDirectories(data.resolve(".bokfri-normalized-staging-x/db"));
        writeCatalog(staging, "normalized-data");
        Path backups = data.resolve("backups");
        Path retained = backups.resolve("bokfri-normalized-source-20260926-150000-000");
        var swapError = new IOException("staging move failed");
        var rollbackError = new IOException("source restore failed");
        var service = new NormalizedActivationService(Clock.fixed(AT, ZoneOffset.UTC), (from, to) -> {
            if (from.equals(staging)) {
                assertThat(active).doesNotExist();
                assertThat(retained.resolve("JFSDB.script")).isRegularFile();
                throw swapError;
            }
            if (from.equals(retained) && rollbackFails) throw rollbackError;
            Files.move(from, to);
        });

        assertThatThrownBy(() -> service.activate(data, staging.getParent()))
                .isSameAs(swapError);
        if (rollbackFails) {
            assertThat(swapError.getSuppressed()).containsExactly(rollbackError);
            assertThat(active).doesNotExist();
        } else {
            assertThat(swapError.getSuppressed()).isEmpty();
            assertThat(retained).doesNotExist();
        }
        assertThat(Files.readString(staging.resolve("JFSDB.script"))).isEqualTo("normalized-data");
        assertThat(MigrationRecoveryInspector.inspect(data).kind()).isEqualTo(rollbackFails
                ? MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_MISSING_SOURCE_RETAINED
                : MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_WITH_LEFTOVERS);
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireClean(data))
                .isInstanceOf(IOException.class).hasMessageContaining("Unresolved");
        try (ZipFile zip = new ZipFile(backups.resolve("bokfri-before-normalized-20260926-150000-000.zip").toFile())) {
            for (var entry : source.entrySet()) {
                assertThat(Files.readAllBytes((rollbackFails ? retained : active).resolve(entry.getKey())))
                        .isEqualTo(entry.getValue());
                try (var input = zip.getInputStream(zip.getEntry(entry.getKey()))) {
                    assertThat(input.readAllBytes()).isEqualTo(entry.getValue());
                }
            }
        }
    }

    private static void writeCatalog(Path dir, String marker) throws Exception {
        Files.writeString(dir.resolve("JFSDB.properties"), "version=2.5.0");
        Files.writeString(dir.resolve("JFSDB.script"), marker);
        Files.writeString(dir.resolve("JFSDB.data"), marker + "-data");
    }
}
