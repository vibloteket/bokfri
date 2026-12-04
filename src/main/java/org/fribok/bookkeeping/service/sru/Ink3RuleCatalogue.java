package org.fribok.bookkeeping.service.sru;

import java.util.Map;
import java.util.Set;

/** INK3's own BAS 2024 source: company-defined income fields and one signed closing-result field. */
public final class Ink3RuleCatalogue extends SruRuleCatalogue {
    public static final String VERSION = "bas-ink3-2024-11-19";
    public static final String SOURCE_URL =
        "https://www.bas.se/wp-content/uploads/2024/11/INK3_P1_Intervall-241119.xlsx";
    public static final String SOURCE_SHA256 = "414d153dd0f5812cfd6864462e3e2223f6bbaba12b648a023183f79a9b6711c5";
    private static final Set<String> COMPANY_INCOME = Set.of("8650", "8651", "8652");

    private Ink3RuleCatalogue() {
        super("ink3", VERSION, SOURCE_URL, SOURCE_SHA256, "BAS 2024", "/sru/ink3-bas-2024-11-19.tsv", 44, "6.", "8665",
            null, COMPANY_INCOME, Map.of("8653", COMPANY_INCOME, "8654", COMPANY_INCOME),
            Ink3RuleCatalogue::debitPositive);
    }

    private static boolean debitPositive(String code) {
        int number = Integer.parseInt(code);
        return code.equals("8665") || (number >= 8720 && number <= 8730) || number >= 8750;
    }

    private static final class Holder {
        private static final Ink3RuleCatalogue INSTANCE = new Ink3RuleCatalogue();
    }

    public static Ink3RuleCatalogue load() {
        return Holder.INSTANCE;
    }
}
