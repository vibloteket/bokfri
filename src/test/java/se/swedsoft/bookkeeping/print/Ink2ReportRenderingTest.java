package se.swedsoft.bookkeeping.print;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import net.sf.jasperreports.engine.JRPrintLine;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperPrint;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.fribok.bookkeeping.service.sru.Ink2RuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruMappingReview;
import org.fribok.bookkeeping.service.sru.SruYearSnapshot;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.print.dialog.SSSruReviewDialog;
import se.swedsoft.bookkeeping.print.report.SSSruAccountDiagramPrinter;

@Tag("integration")
class Ink2ReportRenderingTest {
    @Test
    void renderedPdfContainsModernFieldsSourceAndExactlyTheReviewedSnapshot() throws Exception {
        var accounts = List.of(account(1930, "59600.25"), account(4010, "200"), account(8010, "1000"),
            account(8090, "-1234567890.12"), account(8999, "1234566690.12"));
        var snapshot = new SruYearSnapshot(LocalDate.of(2025, 7, 1), LocalDate.of(2026, 6, 30), accounts, 42);
        var catalogue = Ink2RuleCatalogue.load();
        var result = new SruMappingReview(catalogue).calculate(accounts, Map.of(4010, "7511"));
        var accepted = new SSSruReviewDialog.Accepted(snapshot, result, Map.of(), Map.of(), false);
        var company = new SSNewCompany();
        company.setName("Bokfri Test AB");
        company.setCurrency(new SSCurrency("SEK", "Svensk krona"));
        company.setDeclarationType("ink2");
        var printer = new SSSruAccountDiagramPrinter(company, accepted);
        printer.generateReport();
        var print = printer.getPrinter();
        assertFalse(print.getPages().isEmpty());
        verifyPageGeometry(print);
        byte[] pdf = JasperExportManager.exportReportToPdf(print);
        try (var document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document).replace('\u00a0', ' ').replace('\u202f', ' ')
                    .replace('\u2212', '-');
            for (String expected : List.of("INK2", "7414", "7281", "7511", "8010", "8090", "2024-11-19", "2026", "59 600,25", "-1 234 567 890,12", "0,00",
                     "Spårbarhet", "debet", "kredit")) {
                assertTrue(text.contains(expected), expected + " missing from rendered PDF");
            }
            var stripper = new PDFTextStripper();
            stripper.setEndPage(1);
            String first = stripper.getText(document);
            int table = first.indexOf("Rad / SRU");
            assertTrue(table >= 0, "Table should start on the first page");
            String header = first.substring(0, table);
            for (String expected : List.of("Bokfri Test AB", "Räkenskapsschema", "2025-07-01 – 2026-06-30",
                    SSPrinter.reportDate().toString(), "Bokföringens valuta: SEK", "Senaste verifikat: 42", "inte en färdig deklaration",
                    "Sida 1 av " + document.getNumberOfPages())) {
                assertTrue(header.contains(expected), expected + " missing from the first-page header: " + header);
            }
            assertEquals(1, first.split("2025-07-01 – 2026-06-30", -1).length - 1);
            assertTrue(first.substring(table).contains("2.1 / 7201"));
            assertFalse(first.contains("SHA-256"));
            assertFalse(first.contains("https://"));

            stripper.setStartPage(document.getNumberOfPages());
            stripper.setEndPage(document.getNumberOfPages());
            String last = stripper.getText(document);
            assertFalse(last.contains("inte en färdig deklaration"));
            int source = last.indexOf("Källa och spårbarhet");
            assertTrue(source >= 0, "Source should be on the last page");
            assertTrue(text.indexOf("Källa och spårbarhet") > text.indexOf("Spårbarhet: kontosaldon"));
            String sourceDetails = last.substring(source);
            assertTrue(sourceDetails.contains(catalogue.version()));
            assertTrue(sourceDetails.replaceAll("\\s+", "").contains(catalogue.sourceUrl()));
            assertTrue(sourceDetails.contains(catalogue.sourceHash()));
        }
        assertTrue(company.getSruReportChoices().isEmpty());
    }

    @Test
    void unresolvedOrDifferentAccountSnapshotsCannotBePresentedAsReviewed() {
        var accounts = List.of(account(4010, "200"));
        var snapshot = new SruYearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts);
        var result = new SruMappingReview(Ink2RuleCatalogue.load()).calculate(accounts, Map.of());
        assertThrows(IllegalArgumentException.class,
            () -> new SSSruReviewDialog.Accepted(snapshot, result, Map.of(), Map.of(), false));
        var different = List.of(account(1930, "1"));
        var resolved = new SruMappingReview(Ink2RuleCatalogue.load()).calculate(different, Map.of());
        assertThrows(IllegalArgumentException.class,
            () -> new SSSruReviewDialog.Accepted(snapshot, resolved, Map.of(), Map.of(), false));
    }

    private static void verifyPageGeometry(JasperPrint print) {
        var elements = print.getPages().getFirst().getElements();
        var texts = elements.stream().filter(JRPrintText.class::isInstance).map(JRPrintText.class::cast).toList();
        var title = findText(texts, "Räkenskapsschema");
        var voucher = findText(texts, "Senaste verifikat: 42");
        assertTrue(voucher.getY() >= title.getY() + title.getHeight() + 10,
            "Latest voucher belongs on a separate row below the title");

        var firstHeading = findText(texts, "Rad / SRU");
        var firstCode = findText(texts, "2.1 / 7201");
        var amountHeading = findText(texts, "Belopp");
        assertTrue(firstCode.getX() >= 40, "Leave adequate space for the left margin");
        assertEquals(firstHeading.getX(), firstCode.getX());
        assertEquals(title.getX(), firstCode.getX());
        int rightEdge = amountHeading.getX() + amountHeading.getWidth();
        assertEquals(firstCode.getX(), print.getPageWidth() - rightEdge, "Equal left and right margins");
        assertEquals(rightEdge, voucher.getX() + voucher.getWidth());
        assertTrue(elements.stream().filter(JRPrintLine.class::isInstance).allMatch(line ->
            line.getX() == firstCode.getX() && line.getX() + line.getWidth() == rightEdge));
    }

    private static JRPrintText findText(List<JRPrintText> texts, String prefix) {
        return texts.stream().filter(text -> text.getFullText() != null && text.getFullText().startsWith(prefix))
            .findFirst().orElseThrow(() -> new AssertionError("Missing rendered text: " + prefix));
    }

    private static SruMappingReview.Account account(int number, String balance) {
        return new SruMappingReview.Account(number, "Account " + number, new BigDecimal(balance), null);
    }
}
