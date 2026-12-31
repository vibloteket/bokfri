package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Distribution;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.DistributionRow;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Template;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.TemplateRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationAccountingDefinitionsTest {
    @Test
    void preservesLegacyRowsAndExactAmountsWithoutTouchingLedger(@TempDir Path temp) throws Exception {
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("definitions");
        var amount = new BigDecimal("150.123456789012345678901234567890");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var active = owner.select(71, 11);
            var empty = active.accountingDefinitions();
            var before = fixture.snapshot();
            active.saveVoucherTemplate(empty, null,
                    new Template("Sample", "Sample", null, List.of(new TemplateRow(0, 3010, false))));
            active.saveAutoDistribution(empty, null, new Distribution(4, "Sample", amount, List.of(
                    new DistributionRow(0, 1930, null, BigDecimal.TEN, null, null, null, null),
                    new DistributionRow(1, 3010, null, BigDecimal.TEN.negate(), null, null, null, null))));
            var review = active.accountingDefinitions();
            var template = review.templates().getFirst();
            active.saveVoucherTemplate(review, template, new Template("Renamed", "Renamed", null, template.rows()));
            assertThrows(IllegalArgumentException.class, () -> active.saveVoucherTemplate(review, template, null));
            var distribution = review.distributions().getFirst();
            var bad = new Distribution(4, "Broken", amount, List.of(
                    new DistributionRow(0, 1930, null, null, null, null, "Missing project", null)));
            assertThrows(SQLException.class, () -> active.saveAutoDistribution(review, distribution, bad));
            assertEquals(distribution, active.accountingDefinitions().distributions().getFirst());
            var after = fixture.snapshot();
            after.keySet().removeAll(List.of("AUTO_DISTRIBUTION", "AUTO_DISTRIBUTION_ROW", "VOUCHER_TEMPLATE", "VOUCHER_TEMPLATE_ROW"));
            before.keySet().retainAll(after.keySet());
            assertEquals(before, after);
            var foreign = owner.select(72, 12);
            assertTrue(foreign.accountingDefinitions().templates().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> foreign.saveAutoDistribution(review, distribution, null));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var active = owner.select(71, 11);
            var review = active.accountingDefinitions();
            var template = review.templates().getFirst();
            assertEquals("Renamed", template.name());
            assertEquals(false, template.rows().getFirst().debit());
            var distribution = review.distributions().getFirst();
            assertEquals(0, amount.compareTo(distribution.amount()));
            assertEquals(0, BigDecimal.TEN.negate().compareTo(distribution.rows().getLast().percentage()));
            active.saveVoucherTemplate(review, template, null);
            active.saveAutoDistribution(review, distribution, null);
            assertTrue(active.accountingDefinitions().templates().isEmpty());
            assertTrue(active.accountingDefinitions().distributions().isEmpty());
        }
    }
}
