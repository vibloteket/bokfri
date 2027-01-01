package org.fribok.bookkeeping.application;

import org.fribok.bookkeeping.dataformat.*;
import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

@Tag("integration")
class NormalizedApplicationPaymentJournalGuiTest {
    private static final Clock CLOCK = Clock.systemUTC();
    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    @Test
    void postsBothDirectionsFromWorkspaceAndReopensExactControlAccountMovements(@TempDir Path temp)
            throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        String url = "jdbc:hsqldb:file:" + temp.resolve("payments") + ";shutdown=true";
        long[] invoiceIds = seed(url);
        var owner = new NormalizedApplicationOwner(() -> {
            assertFalse(SwingUtilities.isEventDispatchThread(), "JDBC on EDT");
            return DriverManager.getConnection(url + ";ifexists=true", "SA", "");
        }, CLOCK);
        var frame = edt(() -> {
            var value = new JFrame();
            value.add(new NormalizedDocumentWorkspace(value, owner));
            value.pack();
            value.setVisible(true);
            return value;
        });
        try {
            await(() -> combo(frame, "workspace-company").getItemCount() == 3);
            edt(() -> {
                combo(frame, "workspace-company").setSelectedIndex(1);
                combo(frame, "workspace-year").setSelectedIndex(1);
                button(frame, "workspace-apply").doClick();
                return null;
            });
            await(() -> find(frame, "workspace-payment-journals") != null
                    && field(frame, "from").isEnabled());
            for (int direction = 0; direction < 2; direction++) {
                int index = direction;
                edt(() -> {
                    var tabs = (JTabbedPane) find(frame, "workspace-documents");
                    tabs.setSelectedComponent(find(frame, "workspace-payment-journals"));
                    combo(frame, "payment-journal-direction").setSelectedIndex(index);
                    registration(frame, "invoice").setText(Long.toString(invoiceIds[index]));
                    registration(frame, "amount").setText("25,00");
                    registration(frame, "date").setText(DATE.toString());
                    registration(frame, "text").setText("Partial payment");
                    button(frame, "payment-registration-preview").doClick();
                    return null;
                });
                await(() -> button(frame, "payment-registration-save").isEnabled());
                assertThat(edt(() -> status(frame))).contains("71 / 11", "Remaining invoice balance 75");
                edt(() -> {
                    registration(frame, "text").setText("Confirmed partial payment");
                    assertFalse(button(frame, "payment-registration-save").isEnabled());
                    button(frame, "payment-registration-preview").doClick();
                    return null;
                });
                await(() -> button(frame, "payment-registration-save").isEnabled());
                edt(() -> { button(frame, "payment-registration-save").doClick(); return null; });
                await(() -> status(frame).equals("Registered payment 1"));
                edt(() -> {
                    field(frame, "from").setText(DATE.toString());
                    field(frame, "to").setText(DATE.toString());
                    button(frame, "payment-journal-preview").doClick();
                    return null;
                });
                await(() -> button(frame, "payment-journal-post").isEnabled());
                assertThat(edt(() -> status(frame))).contains("71 / 11", direction == 0 ? "1510" : "2440", "25,00");
                edt(() -> {
                    field(frame, "to").setText(DATE.plusDays(1).toString());
                    assertFalse(button(frame, "payment-journal-post").isEnabled());
                    button(frame, "payment-journal-preview").doClick();
                    return null;
                });
                await(() -> button(frame, "payment-journal-post").isEnabled());
                if (direction == 0) {
                    try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "");
                            var sql = db.createStatement()) {
                        sql.execute("ALTER TABLE voucher ADD CONSTRAINT TEST_GUI_LEDGER CHECK (number <> 1)");
                    }
                    edt(() -> { button(frame, "payment-journal-post").doClick(); return null; });
                    await(() -> status(frame).contains("TEST_GUI_LEDGER"));
                    assertFalse(edt(() -> button(frame, "payment-journal-post").isEnabled()));
                    try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "");
                            var sql = db.createStatement()) {
                        assertThat(new NormalizedInpaymentStore(db).getInpayments(71).getFirst().isEntered()).isFalse();
                        assertThat(new NormalizedRegisterStore(db).autoIncrementValue(71, "inpaymentjournal")).isZero();
                        sql.execute("ALTER TABLE voucher DROP CONSTRAINT TEST_GUI_LEDGER");
                    }
                    edt(() -> { button(frame, "payment-journal-preview").doClick(); return null; });
                    await(() -> button(frame, "payment-journal-post").isEnabled());
                }
                var refresh = button(frame, "voucher-register-refresh");
                var register = (JTable) find(frame, "voucher-register-list");
                edt(() -> { refresh.doClick(); return null; });
                await(() -> register.getRowCount() == index && refresh.isEnabled());
                edt(() -> { button(frame, "payment-journal-post").doClick(); return null; });
                await(() -> status(frame).equals("Posted voucher " + (index + 1)));
                assertThat(edt(register::getRowCount)).isZero();
                edt(() -> { refresh.doClick(); return null; });
                await(() -> register.getRowCount() == index + 1 && refresh.isEnabled());
            }
        } finally {
            edt(() -> {
                ((NormalizedDocumentWorkspace) frame.getContentPane().getComponent(0)).close();
                frame.dispose();
                return null;
            });
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "")) {
            var accounting = new NormalizedAccountingStore(db, CLOCK);
            for (var company : accounting.getCompanies()) {
                boolean selected = company.getId() == 71;
                accounting.setCurrentCompany(company);
                var vouchers = accounting.getVouchers(accounting.getYears().getFirst());
                var in = new NormalizedInpaymentStore(db).getInpayments(company.getId()).getFirst();
                var out = new NormalizedOutpaymentStore(db).getOutpayments(company.getId()).getFirst();
                assertThat(in.isEntered()).isEqualTo(selected);
                assertThat(out.isEntered()).isEqualTo(selected);
                assertThat(in.getRows().getFirst().getInvoiceNr()).isEqualTo(7);
                assertThat(out.getRows().getFirst().getInvoiceNr()).isEqualTo(8);
                var counters = new NormalizedRegisterStore(db);
                assertThat(counters.autoIncrementValue(company.getId(), "inpaymentjournal")).isEqualTo(selected ? 1 : 0);
                assertThat(counters.autoIncrementValue(company.getId(), "outpaymentjournal")).isEqualTo(selected ? 1 : 0);
                assertThat(vouchers).hasSize(selected ? 2 : 0);
                if (selected) {
                    verify(vouchers.stream().filter(v -> v.getNumber() == 1).findFirst().orElseThrow(), 1510, "-25", "25");
                    verify(vouchers.stream().filter(v -> v.getNumber() == 2).findFirst().orElseThrow(), 2440, "25", "-25");
                }
            }
        }
    }

    @Test
    void registersTwoCustomerAllocationsInOnePaymentAndReopensBalances(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("multi-payment") + ";shutdown=true";
        long[] ids = seed(url);
        long otherId;
        try (var db = DriverManager.getConnection(url, "SA", "")) {
            db.setAutoCommit(false);
            var store = new NormalizedInvoiceStore(db);
            var invoice = store.findInvoice(71, ids[0]).orElseThrow().document();
            invoice.setNumber(9);
            otherId = store.addInvoice(71, invoice);
            db.commit();
        }
        var direction = org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.IN;
        var registration = new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft(
                direction, DATE, "Multiple invoices", List.of(
                        new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Allocation(
                                ids[0], new BigDecimal("25"), null),
                        new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Allocation(
                                otherId, new BigDecimal("35"), null)));
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "SA", ""), CLOCK)) {
            var active = owner.select(71, 11);
            var preview = active.previewPayment(registration);
            assertThat(preview.payment().lines()).hasSize(2);
            active.registerPayment(preview);
            active.postPaymentJournal(active.previewPaymentJournal(
                    org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction.IN, DATE, DATE));
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "")) {
            var payment = new NormalizedInpaymentStore(db).getInpayments(71).getFirst();
            assertThat(payment.isEntered()).isTrue();
            assertThat(payment.getRows()).hasSize(2);
            var store = new NormalizedInvoiceStore(db);
            assertThat(store.inpaymentSum(71, 7)).isEqualByComparingTo("25");
            assertThat(store.inpaymentSum(71, 9)).isEqualByComparingTo("35");
        }
    }

    @Test
    void deletesOnlyReviewedUnpostedPaymentsAndKeepsTheirNumbers(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("delete-payment") + ";shutdown=true";
        long[] ids = seed(url);
        var direction = org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.IN;
        var draft = new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft(direction,
                DATE, "Payment", List.of(new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService
                        .Allocation(ids[0], new BigDecimal("25"), null)));
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "SA", ""), CLOCK)) {
            var active = owner.select(71, 11);
            active.registerPayment(active.previewPayment(draft));
            var review = active.unbookedPayments(direction);
            var first = review.payments().getFirst();
            active.deleteUnbookedPayment(review, first);
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> active.deleteUnbookedPayment(review, first));
            var fresh = active.previewPayment(draft);
            assertThat(fresh.payment().paymentNumber()).isEqualTo(2);
            assertThat(fresh.payment().lines().getFirst().invoice().outstanding()).isEqualByComparingTo("100");
            active.registerPayment(fresh);
            var stale = active.unbookedPayments(direction);
            active.postPaymentJournal(active.previewPaymentJournal(
                    org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction.IN, DATE, DATE));
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> active.deleteUnbookedPayment(stale, stale.payments().getFirst()));
            assertThat(active.unbookedPayments(direction).payments()).isEmpty();
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "")) {
            assertThat(new NormalizedInvoiceStore(db).inpaymentSum(71, 7)).isEqualByComparingTo("25");
        }
    }

    @Test
    void editsUnpostedPaymentsAtomicallyAndPreservesIdentityAcrossBothDirections(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("edit-payment") + ";shutdown=true";
        long[] invoiceIds = seed(url);
        var values = org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.values();
        try (var owner = new NormalizedApplicationOwner(() -> DriverManager.getConnection(url, "SA", ""), CLOCK)) {
            var active = owner.select(71, 11);
            for (int i = 0; i < values.length; i++) {
                var direction = values[i];
                var original = new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft(direction,
                        DATE, "Original", List.of(new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService
                                .Allocation(invoiceIds[i], new BigDecimal("25"), null)));
                active.registerPayment(active.previewPayment(original));
                var review = active.unbookedPayments(direction);
                var source = review.payments().getFirst();
                var input = active.unbookedPaymentInput(review, source);
                var replacement = new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Draft(direction,
                        DATE, "Edited", List.of(new org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService
                                .Allocation(input.allocations().getFirst().invoiceId(), new BigDecimal("35"), null)));
                var expected = active.previewUnbookedPaymentEdit(review, source, replacement);
                assertThat(expected.payment().paymentNumber()).isEqualTo(source.number());
                assertThat(expected.payment().lines().getFirst().invoice().outstanding()).isEqualByComparingTo("100");
                assertThat(active.unbookedPayments(direction).payments().getFirst()).isEqualTo(source);
                String table = direction == org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.IN
                        ? "inpayment_row" : "outpayment_row";
                try (var db = DriverManager.getConnection(url, "SA", ""); var sql = db.createStatement()) {
                    sql.execute("ALTER TABLE " + table + " ADD CONSTRAINT TEST_EDIT_VALUE CHECK(value < 30)");
                }
                org.junit.jupiter.api.Assertions.assertThrows(java.sql.SQLException.class,
                        () -> active.confirmUnbookedPaymentEdit(expected));
                assertThat(active.unbookedPayments(direction).payments().getFirst()).isEqualTo(source);
                try (var db = DriverManager.getConnection(url, "SA", ""); var sql = db.createStatement()) {
                    sql.execute("ALTER TABLE " + table + " DROP CONSTRAINT TEST_EDIT_VALUE");
                }
                var fresh = active.previewUnbookedPaymentEdit(review, source, replacement);
                active.confirmUnbookedPaymentEdit(fresh);
                org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                        () -> active.confirmUnbookedPaymentEdit(fresh));
                var changed = active.unbookedPayments(direction).payments().getFirst();
                assertThat(changed.id()).isEqualTo(source.id());
                assertThat(changed.number()).isEqualTo(source.number());
                assertThat(changed.accounts()).isEqualTo(source.accounts());
                assertThat(changed.rows().getFirst().amount()).isEqualByComparingTo("35");
                org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                        () -> active.previewUnbookedPaymentEdit(review, source, replacement));
                var journal = direction == org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.Direction.IN
                        ? org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction.IN
                        : org.fribok.bookkeeping.service.payment.NormalizedPaymentJournalService.Direction.OUT;
                active.postPaymentJournal(active.previewPaymentJournal(journal, DATE, DATE));
                assertThat(active.unbookedPayments(direction).payments()).isEmpty();
            }
        }
        try (var db = DriverManager.getConnection(url + ";ifexists=true", "SA", "")) {
            assertThat(new NormalizedInvoiceStore(db).inpaymentSum(71, 7)).isEqualByComparingTo("35");
            assertThat(new NormalizedOutpaymentStore(db).outpaymentSum(71, 8)).isEqualByComparingTo("35");
            var accounting = new NormalizedAccountingStore(db, CLOCK);
            var company = accounting.getCompanies().stream().filter(c -> c.getId() == 71).findFirst().orElseThrow();
            accounting.setCurrentCompany(company);
            var vouchers = accounting.getVouchers(accounting.getYears().getFirst());
            assertThat(vouchers).hasSize(2);
            verify(vouchers.stream().filter(v -> v.getNumber() == 1).findFirst().orElseThrow(), 1510, "-35", "35");
            verify(vouchers.stream().filter(v -> v.getNumber() == 2).findFirst().orElseThrow(), 2440, "35", "-35");
        }
    }

    private static void verify(SSVoucher voucher, int control, String movement, String cash) {
        assertThat(voucher.getRows()).hasSize(2).anySatisfy(row -> {
            assertThat(row.getAccountNr()).isEqualTo(control);
            assertThat(row.getValue()).isEqualByComparingTo(movement);
        }).anySatisfy(row -> {
            assertThat(row.getAccountNr()).isEqualTo(1930);
            assertThat(row.getValue()).isEqualByComparingTo(cash);
        });
    }

    private static long[] seed(String url) throws Exception {
        long[] invoices = new long[2];
        try (var db = DriverManager.getConnection(url, "SA", "")) {
            new SchemaMigrationRunner(CLOCK).migrate(db, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(db, 3);
            db.setAutoCommit(false);
            var writer = new NormalizedAccountingWriter(CLOCK);
            for (int id : List.of(71, 72)) {
                var company = new SSNewCompany();
                company.setId(id);
                company.setName("Company " + id);
                company.getDefaultAccounts().put(SSDefaultAccount.InPayment, 1930);
                company.getDefaultAccounts().put(SSDefaultAccount.OutPayment, 1930);
                company.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, 1510);
                company.getDefaultAccounts().put(SSDefaultAccount.SupplierDebt, 2440);
                writer.addCompany(db, company);
                var year = new SSNewAccountingYear();
                year.setId(id - 60);
                year.setLocalFrom(DATE.withDayOfYear(1));
                year.setLocalTo(LocalDate.of(2026, 12, 31));
                var accounts = new SSAccountPlan();
                accounts.setAccounts(new ArrayList<>(List.of(new SSAccount(1510), new SSAccount(1930), new SSAccount(2440))));
                year.setAccountPlan(accounts);
                writer.addAccountingYear(db, id, year);
                if (id == 71) {
                    var customer = SSInvoice.forPersistence();
                    customer.setNumber(7);
                    customer.setLocalDate(DATE.minusDays(1));
                    customer.setEntered(true);
                    customer.setTaxFree(true);
                    customer.setCurrencyRate(BigDecimal.ONE);
                    var line = new SSSaleRow();
                    line.setQuantity(BigDecimal.ONE);
                    line.setUnitprice(new BigDecimal("100"));
                    customer.getRows().add(line);
                    invoices[0] = new NormalizedInvoiceStore(db).addInvoice(id, customer);
                    var supplier = SSSupplierInvoice.forPersistence();
                    supplier.setNumber(8);
                    supplier.setLocalDate(DATE.minusDays(1));
                    supplier.setEntered(true);
                    supplier.setCurrencyRate(BigDecimal.ONE);
                    var cost = new SSSupplierInvoiceRow();
                    cost.setQuantity(1);
                    cost.setUnitprice(new BigDecimal("100"));
                    supplier.getRows().add(cost);
                    invoices[1] = new NormalizedSupplierInvoiceStore(db).addSupplierInvoice(id, supplier);
                    continue;
                }
                var in = SSInpayment.forPersistence();
                in.setNumber(1);
                in.setLocalDate(DATE);
                in.getDefaultAccounts().put(SSDefaultAccount.InPayment, 1930);
                in.getDefaultAccounts().put(SSDefaultAccount.CustomerClaim, 1510);
                var inRow = new SSInpaymentRow();
                inRow.setInvoiceNr(7);
                inRow.setValue(new BigDecimal("25.00"));
                in.setRows(List.of(inRow));
                new NormalizedInpaymentStore(db).addInpayment(id, in);
                var out = SSOutpayment.forPersistence();
                out.setNumber(1);
                out.setLocalDate(DATE);
                out.getDefaultAccounts().put(SSDefaultAccount.OutPayment, 1930);
                out.getDefaultAccounts().put(SSDefaultAccount.SupplierDebt, 2440);
                var outRow = new SSOutpaymentRow();
                outRow.setInvoiceNr(8);
                outRow.setValue(new BigDecimal("25.00"));
                out.setRows(List.of(outRow));
                new NormalizedOutpaymentStore(db).addOutpayment(id, out);
            }
            db.commit();
        }
        return invoices;
    }

    private static JButton button(Container root, String name) { return (JButton) find(root, name); }
    private static JComboBox<?> combo(Container root, String name) { return (JComboBox<?>) find(root, name); }
    private static JTextField field(Container root, String name) { return (JTextField) find(root, "payment-journal-" + name); }
    private static JTextField registration(Container root, String name) {
        return (JTextField) find(root, "payment-registration-" + name);
    }
    private static String status(Container root) { return ((JTextArea) find(root, "payment-journal-status")).getText(); }

    private static Component find(Component root, String name) {
        if (name.equals(root.getName())) return root;
        if (root instanceof Container container) {
            for (var child : container.getComponents()) {
                var found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void await(BooleanSupplier done) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (edt(done::getAsBoolean)) return;
            Thread.sleep(25);
        }
        assertThat(edt(done::getAsBoolean)).as("workspace condition").isTrue();
    }
}
