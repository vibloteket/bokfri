package org.fribok.bookkeeping.service.sru;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Separate pinned BAS NE profiles for simplified and ordinary annual accounts. */
public final class NeRuleCatalogue extends SruRuleCatalogue {
    public static final String K1_VERSION = "ne-k1-bas-201002";
    public static final String ORDINARY_VERSION = "ne-ordinarie-bas-231002";
    private static final String BASE_URL = "https://www.bas.se/wp-content/uploads/2023/10/";

    private NeRuleCatalogue(boolean simplified) {
        super("ne", simplified ? K1_VERSION : ORDINARY_VERSION,
            BASE_URL + (simplified ? "NE_K1-201002.xlsx" : "NE_EJ_K1-Intervall-231002.xlsx"),
            simplified ? "15234aa24f1f127d8791fc8ce1d1a30b80c2d6503c44c19a488a50213562dc34"
                       : "25fe5f804299699bf3c03a4145b8a76bbe386cc08b71e572858afde1d6ec9fb5",
            simplified ? "BAS Förenklat årsbokslut 2023" : "BAS 2023 (ej K1)",
            "/sru/" + (simplified ? K1_VERSION : ORDINARY_VERSION) + ".tsv", simplified ? 25 : 27,
            "R", "7440", null, Set.of(), Map.of(), NeRuleCatalogue::debitPositive);
    }

    private static boolean debitPositive(String code) {
        int number = Integer.parseInt(code);
        return number < 7300 || number >= 7500 || code.equals("7440");
    }

    @Override
    boolean handledSeparately(Field field) {
        return field.code().equals("7381") && field.expression().equals("Inget redovisas här")
            || field.expression().contains("(+)") || field.expression().contains("(–)")
            || field.expression().contains("(exkl. 899x)");
    }

    @Override
    void addDerivedSegments(Map<String, Field> source, List<Segment> target) {
        for (String code : List.of("7403", "7503")) {
            var field = source.get(code);
            if (!handledSeparately(field)) {
                continue;
            }
            for (String piece : field.expression().split(",")) {
                String term = piece.strip();
                int sign = term.endsWith("(+)") ? 1 : term.endsWith("(–)") ? -1 : 0;
                if (term.equals("89xx (exkl. 899x)")) {
                    target.add(new Segment(code, 0, accounts("8900-8989")));
                } else if (sign == 0) {
                    target.add(new Segment(code, 0, accounts(term)));
                } else {
                    // BAS rows 63–64 specify each account's balance, not the interval net.
                    target.add(new Segment(code, sign, accounts(term.substring(0, term.length() - 3))));
                }
            }
        }
        // K1 workbook row 104 explicitly labels 7700 as R9/R10, though it is listed only under R9.
        if (source.get("7440").expression().equals("8990")) {
            target.add(new Segment("7505", 0, Set.of(7700)));
        }
    }

    @Override
    boolean usesAccountSign() {
        return true;
    }

    @Override
    public boolean isAssignable(String code) {
        return super.isAssignable(code) && !"Inget redovisas här".equals(fields().get(code).expression());
    }

    /** The explicitly selected report variant, not inferred from the account plan. */
    public static NeRuleCatalogue load(boolean simplified) {
        return simplified ? Holder.K1 : Holder.ORDINARY;
    }

    private static final class Holder {
        private static final NeRuleCatalogue K1 = new NeRuleCatalogue(true);
        private static final NeRuleCatalogue ORDINARY = new NeRuleCatalogue(false);
    }
}
