package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.gui.supplierinvoice.SupplierJournalAdapter;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierInvoiceCreation;
import se.swedsoft.bookkeeping.data.SSSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedInputVatDefaultTest {
    @Test
    void changesOnlyInputVatDefaultAndRejectsStaleAndForeignReviews() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "SELECT id,2640,'I',TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            }
            fixture.anchor.commit();
            var selection = owner.select(71, 11);
            var review = selection.inputVatDefault();
            assertEquals(2641, review.current());
            assertThrows(IllegalArgumentException.class, () -> selection.saveInputVatDefault(review, 1930));
            var before = fixture.snapshot();
            selection.saveInputVatDefault(review, 2640);
            assertEquals(2640, selection.inputVatDefault().current());
            assertThrows(IllegalArgumentException.class, () -> selection.saveInputVatDefault(review, 2640));
            var after = fixture.snapshot();
            after.put("COMPANY_DEFAULT_ACCOUNT", before.get("COMPANY_DEFAULT_ACCOUNT"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(2641, other.inputVatDefault().current());
            assertThrows(IllegalArgumentException.class, () -> other.saveInputVatDefault(review, 2640));
        }
    }
    @Test
    void changedDefaultAppliesToNewSupplierInvoicesAndTheirJournalAfterReopen(@TempDir Path temp) throws Exception {
        var url = "jdbc:hsqldb:file:" + temp.resolve("vat-default");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        var day = LocalDate.of(2026, 6, 3);
        var tax = new BigDecimal("25.00");
        var draft = new NormalizedSupplierInvoiceCreation.Draft("S1", day, day.plusDays(30), "Ref", tax,
                BigDecimal.ZERO, List.of(new NormalizedSupplierInvoiceCreation.Row("Service", 1, new BigDecimal("100"), 4010)));
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(fixture::open, clock)) {
            var supplier = SSSupplier.forPersistence();
            supplier.setNumber("S1");
            supplier.setName("Supplier");
            new NormalizedRegisterStore(fixture.anchor).addSupplier(71, supplier);
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "SELECT id,2640,'I',TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            }
            fixture.anchor.commit();
            var selection = owner.select(71, 11);
            selection.createSupplierInvoice(draft);
            selection.saveInputVatDefault(selection.inputVatDefault(), 2640);
            selection.createSupplierInvoice(draft);
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var selection = owner.select(71, 11);
            assertEquals(2640, selection.inputVatDefault().current());
            var journal = selection.suppliers().journal(SupplierJournalAdapter.Kind.INVOICE);
            var review = journal.preview(day, day);
            assertEquals(2, review.summary().documents().size());
            journal.post(review);
            for (int account : List.of(2641, 2640)) {
                var rows = selection.reports().accountLedger(account, day, day).report().rows();
                assertEquals(1, rows.size(), "VAT ledger rows for " + account);
                assertEquals(0, tax.compareTo(rows.getFirst().debit()));
            }
        }
    }
}
