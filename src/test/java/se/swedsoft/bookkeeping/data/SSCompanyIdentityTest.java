package se.swedsoft.bookkeeping.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SSCompanyIdentityTest {
    @Test
    void existingSerializedCompanyHasUnspecifiedIdentityAndPreservesOldValues() throws Exception {
        try (var input = getClass().getResourceAsStream("/compat/company/before-279.ser")) {
            assertNotNull(input);
            var company = (SSNewCompany) new ObjectInputStream(input).readObject();
            assertNull(company.getLegalForm());
            assertNull(company.getDeclarationType());
            assertEquals("Legacy company before #279", company.getName());
            assertEquals("legacy-id", company.getCorporateID());
            assertEquals("0123", company.getPhone());
            assertEquals(3, company.getVatPeriod());
            assertTrue(company.isRoundingOff());
        }
    }

    @Test
    void knownUnknownAndUnspecifiedIdsRoundTripWithoutCoercion() throws Exception {
        for (String id : new String[]{null, "limited_company", "future-identifier", ""}) {
            var company = new SSNewCompany();
            company.setLegalForm(id);
            company.setDeclarationType(id);
            var bytes = new ByteArrayOutputStream();
            try (var output = new ObjectOutputStream(bytes)) { output.writeObject(company); }
            var read = (SSNewCompany) new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).readObject();
            assertEquals(id, read.getLegalForm());
            assertEquals(id, read.getDeclarationType());
        }
    }

    @Test
    void currentDatabaseObjectColumnPreservesBothIndependentIds() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:hsqldb:mem:identity_" + UUID.randomUUID(), "SA", "")) {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE tbl_company(id INTEGER PRIMARY KEY, company OTHER)");
            }
            var company = new SSNewCompany();
            company.setLegalForm("future-form");
            company.setDeclarationType("ink4");
            company.setVatPeriod(12);
            try (var statement = connection.prepareStatement("INSERT INTO tbl_company VALUES(1,?)")) {
                statement.setObject(1, company);
                statement.executeUpdate();
            }
            try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT company FROM tbl_company")) {
                assertTrue(rows.next());
                var read = (SSNewCompany) rows.getObject(1);
                assertEquals("future-form", read.getLegalForm());
                assertEquals("ink4", read.getDeclarationType());
                assertEquals(12, read.getVatPeriod());
            }
        }
    }
}
