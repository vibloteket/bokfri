package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingWriter;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSVoucher;

class NormalizedPaymentJournalLinkTest {
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    @Test
    void journalLinksSurviveRestartAndBlockStandaloneMutation(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("journal-links");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            var active = owner.select(71, 11);
            for (var direction : NormalizedPaymentRegistrationService.Direction.values()) {
                long invoice = direction == NormalizedPaymentRegistrationService.Direction.IN ? f.customer : f.supplier;
                var draft = new NormalizedPaymentRegistrationService.Draft(direction, DATE, "Payment",
                        List.of(new NormalizedPaymentRegistrationService.Allocation(invoice, new BigDecimal("25"), null)));
                active.registerPayment(active.previewPayment(draft));
                var journal = active.previewPaymentJournal(NormalizedPaymentJournalService.Direction.valueOf(direction.name()), DATE, DATE);
                var before = f.snapshot();
                assertEquals("0", f.value("SELECT COUNT(*) FROM "
                        + (direction == NormalizedPaymentRegistrationService.Direction.IN ? "inpayment" : "outpayment") + "_journal_link"));
                assertEquals(before, f.snapshot());
                var posted = active.postPaymentJournal(journal);
                String table = direction == NormalizedPaymentRegistrationService.Direction.IN ? "inpayment" : "outpayment";
                assertEquals("1", f.value("SELECT COUNT(*) FROM " + table + "_journal_link l JOIN " + table
                        + " p ON p.id=l." + table + "_id JOIN voucher v ON v.id=l.voucher_id "
                        + "JOIN accounting_year y ON y.id=l.accounting_year_id JOIN company c ON c.id=l.company_id "
                        + "WHERE p.entered AND c.legacy_id=71 AND y.legacy_id=11 AND v.number=" + posted.voucherNumber()
                        + " AND l.journal_number=" + posted.journalNumber()
                        + " AND l.period_from=DATE '2026-03-01' AND l.period_to=DATE '2026-03-01'"));
                long voucherId = Long.parseLong(f.value("SELECT voucher_id FROM " + table + "_journal_link"));
                var snapshot = f.snapshot();
                assertThrows(SQLException.class, () -> active.vouchers().previewReversal(voucherId, DATE, "Do not detach payment"));
                var writer = new NormalizedAccountingWriter(clock);
                assertThrows(SQLException.class, () -> writer.updateVoucher(f.anchor, 11, new SSVoucher(posted.voucherNumber(), DATE)));
                assertThrows(SQLException.class, () -> writer.deleteVoucher(f.anchor, 11, posted.voucherNumber()));
                var replacement = new SSNewAccountingYear(); replacement.setId(11);
                assertThrows(SQLException.class, () -> writer.replaceAccountingYear(f.anchor, replacement));
                assertEquals(snapshot, f.snapshot());
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            for (String table : List.of("inpayment", "outpayment")) {
                try (var sql = db.createStatement(); var rows = sql.executeQuery("SELECT COUNT(*) FROM " + table + "_journal_link")) {
                    assertTrue(rows.next()); assertEquals(1, rows.getInt(1));
                }
            }
        }
    }

    @Test
    void linkInsertionFailureRollsBackPaymentCounterAndLedger() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            var active = owner.select(71, 11);
            var draft = new NormalizedPaymentRegistrationService.Draft(NormalizedPaymentRegistrationService.Direction.IN,
                    DATE, "Payment", List.of(new NormalizedPaymentRegistrationService.Allocation(f.customer, new BigDecimal("25"), null)));
            active.registerPayment(active.previewPayment(draft));
            var journal = active.previewPaymentJournal(NormalizedPaymentJournalService.Direction.IN, DATE, DATE);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE inpayment_journal_link ADD CONSTRAINT fail_link CHECK(journal_number<>1)");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(SQLException.class, () -> active.postPaymentJournal(journal));
            assertEquals(before, f.snapshot());
            assertTrue(active.isActive());
            assertFalse(owner.isBlocked());
        }
    }
    @Test
    void multiplePaymentsShareTheExactJournalLink() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            NormalizedPaymentBankFeeTest.prepare(f);
            var active = owner.select(71, 11);
            var draft = new NormalizedPaymentRegistrationService.Draft(NormalizedPaymentRegistrationService.Direction.IN,
                    DATE, "Payment", List.of(new NormalizedPaymentRegistrationService.Allocation(f.customer, new BigDecimal("25"), null)));
            active.registerPayment(active.previewPayment(draft));
            active.registerPayment(active.previewPayment(draft));
            active.postPaymentJournal(active.previewPaymentJournal(NormalizedPaymentJournalService.Direction.IN, DATE, DATE));
            assertEquals("2", f.value("SELECT COUNT(*) FROM inpayment_journal_link"));
            assertEquals("1", f.value("SELECT COUNT(DISTINCT voucher_id) FROM inpayment_journal_link"));
            assertEquals("50.000000000000000000000000000000", f.value("SELECT SUM(value) FROM inpayment_row"));
        }
    }

    @Test
    void upgradingAnOlderCatalogDoesNotInventLinksForHistoricalPayments(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("v26");
        var migrations = org.fribok.bookkeeping.dataformat.NormalizedSchemaMigrations.load();
        try (var db = DriverManager.getConnection(url + ";shutdown=true", "SA", "")) {
            new org.fribok.bookkeeping.dataformat.SchemaMigrationRunner(NormalizedApplicationOwnerTest.CLOCK)
                    .migrate(db, migrations.subList(0, 26));
            try (var sql = db.createStatement()) {
                sql.executeUpdate("INSERT INTO company(id,legacy_id,name) VALUES(71,71,'Existing')");
                sql.executeUpdate("INSERT INTO inpayment(id,legacy_id,company_id,number,payment_date,text,entered) "
                        + "VALUES(71,71,71,1,DATE '2026-03-01','Historical',TRUE)");
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            new org.fribok.bookkeeping.dataformat.SchemaMigrationRunner(NormalizedApplicationOwnerTest.CLOCK)
                    .migrate(db, migrations);
            try (var sql = db.createStatement(); var rows = sql.executeQuery("SELECT COUNT(*) FROM inpayment_journal_link")) {
                assertTrue(rows.next()); assertEquals(0, rows.getInt(1));
            }
            try (var sql = db.createStatement(); var rows = sql.executeQuery("SELECT text,entered FROM inpayment WHERE id=71")) {
                assertTrue(rows.next()); assertEquals("Historical", rows.getString(1)); assertTrue(rows.getBoolean(2));
            }
        }
    }

}
