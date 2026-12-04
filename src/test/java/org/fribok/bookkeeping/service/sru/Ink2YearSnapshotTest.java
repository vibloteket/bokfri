package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;

class Ink2YearSnapshotTest {
    @Test
    void explicitYearAndRowsAreCapturedWithoutGlobalDatabaseOrCachedAccountMappings() {
        var year = year();
        var bank = year.getAccounts().getFirst();
        year.setInBalance(Map.of(bank, new BigDecimal("500")));
        var voucher = voucher(year.getLocalFrom());
        voucher.setNumber(42);
        voucher.addVoucherRow(row(1930, "100", null));
        voucher.addVoucherRow(row(3010, null, "100"));
        var crossed = row(9999, "999", null);
        crossed.setCrossed(true);
        voucher.addVoucherRow(crossed);
        var snapshot = SruYearSnapshot.capture(year, List.of(voucher));
        assertEquals(42, snapshot.lastVoucherNumber());
        assertEquals(year.getLocalFrom(), snapshot.from());
        assertEquals(year.getLocalTo(), snapshot.to());
        assertEquals(List.of(1930, 3010), snapshot.accounts().stream().map(SruMappingReview.Account::number).toList());
        assertEquals(0, new BigDecimal("600").compareTo(snapshot.accounts().getFirst().debitNet()));
        assertEquals(0, new BigDecimal("-100").compareTo(snapshot.accounts().getLast().debitNet()));
        year.getAccounts().getLast().setSRUCode("future-code");
        voucher.getRows().clear();
        assertEquals("7410", snapshot.accounts().getLast().storedSruCode());
        assertEquals(0, new BigDecimal("-100").compareTo(snapshot.accounts().getLast().debitNet()));
    }

    @Test
    void resultOpeningBalancesAndOutOfYearVouchersCannotLeakIntoTheUnderlay() {
        var year = year();
        year.setInBalance(Map.of(year.getAccounts().getLast(), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> SruYearSnapshot.capture(year, List.of()));
        year.setInBalance(Map.of());
        assertThrows(IllegalArgumentException.class,
            () -> SruYearSnapshot.capture(year, List.of(voucher(year.getLocalTo().plusDays(1)))));
        assertThrows(IllegalArgumentException.class,
            () -> SruYearSnapshot.capture(year, List.of(voucher(year.getLocalFrom().minusDays(1)))));
    }

    @Test
    void netZeroActivityRemainsReviewableWhileUnusedAccountsStayOut() {
        var year = year();
        var voucher = voucher(year.getLocalTo());
        voucher.addVoucherRow(row(3010, "100", "100"));
        var snapshot = SruYearSnapshot.capture(year, List.of(voucher));
        assertEquals(1, snapshot.accounts().size());
        assertEquals(3010, snapshot.accounts().getFirst().number());
        assertEquals(0, snapshot.accounts().getFirst().debitNet().signum());
        assertTrue(new SruReviewModel(Ink2RuleCatalogue.load(), snapshot, Map.of()).canAccept());
    }

    @Test
    void missingAccountsAndUnbalancedVouchersStopInsteadOfSilentlyDroppingAmounts() {
        var year = year();
        var voucher = voucher(year.getLocalFrom());
        voucher.addVoucherRow(row(1930, "1", null));
        assertThrows(IllegalArgumentException.class, () -> SruYearSnapshot.capture(year, List.of(voucher)));
        voucher.addVoucherRow(row(9999, null, "1"));
        assertThrows(IllegalArgumentException.class, () -> SruYearSnapshot.capture(year, List.of(voucher)));
    }

    private static SSNewAccountingYear year() {
        var year = new SSNewAccountingYear();
        year.setLocalFrom(LocalDate.of(2025, 7, 1));
        year.setLocalTo(LocalDate.of(2026, 6, 30));
        var plan = new SSAccountPlan();
        for (int number : new int[] {1930, 3010}) {
            var account = new SSAccount(number);
            account.setSRUCode(number == 1930 ? "7281" : "7410");
            plan.getAccounts().add(account);
        }
        year.setAccountPlan(plan);
        return year;
    }

    private static SSVoucher voucher(LocalDate date) {
        var voucher = new SSVoucher();
        voucher.setLocalDate(date);
        return voucher;
    }

    private static SSVoucherRow row(int number, String debit, String credit) {
        var row = new SSVoucherRow();
        row.setAccountNr(number);
        row.setDebet(debit == null ? null : new BigDecimal(debit));
        row.setCredit(credit == null ? null : new BigDecimal(credit));
        return row;
    }
}
