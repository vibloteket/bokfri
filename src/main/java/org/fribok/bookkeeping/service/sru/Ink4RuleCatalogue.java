package org.fribok.bookkeeping.service.sru;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pinned BAS INK4 profile for partnerships. */
public final class Ink4RuleCatalogue extends SruRuleCatalogue {
    public static final String VERSION = "bas-ink4-2024-11-19";
    public static final String SOURCE_URL =
        "https://www.bas.se/wp-content/uploads/2024/11/INK4_P1_Intervall-241119.xlsx";
    public static final String SOURCE_SHA256 = "5130ddaf7751be690236498a1119242bb1942fc105c19bf0cac650bb184a13aa";
    private static final String PARTNER_PROFIT = "7312";
    private static final String PARTNER_LOSS = "7313";
    private static final String FORM_SUBTOTAL = "7314";
    private static final String LOSS_NOTE =
        "Om beloppet enligt rad 2.21 representerar en förlust förs det i stället till denna rad.";

    private Ink4RuleCatalogue() {
        super("ink4", VERSION, SOURCE_URL, SOURCE_SHA256, "BAS 2024", "/sru/ink4-bas-2024-11-19.tsv", 60,
            "3.", "7450", "7550", Set.of(), Map.of(), Ink4RuleCatalogue::debitPositive);
    }

    private static boolean debitPositive(String code) {
        int number = Integer.parseInt(code);
        return number < 7300 || number >= 7500 && !code.equals("7550")
            || code.equals("7450") || code.equals(PARTNER_LOSS);
    }

    @Override
    boolean handledSeparately(Field field) {
        return Set.of(PARTNER_PROFIT, PARTNER_LOSS, FORM_SUBTOTAL).contains(field.code());
    }

    @Override
    void addDerivedSegments(Map<String, Field> source, List<Segment> target) {
        if (!LOSS_NOTE.equals(source.get(PARTNER_LOSS).expression())
            || !"Summeras i blanketten".equals(source.get(FORM_SUBTOTAL).expression())) {
            throw new IllegalStateException("Changed INK4 partner-capital source notes");
        }
        var partnerAccounts = accounts(source.get(PARTNER_PROFIT).expression());
        target.add(new Segment(PARTNER_PROFIT, 1, partnerAccounts));
        target.add(new Segment(PARTNER_LOSS, -1, partnerAccounts));
    }

    @Override
    public boolean isAssignable(String code) {
        return !FORM_SUBTOTAL.equals(code) && super.isAssignable(code);
    }

    @Override
    boolean additionalResultReconciles(List<SruMappingReview.Account> accounts, Map<String, BigDecimal> amounts,
        BigDecimal closing) {
        var partnerNumbers = segments().stream().filter(segment -> PARTNER_PROFIT.equals(segment.fieldCode()))
                                 .findFirst().orElseThrow().accounts();
        BigDecimal partnerNet = accounts.stream().filter(account -> partnerNumbers.contains(account.number()))
                                    .map(SruMappingReview.Account::debitNet).reduce(BigDecimal.ZERO, BigDecimal::add)
                                    .negate();
        return partnerNet.compareTo(closing) == 0
            && matchesResultPair(amounts, PARTNER_PROFIT, PARTNER_LOSS, closing)
            && matchesResultPair(amounts, "7450", "7550", closing);
    }

    private static boolean matchesResultPair(Map<String, BigDecimal> amounts, String profit, String loss,
        BigDecimal closing) {
        return amounts.get(profit).compareTo(closing.max(BigDecimal.ZERO)) == 0
            && amounts.get(loss).compareTo(closing.negate().max(BigDecimal.ZERO)) == 0;
    }

    private static final class Holder {
        private static final Ink4RuleCatalogue INSTANCE = new Ink4RuleCatalogue();
    }

    /** Returns the immutable INK4 catalogue. */
    public static Ink4RuleCatalogue load() {
        return Holder.INSTANCE;
    }
}
