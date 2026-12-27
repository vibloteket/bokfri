package org.fribok.bookkeeping.service.report;

import org.fribok.bookkeeping.dataformat.NormalizedOwnReportStore;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Read-only own-report figures over one caller-owned normalized transaction. */
public final class NormalizedOwnReportCalculation {
    public record Figures(NormalizedOwnReportStore.Definition definition, LocalDate from, LocalDate to,
                          Map<Integer, BigDecimal> budget, Map<Integer, BigDecimal> actual,
                          Map<Integer, BigDecimal> deviation) {
        public Figures {
            budget = Map.copyOf(budget);
            actual = Map.copyOf(actual);
            deviation = Map.copyOf(deviation);
        }
    }

    private final Connection connection;

    public NormalizedOwnReportCalculation(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    /**
     * Resolves the report by stable SQL ID in the selected company. As in the legacy report,
     * account eligibility comes from the selected year, while the voucher dates can span years
     * of the same company. The caller must provide one consistent read transaction.
     */
    public Optional<Figures> calculate(int company, int selectedYear, long reportId, LocalDate from, LocalDate to)
            throws SQLException {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("An ordered report date interval is required");
        }
        if (connection.getAutoCommit()) {
            throw new SQLException("Own-report calculation requires a caller-owned transaction");
        }
        requireYear(company, selectedYear);
        var definition = new NormalizedOwnReportStore(connection).find(company, reportId);
        if (definition.isEmpty()) return Optional.empty();
        var report = definition.orElseThrow();
        var budget = budget(report, from, to);
        var actual = actual(report.summary(), company, selectedYear, from, to);
        var deviation = new TreeMap<>(actual);
        budget.forEach((account, amount) -> deviation.merge(account, amount.negate(), BigDecimal::add));
        return Optional.of(new Figures(report, from, to, budget, actual, deviation));
    }

    private void requireYear(int company, int year) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT y.id FROM accounting_year y JOIN company c ON c.id=y.company_id
                WHERE y.legacy_id=? AND c.legacy_id=?
                """)) {
            query.setInt(1, year);
            query.setInt(2, company);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Selected own-report year does not belong to the company");
            }
        }
    }

    private static Map<Integer, BigDecimal> budget(NormalizedOwnReportStore.Definition report,
                                                   LocalDate from, LocalDate to) throws SQLException {
        var totals = new TreeMap<Integer, BigDecimal>();
        for (var heading : report.headings()) {
            for (var account : heading.accounts()) {
                var months = new HashSet<YearMonth>();
                var value = BigDecimal.ZERO;
                for (var item : account.budgets()) {
                    var month = YearMonth.from(item.start());
                    // SSMonth compares by starting month; the legacy split excludes a month
                    // whose first day is exactly the last day of the requested interval.
                    if (month.isBefore(YearMonth.from(from)) || !month.atDay(1).isBefore(to)) continue;
                    if (item.amount() == null || !months.add(month)) {
                        throw new SQLException("Undefined or ambiguous own-report budget at heading "
                                + heading.ordinal() + ", row " + account.ordinal() + ", month " + month);
                    }
                    value = value.add(item.amount());
                }
                if (account.accountNumber() != null && account.accountNumber() > 0) {
                    totals.merge(account.accountNumber(), value, BigDecimal::add);
                } else if (!months.isEmpty()) {
                    throw new SQLException("Own-report budget has no account number at heading "
                            + heading.ordinal() + ", row " + account.ordinal());
                }
            }
        }
        return totals;
    }

    private Map<Integer, BigDecimal> actual(NormalizedOwnReportStore.Summary report, int company,
                                            int selectedYear, LocalDate from, LocalDate to) throws SQLException {
        var totals = new TreeMap<Integer, BigDecimal>();
        try (var query = connection.prepareStatement("""
                SELECT a.number,r.debit,r.credit,r.project_number,r.result_unit_number,p.concluded,p.concluded_on
                FROM company c JOIN accounting_year y ON y.company_id=c.id
                JOIN voucher v ON v.accounting_year_id=y.id
                JOIN voucher_row r ON r.voucher_id=v.id AND r.accounting_year_id=y.id
                JOIN account a ON a.id=r.account_id AND a.accounting_year_id=y.id
                JOIN accounting_year selection ON selection.company_id=c.id AND selection.legacy_id=?
                JOIN account eligible ON eligible.accounting_year_id=selection.id AND eligible.number=a.number
                LEFT JOIN project p ON p.company_id=c.id AND p.number=r.project_number
                WHERE c.legacy_id=? AND v.voucher_date BETWEEN ? AND ? AND NOT r.crossed
                  AND a.number>0 AND (r.debit IS NOT NULL OR r.credit IS NOT NULL)
                """)) {
            query.setInt(1, selectedYear);
            query.setInt(2, company);
            query.setObject(3, from);
            query.setObject(4, to);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var amount = BigDecimal.ZERO;
                    boolean include;
                    if (report.projectNumber() != null) {
                        LocalDate concluded = rows.getObject(7, LocalDate.class);
                        include = report.projectNumber().equals(rows.getString(4))
                                && (!rows.getBoolean(6) || concluded == null || concluded.isAfter(to));
                    } else {
                        include = report.resultUnitNumber() == null || report.resultUnitNumber().equals(rows.getString(5));
                    }
                    if (include) amount = zeroIfNull(rows.getBigDecimal(3)).subtract(zeroIfNull(rows.getBigDecimal(2)));
                    totals.merge(rows.getInt(1), amount, BigDecimal::add);
                }
            }
        }
        return totals;
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
