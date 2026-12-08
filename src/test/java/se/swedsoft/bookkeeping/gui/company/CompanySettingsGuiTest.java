package se.swedsoft.bookkeeping.gui.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.system.SSDBTestFixture;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.pages.CompanyIdentityChoices;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPage;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageGeneral;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageInvoicePayment;
import se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageTax;
import se.swedsoft.bookkeeping.gui.company.panel.SSCompanySettingsDialog;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;

@Tag("integration")
class CompanySettingsGuiTest {
    private static final String[] PRESERVED = {"Name", "Residence", "CorporateID", "VATNumber", "TaxRegistered",
            "Logotype", "ContactPerson", "Phone", "Phone2", "Telefax", "EMail", "Homepage", "Bank",
            "BankGiroNumber", "PlusGiroNumber", "IBAN", "BIC", "DelayInterest", "Reminderfee", "Currency",
            "PaymentTerm", "DeliveryTerm", "DeliveryWay", "EstimatedDelivery", "VolumeUnit", "WeightUnit",
            "StandardUnit", "MailServer", "VatPeriod", "TaxRate1", "TaxRate2", "TaxRate3"};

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
                if (window instanceof SSCompanySettingsDialog dialog && dialog.isShowing()) {
                    buttons(dialog).getCancelButton().doClick(); // failure cleanup only
                }
                window.dispose();
            }
            return null;
        });
        SSDBTestFixture.drainUncaughtExceptions();
    }

    @Test
    void movedFieldsRemainOnExactlyOneAppropriatePageAndRoundTripWithoutChanges() throws Exception {
        edt(() -> {
            var company = SSDB.getInstance().getCompany(SSDB.getInstance().getCurrentCompany()).orElseThrow();
            company.setPhone("0123");
            company.setPhone2("0456");
            company.setTelefax("0789");
            company.setContactPerson("Contact");
            company.setEMail("test@example.invalid");
            company.setHomepage("https://example.invalid");
            company.setBank("Bank");
            company.setBankGiroNumber("123-4");
            company.setPlusGiroNumber("567-8");
            company.setBIC("TESTSESS");
            company.setIBAN("SE1234");
            company.setDelayInterest(new BigDecimal("8.5"));
            company.setReminderfee(new BigDecimal("60"));
            company.setEstimatedDelivery("3 dagar");
            company.setVolumeUnit("m3");
            company.setWeightUnit("kg");
            company.setRoundingOff(true);
            Map<String, Object> before = snapshot(company);
            var general = new SSCompanyPageGeneral(null);
            var invoice = new SSCompanyPageInvoicePayment(null);
            general.setCompany(company);
            invoice.setCompany(company);
            assertNotNull(field(general, "iContactPerson"));
            assertNotNull(field(general, "iLegalForm"));
            assertNotNull(field(invoice, "iPaymentTerm"));
            assertNotNull(field(invoice, "iRoundingOff"));
            assertFalse(hasField(general, "iPaymentTerm"));
            assertFalse(hasField(invoice, "iPhone"));
            assertNull(company.getLegalForm());
            assertNull(company.getDeclarationType());
            general.getCompany();
            invoice.getCompany();
            assertEquals(before, snapshot(company));
            assertTrue(company.isRoundingOff());
            assertNull(company.getLegalForm());
            assertNull(company.getDeclarationType());
            assertTrue(labels(general.getPanel()).stream().filter(label -> label.getLabelFor() != null).count() >= 13);
            assertTrue(labels(invoice.getPanel()).stream().filter(label -> label.getLabelFor() != null).count() >= 16);
            return null;
        });
    }

    @Test
    void vatPeriodExplanationDescribesTheReportDateSuggestion() throws Exception {
        edt(() -> {
            var page = new SSCompanyPageTax(null);
            assertTrue(labels(page.getPanel()).stream().map(JLabel::getText)
                    .anyMatch("Styr datumförslaget i momsrapporten."::equals));
            return null;
        });
    }

    @Test
    void unknownChoicesStayVisibleAndSuggestionsDoNotOverwriteUntilAccepted() throws Exception {
        edt(() -> {
            var page = new SSCompanyPageGeneral(null);
            var company = new SSNewCompany();
            company.setLegalForm("future-form");
            company.setDeclarationType("future-return");
            page.setCompany(company);
            var form = choice(page, "iLegalForm");
            var declaration = choice(page, "iDeclarationType");
            assertTrue(form.getSelectedItem().toString().contains("future-form"));
            assertTrue(declaration.getSelectedItem().toString().contains("future-return"));
            selectId(form, "limited_company");
            assertEquals("future-return", CompanyIdentityChoices.selectedId(declaration));
            assertFalse(((JCheckBox) field(page, "iUseRecommendedDeclarationType")).isSelected());
            assertTrue(declaration.isEnabled());
            assertEquals("future-return", page.getCompany().getDeclarationType());
            assertEquals("limited_company", company.getLegalForm());
            for (String id : new String[]{null, "other", "future-form"}) {
                assertTrue(CompanyIdentityChoices.suggestedDeclaration(id).isEmpty());
            }
            assertEquals("ne", CompanyIdentityChoices.suggestedDeclaration("sole_trader").orElseThrow());
            assertEquals("ink2", CompanyIdentityChoices.suggestedDeclaration("economic_association").orElseThrow());
            assertEquals("ink3", CompanyIdentityChoices.suggestedDeclaration("foundation").orElseThrow());
            assertEquals("ink4", CompanyIdentityChoices.suggestedDeclaration("limited_partnership").orElseThrow());
            return null;
        });
    }

    @Test
    void productionLayoutFitsUsableScreenAndEveryNavigationLabelWithoutTestResizing() throws Exception {
        var dialog = edt(() -> {
            var opened = new SSCompanySettingsDialog(SSMainFrame.getInstance(), "Settings layout #279");
            opened.setCompany(SSDB.getInstance().getCurrentCompany());
            opened.setModal(false);
            opened.setVisible(true);
            return opened;
        });
        var pages = edt(() -> ((List<?>) field(dialog, "iPages")).stream().map(SSCompanyPage.class::cast).toList());
        assertEquals(7, pages.size());
        assertEquals("Fakturering och betalning", pages.get(2).getName());
        for (int index = 0; index < pages.size(); index++) {
            int selected = index;
            edt(() -> { ((JList<?>) field(dialog, "iNavigator")).setSelectedIndex(selected); return null; });
            awaitProductionLayout(dialog);
            edt(() -> {
                var navigator = (JList<?>) field(dialog, "iNavigator");
                var navigation = (JScrollPane) field(dialog, "iNavigationScroll");
                Rectangle screen = new Rectangle(dialog.getGraphicsConfiguration().getBounds());
                var insets = Toolkit.getDefaultToolkit().getScreenInsets(dialog.getGraphicsConfiguration());
                screen.x += insets.left;
                screen.y += insets.top;
                screen.width -= insets.left + insets.right;
                screen.height -= insets.top + insets.bottom;
                assertTrue(screen.contains(dialog.getBounds()), "Real dialog must fit usable screen: " + dialog.getBounds());
                assertEquals(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER, navigation.getHorizontalScrollBarPolicy());
                assertFalse(navigation.getHorizontalScrollBar().isVisible());
                assertTrue(navigation.getViewport().getWidth() >= navigator.getFontMetrics(navigator.getFont())
                        .stringWidth((selected + 1) + ". " + pages.get(selected).getName()) + 3);
                assertTrue(navigator.getFixedCellHeight() >= navigator.getFontMetrics(navigator.getFont()).getHeight());
                return null;
            });
        }
        edt(() -> {
            var navigator = (JList<?>) field(dialog, "iNavigator");
            var scroll = (JScrollPane) field(dialog, "iPageScroll");
            navigator.setSelectedIndex(2);
            assertEquals(scroll.getViewport().getView().getPreferredSize().height > scroll.getViewport().getHeight(),
                    scroll.getVerticalScrollBar().isVisible(), "Long pages must scroll when the screen cannot fit them");
            return null;
        });
    }

    private static void awaitProductionLayout(SSCompanySettingsDialog dialog) throws Exception {
        var previous = new AtomicReference<List<Rectangle>>();
        var stable = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
        await(() -> {
            try {
                var geometry = new ArrayList<Rectangle>();
                geometry.add(dialog.getBounds());
                boolean contained = true;
                for (JButton button : List.of(buttons(dialog).getOkButton(), buttons(dialog).getCancelButton())) {
                    var bounds = new Rectangle(button.getLocationOnScreen(), button.getSize());
                    geometry.add(bounds);
                    contained &= dialog.getBounds().contains(bounds)
                            && button.getVisibleRect().contains(0, 0, button.getWidth(), button.getHeight());
                }
                if (!geometry.equals(previous.getAndSet(geometry))) stable.set(System.nanoTime());
                return contained && System.nanoTime() - stable.get() >= 250_000_000L;
            } catch (Exception problem) { throw new AssertionError(problem); }
        }, "Production layout settles with fully visible Save and Cancel, without test resizing");
    }

    @Test
    void nativeEnterAndTabReachContactFieldsAndScrollFocusedEditorsIntoView() throws Exception {
        var original = SSDB.getInstance().getCompany(SSDB.getInstance().getCurrentCompany()).orElseThrow();
        var dialog = edt(() -> {
            var opened = new SSCompanySettingsDialog(SSMainFrame.getInstance(), "Keyboard #279");
            var company = new SSNewCompany();
            company.setLegalForm("limited_company");
            opened.setCompany(company);
            opened.setModal(false);
            opened.setVisible(true);
            return opened;
        });
        var general = edt(() -> ((List<?>) field(dialog, "iPages")).get(0));
        Robot robot = new Robot();
        robot.setAutoDelay(50);
        click(robot, edt(() -> (JCheckBox) field(general, "iUseRecommendedDeclarationType")));
        var phone = edt(() -> (JTextField) field(general, "iPhone"));
        var phone2 = edt(() -> (JTextField) field(general, "iPhone2"));
        var fax = edt(() -> (JTextField) field(general, "iTelefax"));
        edt(() -> { phone.requestFocusInWindow(); return null; });
        await(phone::isFocusOwner, "Keyboard contact field focus");
        robot.keyPress(java.awt.event.KeyEvent.VK_7);
        robot.keyRelease(java.awt.event.KeyEvent.VK_7);
        robot.keyPress(java.awt.event.KeyEvent.VK_ENTER);
        robot.keyRelease(java.awt.event.KeyEvent.VK_ENTER);
        await(phone2::isFocusOwner, "Enter moves to next contact field without saving");
        robot.keyPress(java.awt.event.KeyEvent.VK_TAB);
        robot.keyRelease(java.awt.event.KeyEvent.VK_TAB);
        await(fax::isFocusOwner, "Tab follows the new visual field ordering");
        await(() -> fax.getVisibleRect().contains(0, 0, fax.getWidth(), fax.getHeight()),
                "Focused editor is scrolled fully into view");
        assertEquals("7", edt(phone::getText));
        click(robot, edt(() -> buttons(dialog).getCancelButton()));
        assertEquals(original.getPhone(), SSDB.getInstance().getCompany(original).orElseThrow().getPhone());
    }

    @Test
    void nativeSaveAndCancelPersistOnlyExplicitlyAcceptedIdentityAndContactChanges() throws Exception {
        nativeEdit(true, true);
        nativeEdit(false, true);
    }

    @Test
    void nativeSavePreservesUnknownIdentityAndAllUneditedSettings() throws Exception {
        nativeEdit(true, false);
    }

    @Test
    void recommendedModeLocksFollowsAndUnlocksWithoutResettingSelection() throws Exception {
        edt(() -> {
            var company = new SSNewCompany();
            company.setLegalForm("limited_company");
            company.setDeclarationType("ink2");
            var page = new SSCompanyPageGeneral(null);
            page.setCompany(company);
            var form = choice(page, "iLegalForm");
            var declaration = choice(page, "iDeclarationType");
            var follow = (JCheckBox) field(page, "iUseRecommendedDeclarationType");
            assertFalse(follow.isSelected());
            assertTrue(declaration.isEnabled());
            follow.doClick();
            assertFalse(declaration.isEnabled());
            selectId(form, "other");
            assertNull(CompanyIdentityChoices.selectedId(declaration));
            assertFalse(declaration.isEnabled());
            selectId(form, "sole_trader");
            assertEquals("ne", CompanyIdentityChoices.selectedId(declaration));
            follow.doClick();
            assertTrue(declaration.isEnabled());
            assertEquals("ne", CompanyIdentityChoices.selectedId(declaration));
            selectId(declaration, "ink3");
            selectId(form, "limited_company");
            assertEquals("ink3", page.getCompany().getDeclarationType());
            assertFalse(company.isUsingRecommendedDeclarationType());
            company.setUseRecommendedDeclarationType(true);
            page.setCompany(company);
            assertTrue(follow.isSelected());
            assertFalse(declaration.isEnabled());
            assertEquals("ink2", CompanyIdentityChoices.selectedId(declaration));
            return null;
        });
    }

    private void nativeEdit(boolean save, boolean change) throws Exception {
        SSDB db = SSDB.getInstance();
        SSNewCompany original = db.getCompany(db.getCurrentCompany()).orElseThrow();
        var baseline = db.getCompany(db.getCurrentCompany()).orElseThrow();
        baseline.setLegalForm("future-form");
        baseline.setDeclarationType("future-return");
        baseline.setMailServer(new se.swedsoft.bookkeeping.data.util.SSMailServer("test",
                new java.net.URI("smtp://mail.example.invalid:587"), "audit@example.invalid", true,
                org.fribok.bookkeeping.data.util.ConnectionSecurity.STARTTLS, "test-user", "fake-password"));
        db.updateCompany(baseline);
        Map<String, Object> before = snapshot(baseline);
        int vouchers = db.getVouchers().size();
        int invoices = db.getInvoices().size();
        var done = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        var opened = new AtomicReference<SSCompanySettingsDialog>();
        try {
            SwingUtilities.invokeLater(() -> {
                try { SSCompanyDialog.editCurrentDialog(SSMainFrame.getInstance(), db.getCurrentCompany(), null); }
                catch (Throwable problem) { failure.set(problem); }
                finally { done.set(true); }
            });
            await(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof SSCompanySettingsDialog dialog && dialog.isShowing()) opened.set(dialog);
                }
                return opened.get() != null || failure.get() != null;
            }, "Actual company settings opens");
            if (failure.get() != null) throw new AssertionError(failure.get());
            var dialog = opened.get();
            Robot robot = new Robot();
            robot.setAutoDelay(50);
            if (change) {
                var general = edt(() -> ((List<?>) field(dialog, "iPages")).get(0));
                edt(() -> {
                    selectId(choice(general, "iLegalForm"), "limited_company");
                    assertEquals("future-return", CompanyIdentityChoices.selectedId(choice(general, "iDeclarationType")));
                    return null;
                });
                click(robot, edt(() -> (JCheckBox) field(general, "iUseRecommendedDeclarationType")));
                edt(() -> {
                    assertEquals("ink2", CompanyIdentityChoices.selectedId(choice(general, "iDeclarationType")));
                    selectId(choice(general, "iLegalForm"), "limited_partnership");
                    assertEquals("ink4", CompanyIdentityChoices.selectedId(choice(general, "iDeclarationType")));
                    assertFalse(choice(general, "iDeclarationType").isEnabled());
                    for (String name : List.of("ContactPerson", "Phone", "Phone2", "Telefax", "EMail", "WebAddress")) {
                        ((JTextField) field(general, "i" + name)).setText("changed-279");
                    }
                    var invoice = ((List<?>) field(dialog, "iPages")).get(2);
                    for (String name : List.of("Bank", "BankGiroNumber", "PlusGiroNumber", "SwiftCode", "IBAN",
                            "EstimatedDelivery", "VolumeUnit", "WeightUnit")) {
                        ((JTextField) field(invoice, "i" + name)).setText("changed-279");
                    }
                    return null;
                });
            }
            click(robot, edt(() -> save ? buttons(dialog).getOkButton() : buttons(dialog).getCancelButton()));
            await(done::get, "Actual settings handler completes after single native Save/Cancel");
            if (failure.get() != null) throw new AssertionError(failure.get());
            var read = db.getCompany(baseline).orElseThrow();
            assertEquals(save && change ? "limited_partnership" : "future-form", read.getLegalForm());
            assertEquals(save && change ? "ink4" : "future-return", read.getDeclarationType());
            assertEquals(save && change, read.isUsingRecommendedDeclarationType());
            var expected = new LinkedHashMap<>(before);
            if (save && change) {
                for (String name : List.of("ContactPerson", "Phone", "Phone2", "Telefax", "EMail", "Homepage",
                        "Bank", "BankGiroNumber", "PlusGiroNumber", "BIC", "IBAN", "EstimatedDelivery", "VolumeUnit", "WeightUnit")) {
                    expected.put(name, "changed-279");
                }
            }
            assertEquals(expected, snapshot(read));
            assertEquals(vouchers, db.getVouchers().size());
            assertEquals(invoices, db.getInvoices().size());
            edt(() -> { assertFalse(dialog.isVisible()); dialog.dispose(); return null; });
        } finally {
            edt(() -> {
                if (opened.get() != null && opened.get().isShowing()) buttons(opened.get()).getCancelButton().doClick();
                return null;
            });
            db.updateCompany(original);
        }
    }

    private static Map<String, Object> snapshot(SSNewCompany company) throws Exception {
        var result = new LinkedHashMap<String, Object>();
        for (String name : PRESERVED) {
            Object value = SSNewCompany.class.getMethod("get" + name).invoke(company);
            if (value instanceof BigDecimal decimal) value = decimal.stripTrailingZeros();
            if (value instanceof se.swedsoft.bookkeeping.data.util.SSMailServer server) {
                value = List.of(server.getName(), server.getURI(), server.getBccAddresses(), server.isAuth(),
                        server.getConnectionSecurity(), server.getUsername(), server.getPassword());
            }
            if (value != null && value.getClass().getPackageName().contains("data.common")) value = value.toString();
            result.put(name, value);
        }
        result.put("RoundingOff", company.isRoundingOff());
        return result;
    }

    private static List<JLabel> labels(Container parent) {
        var result = new ArrayList<JLabel>();
        for (Component component : parent.getComponents()) {
            if (component instanceof JLabel label) result.add(label);
            if (component instanceof Container child) result.addAll(labels(child));
        }
        return result;
    }

    private static boolean hasField(Object target, String name) {
        try { target.getClass().getDeclaredField(name); return true; }
        catch (NoSuchFieldException expected) { return false; }
    }

    private static void selectId(JComboBox<CompanyIdentityChoices.Choice> selector, String id) {
        for (int index = 0; index < selector.getItemCount(); index++) {
            if (id.equals(selector.getItemAt(index).id())) {
                selector.setSelectedIndex(index);
                return;
            }
        }
        throw new AssertionError("Missing choice " + id);
    }

    @SuppressWarnings("unchecked") // the corresponding bound form field has exactly this element type
    private static JComboBox<CompanyIdentityChoices.Choice> choice(Object target, String name) throws Exception {
        return (JComboBox<CompanyIdentityChoices.Choice>) field(target, name);
    }

    private static SSButtonPanel buttons(SSCompanySettingsDialog dialog) throws Exception {
        return (SSButtonPanel) field(dialog, "iButtonPanel");
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return action.call();
        var task = new FutureTask<T>(action);
        SwingUtilities.invokeAndWait(task);
        try { return task.get(); }
        catch (java.util.concurrent.ExecutionException problem) {
            if (problem.getCause() instanceof AssertionError assertion) throw assertion;
            if (problem.getCause() instanceof Exception exception) throw exception;
            throw problem;
        }
    }
}
