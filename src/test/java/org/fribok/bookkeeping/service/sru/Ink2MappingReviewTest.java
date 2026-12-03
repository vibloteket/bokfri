package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class Ink2MappingReviewTest {
    private final Ink2RuleCatalogue catalogue = Ink2RuleCatalogue.load();
    private final Ink2MappingReview review = new Ink2MappingReview(catalogue);

    @Test
    void fixedBalanceAndResultFieldsUseTheirOwnAccountingOrientation() {
        var result =
                calculate(account(1930, "1000"), account(2081, "-500"), account(3010, "-200"), account(5010, "75"));
        amount(result, "7281", "1000");
        amount(result, "7301", "500");
        amount(result, "7410", "200");
        amount(result, "7513", "75");
        assertFalse(result.requiresReview());
    }

    @Test
    void conditionalAccountsNetTogetherRatherThanChoosingFieldsIndividually() {
        var result = calculate(account(8010, "1000"), account(8090, "-1300"));
        amount(result, "7414", "300");
        amount(result, "7518", "0");
        assertEquals(List.of("7414", "7414"),
                result.assignments().stream().map(Ink2MappingReview.Assignment::fieldCode).toList());
        assertEquals(0, new BigDecimal("300").compareTo(result.groups().getFirst().net()));
        assertFalse(result.requiresReview());
    }

    @Test
    void negativeAndZeroGroupNetsSelectNegativeFieldOrNeither() {
        var negative = calculate(account(8010, "1300"), account(8090, "-1000"));
        amount(negative, "7518", "300");
        amount(negative, "7414", "0");
        var zero = calculate(account(8010, "1000"), account(8090, "-1000"));
        assertNull(zero.groups().getFirst().fieldCode());
        assertTrue(zero.assignments().stream().allMatch(row -> row.status() == Ink2MappingReview.Status.ZERO_GROUP));
        assertFalse(zero.requiresReview());
    }

    @Test
    void allSymmetricSourceSignPairsWorkInBothDirectionsAndAtZero() {
        for (int account : new int[] {4900, 8010, 8110, 8113, 8210, 8810, 8850, 8999}) {
            for (String balance : List.of("10", "-10", "0")) {
                var result = calculate(account(account, balance));
                assertFalse(result.requiresReview(), account + " / " + balance);
                assertEquals(1, result.groups().size());
                if (!balance.equals("0")) {
                    var group = result.groups().getFirst();
                    amount(result, group.fieldCode(), "10");
                }
            }
        }
    }

    @Test
    void yearEndClosingProfitUsesDebitPositive899xUnlikeFinancialIncomeNetting() {
        var profit = calculate(account(8999, "100"));
        amount(profit, "7450", "100");
        amount(profit, "7550", "0");
        assertEquals(Ink2MappingReview.Basis.DEBIT_MINUS_CREDIT, profit.groups().getFirst().basis());
        var loss = calculate(account(8999, "-100"));
        amount(loss, "7550", "100");
        amount(loss, "7450", "0");
    }

    @Test
    void sourceExclusionsAndFixedTermsAreNotSwallowedByNearbyConditionalGroups() {
        var result = calculate(account(8810, "100"), account(8819, "-500"), account(8070, "30"), account(8113, "-40"));
        amount(result, "7525", "100");
        amount(result, "7420", "500");
        amount(result, "7521", "30");
        amount(result, "7423", "40");
        amount(result, "7415", "0");
        assertFalse(result.requiresReview());
    }

    @Test
    void businessDependentPurchasesRequireChoiceButKnownStoredChoiceIsPreserved() {
        var source = new Ink2MappingReview.Account(4535, "Purchase", new BigDecimal("120"), "7512");
        var result = review.calculate(List.of(source, account(4010, "200")), Map.of());
        amount(result, "7512", "120");
        assertEquals(Ink2MappingReview.Status.EXISTING_CHOICE, result.assignments().getFirst().status());
        assertEquals("7512", source.storedSruCode());
        assertTrue(result.requiresReview());
        var chosen = review.calculate(List.of(source, account(4010, "200")), Map.of(4010, "7511"));
        amount(chosen, "7511", "200");
        assertFalse(chosen.requiresReview());
    }

    @Test
    void rangeEndpointsDoNotGuessUnlistedAccountsIntoASimilarGroup() {
        var result = calculate(account(4910, "10"), account(4920, "20"), account(4921, "30"), account(4960, "40"));
        amount(result, "7511", "30");
        amount(result, "7512", "40");
        assertEquals(Ink2MappingReview.Status.NEEDS_REVIEW, result.assignments().get(2).status());
    }

    @Test
    void asymmetricSourceConditionsAreExposedInsteadOfInventingASymmetricRule() {
        var result = calculate(account(8840, "20"), account(8860, "-100"));
        assertTrue(result.requiresReview());
        assertTrue(
                result.assignments().stream().allMatch(row -> row.status() == Ink2MappingReview.Status.NEEDS_REVIEW));
        amount(result, "7422", "0");
        amount(result, "7527", "0");
    }

    @Test
    void storedManualConflictBlocksTheWholeAutomaticGroupUntilReviewed() {
        var manual = new Ink2MappingReview.Account(8010, "Manual", new BigDecimal("100"), "7414");
        var result = review.calculate(List.of(manual, account(8090, "-50")), Map.of());
        assertTrue(result.requiresReview());
        assertTrue(result.groups().getFirst().blocked());
        assertTrue(
                result.assignments().stream().allMatch(row -> row.status() == Ink2MappingReview.Status.NEEDS_REVIEW));
        amount(result, "7414", "0");
        assertEquals("7414", manual.storedSruCode());
    }

    @Test
    void explicitlyUsingBasKeepsTheWholeNetGroupAndPreservesTheStoredCode() {
        var manual = new Ink2MappingReview.Account(8010, "Manual", new BigDecimal("100"), "7414");
        var result = review.calculate(List.of(manual, account(8090, "-50")), Map.of(), java.util.Set.of(8010));
        assertFalse(result.requiresReview());
        amount(result, "7518", "50");
        amount(result, "7414", "0");
        assertEquals(Ink2MappingReview.Status.REVIEWED_BAS_RULE, result.assignments().getFirst().status());
        assertEquals(java.util.Set.of(8010), result.reviewedBasRules());
        assertEquals("7414", manual.storedSruCode());
        assertTrue(result.groups().getFirst().excludedByReview().isEmpty());
    }

    @Test
    void explicitOverrideIsAuditableAndExcludedFromRemainingAutomaticNet() {
        var manual = new Ink2MappingReview.Account(8010, "Manual", new BigDecimal("100"), "7414");
        var result = review.calculate(List.of(manual, account(8090, "-50")), Map.of(8010, "7414"));
        assertFalse(result.requiresReview());
        assertEquals(List.of(8010), result.groups().getFirst().excludedByReview());
        assertEquals(List.of(8090), result.groups().getFirst().includedAccounts());
        amount(result, "7414", "-50");
        assertEquals("7414", manual.storedSruCode());
    }

    @Test
    void unknownManualCodeAndUnmappedAccountRemainVisibleEvenWhenZero() {
        var row = new Ink2MappingReview.Account(1930, "Future", BigDecimal.ZERO, "future-code");
        var result = review.calculate(List.of(row, account(9999, "0")), Map.of());
        assertTrue(result.requiresReview());
        assertEquals("future-code", result.assignments().getFirst().account().storedSruCode());
        assertTrue(result.assignments().stream().allMatch(value -> value.fieldCode() == null));
    }

    @Test
    void wholeAccountSpaceIsAccountedForWithoutDuplicatedOrLostAllocatedBalances() {
        var accounts = new java.util.ArrayList<Ink2MappingReview.Account>();
        for (int number = 1000; number <= 8999; number++) {
            accounts.add(account(number, Integer.toString(number % 17 - 8)));
        }
        var result = review.calculate(accounts, Map.of());
        assertEquals(8000, result.assignments().size());
        BigDecimal allocated = result.assignments()
                                       .stream()
                                       .filter(row -> row.status() != Ink2MappingReview.Status.NEEDS_REVIEW)
                                       .map(row -> row.account().debitNet())
                                       .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reconstructed =
                result.fieldAmounts()
                        .entrySet()
                        .stream()
                        .map(entry -> catalogue.fields().get(entry.getKey()).amount(entry.getValue()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, allocated.compareTo(reconstructed));
        assertThrows(UnsupportedOperationException.class, () -> result.fieldAmounts().put("7281", BigDecimal.ONE));
    }

    @Test
    void invalidAndDuplicateInputsFailRatherThanProducingAPartialResult() {
        assertThrows(IllegalArgumentException.class, () -> calculate(account(1930, "1"), account(1930, "2")));
        assertThrows(IllegalArgumentException.class,
                () -> review.calculate(List.of(account(1930, "1")), Map.of(1000, "7281")));
        assertThrows(IllegalArgumentException.class,
                () -> review.calculate(List.of(account(1930, "1")), Map.of(1930, "9999")));
        assertThrows(IllegalArgumentException.class,
                () -> review.calculate(List.of(account(1930, "1")), Map.of(), java.util.Set.of(1000)));
        assertThrows(IllegalArgumentException.class,
                () -> review.calculate(List.of(account(1930, "1")), Map.of(1930, "7281"), java.util.Set.of(1930)));
    }

    private Ink2MappingReview.Result calculate(Ink2MappingReview.Account... accounts) {
        return review.calculate(List.of(accounts), Map.of());
    }

    private static Ink2MappingReview.Account account(int number, String amount) {
        return new Ink2MappingReview.Account(number, "Account " + number, new BigDecimal(amount), null);
    }

    private static void amount(Ink2MappingReview.Result result, String code, String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(result.fieldAmounts().get(code)), code);
    }
}
