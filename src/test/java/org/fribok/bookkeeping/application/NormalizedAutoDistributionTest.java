package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.FutureTask;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.fribok.bookkeeping.application.NormalizedManualVoucherCommands.Row;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.Distribution;
import org.fribok.bookkeeping.dataformat.NormalizedAccountingDefinitions.DistributionRow;
import org.junit.jupiter.api.Test;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAutoDist;
import se.swedsoft.bookkeeping.data.SSAutoDistRow;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.voucher.panel.SSVoucherPanel;

class NormalizedAutoDistributionTest {
    private static BigDecimal d(String value) { return new BigDecimal(value); }
    private static DistributionRow row(int n, int account, String pct, String debit, String credit) {
        return new DistributionRow(n, account, null, pct == null ? null : d(pct),
                debit == null ? null : d(debit), credit == null ? null : d(credit), null, null);
    }

    @Test
    void explicitAndConfiguredTriggerAmountsUseExactSignedPercentages() {
        var distribution = new Distribution(1910, "Test", d("-100"), List.of(
                row(0, 3010, "25", null, null), row(1, 4010, "-25", null, null),
                row(2, 5010, null, "75", null)));
        var result = NormalizedAutoDistribution.apply(distribution, new Row(1910, null, null));
        assertEquals(0, result.trigger().credit().compareTo(d("100")));
        assertEquals(0, result.rows().get(0).debit().compareTo(d("25")));
        assertEquals(0, result.rows().get(1).credit().compareTo(d("25")));
        assertEquals(0, result.rows().get(2).debit().compareTo(d("75")));
        var explicit = NormalizedAutoDistribution.apply(distribution, new Row(1910, d("200"), null));
        assertEquals(0, explicit.trigger().debit().compareTo(d("200")));
        assertEquals(0, explicit.rows().get(0).debit().compareTo(d("50")));
        assertThrows(IllegalArgumentException.class, () -> NormalizedAutoDistribution.apply(distribution, new Row(1, d("100"), null)));
        assertThrows(IllegalArgumentException.class, () -> NormalizedAutoDistribution.apply(distribution, new Row(1910, d("1"), d("1"))));
        var fractional = new Distribution(1910, "Fraction", null, List.of(row(0, 3010, "33.33", null, null)));
        assertThrows(IllegalArgumentException.class, () -> NormalizedAutoDistribution.apply(fractional, new Row(1910, d("1"), null)));
        var ambiguous = new Distribution(1910, "Ambiguous", null, List.of(row(0, 3010, "0", "10", null)));
        assertThrows(IllegalArgumentException.class, () -> NormalizedAutoDistribution.apply(ambiguous, new Row(1910, d("100"), null)));
    }

    @Test
    void percentagesAndFixedRowsMatchOriginalVoucherPanel() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var input = new Distribution(1910, "Test", null, List.of(
                row(0, 3010, "25", null, null), row(1, 4010, "-25", null, null),
                row(2, 5010, null, "75", null)));
        var expected = NormalizedAutoDistribution.apply(input, new Row(1910, d("100"), null)).rows();
        var db = se.swedsoft.bookkeeping.data.system.SSDB.getInstance();
        var connectionField = db.getClass().getDeclaredField("iConnection");
        var companyField = db.getClass().getDeclaredField("iCurrentCompany");
        var yearField = db.getClass().getDeclaredField("iCurrentYear");
        for (var field : List.of(connectionField, companyField, yearField)) field.setAccessible(true);
        var previousConnection = connectionField.get(db);
        var previousCompany = companyField.get(db);
        var previousYear = yearField.get(db);
        try (var connection = java.sql.DriverManager.getConnection("jdbc:hsqldb:mem:legacy_distribution_" + System.nanoTime(), "SA", "")) {
            try (var sql = connection.createStatement()) {
                sql.execute("CREATE TABLE tbl_unit(unit OTHER)");
                sql.execute("CREATE TABLE tbl_currency(currency OTHER)");
            }
            connectionField.set(db, connection);
            companyField.set(db, null);
            yearField.set(db, null);
        var task = new FutureTask<List<se.swedsoft.bookkeeping.data.SSVoucherRow>>(() -> {
            var dialog = new SSDialog((JFrame) null, "parity", false);
            try {
                var panel = new SSVoucherPanel(dialog);
                var voucher = new SSVoucher(1, LocalDate.of(2026, 1, 1));
                var field = SSVoucherPanel.class.getDeclaredField("iVoucher");
                field.setAccessible(true);
                field.set(panel, voucher);
                var legacy = new SSAutoDist();
                for (var item : input.rows()) {
                    var legacyRow = new SSAutoDistRow(new SSAccount(item.account()));
                    legacyRow.setPercentage(item.percentage());
                    legacyRow.setDebet(item.debit());
                    legacyRow.setCredit(item.credit());
                    legacy.getRows().add(legacyRow);
                }
                var method = SSVoucherPanel.class.getDeclaredMethod("doAutoDistributionForRows", SSAutoDist.class, BigDecimal.class);
                method.setAccessible(true);
                method.invoke(panel, legacy, d("100"));
                return List.copyOf(voucher.getRows());
            } finally { dialog.dispose(); }
        });
        SwingUtilities.invokeAndWait(task);
        var legacy = task.get();
        assertEquals(expected.size(), legacy.size());
        for (int i = 0; i < legacy.size(); i++) {
            assertEquals(expected.get(i).account(), legacy.get(i).getAccountNr());
            if (expected.get(i).debit() == null) assertNull(legacy.get(i).getDebet());
            else assertEquals(0, expected.get(i).debit().compareTo(legacy.get(i).getDebet()));
            if (expected.get(i).credit() == null) assertNull(legacy.get(i).getCredit());
            else assertEquals(0, expected.get(i).credit().compareTo(legacy.get(i).getCredit()));
        }
        } finally {
            connectionField.set(db, previousConnection);
            companyField.set(db, previousCompany);
            yearField.set(db, previousYear);
        }
    }
}
