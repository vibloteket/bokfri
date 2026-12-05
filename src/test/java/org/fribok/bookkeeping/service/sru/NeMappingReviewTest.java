package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NeMappingReviewTest {
    private static final NeRuleCatalogue ORDINARY = NeRuleCatalogue.load(false);
    private static final NeRuleCatalogue K1 = NeRuleCatalogue.load(true);

    @Test
    void bothTranscriptionsMatchTheirPinnedWorkbooksIncludingK1ContinuationRows() throws Exception {
        assertEquals(27, ORDINARY.fields().size());
        assertEquals(25, K1.fields().size());
        Ink2RuleCatalogueTest.assertWorkbookMatches("/sru/NE_EJ_K1-Intervall-231002.xlsx", ORDINARY);
        Ink2RuleCatalogueTest.assertWorkbookMatches("/sru/NE_K1-201002.xlsx", K1);
    }

    @Test
    void ordinaryInterestUsesIndividualSignsAndDoesNotInclude899xAsAnExpense() {
        var result = new SruMappingReview(ORDINARY).calculate(List.of(account(8020, "-30"), account(8021, "20"),
            account(8022, "0"), account(8900, "5"), account(8999, "5")), Map.of());
        assertFalse(result.requiresReview());
        assertTrue(result.groups().isEmpty());
        assertEquals(new BigDecimal("30"), result.fieldAmounts().get("7403"));
        assertEquals(new BigDecimal("25"), result.fieldAmounts().get("7503"));
        assertEquals(new BigDecimal("5"), result.fieldAmounts().get("7440"));
        assertNull(result.assignments().get(2).fieldCode());
        assertTrue(snapshot(result.assignments().stream().map(SruMappingReview.Assignment::account).toList())
            .annualResultReconciles(result));
    }

    @Test
    void staleStoredSignAndUnclassifiedRevenueCannotBeSilentlyOverridden() {
        var review = new SruMappingReview(ORDINARY);
        var input = List.of(new SruMappingReview.Account(8020, "Interest", new BigDecimal("20"), "7403"),
            account(3010, "-40"));
        var unresolved = review.calculate(input, Map.of());
        assertTrue(unresolved.requiresReview());
        assertEquals(Set.of("7400", "7401"), unresolved.assignments().getLast().candidates());
        var resolved = review.calculate(input, Map.of(3010, "7401"), Set.of(8020));
        assertFalse(resolved.requiresReview());
        assertEquals("7503", resolved.assignments().getFirst().fieldCode());
        assertEquals("7403", resolved.assignments().getFirst().account().storedSruCode());
    }

    @Test
    void k1HasSeparateFieldsAndUsesItsSpecificAccountsAndDepreciationOverlap() {
        var input = List.of(account(2650, "-100"), account(7700, "10"), account(8990, "-10"));
        var k1 = new SruMappingReview(K1).calculate(input, Map.of(7700, "7505"));
        assertFalse(k1.requiresReview());
        assertEquals("7381", k1.assignments().getFirst().fieldCode());
        assertEquals(Set.of("7504", "7505"), k1.assignments().get(1).candidates());
        assertTrue(snapshot(input).annualResultReconciles(k1));
        var ordinary = new SruMappingReview(ORDINARY);
        assertEquals("7383", ordinary.calculate(input, Map.of()).assignments().getFirst().fieldCode());
        assertThrows(IllegalArgumentException.class, () -> ordinary.calculate(input, Map.of(2650, "7381")));
        assertFalse(K1.fields().containsKey("7320"));
    }

    @Test
    void suggestionsOnlyApplyToTheSelectedProfileAndAnUnclosedYearIsBlocked() {
        var accounts = List.of(account(3900, "-10"), account(8990, "10"));
        var saved = Map.of(SruReviewModel.key(K1, 3900), "7401");
        assertTrue(new SruReviewModel(K1, snapshot(accounts), saved).canAccept());
        assertFalse(new SruReviewModel(ORDINARY, snapshot(accounts), saved).mappingsResolved());
        assertFalse(new SruReviewModel(K1, snapshot(accounts.subList(0, 1)), saved).canAccept());
    }

    private static SruYearSnapshot snapshot(List<SruMappingReview.Account> accounts) {
        return new SruYearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts);
    }

    private static SruMappingReview.Account account(int number, String balance) {
        return new SruMappingReview.Account(number, "Account " + number, new BigDecimal(balance), null);
    }
}
