package org.fribok.bookkeeping.service.vat;

import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.account;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.credit;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.debit;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.money;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.voucher;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.year;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.RawRow;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.calc.util.SSVATUtil;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSVoucher;

class VatSettlementReverseChargeTest {
    private static final LocalDate DAY = LocalDate.of(2026, 1, 15);

    @Test
    void rate25ClearsWithoutReceivable() {
        equalReverseChargeAndInputVatClearWithoutReceivable(2614, "U1MI", 30);
    }

    @Test
    void rate12ClearsWithoutReceivable() {
        equalReverseChargeAndInputVatClearWithoutReceivable(2624, "U2MI", 31);
    }

    @Test
    void rate6ClearsWithoutReceivable() {
        equalReverseChargeAndInputVatClearWithoutReceivable(2634, "U3MI", 32);
    }

    private void equalReverseChargeAndInputVatClearWithoutReceivable(int number, String code, int box) {
        for (int sign : List.of(1, -1)) {
            var accounts = List.of(
                    account(4535, "TFEU"), account(1930, ""), account(number, code), account(2645, "I"),
                    account(1650, "R1"), account(2650, "R2"), account(3740, "A"));
            var source = voucher(DAY, row(4535, 100 * sign), row(1930, -100 * sign),
                    row(number, -25 * sign), row(2645, 25 * sign));
            var service = new VatService(year(accounts, source), v -> {
                throw new AssertionError("Planning must not write");
            });
            var plan = service.plan(DAY, DAY);
            money(Integer.toString(100 * sign), box(plan.report(), 21));
            money(Integer.toString(25 * sign), box(plan.report(), box));
            money(Integer.toString(25 * sign), box(plan.report(), 48));
            money("0", plan.report().vatToPayOrRefund());
            assertEquals(2, plan.voucher().getRows().size());
            money(Integer.toString(25 * sign), netDebit(plan.voucher(), number));
            money(Integer.toString(-25 * sign), netDebit(plan.voucher(), 2645));
            money("0", netDebit(plan.voucher(), 1650));
            money("0", netDebit(plan.voucher(), 2650));
            money("0", netDebit(plan.voucher(), 3740));
            assertEquals(0, debit(plan.voucher()).compareTo(credit(plan.voucher())));
            assertEquals(0, plan.voucher().getNumber());
            money(Integer.toString(-25 * sign), netDebit(source, number));
        }
    }

    @Test
    void mixedPayable() {
        mixedOrdinaryAndReverseChargeVatUsesCorrectControlAccount(1);
    }

    @Test
    void mixedRefund() {
        mixedOrdinaryAndReverseChargeVatUsesCorrectControlAccount(-1);
    }

    private void mixedOrdinaryAndReverseChargeVatUsesCorrectControlAccount(int sign) {
        var accounts = List.of(account(2610, "U1"), account(2614, "U1MI"), account(2624, "U2MI"),
                account(2634, "U3MI"), account(2645, "I"), account(1930, ""),
                account(1650, "R1"), account(2650, "R2"), account(3740, "A"));
        var source = voucher(DAY, row(2610, -100 * sign), row(2614, -25 * sign),
                row(2624, -12 * sign), row(2634, -6 * sign), row(2645, 40 * sign), row(1930, 103 * sign));
        var plan = new VatService(year(accounts, source), v -> {
            throw new AssertionError("Planning must not write");
        }).plan(DAY, DAY);
        money(Integer.toString(103 * sign), plan.report().vatToPayOrRefund());
        for (int number : List.of(2610, 2614, 2624, 2634, 2645)) {
            assertEquals(0, netDebit(source, number).negate().compareTo(netDebit(plan.voucher(), number)));
        }
        money(Integer.toString(-103 * sign), netDebit(plan.voucher(), sign > 0 ? 2650 : 1650));
        assertEquals(6, plan.voucher().getRows().size());
        assertEquals(0, debit(plan.voucher()).compareTo(credit(plan.voucher())));
    }

    @Test
    void helperRate25() {
        vatAmountHelpersIncludeReverseChargeWithoutChangingLegacyCodes("U1MI");
    }

    @Test
    void helperRate12() {
        vatAmountHelpersIncludeReverseChargeWithoutChangingLegacyCodes("U2MI");
    }

    @Test
    void helperRate6() {
        vatAmountHelpersIncludeReverseChargeWithoutChangingLegacyCodes("U3MI");
    }

    private void vatAmountHelpersIncludeReverseChargeWithoutChangingLegacyCodes(String code) {
        for (int sign : List.of(1, -1)) {
            Map<SSAccount, BigDecimal> balances = new HashMap<>();
            balances.put(account(2614, code), BigDecimal.valueOf(25 * sign));
            balances.put(account(2645, "I"), BigDecimal.valueOf(-25 * sign));
            money("0", SSVATUtil.getVatToPayOrRetrieve(balances));
            money("0", SSVATUtil.getVatToPayOrRetrieveRounded(balances));
            int number = 2700;
            for (String legacy : List.of("U1", "U2", "U3", "UVL", "UEU", "UTFU", "IVL",
                    "UI1", "UI2", "UI3")) {
                balances.put(account(number++, legacy), BigDecimal.valueOf(sign));
            }
            balances.put(account(4535, "TFEU"), BigDecimal.valueOf(999));
            money(Integer.toString(10 * sign), SSVATUtil.getVatToPayOrRetrieve(balances));
            money(Integer.toString(10 * sign), SSVATUtil.getVatToPayOrRetrieveRounded(balances));
        }
    }

    private static RawRow row(int number, int netDebit) {
        return new RawRow(number, netDebit > 0 ? Integer.toString(netDebit) : null,
                netDebit < 0 ? Integer.toString(-netDebit) : null);
    }

    private static BigDecimal box(VatReport report, int number) {
        return report.boxes().stream().filter(b -> b.number() == number).findFirst().orElseThrow().amount();
    }

    private static BigDecimal netDebit(SSVoucher voucher, int number) {
        return voucher.getRows().stream().filter(r -> r.getAccountNr().equals(number))
                .map(r -> (r.getDebet() == null ? BigDecimal.ZERO : r.getDebet())
                        .subtract(r.getCredit() == null ? BigDecimal.ZERO : r.getCredit()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
