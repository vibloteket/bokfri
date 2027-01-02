package org.fribok.bookkeeping.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fribok.bookkeeping.cli.BokfriCli;
import org.fribok.bookkeeping.dataformat.NormalizedMigrationService;
import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.io.ObjectInputFilter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

@Tag("integration")
class NormalizedApplicationMigratedAccountingGuiTest {
    private static final String FIXTURE = "/compat/v1.0.1/database-v1.0.1.zip";
    private static final String DESCRIPTION = "Migration parity voucher";
    private static final LocalDate DATE = LocalDate.of(2008, 6, 15);
    private static final int BANK = 1930;
    private static final int INCOME = 3011;
    private static final List<List<String>> REPORTS = List.of(
            List.of("general-ledger", "--account", Integer.toString(BANK)),
            List.of("balance-sheet"), List.of("income-statement"));

    // Surefire runs this integration class in its own JVM. Install a process-wide
    // filter so the guard also sees deserialization in Swing and database workers.
    private static volatile AtomicInteger deserializationAttempts;

    @BeforeAll
    static void installDeserializationGuard() {
        ObjectInputFilter.Config.setSerialFilter(info -> {
            var attempts = deserializationAttempts;
            if (attempts == null) return ObjectInputFilter.Status.UNDECIDED;
            attempts.incrementAndGet();
            return ObjectInputFilter.Status.REJECTED;
        });
    }

    private static AutoCloseable rejectDeserialization() {
        var attempts = new AtomicInteger();
        deserializationAttempts = attempts;
        return () -> {
            deserializationAttempts = null;
            assertEquals(0, attempts.get(), "ObjectInputStream filter callbacks in normalized workflow");
        };
    }

    @Test
    void postsInMigratedWorkspaceAndMatchesLegacyReportsAfterDatabaseRestart(@TempDir Path temp)
            throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        Path legacy = temp.resolve("legacy");
        Path normalized = temp.resolve("normalized");
        extract(legacy);
        extract(normalized);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(normalized);
        cli(legacy, List.of(), List.of("database", "migrate"));
        int company = cli(legacy, List.of(), List.of("company", "list"))
                .required("companies").get(0).required("id").intValue();
        List<String> companyContext = List.of("--company-id", Integer.toString(company));
        var year = cli(legacy, companyContext, List.of("year", "list")).required("years").get(0);
        int yearId = year.required("id").intValue();
        LocalDate from = LocalDate.parse(year.required("from").asText());
        LocalDate to = LocalDate.parse(year.required("to").asText());
        var context = List.of("--company-id", Integer.toString(company), "--year-id", Integer.toString(yearId));
        var before = reports(legacy, context);
        Path input = Files.writeString(temp.resolve("voucher.json"), """
                {"date":"%s","description":"%s","rows":[
                  {"account":%d,"debit":125.50},{"account":%d,"credit":125.50}]}
                """.formatted(DATE, DESCRIPTION, BANK, INCOME));
        cli(legacy, context, List.of("voucher", "create", "--file", input.toString()));
        var expected = reports(legacy, context);
        for (int i = 0; i < REPORTS.size(); i++) assertNotEquals(before.get(i), expected.get(i), REPORTS.get(i).toString());

        String url = "jdbc:hsqldb:file:" + normalized.resolve("db/JFSDB");
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var serializationGuard = rejectDeserialization()) {
            assertEquals(before, reports(normalized, context));
            try (var host = new Host(normalized)) {
                var scope = host.select(company, yearId);
                assertFalse(scope.reports().accountLedger(BANK, from, to).report().rows().stream()
                        .anyMatch(row -> DESCRIPTION.equals(row.description())));
                host.post();
            }
            shutdown(url);
            try (var reopened = new Host(normalized)) {
                var scope = reopened.select(company, yearId);
                var ledger = scope.reports().accountLedger(BANK, from, to).report();
                var rows = ledger.rows().stream().filter(row -> DESCRIPTION.equals(row.description())).toList();
                assertEquals(1, rows.size());
                assertEquals(DATE, rows.getFirst().date());
                assertEquals(0, new BigDecimal("125.50").compareTo(rows.getFirst().debit()));
                assertEquals(0, new BigDecimal(expected.get(0).required("closing").asText()).compareTo(ledger.closing()));
                assertEquals(0, new BigDecimal(expected.get(1).required("currentResult").asText())
                        .compareTo(scope.reports().balanceSheet(to).report().currentResult()));
                assertEquals(0, new BigDecimal(expected.get(2).required("result").asText())
                        .compareTo(scope.reports().incomeStatement(from, to).report().result()));
            } finally {
                shutdown(url);
            }
            assertEquals(expected, reports(normalized, context));
            try (var db = DriverManager.getConnection(url, "sa", "");
                    var columns = db.getMetaData().getColumns(null, "PUBLIC", "%", "%")) {
                assertTrue(columns.next(), "Expected columns in active catalog");
                do {
                    String table = columns.getString("TABLE_NAME");
                    assertFalse(table.startsWith("TBL_"), table);
                    assertNotEquals(java.sql.Types.JAVA_OBJECT, columns.getInt("DATA_TYPE"), table);
                } while (columns.next());
            } finally {
                shutdown(url);
            }
        }
    }

    @Test
    void productionCliPostsCustomerJournalsUnderBothLegacyTraps(@TempDir Path temp) throws Exception {
        Path data = temp.resolve("normalized");
        extract(data);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(data);
        var context = List.of("--company-id", "40", "--year-id", "47");
        var customer = Files.writeString(temp.resolve("customer.json"),
                """
                {"number":"TRAP-TEST","name":"Guarded journal customer"}
                """);
        var invoice = Files.writeString(temp.resolve("invoice.json"),
                """
                {"customerNumber":"TRAP-TEST","date":"%s","rows":[
                  {"description":"Service","quantity":1,"unitPrice":100,"vatRate":0,"salesAccount":%d}]}
                """.formatted(DATE, INCOME));
        var period = List.of("--from", DATE.toString(), "--to", DATE.toString());
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var serializationGuard = rejectDeserialization()) {
            cli(data, context, List.of("customer", "create", "--file", customer.toString()));
            String number = cli(data, context, List.of("invoice", "create", "--file", invoice.toString()))
                    .required("number").asText();
            var journal = new ArrayList<>(List.of("invoice", "journal"));
            journal.addAll(period);
            var preview = cli(data, context, journal);
            assertFalse(preview.required("committed").asBoolean());
            assertFalse(cli(data, context, List.of("invoice", "show", number)).required("entered").asBoolean());
            journal.add("--commit");
            var posted = cli(data, context, journal);
            var ledger = cli(data, context, List.of("voucher", "show", posted.required("voucherNumber").asText()));
            assertEquals(preview.required("debitTotal"), ledger.required("debitTotal"));
            assertEquals(preview.required("creditTotal"), ledger.required("creditTotal"));
            assertTrue(cli(data, context, List.of("invoice", "show", number)).required("entered").asBoolean());

            var payment = Files.writeString(temp.resolve("payment.json"), """
                    {"date":"%s","text":"Guarded payment","rows":[{"invoiceNumber":%s,"amount":25}]}
                    """.formatted(DATE, number));
            String paymentNumber = cli(data, context, List.of("inpayment", "create", "--file", payment.toString()))
                    .required("number").asText();
            var paymentJournal = new ArrayList<>(List.of("inpayment", "journal"));
            paymentJournal.addAll(period);
            assertFalse(cli(data, context, paymentJournal).required("committed").asBoolean());
            paymentJournal.add("--commit");
            var postedPayment = cli(data, context, paymentJournal);
            assertTrue(postedPayment.required("voucherNumber").asInt() > 0);
            assertTrue(cli(data, context, List.of("inpayment", "show", paymentNumber)).required("entered").asBoolean());
            assertEquals("75.00", cli(data, context, List.of("invoice", "show", number)).required("balance").asText());
        }
    }

    @Test
    void productionCliUsesReviewedInputVatForSupplierJournalsUnderBothLegacyTraps(@TempDir Path temp)
            throws Exception {
        Path data = temp.resolve("normalized");
        extract(data);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(data);
        var context = List.of("--company-id", "40", "--year-id", "47");
        var supplier = Files.writeString(temp.resolve("supplier.json"),
                """
                {"number":"TRAP-SUPPLIER","name":"Guarded journal supplier"}
                """);
        var invoice = Files.writeString(temp.resolve("supplier-invoice.json"),
                """
                {"supplierNumber":"TRAP-SUPPLIER","date":"%s","vat":25,"rows":[
                  {"description":"Supplies","quantity":1,"unitPrice":100,"account":4010}]}
                """.formatted(DATE));
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var serializationGuard = rejectDeserialization()) {
            var defaults = cli(data, context, List.of("company", "input-vat"));
            int original = defaults.required("current").asInt();
            int replacement = -1;
            for (var account : defaults.required("eligibleAccounts")) {
                if (account.asInt() != original) {
                    replacement = account.asInt();
                    break;
                }
            }
            assertTrue(replacement > 0, "Fixture needs an alternative eligible input VAT account");
            String proposed = Integer.toString(replacement);
            cli(data, context, List.of("company", "input-vat", "--account", proposed));
            assertEquals(original, cli(data, context, List.of("company", "input-vat")).required("current").asInt());
            cli(data, context, List.of("company", "input-vat", "--account", proposed, "--commit"));
            cli(data, context, List.of("supplier", "create", "--file", supplier.toString()));
            String number = cli(data, context, List.of("supplier-invoice", "create", "--file", invoice.toString()))
                    .required("number").asText();
            var journal = new ArrayList<>(List.of("supplier-invoice", "journal", "--from", DATE.toString(),
                    "--to", DATE.toString()));
            assertFalse(cli(data, context, journal).required("committed").asBoolean());
            assertFalse(cli(data, context, List.of("supplier-invoice", "show", number)).required("entered").asBoolean());
            journal.add("--commit");
            var posted = cli(data, context, journal);
            var ledger = cli(data, context, List.of("voucher", "show", posted.required("voucherNumber").asText()));
            var vat = new ArrayList<Integer>();
            for (var row : ledger.required("rows")) {
                if (new BigDecimal(row.path("debit").asText("0")).compareTo(new BigDecimal("25.00")) == 0) {
                    vat.add(row.required("account").asInt());
                }
            }
            assertEquals(List.of(replacement), vat);
            assertTrue(cli(data, context, List.of("supplier-invoice", "show", number)).required("entered").asBoolean());
        }
    }

    @Test
    void productionCliRendersRevenueReportsUnderBothLegacyTraps(@TempDir Path temp) throws Exception {
        Path data = temp.resolve("normalized");
        extract(data);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(data);
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var serializationGuard = rejectDeserialization()) {
            for (String report : List.of("sale-values", "customer-revenue", "supplier-revenue",
                    "product-revenue", "sales-report")) {
                Path pdf = temp.resolve(report + ".pdf");
                var result = cli(data, List.of("--company-id", "40", "--year-id", "47"),
                        List.of(report, "--from", DATE.withDayOfMonth(1).toString(),
                                "--to", DATE.toString(), "--output", pdf.toString()));
                assertTrue(result.required("bytes").asLong() > 0, report);
                try (var document = org.apache.pdfbox.Loader.loadPDF(pdf.toFile())) {
                    assertTrue(document.getNumberOfPages() > 0, report);
                }
            }
        }
    }

    @Test
    void backsUpAndRestoresSeparateCopyThroughNormalizedWorkspace(@TempDir Path temp) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        Path source = temp.resolve("source");
        Path copy = temp.resolve("copy");
        Path archive = temp.resolve("backup.zip");
        Path historicalArchive = temp.resolve("historical.zip");
        Path refusedCopy = temp.resolve("historical-copy");
        String historicalFixture = "/compat/v1.0.1/backup-v1.0.1.zip";
        try (var input = getClass().getResourceAsStream(historicalFixture)) {
            assertNotNull(input, historicalFixture);
            Files.copy(input, historicalArchive);
        }
        byte[] originalHistoricalArchive = Files.readAllBytes(historicalArchive);
        extract(source);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(source);
        String url = "jdbc:hsqldb:file:" + source.resolve("db/JFSDB");
        var context = List.of("--company-id", "40", "--year-id", "47");
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var serializationGuard = rejectDeserialization()) {
            var before = reports(source, context);
            List<JsonNode> afterPosting;
            try (var host = new Host(source)) {
                var selected = host.select(40, 47);
                host.backupCommand("workspace-backup", archive, null, "done");
                byte[] originalArchive = Files.readAllBytes(archive);
                host.backupCommand("workspace-backup", archive, null, "failed");
                host.post();
                afterPosting = reports(source, context);
                assertNotEquals(before, afterPosting);
                host.backupCommand("workspace-restore-copy", archive, copy, "done");
                assertSame(selected, edt(() -> host.workspace.selection().orElseThrow()));
                host.backupCommand("workspace-restore-copy", archive, copy, "failed");
                String refusal = host.backupCommand("workspace-restore-copy", historicalArchive, refusedCopy,
                        "failed");
                assertTrue(refusal.contains("restore historical backups through migration"), refusal);
                assertFalse(Files.exists(refusedCopy));
                assertSame(selected, edt(() -> host.workspace.selection().orElseThrow()));
                assertArrayEquals(originalHistoricalArchive, Files.readAllBytes(historicalArchive));
                assertArrayEquals(originalArchive, Files.readAllBytes(archive));
                assertEquals(afterPosting, reports(source, context));
            } finally {
                shutdown(url);
            }
            try (var restored = new Host(copy)) {
                var selection = restored.select(40, 47);
                assertFalse(selection.reports().accountLedger(BANK, selection.year().from(),
                                selection.year().to()).report().rows().stream()
                        .anyMatch(row -> DESCRIPTION.equals(row.description())));
            }
            assertEquals(before, reports(copy, context));
            assertEquals(afterPosting, reports(source, context));
        }
    }

    @Test
    void explicitDesktopLauncherRefusesLegacyEngineWithoutTouchingCatalog(@TempDir Path data) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        extract(data);
        var properties = data.resolve("db/JFSDB.properties");
        var script = data.resolve("db/JFSDB.script");
        byte[] beforeProperties = Files.readAllBytes(properties);
        byte[] beforeScript = Files.readAllBytes(script);
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard()) {
            var frame = launch(data);
            var workspace = edt(() -> (NormalizedDocumentWorkspace) frame.getContentPane());
            try {
                await(() -> !workspace.isBusy() && ((JTextArea) find(workspace, "workspace-status"))
                        .getText().contains("HSQLDB 2.5"), "legacy catalog refusal");
                assertTrue(edt(() -> workspace.selection().isEmpty()));
                assertArrayEquals(beforeProperties, Files.readAllBytes(properties));
                assertArrayEquals(beforeScript, Files.readAllBytes(script));
                assertFalse(Files.exists(data.resolve("backups")));
            } finally {
                edt(() -> { workspace.close(); frame.dispose(); return null; });
            }
        }
    }

    @Test
    void explicitDesktopRefusesInterruptedActivationBeforeOpeningTheCatalog(@TempDir Path data) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        extract(data);
        new NormalizedMigrationService(Clock.systemUTC()).migrate(data);
        var staging = Files.createDirectory(data.resolve(".bokfri-normalized-staging-interrupted"));
        var script = data.resolve("db/JFSDB.script");
        byte[] before = Files.readAllBytes(script);
        try (var legacyGuard = new NormalizedApplicationOwnerTest.LegacyGuard(); var host = new Host(data)) {
            await(() -> !host.workspace.isBusy() && ((JTextArea) find(host.workspace, "workspace-status"))
                    .getText().contains("ACTIVE_DATABASE_WITH_LEFTOVERS"), "interrupted activation refusal");
            assertTrue(edt(() -> host.workspace.selection().isEmpty()));
            assertArrayEquals(before, Files.readAllBytes(script));
            assertTrue(Files.isDirectory(staging));
        }
    }

    private static JFrame launch(Path data) throws Exception {
        org.fribok.bookkeeping.Launcher.main(new String[] {"--normalized-desktop", data.toString()});
        // The launcher enqueues window creation before this EDT barrier.
        return edt(() -> java.util.Arrays.stream(JFrame.getFrames())
                .filter(JFrame.class::isInstance).map(JFrame.class::cast)
                .filter(f -> f.isShowing() && f.getContentPane() instanceof NormalizedDocumentWorkspace)
                .findFirst().orElseThrow());
    }

    private static final class Host implements AutoCloseable {
        private final NormalizedDocumentWorkspace workspace;
        private final JFrame frame;

        Host(Path data) throws Exception {
            frame = launch(data);
            workspace = edt(() -> (NormalizedDocumentWorkspace) frame.getContentPane());
        }

        NormalizedApplicationOwner.Selection select(int company, int year) throws Exception {
            await(() -> !workspace.isBusy() && combo("workspace-company").getItemCount() > 1, "company list");
            edt(() -> {
                choose(combo("workspace-company"), company);
                choose(combo("workspace-year"), year);
                button("workspace-apply").doClick();
                return null;
            });
            await(() -> !workspace.isBusy() && workspace.selection().isPresent(), "workspace selection");
            var selection = edt(() -> workspace.selection().orElseThrow());
            assertEquals(company, selection.company().id());
            assertEquals(year, selection.year().id());
            return selection;
        }

        String backupCommand(String action, Path archive, Path target, String outcome) throws Exception {
            edt(() -> {
                assertTrue(button(action).isEnabled(), action);
                SwingUtilities.invokeLater(() -> button(action).doClick());
                return null;
            });
            await(() -> backupDialog() != null, action);
            var dialog = edt(this::backupDialog);
            edt(() -> {
                ((JTextField) find(dialog, "backup-archive")).setText(archive.toString());
                if (target != null) ((JTextField) find(dialog, "backup-target")).setText(target.toString());
                ((JButton) find(dialog, "backup-confirm")).doClick();
                return null;
            });
            var status = edt(() -> (JTextArea) find(dialog, "backup-status"));
            String expected = SSBundle.getBundle().getString("normalized.backup." + outcome);
            try {
                await(() -> status.getText().startsWith(expected), action + " " + outcome);
                return edt(status::getText);
            } catch (AssertionError failure) {
                failure.addSuppressed(new AssertionError(edt(status::getText)));
                throw failure;
            } finally {
                edt(() -> { dialog.dispose(); return null; });
            }
        }

        private JDialog backupDialog() {
            for (var window : frame.getOwnedWindows()) {
                if (window instanceof JDialog dialog && dialog.isShowing()
                        && "normalized-backup-dialog".equals(dialog.getName())) return dialog;
            }
            return null;
        }

        void post() throws Exception {
            edt(() -> {
                var tabs = (JTabbedPane) find(workspace, "workspace-documents");
                tabs.setSelectedComponent(find(workspace, "workspace-manual-voucher"));
                assertTrue(button("voucher-create-load").isEnabled());
                button("voucher-create-load").doClick();
                return null;
            });
            await(() -> button("voucher-create-load").isEnabled()
                    && voucherStatus().equals(SSBundle.getBundle()
                            .getString("normalized.vouchercreate.dimensioninstructions")), "voucher catalogue");
            edt(() -> {
                ((JTextField) find(workspace, "voucher-create-date")).setText(DATE.toString());
                ((JTextField) find(workspace, "voucher-create-description")).setText(DESCRIPTION);
                var rows = (JTable) find(workspace, "voucher-create-rows");
                for (int row = 0; row < 2; row++) {
                    assertTrue(rows.editCellAt(row, 0));
                    choose((JComboBox<?>) rows.getEditorComponent(), row == 0 ? BANK : INCOME);
                    if (rows.isEditing()) assertTrue(rows.getCellEditor().stopCellEditing());
                }
                rows.setValueAt("125.50", 0, 1);
                rows.setValueAt("125.50", 1, 2);
                assertTrue(button("voucher-create-preview").isEnabled());
                button("voucher-create-preview").doClick();
                return null;
            });
            await(() -> button("voucher-create-post").isEnabled(), "voucher preview");
            edt(() -> { button("voucher-create-post").doClick(); return null; });
            await(() -> voucherStatus()
                    .startsWith(SSBundle.getBundle()
                            .getString("normalized.vouchercreate.posted") + " "), "voucher posted");
        }

        private String voucherStatus() {
            return ((JTextArea) find(workspace, "voucher-create-status")).getText();
        }

        private JComboBox<?> combo(String name) { return (JComboBox<?>) find(workspace, name); }
        private JButton button(String name) { return (JButton) find(workspace, name); }

        @Override public void close() throws Exception {
            edt(() -> { workspace.close(); frame.dispose(); return null; });
        }
    }

    private static void choose(JComboBox<?> choices, int id) {
        for (int i = 1; i < choices.getItemCount(); i++) {
            if (choices.getItemAt(i).toString().startsWith(id + " :")) {
                choices.setSelectedIndex(i);
                return;
            }
        }
        fail("Missing choice " + id + " in " + choices.getName());
    }

    private static Component find(Container parent, String name) {
        for (var child : parent.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) {
                var found = find(container, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void await(Callable<Boolean> condition, String action) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            if (edt(condition)) return;
            Thread.sleep(25);
        } while (System.nanoTime() < until);
        fail("Timeout: " + action);
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static JsonNode cli(Path data, List<String> context, List<String> command) throws Exception {
        var args = new ArrayList<>(List.of("--data-dir", data.toString(), "--format", "json"));
        args.addAll(context);
        args.addAll(command);
        var out = new StringWriter();
        var err = new StringWriter();
        assertEquals(0, BokfriCli.execute(args.toArray(String[]::new), new PrintWriter(out), new PrintWriter(err)),
                () -> command + "\n" + out + "\n" + err);
        return new ObjectMapper().readTree(out.toString());
    }

    private static List<JsonNode> reports(Path data, List<String> context) throws Exception {
        var results = new ArrayList<JsonNode>();
        for (var report : REPORTS) {
            // Storage directories differ; all accounting values and rows must match.
            var result = (com.fasterxml.jackson.databind.node.ObjectNode) cli(data, context, report);
            ((com.fasterxml.jackson.databind.node.ObjectNode) result.required("selection")).remove("dataDir");
            results.add(result);
        }
        return results;
    }

    private static void shutdown(String url) throws Exception {
        try (var db = DriverManager.getConnection(url, "sa", ""); var sql = db.createStatement()) {
            sql.execute("SHUTDOWN");
        }
    }

    private static void extract(Path data) throws Exception {
        Path destination = Files.createDirectories(data.resolve("db"));
        try (var input = NormalizedApplicationMigratedAccountingGuiTest.class.getResourceAsStream(FIXTURE)) {
            assertNotNull(input, FIXTURE);
            try (var zip = new ZipInputStream(input)) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (entry.isDirectory() || entry.getName().startsWith("META-INF/")) continue;
                    Path output = destination.resolve(entry.getName()).normalize();
                    assertEquals(destination, output.getParent());
                    Files.copy(zip, output);
                }
            }
        }
    }
}
