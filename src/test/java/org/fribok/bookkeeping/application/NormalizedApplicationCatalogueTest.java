package org.fribok.bookkeeping.application;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;

import org.fribok.bookkeeping.dataformat.NormalizedCatalogue.Entry;
import org.fribok.bookkeeping.dataformat.NormalizedCatalogue.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NormalizedApplicationCatalogueTest {
    @Test
    void scopesDimensionsAndProtectsReferencesWhileSharedValuesSurviveRestart(@TempDir Path temp) throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("catalogue");
        var date = LocalDate.of(2026, 6, 1);
        var project = new Entry("P1", "First", null, false, null);
        var closed = new Entry("P1", "First", null, true, date);
        var term = new Entry("45", null, "45 days", false, null);
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var first = owner.select(71, 11);
            first.saveCatalogue(first.catalogue(Kind.PROJECT), null, project);
            first.saveCatalogue(first.catalogue(Kind.PAYMENT_TERM), null, term);
            var old = first.catalogue(Kind.PROJECT);
            first.saveCatalogue(old, project, closed);
            assertThrows(IllegalArgumentException.class, () -> first.saveCatalogue(old, project, null));
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("UPDATE company SET payment_term_name='45' WHERE legacy_id=71");
                sql.executeUpdate("INSERT INTO own_report(legacy_id,company_id,name,project_number) "
                        + "SELECT 1,id,'Uses project','P1' FROM company WHERE legacy_id=71");
            }
            f.anchor.commit();
            assertThrows(IllegalArgumentException.class,
                    () -> first.saveCatalogue(first.catalogue(Kind.PROJECT), closed, null));
            assertThrows(IllegalArgumentException.class,
                    () -> first.saveCatalogue(first.catalogue(Kind.PAYMENT_TERM), term, null));
            var other = owner.select(72, 12);
            assertTrue(other.catalogue(Kind.PROJECT).entries().isEmpty());
            assertTrue(other.catalogue(Kind.PAYMENT_TERM).entries().contains(term));
            assertThrows(IllegalArgumentException.class, () -> other.saveCatalogue(old, project, closed));
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var first = owner.select(71, 11);
            assertTrue(first.catalogue(Kind.PROJECT).entries().contains(closed));
            assertTrue(first.catalogue(Kind.PAYMENT_TERM).entries().contains(term));
            var unit = new Entry("pcs", null, "Pieces", false, null);
            first.saveCatalogue(first.catalogue(Kind.UNIT), null, unit);
            first.saveCatalogue(first.catalogue(Kind.UNIT), unit, null);
            assertFalse(first.catalogue(Kind.UNIT).entries().contains(unit));
        }
    }
    @Test
    void unkeyedHistoricalVoucherReferencesBlockOnlyTheirOwnCompanyAfterRestart(@TempDir Path temp)
            throws Exception {
        String url = "jdbc:hsqldb:file:" + temp.resolve("historical-dimensions");
        var project = new Entry("P-HIST", "Historic project", null, false, null);
        var unit = new Entry("R-HIST", "Historic unit", null, false, null);
        try (var f = new NormalizedApplicationOwnerTest.Fixture(url);
                var owner = new NormalizedApplicationOwner(f::open, NormalizedApplicationOwnerTest.CLOCK)) {
            var first = owner.select(71, 11);
            first.saveCatalogue(first.catalogue(Kind.PROJECT), null, project);
            first.saveCatalogue(first.catalogue(Kind.RESULT_UNIT), null, unit);
            try (var sql = f.anchor.createStatement()) {
                sql.executeUpdate("INSERT INTO voucher(accounting_year_id,number,voucher_date) "
                        + "SELECT id,99,DATE '2026-03-01' FROM accounting_year WHERE legacy_id=11");
                sql.executeUpdate("INSERT INTO voucher_row(voucher_id,accounting_year_id,row_number,project_number,"
                        + "result_unit_number,debit,crossed,added) SELECT v.id,y.id,0,'P-HIST','R-HIST',1,FALSE,FALSE "
                        + "FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id "
                        + "WHERE y.legacy_id=11 AND v.number=99");
            }
            f.anchor.commit();
            var other = owner.select(72, 12);
            other.saveCatalogue(other.catalogue(Kind.PROJECT), null, project);
            other.saveCatalogue(other.catalogue(Kind.RESULT_UNIT), null, unit);
            other.saveCatalogue(other.catalogue(Kind.PROJECT), project, null);
            other.saveCatalogue(other.catalogue(Kind.RESULT_UNIT), unit, null);
            first = owner.select(71, 11);
            var active = first;
            var before = f.snapshot();
            assertThrows(IllegalArgumentException.class,
                    () -> active.saveCatalogue(active.catalogue(Kind.PROJECT), project, null));
            assertThrows(IllegalArgumentException.class,
                    () -> active.saveCatalogue(active.catalogue(Kind.RESULT_UNIT), unit, null));
            assertEquals(before, f.snapshot());
        }
        try (var owner = new NormalizedApplicationOwner(
                () -> DriverManager.getConnection(url + ";ifexists=true;shutdown=true", "SA", ""),
                NormalizedApplicationOwnerTest.CLOCK)) {
            var first = owner.select(71, 11);
            assertThrows(IllegalArgumentException.class,
                    () -> first.saveCatalogue(first.catalogue(Kind.PROJECT), project, null));
            assertThrows(IllegalArgumentException.class,
                    () -> first.saveCatalogue(first.catalogue(Kind.RESULT_UNIT), unit, null));
        }
    }

}
