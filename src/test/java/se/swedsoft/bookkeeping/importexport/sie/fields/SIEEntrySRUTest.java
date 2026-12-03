package se.swedsoft.bookkeeping.importexport.sie.fields;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.importexport.sie.util.SIEWriter;

class SIEEntrySRUTest {
    @Test
    void skipsMissingAndBlankCodesButPreservesKnownMappings() throws Exception {
        var year = year();
        year.getAccounts().add(account(4010, null));
        year.getAccounts().add(account(4531, ""));
        year.getAccounts().add(account(4535, " \t "));
        year.getAccounts().add(account(8310, "7410"));
        var writer = new SIEWriter();
        assertTrue(new SIEEntrySRU().exportEntry(null, writer, year));
        assertEquals(List.of("#SRU 8310 7410 "), writer.getLines());
        assertEquals("", year.getAccountPlan().getAccount(4531).getSRUCode());
    }

    @Test
    void noCodeMeansNoExportedEntry() throws Exception {
        var year = year();
        year.getAccounts().add(account(4535, ""));
        var writer = new SIEWriter();
        assertFalse(new SIEEntrySRU().exportEntry(null, writer, year));
        assertTrue(writer.getLines().isEmpty());
    }

    private SSNewAccountingYear year() {
        var year = new SSNewAccountingYear();
        year.getAccountPlan().setAccounts(new ArrayList<>());
        return year;
    }

    private SSAccount account(int number, String code) {
        var account = new SSAccount(number);
        account.setSRUCode(code);
        return account;
    }
}
