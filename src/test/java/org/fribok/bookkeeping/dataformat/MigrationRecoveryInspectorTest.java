package org.fribok.bookkeeping.dataformat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MigrationRecoveryInspectorTest {

    @Test
    void reportsCleanDirectory(@TempDir Path data) throws Exception {
        assertThat(MigrationRecoveryInspector.inspect(data).kind())
                .isEqualTo(MigrationRecoveryInspector.RecoveryKind.CLEAN);
        MigrationRecoveryInspector.requireClean(data);
    }

    @Test
    void reportsActiveDatabaseWithSortedLeftovers(@TempDir Path data) throws Exception {
        Files.createDirectories(data.resolve("db"));
        Files.writeString(data.resolve("db/JFSDB.properties"), "version=2.5.0");
        Files.createDirectories(data.resolve(".bokfri-normalized-staging-z"));
        Files.createDirectories(data.resolve(".bokfri-normalized-staging-a"));
        Files.createDirectories(data.resolve("backups/bokfri-normalized-source-1"));

        MigrationRecoveryInspector.RecoveryState state =
                MigrationRecoveryInspector.inspect(data);
        assertThat(state.kind()).isEqualTo(
                MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_WITH_LEFTOVERS);
        assertThat(state.stagingDirectories()).extracting(path -> path.getFileName().toString())
                .containsExactly(".bokfri-normalized-staging-a", ".bokfri-normalized-staging-z");
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireClean(data))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("Unresolved normalized database migration state");
    }

    @Test
    void distinguishesRecoverableSourceFromStagingOnlyWhenActiveDatabaseIsMissing(
            @TempDir Path data) throws Exception {
        Files.createDirectories(data.resolve(".bokfri-normalized-staging-1"));
        assertThat(MigrationRecoveryInspector.inspect(data).kind()).isEqualTo(
                MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_MISSING_STAGING_ONLY);

        Files.createDirectories(data.resolve("backups/bokfri-normalized-source-1"));
        assertThat(MigrationRecoveryInspector.inspect(data).kind()).isEqualTo(
                MigrationRecoveryInspector.RecoveryKind.ACTIVE_DATABASE_MISSING_SOURCE_RETAINED);
    }

    @Test
    void ordinaryRuntimeDoesNotCreateAnEmptyDatabaseAfterInterruptedSwap(@TempDir Path data)
            throws Exception {
        Path retained = Files.createDirectories(data.resolve("backups/bokfri-normalized-source-1"));
        Path source = Files.writeString(retained.resolve("JFSDB.script"), "retained source");
        assertThatThrownBy(() -> org.fribok.bookkeeping.cli.BokfriRuntime.open(data))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("ACTIVE_DATABASE_MISSING_SOURCE_RETAINED");
        assertThat(data.resolve("db")).doesNotExist();
        assertThat(Files.readString(source)).isEqualTo("retained source");
    }

    @Test
    void ordinaryStartupAllowsRetainedSourceWithActiveCatalogButNoStaging(@TempDir Path data)
            throws Exception {
        Path active = Files.createDirectories(data.resolve("db"));
        Files.writeString(active.resolve("JFSDB.properties"), "version=2.5.0");
        Files.createDirectories(data.resolve("backups/bokfri-normalized-source-1"));
        MigrationRecoveryInspector.requireOpenable(data);
        Files.createDirectories(data.resolve(".bokfri-normalized-staging-1"));
        assertThatThrownBy(() -> MigrationRecoveryInspector.requireOpenable(data))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("ACTIVE_DATABASE_WITH_LEFTOVERS");
    }

    @Test
    void ignoresUnownedTemporaryDirectories(@TempDir Path data) throws Exception {
        Files.createDirectories(data.resolve(".hsqldb-2.5-staging-old"));
        Files.createDirectories(data.resolve(".bokfri-restore-old"));
        assertThat(MigrationRecoveryInspector.inspect(data).kind())
                .isEqualTo(MigrationRecoveryInspector.RecoveryKind.CLEAN);
    }
}
