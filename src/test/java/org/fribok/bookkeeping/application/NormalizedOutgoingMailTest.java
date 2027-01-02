package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class NormalizedOutgoingMailTest {
    @Test
    void savesOnlyReviewedSettingsAndRejectsLateAuthentication() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var selection = owner.select(71, 11);
            var review = selection.outgoingMail();
            var next = new NormalizedApplicationOwner.Selection.OutgoingMail("smtp.example.test", 587, "STARTTLS", null);
            assertThrows(IllegalArgumentException.class, () -> selection.saveOutgoingMail(review,
                    new NormalizedApplicationOwner.Selection.OutgoingMail("smtp.example.test", 65536, "STARTTLS", null)));
            selection.saveOutgoingMail(review, next);
            assertEquals(next, selection.outgoingMail().settings());
            assertThrows(IllegalArgumentException.class, () -> selection.saveOutgoingMail(review, next));
            var current = selection.outgoingMail();
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET mail_auth=TRUE WHERE legacy_id=71");
                fixture.anchor.commit();
            }
            assertThrows(IllegalArgumentException.class, () -> selection.saveOutgoingMail(current, next));
            assertTrue(selection.outgoingMail().authenticated());
            assertEquals(next, selection.outgoingMail().settings());
            assertNull(owner.select(72, 12).outgoingMail().settings().host());
        }
    }
}
