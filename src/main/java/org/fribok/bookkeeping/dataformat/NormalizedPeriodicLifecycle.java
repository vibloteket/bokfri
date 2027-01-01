package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import se.swedsoft.bookkeeping.data.common.SSTaxCode;

/** Maintains manual periodic invoice templates, without rewriting issued installments. */
public final class NormalizedPeriodicLifecycle {
    public record Line(String text, BigDecimal quantity, BigDecimal price, int account, SSTaxCode vat) {}
    public record Draft(String description, String customer, LocalDate start, int count, int months, String invoiceText, List<Line> lines) {
        public Draft { lines = List.copyOf(lines); }

        /** Creates a draft with no invoice text. */
        public Draft(String description, String customer, LocalDate start, int count, int months, List<Line> lines) {
            this(description, customer, start, count, months, null, lines);
        }
    }
    public record Review(long id, Integer number, boolean managed, boolean closed, int issued,
            LocalDate lastIssuedSlot, int nextSlot, Draft draft, List<List<Object>> snapshot) {
        public Review { snapshot = List.copyOf(snapshot); }
    }

    private final Connection sql;
    private final int company;
    private final int year;

    public NormalizedPeriodicLifecycle(Connection sql, int company, int year) {
        this.sql = sql;
        this.company = company;
        this.year = year;
    }

    public List<Review> list() throws SQLException {
        PeriodicInvoiceSnapshots.requireCompleteSnapshots(sql);
        var result = new ArrayList<Review>();
        try (var query = sql.prepareStatement("""
                SELECT p.id,p.number,p.managed,p.closed,p.description,p.template_customer_number,p.start_date,
                       p.count,p.period_months,
                       (SELECT COUNT(*) FROM periodic_invoice_instance i WHERE i.periodic_invoice_id=p.id AND i.added),
                       (SELECT MAX(i.invoice_date) FROM periodic_invoice_instance i WHERE i.periodic_invoice_id=p.id AND i.added), p.template_invoice_text
                FROM periodic_invoice p JOIN company c ON c.id=p.company_id WHERE c.legacy_id=? ORDER BY p.id
                """)) {
            query.setInt(1, company);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    long id = rows.getLong(1);
                    boolean managed = rows.getBoolean(3);
                    var draft = new Draft(rows.getString(5), rows.getString(6), rows.getObject(7, LocalDate.class),
                            rows.getInt(8), rows.getInt(9), rows.getString(12), managed ? lines(id) : List.of());
                    result.add(new Review(id, rows.getObject(2, Integer.class), managed, rows.getBoolean(4),
                            rows.getInt(10), rows.getObject(11, LocalDate.class), nextSlot(id), draft, snapshot(id)));
                }
            }
        }
        return List.copyOf(result);
    }

    private List<Line> lines(long id) throws SQLException {
        var result = new ArrayList<Line>();
        try (var query = sql.prepareStatement("SELECT description,quantity,unit_price,account_number,tax_code "
                + "FROM periodic_invoice_template_row WHERE periodic_invoice_id=? ORDER BY row_number")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new Line(rows.getString(1), rows.getBigDecimal(2), rows.getBigDecimal(3),
                        rows.getInt(4), SSTaxCode.valueOf(rows.getString(5))));
            }
        }
        return result;
    }

    /** Stops future generation without removing any stored historical snapshot. */
    public void close(Review expected) throws SQLException {
        requireCurrent(expected);
        if (expected.closed()) throw invalid("Serien är redan avslutad.");
        execute("UPDATE periodic_invoice SET closed=TRUE WHERE id=?", expected.id());
    }

    /** Deletes only a native series that has never issued an invoice. */
    public void delete(Review expected) throws SQLException {
        requireCurrent(expected);
        if (!expected.managed() || expected.issued() != 0) throw invalid("Serien har historik och kan endast avslutas.");
        execute("DELETE FROM periodic_invoice_template_row WHERE periodic_invoice_id=?", expected.id());
        removePending(expected.id());
        execute("DELETE FROM periodic_invoice_address WHERE periodic_invoice_id=? AND invoice_index=-1", expected.id());
        execute("DELETE FROM periodic_invoice_default_account WHERE periodic_invoice_id=? AND invoice_index=-1", expected.id());
        execute("DELETE FROM periodic_invoice_snapshot WHERE periodic_invoice_id=? AND invoice_index=-1", expected.id());
        execute("DELETE FROM periodic_invoice WHERE id=?", expected.id());
    }

    /** Creates or reschedules future slots. The count is the number of future installments. */
    public long save(Review expected, Draft draft) throws SQLException {
        transaction();
        if (expected != null) {
            requireCurrent(expected);
            if (!expected.managed() || expected.closed()) throw invalid("Serien kan inte schemaläggas om här.");
        }
        var customer = validate(draft);
        var defaults = new NormalizedAccountingReader().companies(sql).stream()
                .filter(c -> c.getId() == company).findFirst().orElseThrow();
        var currency = customer.getStoredInvoiceCurrency() == null ? defaults.getCurrency()
                : customer.getStoredInvoiceCurrency();
        var rate = currency == null ? BigDecimal.ONE : storedCurrencyRate(currency.getName());
        if (rate == null || rate.signum() <= 0 || !exact(rate, 30)) {
            throw invalid("Valutakursen måste vara positiv och kunna sparas exakt.");
        }
        var payment = customer.getPaymentTerm() == null ? defaults.getPaymentTerm() : customer.getPaymentTerm();
        if (expected != null && expected.lastIssuedSlot() != null && !draft.start().isAfter(expected.lastIssuedSlot())) {
            throw invalid("Kvarvarande schema måste börja efter den senaste skapade delfakturans schemadatum.");
        }
        long id = expected == null ? insertHeader() : expected.id();
        int next = nextSlot(id);
        if (expected != null) {
            removePending(id);
            execute("DELETE FROM periodic_invoice_template_row WHERE periodic_invoice_id=?", id);
        }
        execute("""
                UPDATE periodic_invoice SET description=?,template_customer_number=?,template_customer_name=?,
                  start_date=?,count=?,period_months=?,template_date=?,template_tax_rate_1=?,template_tax_rate_2=?,
                  template_tax_rate_3=?,template_payment_term_name=?,template_currency_code=?,template_currency_rate=?,
                  template_tax_free=?,template_eu_sale_commodity=?,template_eu_sale_third_party_commodity=?,
                  template_our_contact_person=?,template_customer_contact_person=?,template_delay_interest=?,
                  template_delivery_term_name=?,template_delivery_way_name=?,template_invoice_text=? WHERE id=?
                """, draft.description(), draft.customer(), customer.getName(), draft.start(), draft.count(), draft.months(),
                draft.start(), defaults.getTaxRate1(), defaults.getTaxRate2(), defaults.getTaxRate3(),
                payment == null ? null : payment.getName(), currency == null ? null : currency.getName(), rate,
                customer.getTaxFree(), customer.getEuSaleCommodity(), customer.getEuSaleYhirdPartCommodity(),
                customer.getOurContactPerson() == null ? defaults.getContactPerson() : customer.getOurContactPerson(),
                customer.getYourContactPerson(), defaults.getDelayInterest(),
                customer.getDeliveryTerm() == null ? null : customer.getDeliveryTerm().getName(),
                customer.getDeliveryWay() == null ? null : customer.getDeliveryWay().getName(), draft.invoiceText(), id);
        execute("DELETE FROM periodic_invoice_address WHERE periodic_invoice_id=? AND invoice_index=-1", id);
        execute("DELETE FROM periodic_invoice_default_account WHERE periodic_invoice_id=? AND invoice_index=-1", id);
        writeAddress(id, -1, "invoice", customer.getInvoiceAddress());
        writeAddress(id, -1, "delivery", customer.getDeliveryAddress());
        for (var entry : defaults.getDefaultAccounts().entrySet()) {
            execute("INSERT INTO periodic_invoice_default_account VALUES(?,?,?,?)", id, -1, entry.getKey().name(), entry.getValue());
        }
        int row = 0;
        for (var line : draft.lines()) execute("""
                INSERT INTO periodic_invoice_template_row(periodic_invoice_id,row_number,description,unit_price,
                  quantity,tax_code,account_number) VALUES(?,?,?,?,?,?,?)
                """, id, row++, line.text(), line.price(), line.quantity(), line.vat().name(), line.account());
        for (int i = 0; i < draft.count(); i++) {
            int ordinal = Math.addExact(next, i);
            var date = draft.start().plusMonths((long) i * draft.months());
            execute("""
                    INSERT INTO periodic_invoice_instance(periodic_invoice_id,row_number,invoice_number,invoice_date,
                      customer_number,customer_name,our_contact_person,customer_contact_person,invoice_text,delay_interest,currency_code,
                      currency_rate,payment_term_name,delivery_term_name,delivery_way_name,tax_free,tax_rate_1,tax_rate_2,
                      tax_rate_3,eu_sale_commodity,eu_sale_third_party_commodity,printed,invoice_type,entered,reminder_count,
                      interest_invoiced,stock_influencing,added)
                    SELECT id,?,?,?,template_customer_number,template_customer_name,template_our_contact_person,
                      template_customer_contact_person,template_invoice_text,template_delay_interest,template_currency_code,template_currency_rate,
                      template_payment_term_name,template_delivery_term_name,template_delivery_way_name,template_tax_free,
                      template_tax_rate_1,template_tax_rate_2,template_tax_rate_3,template_eu_sale_commodity,
                      template_eu_sale_third_party_commodity,FALSE,'NORMAL',FALSE,0,FALSE,FALSE,FALSE
                      FROM periodic_invoice WHERE id=?
                    """, ordinal, Math.addExact(ordinal, 1), date, id);
            execute("INSERT INTO periodic_invoice_snapshot VALUES(?,?,TRUE)", id, ordinal);
            execute("""
                    INSERT INTO periodic_invoice_address SELECT periodic_invoice_id,?,address_type,name,address_line_1,
                      address_line_2,postal_code,city,country FROM periodic_invoice_address
                      WHERE periodic_invoice_id=? AND invoice_index=-1
                    """, ordinal, id);
            execute("""
                    INSERT INTO periodic_invoice_default_account SELECT periodic_invoice_id,?,account_type,account_number
                      FROM periodic_invoice_default_account WHERE periodic_invoice_id=? AND invoice_index=-1
                    """, ordinal, id);
            execute("INSERT INTO periodic_invoice_added_state VALUES(?,?,?,FALSE)", id, ordinal, ordinal + 1);
            execute("""
                    INSERT INTO periodic_invoice_instance_row(periodic_invoice_id,instance_row_number,row_number,
                      description,unit_price,quantity,tax_code,account_number)
                    SELECT periodic_invoice_id,?,row_number,description,unit_price,quantity,tax_code,account_number
                      FROM periodic_invoice_template_row WHERE periodic_invoice_id=?
                    """, ordinal, id);
        }
        return id;
    }

    private BigDecimal storedCurrencyRate(String code) throws SQLException {
        try (var query = sql.prepareStatement("SELECT exchange_rate FROM currency WHERE code=?")) {
            query.setString(1, code);
            try (var rows = query.executeQuery()) {
                return rows.next() ? rows.getBigDecimal(1) : null;
            }
        }
    }

    private void writeAddress(long id, int index, String type, se.swedsoft.bookkeeping.data.SSAddress address)
            throws SQLException {
        if (address != null) execute("INSERT INTO periodic_invoice_address VALUES(?,?,?,?,?,?,?,?,?)", id, index, type,
                address.getName(), address.getAddress1(), address.getAddress2(), address.getZipCode(),
                address.getCity(), address.getCountry());
    }

    /** Exact persisted graph, including pending and issued snapshots, for compare-and-save. */
    private List<List<Object>> snapshot(long id) throws SQLException {
        var all = new ArrayList<List<Object>>();
        String[] queries = {
            "SELECT * FROM periodic_invoice WHERE id=?",
            "SELECT * FROM periodic_invoice_template_row WHERE periodic_invoice_id=? ORDER BY row_number",
            "SELECT * FROM periodic_invoice_instance WHERE periodic_invoice_id=? ORDER BY row_number",
            "SELECT * FROM periodic_invoice_instance_row WHERE periodic_invoice_id=? ORDER BY instance_row_number,row_number",
            "SELECT * FROM periodic_invoice_snapshot WHERE periodic_invoice_id=? ORDER BY invoice_index",
            "SELECT * FROM periodic_invoice_address WHERE periodic_invoice_id=? ORDER BY invoice_index,address_type",
            "SELECT * FROM periodic_invoice_default_account WHERE periodic_invoice_id=? ORDER BY invoice_index,account_type",
            "SELECT * FROM periodic_invoice_voucher WHERE periodic_invoice_id=? ORDER BY invoice_index",
            "SELECT * FROM periodic_invoice_voucher_row WHERE periodic_invoice_id=? ORDER BY invoice_index,row_number",
            "SELECT * FROM periodic_invoice_added_state WHERE periodic_invoice_id=? ORDER BY row_number"
        };
        for (String statement : queries) {
            try (var query = sql.prepareStatement(statement)) {
                query.setLong(1, id);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        var values = new ArrayList<Object>();
                        values.add(statement);
                        for (int i = 1; i <= rows.getMetaData().getColumnCount(); i++) values.add(rows.getObject(i));
                        all.add(java.util.Collections.unmodifiableList(values));
                    }
                }
            }
        }
        return List.copyOf(all);
    }

    private se.swedsoft.bookkeeping.data.SSCustomer validate(Draft draft) throws SQLException {
        if (draft.description() == null || draft.description().isBlank() || draft.description().length() > 4096
                || draft.start() == null || draft.start().getYear() < 1 || draft.start().getYear() > 9999
                || draft.count() < 1 || draft.count() > 120 || draft.months() < 1 || draft.months() > 120
                || draft.start().plusMonths((long) (draft.count() - 1) * draft.months()).getYear() > 9999
                || draft.lines().isEmpty()) throw invalid("Ange seriebeskrivning, datum, 1–120 delar, intervall och fakturarader.");
        if (draft.invoiceText() != null && draft.invoiceText().length() > 16384) {
            throw invalid("Fakturatexten är för lång.");
        }
        var customers = new NormalizedRegisterStore(sql).getCustomers(company).stream()
                .filter(c -> Objects.equals(c.getNumber(), draft.customer())).toList();
        if (draft.customer() == null || draft.customer().isBlank() || customers.size() != 1
                || customers.getFirst().getName() == null || customers.getFirst().getName().isBlank()) {
            throw invalid("Välj ett entydigt kundnummer med kundnamn.");
        }
        var accounts = new NormalizedAccountingReader().accounts(sql, year);
        for (var line : draft.lines()) {
            if (line.text() == null || line.text().isBlank() || line.text().length() > 4096 || line.vat() == null
                    || line.quantity() == null || line.quantity().signum() <= 0 || !exact(line.quantity(), 6)
                    || line.price() == null || line.price().signum() < 0 || !exact(line.price(), 30)
                    || accounts.stream().noneMatch(a -> a.getNumber() == line.account())) {
                throw invalid("Kontrollera beskrivning, konto, momskod, antal och pris på samtliga fakturarader.");
            }
        }
        return customers.getFirst();
    }

    private static boolean exact(BigDecimal amount, int scale) {
        var value = amount.stripTrailingZeros();
        return value.scale() <= scale && (long) value.precision() - value.scale() <= 70;
    }

    private long insertHeader() throws SQLException {
        int legacy;
        try (var query = sql.createStatement(); var rows = query.executeQuery(
                "SELECT COALESCE(MAX(legacy_id),-1) FROM periodic_invoice")) {
            rows.next();
            legacy = Math.addExact(rows.getInt(1), 1);
        }
        try (var insert = sql.prepareStatement("""
                INSERT INTO periodic_invoice(legacy_id,company_id,number,append_period,append_information,
                  template_tax_free,template_eu_sale_commodity,template_eu_sale_third_party_commodity,template_printed,
                  template_invoice_type,template_entered,template_reminder_count,template_interest_invoiced,
                  template_stock_influencing,managed)
                SELECT ?,id,?,FALSE,FALSE,FALSE,FALSE,FALSE,FALSE,'NORMAL',FALSE,0,FALSE,FALSE,TRUE
                  FROM company WHERE legacy_id=?
                """, Statement.RETURN_GENERATED_KEYS)) {
            insert.setInt(1, legacy);
            insert.setInt(2, Math.addExact(legacy, 1));
            insert.setInt(3, company);
            if (insert.executeUpdate() != 1) throw new SQLException("Selected company no longer exists");
            try (var keys = insert.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing periodic series ID");
                long id = keys.getLong(1);
                execute("INSERT INTO periodic_invoice_snapshot VALUES(?,-1,TRUE)", id);
                return id;
            }
        }
    }

    private int nextSlot(long id) throws SQLException {
        try (var query = sql.prepareStatement("SELECT COALESCE(MAX(row_number),-1) "
                + "FROM periodic_invoice_instance WHERE periodic_invoice_id=?")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) { rows.next(); return Math.addExact(rows.getInt(1), 1); }
        }
    }

    private void removePending(long id) throws SQLException {
        // Never reinterpret missing or inconsistent historical evidence as an unissued slot.
        try (var query = sql.prepareStatement("""
                SELECT COUNT(*) FROM periodic_invoice_instance i
                LEFT JOIN periodic_invoice_added_state s ON s.periodic_invoice_id=i.periodic_invoice_id
                    AND s.row_number=i.row_number AND s.invoice_number=i.invoice_number
                LEFT JOIN periodic_invoice_voucher v ON v.periodic_invoice_id=i.periodic_invoice_id
                    AND v.invoice_index=i.row_number
                WHERE i.periodic_invoice_id=? AND NOT i.added
                  AND (i.invoice_number IS NULL OR s.row_number IS NULL OR s.added IS NULL
                       OR s.added OR v.invoice_index IS NOT NULL)
                """)) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                rows.next();
                if (rows.getLong(1) != 0) {
                    throw invalid("Delfakturornas historik är ofullständig eller har ändrats. Serien kan inte skrivas om.");
                }
            }
        }
        String pending = " IN (SELECT row_number FROM periodic_invoice_instance WHERE periodic_invoice_id=? AND NOT added)";
        execute("DELETE FROM periodic_invoice_instance_row WHERE periodic_invoice_id=? AND instance_row_number" + pending, id, id);
        execute("DELETE FROM periodic_invoice_voucher_row WHERE periodic_invoice_id=? AND invoice_index" + pending, id, id);
        execute("DELETE FROM periodic_invoice_voucher WHERE periodic_invoice_id=? AND invoice_index" + pending, id, id);
        execute("DELETE FROM periodic_invoice_address WHERE periodic_invoice_id=? AND invoice_index" + pending, id, id);
        execute("DELETE FROM periodic_invoice_default_account WHERE periodic_invoice_id=? AND invoice_index" + pending, id, id);
        execute("DELETE FROM periodic_invoice_snapshot WHERE periodic_invoice_id=? AND invoice_index" + pending, id, id);
        execute("DELETE FROM periodic_invoice_added_state WHERE periodic_invoice_id=? AND row_number" + pending, id, id);
        execute("DELETE FROM periodic_invoice_instance WHERE periodic_invoice_id=? AND NOT added", id);
    }

    private void requireCurrent(Review expected) throws SQLException {
        transaction();
        if (!list().contains(expected)) throw invalid("Serien har ändrats. Läs in den igen.");
    }

    private void transaction() throws SQLException {
        if (sql.getAutoCommit() || sql.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Periodic lifecycle requires caller-owned serializable transaction");
        }
    }

    private void execute(String statement, Object... args) throws SQLException {
        try (var update = sql.prepareStatement(statement)) {
            for (int i = 0; i < args.length; i++) update.setObject(i + 1, args[i]);
            update.executeUpdate();
        }
    }

    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
