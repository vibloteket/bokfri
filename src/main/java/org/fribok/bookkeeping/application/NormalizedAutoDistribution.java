package org.fribok.bookkeeping.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Distribution;

/** Expands a reviewed distribution into explicit, unposted manual-voucher rows. */
public final class NormalizedAutoDistribution {
    private NormalizedAutoDistribution() {}

    public record Applied(Row trigger, List<Row> rows) {
        public Applied { rows = List.copyOf(rows); }
    }

    /**
     * Uses the legacy percentage convention (positive debit, negative credit), against the
     * absolute trigger amount. Refuses ambiguous or sub-öre results instead of rounding.
     */
    public static Applied apply(Distribution distribution, Row trigger) {
        if (distribution == null || trigger == null || distribution.number() != trigger.account()) {
            throw new IllegalArgumentException("Fördelningen måste höra till den valda radens konto.");
        }
        BigDecimal debit = positiveOrNull(trigger.debit());
        BigDecimal credit = positiveOrNull(trigger.credit());
        if (debit != null && credit != null) throw new IllegalArgumentException("Välj debet eller kredit, inte båda.");
        Row actual = trigger;
        if (debit == null && credit == null) {
            var fixed = distribution.amount();
            if (fixed == null || fixed.signum() == 0) throw new IllegalArgumentException("Ange radens belopp först.");
            exact(fixed);
            debit = fixed.signum() > 0 ? fixed : null;
            credit = fixed.signum() < 0 ? fixed.negate() : null;
            actual = new Row(trigger.account(), debit, credit, trigger.project(), trigger.unit());
        }
        BigDecimal base = debit != null ? debit : credit;
        exact(base);
        if (distribution.rows().isEmpty()) throw new IllegalArgumentException("Fördelningen saknar rader.");
        var result = new ArrayList<Row>();
        for (var row : distribution.rows()) {
            if (row.account() == null) throw new IllegalArgumentException("En fördelningsrad saknar konto.");
            BigDecimal rowDebit = positiveOrNull(row.debit());
            BigDecimal rowCredit = positiveOrNull(row.credit());
            var percentage = row.percentage();
            if (percentage != null && percentage.signum() != 0) {
                if (rowDebit != null || rowCredit != null) throw new IllegalArgumentException("Fördelningsraden har både procent och belopp.");
                var value = base.multiply(percentage.abs()).movePointLeft(2);
                exact(value);
                if (value.signum() == 0) throw new IllegalArgumentException("Fördelningsraden får inte vara noll.");
                rowDebit = percentage.signum() > 0 ? value : null;
                rowCredit = percentage.signum() < 0 ? value : null;
            } else {
                if (percentage != null) throw new IllegalArgumentException("Nollprocentiga fördelningsrader kan inte tillämpas.");
                if ((rowDebit == null) == (rowCredit == null)) throw new IllegalArgumentException("Fördelningsraden måste ha ett debet- eller kreditbelopp.");
                exact(rowDebit != null ? rowDebit : rowCredit);
            }
            result.add(new Row(row.account(), rowDebit, rowCredit, row.project(), row.resultUnit()));
        }
        return new Applied(actual, result);
    }

    private static BigDecimal positiveOrNull(BigDecimal value) {
        if (value == null || value.signum() == 0) return null;
        if (value.signum() < 0) throw new IllegalArgumentException("Debet och kredit får inte vara negativa.");
        return value;
    }

    private static void exact(BigDecimal value) {
        if (value.stripTrailingZeros().scale() > 2) throw new IllegalArgumentException("Fördelningen ger del av ett öre; avrunda inte automatiskt.");
    }
}
