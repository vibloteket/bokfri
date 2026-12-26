package org.fribok.bookkeeping.service.payment;

import org.fribok.bookkeeping.dataformat.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction.*;

class NormalizedPaymentJournalServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    @Test
    void bothDirectionsRejectStaleAllocationAndRollBackLateFailureBeforeRetry(@TempDir Path temp) throws Exception {
        for (var direction : List.of(IN, OUT)) {
            boolean incoming = direction == IN;
            String table = incoming ? "inpayment" : "outpayment";
            String counter = table + "journal";
            String url = "jdbc:hsqldb:file:" + temp.resolve(table) + ";shutdown=true";
            try (var db = DriverManager.getConnection(url, "sa", "")) {
                seed(db, incoming);
                var service = new NormalizedPaymentJournalService(db, CLOCK);
                assertThatThrownBy(() -> service.plan(direction, 71, 12, DATE, DATE))
                        .hasMessageContaining("does not belong");
                assertThatThrownBy(() -> service.plan(direction, 71, 11, DATE.minusYears(1), DATE))
                        .hasMessageContaining("selected accounting year");
                var stale = service.plan(direction, 71, 11, DATE, DATE);
                assertThat(stale.preview().payments()).hasSize(1);
                try (var sql = db.createStatement()) {
                    sql.executeUpdate("UPDATE " + table + "_row SET invoice_number=8 WHERE invoice_number=7 AND " + table + "_id IN (SELECT p.id FROM " + table + " p JOIN company c ON c.id=p.company_id WHERE c.legacy_id=71)");
                }
                db.commit();
                assertThatThrownBy(() -> service.post(stale)).hasMessageContaining("stale");
                var plan = service.plan(direction, 71, 11, DATE, DATE);
                try (var sql = db.createStatement()) {
                    sql.execute("ALTER TABLE voucher ADD CONSTRAINT TEST_LEDGER_FAILURE CHECK (number <> 1)");
                }
                assertThatThrownBy(() -> service.post(plan)).isInstanceOf(SQLException.class)
                        .hasMessageContaining("TEST_LEDGER_FAILURE");
                try (var sql = db.createStatement()) {
                    sql.executeUpdate("UPDATE company SET name='Unrelated edit' WHERE legacy_id=72");
                }
                // Commit unrelated outer work, proving the service rolled back locally.
                db.commit();
                assertThat(new NormalizedRegisterStore(db).autoIncrementValue(71, counter)).isZero();
                assertThat(entered(db, incoming, 71)).isFalse();
                try (var sql = db.createStatement()) {
                    sql.execute("ALTER TABLE voucher DROP CONSTRAINT TEST_LEDGER_FAILURE");
                }
                assertThat(service.post(plan)).isEqualTo(plan.preview());
                db.commit();
            }
            try (var db = DriverManager.getConnection(url + ";ifexists=true", "sa", "")) {
                assertThat(entered(db, incoming, 71)).isTrue();
                assertThat(entered(db, incoming, 72)).isFalse();
                assertThat(new NormalizedRegisterStore(db).autoIncrementValue(71, counter)).isEqualTo(1);
                assertThat(new NormalizedRegisterStore(db).autoIncrementValue(72, counter)).isZero();
                var accounting = new NormalizedAccountingStore(db, CLOCK);
                for (var company : accounting.getCompanies()) {
                    accounting.setCurrentCompany(company);
                    var vouchers = accounting.getVouchers(accounting.getYears().getFirst());
                    if (company.getId() == 72) {
                        assertThat(company.getName()).isEqualTo("Unrelated edit");
                        assertThat(vouchers).isEmpty();
                    }
                    else {
                        assertThat(vouchers).hasSize(1);
                        assertThat(vouchers.getFirst().getRows()).hasSize(2).anySatisfy(row -> {
                            assertThat(row.getAccountNr()).isEqualTo(1930);
                            assertThat(row.getValue()).isEqualByComparingTo(incoming ? "25.00" : "-25.00");
                        });
                    }
                }
            }
        }
    }

    private static boolean entered(Connection db, boolean incoming, int company) throws SQLException {
        return incoming ? new NormalizedInpaymentStore(db).getInpayments(company).getFirst().isEntered()
                : new NormalizedOutpaymentStore(db).getOutpayments(company).getFirst().isEntered();
    }

    private static SSVoucher crossedDifference() {
        var snapshot = new SSVoucher(10, DATE);
        var crossed = new SSVoucherRow();
        crossed.setAccountNr(1930);
        crossed.setDebet(new BigDecimal("900.00"));
        crossed.setCrossed(true);
        snapshot.addVoucherRow(crossed);
        return snapshot;
    }

    private static void seed(Connection db, boolean incoming) throws Exception {
        db.setAutoCommit(false);
        new SchemaMigrationRunner(CLOCK).migrate(db, NormalizedSchemaMigrations.load());
        var writer = new NormalizedAccountingWriter(CLOCK);
        for (int id : List.of(71, 72)) {
            var company = new SSNewCompany();
            company.setId(id);
            company.setName("Company " + id);
            writer.addCompany(db, company);
            var year = new SSNewAccountingYear();
            year.setId(id - 60);
            year.setLocalFrom(DATE.withDayOfYear(1));
            year.setLocalTo(LocalDate.of(2026, 12, 31));
            var accounts = new SSAccountPlan();
            accounts.setAccounts(new ArrayList<>(List.of(new SSAccount(1510), new SSAccount(1930), new SSAccount(2440))));
            year.setAccountPlan(accounts);
            writer.addAccountingYear(db, id, year);
            if (incoming) {
                var payment = SSInpayment.forPersistence();
                payment.setNumber(1);
                payment.setLocalDate(DATE);
                payment.getDefaultAccounts().put(SSDefaultAccount.InPayment, 1930);
                payment.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, 1510);
                var row = new SSInpaymentRow();
                row.setInvoiceNr(7);
                row.setValue(new BigDecimal("25.00"));
                payment.setRows(List.of(row));
                payment.setDifference(crossedDifference());
                new NormalizedInpaymentStore(db).addInpayment(id, payment);
            } else {
                var payment = SSOutpayment.forPersistence();
                payment.setNumber(1);
                payment.setLocalDate(DATE);
                payment.getDefaultAccounts().put(SSDefaultAccount.OutPayment, 1930);
                payment.getDefaultAccounts().put(SSDefaultAccount.SupplierDebt, 2440);
                var row = new SSOutpaymentRow();
                row.setInvoiceNr(7);
                row.setValue(new BigDecimal("25.00"));
                payment.setRows(List.of(row));
                payment.setDifference(crossedDifference());
                new NormalizedOutpaymentStore(db).addOutpayment(id, payment);
            }
        }
        db.commit();
    }
}
