package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class Ink2RuleCatalogueTest {
    @Test
    void everyTranscribedFieldMatchesThePinnedUnmodifiedBasWorkbook() throws Exception {
        byte[] source;
        try (var stream = getClass().getResourceAsStream("/sru/INK2_P1_intervall-241119.xlsx")) {
            assertNotNull(stream);
            source = stream.readAllBytes();
        }
        assertEquals(Ink2RuleCatalogue.SOURCE_SHA256,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source)));
        var entries = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(source))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        var strings = new ArrayList<String>();
        var shared = xml(entries.get("xl/sharedStrings.xml")).getElementsByTagName("si");
        for (int i = 0; i < shared.getLength(); i++) {
            strings.add(shared.item(i).getTextContent());
        }
        var rows = xml(entries.get("xl/worksheets/sheet1.xml")).getElementsByTagName("row");
        var expected = new ArrayList<Ink2RuleCatalogue.Field>();
        String declarationRow = null;
        String description = null;
        for (int i = 0; i < rows.getLength(); i++) {
            var row = (Element) rows.item(i);
            var cells = row.getElementsByTagName("c");
            var values = new HashMap<String, String>();
            for (int j = 0; j < cells.getLength(); j++) {
                var cell = (Element) cells.item(j);
                var value = cell.getElementsByTagName("v");
                if (value.getLength() == 0) {
                    continue;
                }
                String text = value.item(0).getTextContent();
                if (cell.getAttribute("t").equals("s")) {
                    text = strings.get(Integer.parseInt(text));
                }
                values.put(cell.getAttribute("r").replaceAll("[0-9]", ""), text.strip());
            }
            String code = values.get("A");
            if (code == null || !code.matches("[0-9]{4}")) {
                continue;
            }
            if (values.containsKey("B")) {
                declarationRow = values.get("B");
            }
            if (values.containsKey("C")) {
                description = values.get("C");
            }
            expected.add(new Ink2RuleCatalogue.Field(
                    Integer.parseInt(row.getAttribute("r")), code, declarationRow, description, values.get("D")));
        }
        assertEquals(84, expected.size());
        assertEquals(expected, List.copyOf(Ink2RuleCatalogue.load().fields().values()));
    }

    @Test
    void newReviewLabelsAndLegacyCompanyLabelsRetainTheirSwedishEncoding() {
        var bundle = se.swedsoft.bookkeeping.gui.util.SSBundle.getBundle();
        assertEquals("Företagsinställningar", bundle.getString("companyframe.editcurrent.title"));
        assertEquals("Granska räkenskapsschema – INK2", bundle.getString("ink2review.title"));
        assertEquals("Räkenskapsår (ISO-datum)", bundle.getString("ink2review.report_year"));
    }

    @Test
    void sourceExpressionsKeepTheConditionalAndUnconditionalPartsSeparate() {
        var segments = Ink2RuleCatalogue.load().segments();
        assertTrue(segments.stream().anyMatch(segment
                -> segment.fieldCode().equals("7420") && segment.sign() == 1
                        && segment.accounts().equals(java.util.Set.of(8810))));
        assertTrue(segments.stream().anyMatch(segment
                -> segment.fieldCode().equals("7420") && segment.sign() == 0
                        && segment.accounts().equals(java.util.Set.of(8819))));
        assertTrue(segments.stream()
                        .filter(segment -> segment.fieldCode().equals("7415"))
                        .noneMatch(segment -> segment.accounts().contains(8113)));
    }

    private static org.w3c.dom.Document xml(byte[] source) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(source));
    }
}
