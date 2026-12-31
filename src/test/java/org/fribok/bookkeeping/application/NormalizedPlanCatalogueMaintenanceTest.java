package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedPlanCatalogueMaintenanceTest {
    @Test
    void copiesAndDeletesGlobalTemplatesWithoutTouchingYearOrLedger(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("plan-catalogue");
        var clock = NormalizedApplicationOwnerTest.CLOCK;
        int copyId;
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, clock)) {
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO account_plan_catalog(legacy_id,name,base_name,assessment_year) "
                        + "VALUES(100,'Original','BAS','2026')");
                sql.executeUpdate("INSERT INTO account_plan_catalog_account(plan_legacy_id,row_number,number,description,"
                        + "sru_code,vat_code,report_code,active,project_required,result_unit_required) VALUES "
                        + "(100,0,1930,'Bank','S1','V1','R1',TRUE,FALSE,TRUE),"
                        + "(100,1,3010,'Sales',NULL,NULL,NULL,FALSE,TRUE,FALSE)");
            }
            f.anchor.commit();
            var active = owner.select(71, 11);
            var baseline = f.snapshot();
            var review = active.planCatalogue();
            var original = review.plans().getFirst();
            assertEquals(2, original.accounts().size());
            assertThrows(IllegalArgumentException.class, () -> active.copyPlanTemplate(review, original, "Original"));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE account_plan_catalog_account ADD CONSTRAINT block_copy CHECK(plan_legacy_id <> 101)");
            }
            f.anchor.commit();
            var beforeFailure = f.snapshot();
            assertThrows(SQLException.class, () -> active.copyPlanTemplate(review, original, "Copy"));
            assertEquals(beforeFailure, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("ALTER TABLE account_plan_catalog_account DROP CONSTRAINT block_copy");
            }
            f.anchor.commit();
            copyId = active.copyPlanTemplate(review, original, "Copy");
            var afterCopy = active.planCatalogue();
            var copy = afterCopy.plans().stream().filter(p -> p.id() == copyId).findFirst().orElseThrow();
            assertEquals(original.accounts(), copy.accounts());
            assertEquals(original.baseName(), copy.baseName());
            assertEquals(original.assessmentYear(), copy.assessmentYear());
            active.changePlanTemplate(afterCopy, copy, "Renamed");
            assertThrows(IllegalArgumentException.class, () -> active.changePlanTemplate(afterCopy, copy, null));
            var updated = active.planCatalogue();
            var renamed = updated.plans().stream().filter(p -> p.id() == copyId).findFirst().orElseThrow();
            assertEquals("Renamed", renamed.name());
            active.changePlanTemplate(updated, original, null);
            var finalState = f.snapshot();
            finalState.put("ACCOUNT_PLAN_CATALOG", baseline.get("ACCOUNT_PLAN_CATALOG"));
            finalState.put("ACCOUNT_PLAN_CATALOG_ACCOUNT", baseline.get("ACCOUNT_PLAN_CATALOG_ACCOUNT"));
            assertEquals(baseline, finalState);
            var other = owner.select(72, 12);
            assertTrue(other.planCatalogue().plans().stream().anyMatch(p -> p.id() == copyId));
            assertThrows(IllegalArgumentException.class, () -> other.changePlanTemplate(updated, renamed, null));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""), clock)) {
            var active = owner.select(71, 11);
            var plan = active.planCatalogue().plans().getFirst();
            assertEquals(copyId, plan.id());
            assertEquals("Renamed", plan.name());
            assertEquals("V1", plan.accounts().getFirst().vat());
            assertTrue(active.accountDefinitions().accounts().stream().anyMatch(a -> a.number() == 3010));
        }
    }
}
