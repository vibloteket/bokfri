package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class Ink4MappingReviewTest {
    private static final Ink4RuleCatalogue CATALOGUE = Ink4RuleCatalogue.load();
    private final SruMappingReview review = new SruMappingReview(CATALOGUE);

    @Test
    void allFieldsMatchThePinnedBasWorkbook() throws Exception {
        assertEquals(60, CATALOGUE.fields().size());
        Ink2RuleCatalogueTest.assertWorkbookMatches("/sru/INK4_P1_Intervall-241119.xlsx", CATALOGUE);
    }

    @Test
    void signedInventoryFinancialAndAppropriationGroupsNetIndependently() {
        var result = review.calculate(List.of(account(4900, "-100"), account(4990, "40"), account(4960, "12"),
            account(8000, "90"), account(8090, "-40"), account(8100, "-9"), account(8190, "9"),
            account(8810, "-15"), account(8890, "25")), Map.of());
        assertFalse(result.requiresReview());
        expect(result, "7411", "60");
        expect(result, "7510", "0");
        expect(result, "7512", "12");
        expect(result, "7518", "50");
        expect(result, "7415", "0");
        expect(result, "7519", "0");
        expect(result, "7427", "0");
        expect(result, "7537", "10");
        var reverse = review.calculate(List.of(account(4900, "100"), account(8810, "-20")), Map.of());
        expect(reverse, "7510", "100");
        expect(reverse, "7427", "20");
    }

    @Test
    void purchasesNeedAChoiceAndSuggestionsStaySeparateFromInk2() {
        var snapshot = snapshot(List.of(account(4010, "80"), account(8999, "-80"), account(2019, "80")));
        var saved = Map.of("ink2/bas-ink2-2024-11-19/4010", "7512");
        var model = new SruReviewModel(CATALOGUE, snapshot, saved);
        assertFalse(model.mappingsResolved());
        assertEquals(Set.of("7511", "7512"), model.result().assignments().getFirst().candidates());
        assertTrue(model.choices().stream().noneMatch(choice -> "7314".equals(choice.id())));
        var rawInvalid = Map.of(SruReviewModel.key(CATALOGUE, 4010), "7314");
        assertFalse(new SruReviewModel(CATALOGUE, snapshot, rawInvalid).canAccept());
        var choice = model.choices().stream().filter(c -> "7511".equals(c.id())).findFirst().orElseThrow();
        model.setValueAt(choice, 0, 5);
        assertTrue(model.canAccept());
        assertEquals("7511", model.mergeSuggestions(saved).get(SruReviewModel.key(CATALOGUE, 4010)));
        assertEquals("7512", model.mergeSuggestions(saved).get("ink2/bas-ink2-2024-11-19/4010"));
        assertThrows(IllegalArgumentException.class,
            () -> review.calculate(snapshot.accounts(), Map.of(4010, "7314")));
    }

    @Test
    void partnerCapitalAndClosingResultProduceTheCorrectSplitWithoutAnInventedSubtotal() {
        for (int sign : List.of(1, -1)) {
            var accounts = List.of(account(2010, "-300"), account(2011, "30"), account(2027, "-10"),
                account(2019, Integer.toString(-120 * sign)), account(2029, Integer.toString(20 * sign)),
                account(3010, Integer.toString(-100 * sign)), account(8999, Integer.toString(100 * sign)));
            var result = review.calculate(accounts, Map.of());
            assertFalse(result.requiresReview());
            assertTrue(snapshot(accounts).annualResultReconciles(result));
            expect(result, "7310", "300");
            expect(result, "7311", "-20");
            expect(result, "7312", sign == 1 ? "100" : "0");
            expect(result, "7313", sign == -1 ? "100" : "0");
            expect(result, "7450", sign == 1 ? "100" : "0");
            expect(result, "7550", sign == -1 ? "100" : "0");
            assertFalse(result.fieldAmounts().containsKey("7314"));
        }
    }

    @Test
    void missingOrStalePartnerClosingCannotBeReplacedByAManualMapping() {
        var accounts = new ArrayList<>(List.of(account(3010, "-100"), account(8999, "100"), account(2010, "-100")));
        assertFalse(snapshot(accounts).annualResultReconciles(review.calculate(accounts, Map.of(2010, "7312"))));
        accounts.add(account(2019, "-80"));
        assertFalse(snapshot(accounts).annualResultReconciles(review.calculate(accounts, Map.of())));
        accounts.set(3, account(2019, "-100"));
        assertTrue(snapshot(accounts).annualResultReconciles(review.calculate(accounts, Map.of())));
        var staleCode = List.of(new SruMappingReview.Account(2019, "Partner", new BigDecimal("-100"), "7313"));
        assertTrue(review.calculate(staleCode, Map.of()).requiresReview());
        expect(review.calculate(staleCode, Map.of(), Set.of(2019)), "7312", "100");
    }

    private static void expect(SruMappingReview.Result result, String code, String amount) {
        assertEquals(new BigDecimal(amount), result.fieldAmounts().get(code), code);
    }

    private static SruYearSnapshot snapshot(List<SruMappingReview.Account> accounts) {
        return new SruYearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts);
    }

    private static SruMappingReview.Account account(int number, String balance) {
        return new SruMappingReview.Account(number, "Account " + number, new BigDecimal(balance), null);
    }
}
