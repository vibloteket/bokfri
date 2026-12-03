package se.swedsoft.bookkeeping.print.report;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.fribok.bookkeeping.service.sru.Ink2RuleCatalogue;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;
import se.swedsoft.bookkeeping.print.dialog.SSInk2ReviewDialog;

/** Renders the reviewed immutable INK2 snapshot, including mapping evidence, without rereading the database. */
public final class SSInk2AccountDiagramPrinter extends SSPrinter {
    private final SSInk2ReviewDialog.Accepted accepted;
    private final String currency;

    public record Line(String code, String label, String evidence, BigDecimal amount) {
    }

    public SSInk2AccountDiagramPrinter(SSNewCompany company, SSInk2ReviewDialog.Accepted accepted) {
        super(company);
        this.accepted = accepted;
        currency = company.getCurrency() == null ? null : company.getCurrency().getName();
        if (accepted.result().requiresReview()) {
            throw new IllegalArgumentException("Unresolved INK2 report");
        }
        addParameter("dateFrom", accepted.snapshot().from());
        addParameter("dateTo", accepted.snapshot().to());
        addParameter("lastvoucher", accepted.snapshot().lastVoucherNumber());
        setPageHeader("header_period.jrxml");
        setColumnHeader("ink2review.jrxml");
        setDetail("ink2review.jrxml");
    }

    @Override
    public String getTitle() {
        return iBundle.getString("ink2review.report_title");
    }

    @Override
    protected SSDefaultTableModel getModel() {
        var catalogue = Ink2RuleCatalogue.load();
        var lines = new ArrayList<Line>();
        lines.add(new Line("INK2", iBundle.getString("ink2review.report_notice"),
                Ink2RuleCatalogue.VERSION + " | " + Ink2RuleCatalogue.SOURCE_URL, null));
        lines.add(new Line("SHA256", "", Ink2RuleCatalogue.SOURCE_SHA256, null));
        lines.add(new Line("", iBundle.getString("ink2review.report_year"),
                accepted.snapshot().from() + " – " + accepted.snapshot().to(), null));
        lines.add(new Line("", iBundle.getString("ink2review.report_currency"),
                currency == null ? iBundle.getString("ink2review.currency_unknown") : currency, null));
        for (var entry : accepted.result().fieldAmounts().entrySet()) {
            var field = catalogue.fields().get(entry.getKey());
            // Include zero fields as well: absent amounts are never confused with an omitted field.
            lines.add(new Line(field.declarationRow() + " / " + field.code(), field.description(), field.expression(),
                    entry.getValue()));
        }
        lines.add(new Line("", iBundle.getString("ink2review.report_audit"), "", null));
        for (var row : accepted.result().assignments()) {
            String evidence = iBundle.getString("ink2review.column.3") + ": "
                    + (row.account().storedSruCode() == null ? "—" : row.account().storedSruCode()) + "; "
                    + iBundle.getString("ink2review.column.6") + ": "
                    + (row.fieldCode() == null ? "—" : row.fieldCode()) + "; "
                    + iBundle.getString("ink2review.reason." + row.reason().name());
            lines.add(new Line(Integer.toString(row.account().number()), row.account().name(), evidence,
                    row.account().debitNet()));
        }
        for (var group : accepted.result().groups()) {
            String included = group.includedAccounts().stream().map(Object::toString).collect(Collectors.joining(", "));
            String excluded = group.excludedByReview().stream().map(Object::toString).collect(Collectors.joining(", "));
            lines.add(new Line(group.fieldCode() == null ? "—" : group.fieldCode(),
                    iBundle.getString(group.basis()
                                            == org.fribok.bookkeeping.service.sru.Ink2MappingReview.Basis
                                                    .DEBIT_MINUS_CREDIT
                                    ? "ink2review.report_group_debit"
                                    : "ink2review.report_group"),
                    included + " | " + iBundle.getString("ink2review.report_excluded") + ": " + excluded, group.net()));
        }
        var model = new SSDefaultTableModel<Line>() {
            @Override
            public Class<?> getType() {
                return Line.class;
            }
            @Override
            public Object getValueAt(int row, int column) {
                var line = getObject(row);
                return switch (column) {
                    case 0 -> line.code();
                    case 1 -> line.label();
                    case 2 -> line.evidence();
                    case 3 -> line.amount();
                    default -> throw new IndexOutOfBoundsException();
                };
            }
        };
        for (String column : List.of("code", "label", "evidence", "amount")) {
            model.addColumn(column);
        }
        model.setObjects(lines);
        return model;
    }
}
