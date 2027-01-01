package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedOutpaymentStore;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedPaymentExchangeDifferenceTest {
    @Test
    void foreignCurrencySettlementReconcilesBothControlAccountsAfterReopen(@TempDir Path temp) throws Exception {
        var date = LocalDate.of(2026, 3, 1);
        var amount = new BigDecimal("100");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("exchange-difference");
        var incoming = Map.of(1510, "-1000", 1930, "1100", 3960, "-100");
        var outgoing = Map.of(2440, "1000", 1930, "-1100", 7960, "100");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            NormalizedPaymentBankFeeTest.prepare(fixture);
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES ('EUR',10)");
                sql.executeUpdate("UPDATE customer_invoice SET currency_code='EUR', currency_rate=10 WHERE id=" + fixture.customer);
                sql.executeUpdate("UPDATE supplier_invoice SET currency_code='EUR', currency_rate=10 WHERE id=" + fixture.supplier);
                for (var account : Map.of("CurrencyProfit", 3960, "CurrencyLoss", 7960).entrySet()) {
                    sql.executeUpdate("INSERT INTO account(accounting_year_id,number,active,project_required,result_unit_required) "
                            + "SELECT id," + account.getValue() + ",TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
                    sql.executeUpdate("INSERT INTO company_default_account SELECT id,'" + account.getKey() + "',"
                            + account.getValue() + " FROM company WHERE legacy_id=71");
                }
            }
            fixture.anchor.commit();
            var active = owner.select(71, 11);
            for (var direction : NormalizedPaymentRegistrationService.Direction.values()) {
                boolean in = direction == NormalizedPaymentRegistrationService.Direction.IN;
                var draft = new NormalizedPaymentRegistrationService.Draft(direction, date, "Foreign settlement",
                        List.of(new NormalizedPaymentRegistrationService.Allocation(
                                in ? fixture.customer : fixture.supplier, amount, new BigDecimal("11"))));
                active.registerPayment(active.previewPayment(draft));
                var review = active.previewPaymentJournal(NormalizedPaymentJournalService.Direction.valueOf(direction.name()), date, date);
                assertEquals(in ? incoming : outgoing, review.journal().rows().stream().collect(Collectors.toMap(
                        NormalizedPaymentJournalService.Row::account, row -> net(row.debit(), row.credit()))));
                active.postPaymentJournal(review);
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            assertEquals(0, amount.compareTo(new NormalizedInvoiceStore(db).inpaymentSum(71, 1)));
            assertEquals(0, amount.compareTo(new NormalizedOutpaymentStore(db).outpaymentSum(71, 1)));
            var store = new NormalizedAccountingStore(db, clock);
            store.setCurrentCompany(store.getCompanies().getFirst());
            var vouchers = store.getVouchers(store.getYears().getFirst());
            assertEquals(List.of(incoming, outgoing), vouchers.stream().map(voucher -> voucher.getRows().stream()
                    .collect(Collectors.toMap(row -> row.getAccountNr(), row -> net(row.getDebet(), row.getCredit())))).toList());
        }
    }

    private static String net(BigDecimal debit, BigDecimal credit) {
        return (debit == null ? BigDecimal.ZERO : debit).subtract(credit == null ? BigDecimal.ZERO : credit)
                .stripTrailingZeros().toPlainString();
    }
}
