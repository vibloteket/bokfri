package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.TemplateRow;
import org.junit.jupiter.api.Test;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherTemplate;
import se.swedsoft.bookkeeping.data.SSVoucherTemplate.SSVoucherTemplateRow;

class NormalizedVoucherTemplateTest {
    @Test
    void preservesLegacyDescriptionSideAndDuplicateAccountRules() {
        var rows = List.of(new TemplateRow(0, 1930, true), new TemplateRow(1, 3010, false),
                new TemplateRow(2, 4010, true), new TemplateRow(3, 3010, true));
        var result = NormalizedVoucherTemplate.apply(new Template("key", "Template description", null, rows), Set.of(1930));
        var voucher = new SSVoucher(1, LocalDate.of(2026, 1, 1));
        voucher.addVoucherRow(new SSAccount(1930), new BigDecimal("100"), null);
        var legacy = new SSVoucherTemplate();
        legacy.setDescription("Template description");
        for (var item : rows) {
            var row = new SSVoucherTemplateRow();
            row.setAccount(new SSAccount(item.account()));
            if (item.debit()) row.setDebet(BigDecimal.ZERO);
            else row.setCredit(BigDecimal.ZERO);
            legacy.getRows().add(row);
        }
        legacy.addToVoucher(voucher);
        assertEquals(result.description(), voucher.getDescription());
        assertEquals(result.rows().size(), voucher.getRows().size() - 1);
        for (int i = 0; i < result.rows().size(); i++) {
            var expected = result.rows().get(i);
            var actual = voucher.getRows().get(i + 1);
            assertEquals(expected.account(), actual.getAccountNr());
            assertEquals(expected.debit(), actual.getDebet());
            assertEquals(expected.credit(), actual.getCredit());
        }
    }

    @Test
    void rejectsIncompleteTemplateRatherThanGuessing() {
        assertThrows(IllegalArgumentException.class, () -> NormalizedVoucherTemplate.apply(
                new Template("bad", "bad", null, List.of(new TemplateRow(0, 3010, null))), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> NormalizedVoucherTemplate.apply(
                new Template("bad", "bad", null, List.of(new TemplateRow(0, null, true))), Set.of()));
    }
}
