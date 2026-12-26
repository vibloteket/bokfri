package org.fribok.bookkeeping.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PortableDataTest {
    @TempDir Path temp;

    @Test
    void dataIsRelativeToEachLauncherAndRequiresAnAbsoluteLocation() {
        Path root = temp.resolve("Moved bookkeeping");
        assertThat(PortableData.directory(root.resolve("Bokfri.exe").toString())).isEqualTo(root.resolve("data"));
        assertThat(PortableData.directory(root.resolve("Bokfri-cli.exe").toString()))
                .isEqualTo(root.resolve("data"));
        assertThatThrownBy(() -> PortableData.directory("Bokfri.exe")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void absentOrEmptyDataCanBeInitializedButIsNeverCreatedByInspection() throws IOException {
        Path data = temp.resolve("data");
        assertThat(PortableData.hasDatabase(data)).isFalse();
        assertThat(data).doesNotExist();
        Files.createDirectory(data);
        assertThat(PortableData.hasDatabase(data)).isFalse();
    }

    @Test
    void missingDatabaseInAnEstablishedFolderIsAnError() throws IOException {
        Path data = Files.createDirectory(temp.resolve("data"));
        Files.createFile(data.resolve("database.config"));
        assertThatThrownBy(() -> PortableData.hasDatabase(data)).isInstanceOf(IOException.class)
                .hasMessageContaining(data.toString());
        Path db = Files.createDirectory(data.resolve("db"));
        Files.createFile(db.resolve("JFSDB.properties"));
        assertThatThrownBy(() -> PortableData.hasDatabase(data)).isInstanceOf(IOException.class);
        Files.createFile(db.resolve("JFSDB.script"));
        assertThat(PortableData.hasDatabase(data)).isTrue();
    }

    @Test
    void fileAtDataPathIsNotTreatedAsFreshData() throws IOException {
        Path data = Files.createFile(temp.resolve("data"));
        assertThatThrownBy(() -> PortableData.hasDatabase(data)).isInstanceOf(IOException.class)
                .hasMessageContaining(data.toString());
    }
}
