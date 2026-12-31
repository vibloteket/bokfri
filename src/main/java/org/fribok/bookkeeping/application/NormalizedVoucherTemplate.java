package org.fribok.bookkeeping.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template;

/** Expands a reviewed template to editable, unposted manual-voucher rows. */
public final class NormalizedVoucherTemplate {
    private NormalizedVoucherTemplate() {}

    public record Applied(String description, List<Row> rows) {
        public Applied { rows = List.copyOf(rows); }
    }

    /** As in the original panel, existing accounts and repeated template accounts are skipped. */
    public static Applied apply(Template template, Set<Integer> existingAccounts) {
        if (template == null || existingAccounts == null) throw new IllegalArgumentException("Mall saknas.");
        var used = new HashSet<>(existingAccounts);
        var result = new ArrayList<Row>();
        for (var item : template.rows()) {
            if (item.account() == null || item.debit() == null) {
                throw new IllegalArgumentException("Mallraden saknar konto eller debet/kredit.");
            }
            if (used.add(item.account())) {
                result.add(new Row(item.account(), item.debit() ? BigDecimal.ZERO : null,
                        item.debit() ? null : BigDecimal.ZERO));
            }
        }
        return new Applied(template.description(), result);
    }
}
