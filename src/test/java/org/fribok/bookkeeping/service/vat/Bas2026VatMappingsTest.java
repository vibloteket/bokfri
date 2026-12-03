package org.fribok.bookkeeping.service.vat;

import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.money;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.voucher;
import static org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.year;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.LocalDate;
import java.util.List;
import org.fribok.bookkeeping.service.spreadsheet.AccountPlanSpreadsheetService;
import org.fribok.bookkeeping.service.vat.ExplicitVatSettlementIsolationTest.RawRow;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccountPlan;

class Bas2026VatMappingsTest {
    private static final List<String> FULL_PLANS = List.of("Aktiebolag", "Ekonomisk-forening",
            "Enskild-firma-ej-K1", "Handelsbolag-och-kommanditbolag",
            "Ideell-forening-stiftelse-och-trossamfund");
    private static final int[] NUMBERS = {4535, 4536, 4537, 4531, 4532, 4533, 4515, 4516,
            4517, 4545, 4546, 4547, 3108, 3105, 3308, 3305};
    private static final List<String> CODES = List.of("TFEU", "TFEU", "TFEU", "TFFU", "TFFU", "TFFU",
            "VFEU", "VFEU", "VFEU", "IBU1", "IBU2", "IBU3", "VTEU", "E", "FTEU", "OTTU");

    @Test
    void packagedFullPlansHaveReviewedVatMappingsWithoutInventingK1Accounts() throws Exception {
        for (String name : FULL_PLANS) {
            var plan = load(name);
            for (int i = 0; i < NUMBERS.length; i++) {
                var account = plan.getAccount(NUMBERS[i]);
                assertNotNull(account, name + ": " + NUMBERS[i]);
                assertEquals(CODES.get(i), account.getVATCode(), name + ": " + NUMBERS[i]);
            }
        }
        var k1 = load("Enskild-firma-K1");
        assertEquals(25, k1.getAccounts().size());
        assertEquals("MF", k1.getAccount(3100).getVATCode());
    }

    @Test
    void freshEuServicePurchaseFillsBox21WithoutChangingTaxOrSettlement() throws Exception {
        purchase(4535, 21);
    }

    @Test
    void freshNonEuServicePurchaseFillsBox22WithoutChangingTaxOrSettlement() throws Exception {
        purchase(4531, 22);
    }

    private void purchase(int number, int box) throws Exception {
        for (String name : FULL_PLANS) {
            var plan = load(name);
            var day = LocalDate.of(2026, 1, 15);
            var source = voucher(day, new RawRow(number, "100", null), new RawRow(1930, null, "100"),
                    new RawRow(2645, "25", null), new RawRow(2614, null, "25"));
            var settlement = new VatService(year(plan.getAccounts(), source), v -> {
                throw new AssertionError("Reporting/planning must not write");
            }).plan(day, day);
            var report = settlement.report();
            money("100", report.boxes().stream().filter(b -> b.number() == box).findFirst().orElseThrow().amount());
            money("25", report.boxes().stream().filter(b -> b.number() == 30).findFirst().orElseThrow().amount());
            money("25", report.boxes().stream().filter(b -> b.number() == 48).findFirst().orElseThrow().amount());
            money("0", report.vatToPayOrRefund());
            assertEquals(List.of(2614, 2645), settlement.voucher().getRows().stream()
                    .map(r -> r.getAccountNr()).sorted().toList());
        }
    }

    private SSAccountPlan load(String suffix) throws Exception {
        try (var input = getClass().getClassLoader().getResourceAsStream(
                "account/default/BAS-2026---" + suffix + ".xlsx")) {
            assertNotNull(input);
            return new AccountPlanSpreadsheetService().read(input);
        }
    }
}
