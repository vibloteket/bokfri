package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedEmptyCompanyDeletionTest {
    private static void empty(NormalizedApplicationOwnerTest.Fixture f) throws Exception {
        try (var sql = f.anchor.createStatement()) {
            sql.executeUpdate("INSERT INTO company(legacy_id,name,corporate_id,vat_number) VALUES(73,'Empty company','ORG','VAT')");
        }
        f.anchor.commit();
    }
    private static NormalizedApplicationOwner.Company choice(NormalizedApplicationOwner owner, int id) throws Exception {
        return owner.companies().stream().filter(c -> c.id() == id).findFirst().orElseThrow();
    }
    @Test
    void actuallyCreatedEmptyCompanyCanBeReviewedAndDeletedWithoutChangingActiveLease() throws Exception {
        try (var f = new NormalizedApplicationYearCreationTest.Fixture(); var owner = f.owner()) {
            NormalizedApplicationCompanyCreationTest.currency(f);
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var created = owner.createCompany(owner.previewCompany(NormalizedApplicationCompanyCreationTest.draft("Temporary")));
            assertTrue(created.years().isEmpty());
            var review = owner.previewEmptyCompanyDeletion(created);
            owner.deleteEmptyCompany(review);
            assertEquals(before, f.snapshot());
            assertTrue(active.isActive());
        }
    }
    @Test
    void explicitEmptyCompanyDeletionPreservesActiveCompanyAndPersistsAfterRestart(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("company-deletion");
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var guard = new NormalizedApplicationOwnerTest.LegacyGuard();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            empty(f);
            var active = owner.select(71, 11);
            var before = f.snapshot();
            var review = owner.previewEmptyCompanyDeletion(choice(owner, 73));
            assertEquals(73, review.companyId());
            assertEquals("Empty company", review.name());
            assertEquals("ORG", review.corporateId());
            assertEquals("VAT", review.vatNumber());
            assertEquals(before, f.snapshot());
            owner.deleteEmptyCompany(review);
            assertThrows(IllegalArgumentException.class, () -> owner.deleteEmptyCompany(review));
            var after = f.snapshot();
            after.remove("COMPANY"); before.remove("COMPANY");
            assertEquals(before, after);
            assertEquals("0", f.value("SELECT COUNT(*) FROM company WHERE legacy_id=73"));
            assertTrue(active.isActive());
            assertFalse(active.customers().documents().invoices().isEmpty());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            assertTrue(owner.companies().stream().noneMatch(c -> c.id() == 73));
            assertEquals(71, owner.select(71, 11).company().id());
        }
    }
    @Test
    void childrenFutureTablesAndStaleOrForeignReviewsFailClosed() throws Exception {
        try (var f = new NormalizedApplicationOwnerTest.Fixture();
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK);
                var foreign = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            empty(f);
            assertThrows(IllegalArgumentException.class, () -> owner.previewEmptyCompanyDeletion(choice(owner, 71)));
            var review = owner.previewEmptyCompanyDeletion(choice(owner, 73));
            assertThrows(IllegalArgumentException.class, () -> foreign.deleteEmptyCompany(review));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET phone='changed' WHERE legacy_id=73");
            }
            f.anchor.commit();
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> owner.deleteEmptyCompany(review));
            assertEquals(before, f.snapshot());
            var noChildren = owner.previewEmptyCompanyDeletion(choice(owner, 73));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO company_standard_text(company_id,text_type,text_value) "
                        + "SELECT id,'INVOICE','Existing text' FROM company WHERE legacy_id=73");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> owner.deleteEmptyCompany(noChildren));
            assertEquals(before, f.snapshot());
            assertThrows(IllegalArgumentException.class, () -> owner.previewEmptyCompanyDeletion(choice(owner, 73)));
            assertEquals(before, f.snapshot());
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("DELETE FROM company_standard_text WHERE company_id=(SELECT id FROM company WHERE legacy_id=73)");
                sql.executeUpdate("CREATE TABLE future_company_scope(company_id BIGINT NOT NULL, payload INTEGER)");
                sql.executeUpdate("INSERT INTO future_company_scope SELECT id,1 FROM company WHERE legacy_id=73");
            }
            f.anchor.commit();
            before = f.snapshot();
            assertThrows(IllegalArgumentException.class, () -> owner.previewEmptyCompanyDeletion(choice(owner, 73)));
            assertEquals(before, f.snapshot());
        }
    }
    @Test
    void unknownForeignKeyFailureRollsBackAndUnknownCommitBlocksOwner() throws Exception {
        for (String mode : List.of("foreign-key", "before", "after")) {
            try (var f = new NormalizedApplicationOwnerTest.Fixture();
                    var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
                empty(f);
                if (mode.equals("foreign-key")) {
                    try (var sql = f.anchor.createStatement()) {
                        sql.executeUpdate("CREATE TABLE future_owner_ref(owner_id BIGINT REFERENCES company(id))");
                        sql.executeUpdate("INSERT INTO future_owner_ref SELECT id FROM company WHERE legacy_id=73");
                    }
                    f.anchor.commit();
                }
                var review = owner.previewEmptyCompanyDeletion(choice(owner, 73));
                var before = f.snapshot();
                if (!mode.equals("foreign-key")) f.failure.set(mode);
                assertThrows(SQLException.class, () -> owner.deleteEmptyCompany(review));
                if (mode.equals("foreign-key")) {
                    assertFalse(owner.isBlocked());
                    assertEquals(before, f.snapshot());
                } else {
                    assertTrue(owner.isBlocked());
                    assertThrows(SQLException.class, owner::companies);
                    assertEquals(mode.equals("after") ? "0" : "1",
                            f.value("SELECT COUNT(*) FROM company WHERE legacy_id=73"));
                }
            }
        }
    }
}
