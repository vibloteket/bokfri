package se.swedsoft.bookkeeping.print.report;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.fribok.bookkeeping.service.sru.SruRuleCatalogue;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;
import se.swedsoft.bookkeeping.print.dialog.SSSruReviewDialog;

/** Renders the reviewed immutable SRU snapshot, including mapping evidence, without rereading the database. */
public final class SSSruAccountDiagramPrinter extends SSPrinter {
    private final SSSruReviewDialog.Accepted accepted;
    private final SruRuleCatalogue catalogue;

    public record Line(String code, String label, String evidence, BigDecimal amount) {}

    public SSSruAccountDiagramPrinter(SSNewCompany company, SSSruReviewDialog.Accepted accepted) {
        super(company);
        this.accepted = accepted;
        catalogue = SruRuleCatalogue.forVersion(accepted.result().version());
        if (!catalogue.declaration().equals(company.getDeclarationType())) {
            throw new IllegalArgumentException("Reviewed declaration does not match the company");
        }
        if (accepted.result().requiresReview()) {
            throw new IllegalArgumentException("Unresolved SRU report");
        }
        String currency = company.getCurrency() == null ? null : company.getCurrency().getName();
        addParameter("currency", currency == null || currency.isBlank()
            ? iBundle.getString("ink2review.currency_unknown") : currency);
        addParameter("accountingYear", accepted.snapshot().from() + " – " + accepted.snapshot().to());
        addParameter("lastvoucher", accepted.snapshot().lastVoucherNumber());
        setMargins(30, 40, 30, 40);
        setColumnWidth(515);
        setPageHeader("srureview.header.jrxml");
        setColumnHeader("srureview.jrxml");
        setDetail("srureview.jrxml");
    }

    @Override
    public String getTitle() {
        return String.format(iBundle.getString("ink2review.report_title"), catalogue.displayName());
    }

    @Override
    protected SSDefaultTableModel getModel() {
        var lines = new ArrayList<Line>();
        for (var field : catalogue.fields().values()) {
            // Include zero fields as well: absent amounts are never confused with an omitted field.
            lines.add(new Line(field.declarationRow() + " / " + field.code(), field.description(), field.expression(),
                accepted.result().fieldAmounts().get(field.code())));
        }
        lines.add(new Line("", iBundle.getString("ink2review.report_audit"), "", null));
        for (var row : accepted.result().assignments()) {
            String evidence = iBundle.getString("ink2review.column.3") + ": "
                + (row.account().storedSruCode() == null ? "—" : row.account().storedSruCode()) + "; "
                + iBundle.getString("ink2review.column.6") + ": " + (row.fieldCode() == null ? "—" : row.fieldCode())
                + "; " + iBundle.getString("ink2review.reason." + row.reason().name());
            lines.add(new Line(
                Integer.toString(row.account().number()), row.account().name(), evidence, row.account().debitNet()));
        }
        for (var group : accepted.result().groups()) {
            String included = group.includedAccounts().stream().map(Object::toString).collect(Collectors.joining(", "));
            String excluded = group.excludedByReview().stream().map(Object::toString).collect(Collectors.joining(", "));
            lines.add(new Line(group.fieldCode() == null ? "—" : group.fieldCode(),
                iBundle.getString(
                    group.basis() == org.fribok.bookkeeping.service.sru.SruMappingReview.Basis.DEBIT_MINUS_CREDIT
                        ? "ink2review.report_group_debit"
                        : "ink2review.report_group"),
                included + " | " + iBundle.getString("ink2review.report_excluded") + ": " + excluded, group.net()));
        }
        lines.add(new Line("", iBundle.getString("ink2review.report_source"),
            catalogue.publishedFor() + " | " + catalogue.version() + "\n" + catalogue.sourceUrl()
                + "\nSHA-256: " + catalogue.sourceHash(), null));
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
