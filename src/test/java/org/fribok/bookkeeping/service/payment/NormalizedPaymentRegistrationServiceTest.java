package org.fribok.bookkeeping.service.payment;

import org.fribok.bookkeeping.application.NormalizedApplicationOwner;
import org.fribok.bookkeeping.dataformat.*;
import org.fribok.bookkeeping.service.payment.NormalizedPaymentRegistrationService.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.*;

class NormalizedPaymentRegistrationServiceTest {
    private static final Clock CLOCK = Clock.systemUTC();
    private static final LocalDate DATE = LocalDate.of(2026, 6, 10);

    @Test
    void registersBothDirectionsAgainstScopedBookedInvoicesAndReopensReservations(@TempDir Path temp) throws Exception {
        for (var direction : Direction.values()) {
            String url = url(temp, direction);
            long own;
            try (var db = open(url)) {
                seed(db);
                own = invoice(db, direction, 71, 7, true);
                long foreign = invoice(db, direction, 72, 7, true);
                long unbooked = invoice(db, direction, 71, 8, false);
                db.commit();
                var service = new NormalizedPaymentRegistrationService(db, CLOCK);
                assertThatThrownBy(() -> service.plan(71, 12, draft(direction, own, "25"))).hasMessageContaining("belong");
                assertThatThrownBy(() -> service.plan(71, 11, draft(direction, foreign, "25"))).hasMessageContaining("not found");
                assertThatThrownBy(() -> service.plan(71, 11, draft(direction, unbooked, "25"))).hasMessageContaining("booked");
                var draft = draft(direction, own, "25.00");
                assertThatThrownBy(() -> service.plan(71, 11, new Draft(direction, DATE.minusYears(1),
                        draft.text(), draft.allocations()))).hasMessageContaining("selected accounting year");
                assertThatThrownBy(() -> service.plan(71, 11, draft(direction, own, "1E-31"))).hasMessageContaining("without loss");
                assertThatThrownBy(() -> service.plan(71, 11, new Draft(direction, DATE, draft.text(),
                        List.of(draft.allocations().getFirst(), draft.allocations().getFirst())))).hasMessageContaining("Duplicate");
                var plan = service.plan(71, 11, draft);
                assertThat(plan.preview().lines().getFirst().invoice().outstanding()).isEqualByComparingTo("100");
                assertThat(count(db, direction)).isZero();
                db.setAutoCommit(true);
                assertThatThrownBy(() -> service.register(plan)).isInstanceOf(SQLException.class).hasMessageContaining("caller-owned");
                db.setAutoCommit(false);
                assertThat(service.register(plan)).isEqualTo(plan.preview());
                db.commit();
                assertThatThrownBy(() -> service.register(plan)).hasMessageContaining("stale");
            }
            try (var db = open(url + ";ifexists=true")) {
                var service = new NormalizedPaymentRegistrationService(db, CLOCK);
                var reservation = service.plan(71, 11, draft(direction, own, "75")).preview();
                assertThat(reservation.paymentNumber()).isEqualTo(2);
                assertThat(reservation.lines().getFirst().invoice().outstanding()).isEqualByComparingTo("75");
                assertThatThrownBy(() -> service.plan(71, 11, draft(direction, own, "75.01"))).hasMessageContaining("exceeds");
                if (direction == Direction.IN) {
                    var store = new NormalizedInpaymentStore(db);
                    var payment = store.getInpayments(71).getFirst();
                    assertThat(store.getInpayments(72)).isEmpty();
                    assertThat(payment.isEntered()).isFalse();
                    assertThat(payment.getVoucher()).isNull();
                    assertThat(payment.getRows().getFirst().getInvoiceNr()).isEqualTo(7);
                    assertThat(payment.getRows().getFirst().getValue()).isEqualByComparingTo("25");
                    assertThat(payment.getDefaultAccounts()).containsEntry(SSDefaultAccount.InPayment, 1930);
                } else {
                    var store = new NormalizedOutpaymentStore(db);
                    var payment = store.getOutpayments(71).getFirst();
                    assertThat(store.getOutpayments(72)).isEmpty();
                    assertThat(payment.isEntered()).isFalse();
                    assertThat(payment.getVoucher()).isNull();
                    assertThat(payment.getRows().getFirst().getInvoiceNr()).isEqualTo(7);
                    assertThat(payment.getRows().getFirst().getValue()).isEqualByComparingTo("25");
                    assertThat(payment.getDefaultAccounts()).containsEntry(SSDefaultAccount.OutPayment, 1930);
                }
            }
        }
    }

    @Test
    void rejectsNewAmbiguityAndRollsBackHeaderWhenAllocationInsertFails(@TempDir Path temp) throws Exception {
        for (var direction : Direction.values()) {
            try (var db = open(url(temp, direction))) {
                seed(db);
                long own = invoice(db, direction, 71, 7, true);
                long other = invoice(db, direction, 71, 9, true);
                db.commit();
                var service = new NormalizedPaymentRegistrationService(db, CLOCK);
                var plan = service.plan(71, 11, draft(direction, own, "25"));
                String invoices = direction == Direction.IN ? "customer_invoice" : "supplier_invoice";
                execute(db, "UPDATE " + invoices + " SET number=7 WHERE id=" + other);
                assertThatThrownBy(() -> service.register(plan)).hasMessageContaining("ambiguous");
                db.rollback();
                reserveCredit(db, direction);
                assertThatThrownBy(() -> service.register(plan)).hasMessageContaining("stale");
                assertThat(service.plan(71, 11, draft(direction, own, "25")).preview().lines().getFirst()
                        .invoice().outstanding()).isEqualByComparingTo("90");
                db.rollback();
                execute(db, "ALTER TABLE " + table(direction) + "_row ADD CONSTRAINT TEST_ALLOCATION CHECK (value < 20)");
                assertThatThrownBy(() -> service.register(plan)).isInstanceOf(SQLException.class).hasMessageContaining("TEST_ALLOCATION");
                db.commit();
                assertThat(count(db, direction)).isZero();
                execute(db, "ALTER TABLE " + table(direction) + "_row DROP CONSTRAINT TEST_ALLOCATION");
                service.register(plan);
                db.commit();
                assertThat(count(db, direction)).isEqualTo(1);
            }
        }
    }

    @Test
    void ownerRejectsRetiredConfirmationAndBlocksAllWritesAfterUncertainCommit(@TempDir Path temp) throws Exception {
        for (var direction : Direction.values()) {
            String url = url(temp, direction);
            long own;
            try (var db = open(url)) {
                seed(db);
                DataFormatManager.recordVersion(db, 3);
                own = invoice(db, direction, 71, 7, true);
                db.commit();
            }
            var loseAcknowledgement = new AtomicBoolean();
            try (var owner = new NormalizedApplicationOwner(() -> {
                var connection = open(url + ";ifexists=true");
                return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                        new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                            try {
                                var result = method.invoke(connection, args);
                                if (method.getName().equals("commit") && loseAcknowledgement.getAndSet(false)) {
                                    throw new SQLException("Commit acknowledgement lost");
                                }
                                return result;
                            } catch (InvocationTargetException failure) {
                                throw failure.getCause();
                            }
                        });
            }, CLOCK)) {
                var first = owner.select(71, 11);
                var draft = draft(direction, own, "25");
                var retired = first.previewPayment(draft);
                var second = owner.select(72, 12);
                assertThatThrownBy(() -> first.registerPayment(retired)).hasMessageContaining("replaced");
                assertThatThrownBy(() -> second.registerPayment(retired)).hasMessageContaining("no longer valid");
                var selected = owner.select(71, 11);
                var successful = selected.previewPayment(draft);
                assertThat(selected.registerPayment(successful).paymentNumber()).isEqualTo(1);
                assertThatThrownBy(() -> selected.registerPayment(successful)).hasMessageContaining("no longer valid");
                var uncertain = selected.previewPayment(draft);
                loseAcknowledgement.set(true);
                assertThatThrownBy(() -> selected.registerPayment(uncertain)).hasMessageContaining("acknowledgement lost");
                assertThat(owner.isBlocked()).isTrue();
                assertThatThrownBy(() -> selected.registerPayment(uncertain)).hasMessageContaining("outcome is unknown");
                assertThatThrownBy(() -> owner.select(72, 12)).hasMessageContaining("outcome is unknown");
            }
            try (var db = open(url + ";ifexists=true")) {
                assertThat(count(db, direction)).isEqualTo(2);
                var service = new NormalizedPaymentRegistrationService(db, CLOCK);
                assertThat(service.plan(71, 11, draft(direction, own, "50")).preview().lines().getFirst()
                        .invoice().outstanding()).isEqualByComparingTo("50");
            }
        }
    }

    private static String url(Path temp, Direction direction) {
        return "jdbc:hsqldb:file:" + temp.resolve(direction.name()) + ";shutdown=true";
    }

    private static Connection open(String url) throws SQLException {
        return DriverManager.getConnection(url, "SA", "");
    }

    private static Draft draft(Direction direction, long id, String amount) {
        return new Draft(direction, DATE, "Partial payment", List.of(new Allocation(id, new BigDecimal(amount), null)));
    }

    private static void seed(Connection db) throws Exception {
        new SchemaMigrationRunner(CLOCK).migrate(db, NormalizedSchemaMigrations.load());
        db.setAutoCommit(false);
        var writer = new NormalizedAccountingWriter(CLOCK);
        for (int id : List.of(71, 72)) {
            var company = new SSNewCompany();
            company.setId(id);
            company.setName("Company " + id);
            company.getDefaultAccounts().put(SSDefaultAccount.InPayment, id == 71 ? 1930 : 1910);
            company.getDefaultAccounts().put(SSDefaultAccount.OutPayment, id == 71 ? 1930 : 1910);
            writer.addCompany(db, company);
            var year = new SSNewAccountingYear();
            year.setId(id - 60);
            year.setLocalFrom(DATE.withDayOfYear(1));
            year.setLocalTo(LocalDate.of(2026, 12, 31));
            var accounts = new SSAccountPlan();
            accounts.setAccounts(new ArrayList<>(List.of(new SSAccount(1930))));
            year.setAccountPlan(accounts);
            writer.addAccountingYear(db, id, year);
        }
        db.commit();
    }

    private static long invoice(Connection db, Direction direction, int company, int number, boolean booked) throws SQLException {
        if (direction == Direction.IN) {
            var invoice = SSInvoice.forPersistence();
            invoice.setNumber(number);
            invoice.setLocalDate(DATE.minusDays(1));
            invoice.setTaxFree(true);
            invoice.setEntered(booked);
            invoice.setCurrencyRate(BigDecimal.ONE);
            var row = new SSSaleRow();
            row.setQuantity(BigDecimal.ONE);
            row.setUnitprice(new BigDecimal("100"));
            invoice.getRows().add(row);
            return new NormalizedInvoiceStore(db).addInvoice(company, invoice);
        }
        var invoice = SSSupplierInvoice.forPersistence();
        invoice.setNumber(number);
        invoice.setLocalDate(DATE.minusDays(1));
        invoice.setEntered(booked);
        invoice.setCurrencyRate(BigDecimal.ONE);
        var row = new SSSupplierInvoiceRow();
        row.setQuantity(1);
        row.setUnitprice(new BigDecimal("100"));
        invoice.getRows().add(row);
        return new NormalizedSupplierInvoiceStore(db).addSupplierInvoice(company, invoice);
    }

    private static void reserveCredit(Connection db, Direction direction) throws SQLException {
        if (direction == Direction.IN) {
            var credit = SSCreditInvoice.forPersistence();
            credit.setNumber(20);
            credit.setCreditingNr(7);
            credit.setLocalDate(DATE);
            credit.setTaxFree(true);
            credit.setCurrencyRate(BigDecimal.ONE);
            var row = new SSSaleRow();
            row.setQuantity(BigDecimal.ONE);
            row.setUnitprice(BigDecimal.TEN);
            credit.getRows().add(row);
            new NormalizedInvoiceStore(db).addCreditInvoice(71, credit);
        } else {
            var credit = SSSupplierCreditInvoice.forPersistence();
            credit.setNumber(20);
            credit.setCreditingNr(7);
            credit.setLocalDate(DATE);
            credit.setCurrencyRate(BigDecimal.ONE);
            var row = new SSSupplierInvoiceRow();
            row.setQuantity(1);
            row.setUnitprice(BigDecimal.TEN);
            credit.getRows().add(row);
            new NormalizedSupplierInvoiceStore(db).addSupplierCreditInvoice(71, credit);
        }
    }

    private static String table(Direction direction) { return direction == Direction.IN ? "inpayment" : "outpayment"; }

    private static int count(Connection db, Direction direction) throws SQLException {
        try (var s = db.createStatement(); var rows = s.executeQuery("SELECT COUNT(*) FROM " + table(direction))) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static void execute(Connection db, String sql) throws SQLException {
        try (var s = db.createStatement()) { s.executeUpdate(sql); }
    }
}
