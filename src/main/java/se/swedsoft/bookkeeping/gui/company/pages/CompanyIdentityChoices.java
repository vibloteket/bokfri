package se.swedsoft.bookkeeping.gui.company.pages;

import java.text.MessageFormat;
import java.util.Optional;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** Explicit metadata choices; suggestions do not change any company setting by themselves. */
public final class CompanyIdentityChoices {
    private static final String[] FORMS = {"sole_trader", "limited_company", "economic_association",
            "trading_partnership", "limited_partnership", "nonprofit_association", "foundation", "other"};
    private static final String[] DECLARATIONS = {"ne", "ink2", "ink3", "ink4", "other"};

    private CompanyIdentityChoices() { }

    /** A nullable stable ID and its localized label, including preserved unknown IDs. */
    public record Choice(String id, String label) {
        @Override
        public String toString() { return label; }
    }

    /** Populates a selector and preserves any unknown stored ID as an additional visible choice. */
    public static void load(JComboBox<Choice> selector, boolean legalForm, String selectedId) {
        var model = new DefaultComboBoxModel<Choice>();
        model.addElement(new Choice(null, text("unspecified")));
        for (String id : legalForm ? FORMS : DECLARATIONS) {
            model.addElement(new Choice(id, text((legalForm ? "form." : "declaration.") + id)));
        }
        Choice selected = model.getElementAt(0);
        if (selectedId != null) {
            selected = null;
            for (int i = 1; i < model.getSize(); i++) {
                if (selectedId.equals(model.getElementAt(i).id())) selected = model.getElementAt(i);
            }
            if (selected == null) {
                selected = new Choice(selectedId, MessageFormat.format(text("unknown"), selectedId));
                model.addElement(selected);
            }
        }
        model.setSelectedItem(selected);
        selector.setModel(model);
    }

    /** Returns the current explicit choice without coercing unknown IDs. */
    public static String selectedId(JComboBox<Choice> selector) {
        return ((Choice) selector.getSelectedItem()).id();
    }

    /** Returns a general Skatteverket suggestion, not a filing determination. */
    public static Optional<String> suggestedDeclaration(String legalForm) {
        if (legalForm == null) return Optional.empty();
        return Optional.ofNullable(switch (legalForm) {
            case "sole_trader" -> "ne";
            case "limited_company", "economic_association" -> "ink2";
            case "nonprofit_association", "foundation" -> "ink3";
            case "trading_partnership", "limited_partnership" -> "ink4";
            default -> null;
        });
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("companypanel.identity." + key);
    }
}
