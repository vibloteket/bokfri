package org.fribok.bookkeeping.service.report;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

import se.swedsoft.bookkeeping.print.RenderedReport;
import se.swedsoft.bookkeeping.print.ReportService;
import se.swedsoft.bookkeeping.print.report.SSOwnReportPrinter;

/** Captures the normalized figures and report headers before rendering with the existing template. */
public final class NormalizedOwnReportPdf {
    private NormalizedOwnReportPdf() {}

    /** Detached report inputs. Rendering does not require the database to remain open. */
    public record Snapshot(String company, int lastVoucher, NormalizedOwnReportCalculation.Figures figures,
                           String project, String resultUnit) {
        /** Renders the captured report using the existing own-report layout. */
        public RenderedReport render() {
            return new ReportService().render(() -> new SSOwnReportPrinter(company, lastVoucher, figures,
                    project, resultUnit));
        }

        /** Publishes the original layout to a new PDF without replacing an existing file. */
        public Path export(Path destination) throws IOException, net.sf.jasperreports.engine.JRException {
            return FinancialReportSnapshotPdf.publish(destination,
                    temporary -> new ReportService().exportPdf(render(), temporary, true));
        }
    }

    /**
     * Reads one report and its headers from the caller's consistent read transaction.
     * Returns empty when the report ID is not in the selected company.
     */
    public static Optional<Snapshot> capture(Connection connection, int companyId, int yearId,
                                             long reportId, LocalDate from, LocalDate to) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        var figures = new NormalizedOwnReportCalculation(connection).calculate(companyId, yearId, reportId, from, to);
        if (figures.isEmpty()) return Optional.empty();
        try (var query = connection.prepareStatement("""
                SELECT c.name, (SELECT MAX(v.number) FROM voucher v WHERE v.accounting_year_id=y.id),
                       p.name, u.name
                FROM company c JOIN accounting_year y ON y.company_id=c.id AND y.legacy_id=?
                JOIN own_report r ON r.company_id=c.id AND r.id=?
                LEFT JOIN project p ON p.company_id=c.id AND p.number=r.project_number
                LEFT JOIN result_unit u ON u.company_id=c.id AND u.number=r.result_unit_number
                WHERE c.legacy_id=?
                """)) {
            query.setInt(1, yearId);
            query.setLong(2, reportId);
            query.setInt(3, companyId);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Selected own report or year disappeared during capture");
                return Optional.of(new Snapshot(rows.getString(1), rows.getInt(2), figures.orElseThrow(),
                        rows.getString(3), rows.getString(4)));
            }
        }
    }
}
