package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import se.swedsoft.bookkeeping.data.SSCreditInvoice;

class NormalizedCustomerDocumentPdfTest {
    @Test
    void exportsInvoicesAndCreditsWithoutChangingMetadataOrReplacingFiles(@TempDir Path temp) throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var store = new NormalizedInvoiceStore(f.anchor);
            var source = store.findInvoice(71, f.customer).orElseThrow().document();
            var incomplete = owner.select(71, 11).customers();
            var rejected = temp.resolve("missing-address.pdf");
            var error = assertThrows(SQLException.class, () -> incomplete.exportDocumentPdf(false, f.customer, rejected));
            assertTrue(error.getMessage().contains("adress"));
            assertFalse(Files.exists(rejected));
            source.setLocalDueDate(LocalDate.of(2026, 3, 5));
            var address = new se.swedsoft.bookkeeping.data.SSAddress();
            address.setName("Stored customer");
            address.setCity("Stockholm");
            source.setInvoiceAddress(address);
            source.setDeliveryAddress(address);
            store.updateInvoice(71, f.customer, source);
            var credit = SSCreditInvoice.forPersistence();
            credit.copyFrom(source);
            credit.setNumber(2);
            credit.setCreditingNr(source.getNumber());
            long creditId = store.addCreditInvoice(71, credit);
            f.anchor.commit();
            var snapshot = f.snapshot();
            var docs = owner.select(71, 11).customers();
            var invoicePdf = temp.resolve("invoice.pdf");
            var creditPdf = temp.resolve("credit.pdf");
            assertEquals(invoicePdf, docs.exportDocumentPdf(false, f.customer, invoicePdf));
            assertEquals(creditPdf, docs.exportDocumentPdf(true, creditId, creditPdf));
            assertTrue(Files.size(invoicePdf) > 1024);
            assertTrue(Files.size(creditPdf) > 1024);
            var original = Files.readAllBytes(invoicePdf);
            assertThrows(FileAlreadyExistsException.class, () -> docs.exportDocumentPdf(false, f.customer, invoicePdf));
            assertArrayEquals(original, Files.readAllBytes(invoicePdf));
            assertEquals(snapshot, f.snapshot());
            var other = owner.select(72, 12).customers();
            assertThrows(SQLException.class, () -> other.exportDocumentPdf(true, creditId, temp.resolve("foreign.pdf")));
            assertFalse(Files.exists(temp.resolve("foreign.pdf")));
        }
    }
}
