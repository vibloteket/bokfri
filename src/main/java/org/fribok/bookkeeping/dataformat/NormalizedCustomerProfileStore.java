package org.fribok.bookkeeping.dataformat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Guarded customer profile writes. Document snapshots are never modified. */
public final class NormalizedCustomerProfileStore {
    private static final String COLUMNS = """
            number,name,email,phone,phone_2,telefax,registration_number,our_contact_person,
            customer_contact_person,vat_number,bankgiro,plusgiro,account_number,clearing_number,
            eu_sale_commodity,eu_sale_third_party_commodity,vat_free_sale,hide_unit_price,
            invoice_currency_code,payment_term_name,delivery_term_name,delivery_way_name,
            credit_limit,discount,comment""".replace("\n", "");
    private static final String SCOPE = "company_id=(SELECT id FROM company WHERE legacy_id=?)";
    private static final String[] PROFILE_COLUMNS = COLUMNS.split(",");
    private static final String ASSIGNMENTS = String.join("=?,", PROFILE_COLUMNS) + "=?";
    private static final String VALUES = String.join(",", Collections.nCopies(PROFILE_COLUMNS.length, "?"));

    /** Null address means absent; a present row can contain null or empty fields. */
    public record Address(String name, String line1, String line2, String postalCode, String city, String country) {}

    /** Raw register values (no defaults resolved through the legacy model). */
    public record Details(
            String number, String name, String email, String phone, String phone2, String fax,
            String registration, String ourContact, String theirContact, String vatNumber,
            String bankgiro, String plusgiro, String account, String clearing,
            boolean euSale, boolean euThirdParty, boolean vatFree, boolean hideUnitPrice,
            String currency, String paymentTerm, String deliveryTerm, String deliveryWay,
            BigDecimal creditLimit, BigDecimal discount, String comment, Address invoice, Address delivery) {}

    public record Profile(long id, Details details) {}

    public record Lookups(List<String> currencies, List<String> paymentTerms,
                          List<String> deliveryTerms, List<String> deliveryWays) {}

    private final Connection connection;
    private final int company;

    public NormalizedCustomerProfileStore(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
    }

    /** Reads one profile by stable SQL ID in the selected company. */
    public Optional<Profile> find(long id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM customer WHERE " + SCOPE + " AND id=?";
        try (var query = connection.prepareStatement(sql)) {
            query.setInt(1, company);
            query.setLong(2, id);
            try (var row = query.executeQuery()) {
                if (!row.next()) return Optional.empty();
                return Optional.of(new Profile(id, readDetails(row, address(id, "invoice"), address(id, "delivery"))));
            }
        }
    }

    public Lookups lookups() throws SQLException {
        return new Lookups(keys("currency", "code"), keys("payment_term", "name"),
                keys("delivery_term", "name"), keys("delivery_way", "name"));
    }

    private List<String> keys(String table, String column) throws SQLException {
        var result = new ArrayList<String>();
        try (var query = connection.createStatement();
             var rows = query.executeQuery("SELECT " + column + " FROM " + table + " ORDER BY " + column)) {
            while (rows.next()) result.add(rows.getString(1));
        }
        return List.copyOf(result);
    }

    /** Creates a profile and both optional addresses in the caller's transaction. */
    public void create(Details details) throws SQLException {
        requireTransaction();
        validateNew(details);
        long id;
        try (var insert = connection.prepareStatement("INSERT INTO customer (legacy_id,company_id," + COLUMNS
                + ") SELECT (SELECT COALESCE(MAX(legacy_id),0)+1 FROM customer),id," + VALUES
                + " FROM company WHERE legacy_id=?", Statement.RETURN_GENERATED_KEYS)) {
            int next = bind(insert, details);
            insert.setInt(next, company);
            requireOne(insert.executeUpdate());
            try (var keys = insert.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing generated customer ID");
                id = keys.getLong(1);
            }
        }
        insertAddress(id, "invoice", details.invoice());
        insertAddress(id, "delivery", details.delivery());
    }

    /** Checks whether a new profile can be inserted without claiming a used number. */
    public void validateNew(Details details) throws SQLException {
        validate(details, null);
        requireAvailableNumber(details.number());
    }

    /** Updates only the reviewed company profile. False means it is stale or no longer in scope. */
    public boolean update(Profile expected, Details details) throws SQLException {
        requireTransaction();
        if (find(expected.id()).filter(expected::equals).isEmpty()) return false;
        var previous = expected.details();
        validate(details, previous);
        if (!Objects.equals(previous.number(), details.number())) {
            requireUnreferenced(previous.number());
            requireAvailableNumber(details.number());
        }
        String sql = "UPDATE customer SET " + ASSIGNMENTS + " WHERE " + SCOPE + " AND id=?";
        try (var update = connection.prepareStatement(sql)) {
            int next = bind(update, details);
            update.setInt(next++, company);
            update.setLong(next, expected.id());
            requireOne(update.executeUpdate());
        }
        replaceAddress(expected.id(), "invoice", previous.invoice(), details.invoice());
        replaceAddress(expected.id(), "delivery", previous.delivery(), details.delivery());
        return true;
    }

    /** Deletes only a still-current, unreferenced profile and its own address rows. */
    public boolean delete(Profile expected) throws SQLException {
        requireTransaction();
        if (find(expected.id()).filter(expected::equals).isEmpty()) return false;
        requireUnreferenced(expected.details().number());
        deleteAddresses(expected.id(), "invoice");
        deleteAddresses(expected.id(), "delivery");
        try (var delete = connection.prepareStatement("DELETE FROM customer WHERE " + SCOPE + " AND id=?")) {
            delete.setInt(1, company);
            delete.setLong(2, expected.id());
            requireOne(delete.executeUpdate());
        }
        return true;
    }

    private void requireTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Customer profile writes require a caller-owned serializable transaction");
        }
    }

    private static void requireOne(int count) throws SQLException {
        if (count != 1) throw new SQLException("Expected exactly one affected customer register row");
    }

    private void requireAvailableNumber(String number) throws SQLException {
        // SQL equality intentionally reserves equivalent numbers with trailing spaces too.
        try (var query = connection.prepareStatement("SELECT 1 FROM customer WHERE " + SCOPE + " AND number=?")) {
            query.setInt(1, company);
            query.setString(2, number);
            try (var row = query.executeQuery()) {
                if (row.next()) throw numberInUse();
            }
        }
        if (referenced(number)) throw numberInUse();
    }

    private static IllegalArgumentException numberInUse() {
        return new IllegalArgumentException("Kundnumret används redan i registret eller dokumenthistoriken.");
    }

    private void requireUnreferenced(String number) throws SQLException {
        if (referenced(number)) {
            throw new IllegalArgumentException(
                    "Kundnumret används i dokumenthistoriken och kan inte bytas eller tas bort.");
        }
    }

    private boolean referenced(String number) throws SQLException {
        // Documents retain numbers, not customer row IDs. Ambiguous historic duplicates are all protected.
        if (number == null) return false;
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM company c CROSS JOIN (VALUES CAST(? AS VARCHAR(255))) AS key_value(number)
                WHERE c.legacy_id=? AND (
                   EXISTS (SELECT 1 FROM customer_invoice d WHERE d.company_id=c.id
                              AND d.customer_number=key_value.number)
                   OR EXISTS (SELECT 1 FROM customer_credit_invoice d WHERE d.company_id=c.id
                              AND d.customer_number=key_value.number)
                   OR EXISTS (SELECT 1 FROM customer_order d WHERE d.company_id=c.id
                              AND d.customer_number=key_value.number)
                   OR EXISTS (SELECT 1 FROM tender d WHERE d.company_id=c.id AND d.customer_number=key_value.number)
                   OR EXISTS (SELECT 1 FROM periodic_invoice d WHERE d.company_id=c.id
                              AND d.template_customer_number=key_value.number)
                   OR EXISTS (SELECT 1 FROM periodic_invoice_instance i
                              JOIN periodic_invoice d ON d.id=i.periodic_invoice_id WHERE d.company_id=c.id AND i.customer_number=key_value.number))
                """)) {
            query.setString(1, number);
            query.setInt(2, company);
            try (var row = query.executeQuery()) {
                return row.next();
            }
        }
    }

    private Address address(long id, String type) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT name,address_line_1,address_line_2,postal_code,city,country FROM customer_address
                WHERE customer_id=? AND address_type=? AND
                """ + SCOPE)) {
            query.setLong(1, id);
            query.setString(2, type);
            query.setInt(3, company);
            try (var row = query.executeQuery()) {
                return row.next() ? new Address(row.getString(1), row.getString(2), row.getString(3),
                        row.getString(4), row.getString(5), row.getString(6)) : null;
            }
        }
    }

    private void replaceAddress(long id, String type, Address before, Address after) throws SQLException {
        if (Objects.equals(before, after)) return;
        deleteAddresses(id, type);
        insertAddress(id, type, after);
    }

    private void deleteAddresses(long id, String type) throws SQLException {
        try (var delete = connection.prepareStatement(
                "DELETE FROM customer_address WHERE customer_id=? AND address_type=? AND " + SCOPE)) {
            delete.setLong(1, id);
            delete.setString(2, type);
            delete.setInt(3, company);
            delete.executeUpdate();
        }
    }

    private void insertAddress(long id, String type, Address value) throws SQLException {
        if (value == null) return;
        try (var insert = connection.prepareStatement("""
                INSERT INTO customer_address(customer_id,company_id,address_type,name,address_line_1,
                    address_line_2,postal_code,city,country)
                SELECT ?,id,?,?,?,?,?,?,? FROM company WHERE legacy_id=?
                """)) {
            insert.setLong(1, id);
            insert.setString(2, type);
            insert.setString(3, value.name());
            insert.setString(4, value.line1());
            insert.setString(5, value.line2());
            insert.setString(6, value.postalCode());
            insert.setString(7, value.city());
            insert.setString(8, value.country());
            insert.setInt(9, company);
            requireOne(insert.executeUpdate());
        }
    }

    private void validate(Details d, Details previous) throws SQLException {
        if ((previous == null || !Objects.equals(previous.number(), d.number()))
                && (d.number() == null || d.number().isBlank())) {
            throw new IllegalArgumentException("Kundnummer saknas.");
        }
        if ((previous == null || !Objects.equals(previous.name(), d.name()))
                && (d.name() == null || d.name().isBlank())) {
            throw new IllegalArgumentException("Kundnamn saknas.");
        }
        limit(255, d.number(), d.name(), d.phone(), d.phone2(), d.fax(), d.registration(), d.ourContact(),
                d.theirContact(), d.vatNumber(), d.bankgiro(), d.plusgiro(), d.account(), d.clearing());
        limit(1024, d.email());
        limit(16384, d.comment());
        validateAddress(d.invoice());
        validateAddress(d.delivery());
        exactDecimal(d.creditLimit());
        exactDecimal(d.discount());
        if (d.discount() != null && (previous == null || !Objects.equals(previous.discount(), d.discount()))
                && (d.discount().signum() < 0 || d.discount().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new IllegalArgumentException("Rabatten måste vara mellan 0 och 100 procent.");
        }
        var available = lookups();
        requireChoice(d.currency(), previous == null ? null : previous.currency(), available.currencies());
        requireChoice(d.paymentTerm(), previous == null ? null : previous.paymentTerm(), available.paymentTerms());
        requireChoice(d.deliveryTerm(), previous == null ? null : previous.deliveryTerm(), available.deliveryTerms());
        requireChoice(d.deliveryWay(), previous == null ? null : previous.deliveryWay(), available.deliveryWays());
    }

    private static void requireChoice(String value, String before, List<String> allowed) {
        if (value != null && !value.equals(before) && !allowed.contains(value)) {
            throw new IllegalArgumentException("Valutan eller villkoret finns inte längre. Läs in kunden igen.");
        }
    }

    private static void validateAddress(Address value) {
        if (value == null) return;
        limit(255, value.name(), value.city(), value.country());
        limit(1024, value.line1(), value.line2());
        limit(64, value.postalCode());
    }

    private static void limit(int length, String... values) {
        for (String value : values) {
            if (value != null && value.length() > length) {
                throw new IllegalArgumentException("Ett kundfält får ha högst " + length + " tecken.");
            }
        }
    }

    private static void exactDecimal(BigDecimal value) {
        if (value == null) return;
        var exact = value.stripTrailingZeros();
        if (exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) {
            throw new IllegalArgumentException("Ett kundbelopp ryms inte i databasen utan avrundning.");
        }
    }

    private static Details readDetails(ResultSet row, Address invoice, Address delivery) throws SQLException {
        return new Details(
                row.getString(1),
                row.getString(2),
                row.getString(3),
                row.getString(4),
                row.getString(5),
                row.getString(6),
                row.getString(7),
                row.getString(8),
                row.getString(9),
                row.getString(10),
                row.getString(11),
                row.getString(12),
                row.getString(13),
                row.getString(14),
                row.getBoolean(15),
                row.getBoolean(16),
                row.getBoolean(17),
                row.getBoolean(18),
                row.getString(19),
                row.getString(20),
                row.getString(21),
                row.getString(22),
                row.getBigDecimal(23),
                row.getBigDecimal(24),
                row.getString(25),
                invoice, delivery);
    }

    private static int bind(PreparedStatement sql, Details details) throws SQLException {
        int next = 1;
        sql.setString(next++, details.number());
        sql.setString(next++, details.name());
        sql.setString(next++, details.email());
        sql.setString(next++, details.phone());
        sql.setString(next++, details.phone2());
        sql.setString(next++, details.fax());
        sql.setString(next++, details.registration());
        sql.setString(next++, details.ourContact());
        sql.setString(next++, details.theirContact());
        sql.setString(next++, details.vatNumber());
        sql.setString(next++, details.bankgiro());
        sql.setString(next++, details.plusgiro());
        sql.setString(next++, details.account());
        sql.setString(next++, details.clearing());
        sql.setBoolean(next++, details.euSale());
        sql.setBoolean(next++, details.euThirdParty());
        sql.setBoolean(next++, details.vatFree());
        sql.setBoolean(next++, details.hideUnitPrice());
        sql.setString(next++, details.currency());
        sql.setString(next++, details.paymentTerm());
        sql.setString(next++, details.deliveryTerm());
        sql.setString(next++, details.deliveryWay());
        sql.setBigDecimal(next++, details.creditLimit());
        sql.setBigDecimal(next++, details.discount());
        sql.setString(next++, details.comment());
        return next;
    }
}
