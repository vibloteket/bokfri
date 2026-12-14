package org.fribok.bookkeeping.service.sru;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import javax.swing.table.AbstractTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Editable review decisions; never changes the captured ledger or account SRU properties. */
public final class SruReviewModel extends AbstractTableModel {
    public static final int CHOICE_COLUMN = 5;
    public static final String USE_BAS = "@bas";
    private final SruYearSnapshot snapshot;
    private final SruRuleCatalogue catalogue;
    private final Map<Integer, String> decisions = new LinkedHashMap<>();
    private SruMappingReview.Result result;
    private boolean unknownChoice;

    /** A null ID means automatic source/stored handling, not acceptance of an unresolved mapping. */
    public record Choice(String id, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    public SruReviewModel(SruRuleCatalogue catalogue, SruYearSnapshot snapshot, Map<String, String> savedSuggestions) {
        this.catalogue = catalogue;
        this.snapshot = snapshot;
        for (var account : snapshot.accounts()) {
            decisions.put(account.number(), savedSuggestions.get(key(catalogue, account.number())));
        }
        recalculate();
    }

    /** Saved choices are isolated by declaration and source edition. */
    public static String key(SruRuleCatalogue catalogue, int account) {
        return catalogue.declaration() + "/" + catalogue.version() + "/" + account;
    }

    private void recalculate() {
        var fields = new LinkedHashMap<Integer, String>();
        var useBas = new LinkedHashSet<Integer>();
        unknownChoice = false;
        for (var decision : decisions.entrySet()) {
            String value = decision.getValue();
            if (value == null) {
                continue;
            }
            if (USE_BAS.equals(value)) {
                useBas.add(decision.getKey());
            } else if (catalogue.isAssignable(value)) {
                fields.put(decision.getKey(), value);
            } else {
                unknownChoice = true;
            }
        }
        result = new SruMappingReview(catalogue).calculate(snapshot.accounts(), fields, useBas);
    }

    /** Raw suggestions for this rule edition are updated only after an explicit Save Suggestions action. */
    public Map<String, String> mergeSuggestions(Map<String, String> original) {
        var merged = new LinkedHashMap<>(original);
        for (var decision : decisions.entrySet()) {
            if (decision.getValue() == null) {
                merged.remove(key(catalogue, decision.getKey()));
            } else {
                merged.put(key(catalogue, decision.getKey()), decision.getValue());
            }
        }
        return Collections.unmodifiableMap(merged);
    }

    public boolean mappingsResolved() {
        return !unknownChoice && !result.requiresReview();
    }
    /** A row needs a user decision, including an unrecognized suggestion from a previous session. */
    public boolean needsChoice(int row) {
        var assignment = result.assignments().get(row);
        return assignment.status() == SruMappingReview.Status.NEEDS_REVIEW
            || isUnknownChoice(decisions.get(assignment.account().number()));
    }

    private boolean isUnknownChoice(String id) {
        return id != null && !USE_BAS.equals(id) && !catalogue.isAssignable(id);
    }

    public boolean canAccept() {
        return mappingsResolved() && snapshot.annualResultReconciles(result);
    }
    public SruMappingReview.Result result() {
        return result;
    }
    public SruYearSnapshot snapshot() {
        return snapshot;
    }

    public List<Choice> choices() {
        var choices = new ArrayList<Choice>();
        choices.add(choice(null));
        choices.add(choice(USE_BAS));
        catalogue.fields().keySet().stream().filter(catalogue::isAssignable).forEach(code -> choices.add(choice(code)));
        return List.copyOf(choices);
    }

    private Choice choice(String id) {
        if (id == null) {
            return new Choice(null, text("choice.automatic"));
        }
        if (USE_BAS.equals(id)) {
            return new Choice(id, text("choice.bas"));
        }
        var field = catalogue.fields().get(id);
        return new Choice(id,
            field == null ? text("choice.unknown") + ": " + id
                          : field.code() + " / " + field.declarationRow() + " " + field.description());
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("ink2review." + key);
    }

    @Override
    public int getRowCount() {
        return snapshot.accounts().size();
    }
    @Override
    public int getColumnCount() {
        return 8;
    }
    @Override
    public String getColumnName(int column) {
        return text("column." + column);
    }
    @Override
    public boolean isCellEditable(int row, int column) {
        return column == CHOICE_COLUMN;
    }

    @Override
    public Object getValueAt(int row, int column) {
        var assignment = result.assignments().get(row);
        var account = assignment.account();
        String decision = decisions.get(account.number());
        return switch (column) {
            case 0 -> account.number();
            case 1 -> account.name();
            case 2 -> account.debitNet();
            case 3 -> account.storedSruCode();
            case 4 -> String.join(", ", assignment.candidates());
            case CHOICE_COLUMN -> choice(decision);
            case 6 -> assignment.fieldCode();
            case 7 ->
                isUnknownChoice(decision)
                    ? text("choice.unknown")
                    : text("reason." + assignment.reason().name());
            default -> throw new IndexOutOfBoundsException();
        };
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        if (column != CHOICE_COLUMN || !(value instanceof Choice choice)) {
            throw new IllegalArgumentException("Expected review choice");
        }
        int account = snapshot.accounts().get(row).number();
        if (java.util.Objects.equals(decisions.get(account), choice.id())) {
            return;
        }
        decisions.put(account, choice.id());
        recalculate();
        fireTableDataChanged(); // Another account in the same source group may also change allocation.
    }
}
