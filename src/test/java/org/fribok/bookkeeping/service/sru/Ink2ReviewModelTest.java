package org.fribok.bookkeeping.service.sru;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class Ink2ReviewModelTest {
    @Test
    void explicitChoicesResolvePurchasesAndSuggestionsDoNotRewriteAccountCodes() {
        var snapshot = snapshot();
        var model = new Ink2ReviewModel(snapshot, Map.of());
        assertFalse(model.canAccept());
        model.setValueAt(choice(model, "7511"), 0, 5);
        assertTrue(model.canAccept());
        assertEquals("7511", model.result().assignments().getFirst().fieldCode());
        assertEquals(null, snapshot.accounts().getFirst().storedSruCode());
        var saved = model.mergeSuggestions(Map.of("ink4/future/4010", "future-choice"));
        assertEquals("7511", saved.get(Ink2ReviewModel.key(4010)));
        assertEquals("future-choice", saved.get("ink4/future/4010"));
        var reopened = new Ink2ReviewModel(snapshot, saved);
        assertTrue(reopened.canAccept());
        assertEquals("7511", reopened.result().assignments().getFirst().fieldCode());
    }

    @Test
    void unknownSameEditionSuggestionsBlockPrintingUntilExplicitlyChangedAndOtherEditionsSurvive() {
        var saved = Map.of(Ink2ReviewModel.key(4010), "future-choice", "ink2/future/4010", "other-value");
        var model = new Ink2ReviewModel(snapshot(), saved);
        assertFalse(model.canAccept());
        assertTrue(model.getValueAt(0, 5).toString().contains("future-choice"));
        assertEquals(saved, model.mergeSuggestions(saved));
        model.setValueAt(choice(model, "7512"), 0, 5);
        assertTrue(model.canAccept());
        assertEquals("other-value", model.mergeSuggestions(saved).get("ink2/future/4010"));
        model.setValueAt(choice(model, null), 0, 5);
        assertFalse(model.canAccept()); // Clearing a choice is not approving an ambiguous mapping.
        assertFalse(model.mergeSuggestions(saved).containsKey(Ink2ReviewModel.key(4010)));
    }

    @Test
    void anUnbookedOrMisclassifiedAnnualResultCannotBePresentedAsAResolvedUnderlay() {
        var date = LocalDate.of(2026, 1, 1);
        var accounts = List.of(new Ink2MappingReview.Account(3010, "Sales", new BigDecimal("-100"), null));
        var unclosed =
                new Ink2ReviewModel(new Ink2YearSnapshot(date, date.plusYears(1).minusDays(1), accounts), Map.of());
        assertTrue(unclosed.mappingsResolved());
        assertFalse(unclosed.canAccept());
        var closedAccounts = new java.util.ArrayList<>(accounts);
        closedAccounts.add(new Ink2MappingReview.Account(8999, "Booked profit", new BigDecimal("100"), null));
        var closed = new Ink2ReviewModel(
                new Ink2YearSnapshot(date, date.plusYears(1).minusDays(1), closedAccounts), Map.of());
        assertTrue(closed.canAccept());
        closed.setValueAt(choice(closed, "7281"), 0, 5);
        assertTrue(closed.mappingsResolved());
        assertFalse(closed.canAccept());
    }

    private static Ink2ReviewModel.Choice choice(Ink2ReviewModel model, String id) {
        return model.choices()
                .stream()
                .filter(choice -> java.util.Objects.equals(choice.id(), id))
                .findFirst()
                .orElseThrow();
    }

    private static Ink2YearSnapshot snapshot() {
        return new Ink2YearSnapshot(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                List.of(new Ink2MappingReview.Account(4010, "Purchases", new BigDecimal("100"), null),
                        new Ink2MappingReview.Account(8999, "Loss", new BigDecimal("-100"), null)));
    }
}
