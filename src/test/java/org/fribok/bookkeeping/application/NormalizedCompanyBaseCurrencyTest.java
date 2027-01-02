package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NormalizedCompanyBaseCurrencyTest {
    @Test
    void changesOnlyCurrencyAndRejectsLateFinancialData() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO currency(code,exchange_rate) VALUES('XTS',1),('XUA',1),('NIL',NULL),('ZER',0)");
                fixture.anchor.commit();
            }
            var withHistory = owner.select(71, 11);
            assertFalse(withHistory.companyBaseCurrency().editable());
            assertThrows(IllegalArgumentException.class,
                    () -> withHistory.saveCompanyBaseCurrency(withHistory.companyBaseCurrency(), "XTS"));
            var empty = owner.select(72, 12);
            var initial = empty.companyBaseCurrency();
            assertTrue(initial.editable());
            assertFalse(initial.choices().contains("NIL"));
            assertFalse(initial.choices().contains("ZER"));
            assertThrows(IllegalArgumentException.class, () -> empty.saveCompanyBaseCurrency(initial, "missing"));
            var before = fixture.snapshot();
            empty.saveCompanyBaseCurrency(initial, "XTS");
            assertEquals("XTS", empty.companyBaseCurrency().current());
            var after = fixture.snapshot();
            after.put("COMPANY", before.get("COMPANY"));
            assertEquals(before, after);
            var review = empty.companyBaseCurrency();
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("""
                        INSERT INTO opening_balance(accounting_year_id,account_id,amount)
                        SELECT y.id,a.id,100 FROM accounting_year y JOIN account a ON a.accounting_year_id=y.id
                        WHERE y.legacy_id=12 AND a.number=1930
                        """);
                fixture.anchor.commit();
            }
            assertThrows(IllegalArgumentException.class, () -> empty.saveCompanyBaseCurrency(review, "XUA"));
            assertEquals("XTS", empty.companyBaseCurrency().current());
        }
    }
}
