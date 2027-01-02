package org.fribok.bookkeeping.cli;

import static org.junit.jupiter.api.Assertions.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Draft;
import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.DataFormatManager;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations;
import org.fribok.bookkeeping.dataformat.SchemaMigrationRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;

class VoucherCorrectTest {
    @Test
    void previewsThenPostsOneLinkedReversal(@TempDir Path temp) throws Exception {
        var db = Files.createDirectories(temp.resolve("db")).resolve("JFSDB");
        var url = "jdbc:hsqldb:file:" + db + ";shutdown=true";
        var clock = Clock.systemUTC();
        var date = LocalDate.of(2026, 3, 5);
        initialize(url, clock);
        long originalId;
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            var selection = owner.select(71, 11);
            var vouchers = selection.vouchers();
            vouchers.post(vouchers.preview(new Draft(date, "Original", List.of(
                    new Row(1930, BigDecimal.TEN, null), new Row(3010, null, BigDecimal.TEN)))));
            originalId = selection.voucherRegister().byNumber(1).id();
        }
        var preview = command(temp, "correct", "1", "--date", date.toString(), "--reason", "Duplicate", "--dry-run");
        assertEquals(0, preview.code(), preview.error());
        assertFalse(BokfriCli.jsonMapper().readTree(preview.output()).path("posted").asBoolean());
        assertNotEquals(0, command(temp, "show", "2").code());
        assertNotEquals(0, command(temp, "correct", "1", "--date", "2027-01-01", "--reason", "Wrong year", "--commit").code());
        var posted = command(temp, "correct", "1", "--date", date.toString(), "--reason", "Duplicate", "--commit");
        assertEquals(0, posted.code(), posted.error());
        assertNotEquals(0, command(temp, "correct", "1", "--date", date.toString(), "--reason", "Again", "--commit").code());
        var show = command(temp, "show", "2");
        assertEquals(0, show.code(), show.error());
        assertEquals(1, BokfriCli.jsonMapper().readTree(show.output()).path("corrects").asInt());
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            var register = owner.select(71, 11).voucherRegister();
            assertEquals(2, register.detail(originalId).header().correctedByNumber());
        }
    }

    @Test
    void postsExplicitAdjustmentInOpenPeriodWithoutRewritingLockedOriginal(@TempDir Path temp) throws Exception {
        var db = Files.createDirectories(temp.resolve("db")).resolve("JFSDB");
        var url = "jdbc:hsqldb:file:" + db + ";shutdown=true";
        var clock = Clock.systemUTC();
        initialize(url, clock);
        var date = LocalDate.of(2026, 3, 5);
        long originalId;
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            var selection = owner.select(71, 11);
            var vouchers = selection.vouchers();
            vouchers.post(vouchers.preview(new Draft(date, "Original", List.of(
                    new Row(1930, BigDecimal.TEN, null), new Row(3010, null, BigDecimal.TEN)))));
            originalId = selection.voucherRegister().byNumber(1).id();
        }
        var file = temp.resolve("adjustment.json");
        var draft = """
                {"date":"2026-03-05","description":"Partial refund","rows":[
                  {"account":1930,"credit":4},{"account":3010,"debit":%d}]}
                """;
        Files.writeString(file, draft.formatted(3));
        assertNotEquals(0, command(temp, "correct", "1", "--date", date.toString(), "--reason", "Partial refund",
                "--file", file.toString(), "--commit").code());
        Files.writeString(file, draft.formatted(4));
        var lock = date.plusDays(1);
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            owner.select(71, 11).advancePostingLock(null, lock, "Operator");
        }
        for (var closedDate : List.of(date, lock)) {
            Files.writeString(file, draft.formatted(4).replace(date.toString(), closedDate.toString()));
            var refused = command(temp, "correct", "1", "--date", closedDate.toString(), "--reason", "Partial refund",
                    "--file", file.toString(), "--commit");
            assertNotEquals(0, refused.code());
            assertTrue(refused.error().contains("Posting period locked"), refused.error());
        }
        var openDate = lock.plusDays(1);
        Files.writeString(file, draft.formatted(4).replace(date.toString(), openDate.toString()));
        var preview = command(temp, "correct", "1", "--date", openDate.toString(), "--reason", "Partial refund",
                "--file", file.toString(), "--dry-run");
        assertEquals(0, preview.code(), preview.error());
        var json = BokfriCli.jsonMapper().readTree(preview.output());
        assertTrue(json.has("adjustment"));
        assertEquals(-4, json.required("netDebitByAccount").required("1930").intValue());
        assertNotEquals(0, command(temp, "show", "2").code());
        var posted = command(temp, "correct", "1", "--date", openDate.toString(), "--reason", "Partial refund",
                "--file", file.toString(), "--commit");
        assertEquals(0, posted.code(), posted.error());
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            var selection = owner.select(71, 11);
            var register = selection.voucherRegister();
            var original = register.detail(originalId);
            var adjustment = register.detail(register.byNumber(2).id());
            assertEquals(2, original.header().correctedByNumber());
            assertEquals(originalId, adjustment.header().correctsId());
            assertEquals(0, BigDecimal.TEN.compareTo(original.rows().getFirst().debit()));
            assertEquals(0, BigDecimal.valueOf(4).compareTo(adjustment.rows().getFirst().credit()));
        }
    }

    @Test
    void listsNormalizedVoucherTotalsAndExportsTheSelectedCompany(@TempDir Path temp) throws Exception {
        var db = Files.createDirectories(temp.resolve("db")).resolve("JFSDB");
        var url = "jdbc:hsqldb:file:" + db + ";shutdown=true";
        var clock = Clock.systemUTC();
        initialize(url, clock);
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "sa", ""), clock)) {
            var vouchers = owner.select(71, 11).vouchers();
            vouchers.post(vouchers.preview(new Draft(LocalDate.of(2026, 3, 5), "Selected voucher", List.of(
                    new Row(1930, BigDecimal.TEN, null), new Row(3010, null, BigDecimal.TEN)))));
        }
        var pdf = temp.resolve("vouchers.pdf");
        var listed = command(temp, "list", "--output", pdf.toString());
        assertEquals(0, listed.code(), listed.error());
        var row = BokfriCli.jsonMapper().readTree(listed.output()).required("vouchers").get(0);
        assertEquals("10.00", row.required("debitTotal").asText());
        assertEquals("10.00", row.required("creditTotal").asText());
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf.toFile())) {
            var text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertTrue(text.contains("Reversal test"), text);
            assertTrue(text.contains("Selected voucher"), text);
            assertTrue(text.contains("1930"), text);
        }
    }

    private static void initialize(String url, Clock clock) throws Exception {
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            connection.setAutoCommit(false);
            new SchemaMigrationRunner(clock).migrate(connection, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(connection, 3);
            var writer = new NormalizedAccountingWriter(clock);
            var company = new SSNewCompany();
            company.setId(71);
            company.setName("Reversal test");
            writer.addCompany(connection, company);
            var year = new SSNewAccountingYear();
            year.setId(11);
            year.setLocalFrom(LocalDate.of(2026, 1, 1));
            year.setLocalTo(LocalDate.of(2026, 12, 31));
            var plan = new SSAccountPlan();
            plan.setAccounts(new ArrayList<>(List.of(new SSAccount(1930), new SSAccount(3010))));
            year.setAccountPlan(plan);
            writer.addAccountingYear(connection, company.getId(), year);
            connection.commit();
        }
    }

    private static Result command(Path data, String... args) {
        var argv = new ArrayList<>(List.of("--data-dir", data.toString(), "--company-id", "71", "--year-id", "11",
                "--format", "json", "voucher"));
        argv.addAll(List.of(args));
        var output = new StringWriter();
        var error = new StringWriter();
        int code = BokfriCli.execute(argv.toArray(String[]::new), new PrintWriter(output), new PrintWriter(error));
        return new Result(code, output.toString(), error.toString());
    }
    private record Result(int code, String output, String error) {}
}
