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
