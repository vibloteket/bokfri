package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

class NormalizedDefaultAccountRolesTest {
    @Test
    void filtersByRoleAndOnlyChangesTheReviewedCompanyDefault() throws Exception {
        try (var fixture = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(fixture::open, NormalizedApplicationOwnerTest.CLOCK)) {
            try (var sql = fixture.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account(accounting_year_id,number,vat_code,active,project_required,result_unit_required) "
                        + "SELECT id,2612,'U1',TRUE,FALSE,FALSE FROM accounting_year WHERE legacy_id=11");
            }
            fixture.anchor.commit();
            var selected = owner.select(71, 11);
            var tax = selected.companyDefaultAccount(SSDefaultAccount.Tax1);
            assertEquals(2611, tax.current());
            assertThrows(IllegalArgumentException.class, () -> selected.saveReviewedDefaultAccount(tax, 3010));
            var before = fixture.snapshot();
            selected.saveReviewedDefaultAccount(tax, 2612);
            assertEquals(2612, selected.companyDefaultAccount(SSDefaultAccount.Tax1).current());
            assertThrows(IllegalArgumentException.class, () -> selected.saveReviewedDefaultAccount(tax, 2612));
            var after = fixture.snapshot();
            after.put("COMPANY_DEFAULT_ACCOUNT", before.get("COMPANY_DEFAULT_ACCOUNT"));
            assertEquals(before, after);
            var other = owner.select(72, 12);
            assertEquals(2611, other.companyDefaultAccount(SSDefaultAccount.Tax1).current());
            assertThrows(IllegalArgumentException.class, () -> other.saveReviewedDefaultAccount(tax, 2612));
        }
    }
}
