package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.junit.jupiter.api.Test;

class DocumentSequenceTest {
    @Test
    void raisesIndependentFloorsWithoutReusingNumbersOrChangingDocuments() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            var before = fixture.snapshot();
            for (var sequence : DocumentSequence.values()) {
                var review = selection.documentSequence(sequence);
                assertThrows(IllegalArgumentException.class, () -> selection.raiseDocumentSequence(review, review.floor()));
                selection.raiseDocumentSequence(review, 200);
                assertEquals(200, selection.documentSequence(sequence).floor());
                assertThrows(IllegalArgumentException.class, () -> selection.raiseDocumentSequence(review, 300));
            }
            var after = fixture.snapshot();
            after.put("COMPANY_AUTO_INCREMENT", before.get("COMPANY_AUTO_INCREMENT"));
            assertEquals(before, after);
            var invoices = new NormalizedInvoiceStore(fixture.anchor);
            assertEquals(201, invoices.nextInvoiceNumber(71));
            var other = owner.select(72, 12);
            assertEquals(0, other.documentSequence(DocumentSequence.INVOICE).floor());
        }
    }
}
