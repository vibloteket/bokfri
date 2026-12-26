package org.fribok.bookkeeping;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.fribok.bookkeeping.cli.BokfriRuntime;
import org.fribok.bookkeeping.service.backup.BackupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.SSNewCompany;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PortableStartupTest {
    @TempDir Path temp;

    @Test
    void restoresFirstRunBackupAndDoesNotReplaceItOnRetry() throws Exception {
        Path source = temp.resolve("source");
        try (BokfriRuntime runtime = BokfriRuntime.open(source)) {
            SSNewCompany company = new SSNewCompany();
            company.setName("Existing bookkeeping");
            runtime.createCompany(company);
        }
        Path archive = temp.resolve("backup.zip");
        new BackupService(source).create(archive, false);
        Path data = temp.resolve("data");
        PortableStartup.restore(archive, data);
        assertThat(PortableStartup.prepare(data)).isEqualTo(PortableStartup.Startup.EXISTING);
        assertThatThrownBy(() -> PortableStartup.restore(archive, data)).isInstanceOf(IOException.class)
                .hasMessageContaining(data.toString());
        try (BokfriRuntime runtime = BokfriRuntime.open(data)) {
            assertThat(runtime.getCompanies()).extracting(SSNewCompany::getName).contains("Existing bookkeeping");
        }
    }

    @Test
    void invalidBackupDoesNotCreateData() throws IOException {
        Path data = temp.resolve("data");
        assertThatThrownBy(() -> PortableStartup.restore(temp.resolve("missing.zip"), data))
                .isInstanceOf(IOException.class).hasMessageContaining(data.toString());
        assertThat(Files.exists(data)).isFalse();
    }
}
