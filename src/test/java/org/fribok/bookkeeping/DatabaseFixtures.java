package org.fribok.bookkeeping;

import org.fribok.bookkeeping.cli.BokfriRuntime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Test-only snapshots. Never open a template again after preparing it. */
public final class DatabaseFixtures {
    private DatabaseFixtures() {}

    /** Initialize the default account plans and demo company once per test class. */
    public static void prepareDemo(Path template) throws Exception {
        try (BokfriRuntime ignored = BokfriRuntime.open(template)) {
            // Close the file catalogue before copying it.
        }
    }

    /** Copy a closed database and its supporting files, never linking writable files. */
    public static Path copy(Path template, Path destination) throws IOException {
        Files.createDirectory(destination);
        try (var paths = Files.walk(template)) {
            for (Path source : paths.toList()) {
                if (!source.equals(template)) {
                    Files.copy(source, destination.resolve(template.relativize(source)));
                }
            }
        }
        return destination;
    }
}
