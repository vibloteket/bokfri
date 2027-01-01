package org.fribok.bookkeeping.cli;

import static org.fribok.bookkeeping.cli.CliArguments.DATE;
import static org.fribok.bookkeeping.cli.CliArguments.LONG;
import static org.fribok.bookkeeping.cli.CliArguments.Mode.REQUIRED;
import static org.fribok.bookkeeping.cli.CliArguments.PATH;
import static org.fribok.bookkeeping.cli.CliCommandTree.command;

import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.left;
import static org.fribok.bookkeeping.cli.CliTableFormatter.Column.right;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.Callable;

import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.application.NormalizedFileApplication;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportCalculation;
import org.fribok.bookkeeping.service.report.NormalizedOwnReportPdf;
import se.swedsoft.bookkeeping.util.SSException;

final class OwnReportCommand extends BokfriCli.CliCommand implements Runnable {
    static CliCommandTree.Definition<?> definition() {
        return command("own-report", "Read own reports from an existing normalized database",
                OwnReportCommand::new, OwnReportCommand::bindArguments,
                OwnReportCommand.ListReports::definition,
                OwnReportCommand.Show::definition);
    }

    @Override
    void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
        this.spec = cliContext;
        super.bindArguments(args, parentCommand, cliContext);
    }

    CliContext spec;

    @Override public void run() {
        throw new CliSyntaxException(spec, "An own-report command is required");
    }

    static class ListReports implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("list", "List the selected company's own reports and their stable IDs",
                    ListReports::new, ListReports::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OwnReportCommand) parentCommand;
        }

        OwnReportCommand command;

        @Override public Integer call() {
            var root = command.parent;
            var selection = root.resolveContext(true, false);
            try (var catalog = open(selection.dataDir())) {
                var connection = catalog.connection();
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

    static class Show implements Callable<Integer> {
        static CliCommandTree.Definition<?> definition() {
            return command("show",
                    "Show budget, actual and deviation for a report and explicit date interval",
                            Show::new, Show::bindArguments);
        }

        void bindArguments(CliArguments args, Object parentCommand, CliContext cliContext) {
            this.command = (OwnReportCommand) parentCommand;
            args.option("--id", "id", LONG, value -> this.id = value,
                    "Stable ID from own-report list", REQUIRED);
            args.option("--from", "from", DATE, value -> this.from = value, "", REQUIRED);
            args.option("--to", "to", DATE, value -> this.to = value, "", REQUIRED);
            args.option("--output", "output", PATH, value -> this.output = value,
                    "Export the own report to a new PDF file");
        }

        OwnReportCommand command;
        long id;
        LocalDate from;
        LocalDate to;
        Path output;

        @Override public Integer call() {
            var root = command.parent;
            var selection = root.resolveContext(true, true);
            if (to.isBefore(from)) {
                throw new CliException("REPORT_INVALID", "An ordered date interval is required");
            }
            ReportResult report;
            try {
                // Keep the documented V18+ reader for catalogs that are not on the current schema.
                try (var catalog = open(selection.dataDir())) {
                    report = catalog.currentSchema() ? null : readCompatible(catalog.connection(), selection);
                }
                if (report == null) report = readCurrent(selection);
            } catch (IOException | SQLException | CliException exception) {
                throw BokfriCli.databaseFailure(exception);
            }
            var figures = report.figures();
            var pdf = report.pdf();
            var result = new LinkedHashMap<String, Object>();
            result.put("selection", report.context());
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

        private record ReportResult(Map<String, Object> context, NormalizedOwnReportCalculation.Figures figures,
                                    NormalizedOwnReportPdf.Snapshot pdf) {}

        private ReportResult readCurrent(BokfriCli.ResolvedContext selection) throws SQLException {
            try (var owner = NormalizedFileApplication.openExisting(selection.dataDir(), Clock.systemUTC())) {
                var lease = owner.select(selection.companyId(), selection.yearId());
                var context = selection.asMap();
                context.put("companyName", lease.company().name());
                context.put("yearFrom", lease.year().from());
                context.put("yearTo", lease.year().to());
                if (output == null) {
                    var figures = lease.reports().ownReportFigures(id, from, to).orElseThrow(this::missingReport);
                    return new ReportResult(context, figures, null);
                }
                var pdf = lease.reports().ownReport(id, from, to).orElseThrow(this::missingReport);
                return new ReportResult(context, pdf.figures(), pdf);
            } catch (org.fribok.bookkeeping.application.NormalizedApplicationOwner.SelectionNotFoundException failure) {
                if (failure.companyMissing()) {
                    throw new CliException("COMPANY_NOT_FOUND", "No company has ID " + selection.companyId(), failure);
                }
                throw yearNotFound();
            }
        }

        private ReportResult readCompatible(Connection connection, BokfriCli.ResolvedContext selection) throws SQLException {
            var context = companyContext(connection, selection);
            var year = new NormalizedAccountingReader().years(connection, selection.companyId()).stream()
                    .filter(candidate -> Objects.equals(candidate.getId(), selection.yearId()))
                    .findFirst().orElseThrow(this::yearNotFound);
            context.put("yearFrom", year.getLocalFrom());
            context.put("yearTo", year.getLocalTo());
            if (output == null) {
                var figures = new NormalizedOwnReportCalculation(connection)
                        .calculate(selection.companyId(), selection.yearId(), id, from, to)
                        .orElseThrow(this::missingReport);
                return new ReportResult(context, figures, null);
            }
            var pdf = NormalizedOwnReportPdf.capture(connection, selection.companyId(), selection.yearId(), id, from, to)
                    .orElseThrow(this::missingReport);
            return new ReportResult(context, pdf.figures(), pdf);
        }

        private CliException yearNotFound() {
            return new CliException("YEAR_NOT_FOUND", "The selected year does not belong to the selected company");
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
        Files.createDirectories(target.getParent());
        try {
            return pdf.export(target);
        } catch (net.sf.jasperreports.engine.JRException exception) {
            throw new IOException("Could not export PDF to " + target, exception);
        } catch (UnsupportedOperationException exception) {
            throw new IOException("PDF destination must support hard links", exception);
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

    private record Catalog(Connection connection, boolean currentSchema) implements AutoCloseable {
        @Override public void close() throws SQLException { connection.close(); }
    }

    private static Catalog open(Path data) throws IOException, SQLException {
        Connection connection;
        try {
            connection = NormalizedFileApplication.connectExisting(data);
        } catch (java.nio.file.NoSuchFileException missing) {
            throw new CliException("DATABASE_NOT_FOUND", "No existing database at " + data.resolve("db/JFSDB"), missing);
        } catch (NormalizedFileApplication.UnsupportedEngineException unsupported) {
            throw new CliException("NORMALIZED_STORAGE_REQUIRED", unsupported.getMessage(), unsupported);
        }
        try {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            connection.setAutoCommit(false);
            int format = DataFormatManager.detect(connection);
            if (format != DataFormatManager.NORMALIZED_DATA_FORMAT_VERSION) {
                throw new CliException("NORMALIZED_STORAGE_REQUIRED",
                        "Own reports require database format 3; found " + format);
            }
            var migrations = NormalizedSchemaMigrations.load();
            var installed = new SchemaMigrationRunner(Clock.systemUTC()).validateInstalled(connection, migrations);
            if (!installed.contains(18)) {
                throw new CliException("NORMALIZED_SCHEMA_REQUIRED", "Own reports require schema version 18 or later");
            }
            return new Catalog(connection, installed.size() == migrations.size());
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
