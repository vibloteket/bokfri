package org.fribok.bookkeeping.application;

import org.fribok.bookkeeping.dataformat.*;
import org.fribok.bookkeeping.gui.application.NormalizedDocumentWorkspace;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.*;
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
        seed(url);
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
                    field(frame, "from").setText(DATE.toString());
                    field(frame, "to").setText(DATE.toString());
                    button(frame, "payment-journal-preview").doClick();
                    return null;
                });
                await(() -> button(frame, "payment-journal-post").isEnabled());
                assertThat(edt(() -> status(frame))).contains("71 / 11", direction == 0 ? "1510" : "2440", "25.00");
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
                edt(() -> { button(frame, "payment-journal-post").doClick(); return null; });
                await(() -> status(frame).equals("Posted voucher " + (index + 1)));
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

    private static void verify(SSVoucher voucher, int control, String movement, String cash) {
        assertThat(voucher.getRows()).hasSize(2).anySatisfy(row -> {
            assertThat(row.getAccountNr()).isEqualTo(control);
            assertThat(row.getValue()).isEqualByComparingTo(movement);
        }).anySatisfy(row -> {
            assertThat(row.getAccountNr()).isEqualTo(1930);
            assertThat(row.getValue()).isEqualByComparingTo(cash);
        });
    }

    private static void seed(String url) throws Exception {
        try (var db = DriverManager.getConnection(url, "SA", "")) {
            new SchemaMigrationRunner(CLOCK).migrate(db, NormalizedSchemaMigrations.load());
            DataFormatManager.recordVersion(db, 3);
            db.setAutoCommit(false);
            var writer = new NormalizedAccountingWriter(CLOCK);
            for (int id : List.of(71, 72)) {
                var company = new SSNewCompany();
                company.setId(id);
                company.setName("Company " + id);
                writer.addCompany(db, company);
                var year = new SSNewAccountingYear();
                year.setId(id - 60);
                year.setLocalFrom(DATE.withDayOfYear(1));
                year.setLocalTo(LocalDate.of(2026, 12, 31));
                var accounts = new SSAccountPlan();
                accounts.setAccounts(new ArrayList<>(List.of(new SSAccount(1510), new SSAccount(1930), new SSAccount(2440))));
                year.setAccountPlan(accounts);
                writer.addAccountingYear(db, id, year);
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
    }

    private static JButton button(Container root, String name) { return (JButton) find(root, name); }
    private static JComboBox<?> combo(Container root, String name) { return (JComboBox<?>) find(root, name); }
    private static JTextField field(Container root, String name) { return (JTextField) find(root, "payment-journal-" + name); }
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
