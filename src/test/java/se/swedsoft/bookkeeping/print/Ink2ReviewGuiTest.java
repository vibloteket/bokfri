package se.swedsoft.bookkeeping.print;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.await;
import static se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport.click;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JMenuItem;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import net.sf.jasperreports.engine.JasperPrint;
import org.fribok.bookkeeping.service.sru.Ink2RuleCatalogue;
import org.fribok.bookkeeping.service.sru.NeRuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruReviewModel;
import org.fribok.bookkeeping.service.sru.SruRuleCatalogue;
import org.fribok.bookkeeping.service.sru.SruYearSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.print.dialog.SSSruReviewDialog;
import se.swedsoft.bookkeeping.print.view.SSJasperPreviewFrame;

@Tag("integration")
class Ink2ReviewGuiTest {
    @BeforeAll
    static void setup() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SSDBTestFixture.setupOnce();
        edt(() -> {
            float scale = Float.parseFloat(System.getProperty("bokfri.vatTest.fontScale", "1"));
            if (scale != 1) {
                for (Object key : List.copyOf(UIManager.getDefaults().keySet())) {
                    if (UIManager.get(key) instanceof FontUIResource font) {
                        UIManager.put(key, new FontUIResource(font.deriveFont(font.getSize2D() * scale)));
                    }
                }
            }
            return null;
        });
    }

    @AfterEach
    void cleanup() throws Exception {
        edt(() -> {
            for (Window window : Window.getWindows()) {
                window.dispose();
            }
            return null;
        });
        SSDBTestFixture.drainUncaughtExceptions();
    }

    @Test
    void nativePickerOpensOnClickAndF2AndCreateRequiresAResolvedReview() throws Exception {
        var opened = new AtomicReference<SSSruReviewDialog>();
        var result = new AtomicReference<Optional<SSSruReviewDialog.Accepted>>();
        var done = new AtomicBoolean();
        SwingUtilities.invokeLater(() -> {
            var dialog = new SSSruReviewDialog(null, Ink2RuleCatalogue.load(), snapshot(), Map.of());
            opened.set(dialog);
            try {
                result.set(dialog.review());
            } finally {
                done.set(true);
            }
        });
        await(() -> opened.get() != null && opened.get().isShowing(), "INK2 review opens");
        var dialog = opened.get();
        var model = edt(() -> (SruReviewModel) field(dialog, "model"));
        var create = edt(() -> (JButton) field(dialog, "create"));
        var table = edt(() -> (JTable) field(dialog, "table"));
        var reuse = edt(() -> (JCheckBox) field(dialog, "saveSuggestions"));
        assertFalse(edt(reuse::isSelected));
        assertFalse(edt(create::isEnabled));
        int row = edt(() -> java.util.stream.IntStream.range(0, model.getRowCount())
            .filter(index -> Integer.valueOf(4010).equals(model.getValueAt(index, 0))).findFirst().orElseThrow());
        int column = edt(() -> table.convertColumnIndexToView(SruReviewModel.CHOICE_COLUMN));
        assertEquals(2, column);
        var point = edt(() -> {
            var cell = table.getCellRect(row, column, true);
            assertTrue(table.getVisibleRect().contains(cell), "Choice is visible without horizontal scrolling");
            var picker = (JComboBox<?>) table.prepareRenderer(table.getCellRenderer(row, column), row, column);
            assertEquals("Välj koppling…", picker.getSelectedItem());
            var screen = table.getLocationOnScreen();
            screen.translate(cell.x + cell.width / 2, cell.y + cell.height / 2);
            return screen;
        });
        Robot robot = robot();
        robot.mouseMove(point.x, point.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        await(() -> pickerIsOpen(table), "A single native click opens the mapping list");
        robot.keyPress(KeyEvent.VK_ESCAPE);
        robot.keyRelease(KeyEvent.VK_ESCAPE);
        await(() -> !pickerIsOpen(table), "Escape closes the mapping list");
        edt(() -> {
            if (table.isEditing()) {
                table.getCellEditor().cancelCellEditing();
            }
            table.changeSelection(row, column, false, false);
            table.requestFocusInWindow();
            return null;
        });
        await(table::isFocusOwner, "Table has keyboard focus");
        robot.keyPress(KeyEvent.VK_F2);
        robot.keyRelease(KeyEvent.VK_F2);
        await(() -> pickerIsOpen(table), "F2 opens the selected mapping cell");
        edt(() -> {
            var picker = (JComboBox<?>) table.getEditorComponent();
            var choice = model.choices().stream().filter(option -> "7512".equals(option.id()))
                .findFirst().orElseThrow();
            picker.setSelectedItem(choice);
            return null;
        });
        await(create::isEnabled, "The current resolved review enables creation without a confirmation checkbox");
        assertBounded(dialog, create, edt(() -> (JButton) field(dialog, "cancel")));
        click(robot, create);
        await(done::get, "Native create closes the review");
        assertTrue(result.get().isPresent());
        assertEquals("7512",
            result.get()
                .orElseThrow()
                .result()
                .assignments()
                .stream()
                .filter(assignment -> assignment.account().number() == 4010)
                .findFirst()
                .orElseThrow()
                .fieldCode());
        assertFalse(result.get().orElseThrow().saveSuggestions());
    }

    @Test
    void actualFactoryCancelDoesNotPersistSuggestionsOrCreateAPreview() throws Exception {
        actualFactory(false, "ink2");
    }

    @Test
    void actualFactorySavePersistsSuggestionsButNotAccountCodesAndPrintsTheSelectedYear() throws Exception {
        actualFactory(true, "ink2");
    }

    @Test
    void actualFactoryReviewsAndPrintsInk3WithItsOwnFields() throws Exception {
        actualFactory(true, "ink3");
    }

    @Test
    void actualFactoryReviewsInk4PartnerLossAndPrintsItsOwnFields() throws Exception {
        actualFactory(true, "ink4");
    }

    @Test
    void actualFactoryReviewsAndPrintsBothNeVariants() throws Exception {
        actualFactory(true, "ne-k1");
        actualFactory(true, "ne-ordinary");
    }

    @Test
    void registerMenuSavesUnusedAccountBeforeClosingAndReportReusesIt() throws Exception {
        var db = SSDB.getInstance();
        var originalCompany = db.getCompany(db.getCurrentCompany()).orElseThrow();
        var originalYear = db.getCurrentYear();
        var company = db.getCompany(originalCompany).orElseThrow();
        company.setDeclarationType("ink2");
        String otherKey = "ink3/future/4010";
        company.setSruReportChoices(Map.of(otherKey, "future-choice"));
        var year = selectedYear("ink2");
        // Standalone editor must include a purchase account with no activity at all.
        year.setVouchers(null);
        var key = SruReviewModel.key(Ink2RuleCatalogue.load(), 4010);
        var bundle = SSBundle.getBundle();
        var owner = edt(SSMainFrame::getInstance);
        try {
            edt(() -> {
                db.updateCompany(company);
                db.addAccountingYear(year);
                db.setCurrentYear(year);
                return null;
            });
            var menu = edt(() -> {
                for (int i = 0; i < owner.getJMenuBar().getMenuCount(); i++) {
                    var group = owner.getJMenuBar().getMenu(i);
                    if (group == null) {
                        continue;
                    }
                    for (int j = 0; j < group.getItemCount(); j++) {
                        JMenuItem item = group.getItem(j);
                        if (item != null && "registermenu.sru_mapping".equals(item.getName())) {
                            assertEquals("Register", group.getName());
                            return item;
                        }
                    }
                }
                throw new AssertionError("Missing Register SRU mapping menu item");
            });
            assertTrue(edt(menu::isEnabled));
            var mappingTitle = String.format(bundle.getString("ink2review.mapping.title"), "INK2");
            for (boolean save : List.of(false, true)) {
                SwingUtilities.invokeLater(menu::doClick);
                var dialog = awaitReview(mappingTitle);
                var create = edt(() -> (JButton) field(dialog, "create"));
                assertFalse(edt(create::isEnabled));
                edt(() -> {
                    var model = (SruReviewModel) field(dialog, "model");
                    choose(model, save ? "7511" : "7512");
                    return null;
                });
                assertTrue(edt(create::isEnabled));
                click(robot(), save ? create : edt(() -> (JButton) field(dialog, "cancel")));
                await(() -> !dialog.isShowing(), "Mapping closes after an explicit action");
                var persisted = edt(() -> db.getCompany(company).orElseThrow().getSruReportChoices());
                assertEquals(save ? Map.of(key, "7511", otherKey, "future-choice")
                                  : Map.of(otherKey, "future-choice"), persisted);
            }
            assertEquals(null, db.getCurrentYear().getAccountPlan().getAccount(4010).getSRUCode());
            assertTrue(db.getVouchers(year).isEmpty());
            assertFalse(edt(() -> java.util.Arrays.stream(owner.getDesktopPane().getAllFrames())
                .anyMatch(frame -> frame instanceof SSJasperPreviewFrame && frame.isVisible())));

            var reportYear = selectedYear("ink2");
            SwingUtilities.invokeLater(() -> SSReportFactory.buildAccountDiagramReport(owner, bundle, reportYear));
            var report = awaitReview(String.format(bundle.getString("ink2review.title"), "INK2"));
            edt(() -> {
                var model = (SruReviewModel) field(report, "model");
                assertTrue(model.canAccept());
                var row = model.result().assignments().stream().filter(a -> a.account().number() == 4010)
                              .findFirst().orElseThrow();
                assertEquals("7511", row.fieldCode());
                assertTrue(((JButton) field(report, "create")).isEnabled());
                return null;
            });
            click(robot(), edt(() -> (JButton) field(report, "cancel")));
            await(() -> !report.isShowing(), "Report review cancels");
        } finally {
            edt(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof SSSruReviewDialog dialog) {
                        dialog.dispose();
                    }
                }
                db.setCurrentYear(originalYear);
                if (year.getId() != null) {
                    db.deleteAccountingYear(year);
                }
                db.updateCompany(originalCompany);
                return null;
            });
        }
    }

    private static SSSruReviewDialog awaitReview(String title) throws Exception {
        var opened = new AtomicReference<SSSruReviewDialog>();
        await(() -> {
            for (Window window : Window.getWindows()) {
                if (window instanceof SSSruReviewDialog dialog && dialog.isShowing() && title.equals(dialog.getTitle())) {
                    opened.set(dialog);
                    return true;
                }
            }
            return false;
        }, "Review opens: " + title);
        return opened.get();
    }

    private void actualFactory(boolean save, String declaration) throws Exception {
        boolean k1 = "ne-k1".equals(declaration);
        boolean ne = k1 || "ne-ordinary".equals(declaration);
        var catalogue = ne ? NeRuleCatalogue.load(k1) : SruRuleCatalogue.forDeclaration(declaration).orElseThrow();
        boolean ink3 = "ink3".equals(declaration);
        boolean ink4 = "ink4".equals(declaration);
        int reviewedAccount = ne ? 3900 : ink3 ? 3890 : 4010;
        String reviewedField = ne ? "7401" : ink3 ? "8652" : "7511";
        var db = SSDB.getInstance();
        var original = db.getCompany(db.getCurrentCompany()).orElseThrow();
        var baseline = db.getCompany(db.getCurrentCompany()).orElseThrow();
        baseline.setDeclarationType(catalogue.declaration());
        baseline.setSruReportChoices(Map.of("ink4/future/4010", "future-choice"));
        db.updateCompany(baseline);
        var year = selectedYear(declaration);
        int vouchers = db.getVouchers().size();
        int invoices = db.getInvoices().size();
        var opened = new AtomicReference<SSSruReviewDialog>();
        var done = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        try {
            SwingUtilities.invokeLater(() -> {
                try {
                    var owner = SSMainFrame.getInstance();
                    // The preceding factory cases can leave the singleton owner disposed.
                    // Map it before the native test opens its owned modal chooser.
                    owner.setVisible(true);
                    SSReportFactory.buildAccountDiagramReport(owner, SSBundle.getBundle(), year);
                } catch (Throwable problem) {
                    failure.set(problem);
                } finally {
                    done.set(true);
                }
            });
            if (ne) {
                var bundle = SSBundle.getBundle();
                var option = new AtomicReference<JButton>();
                await(() -> {
                    for (Window window : Window.getWindows()) {
                        if (window instanceof JDialog dialog && dialog.isShowing()
                            && bundle.getString("ink2review.ne.title").equals(dialog.getTitle())) {
                            var k1Button = findButton(dialog, bundle.getString("ink2review.ne.k1"));
                            var ordinaryButton = findButton(dialog, bundle.getString("ink2review.ne.ordinary"));
                            var cancel = findButton(dialog, bundle.getString("ink2review.cancel"));
                            if (k1Button == null || ordinaryButton == null || cancel == null
                                || !controlsFitOnScreen(dialog, k1Button, ordinaryButton, cancel)) {
                                return false;
                            }
                            option.set(k1 ? k1Button : ordinaryButton);
                        }
                    }
                    return option.get() != null;
                }, "The NE variant chooser and all choices fit on screen without test resizing");
                click(robot(), option.get());
            }
            await(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof SSSruReviewDialog dialog && dialog.isShowing()) {
                        opened.set(dialog);
                    }
                }
                return opened.get() != null || failure.get() != null;
            }, "Actual report factory opens " + catalogue.displayName() + " review");
            if (failure.get() != null) {
                throw new AssertionError(failure.get());
            }
            var dialog = opened.get();
            assertTrue(edt(dialog::getTitle).contains(catalogue.displayName()));
            edt(() -> {
                choose((SruReviewModel) field(dialog, "model"), reviewedAccount, reviewedField);
                return null;
            });
            Robot robot = robot();
            click(robot, edt(() -> (JCheckBox) field(dialog, "saveSuggestions")));
            click(robot, edt(() -> (JButton) field(dialog, save ? "create" : "cancel")));
            await(done::get, "Actual report factory returns after native action");
            if (failure.get() != null) {
                throw new AssertionError(failure.get());
            }
            var persisted = db.getCompany(original).orElseThrow();
            assertEquals("future-choice", persisted.getSruReportChoices().get("ink4/future/4010"));
            if (save) {
                assertEquals(
                    reviewedField, persisted.getSruReportChoices().get(SruReviewModel.key(catalogue, reviewedAccount)));
                var preview = new AtomicReference<JasperPrint>();
                await(() -> {
                    for (var frame : SSMainFrame.getInstance().getDesktopPane().getAllFrames()) {
                        if (frame instanceof SSJasperPreviewFrame && frame.isVisible()) {
                            try {
                                preview.set((JasperPrint) field(frame, "iPrinter"));
                            } catch (Exception problem) {
                                throw new AssertionError(problem);
                            }
                        }
                    }
                    return preview.get() != null;
                }, "Reviewed report actually renders into a Jasper preview");
                assertFalse(preview.get().getPages().isEmpty());
                byte[] pdf = net.sf.jasperreports.engine.JasperExportManager.exportReportToPdf(preview.get());
                try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
                    String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
                    for (String expected : List.of("2026-01-01", "2026-12-31", catalogue.displayName(), reviewedField,
                             ne ? "R11 / 7440" : ink3 ? "8665" : "7550", catalogue.publishedFor())) {
                        assertTrue(text.contains(expected), expected + " missing from actual factory preview");
                    }
                    if (ne) {
                        assertTrue(text.contains("B9 / 7280"));
                        assertEquals(!k1, text.contains("B11 / 7320"));
                        assertFalse(text.contains("3.27 / 7550"));
                    }
                    if (ink4) {
                        for (String expected : List.of("2.22 / 7313", "2.23 / 7314", "Summeras i blanketten",
                                 "3.19 / 7550", "2029")) {
                            assertTrue(text.contains(expected), expected + " missing from actual factory preview");
                        }
                        assertFalse(text.contains("3.27 / 7550"));
                    }
                    if (ink3) {
                        assertFalse(text.contains("3.27 / 7550"));
                        assertTrue(text.contains("5.11 / 8730"));
                    }
                }
                await(()
                          -> java.util.Arrays.stream(Window.getWindows())
                              .noneMatch(window
                                  -> window instanceof se.swedsoft.bookkeeping.gui.util.dialogs.SSProgressDialog
                                      && window.isShowing()),
                    "Preview worker finishes before cleanup");
            } else {
                assertEquals(baseline.getSruReportChoices(), persisted.getSruReportChoices());
                assertTrue(
                    edt(()
                            -> java.util.Arrays.stream(SSMainFrame.getInstance().getDesktopPane().getAllFrames())
                                .noneMatch(frame -> frame instanceof SSJasperPreviewFrame && frame.isVisible())));
            }
            assertEquals(original.isRoundingOff(), persisted.isRoundingOff());
            assertEquals(original.getVatPeriod(), persisted.getVatPeriod());
            assertEquals(original.getName(), persisted.getName());
            assertEquals(vouchers, db.getVouchers().size());
            assertEquals(invoices, db.getInvoices().size());
            assertEquals(null,
                year.getAccounts()
                    .stream()
                    .filter(account -> account.getNumber() == reviewedAccount)
                    .findFirst()
                    .orElseThrow()
                    .getSRUCode());
        } finally {
            if (opened.get() != null) {
                edt(() -> {
                    opened.get().dispose();
                    return null;
                });
            }
            edt(() -> {
                for (var frame : SSMainFrame.getInstance().getDesktopPane().getAllFrames()) {
                    frame.dispose();
                }
                return null;
            });
            db.updateCompany(original);
        }
    }

    private static boolean pickerIsOpen(JTable table) {
        return table.getEditorComponent() instanceof JComboBox<?> picker && picker.isPopupVisible();
    }

    private static void choose(SruReviewModel model, String code) {
        choose(model, 4010, code);
    }

    private static void choose(SruReviewModel model, int account, String code) {
        var choice = model.choices().stream().filter(value -> code.equals(value.id())).findFirst().orElseThrow();
        for (int row = 0; row < model.getRowCount(); row++) {
            if (Integer.valueOf(account).equals(model.getValueAt(row, 0))) {
                model.setValueAt(choice, row, SruReviewModel.CHOICE_COLUMN);
                return;
            }
        }
        throw new AssertionError("Missing account " + account);
    }

    private static SruYearSnapshot snapshot() {
        var year = selectedYear("ink2");
        return SruYearSnapshot.capture(year, year.getVouchers());
    }

    private static SSNewAccountingYear selectedYear(String declaration) {
        boolean ink3 = "ink3".equals(declaration);
        boolean ink4 = "ink4".equals(declaration);
        var year = new SSNewAccountingYear();
        year.setLocalFrom(LocalDate.of(2026, 1, 1));
        year.setLocalTo(LocalDate.of(2026, 12, 31));
        var plan = new SSAccountPlan();
        boolean ne = declaration.startsWith("ne-");
        int[] numbers = switch (declaration) {
            case "ink3" -> new int[] {1930, 2061, 2069, 3890, 8999};
            case "ink4" -> new int[] {1930, 2020, 2029, 4010, 8999};
            case "ne-k1" -> new int[] {1930, 2010, 3900, 8990};
            case "ne-ordinary" -> new int[] {1930, 2010, 3900, 8999};
            default -> new int[] {1930, 2081, 2099, 4010, 8999};
        };
        for (int number : numbers) {
            var account = new SSAccount(number);
            account.setDescription("Synthetic " + number);
            account.setSRUCode(switch (number) {
                case 1930 -> ne ? "7280" : ink3 ? "8730" : "7281";
                case 2081 -> "7301";
                case 2099 -> "7302";
                default -> null;
            });
            plan.getAccounts().add(account);
        }
        year.setAccountPlan(plan);
        year.setInBalance(Map.of(
            plan.getAccounts().get(0), new BigDecimal("200"), plan.getAccounts().get(1), new BigDecimal("-200")));
        var operation = ne ? voucher(1, 1930, 3900) : ink3 ? voucher(1, 1930, 3890) : voucher(1, 4010, 1930);
        var closing = ne ? voucher(2, numbers[3], 2010)
                         : ink3 ? voucher(2, 8999, 2069) : voucher(2, ink4 ? 2029 : 2099, 8999);
        year.setVouchers(List.of(operation, closing));
        return year;
    }

    private static SSVoucher voucher(int number, int debit, int credit) {
        var voucher = new SSVoucher();
        voucher.setNumber(number);
        voucher.setLocalDate(LocalDate.of(2026, 12, 31));
        var left = new SSVoucherRow();
        left.setAccountNr(debit);
        left.setDebet(new BigDecimal("100"));
        var right = new SSVoucherRow();
        right.setAccountNr(credit);
        right.setCredit(new BigDecimal("100"));
        voucher.addVoucherRow(left);
        voucher.addVoucherRow(right);
        return voucher;
    }

    private static void assertBounded(SSSruReviewDialog dialog, AbstractButton... buttons) throws Exception {
        var table = edt(() -> (javax.swing.JTable) field(dialog, "table"));
        await(() -> controlsFitOnScreen(dialog, buttons) && table.isShowing()
                && table.getVisibleRect().height >= table.getRowHeight() * 2,
            "Production review/actions and at least two ledger rows fit the screen without test resizing");
    }

    private static boolean controlsFitOnScreen(JDialog dialog, AbstractButton... buttons) {
        Rectangle screen = new Rectangle(dialog.getGraphicsConfiguration().getBounds());
        var insets = Toolkit.getDefaultToolkit().getScreenInsets(dialog.getGraphicsConfiguration());
        screen.x += insets.left;
        screen.y += insets.top;
        screen.width -= insets.left + insets.right;
        screen.height -= insets.top + insets.bottom;
        if (!screen.contains(dialog.getBounds())) {
            return false;
        }
        for (var button : buttons) {
            if (!button.isShowing() || button.getWidth() == 0 || button.getHeight() == 0
                || !dialog.getBounds().contains(new Rectangle(button.getLocationOnScreen(), button.getSize()))
                || !button.getVisibleRect().contains(0, 0, button.getWidth(), button.getHeight())) {
                return false;
            }
        }
        return true;
    }

    private static JButton findButton(Container container, String label) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton button && label.equals(button.getText())) {
                return button;
            }
            if (component instanceof Container child) {
                var button = findButton(child, label);
                if (button != null) {
                    return button;
                }
            }
        }
        return null;
    }

    private static Robot robot() throws Exception {
        var robot = new Robot();
        robot.setAutoDelay(50);
        return robot;
    }
    private static Object field(Object owner, String name) throws Exception {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<T>(action);
        SwingUtilities.invokeAndWait(task);
        try {
            return task.get();
        } catch (java.util.concurrent.ExecutionException failure) {
            if (failure.getCause() instanceof AssertionError assertion) {
                throw assertion;
            }
            throw failure;
        }
    }
}
