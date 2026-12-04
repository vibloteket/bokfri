package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class Ink3MappingReviewTest {
    private static final Ink3RuleCatalogue CATALOGUE = Ink3RuleCatalogue.load();
    private final SruMappingReview review = new SruMappingReview(CATALOGUE);

    @Test
    void everyFieldMatchesThePinnedBasWorkbook() throws Exception {
        assertEquals(44, CATALOGUE.fields().size());
        Ink2RuleCatalogueTest.assertWorkbookMatches("/sru/INK3_P1_Intervall-241119.xlsx", CATALOGUE);
    }

    @Test
    void financialGroupsNetIndependentlyAndSelectPositiveNegativeOrNeither() {
        var result = review.calculate(List.of(account(8010, "75", null), account(8110, "-100", null),
                                          account(8210, "90", null), account(8290, "-50", null)),
            Map.of());
        assertFalse(result.requiresReview());
        assertEquals(2, result.groups().size());
        assertEquals(new BigDecimal("25"), result.fieldAmounts().get("8655"));
        assertEquals(BigDecimal.ZERO, result.fieldAmounts().get("8755"));
        assertEquals(BigDecimal.ZERO, result.fieldAmounts().get("8656"));
        assertEquals(new BigDecimal("40"), result.fieldAmounts().get("8756"));
        var zero = review.calculate(List.of(account(8010, "75", null), account(8110, "-75", null)), Map.of());
        assertFalse(zero.requiresReview());
        assertNull(zero.groups().getFirst().fieldCode());
        assertTrue(zero.assignments().stream().allMatch(row -> row.status() == SruMappingReview.Status.ZERO_GROUP));
    }

    @Test
    void companyIncomeChoicesAreExplicitAndSuggestionsStayInTheirDeclarationNamespace() {
        var account = account(3890, "-100", null);
        var snapshot = snapshot(List.of(account, account(8999, "100", null)));
        var other = Map.of("ink2/bas-ink2-2024-11-19/3890", "7413");
        var model = new SruReviewModel(CATALOGUE, snapshot, other);
        var row = model.result().assignments().getFirst();
        assertEquals(Set.of("8650", "8651", "8652", "8654"), row.candidates());
        assertFalse(model.canAccept());
        var choice = model.choices().stream().filter(c -> "8652".equals(c.id())).findFirst().orElseThrow();
        model.setValueAt(choice, 0, 5);
        assertTrue(model.canAccept());
        assertEquals(new BigDecimal("100"), model.result().fieldAmounts().get("8652"));
        var saved = model.mergeSuggestions(other);
        assertEquals(Map.of("ink2/bas-ink2-2024-11-19/3890", "7413", "ink3/bas-ink3-2024-11-19/3890", "8652"), saved);
        assertTrue(new SruReviewModel(CATALOGUE, snapshot, saved).canAccept());
        assertNull(account.storedSruCode());
        var sales = review.calculate(List.of(account(3010, "-10", "8653")), Map.of());
        assertFalse(sales.requiresReview());
        assertEquals(new BigDecimal("10"), sales.fieldAmounts().get("8653"));
        var conflict = review.calculate(List.of(account(3010, "-10", "7410")), Map.of());
        assertEquals(SruMappingReview.Reason.STORED_CONFLICT, conflict.assignments().getFirst().reason());
    }

    @Test
    void overlappingDispositionIntervalsDoNotInventSignRulesOrDoubleCount() {
        var accounts = List.of(account(8810, "15", null), account(8850, "-10", null));
        var ambiguous = review.calculate(accounts, Map.of(), Set.of(8810, 8850));
        assertTrue(ambiguous.requiresReview());
        assertEquals(Set.of("8659", "8760"), ambiguous.assignments().getFirst().candidates());
        assertEquals(Set.of("8660", "8761"), ambiguous.assignments().getLast().candidates());
        assertTrue(
            ambiguous.assignments().stream().allMatch(row -> row.reason() == SruMappingReview.Reason.SOURCE_OVERLAP));
        var resolved = review.calculate(accounts, Map.of(8810, "8760", 8850, "8660"));
        assertFalse(resolved.requiresReview());
        assertEquals(new BigDecimal("15"), resolved.fieldAmounts().get("8760"));
        assertEquals(new BigDecimal("10"), resolved.fieldAmounts().get("8660"));
        assertEquals(BigDecimal.ZERO, resolved.fieldAmounts().get("8659"));
        assertEquals(BigDecimal.ZERO, resolved.fieldAmounts().get("8761"));
    }

    @Test
    void signedClosingFieldAcceptsBookedProfitAndLossButNotAnUnclosedYear() {
        for (String amount : List.of("100", "-100")) {
            var net = new BigDecimal(amount);
            var income = new SruMappingReview.Account(3010, "Income", net.negate(), "8653");
            var closed = snapshot(List.of(income, account(8999, amount, null)));
            var result = review.calculate(closed.accounts(), Map.of());
            assertEquals(net, result.fieldAmounts().get("8665"));
            assertTrue(closed.annualResultReconciles(result));
            var unclosed = snapshot(List.of(income));
            assertFalse(unclosed.annualResultReconciles(review.calculate(unclosed.accounts(), Map.of())));
            assertFalse(closed.annualResultReconciles(review.calculate(closed.accounts(), Map.of(3010, "8730"))));
        }
    }

    private static SruYearSnapshot snapshot(List<SruMappingReview.Account> accounts) {
        return new SruYearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), accounts);
    }

    private static SruMappingReview.Account account(int number, String balance, String stored) {
        return new SruMappingReview.Account(number, "Account " + number, new BigDecimal(balance), stored);
    }
}
