package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Files;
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
    @Test
    void distributionReviewPostsExplicitRowsAndLaterEditsNeverRewriteHistory(@TempDir Path temp) throws Exception {
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("distribution");
        var trigger = new NormalizedManualVoucherCommands.Row(1930, new BigDecimal("100"), null);
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var active = owner.select(71, 11);
            var empty = active.accountingDefinitions();
            active.saveAutoDistribution(empty, null, new Distribution(1930, "Sale", null, List.of(
                    new DistributionRow(0, 3010, null, new BigDecimal("-100"), null, null, null, null))));
            var review = active.accountingDefinitions();
            var distribution = review.distributions().getFirst();
            var before = fixture.snapshot();
            var expanded = active.previewAutoDistribution(review, distribution, trigger);
            assertEquals(before, fixture.snapshot());
            var draft = new NormalizedManualVoucherCommands.Draft(java.time.LocalDate.of(2026, 6, 15),
                    "Distributed", List.of(expanded.trigger(), expanded.rows().getFirst()));
            active.vouchers().post(active.vouchers().preview(draft));
            var posted = fixture.snapshot();
            assertFalse(posted.get("VOUCHER").isEmpty());
            assertEquals(2, posted.get("VOUCHER_ROW").size());
            var updated = new Distribution(1930, "Sale amended", null, List.of(
                    new DistributionRow(0, 3010, null, new BigDecimal("-50"), null, null, null, null)));
            active.saveAutoDistribution(review, distribution, updated);
            assertThrows(IllegalArgumentException.class, () -> active.previewAutoDistribution(review, distribution, trigger));
            assertEquals(posted.get("VOUCHER"), fixture.snapshot().get("VOUCHER"));
            assertEquals(posted.get("VOUCHER_ROW"), fixture.snapshot().get("VOUCHER_ROW"));
            var foreign = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> foreign.previewAutoDistribution(review, distribution, trigger));
        }
        // HSQLDB takes the shutdown setting from the first connection to reopen the database.
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock);
                var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var active = owner.select(71, 11);
            var distribution = active.accountingDefinitions().distributions().getFirst();
            assertEquals(0, distribution.rows().getFirst().percentage().compareTo(new BigDecimal("-50")));
            var store = new org.fribok.bookkeeping.dataformat.NormalizedAccountingStore(connection, clock);
            store.setCurrentCompany(store.getCompanies().getFirst());
            store.setCurrentYear(store.getYears().getFirst());
            var rows = store.getVouchers().getFirst().getRows();
            assertEquals(List.of(1930, 3010), rows.stream().map(r -> r.getAccountNr()).toList());
            assertEquals(0, rows.get(0).getDebet().compareTo(new BigDecimal("100")));
            assertEquals(0, rows.get(1).getCredit().compareTo(new BigDecimal("100")));
        }
        assertFalse(Files.exists(temp.resolve("distribution.lck")), "Reopened distribution database must shut down");
    }

    @Test
    void templateReviewSurvivesRestartAndEditsDoNotRewritePostedVoucher(@TempDir Path temp) throws Exception {
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        String url = "jdbc:hsqldb:file:" + temp.resolve("template");
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var active = owner.select(71, 11);
            var initial = new Template("Sale", "Old description", null,
                    List.of(new TemplateRow(0, 1930, true), new TemplateRow(1, 3010, false)));
            active.saveVoucherTemplate(active.accountingDefinitions(), null, initial);
            var review = active.accountingDefinitions();
            var stored = review.templates().getFirst();
            var before = fixture.snapshot();
            var applied = active.previewVoucherTemplate(review, stored, java.util.Set.of());
            assertEquals(before, fixture.snapshot());
            assertEquals("Old description", applied.description());
            assertEquals(2, applied.rows().size());
            var draft = new NormalizedManualVoucherCommands.Draft(java.time.LocalDate.of(2026, 6, 15),
                    applied.description(), List.of(new NormalizedManualVoucherCommands.Row(1930, new BigDecimal("100"), null),
                    new NormalizedManualVoucherCommands.Row(3010, null, new BigDecimal("100"))));
            active.vouchers().post(active.vouchers().preview(draft));
            var posted = fixture.snapshot();
            assertEquals(2, posted.get("VOUCHER_ROW").size());
            active.saveVoucherTemplate(review, stored, new Template("Sale", "New description", null, initial.rows()));
            assertThrows(IllegalArgumentException.class, () -> active.previewVoucherTemplate(review, stored, java.util.Set.of()));
            assertEquals(posted.get("VOUCHER"), fixture.snapshot().get("VOUCHER"));
            assertEquals(posted.get("VOUCHER_ROW"), fixture.snapshot().get("VOUCHER_ROW"));
            var other = owner.select(72, 12);
            assertThrows(IllegalArgumentException.class, () -> other.previewVoucherTemplate(review, stored, java.util.Set.of()));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock);
                var connection = DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", "")) {
            var active = owner.select(71, 11);
            assertEquals("New description", active.accountingDefinitions().templates().getFirst().description());
            var store = new org.fribok.bookkeeping.dataformat.NormalizedAccountingStore(connection, clock);
            store.setCurrentCompany(store.getCompanies().getFirst());
            store.setCurrentYear(store.getYears().getFirst());
            var voucher = store.getVouchers().getFirst();
            assertEquals("Old description", voucher.getDescription());
            assertEquals(0, voucher.getRows().getFirst().getDebet().compareTo(new BigDecimal("100")));
            assertEquals(0, voucher.getRows().getLast().getCredit().compareTo(new BigDecimal("100")));
        }
        assertFalse(Files.exists(temp.resolve("template.lck")), "Reopened template database must shut down");
    }

}
