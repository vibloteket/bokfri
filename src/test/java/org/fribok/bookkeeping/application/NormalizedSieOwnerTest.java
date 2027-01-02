package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSVoucher;

class NormalizedSieOwnerTest {
    @Test
    void uncertainBatchCommitFencesSelectionOnBothSidesOfDurability() throws Exception {
        for (String failure : List.of("before", "after")) {
            try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                    var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                    var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
                var selected = owner.select(71, 11);
                var date = LocalDate.of(2026, 3, 5);
                var vouchers = List.of(new SSVoucher(1, date), new SSVoucher(2, date));
                fixture.failure.set(failure);
                assertThrows(SQLException.class, () -> selected.addSieVouchers(vouchers));
                assertTrue(owner.isBlocked());
                assertThrows(SQLException.class, () -> selected.addSieVouchers(vouchers));
                assertThrows(SQLException.class, () -> owner.select(72, 12));
                assertEquals(failure.equals("after") ? "2" : "0", fixture.value("SELECT COUNT(*) FROM voucher"));
                assertEquals("0", fixture.value("""
                        SELECT COUNT(*) FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id
                        WHERE y.legacy_id=12
                        """));
            }
        }
    }
}
