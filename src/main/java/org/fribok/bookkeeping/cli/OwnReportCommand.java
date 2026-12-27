package org.fribok.bookkeeping.cli;

import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.left;
import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.right;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeSet;
import java.util.concurrent.Callable;

import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.MigrationRecoveryInspector;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportCalculation;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportPdf;
import se.swedsoft.bookkeeping.print.ReportService;
import se.swedsoft.bookkeeping.util.SSException;

@CliMetadata.Command(name = "own-report", mixinStandardHelpOptions = true,
        description = "Read own reports from an existing normalized database",
        subcommands = {OwnReportCommand.ListReports.class, OwnReportCommand.Show.class})
final class OwnReportCommand extends BokfriCli.CliCommand implements Runnable {
    @CliMetadata.Spec CliContext spec;

    @Override public void run() {
        throw new CliSyntaxException(spec, "An own-report command is required");
    }

    @CliMetadata.Command(name = "list", mixinStandardHelpOptions = true,
            description = "List the selected company's own reports and their stable IDs")
    static class ListReports implements Callable<Integer> {
        @CliMetadata.ParentCommand OwnReportCommand command;

        @Override public Integer call() {
            var root = command.parent;
            var selection = root.resolveContext(true, false);
            try (var connection = open(selection.dataDir())) {
                var context = companyContext(connection, selection);
                var reports = new NormalizedOwnReportStore(connection).list(selection.companyId());
                var rows = reports.stream().map(report -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", report.id());
                    row.put("number", report.number());
                    row.put("name", report.name());
                    return row;
                }).toList();
                root.output(Map.of("selection", context, "reports", reports, "count", reports.size()),
                        CliTableFormatter.format(rows, "No own reports found",
                                right("ID", "id"), right("Number", "number"), left("Name", "name")));
                return 0;
            } catch (IOException | SQLException | CliException exception) {
                throw BokfriCli.databaseFailure(exception);
            }
        }
    }

    @CliMetadata.Command(name = "show", mixinStandardHelpOptions = true,
            description = "Show budget, actual and deviation for a report and explicit date interval")
    static class Show implements Callable<Integer> {
        @CliMetadata.ParentCommand OwnReportCommand command;
        @CliMetadata.Option(names = "--id", required = true, description = "Stable ID from own-report list") long id;
        @CliMetadata.Option(names = "--from", required = true) LocalDate from;
        @CliMetadata.Option(names = "--to", required = true) LocalDate to;
        @CliMetadata.Option(names = "--output", description = "Export the own report to a new PDF file") Path output;

        @Override public Integer call() {
            var root = command.parent;
            var selection = root.resolveContext(true, true);
            if (to.isBefore(from)) {
                throw new CliException("REPORT_INVALID", "An ordered date interval is required");
            }
            Map<String, Object> context;
            NormalizedOwnReportCalculation.Figures figures;
            NormalizedOwnReportPdf.Snapshot pdf = null;
            try (var connection = open(selection.dataDir())) {
                context = companyContext(connection, selection);
                var year = new NormalizedAccountingReader().years(connection, selection.companyId()).stream()
                        .filter(candidate -> Objects.equals(candidate.getId(), selection.yearId()))
                        .findFirst().orElseThrow(() -> new CliException("YEAR_NOT_FOUND",
                                "The selected year does not belong to the selected company"));
                context.put("yearFrom", year.getLocalFrom());
                context.put("yearTo", year.getLocalTo());
                if (output == null) {
                    figures = new NormalizedOwnReportCalculation(connection)
                            .calculate(selection.companyId(), selection.yearId(), id, from, to)
                            .orElseThrow(this::missingReport);
                } else {
                    pdf = NormalizedOwnReportPdf.capture(connection, selection.companyId(), selection.yearId(),
                            id, from, to).orElseThrow(this::missingReport);
                    figures = pdf.figures();
                }
            } catch (IOException | SQLException | CliException exception) {
                throw BokfriCli.databaseFailure(exception);
            }
            var result = new LinkedHashMap<String, Object>();
            result.put("selection", context);
            result.put("report", figures);
            String suffix = "";
            if (pdf != null) {
                try {
                    Path written = exportNewPdf(pdf, output);
                    result.put("output", written.toString());
                    result.put("bytes", Files.size(written));
                    suffix = "\nCreated own-report PDF " + written;
                } catch (FileAlreadyExistsException exception) {
                    throw BokfriCli.databaseFailure(exception);
                } catch (IOException | IllegalArgumentException | SSException exception) {
                    throw new CliException("REPORT_EXPORT_FAILED", exception.getMessage(), exception);
                }
            }
            var accounts = new TreeSet<>(figures.deviation().keySet());
            var rows = accounts.stream().map(account -> Map.of(
                    "account", account,
                    "budget", decimal(figures.budget(), account),
                    "actual", decimal(figures.actual(), account),
                    "deviation", decimal(figures.deviation(), account))).toList();
            String name = figures.definition().summary().name();
            root.output(result,
                    "Own report " + id + " — " + Objects.toString(name, "") + " (" + from + " to " + to + ")\n"
                            + CliTableFormatter.format(rows, "No account figures",
                                    right("Account", "account"), right("Budget", "budget"),
                                    right("Actual", "actual"), right("Deviation", "deviation")) + suffix);
            return 0;
        }

        private CliException missingReport() {
            return new CliException("REPORT_NOT_FOUND", "No own report has ID " + id);
        }
    }

    private static Path exportNewPdf(NormalizedOwnReportPdf.Snapshot pdf, Path output) throws IOException {
        Path target = output.toAbsolutePath().normalize();
        if (target.getFileName() == null
                || !target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new IllegalArgumentException("Explicit .pdf filename required");
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        var rendered = pdf.render();
        Files.createDirectories(target.getParent());
        Path staged = Files.createTempFile(target.getParent(), ".bokfri-own-report-", ".part");
        try {
            new ReportService().exportPdf(rendered, staged, true);
            // As for displayed report snapshots, a hard link publishes a complete file without clobbering.
            try {
                Files.createLink(target, staged);
            } catch (UnsupportedOperationException exception) {
                throw new IOException("PDF destination must support hard links", exception);
            }
        } catch (IOException | RuntimeException | Error failure) {
            try {
                Files.deleteIfExists(staged);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        try {
            Files.deleteIfExists(staged);
        } catch (IOException cleanup) {
            org.slf4j.LoggerFactory.getLogger(OwnReportCommand.class)
                    .warn("PDF published but temporary-file cleanup failed: {}", staged, cleanup);
        }
        return target;
    }

    private static String decimal(Map<Integer, BigDecimal> amounts, int account) {
        return amounts.getOrDefault(account, BigDecimal.ZERO).stripTrailingZeros().toPlainString();
    }

    private static Map<String, Object> companyContext(Connection connection, BokfriCli.ResolvedContext selection)
            throws SQLException {
        var company = new NormalizedAccountingReader().companies(connection).stream()
                .filter(candidate -> Objects.equals(candidate.getId(), selection.companyId()))
                .findFirst().orElseThrow(() -> new CliException("COMPANY_NOT_FOUND",
                        "No company has ID " + selection.companyId()));
        var result = selection.asMap();
        result.put("companyName", company.getName());
        return result;
    }

    private static Connection open(Path data) throws IOException, SQLException {
        MigrationRecoveryInspector.requireOpenable(data);
        Path catalog = data.resolve("db/JFSDB");
        Path propertiesFile = data.resolve("db/JFSDB.properties");
        if (!Files.isRegularFile(propertiesFile)) {
            throw new CliException("DATABASE_NOT_FOUND", "No existing database at " + catalog);
        }
        var properties = new Properties();
        try (var input = Files.newInputStream(propertiesFile)) {
            properties.load(input);
        }
        if (properties.getProperty("version", "").startsWith("1.")) {
            throw new CliException("NORMALIZED_STORAGE_REQUIRED",
                    "Own reports require database format 3; this database uses the legacy HSQLDB engine");
        }
        // Keep the normal file lock: the HSQLDB URL option readonly=true bypasses it.
        var connection = DriverManager.getConnection("jdbc:hsqldb:file:" + catalog
                + ";ifexists=true;shutdown=true", "sa", "");
        try {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);
            int format = DataFormatManager.detect(connection);
            if (format != DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new CliException("NORMALIZED_STORAGE_REQUIRED",
                        "Own reports require database format 3; found " + format);
            }
            var installed = new SchemaMigrationRunner(Clock.systemUTC())
                    .validateInstalled(connection, NormalizedSchemaMigrations.load());
            if (!installed.contains(18)) {
                throw new CliException("NORMALIZED_SCHEMA_REQUIRED", "Own reports require schema version 18 or later");
            }
            return connection;
        } catch (IOException | SQLException | RuntimeException exception) {
            try {
                connection.close();
            } catch (SQLException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }
}
