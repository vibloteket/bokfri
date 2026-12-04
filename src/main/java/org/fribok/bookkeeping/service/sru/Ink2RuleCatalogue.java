package org.fribok.bookkeeping.service.sru;

import java.util.Map;
import java.util.Set;

/** Pinned INK2 profile. Existing version and saved-choice namespace remain unchanged. */
public final class Ink2RuleCatalogue extends SruRuleCatalogue {
    public static final String VERSION = "bas-ink2-2024-11-19";
    public static final String SOURCE_URL =
        "https://www.bas.se/wp-content/uploads/2024/11/INK2_P1_intervall-241119.xlsx";
    public static final String SOURCE_SHA256 = "59bc463c3e5f75457cd16917c9e9b3fcc25418ea232d9c0c5955d0a72a8638ee";

    private Ink2RuleCatalogue() {
        super("ink2", VERSION, SOURCE_URL, SOURCE_SHA256, "BAS 2023", "/sru/ink2-bas-2024-11-19.tsv", 84, "3.", "7450",
            "7550", Set.of(), Map.of(), Ink2RuleCatalogue::debitPositive);
    }

    private static boolean debitPositive(String code) {
        if (code.equals("7450")) {
            return true;
        }
        if (code.equals("7550")) {
            return false;
        }
        int number = Integer.parseInt(code);
        return number < 7300 || number >= 7500;
    }

    private static final class Holder {
        private static final Ink2RuleCatalogue INSTANCE = new Ink2RuleCatalogue();
    }

    public static Ink2RuleCatalogue load() {
        return Holder.INSTANCE;
    }
}
