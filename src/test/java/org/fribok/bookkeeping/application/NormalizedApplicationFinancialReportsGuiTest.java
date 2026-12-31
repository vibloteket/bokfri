package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.fribok.bookkeeping.application.NormalizedApplicationFinancialReportsTest.Observed;
import org.fribok.bookkeeping.application.NormalizedApplicationYearCreationTest.Fixture;
import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.fribok.bookkeeping.gui.application.NormalizedFinancialReportsPanel;
import org.fribok.bookkeeping.service.report.FinancialReportSnapshotPdf;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.awt.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.*;

import javax.swing.*;

@Tag("integration")
class NormalizedApplicationFinancialReportsGuiTest {
    static void prepared(Fixture f) throws Exception {
        try (var owner = f.owner()) {
            NormalizedApplicationFinancialReportsTest.postedAndReversed(f, owner);
        }
    }

    @Test
    void explicitTrialAndLedgerShowOpeningTurnoverAndReversalWithoutChangingSqlOrContext()
            throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var owner = f.owner();
                    var host = new Host(owner)) {
                var before = f.snapshot();
                var lease = edt(() -> host.workspace.selection().orElseThrow());
                assertEquals(0, edt(() -> kind(host).getSelectedIndex()));
                assertEquals("", edt(() -> field(host, "from").getText()));
                assertEquals("", edt(() -> field(host, "to").getText()));
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                host.trial();
                assertEquals(2, edt(() -> table(host).getRowCount()));
                edt(
                        () -> {
                            assertEquals(1910, table(host).getValueAt(0, 0));
                            NormalizedApplicationFinancialReportsTest.money(
                                    "15", (BigDecimal) table(host).getValueAt(0, 2));
                            NormalizedApplicationFinancialReportsTest.money(
                                    "100.25", (BigDecimal) table(host).getValueAt(0, 3));
                            NormalizedApplicationFinancialReportsTest.money(
                                    "100.25", (BigDecimal) table(host).getValueAt(0, 4));
                            NormalizedApplicationFinancialReportsTest.money(
                                    "15", (BigDecimal) table(host).getValueAt(0, 5));
                            assertFalse(table(host).isCellEditable(0, 0));
                            assertFalse(area(host, "header").isEditable());
                            return null;
                        });
                host.ledger();
                assertEquals(2, edt(() -> table(host).getRowCount()));
                assertEquals(2, edt(() -> table(host).getValueAt(0, 0)));
                assertEquals(3, edt(() -> table(host).getValueAt(1, 0)));
                edt(
                        () -> {
                            NormalizedApplicationFinancialReportsTest.money(
                                    "115.25", (BigDecimal) table(host).getValueAt(0, 5));
                            NormalizedApplicationFinancialReportsTest.money(
                                    "15", (BigDecimal) table(host).getValueAt(1, 5));
                            assertTrue(
                                    area(host, "header")
                                            .getText()
                                            .contains("2026-06-01 - 2026-06-30"));
                            assertTrue(area(host, "header").getText().contains("CURRENT"));
                            return null;
                        });
                assertEquals(before, f.snapshot());
                assertSame(lease, edt(() -> host.workspace.selection().orElseThrow()));
            }
        }
    }

    @Test
    void changingDatesKindOrAccountClearsPriorResultsAndMalformedDateNeverOpensSql()
            throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var observed = new Observed(f);
                    var host = new Host(observed.owner)) {
                host.trial();
                edt(
                        () -> {
                            field(host, "from").setText("bad-date");
                            return null;
                        });
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
                int opens = observed.opens.get();
                click(host, "generate");
                host.failed();
                assertEquals(opens, observed.opens.get());
                host.trial();
                edt(
                        () -> {
                            kind(host).setSelectedIndex(2);
                            return null;
                        });
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                host.ledger();
                edt(
                        () -> {
                            account(host).setSelectedIndex(0);
                            return null;
                        });
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
            }
        }
    }

    @Test
    void oneInactiveAccountStillRequiresExplicitSelectionAndDatesWithNoDefaults() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture();
                var owner = f.owner()) {
            try (var c = f.open()) {
                c.createStatement()
                        .executeUpdate(
                                "UPDATE account SET active=FALSE WHERE accounting_year_id=(SELECT"
                                    + " id FROM accounting_year WHERE legacy_id=11)");
            }
            try (var host = new Host(owner)) {
                edt(
                        () -> {
                            kind(host).setSelectedIndex(2);
                            return null;
                        });
                click(host, "load");
                host.loaded();
                assertEquals(2, edt(() -> account(host).getItemCount()));
                assertEquals(0, edt(() -> account(host).getSelectedIndex()));
                assertEquals("", edt(() -> field(host, "from").getText()));
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                host.dates();
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                host.pickAccount();
                click(host, "generate");
                host.generated();
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertTrue(edt(() -> area(host, "header").getText().contains("1910")));
            }
        }
    }

    @Test
    void companyReplacementClearsChoicesAndShowsOnlyNewCompanyYearSnapshots() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var owner = f.owner();
                    var host = new Host(owner)) {
                host.ledger();
                var old = edt(() -> host.workspace.selection().orElseThrow().reports());
                host.apply(2);
                assertEquals(0, edt(() -> kind(host).getSelectedIndex()));
                assertEquals(1, edt(() -> account(host).getItemCount()));
                assertEquals("", edt(() -> field(host, "from").getText()));
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertThrows(java.sql.SQLException.class, old::accounts);
                host.ledger();
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertTrue(edt(() -> area(host, "header").getText().contains("72 / 12")));
                edt(
                        () -> {
                            for (int i = 0; i < account(host).getItemCount(); i++)
                                assertFalse(
                                        account(host).getItemAt(i).toString().startsWith("3010 :"));
                            return null;
                        });
            }
        }
    }

    @Test
    void ownReportRequiresExplicitStableIdAndDatesAndKeepsExactAmounts() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            NormalizedApplicationFinancialReportsTest.accounts(f);
            try (var setup = f.owner()) {
                var commands = setup.select(71, 11).vouchers();
                commands.post(commands.preview(NormalizedApplicationFinancialReportsTest.draft(
                        java.time.LocalDate.of(2026, 6, 15), "125.50")));
            }
            try (var c = f.open(); var s = c.createStatement()) {
                s.executeUpdate("""
                        INSERT INTO own_report(id,legacy_id,company_id,number,name)
                        SELECT 2147483648,40,id,7,'Sales' FROM company WHERE legacy_id=71
                        UNION ALL
                        SELECT 2147483649,41,id,7,'Sales' FROM company WHERE legacy_id=72
                        """);
                s.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,0,'HEADING1','Revenue')");
                s.executeUpdate("INSERT INTO own_report_account_row"
                        + " (own_report_id,heading_row_number,row_number,account_number) VALUES (2147483648,0,0,3010)");
                s.executeUpdate("INSERT INTO own_report_account_budget VALUES"
                        + " (2147483648,0,0,DATE '2026-06-01',DATE '2026-06-30',4.000000000000000000000000000001)");
            }
            var before = f.snapshot();
            try (var observed = new Observed(f);
                    var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                    var host = new Host(observed.owner)) {
                host.loadOwnReports();
                assertEquals(2, edt(() -> ownReport(host).getItemCount()));
                assertEquals(0, edt(() -> ownReport(host).getSelectedIndex()));
                assertTrue(edt(() -> ownReport(host).getItemAt(1).toString().contains("2147483648")));
                assertEquals("", edt(() -> field(host, "from").getText()));
                host.dates();
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                edt(() -> {
                    ownReport(host).setSelectedIndex(1);
                    return null;
                });
                click(host, "generate");
                host.generated();
                edt(() -> {
                    var rows = table(host);
                    int sales = rows.getValueAt(0, 0).equals(3010) ? 0 : 1;
                    assertEquals(3010, rows.getValueAt(sales, 0));
                    assertEquals("4.000000000000000000000000000001", rows.getValueAt(sales, 1));
                    assertEquals("125.5", rows.getValueAt(sales, 2));
                    assertEquals("121.499999999999999999999999999999", rows.getValueAt(sales, 3));
                    assertTrue(area(host, "header").getText().contains("71 / 11"));
                    return null;
                });
                observed.entered = new CountDownLatch(1);
                observed.release = new CountDownLatch(1);
                try {
                    click(host, "generate");
                    assertTrue(observed.entered.await(5, TimeUnit.SECONDS));
                    edt(() -> {
                        field(host, "to").setText("2026-06-29");
                        assertEquals(0, table(host).getRowCount());
                        assertFalse(button(host, "export-pdf").isEnabled());
                        return null;
                    });
                } finally {
                    observed.release.countDown();
                    observed.entered = null;
                }
                await(() -> button(host, "generate").isEnabled());
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
                assertFalse(edt(() -> button(host, "export-pdf").isEnabled()));
                host.apply(2);
                assertEquals(1, edt(() -> ownReport(host).getItemCount()));
                assertEquals("", edt(() -> field(host, "from").getText()));
                host.loadOwnReports();
                assertEquals(2, edt(() -> ownReport(host).getItemCount()));
                assertTrue(edt(() -> ownReport(host).getItemAt(1).toString().contains("2147483649")));
                assertEquals(0, edt(() -> table(host).getRowCount()));
            }
            assertEquals(before, f.snapshot());
        }
    }

    @Test
    void renamingOwnReportRejectsStaleDefinitionAndChangesOnlyItsTitle() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture(); var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            insertReportTitles(f);
            try (var owner = f.owner(); var host = new Host(owner)) {
                host.loadOwnReports();
                assertFalse(edt(() -> button(host, "own-load-title").isEnabled()));
                pickFirstOwnReport(host);
                click(host, "own-load-title");
                await(() -> field(host, "own-title").isEnabled());
                assertEquals("Before  ", edt(() -> field(host, "own-title").getText()));
                assertFalse(edt(() -> button(host, "own-save-title").isEnabled()));
                try (var c = f.open(); var s = c.createStatement()) {
                    s.executeUpdate("UPDATE own_report_heading SET heading='Changed elsewhere' WHERE own_report_id=2147483648");
                }
                var before = f.snapshot();
                setOwnTitle(host, "Won't save");
                click(host, "own-save-title");
                host.failed();
                assertEquals(before, f.snapshot());
                assertFalse(edt(() -> button(host, "own-save-title").isEnabled()));
                click(host, "own-load-title");
                await(() -> field(host, "own-title").isEnabled());
                setOwnTitle(host, "   ");
                assertFalse(edt(() -> button(host, "own-save-title").isEnabled()));
                setOwnTitle(host, "  New title  ");
                click(host, "own-save-title");
                await(() -> area(host, "status").getText().equals(text("owntitlesaved")));
                assertTrue(edt(() -> ownReport(host).getSelectedItem().toString().contains("  New title  ")));
                assertFalse(edt(() -> button(host, "export-pdf").isEnabled()));
                host.dates();
                click(host, "generate");
                host.generated();
                assertTrue(edt(() -> area(host, "header").getText().contains("  New title  ")));
                assertEquals(before.stream().map(s -> s.startsWith("OWN_REPORT|2147483648|")
                        ? s.replace("|Before  |", "|  New title  |") : s).sorted().toList(), f.snapshot());
                click(host, "own-load-title");
                await(() -> field(host, "own-title").isEnabled());
                host.apply(2);
                assertEquals("", edt(() -> field(host, "own-title").getText()));
                assertFalse(edt(() -> button(host, "own-save-title").isEnabled()));
                host.loadOwnReports();
                assertTrue(edt(() -> ownReport(host).getItemAt(1).toString().contains("2147483649")));
            }
        }
    }

    @Test
    void ownReportTitleCommitUncertaintyDisablesOtherWorkspaceActions() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture(); var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            insertReportTitles(f);
            try (var owner = f.owner(); var host = new Host(owner)) {
                host.loadOwnReports();
                pickFirstOwnReport(host);
                click(host, "own-load-title");
                await(() -> field(host, "own-title").isEnabled());
                setOwnTitle(host, "Committed once");
                f.loseNextCommitAcknowledgement.set(true);
                click(host, "own-save-title");
                await(() -> host.workspace.isBlocked()
                        && area(host, "status").getText().equals(text("blocked")));
                edt(() -> {
                    assertFalse(button(host, "own-save-title").isEnabled());
                    assertFalse(find(host.frame, "workspace-apply").isEnabled());
                    assertEquals("", field(host, "own-title").getText());
                    return null;
                });
                try (var c = f.open(); var s = c.createStatement(); var row = s.executeQuery(
                        "SELECT name FROM own_report WHERE id=2147483648")) {
                    assertTrue(row.next());
                    assertEquals("Committed once", row.getString(1));
                }
            }
        }
    }

    @Test
    void exportsFrozenOwnReportInOriginalLayoutWithoutSqlOrOverwrite(@TempDir Path directory)
            throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var output = directory.resolve("own.pdf");
        try (var f = new Fixture(); var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = f.owner()) {
            try (var c = f.open(); var s = c.createStatement()) {
                s.executeUpdate("""
                        INSERT INTO own_report(id,legacy_id,company_id,number,name)
                        SELECT 2147483648,40,id,7,'Captured sales' FROM company WHERE legacy_id=71
                        """);
                s.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,0,'HEADING1','Revenue')");
            }
            var lease = owner.select(71, 11);
            var panel = edt(() -> {
                var result = new NormalizedFinancialReportsPanel(parent -> output,
                        new FinancialReportSnapshotPdf()::export);
                result.replaceSelection(lease);
                return result;
            });
            try {
                edt(() -> {
                    var kinds = (JComboBox<?>) find(panel, "financial-report-kind");
                    for (int i = 0; i < kinds.getItemCount(); i++) {
                        if (text("own").equals(kinds.getItemAt(i).toString())) kinds.setSelectedIndex(i);
                    }
                    var export = (JButton) find(panel, "financial-report-export-own-layout");
                    assertTrue(export.isVisible());
                    assertFalse(export.isEnabled());
                    ((JButton) find(panel, "financial-report-load")).doClick();
                    return null;
                });
                var choices = edt(() -> (JComboBox<?>) find(panel, "financial-report-own-report"));
                await(() -> choices.getItemCount() == 2 && !panel.isBusy());
                var status = edt(() -> (JTextArea) find(panel, "financial-report-status"));
                var to = edt(() -> (JTextField) find(panel, "financial-report-to"));
                var export = edt(() -> (JButton) find(panel, "financial-report-export-own-layout"));
                edt(() -> {
                    choices.setSelectedIndex(1);
                    ((JTextField) find(panel, "financial-report-from")).setText("2026-06-01");
                    to.setText("2026-06-30");
                    ((JButton) find(panel, "financial-report-generate")).doClick();
                    return null;
                });
                await(export::isEnabled);
                try (var c = f.open(); var s = c.createStatement()) {
                    s.executeUpdate("UPDATE own_report SET name='Changed after capture'");
                }
                int opens = f.opens.get();
                var before = f.snapshot();
                edt(() -> { export.doClick(); return null; });
                await(() -> status.getText().startsWith(text("pdfsaved")));
                byte[] original = Files.readAllBytes(output);
                try (var pdf = Loader.loadPDF(original)) {
                    String body = new PDFTextStripper().getText(pdf);
                    assertTrue(body.contains("Captured sales"), body);
                    assertFalse(body.contains("Changed after capture"), body);
                }
                edt(() -> { export.doClick(); return null; });
                await(() -> status.getText().startsWith(text("pdffailed")));
                assertArrayEquals(original, Files.readAllBytes(output));
                try (var files = Files.list(directory)) {
                    assertEquals(java.util.List.of(output), files.toList());
                }
                edt(() -> {
                    to.setText("2026-06-29");
                    assertFalse(export.isEnabled());
                    return null;
                });
                assertEquals(opens, f.opens.get());
                assertEquals(before, f.snapshot());
            } finally {
                edt(() -> { panel.close(); return null; });
            }
        }
    }

    @Test
    void editorChangesSelectedHeadingAccountAndBudgetThroughTheGuardedGui() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture(); var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            insertReportTitles(f);
            try (var owner = f.owner(); var host = new Host(owner)) {
                host.loadOwnReports();
                pickFirstOwnReport(host);
                var error = new java.util.concurrent.atomic.AtomicReference<Throwable>();
                var acted = new java.util.concurrent.atomic.AtomicBoolean();
                var timer = edt(() -> {
                    var t = new Timer(25, event -> {
                        for (var window : Window.getWindows()) {
                            if (!(window instanceof JDialog dialog) || !dialog.isShowing()) continue;
                            var name = find(dialog, "own-definition-name");
                            if (!(name instanceof JTextField field)) continue;
                            var pane = (JOptionPane) dialog.getContentPane().getComponent(0);
                            try {
                                field.setText("Edited in GUI");
                                var headings = (JTable) find(dialog, "own-definition-headings");
                                var accounts = (JTable) find(dialog, "own-definition-accounts");
                                var budgets = (JTable) find(dialog, "own-definition-budgets");
                                headings.setRowSelectionInterval(0, 0);
                                headings.setValueAt("Revised heading", 0, 1);
                                accounts.setRowSelectionInterval(0, 0);
                                accounts.setValueAt("Edited description", 0, 1);
                                budgets.setValueAt("5.125", 0, 2);
                                acted.set(true);
                                pane.setValue(JOptionPane.OK_OPTION);
                            } catch (Throwable failure) {
                                error.set(failure);
                                pane.setValue(JOptionPane.CANCEL_OPTION);
                            }
                        }
                    });
                    t.start();
                    ((JButton) find(host.frame, "own-definition-edit")).doClick();
                    return t;
                });
                try {
                    await(() -> error.get() != null || (acted.get()
                            && ownReport(host).getSelectedItem().toString().contains("Edited in GUI")));
                    assertNull(error.get());
                } finally { edt(() -> { timer.stop(); return null; }); }
                try (var c = f.open(); var sql = c.createStatement(); var rows = sql.executeQuery("""
                        SELECT r.name,h.heading,a.description,b.amount FROM own_report r
                        JOIN own_report_heading h ON h.own_report_id=r.id
                        JOIN own_report_account_row a ON a.own_report_id=h.own_report_id
                        JOIN own_report_account_budget b ON b.own_report_id=a.own_report_id
                        WHERE r.id=2147483648
                        """)) {
                    assertTrue(rows.next());
                    assertEquals("Edited in GUI", rows.getString(1));
                    assertEquals("Revised heading", rows.getString(2));
                    assertEquals("Edited description", rows.getString(3));
                    assertEquals(0, rows.getBigDecimal(4).compareTo(new BigDecimal("5.125")));
                }
                host.apply(2);
                host.loadOwnReports();
                assertTrue(edt(() -> ownReport(host).getItemAt(1).toString().contains("Before  ")));
            }
        }
    }

    @Test
    void createCopyAndDeleteDefinitionThroughGuiAndCancelIsReadOnly() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture(); var guard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            insertReportTitles(f);
            try (var owner = f.owner(); var host = new Host(owner)) {
                host.loadOwnReports();
                assertEquals(2, edt(() -> ownReport(host).getItemCount()));
                definitionDialog(host, "create", "Created in GUI", JOptionPane.OK_OPTION);
                await(() -> ownReport(host).getSelectedItem().toString().contains("Created in GUI"));
                assertEquals(3, edt(() -> ownReport(host).getItemCount()));
                definitionDialog(host, "copy", "Copied in GUI", JOptionPane.OK_OPTION);
                await(() -> ownReport(host).getSelectedItem().toString().contains("Copied in GUI"));
                assertEquals(4, edt(() -> ownReport(host).getItemCount()));
                var before = f.snapshot();
                definitionDialog(host, "delete", null, JOptionPane.CANCEL_OPTION);
                assertEquals(before, f.snapshot());
                assertTrue(edt(() -> ownReport(host).getSelectedItem().toString().contains("Copied in GUI")));
                definitionDialog(host, "delete", null, JOptionPane.OK_OPTION);
                await(() -> ownReport(host).getItemCount() == 3 && ownReport(host).getSelectedIndex() == 0);
                try (var c = f.open(); var sql = c.createStatement(); var rows = sql.executeQuery(
                        "SELECT COUNT(*) FROM own_report WHERE name='Copied in GUI'")) {
                    assertTrue(rows.next()); assertEquals(0, rows.getInt(1));
                }
                host.apply(2);
                host.loadOwnReports();
                assertEquals(2, edt(() -> ownReport(host).getItemCount()));
                assertTrue(edt(() -> ownReport(host).getItemAt(1).toString().contains("Before  ")));
            }
        }
    }

    private static void definitionDialog(Host host, String action, String name, int result) throws Exception {
        var acted = new java.util.concurrent.atomic.AtomicBoolean();
        var error = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var timer = edt(() -> {
            var button = (JButton) find(host.frame, "own-definition-" + action);
            assertTrue(button.isEnabled());
            var t = new Timer(25, event -> {
                for (var window : Window.getWindows()) {
                    if (!(window instanceof JDialog dialog) || !dialog.isShowing()
                            || !dialog.getTitle().equals(button.getText())) continue;
                    var pane = (JOptionPane) dialog.getContentPane().getComponent(0);
                    try {
                        if (name != null) ((JTextField) find(dialog, "own-definition-name")).setText(name);
                        acted.set(true);
                        pane.setValue(result);
                    } catch (Throwable failure) {
                        error.set(failure); pane.setValue(JOptionPane.CANCEL_OPTION);
                    }
                }
            });
            t.start(); button.doClick(); return t;
        });
        try {
            await(() -> acted.get() || error.get() != null);
            assertNull(error.get());
        } finally { edt(() -> { timer.stop(); return null; }); }
    }

    private static void insertReportTitles(Fixture f) throws Exception {
        try (var c = f.open(); var s = c.createStatement()) {
            s.executeUpdate("""
                    INSERT INTO own_report(id,legacy_id,company_id,number,name)
                    SELECT 2147483648,40,id,7,'Before  ' FROM company WHERE legacy_id=71
                    UNION ALL
                    SELECT 2147483649,41,id,7,'Before  ' FROM company WHERE legacy_id=72
                    """);
            s.executeUpdate("INSERT INTO own_report_heading VALUES (2147483648,0,'HEADING1','Revenue')");
            s.executeUpdate("INSERT INTO own_report_account_row"
                    + " (own_report_id,heading_row_number,row_number,account_number) VALUES (2147483648,0,0,1910)");
            s.executeUpdate("INSERT INTO own_report_account_budget VALUES"
                    + " (2147483648,0,0,DATE '2026-06-01',DATE '2026-06-30',4.000000000000000000000000000001)");
        }
    }

    private static void pickFirstOwnReport(Host host) throws Exception {
        edt(() -> {
            ownReport(host).setSelectedIndex(1);
            return null;
        });
    }

    private static void setOwnTitle(Host host, String title) throws Exception {
        edt(() -> {
            field(host, "own-title").setText(title);
            return null;
        });
    }

    @Test
    void readFailureClearsOldResultsAndCanRecoverWithoutUncertainty() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var observed = new Observed(f);
                    var host = new Host(observed.owner)) {
                host.trial();
                observed.failure = "query";
                click(host, "generate");
                host.failed();
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
                assertFalse(observed.owner.isBlocked());
                observed.failure = "";
                click(host, "generate");
                host.generated();
                assertEquals(2, edt(() -> table(host).getRowCount()));
            }
        }
    }

    @Test
    void pendingReportInterlocksHostAndAllVoucherCommandsWithoutPollingSql() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var observed = new Observed(f);
                    var host = new Host(observed.owner)) {
                host.trialInputs();
                observed.entered = new CountDownLatch(1);
                observed.release = new CountDownLatch(1);
                try {
                    click(host, "generate");
                    assertTrue(observed.entered.await(5, TimeUnit.SECONDS));
                    int opens = observed.opens.get();
                    edt(
                            () -> {
                                assertFalse(
                                        ((JButton) find(host.frame, "workspace-reload"))
                                                .isEnabled());
                                assertFalse(
                                        ((JComboBox<?>) find(host.frame, "workspace-company"))
                                                .isEnabled());
                                assertFalse(
                                        ((JButton) find(host.frame, "voucher-create-load"))
                                                .isEnabled());
                                assertFalse(
                                        ((JButton) find(host.frame, "voucher-register-refresh"))
                                                .isEnabled());
                                assertFalse(
                                        ((JTextField) find(host.frame, "voucher-reversal-source"))
                                                .isEnabled());
                                // An accepted reload sets the loading status synchronously on the EDT.
                                var status = (JTextArea) find(host.frame, "workspace-status");
                                String beforeReload = status.getText();
                                host.workspace.reload();
                                assertEquals(beforeReload, status.getText());
                                return null;
                            });
                    assertEquals(opens, observed.opens.get());
                } finally {
                    observed.release.countDown();
                }
                host.generated();
                assertTrue(
                        edt(
                                () ->
                                        ((JButton) find(host.frame, "voucher-register-refresh"))
                                                .isEnabled()));
            }
        }
    }

    @Test
    void closureClearsAndFencesPendingReadWithoutDisposingCallerWindow() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var observed = new Observed(f);
                    var host = new Host(observed.owner)) {
                host.trialInputs();
                observed.entered = new CountDownLatch(1);
                observed.release = new CountDownLatch(1);
                int closed = observed.closes.get();
                try {
                    click(host, "generate");
                    assertTrue(observed.entered.await(5, TimeUnit.SECONDS));
                    edt(
                            () -> {
                                host.workspace.close();
                                assertTrue(host.frame.isDisplayable());
                                return null;
                            });
                } finally {
                    observed.release.countDown();
                }
                await(() -> observed.closes.get() > closed);
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
                assertEquals(text("closed"), edt(() -> area(host, "status").getText()));
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
            }
        }
    }

    @Test
    void uncertainCommitElsewhereRetiresAndClearsPreviouslyGeneratedReports() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var f = new Fixture()) {
            prepared(f);
            try (var owner = f.owner();
                    var host = new Host(owner)) {
                host.trial();
                var lease = edt(() -> host.workspace.selection().orElseThrow());
                var token =
                        lease.vouchers()
                                .preview(
                                        NormalizedApplicationFinancialReportsTest.draft(
                                                java.time.LocalDate.of(2026, 6, 17), "25"));
                f.failure = "after";
                assertThrows(java.sql.SQLException.class, () -> lease.vouchers().post(token));
                await(() -> area(host, "status").getText().equals(text("blocked")));
                assertEquals(0, edt(() -> table(host).getRowCount()));
                assertEquals("", edt(() -> area(host, "header").getText()));
                assertFalse(edt(() -> button(host, "generate").isEnabled()));
                int opens = f.opens.get();
                assertThrows(java.sql.SQLException.class, lease.reports()::accounts);
                assertEquals(opens, f.opens.get());
            }
        }
    }

    private static final class Host implements AutoCloseable {
        final JFrame frame;
        final NormalizedDocumentWorkspace workspace;

        Host(NormalizedApplicationOwner owner) throws Exception {
            frame = edt(JFrame::new);
            workspace =
                    edt(
                            () -> {
                                var p = new NormalizedDocumentWorkspace(frame, owner);
                                frame.add(p);
                                frame.setSize(1300, 1100);
                                frame.setVisible(true);
                                return p;
                            });
            await(
                    () ->
                            !workspace.isBusy()
                                    && ((JComboBox<?>) find(frame, "workspace-company"))
                                                    .getItemCount()
                                            == 3);
            apply(1);
            edt(
                    () -> {
                        ((JTabbedPane) find(frame, "workspace-documents")).setSelectedIndex(5);
                        return null;
                    });
        }

        void apply(int index) throws Exception {
            edt(
                    () -> {
                        ((JComboBox<?>) find(frame, "workspace-company")).setSelectedIndex(index);
                        ((JComboBox<?>) find(frame, "workspace-year")).setSelectedIndex(1);
                        ((JButton) find(frame, "workspace-apply")).doClick();
                        return null;
                    });
            int company = index == 1 ? 71 : 72;
            await(
                    () ->
                            !workspace.isBusy()
                                    && workspace
                                            .selection()
                                            .map(s -> s.company().id() == company)
                                            .orElse(false)
                                    && kind(this).isEnabled()
                                    && ((JButton) find(frame, "document-refresh")).isEnabled()
                                    && ((JButton) find(frame, "supplier-document-refresh"))
                                            .isEnabled());
        }

        void dates() throws Exception {
            edt(
                    () -> {
                        field(this, "from").setText("2026-06-01");
                        field(this, "to").setText("2026-06-30");
                        return null;
                    });
        }

        void trialInputs() throws Exception {
            edt(
                    () -> {
                        kind(this).setSelectedIndex(1);
                        return null;
                    });
            dates();
        }

        void trial() throws Exception {
            trialInputs();
            click(this, "generate");
            generated();
        }

        void ledger() throws Exception {
            edt(
                    () -> {
                        kind(this).setSelectedIndex(2);
                        return null;
                    });
            dates();
            click(this, "load");
            loaded();
            assertEquals(0, edt(() -> account(this).getSelectedIndex()));
            pickAccount();
            click(this, "generate");
            generated();
        }

        void loadOwnReports() throws Exception {
            edt(() -> {
                for (int i = 0; i < kind(this).getItemCount(); i++) {
                    if (kind(this).getItemAt(i).toString().equals(text("own"))) {
                        kind(this).setSelectedIndex(i);
                        return null;
                    }
                }
                throw new AssertionError("Own report option missing");
            });
            click(this, "load");
            await(() -> button(this, "load").isEnabled()
                    && area(this, "status").getText().startsWith(text("ownloaded")));
        }

        void pickAccount() throws Exception {
            edt(
                    () -> {
                        int chosen = -1;
                        for (int i = 1; i < account(this).getItemCount(); i++)
                            if (account(this).getItemAt(i).toString().startsWith("1910 :"))
                                chosen = i;
                        assertTrue(chosen > 0);
                        account(this).setSelectedIndex(chosen);
                        return null;
                    });
        }

        void loaded() throws Exception {
            await(
                    () ->
                            button(this, "load").isEnabled()
                                    && area(this, "status").getText().startsWith(text("loaded")));
        }

        void generated() throws Exception {
            await(
                    () ->
                            kind(this).isEnabled()
                                    && area(this, "status")
                                            .getText()
                                            .startsWith(text("generated")));
        }

        void failed() throws Exception {
            await(
                    () ->
                            kind(this).isEnabled()
                                    && area(this, "status").getText().startsWith(text("failed")));
        }

        public void close() throws Exception {
            edt(
                    () -> {
                        workspace.close();
                        frame.dispose();
                        return null;
                    });
        }
    }

    private static String text(String key) {
        return SSBundle.getBundle().getString("normalized.financialreports." + key);
    }

    private static JComboBox<?> kind(Host h) {
        return (JComboBox<?>) find(h.frame, "financial-report-kind");
    }

    private static JComboBox<?> account(Host h) {
        return (JComboBox<?>) find(h.frame, "financial-report-account");
    }

    private static JComboBox<?> ownReport(Host h) {
        return (JComboBox<?>) find(h.frame, "financial-report-own-report");
    }

    private static JTextField field(Host h, String key) {
        return (JTextField) find(h.frame, "financial-report-" + key);
    }

    private static JButton button(Host h, String key) {
        return (JButton) find(h.frame, "financial-report-" + key);
    }

    private static JTextArea area(Host h, String key) {
        return (JTextArea) find(h.frame, "financial-report-" + key);
    }

    private static JTable table(Host h) {
        return (JTable) find(h.frame, "financial-report-rows");
    }

    private static Component find(Container root, String name) {
        for (var c : root.getComponents()) {
            if (name.equals(c.getName())) return c;
            if (c instanceof Container child) {
                var found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void click(Host h, String key) throws Exception {
        edt(
                () -> {
                    assertTrue(button(h, key).isEnabled(), key);
                    button(h, key).doClick();
                    return null;
                });
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < end) {
            if (edt(condition)) return;
            Thread.sleep(20);
        }
        fail("Timed out waiting for financial reports");
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
