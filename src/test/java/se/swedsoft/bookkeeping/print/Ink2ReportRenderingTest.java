package se.swedsoft.bookkeeping.print;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import net.sf.jasperreports.engine.JasperExportManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.fribok.bookkeeping.service.sru.Ink2MappingReview;
import org.fribok.bookkeeping.service.sru.Ink2RuleCatalogue;
import org.fribok.bookkeeping.service.sru.Ink2YearSnapshot;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.print.dialog.SSInk2ReviewDialog;
import se.swedsoft.bookkeeping.print.report.SSInk2AccountDiagramPrinter;

@Tag("integration")
class Ink2ReportRenderingTest {
    @Test
    void renderedPdfContainsModernFieldsSourceAndExactlyTheReviewedSnapshot() throws Exception {
        var accounts = List.of(account(1930, "1000"), account(4010, "200"), account(8010, "1000"),
                account(8090, "-1300"), account(8999, "100"));
        var snapshot = new Ink2YearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts, 42);
        var result = new Ink2MappingReview(Ink2RuleCatalogue.load()).calculate(accounts, Map.of(4010, "7511"));
        var accepted = new SSInk2ReviewDialog.Accepted(snapshot, result, Map.of(), Map.of(), false);
        var company = new SSNewCompany();
        company.setName("INK2 synthetic rendering fixture");
        company.setDeclarationType("ink2");
        var printer = new SSInk2AccountDiagramPrinter(company, accepted);
        printer.generateReport();
        assertFalse(printer.getPrinter().getPages().isEmpty());
        byte[] pdf = JasperExportManager.exportReportToPdf(printer.getPrinter());
        try (var document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            for (String expected : List.of("INK2", "7414", "7281", "7511", "8010", "8090", "2024-11-19", "2026", "300",
                         "Spårbarhet", "debet", "kredit")) {
                assertTrue(text.contains(expected), expected + " missing from rendered PDF");
            }
        }
        assertTrue(company.getSruReportChoices().isEmpty());
    }

    @Test
    void unresolvedOrDifferentAccountSnapshotsCannotBePresentedAsReviewed() {
        var accounts = List.of(account(4010, "200"));
        var snapshot = new Ink2YearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts);
        var result = new Ink2MappingReview(Ink2RuleCatalogue.load()).calculate(accounts, Map.of());
        assertThrows(IllegalArgumentException.class,
                () -> new SSInk2ReviewDialog.Accepted(snapshot, result, Map.of(), Map.of(), false));
        var different = List.of(account(1930, "1"));
        var resolved = new Ink2MappingReview(Ink2RuleCatalogue.load()).calculate(different, Map.of());
        assertThrows(IllegalArgumentException.class,
                () -> new SSInk2ReviewDialog.Accepted(snapshot, resolved, Map.of(), Map.of(), false));
    }

    private static Ink2MappingReview.Account account(int number, String balance) {
        return new Ink2MappingReview.Account(number, "Account " + number, new BigDecimal(balance), null);
    }
}
