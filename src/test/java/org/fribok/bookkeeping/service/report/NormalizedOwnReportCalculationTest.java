package org.fribok.bookkeeping.service.report;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.dataformat.AccountingCoreStagingConverter;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.AccountingDimensionsStagingConverter;
import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.OwnReportStagingConverter;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.calc.SSOwnReportCalculator;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSMonth;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSOwnReport;
import se.swedsoft.bookkeeping.data.SSOwnReportRow;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.common.SSHeadingType;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportAccountRow;
import se.swedsoft.bookkeeping.print.ReportService;
import se.swedsoft.bookkeeping.print.report.SSOwnReportPrinter;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NormalizedOwnReportCalculationTest {
    private static final LocalDate FROM = LocalDate.of(2025, 12, 31);
    private static final LocalDate TO = LocalDate.of(2026, 2, 1);
    @TempDir Path temp;

    @Test
    void matchesLegacyFiguresAfterMigrationAndReopenWithoutLegacyJdbc() throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("catalog") + ";shutdown=true";
        var company = new SSNewCompany();
        company.setId(1);
        company.setName("Report company");
        var other = new SSNewCompany();
        other.setId(2);
        other.setName("Unrelated company");
        var year = year(12, 2026, 3001, 1930);
        var project = new SSNewProject("P1", "Open project", null);
        var closed = new SSNewProject("P2", "Closed project", null);
        closed.setConcluded(true);
        closed.setLocalConcludedDate(TO);
        var unit = new SSNewResultUnit("R1", "Unit");
        var reports = List.of(report("P1", "R1"), report(null, "R1"), report("P2", null));
        var expected = new java.util.ArrayList<List<Map<Integer, BigDecimal>>>();
        String legacyPdf;
        try (var legacy = DriverManager.getConnection("jdbc:hsqldb:mem:own_calc_legacy;shutdown=true", "sa", "");
             var target = DriverManager.getConnection(url, "sa", "")) {
            legacy.setAutoCommit(false);
            target.setAutoCommit(false);
            try (var input = getClass().getResourceAsStream("/sql/create_tables.sql");
                 var statement = legacy.createStatement()) {
                for (String ddl : new String(input.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                    if (!ddl.isBlank()) statement.execute(ddl.strip());
                }
            }
            insert(legacy, "INSERT INTO tbl_company VALUES (?,?)", 1, company);
            insert(legacy, "INSERT INTO tbl_company VALUES (?,?)", 2, other);
            insert(legacy, "INSERT INTO tbl_accountingyear VALUES (?,?,?)", 11, year(11, 2025, 3001, 9999), 1);
            insert(legacy, "INSERT INTO tbl_accountingyear VALUES (?,?,?)", 12, year, 1);
            insert(legacy, "INSERT INTO tbl_accountingyear VALUES (?,?,?)", 21, year(21, 2026, 3001), 2);
            insert(legacy, "INSERT INTO tbl_project VALUES (?,?,?)", "P1", project, 1);
            insert(legacy, "INSERT INTO tbl_project VALUES (?,?,?)", "P2", closed, 1);
            insert(legacy, "INSERT INTO tbl_resultunit VALUES (?,?,?)", "R1", unit, 1);
            for (int i = 0; i < reports.size(); i++) {
                insert(legacy, "INSERT INTO tbl_ownreport VALUES (?,?,?)", 40 + i, reports.get(i), 1);
            }
            insert(legacy, "INSERT INTO tbl_ownreport VALUES (?,?,?)", 50, report(null, null), 2);
            voucher(legacy, 110, 11, FROM, credit(3001, "P1", null, "100.000000000000000000000000000001"),
                    credit(9999, "P1", "R1", "900"));
            voucher(legacy, 111, 11, FROM.minusDays(1), credit(3001, "P1", "R1", "900"));
            var debit = new SSVoucherRow();
            debit.setAccountNr(3001);
            debit.setProjectNr("P1");
            debit.setResultUnitNr("R1");
            debit.setDebet(new BigDecimal("8"));
            var crossed = credit(3001, "P1", "R1", "900");
            crossed.setCrossed(true);
            voucher(legacy, 120, 12, TO, debit, crossed, credit(3001, "P2", "R1", "25"),
                    credit(1930, null, null, "6"), new SSVoucherRow());
            voucher(legacy, 121, 12, TO.plusDays(1), credit(3001, "P1", "R1", "900"));
            voucher(legacy, 210, 21, TO, credit(3001, "P1", "R1", "900"));
            legacy.commit();
            try (var ignored = new LegacyState(legacy, company, year)) {
                for (var report : reports) {
                    var calc = new SSOwnReportCalculator(FROM, TO, report,
                            report.getProjectNr() == null ? null : report.getProjectNr().equals("P1") ? project : closed,
                            report.getResultUnitNr() == null ? null : unit);
                    calc.calculate();
                    expected.add(List.of(numbers(calc.getChangeBudget()), numbers(calc.getChangePeriod()),
                            numbers(calc.getDeviation(calc.getChangeBudget(), calc.getChangePeriod()))));
                }
                legacyPdf = pdfText(new ReportService().render(
                        () -> new SSOwnReportPrinter(FROM, TO, reports.getFirst())), "legacy");
                assertThat(legacyPdf).contains("Report company", "Revenue heading", "Sales group",
                        "Detached sales description", "3001", "Unit").containsPattern("92[.,]00");
            }
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(target, NormalizedSchemaMigrations.load());
            new AccountingCoreStagingConverter().convert(legacy, target);
            new AccountingDimensionsStagingConverter().convert(legacy, target);
            new OwnReportStagingConverter().convert(legacy, target);
            DataFormatManager.recordVersion(target, 3);
            target.commit();
        }
        assertThat(Path.of(temp.resolve("catalog") + ".lck")).doesNotExist();
        NormalizedOwnReportPdf.Snapshot captured;
        try (var ignored = new LegacyState(null, other, year);
             var connection = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
            connection.setAutoCommit(false);
            var converter = new OwnReportStagingConverter();
            var before = converter.fingerprintNormalized(connection);
            var calculation = new NormalizedOwnReportCalculation(connection);
            var ids = new NormalizedOwnReportStore(connection).list(1);
            for (int i = 0; i < ids.size(); i++) {
                var result = calculation.calculate(1, 12, ids.get(i).id(), FROM, TO).orElseThrow();
                assertThat(result.definition().summary()).isEqualTo(ids.get(i));
                assertThat(List.of(canon(result.budget()), canon(result.actual()), canon(result.deviation())))
                        .isEqualTo(expected.get(i));
            }
            assertThat(expected.get(0).get(1)).containsEntry(3001, new BigDecimal("92.000000000000000000000000000001"))
                    .containsEntry(1930, BigDecimal.ZERO).doesNotContainKey(9999);
            assertThat(expected.get(1).get(1)).containsEntry(3001, new BigDecimal("17"));
            assertThat(expected.get(2).get(1)).containsEntry(3001, BigDecimal.ZERO);
            captured = NormalizedOwnReportPdf.capture(connection, 1, 12, ids.getFirst().id(), FROM, TO).orElseThrow();
            assertThat(captured.company()).isEqualTo("Report company");
            assertThat(captured.lastVoucher()).isEqualTo(121);
            assertThat(captured.project()).isEqualTo("Open project");
            assertThat(captured.resultUnit()).isEqualTo("Unit");
            long foreignId = new NormalizedOwnReportStore(connection).list(2).getFirst().id();
            assertThat(NormalizedOwnReportPdf.capture(connection, 1, 12, foreignId, FROM, TO)).isEmpty();
            assertThat(calculation.calculate(1, 12, foreignId, FROM, TO)).isEmpty();
            assertThatThrownBy(() -> calculation.calculate(1, 21, ids.getFirst().id(), FROM, TO))
                    .isInstanceOf(SQLException.class).hasMessageContaining("does not belong");
            assertThat(converter.fingerprintNormalized(connection)).isEqualTo(before);
            connection.rollback();
        }
        assertThat(Path.of(temp.resolve("catalog") + ".lck")).doesNotExist();
        try (var ignored = new LegacyState(null, other, year)) {
            assertThat(pdfText(captured.render(), "normalized")).isEqualTo(legacyPdf)
                    .doesNotContain("Unrelated company");
        }

        // The source is genuinely produced by OwnReportStagingConverter, not a hand-built SQL
        // lookalike. Change it through the guarded owner, reopen the file, and compare the copy
        // and a separate migrated report to the legacy calculation above.
        long editedId;
        long copiedId;
        NormalizedOwnReportStore.Definition untouched;
        try (var ignored = new LegacyState(null, other, year);
             var owner = new NormalizedApplicationOwner(
                     () -> DriverManager.getConnection(url + ";ifexists=true", "sa", ""),
                     Clock.systemUTC())) {
            var active = owner.select(1, 12).reports();
            var definitions = active.ownReports();
            assertThat(definitions).hasSize(3);
            var source = active.ownReportDefinition(definitions.getFirst().id()).orElseThrow();
            assertThat(source.summary().legacyId()).isEqualTo(40);
            untouched = active.ownReportDefinition(definitions.get(1).id()).orElseThrow();
            editedId = source.summary().id();
            var copy = active.copyOwnReport(source, new NormalizedOwnReportStore.Draft(
                    "Independent copy", source.summary().projectNumber(),
                    source.summary().resultUnitNumber(), source.headings()));
            copiedId = copy.summary().id();
            var row = new NormalizedOwnReportStore.AccountRow(0, 3001, "Changed account label",
                    null, null, null, null, null, null, List.of(
                            new NormalizedOwnReportStore.Budget(LocalDate.of(2026, 1, 1),
                                    LocalDate.of(2026, 1, 31), new BigDecimal("15.125"))));
            active.replaceOwnReport(source, new NormalizedOwnReportStore.Draft(
                    "Edited migrated report", "P1", "R1", List.of(
                            new NormalizedOwnReportStore.Heading(0, "HEADING2", "Changed heading", List.of(row)))));
            assertThatThrownBy(() -> active.copyOwnReport(source, new NormalizedOwnReportStore.Draft(
                    "Stale", "P1", "R1", source.headings()))).isInstanceOf(SQLException.class);
        }
        assertThat(Path.of(temp.resolve("catalog") + ".lck")).doesNotExist();
        try (var ignored = new LegacyState(null, other, year);
             var owner = new NormalizedApplicationOwner(
                     () -> DriverManager.getConnection(url + ";ifexists=true", "sa", ""),
                     Clock.systemUTC())) {
            var active = owner.select(1, 12).reports();
            var edited = active.ownReport(editedId, FROM, TO).orElseThrow().figures();
            var copied = active.ownReport(copiedId, FROM, TO).orElseThrow().figures();
            var otherReport = active.ownReport(untouched.summary().id(), FROM, TO).orElseThrow().figures();
            assertThat(edited.budget().get(3001)).isEqualByComparingTo("15.125");
            assertThat(edited.actual().get(3001)).isEqualByComparingTo(expected.getFirst().get(1).get(3001));
            assertThat(edited.deviation().get(3001)).isEqualByComparingTo(
                    expected.getFirst().get(1).get(3001).subtract(new BigDecimal("15.125")));
            assertThat(List.of(canon(copied.budget()), canon(copied.actual()), canon(copied.deviation())))
                    .isEqualTo(expected.getFirst());
            assertThat(List.of(canon(otherReport.budget()), canon(otherReport.actual()), canon(otherReport.deviation())))
                    .isEqualTo(expected.get(1));
            assertThat(active.ownReportDefinition(untouched.summary().id())).contains(untouched);
        }
        assertThat(Path.of(temp.resolve("catalog") + ".lck")).doesNotExist();
    }

    private String pdfText(se.swedsoft.bookkeeping.print.RenderedReport report, String filename) throws Exception {
        var reports = new ReportService();
        Path pdf = reports.exportPdf(report, temp.resolve(filename + ".pdf"), false);
        try (var document = Loader.loadPDF(pdf.toFile())) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void refusesNullOrAmbiguousMonthlyBudgetsAndLeavesTheTransactionWithTheCaller() throws Exception {
        String url = "jdbc:hsqldb:mem:own_calc_ambiguous;shutdown=true";
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(Clock.systemUTC()).migrate(connection, NormalizedSchemaMigrations.load());
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id) VALUES (10,1)");
                sql.executeUpdate("INSERT INTO accounting_year(id,legacy_id,company_id) VALUES (20,12,10)");
                sql.executeUpdate("INSERT INTO own_report(id,legacy_id,company_id) VALUES (30,40,10)");
                sql.executeUpdate("INSERT INTO own_report_heading(own_report_id,row_number) VALUES (30,0)");
                sql.executeUpdate("""
                        INSERT INTO own_report_account_row(own_report_id,heading_row_number,row_number,account_number)
                        VALUES (30,0,0,3001)
                        """);
                sql.executeUpdate("""
                        INSERT INTO own_report_account_budget VALUES (30,0,0,DATE '2026-02-01',DATE '2026-02-28',NULL)
                        """);
            }
            var calculation = new NormalizedOwnReportCalculation(connection);
            assertThat(calculation.calculate(1, 12, 30, FROM, TO).orElseThrow().budget())
                    .containsEntry(3001, BigDecimal.ZERO);
            assertThatThrownBy(() -> calculation.calculate(1, 12, 30, FROM, TO.plusDays(1)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("2026-02");
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("UPDATE own_report_account_budget SET amount=0");
                sql.executeUpdate("""
                        INSERT INTO own_report_account_budget VALUES (30,0,0,DATE '2026-02-02',DATE '2026-02-28',1)
                        """);
            }
            assertThatThrownBy(() -> calculation.calculate(1, 12, 30, FROM, TO.plusDays(1)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("2026-02");
            assertThat(connection.getAutoCommit()).isFalse();
            assertThat(new NormalizedOwnReportStore(connection).find(1, 30)).isPresent();
            connection.rollback();
            assertThat(new NormalizedOwnReportStore(connection).find(1, 30)).isEmpty();
        }
    }

    private static SSNewAccountingYear year(int id, int calendarYear, int... accounts) {
        var year = new SSNewAccountingYear();
        year.setId(id);
        year.setLocalFrom(LocalDate.of(calendarYear, 1, 1));
        year.setLocalTo(LocalDate.of(calendarYear, 12, 31));
        for (int account : accounts) year.getAccountPlan().addAccount(new SSAccount(account));
        return year;
    }

    private static SSOwnReport report(String project, String unit) {
        var report = new SSOwnReport();
        report.setId(7); // Duplicate number; not used for lookup.
        report.setName("Own sales report");
        report.setProjectNr(project);
        report.setResultUnitNr(unit);
        var section = new SSOwnReportRow();
        section.setType(SSHeadingType.HEADING1);
        section.setHeading("Revenue heading");
        report.getHeadings().add(section);
        var heading = new SSOwnReportRow();
        heading.setType(SSHeadingType.HEADING2);
        heading.setHeading("Sales group");
        var budget = new LinkedHashMap<SSMonth, BigDecimal>();
        budget.put(new SSMonth(FROM, FROM), new BigDecimal("4.000000000000000000000000000001"));
        budget.put(new SSMonth(TO.minusMonths(1).plusDays(2), TO.minusDays(1)), new BigDecimal("10"));
        budget.put(new SSMonth(TO, TO.plusDays(27)), new BigDecimal("900"));
        var sales = new SSAccount(3001);
        sales.setDescription("Detached sales description");
        heading.getAccountRows().add(new SSOwnReportAccountRow(sales, budget));
        heading.getAccountRows().add(new SSOwnReportAccountRow(new SSAccount(1930), Map.of()));
        report.getHeadings().add(heading);
        return report;
    }

    private static SSVoucherRow credit(int account, String project, String unit, String amount) {
        var row = new SSVoucherRow();
        row.setAccountNr(account);
        row.setProjectNr(project);
        row.setResultUnitNr(unit);
        row.setCredit(new BigDecimal(amount));
        return row;
    }

    private static void voucher(Connection connection, int id, int year, LocalDate date, SSVoucherRow... rows)
            throws SQLException {
        var voucher = new SSVoucher(id, date);
        voucher.getRows().addAll(List.of(rows));
        insert(connection, "INSERT INTO tbl_voucher VALUES (?,?,?,?)", id, id, voucher, year);
    }

    private static void insert(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            statement.executeUpdate();
        }
    }

    private static Map<Integer, BigDecimal> numbers(Map<SSAccount, BigDecimal> source) {
        var numbers = new LinkedHashMap<Integer, BigDecimal>();
        source.forEach((key, value) -> numbers.put(key.getNumber(), value));
        return canon(numbers);
    }

    private static Map<Integer, BigDecimal> canon(Map<Integer, BigDecimal> source) {
        var numbers = new LinkedHashMap<Integer, BigDecimal>();
        source.forEach((key, value) -> numbers.put(key, value.stripTrailingZeros()));
        return numbers;
    }

    private static final class LegacyState implements AutoCloseable {
        private final SSDB db = SSDB.getInstance();
        private final Map<java.lang.reflect.Field, Object> saved = new LinkedHashMap<>();

        LegacyState(Connection connection, SSNewCompany company, SSNewAccountingYear year) throws Exception {
            set("iConnection", connection == null ? Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                        throw new AssertionError("Unexpected legacy JDBC: " + method.getName());
                    }) : connection);
            set("iCurrentCompany", company);
            set("iCurrentYear", year);
        }

        private void set(String name, Object value) throws Exception {
            var field = SSDB.class.getDeclaredField(name);
            field.setAccessible(true);
            saved.put(field, field.get(db));
            field.set(db, value);
        }

        @Override public void close() throws Exception {
            for (var entry : saved.entrySet()) entry.getKey().set(db, entry.getValue());
        }
    }
}
