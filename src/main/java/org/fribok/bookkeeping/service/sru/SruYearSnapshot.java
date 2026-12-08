package org.fribok.bookkeeping.service.sru;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSVoucher;

/** Immutable annual report input. Opening balances belong only to balance-sheet accounts. */
public record SruYearSnapshot(
    LocalDate from, LocalDate to, List<SruMappingReview.Account> accounts, int lastVoucherNumber) {
    public SruYearSnapshot {
        if (from == null || to == null || from.isAfter(to)) {
            throw new InputError(Issue.YEAR_DATES, null);
        }
        accounts = List.copyOf(accounts);
    }

    public SruYearSnapshot(LocalDate from, LocalDate to, List<SruMappingReview.Account> accounts) {
        this(from, to, accounts, 0);
    }

    /** Stable validation codes, localized by the report UI rather than inside the calculation. */
    public enum Issue {
        YEAR_DATES,
        DUPLICATE_ACCOUNT,
        OPENING_AMOUNT,
        RESULT_OPENING_BALANCE,
        VOUCHER_DATE,
        MISSING_ACCOUNT,
        UNBALANCED_VOUCHER
    }

    public static final class InputError extends IllegalArgumentException {
        private final Issue issue;
        private final String detail;

        public InputError(Issue issue, Object detail) {
            super(issue + (detail == null ? "" : ": " + detail));
            this.issue = issue;
            this.detail = detail == null ? "" : detail.toString();
        }

        public Issue issue() {
            return issue;
        }
        public String detail() {
            return detail;
        }
    }

    /** Captures explicit vouchers once; subsequent review and printing must use this same snapshot. */
    public static SruYearSnapshot capture(SSNewAccountingYear year, List<SSVoucher> vouchers) {
        return capture(year, vouchers, false);
    }

    /** Includes unused accounts so suggestions can be prepared before the first posting. */
    public static SruYearSnapshot captureForMapping(SSNewAccountingYear year, List<SSVoucher> vouchers) {
        return capture(year, vouchers, true);
    }

    private static SruYearSnapshot capture(SSNewAccountingYear year, List<SSVoucher> vouchers, boolean includeUnused) {
        LocalDate from = year.getLocalFrom();
        LocalDate to = year.getLocalTo();
        if (from == null || to == null || from.isAfter(to)) {
            throw new InputError(Issue.YEAR_DATES, null);
        }
        var plan = new TreeMap<Integer, SSAccount>();
        for (SSAccount account : year.getAccounts()) {
            if (account.getNumber() == null || plan.put(account.getNumber(), account) != null) {
                throw new InputError(Issue.DUPLICATE_ACCOUNT, account.getNumber());
            }
        }
        var balances = new LinkedHashMap<Integer, BigDecimal>();
        for (var entry : year.getInBalance().entrySet()) {
            BigDecimal balance = entry.getValue();
            if (balance == null) {
                throw new InputError(Issue.OPENING_AMOUNT, null);
            }
            if (balance.signum() == 0) {
                continue;
            }
            int number = requireAccount(entry.getKey(), plan);
            if (number < 1000 || number >= 3000) {
                throw new InputError(Issue.RESULT_OPENING_BALANCE, number);
            }
            balances.merge(number, balance, BigDecimal::add);
        }
        int lastVoucherNumber = 0;
        for (SSVoucher voucher : List.copyOf(vouchers)) {
            lastVoucherNumber = Math.max(lastVoucherNumber, voucher.getNumber());
            LocalDate date = voucher.getLocalDate();
            if (date == null || date.isBefore(from) || date.isAfter(to)) {
                throw new InputError(Issue.VOUCHER_DATE, date);
            }
            BigDecimal voucherNet = BigDecimal.ZERO;
            for (var row : voucher.getRows()) {
                if (row.isCrossed()) {
                    continue;
                }
                BigDecimal debit = row.getDebet() == null ? BigDecimal.ZERO : row.getDebet();
                BigDecimal credit = row.getCredit() == null ? BigDecimal.ZERO : row.getCredit();
                if (debit.signum() == 0 && credit.signum() == 0) {
                    continue;
                }
                Integer number = row.getAccountNr();
                // Do not call getAccount(): it resolves through the globally active year/cache.
                if (number == null || !plan.containsKey(number)) {
                    throw new InputError(Issue.MISSING_ACCOUNT, number);
                }
                balances.merge(number, debit.subtract(credit), BigDecimal::add);
                voucherNet = voucherNet.add(debit).subtract(credit);
            }
            if (voucherNet.signum() != 0) {
                throw new InputError(Issue.UNBALANCED_VOUCHER, date);
            }
        }
        var result = new ArrayList<SruMappingReview.Account>();
        for (var entry : plan.entrySet()) {
            if (!includeUnused && !balances.containsKey(entry.getKey())) {
                continue; // Include activity even when the final net is zero.
            }
            var account = entry.getValue();
            result.add(new SruMappingReview.Account(
                entry.getKey(), account.getDescription(), balances.getOrDefault(entry.getKey(), BigDecimal.ZERO),
                account.getSRUCode()));
        }
        return new SruYearSnapshot(from, to, result, lastVoucherNumber);
    }

    /** Both the ledger closing entry and mapped result rows must reconcile; no result is fabricated or posted. */
    public boolean annualResultReconciles(SruMappingReview.Result result) {
        BigDecimal operating = accounts.stream()
                                   .filter(account -> account.number() >= 3000 && account.number() < 8990)
                                   .map(SruMappingReview.Account::debitNet)
                                   .reduce(BigDecimal.ZERO, BigDecimal::add)
                                   .negate();
        BigDecimal closing = accounts.stream()
                                 .filter(account -> account.number() >= 8990 && account.number() <= 8999)
                                 .map(SruMappingReview.Account::debitNet)
                                 .reduce(BigDecimal.ZERO, BigDecimal::add);
        var catalogue = SruRuleCatalogue.forVersion(result.version());
        return operating.compareTo(closing) == 0
            && catalogue.mappedOperatingProfit(result.fieldAmounts()).compareTo(closing) == 0
            && catalogue.declaredResult(result.fieldAmounts()).compareTo(closing) == 0
            && catalogue.additionalResultReconciles(accounts, result.fieldAmounts(), closing);
    }

    private static int requireAccount(SSAccount account, Map<Integer, SSAccount> plan) {
        if (account == null || account.getNumber() == null || !plan.containsKey(account.getNumber())) {
            throw new InputError(Issue.MISSING_ACCOUNT, account == null ? null : account.getNumber());
        }
        return account.getNumber();
    }
}
