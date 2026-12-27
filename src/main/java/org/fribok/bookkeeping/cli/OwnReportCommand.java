package org.fribok.bookkeeping.cli;

import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.left;
import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.right;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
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

        @Override public Integer call() {
            var root = command.parent;
            var selection = root.resolveContext(true, true);
            if (id <= 0 || to.isBefore(from)) {
                throw new CliException("REPORT_INVALID", "A positive report ID and ordered date interval are required");
            }
            try (var connection = open(selection.dataDir())) {
                var context = companyContext(connection, selection);
                var year = new NormalizedAccountingReader().years(connection, selection.companyId()).stream()
                        .filter(candidate -> Objects.equals(candidate.getId(), selection.yearId()))
                        .findFirst().orElseThrow(() -> new CliException("YEAR_NOT_FOUND",
                                "The selected year does not belong to the selected company"));
                context.put("yearFrom", year.getLocalFrom());
                context.put("yearTo", year.getLocalTo());
                var figures = new NormalizedOwnReportCalculation(connection)
                        .calculate(selection.companyId(), selection.yearId(), id, from, to)
                        .orElseThrow(() -> new CliException("REPORT_NOT_FOUND", "No own report has ID " + id));
                var accounts = new TreeSet<>(figures.deviation().keySet());
                var rows = accounts.stream().map(account -> Map.of(
                        "account", account,
                        "budget", decimal(figures.budget(), account),
                        "actual", decimal(figures.actual(), account),
                        "deviation", decimal(figures.deviation(), account))).toList();
                String name = figures.definition().summary().name();
                root.output(Map.of("selection", context, "report", figures),
                        "Own report " + id + " — " + Objects.toString(name, "") + " (" + from + " to " + to + ")\n"
                                + CliTableFormatter.format(rows, "No account figures",
                                        right("Account", "account"), right("Budget", "budget"),
                                        right("Actual", "actual"), right("Deviation", "deviation")));
                return 0;
            } catch (IOException | SQLException | CliException exception) {
                throw BokfriCli.databaseFailure(exception);
            }
        }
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
