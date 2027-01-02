package org.fribok.bookkeeping.dataformat;

import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSProductRow;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.common.SSUnit;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * SSDB-shaped register reads/writes over normalized customer, supplier, and product tables,
 * including their address, description, default-account, and component child rows.
 */
public final class NormalizedRegisterStore {
    private final Connection connection;

    public NormalizedRegisterStore(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    // ------------------------------------------------------------------ customers

    /** Exact, detached contact values for a customer identified by its stable SQL ID. */
    public record CustomerContact(long id, String number, String name, String phone, String phone2, String email) {}

    /** Reads only the selected company's customer contacts, including duplicate business numbers. */
    public List<CustomerContact> customerContacts(int company) throws SQLException {
        return customerContacts(company, null);
    }

    private List<CustomerContact> customerContacts(int company, Long id) throws SQLException {
        String sql = """
                SELECT r.id,r.number,r.name,r.phone,r.phone_2,r.email
                FROM customer r JOIN company c ON c.id=r.company_id WHERE c.legacy_id=?
                """ + (id == null ? "" : " AND r.id=?") + " ORDER BY r.id";
        var contacts = new ArrayList<CustomerContact>();
        try (var query = connection.prepareStatement(sql)) {
            query.setInt(1, company);
            if (id != null) query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) contacts.add(new CustomerContact(rows.getLong(1), rows.getString(2),
                        rows.getString(3), rows.getString(4), rows.getString(5), rows.getString(6)));
            }
        }
        return List.copyOf(contacts);
    }

    /** Updates only phone and email when the reviewed contact is still current. */
    public boolean updateCustomerContact(int company, CustomerContact expected, String phone, String phone2, String email)
            throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Customer contact editing requires a caller-owned serializable transaction");
        }
        if (!fits(phone, 255) || !fits(phone2, 255) || !fits(email, 1024)) {
            throw new IllegalArgumentException("Telefon får ha högst 255 tecken och e-post högst 1024.");
        }
        // SQL VARCHAR equality can ignore trailing spaces; compare exact stored strings instead.
        if (customerContacts(company, expected.id()).stream().noneMatch(expected::equals)) return false;
        try (var update = connection.prepareStatement("""
                UPDATE customer SET phone=?,phone_2=?,email=?
                WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            update.setString(1, phone);
            update.setString(2, phone2);
            update.setString(3, email);
            update.setLong(4, expected.id());
            update.setInt(5, company);
            return update.executeUpdate() == 1;
        }
    }

    public List<SSCustomer> getCustomers(int companyLegacyId) throws SQLException {
        Map<String, SSCurrency> currencies = currenciesByCode();
        Map<String, SSPaymentTerm> paymentTerms = paymentTermsByName();
        Map<String, SSDeliveryTerm> deliveryTerms = deliveryTermsByName();
        Map<String, SSDeliveryWay> deliveryWays = deliveryWaysByName();
        List<SSCustomer> customers = new ArrayList<>();
        Map<Integer, SSCustomer> byLegacyId = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT legacy_id,number,name,email,phone,phone_2,telefax,registration_number,"
                        + "our_contact_person,customer_contact_person,vat_number,bankgiro,plusgiro,"
                        + "account_number,clearing_number,eu_sale_commodity,eu_sale_third_party_commodity,"
                        + "vat_free_sale,hide_unit_price,invoice_currency_code,payment_term_name,"
                        + "delivery_term_name,delivery_way_name,credit_limit,discount,comment "
                        + "FROM customer WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY id")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSCustomer customer = SSCustomer.forPersistence();
                    int legacyId = result.getInt(1);
                    customer.setNumber(result.getString(2));
                    customer.setName(result.getString(3));
                    customer.setEMail(result.getString(4));
                    customer.setPhone1(result.getString(5));
                    customer.setPhone2(result.getString(6));
                    customer.setTelefax(result.getString(7));
                    customer.setRegistrationNumber(result.getString(8));
                    customer.setOurContactPerson(result.getString(9));
                    customer.setYourContactPerson(result.getString(10));
                    customer.setVATNumber(result.getString(11));
                    customer.setBankgiro(result.getString(12));
                    customer.setPlusgiro(result.getString(13));
                    customer.setAccountNumber(result.getString(14));
                    customer.setClearingNumber(result.getString(15));
                    customer.setEuSaleCommodity(result.getBoolean(16));
                    customer.setEuSaleYhirdPartCommodity(result.getBoolean(17));
                    customer.setTaxFree(result.getBoolean(18));
                    customer.setHideUnitprice(result.getBoolean(19));
                    customer.setInvoiceCurrency(currencies.get(result.getString(20)));
                    customer.setPaymentTerm(paymentTerms.get(result.getString(21)));
                    customer.setDeliveryTerm(deliveryTerms.get(result.getString(22)));
                    customer.setDeliveryWay(deliveryWays.get(result.getString(23)));
                    customer.setCreditLimit(result.getBigDecimal(24));
                    customer.setDiscount(result.getBigDecimal(25));
                    customer.setComment(result.getString(26));
                    customers.add(customer);
                    byLegacyId.put(legacyId, customer);
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT u.legacy_id,a.address_type,a.name,a.address_line_1,a.address_line_2,"
                        + "a.postal_code,a.city,a.country FROM customer_address a "
                        + "JOIN customer u ON u.id=a.customer_id "
                        + "WHERE a.company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY a.customer_id,a.address_type")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSCustomer customer = byLegacyId.get(result.getInt(1));
                    if (customer == null) {
                        continue;
                    }
                    SSAddress address = toAddress(result, 3);
                    if ("invoice".equals(result.getString(2))) {
                        customer.setInvoiceAddress(address);
                    } else {
                        customer.setDeliveryAddress(address);
                    }
                }
            }
        }
        return customers;
    }

    public void addCustomer(int companyLegacyId, SSCustomer customer) throws SQLException {
        long id;
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO customer (legacy_id,company_id,number,name,email,phone,phone_2,telefax,"
                        + "registration_number,our_contact_person,customer_contact_person,vat_number,"
                        + "bankgiro,plusgiro,account_number,clearing_number,eu_sale_commodity,"
                        + "eu_sale_third_party_commodity,vat_free_sale,hide_unit_price,"
                        + "invoice_currency_code,payment_term_name,delivery_term_name,delivery_way_name,"
                        + "credit_limit,discount,comment) "
                        + "SELECT ?,id,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,? "
                        + "FROM company WHERE legacy_id=?", Statement.RETURN_GENERATED_KEYS)) {
            int i = 1;
            statement.setInt(i++, nextLegacyId("customer"));
            statement.setString(i++, customer.getNumber());
            statement.setString(i++, customer.getName());
            statement.setString(i++, customer.getEMail());
            statement.setString(i++, customer.getPhone1());
            statement.setString(i++, customer.getPhone2());
            statement.setString(i++, customer.getTelefax());
            statement.setString(i++, customer.getRegistrationNumber());
            statement.setString(i++, customer.getOurContactPerson());
            statement.setString(i++, customer.getYourContactPerson());
            statement.setString(i++, customer.getVATNumber());
            statement.setString(i++, customer.getBankgiro());
            statement.setString(i++, customer.getPlusgiro());
            statement.setString(i++, customer.getAccountNumber());
            statement.setString(i++, customer.getClearingNumber());
            statement.setBoolean(i++, customer.getEuSaleCommodity());
            statement.setBoolean(i++, customer.getEuSaleYhirdPartCommodity());
            statement.setBoolean(i++, customer.getTaxFree());
            statement.setBoolean(i++, customer.getHideUnitprice());
            statement.setString(i++, customer.getStoredInvoiceCurrency() == null
                    ? null : customer.getStoredInvoiceCurrency().getName());
            statement.setString(i++, customer.getPaymentTerm() == null
                    ? null : customer.getPaymentTerm().getName());
            statement.setString(i++, customer.getDeliveryTerm() == null
                    ? null : customer.getDeliveryTerm().getName());
            statement.setString(i++, customer.getDeliveryWay() == null
                    ? null : customer.getDeliveryWay().getName());
            statement.setBigDecimal(i++, customer.getCreditLimit());
            statement.setBigDecimal(i++, customer.getDiscount());
            statement.setString(i++, customer.getComment());
            statement.setInt(i, companyLegacyId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No company with legacy id " + companyLegacyId);
            }
            id = generatedId(statement);
        }
        insertCustomerAddress(id, companyLegacyId, "invoice", customer.getInvoiceAddress());
        insertCustomerAddress(id, companyLegacyId, "delivery", customer.getDeliveryAddress());
    }

    public void deleteCustomer(int companyLegacyId, String number) throws SQLException {
        deleteCustomerAddresses(companyLegacyId, number);
        deleteByNumber("customer", companyLegacyId, number);
    }

    // ------------------------------------------------------------------ suppliers

    /** Detached contact details with stable SQL identity, even when supplier numbers are duplicated. */
    public record SupplierContact(long id, String number, String name, String phone, String phone2, String email) {}

    /** Identity and optional contact details for a new supplier; no inherited defaults. */
    public record SupplierDraft(String number, String name, String phone, String phone2, String email) {
        public SupplierDraft {
            number = number == null ? "" : number.strip();
            name = name == null ? "" : name.strip();
        }

        public boolean valid() {
            return !number.isEmpty() && !name.isEmpty() && number.length() <= 255 && name.length() <= 255
                    && fits(phone, 255) && fits(phone2, 255) && fits(email, 1024);
        }
    }

    /**
     * Creates a supplier in the caller's serializable transaction. Empty means the number is
     * already in use by the register or a historical document/product in this company.
     */
    public Optional<SupplierContact> createSupplier(int companyLegacyId, SupplierDraft draft) throws SQLException {
        if (!draft.valid()) throw new IllegalArgumentException("Invalid supplier identity or contact fields");
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier creation requires a caller-owned serializable transaction");
        }
        long companyId = supplierCompanyId(companyLegacyId);
        if (supplierNumberInUse(companyId, draft.number())) return Optional.empty();
        long next = nextSupplierOutpaymentNumber(companyId);
        if (next > Integer.MAX_VALUE) throw new SQLException("No supplier outpayment number available");
        int outpaymentNumber = (int) next;
        long supplierId;
        try (var insert = connection.prepareStatement("""
                INSERT INTO supplier(legacy_id,company_id,number,name,phone,phone_2,email,outpayment_number)
                VALUES (?,?,?,?,?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            insert.setInt(1, nextLegacyId("supplier"));
            insert.setLong(2, companyId);
            insert.setString(3, draft.number());
            insert.setString(4, draft.name());
            insert.setString(5, draft.phone());
            insert.setString(6, draft.phone2());
            insert.setString(7, draft.email());
            insert.setInt(8, outpaymentNumber);
            if (insert.executeUpdate() != 1) throw new SQLException("Supplier not inserted");
            supplierId = generatedId(insert);
        }
        // As with new legacy suppliers, consumers such as XLSX export expect an address object.
        var address = new SSAddress();
        address.setName(draft.name());
        insertSupplierAddress(supplierId, companyLegacyId, address);
        return Optional.of(new SupplierContact(supplierId, draft.number(), draft.name(),
                draft.phone(), draft.phone2(), draft.email()));
    }

    /** Validates a full supplier profile and determines its company-local payment number. */
    public int prepareSupplier(int company, SSSupplier supplier, boolean apply) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier creation requires a caller-owned serializable transaction");
        }
        var draft = new SupplierDraft(supplier.getNumber(), supplier.getName(), supplier.getPhone1(),
                supplier.getPhone2(), supplier.getEMail());
        var address = supplier.getAddress();
        var postal = address == null ? new SupplierAddress(null, null, null, null, null, null)
                : new SupplierAddress(address.getName(), address.getAddress1(), address.getAddress2(),
                        address.getZipCode(), address.getCity(), address.getCountry());
        var fields = new SupplierImportRow(0, draft, supplier.getTelefax(), supplier.getHomepage(),
                supplier.getYourContact(), supplier.getRegistrationNumber(), supplier.getOurCustomerNr(),
                supplier.getBankgiro(), supplier.getPlusgiro(), postal);
        if (!fields.valid() || !fits(supplier.getOurContact(), 255) || !fits(supplier.getComment(), 16384)) {
            throw new IllegalArgumentException("Invalid supplier profile fields");
        }
        long companyId = supplierCompanyId(company);
        if (supplierNumberInUse(companyId, draft.number())) {
            throw new IllegalArgumentException("Supplier number is already used in the register or document history");
        }
        var choices = supplierSettingsChoices();
        requireSupplierChoice(supplier.getStoredCurrency() == null ? null : supplier.getStoredCurrency().getName(),
                choices.currencies());
        requireSupplierChoice(supplier.getPaymentTerm() == null ? null : supplier.getPaymentTerm().getName(),
                choices.paymentTerms());
        requireSupplierChoice(supplier.getDeliveryTerm() == null ? null : supplier.getDeliveryTerm().getName(),
                choices.deliveryTerms());
        requireSupplierChoice(supplier.getDeliveryWay() == null ? null : supplier.getDeliveryWay().getName(),
                choices.deliveryWays());
        Integer supplied = supplier.getOutpaymentNumber();
        long number = supplied == null ? nextSupplierOutpaymentNumber(companyId) : supplied;
        if (number <= 0 || number > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("No valid supplier outpayment number");
        }
        if (supplied != null && supplierOutpaymentNumberInUse(company, supplied, null)) {
            throw new IllegalArgumentException("Supplier outpayment number is already used in the selected company");
        }
        if (apply) {
            var stored = new SSSupplier(supplier);
            stored.setNumber(draft.number());
            stored.setName(draft.name());
            stored.setOutpaymentNumber((int) number);
            if (address == null) stored.setAddress(null);
            addSupplier(company, stored);
        }
        return (int) number;
    }

    private boolean supplierOutpaymentNumberInUse(int company, int number, Long excluded) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM supplier WHERE outpayment_number=?
                AND (CAST(? AS BIGINT) IS NULL OR id<>CAST(? AS BIGINT))
                AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            query.setInt(1, number);
            query.setObject(2, excluded);
            query.setObject(3, excluded);
            query.setInt(4, company);
            try (var row = query.executeQuery()) { return row.next(); }
        }
    }

    private long supplierCompanyId(int legacyId) throws SQLException {
        try (var query = connection.prepareStatement("SELECT id FROM company WHERE legacy_id=?")) {
            query.setInt(1, legacyId);
            try (var row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("No company with legacy id " + legacyId);
                return row.getLong(1);
            }
        }
    }

    private long nextSupplierOutpaymentNumber(long companyId) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT COALESCE(MAX(outpayment_number), 0) FROM supplier
                WHERE company_id=? AND outpayment_number>0
                """)) {
            query.setLong(1, companyId);
            try (var row = query.executeQuery()) {
                row.next();
                return row.getLong(1) + 1;
            }
        }
    }

    /** Detached values for all fields supported by the supplier workbook. */
    public record SupplierImportRow(int spreadsheetRow, SupplierDraft draft, String fax, String homepage,
            String contact, String registrationNumber, String ourCustomerNumber, String bankgiro, String plusgiro,
            SupplierAddress address) {
        private boolean valid() {
            return draft.valid() && fits(fax, 255) && fits(homepage, 4096) && fits(contact, 255)
                    && fits(registrationNumber, 255) && fits(ourCustomerNumber, 255)
                    && fits(bankgiro, 255) && fits(plusgiro, 255) && address.valid();
        }
    }

    public record SupplierImportEntry(SupplierImportRow row, Integer outpaymentNumber, String error) {}

    /** A read-only plan; no row may be skipped when applying it. */
    public List<SupplierImportEntry> previewSupplierImport(int company, List<SupplierImportRow> rows) throws SQLException {
        long companyId = supplierCompanyId(company);
        long next = nextSupplierOutpaymentNumber(companyId);
        var seen = new java.util.HashSet<String>();
        var result = new ArrayList<SupplierImportEntry>();
        for (var row : rows) {
            var number = row.draft().number();
            String error = !row.valid() ? "Leverantörsnummer eller namn saknas, eller ett fält är för långt."
                    : !seen.add(number) ? "Dubbelt leverantörsnummer i filen."
                    : supplierNumberInUse(companyId, number) ? "Leverantörsnumret används redan i registret eller historiken."
                    : next > Integer.MAX_VALUE ? "Inga fler utbetalningsnummer kan tilldelas." : null;
            result.add(new SupplierImportEntry(row, error == null ? (int) next++ : null, error));
        }
        return List.copyOf(result);
    }

    /** Rechecks the reviewed plan and writes in the caller's serializable transaction. */
    public int applySupplierImport(int company, List<SupplierImportEntry> expected) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier import requires a caller-owned serializable transaction");
        }
        if (expected.isEmpty() || expected.stream().anyMatch(entry -> entry.error() != null)) {
            throw new IllegalArgumentException("Rätta fel i importfilen innan den kan sparas.");
        }
        if (!expected.equals(previewSupplierImport(company, expected.stream().map(SupplierImportEntry::row).toList()))) {
            throw new IllegalArgumentException("Leverantörsregistret har ändrats. Granska importen igen.");
        }
        for (var entry : expected) {
            var row = entry.row();
            var supplier = SSSupplier.forPersistence();
            supplier.setNumber(row.draft().number());
            supplier.setName(row.draft().name());
            supplier.setPhone1(row.draft().phone());
            supplier.setPhone2(row.draft().phone2());
            supplier.setEMail(row.draft().email());
            supplier.setTelefax(row.fax());
            supplier.setHomepage(row.homepage());
            supplier.setYourContact(row.contact());
            supplier.setRegistrationNumber(row.registrationNumber());
            supplier.setOurCustomerNr(row.ourCustomerNumber());
            supplier.setBankGiro(row.bankgiro());
            supplier.setPlusGiro(row.plusgiro());
            supplier.setOutpaymentNumber(entry.outpaymentNumber());
            var address = new SSAddress();
            address.setName(row.address().recipient());
            address.setAddress1(row.address().line1());
            address.setAddress2(row.address().line2());
            address.setZipCode(row.address().postalCode());
            address.setCity(row.address().city());
            address.setCountry(row.address().country());
            supplier.setAddress(address);
            addSupplier(company, supplier);
        }
        return expected.size();
    }

    private boolean supplierNumberInUse(long companyId, String number) throws SQLException {
        return matchesSupplierNumber(companyId, number, true);
    }

    private boolean matchesSupplierNumber(long companyId, String number, boolean includeRegister) throws SQLException {
        // Number-based lookups must not adopt a dangling reference. Use SQL equality so a
        // historical value with trailing spaces cannot be made ambiguous by a new entry.
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM company c CROSS JOIN (VALUES CAST(? AS VARCHAR(255))) AS candidate(number)
                WHERE c.id=? AND (
                    (? AND EXISTS (SELECT 1 FROM supplier s WHERE s.company_id=c.id AND s.number=candidate.number))
                    OR EXISTS (SELECT 1 FROM supplier_invoice i WHERE i.company_id=c.id
                        AND i.supplier_number=candidate.number)
                    OR EXISTS (SELECT 1 FROM supplier_credit_invoice i WHERE i.company_id=c.id
                        AND i.supplier_number=candidate.number)
                    OR EXISTS (SELECT 1 FROM purchase_order p WHERE p.company_id=c.id
                        AND p.supplier_number=candidate.number)
                    OR EXISTS (SELECT 1 FROM product p WHERE p.company_id=c.id AND p.supplier_number=candidate.number))
                """)) {
            query.setString(1, number);
            query.setLong(2, companyId);
            query.setBoolean(3, includeRegister);
            try (var row = query.executeQuery()) {
                return row.next();
            }
        }
    }

    /** Lists contact details without resolving defaults, address or payment settings. */
    public List<SupplierContact> supplierContacts(int companyLegacyId) throws SQLException {
        return supplierContacts(companyLegacyId, null);
    }

    private List<SupplierContact> supplierContacts(int companyLegacyId, Long id) throws SQLException {
        var result = new ArrayList<SupplierContact>();
        String sql = """
                SELECT s.id,s.number,s.name,s.phone,s.phone_2,s.email
                FROM supplier s JOIN company c ON c.id=s.company_id WHERE c.legacy_id=?
                """ + (id == null ? "" : " AND s.id=?") + " ORDER BY s.id";
        try (var query = connection.prepareStatement(sql)) {
            query.setInt(1, companyLegacyId);
            if (id != null) query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    result.add(new SupplierContact(rows.getLong(1), rows.getString(2), rows.getString(3),
                            rows.getString(4), rows.getString(5), rows.getString(6)));
                }
            }
        }
        return List.copyOf(result);
    }

    /**
     * Changes only phone and email on the reviewed supplier. The caller owns a serializable
     * transaction. Stale or foreign snapshots return false without changing anything.
     */
    public boolean updateSupplierContact(int companyLegacyId, SupplierContact expected,
            String phone, String phone2, String email) throws SQLException {
        Objects.requireNonNull(expected, "expected supplier contact");
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier contact editing requires a caller-owned serializable transaction");
        }
        // Compare Java strings exactly; SQL VARCHAR equality can ignore trailing spaces.
        var current = supplierContacts(companyLegacyId, expected.id());
        if (current.isEmpty() || !expected.equals(current.getFirst())) return false;
        try (var update = connection.prepareStatement("""
                UPDATE supplier SET phone=?,phone_2=?,email=?
                WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            update.setString(1, phone);
            update.setString(2, phone2);
            update.setString(3, email);
            update.setLong(4, expected.id());
            update.setInt(5, companyLegacyId);
            return update.executeUpdate() == 1;
        }
    }

    /** A null address denotes an absent row, not a row with blank or null fields. */
    public record SupplierAddress(String recipient, String line1, String line2,
            String postalCode, String city, String country) {
        public boolean valid() {
            return fits(recipient, 255) && fits(line1, 1024) && fits(line2, 1024)
                    && fits(postalCode, 64) && fits(city, 255) && fits(country, 255);
        }

        public boolean allMissing() {
            return recipient == null && line1 == null && line2 == null && postalCode == null
                    && city == null && country == null;
        }
    }

    /** Detached, exact profile fields; excludes banking, number and defaults. */
    public record SupplierProfileDetails(String name, String contactPerson, SupplierAddress address) {
        public boolean valid() {
            return name != null && !name.isBlank() && fits(name, 255) && fits(contactPerson, 255)
                    && (address == null || address.valid());
        }
    }

    /** Reviewed profile, identified by stable SQL ID within the selected company. */
    public record SupplierProfile(long id, String number, SupplierProfileDetails details) {}

    private static boolean fits(String value, int limit) {
        return value == null || value.length() <= limit;
    }

    /** Loads one scoped profile, preserving the presence of the address row and exact strings. */
    public Optional<SupplierProfile> supplierProfile(int companyLegacyId, long id) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT s.number,s.name,s.supplier_contact_person,a.supplier_id,
                       a.name,a.address_line_1,a.address_line_2,a.postal_code,a.city,a.country
                FROM supplier s JOIN company c ON c.id=s.company_id
                LEFT JOIN supplier_address a ON a.supplier_id=s.id AND a.company_id=s.company_id
                WHERE c.legacy_id=? AND s.id=?
                """)) {
            query.setInt(1, companyLegacyId);
            query.setLong(2, id);
            try (var row = query.executeQuery()) {
                if (!row.next()) return Optional.empty();
                row.getLong(4);
                var address = row.wasNull() ? null : new SupplierAddress(row.getString(5),
                        row.getString(6), row.getString(7), row.getString(8), row.getString(9), row.getString(10));
                return Optional.of(new SupplierProfile(id, row.getString(1),
                        new SupplierProfileDetails(row.getString(2), row.getString(3), address)));
            }
        }
    }

    /** Updates only the exact reviewed profile in a caller-owned serializable transaction. */
    public boolean updateSupplierProfile(int companyLegacyId, SupplierProfile expected,
            SupplierProfileDetails details) throws SQLException {
        Objects.requireNonNull(expected);
        if (!details.valid()) throw new IllegalArgumentException("Invalid supplier profile fields");
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier profile editing requires a caller-owned serializable transaction");
        }
        if (supplierProfile(companyLegacyId, expected.id()).filter(expected::equals).isEmpty()) return false;
        var before = expected.details();
        if (details.address() == null && before.address() != null) {
            throw new IllegalArgumentException("Removing a stored address row is not supported");
        }
        if (!Objects.equals(before.name(), details.name()) || !Objects.equals(before.contactPerson(), details.contactPerson())) {
            try (var update = connection.prepareStatement("""
                    UPDATE supplier SET name=?,supplier_contact_person=?
                    WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                    """)) {
                update.setString(1, details.name());
                update.setString(2, details.contactPerson());
                update.setLong(3, expected.id());
                update.setInt(4, companyLegacyId);
                if (update.executeUpdate() != 1) throw new SQLException("Supplier profile not updated");
            }
        }
        var address = details.address();
        if (!Objects.equals(before.address(), address)) {
            String sql = before.address() == null ? """
                    INSERT INTO supplier_address(name,address_line_1,address_line_2,postal_code,city,country,
                        supplier_id,company_id) SELECT ?,?,?,?,?,?,?,id FROM company WHERE legacy_id=?
                    """ : """
                    UPDATE supplier_address SET name=?,address_line_1=?,address_line_2=?,postal_code=?,city=?,country=?
                    WHERE supplier_id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                    """;
            try (var write = connection.prepareStatement(sql)) {
                write.setString(1, address.recipient());
                write.setString(2, address.line1());
                write.setString(3, address.line2());
                write.setString(4, address.postalCode());
                write.setString(5, address.city());
                write.setString(6, address.country());
                write.setLong(7, expected.id());
                write.setInt(8, companyLegacyId);
                if (write.executeUpdate() != 1) throw new SQLException("Supplier address not written");
            }
        }
        return true;
    }

    /** Exact register values; no fallback to the company currency or legacy defaults. */
    public record SupplierSettings(String bankgiro, String plusgiro, Integer outpaymentNumber,
            String currency, String paymentTerm, String deliveryTerm, String deliveryWay) {}

    /** Detached review for edits and deletion; includes even fields not exposed in the editor. */
    public record SupplierReview(SupplierProfile profile, SupplierContact contact, SupplierSettings settings,
            String fax, String homepage, String registrationNumber, String ourContact, String ourCustomerNumber,
            String comment) {}

    /** Current choices from the normalized lookup tables. */
    public record SupplierSettingsChoices(List<String> currencies, List<String> paymentTerms,
            List<String> deliveryTerms, List<String> deliveryWays) {}

    public SupplierSettingsChoices supplierSettingsChoices() throws SQLException {
        return new SupplierSettingsChoices(getCurrencies().stream().map(SSCurrency::getName).toList(),
                getPaymentTerms().stream().map(SSPaymentTerm::getName).toList(),
                getDeliveryTerms().stream().map(SSDeliveryTerm::getName).toList(),
                getDeliveryWays().stream().map(SSDeliveryWay::getName).toList());
    }

    /** Loads the exact snapshot for one supplier within the selected company. */
    public Optional<SupplierReview> supplierReview(int companyLegacyId, long id) throws SQLException {
        var profile = supplierProfile(companyLegacyId, id);
        if (profile.isEmpty()) return Optional.empty();
        try (var query = connection.prepareStatement("""
                SELECT phone,phone_2,email,bankgiro,plusgiro,outpayment_number,currency_code,payment_term_name,
                       delivery_term_name,delivery_way_name,telefax,homepage,registration_number,
                       our_contact_person,our_customer_number,comment
                FROM supplier WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            query.setLong(1, id);
            query.setInt(2, companyLegacyId);
            try (var row = query.executeQuery()) {
                if (!row.next()) return Optional.empty();
                var current = profile.orElseThrow();
                var contact = new SupplierContact(id, current.number(), current.details().name(),
                        row.getString(1), row.getString(2), row.getString(3));
                var settings = new SupplierSettings(row.getString(4), row.getString(5), nullableInt(row, 6),
                        row.getString(7), row.getString(8), row.getString(9), row.getString(10));
                return Optional.of(new SupplierReview(current, contact, settings, row.getString(11), row.getString(12),
                        row.getString(13), row.getString(14), row.getString(15), row.getString(16)));
            }
        }
    }

    /** Writes register settings only, leaving all invoice/payment/order snapshots untouched. */
    public boolean updateSupplierSettings(int companyLegacyId, SupplierReview expected, SupplierSettings settings)
            throws SQLException {
        requireSupplierReviewTransaction();
        long id = expected.profile().id();
        if (supplierReview(companyLegacyId, id).filter(expected::equals).isEmpty()) return false;
        if (!fits(settings.bankgiro(), 255) || !fits(settings.plusgiro(), 255)) {
            throw new IllegalArgumentException("Bankgiro och plusgiro får ha högst 255 tecken.");
        }
        var outpayment = settings.outpaymentNumber();
        if (!Objects.equals(expected.settings().outpaymentNumber(), outpayment)) {
            if (outpayment == null || outpayment <= 0) {
                throw new IllegalArgumentException("Ett ändrat utbetalningsnummer måste vara ett positivt heltal.");
            }
            if (supplierOutpaymentNumberInUse(companyLegacyId, outpayment, id)) {
                throw new IllegalArgumentException("Utbetalningsnumret används redan i företaget.");
            }
        }
        var choices = supplierSettingsChoices();
        requireSupplierChoice(settings.currency(), choices.currencies());
        requireSupplierChoice(settings.paymentTerm(), choices.paymentTerms());
        requireSupplierChoice(settings.deliveryTerm(), choices.deliveryTerms());
        requireSupplierChoice(settings.deliveryWay(), choices.deliveryWays());
        try (var update = connection.prepareStatement("""
                UPDATE supplier SET bankgiro=?,plusgiro=?,outpayment_number=?,currency_code=?,payment_term_name=?,
                    delivery_term_name=?,delivery_way_name=?
                WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            update.setString(1, settings.bankgiro());
            update.setString(2, settings.plusgiro());
            setNullableInt(update, 3, outpayment);
            update.setString(4, settings.currency());
            update.setString(5, settings.paymentTerm());
            update.setString(6, settings.deliveryTerm());
            update.setString(7, settings.deliveryWay());
            update.setLong(8, id);
            update.setInt(9, companyLegacyId);
            if (update.executeUpdate() != 1) throw new SQLException("Supplier settings not updated");
        }
        return true;
    }

    private static void requireSupplierChoice(String key, List<String> choices) {
        if (key != null && !choices.contains(key)) {
            throw new IllegalArgumentException("Valutan eller villkoret finns inte längre. Läs in leverantören igen.");
        }
    }

    /** Deletes only the reviewed, unreferenced supplier and its postal address. */
    public boolean deleteReviewedSupplier(int companyLegacyId, SupplierReview expected) throws SQLException {
        requireSupplierReviewTransaction();
        long id = expected.profile().id();
        if (supplierReview(companyLegacyId, id).filter(expected::equals).isEmpty()) return false;
        long companyId = supplierCompanyId(companyLegacyId);
        if (matchesSupplierNumber(companyId, expected.profile().number(), false)) {
            throw new IllegalArgumentException("Leverantörsnumret används av en faktura, inköpsorder eller artikel. "
                    + "Leverantören kan inte tas bort.");
        }
        try (var address = connection.prepareStatement("DELETE FROM supplier_address WHERE supplier_id=? AND company_id=?");
             var supplier = connection.prepareStatement("DELETE FROM supplier WHERE id=? AND company_id=?")) {
            address.setLong(1, id);
            address.setLong(2, companyId);
            address.executeUpdate();
            supplier.setLong(1, id);
            supplier.setLong(2, companyId);
            if (supplier.executeUpdate() != 1) throw new SQLException("Supplier not deleted");
        }
        return true;
    }

    private void requireSupplierReviewTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Supplier register maintenance requires a caller-owned serializable transaction");
        }
    }

    public List<SSSupplier> getSuppliers(int companyLegacyId) throws SQLException {
        Map<String, SSCurrency> currencies = currenciesByCode();
        Map<String, SSPaymentTerm> paymentTerms = paymentTermsByName();
        Map<String, SSDeliveryTerm> deliveryTerms = deliveryTermsByName();
        Map<String, SSDeliveryWay> deliveryWays = deliveryWaysByName();
        List<SSSupplier> suppliers = new ArrayList<>();
        Map<Integer, SSSupplier> byLegacyId = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT legacy_id,number,name,phone,phone_2,telefax,email,homepage,"
                        + "registration_number,supplier_contact_person,our_contact_person,"
                        + "our_customer_number,bankgiro,plusgiro,outpayment_number,currency_code,"
                        + "payment_term_name,delivery_term_name,delivery_way_name,comment "
                        + "FROM supplier WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY id")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSSupplier supplier = SSSupplier.forPersistence();
                    int legacyId = result.getInt(1);
                    supplier.setNumber(result.getString(2));
                    supplier.setName(result.getString(3));
                    supplier.setPhone1(result.getString(4));
                    supplier.setPhone2(result.getString(5));
                    supplier.setTelefax(result.getString(6));
                    supplier.setEMail(result.getString(7));
                    supplier.setHomepage(result.getString(8));
                    supplier.setRegistrationNumber(result.getString(9));
                    supplier.setYourContact(result.getString(10));
                    supplier.setOurContact(result.getString(11));
                    supplier.setOurCustomerNr(result.getString(12));
                    supplier.setBankGiro(result.getString(13));
                    supplier.setPlusGiro(result.getString(14));
                    int outpaymentNumber = result.getInt(15);
                    supplier.setOutpaymentNumber(result.wasNull() ? null : outpaymentNumber);
                    supplier.setCurrency(currencies.get(result.getString(16)));
                    supplier.setPaymentTerm(paymentTerms.get(result.getString(17)));
                    supplier.setDeliveryTerm(deliveryTerms.get(result.getString(18)));
                    supplier.setDeliveryWay(deliveryWays.get(result.getString(19)));
                    supplier.setComment(result.getString(20));
                    suppliers.add(supplier);
                    byLegacyId.put(legacyId, supplier);
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT s.legacy_id,a.name,a.address_line_1,a.address_line_2,a.postal_code,"
                        + "a.city,a.country FROM supplier_address a "
                        + "JOIN supplier s ON s.id=a.supplier_id "
                        + "WHERE a.company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSSupplier supplier = byLegacyId.get(result.getInt(1));
                    if (supplier != null) {
                        supplier.setAddress(toAddress(result, 2));
                    }
                }
            }
        }
        return suppliers;
    }

    public void addSupplier(int companyLegacyId, SSSupplier supplier) throws SQLException {
        long id;
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO supplier (legacy_id,company_id,number,name,phone,phone_2,telefax,email,"
                        + "homepage,registration_number,supplier_contact_person,our_contact_person,"
                        + "our_customer_number,bankgiro,plusgiro,outpayment_number,currency_code,"
                        + "payment_term_name,delivery_term_name,delivery_way_name,comment) "
                        + "SELECT ?,id,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,? "
                        + "FROM company WHERE legacy_id=?", Statement.RETURN_GENERATED_KEYS)) {
            int i = 1;
            statement.setInt(i++, nextLegacyId("supplier"));
            statement.setString(i++, supplier.getNumber());
            statement.setString(i++, supplier.getName());
            statement.setString(i++, supplier.getPhone1());
            statement.setString(i++, supplier.getPhone2());
            statement.setString(i++, supplier.getTelefax());
            statement.setString(i++, supplier.getEMail());
            statement.setString(i++, supplier.getHomepage());
            statement.setString(i++, supplier.getRegistrationNumber());
            statement.setString(i++, supplier.getYourContact());
            statement.setString(i++, supplier.getOurContact());
            statement.setString(i++, supplier.getOurCustomerNr());
            statement.setString(i++, supplier.getBankgiro());
            statement.setString(i++, supplier.getPlusgiro());
            if (supplier.getOutpaymentNumber() == null) {
                statement.setNull(i++, java.sql.Types.INTEGER);
            } else {
                statement.setInt(i++, supplier.getOutpaymentNumber());
            }
            statement.setString(i++, supplier.getStoredCurrency() == null
                    ? null : supplier.getStoredCurrency().getName());
            statement.setString(i++, supplier.getPaymentTerm() == null
                    ? null : supplier.getPaymentTerm().getName());
            statement.setString(i++, supplier.getDeliveryTerm() == null
                    ? null : supplier.getDeliveryTerm().getName());
            statement.setString(i++, supplier.getDeliveryWay() == null
                    ? null : supplier.getDeliveryWay().getName());
            statement.setString(i++, supplier.getComment());
            statement.setInt(i, companyLegacyId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No company with legacy id " + companyLegacyId);
            }
            id = generatedId(statement);
        }
        insertSupplierAddress(id, companyLegacyId, supplier.getAddress());
    }

    public void deleteSupplier(int companyLegacyId, String number) throws SQLException {
        deleteSupplierAddress(companyLegacyId, number);
        deleteByNumber("supplier", companyLegacyId, number);
    }

    // ------------------------------------------------------------------ products

    /** Exact description snapshot, keyed by stable SQL identity. */
    public record ProductDescription(long id, String number, String description) {}

    /** Lists only the selected company's base article descriptions. */
    public List<ProductDescription> productDescriptions(int company) throws SQLException {
        return productDescriptions(company, null);
    }

    private List<ProductDescription> productDescriptions(int company, Long id) throws SQLException {
        String sql = """
                SELECT p.id,p.number,p.description FROM product p JOIN company c ON c.id=p.company_id
                WHERE c.legacy_id=?
                """ + (id == null ? "" : " AND p.id=?") + " ORDER BY p.id";
        var result = new ArrayList<ProductDescription>();
        try (var query = connection.prepareStatement(sql)) {
            query.setInt(1, company);
            if (id != null) query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.add(new ProductDescription(rows.getLong(1), rows.getString(2), rows.getString(3)));
            }
        }
        return List.copyOf(result);
    }

    /** Updates only the base description after an exact scoped comparison in the caller's transaction. */
    public boolean updateProductDescription(int company, ProductDescription expected, String description) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Product description editing requires a caller-owned serializable transaction");
        }
        if (!fits(description, 4096)) throw new IllegalArgumentException("Beskrivningen får ha högst 4096 tecken.");
        if (!productDescriptions(company, expected.id()).contains(expected)) return false;
        if (Objects.equals(expected.description(), description)) return true;
        try (var update = connection.prepareStatement("""
                UPDATE product SET description=? WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            update.setString(1, description);
            update.setLong(2, expected.id());
            update.setInt(3, company);
            return update.executeUpdate() == 1;
        }
    }

    /** Editable register values; amounts and storage settings may be absent. */
    public record ProductSettings(String description, BigDecimal sellingPrice, BigDecimal purchasePrice,
            BigDecimal stockPrice, boolean stockGoods, String location, Integer orderPoint, Integer orderCount) {}

    /** Detached review with an immutable number and a stable SQL identity. */
    public record ProductReview(long id, String number, boolean expired, ProductSettings settings) {}

    /** Lists reviews for the selected company only. */
    public List<ProductReview> productReviews(int company) throws SQLException {
        return productReviews(company, null);
    }

    private List<ProductReview> productReviews(int company, Long id) throws SQLException {
        var result = new ArrayList<ProductReview>();
        try (var query = connection.prepareStatement("""
                SELECT p.id,p.number,p.expired,p.description,p.selling_price,p.purchase_price,p.stock_price,
                       p.stock_goods,p.warehouse_location,p.order_point,p.order_count
                FROM product p JOIN company c ON c.id=p.company_id WHERE c.legacy_id=?
                """ + (id == null ? "" : " AND p.id=?") + " ORDER BY p.id")) {
            query.setInt(1, company);
            if (id != null) query.setLong(2, id);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    var settings = new ProductSettings(rows.getString(4), articleAmount(rows, 5), articleAmount(rows, 6),
                            articleAmount(rows, 7), rows.getBoolean(8), rows.getString(9),
                            nullableInt(rows, 10), nullableInt(rows, 11));
                    result.add(new ProductReview(rows.getLong(1), rows.getString(2), rows.getBoolean(3), settings));
                }
            }
        }
        return List.copyOf(result);
    }

    private static BigDecimal articleAmount(ResultSet row, int column) throws SQLException {
        var amount = row.getBigDecimal(column);
        return amount == null ? null : amount.stripTrailingZeros();
    }

    /** Creates an ordinary article; never adopts a number still present in stored rows. */
    public boolean createArticle(int company, String number, ProductSettings settings) throws SQLException {
        requireArticleTransaction();
        number = number == null ? null : number.strip();
        if (number == null || number.isEmpty() || !fits(number, 255)) {
            throw new IllegalArgumentException("Ange ett artikelnummer med högst 255 tecken.");
        }
        if (settings.description() == null || settings.description().isBlank()) {
            throw new IllegalArgumentException("Ange en beskrivning för den nya artikeln.");
        }
        validateArticleSettings(settings, null);
        if (productNumberCount(company, number) != 0 || articleReferenced(company, null, number)) {
            throw new IllegalArgumentException("Artikelnumret används redan i registret, dokument eller paket.");
        }
        var article = SSProduct.forPersistence();
        article.setNumber(number);
        article.setDescription(settings.description());
        article.setSellingPrice(settings.sellingPrice());
        article.setPurchasePrice(settings.purchasePrice());
        article.setStockPrice(settings.stockPrice());
        article.setStockProduct(settings.stockGoods());
        article.setWarehouseLocation(settings.location());
        article.setOrderpoint(settings.orderPoint());
        article.setOrdercount(settings.orderCount());
        article.setTaxCode(SSTaxCode.TAXRATE_1);
        try (var defaults = connection.prepareStatement("""
                SELECT c.standard_unit_name,a.account_type,a.account_number FROM company c
                LEFT JOIN company_default_account a ON a.company_id=c.id AND a.account_type IN ('Sales','Purchases')
                WHERE c.legacy_id=?
                """)) {
            defaults.setInt(1, company);
            try (var rows = defaults.executeQuery()) {
                if (!rows.next()) throw new SQLException("Selected company does not exist");
                article.setUnit(unitsByName().get(rows.getString(1)));
                do {
                    String type = rows.getString(2);
                    if (type != null) article.setDefaultAccount(SSDefaultAccount.valueOf(type), nullableInt(rows, 3));
                } while (rows.next());
            }
        }
        addProduct(company, article);
        return true;
    }

    /** Validates an ordinary article from XLSX without writing or adopting historical references. */
    public void validateImportedArticle(int company, SSProduct article) throws SQLException {
        String number = article.getNumber();
        if (number == null || number.isBlank() || !fits(number, 255)) {
            throw new IllegalArgumentException("Ange ett artikelnummer med högst 255 tecken.");
        }
        if (article.getDescription() == null || article.getDescription().isBlank()) {
            throw new IllegalArgumentException("Grundbeskrivning saknas.");
        }
        validateArticleSettings(new ProductSettings(article.getDescription(), article.getStoredSellingPrice(),
                article.getPurchasePrice(), article.getStockPrice(), article.isStockProduct(),
                article.getWarehouseLocation(), article.getOrderpoint(), article.getOrdercount()), null);
        validateArticleAmount(article.getStoredWeight(), null);
        validateArticleAmount(article.getStoredVolume(), null);
        validateArticleAmount(article.getUnitFreight(), null);
        if (!fits(article.getSupplierNr(), 255) || !fits(article.getSupplierProductNr(), 255)) {
            throw new IllegalArgumentException("Ett leverantörsfält är för långt.");
        }
        if (article.getSupplierNr() != null) {
            try (var query = connection.prepareStatement("""
                    SELECT COUNT(*) FROM supplier WHERE company_id=(SELECT id FROM company WHERE legacy_id=?)
                    AND number=?
                    """)) {
                query.setInt(1, company);
                query.setString(2, article.getSupplierNr());
                try (var rows = query.executeQuery()) {
                    rows.next();
                    if (rows.getInt(1) != 1) throw new IllegalArgumentException("Leverantören saknas eller är tvetydig.");
                }
            }
        }
        if (productNumberCount(company, number) != 0 || articleReferenced(company, null, number)) {
            throw new IllegalArgumentException("Artikelnumret används redan i registret, dokument eller paket.");
        }
    }

    /** Updates only reviewed base values. Changing stock classification must not reinterpret existing rows. */
    public boolean updateArticle(int company, ProductReview expected, ProductSettings settings) throws SQLException {
        requireArticleTransaction();
        if (!productReviews(company, expected.id()).contains(expected)) return false;
        if (expected.settings().equals(settings)) return true;
        validateArticleSettings(settings, expected.settings());
        if (expected.settings().stockGoods() != settings.stockGoods()) requireUnreferencedArticle(company, expected);
        try (var update = connection.prepareStatement("""
                UPDATE product SET description=?,selling_price=?,purchase_price=?,stock_price=?,stock_goods=?,
                       warehouse_location=?,order_point=?,order_count=?
                WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)
                """)) {
            update.setString(1, settings.description());
            update.setBigDecimal(2, settings.sellingPrice());
            update.setBigDecimal(3, settings.purchasePrice());
            update.setBigDecimal(4, settings.stockPrice());
            update.setBoolean(5, settings.stockGoods());
            update.setString(6, settings.location());
            setNullableInt(update, 7, settings.orderPoint());
            setNullableInt(update, 8, settings.orderCount());
            update.setLong(9, expected.id());
            update.setInt(10, company);
            return update.executeUpdate() == 1;
        }
    }

    /** Deletes only an unambiguous article with no document, stock or package references. */
    public boolean deleteArticle(int company, ProductReview expected) throws SQLException {
        requireArticleTransaction();
        if (!productReviews(company, expected.id()).contains(expected)) return false;
        requireUnreferencedArticle(company, expected);
        for (String child : List.of("product_description", "product_default_account")) {
            try (var delete = connection.prepareStatement("DELETE FROM " + child + " WHERE product_id=?")) {
                delete.setLong(1, expected.id());
                delete.executeUpdate();
            }
        }
        try (var delete = connection.prepareStatement(
                "DELETE FROM product WHERE id=? AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            delete.setLong(1, expected.id());
            delete.setInt(2, company);
            if (delete.executeUpdate() != 1) throw new SQLException("Article not deleted");
        }
        return true;
    }

    private void requireUnreferencedArticle(int company, ProductReview article) throws SQLException {
        if (article.number() == null || article.number().isBlank() || productNumberCount(company, article.number()) != 1) {
            throw new IllegalArgumentException("Artikelnumret saknas eller är inte unikt i företaget.");
        }
        if (articleReferenced(company, article.id(), article.number())) {
            throw new IllegalArgumentException("Artikeln ingår i dokument, lagerhistorik eller paket. "
                    + "Den kan inte tas bort eller byta lagerklassning.");
        }
    }

    private int productNumberCount(int company, String number) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT COUNT(*) FROM product p JOIN company c ON c.id=p.company_id WHERE c.legacy_id=? AND p.number=?
                """)) {
            query.setInt(1, company);
            query.setString(2, number);
            try (var row = query.executeQuery()) {
                row.next();
                return row.getInt(1);
            }
        }
    }

    private boolean articleReferenced(int company, Long articleId, String number) throws SQLException {
        // Both directions matter: a component can also be the only reference to a missing article number.
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM product_component r JOIN product p ON p.id=r.product_id
                JOIN company c ON c.id=p.company_id WHERE c.legacy_id=? AND (r.component_product_number=? OR p.id=?)
                """)) {
            query.setInt(1, company);
            query.setString(2, number);
            query.setObject(3, articleId, java.sql.Types.BIGINT);
            try (var row = query.executeQuery()) {
                if (row.next()) return true;
            }
        }
        for (String rowTable : List.of("customer_invoice_row", "customer_credit_invoice_row", "supplier_invoice_row",
                "supplier_credit_invoice_row", "customer_order_row", "tender_row", "purchase_order_row",
                "periodic_invoice_template_row", "periodic_invoice_instance_row",
                "indelivery_row", "outdelivery_row", "inventory_row")) {
            String parent = rowTable.startsWith("periodic_invoice_") ? "periodic_invoice"
                    : rowTable.substring(0, rowTable.length() - "_row".length());
            String parentKey = switch (parent) {
                case "customer_invoice" -> "invoice_id";
                case "customer_credit_invoice" -> "credit_invoice_id";
                case "customer_order" -> "order_id";
                default -> parent + "_id";
            };
            try (var query = connection.prepareStatement("SELECT 1 FROM " + rowTable + " r JOIN " + parent
                    + " d ON r." + parentKey + "=d.id JOIN company c ON d.company_id=c.id"
                    + " WHERE c.legacy_id=? AND r.product_number=?")) {
                query.setInt(1, company);
                query.setString(2, number);
                try (var row = query.executeQuery()) {
                    if (row.next()) return true;
                }
            }
        }
        return false;
    }

    private void requireArticleTransaction() throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Article register maintenance requires a caller-owned serializable transaction");
        }
    }

    private static void validateArticleSettings(ProductSettings value, ProductSettings before) {
        if (!fits(value.description(), 4096) || !fits(value.location(), 255)) {
            throw new IllegalArgumentException("Beskrivningen får ha högst 4096 tecken och lagerplatsen högst 255.");
        }
        if (value.sellingPrice() == null && (before == null || before.sellingPrice() != null)) {
            throw new IllegalArgumentException("Ange ett försäljningspris (0 om artikeln saknar pris).");
        }
        validateArticleAmount(value.sellingPrice(), before == null ? null : before.sellingPrice());
        validateArticleAmount(value.purchasePrice(), before == null ? null : before.purchasePrice());
        validateArticleAmount(value.stockPrice(), before == null ? null : before.stockPrice());
        if (negativeChange(value.orderPoint(), before == null ? null : before.orderPoint())
                || negativeChange(value.orderCount(), before == null ? null : before.orderCount())) {
            throw new IllegalArgumentException("Beställningspunkt och beställningsantal får inte vara negativa.");
        }
    }

    private static void validateArticleAmount(BigDecimal amount, BigDecimal before) {
        if (amount == null || (before != null && amount.compareTo(before) == 0)) return;
        var exact = amount.stripTrailingZeros();
        if (exact.signum() < 0 || exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) {
            throw new IllegalArgumentException("Priset måste vara positivt eller noll och rymmas utan avrundning.");
        }
    }

    private static boolean negativeChange(Integer number, Integer before) {
        return number != null && number < 0 && !number.equals(before);
    }

    public List<SSProduct> getProducts(int companyLegacyId) throws SQLException {
        Map<String, SSUnit> units = unitsByName();
        Map<Integer, SSProduct> byLegacyId = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT legacy_id,number,description,selling_price,tax_code,warehouse_location,"
                        + "order_point,order_count,purchase_price,stock_price,unit_freight,"
                        + "supplier_number,supplier_product_number,expired,stock_goods,unit_name,"
                        + "weight,volume,project_number,result_unit_number "
                        + "FROM product WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY id")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSProduct product = SSProduct.forPersistence();
                    int legacyId = result.getInt(1);
                    product.setNumber(result.getString(2));
                    product.setDescription(result.getString(3));
                    product.setSellingPrice(result.getBigDecimal(4));
                    String taxCode = result.getString(5);
                    product.setTaxCode(taxCode == null ? null : SSTaxCode.valueOf(taxCode));
                    product.setWarehouseLocation(result.getString(6));
                    product.setOrderpoint(nullableInt(result, 7));
                    product.setOrdercount(nullableInt(result, 8));
                    product.setPurchasePrice(result.getBigDecimal(9));
                    product.setStockPrice(result.getBigDecimal(10));
                    product.setUnitFreight(result.getBigDecimal(11));
                    product.setSupplierNr(result.getString(12));
                    product.setSupplierProductNr(result.getString(13));
                    product.setExpired(result.getBoolean(14));
                    product.setStockProduct(result.getBoolean(15));
                    product.setUnit(units.get(result.getString(16)));
                    product.setWeight(result.getBigDecimal(17));
                    product.setVolume(result.getBigDecimal(18));
                    String projectNumber = result.getString(19);
                    String resultUnitNumber = result.getString(20);
                    byLegacyId.put(legacyId, product);
                    if (projectNumber != null) {
                        product.setProjectNr(projectNumber);
                    }
                    if (resultUnitNumber != null) {
                        product.setResultUnitNr(resultUnitNumber);
                    }
                }
            }
        }
        readProductChildren(companyLegacyId, byLegacyId);
        // Resolve project/result unit object references from their numbers.
        Map<String, SSNewProject> projects = new HashMap<>();
        for (SSNewProject project : getProjects(companyLegacyId)) {
            projects.put(project.getNumber(), project);
        }
        Map<String, SSNewResultUnit> resultUnits = new HashMap<>();
        for (SSNewResultUnit unit : getResultUnits(companyLegacyId)) {
            resultUnits.put(unit.getNumber(), unit);
        }
        for (SSProduct product : byLegacyId.values()) {
            if (product.getProjectNr() != null && projects.containsKey(product.getProjectNr())) {
                product.setProject(projects.get(product.getProjectNr()));
            }
            if (product.getResultUnitNr() != null
                    && resultUnits.containsKey(product.getResultUnitNr())) {
                product.setResultUnit(resultUnits.get(product.getResultUnitNr()));
            }
        }
        return new ArrayList<>(byLegacyId.values());
    }

    public void addProduct(int companyLegacyId, SSProduct product) throws SQLException {
        long id;
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO product (legacy_id,company_id,number,description,selling_price,tax_code,"
                        + "warehouse_location,order_point,order_count,purchase_price,stock_price,"
                        + "unit_freight,supplier_number,supplier_product_number,expired,stock_goods,"
                        + "unit_name,weight,volume,project_number,result_unit_number) "
                        + "SELECT ?,id,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,? "
                        + "FROM company WHERE legacy_id=?", Statement.RETURN_GENERATED_KEYS)) {
            int i = 1;
            statement.setInt(i++, nextLegacyId("product"));
            statement.setString(i++, product.getNumber());
            statement.setString(i++, product.getDescription());
            statement.setBigDecimal(i++, product.getStoredSellingPrice());
            statement.setString(i++, product.getTaxCode() == null
                    ? null : product.getTaxCode().name());
            statement.setString(i++, product.getWarehouseLocation());
            setNullableInt(statement, i++, product.getOrderpoint());
            setNullableInt(statement, i++, product.getOrdercount());
            statement.setBigDecimal(i++, product.getPurchasePrice());
            statement.setBigDecimal(i++, product.getStockPrice());
            statement.setBigDecimal(i++, product.getUnitFreight());
            statement.setString(i++, product.getSupplierNr());
            statement.setString(i++, product.getSupplierProductNr());
            statement.setBoolean(i++, product.isExpired());
            statement.setBoolean(i++, product.isStockProduct());
            statement.setString(i++, product.getUnit() == null ? null : product.getUnit().getName());
            statement.setBigDecimal(i++, product.getStoredWeight());
            statement.setBigDecimal(i++, product.getStoredVolume());
            statement.setString(i++, product.getProjectNr());
            statement.setString(i++, product.getResultUnitNr());
            statement.setInt(i, companyLegacyId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No company with legacy id " + companyLegacyId);
            }
            id = generatedId(statement);
        }
        for (Map.Entry<Locale, String> description : product.getDescriptions().entrySet()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO product_description (product_id,locale_tag,description) "
                            + "VALUES (?,?,?)")) {
                statement.setLong(1, id);
                statement.setString(2, description.getKey().toLanguageTag());
                statement.setString(3, description.getValue());
                statement.executeUpdate();
            }
        }
        for (Map.Entry<SSDefaultAccount, Integer> account
                : product.getStoredDefaultAccounts().entrySet()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO product_default_account (product_id,account_type,account_number) "
                            + "VALUES (?,?,?)")) {
                statement.setLong(1, id);
                statement.setString(2, account.getKey().name());
                setNullableInt(statement, 3, account.getValue());
                statement.executeUpdate();
            }
        }
        int rowNumber = 0;
        for (SSProductRow component : product.getParcelRows()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO product_component (product_id,row_number,"
                            + "component_product_number,description,quantity) VALUES (?,?,?,?,?)")) {
                statement.setLong(1, id);
                statement.setInt(2, rowNumber++);
                statement.setString(3, component.getProductNr());
                statement.setString(4, component.getDescription());
                setNullableInt(statement, 5, component.getQuantity());
                statement.executeUpdate();
            }
        }
    }

    public void deleteProduct(int companyLegacyId, String number) throws SQLException {
        String productId = "SELECT id FROM product WHERE company_id="
                + "(SELECT id FROM company WHERE legacy_id=?) AND number=?";
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM product_description WHERE product_id IN (" + productId + ")")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM product_default_account WHERE product_id IN (" + productId + ")")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM product_component WHERE product_id IN (" + productId + ")")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
        deleteByNumber("product", companyLegacyId, number);
    }

    // ------------------------------------------------------------------ lookups

    /** Reads the shared currency lookup, ordered by code. */
    public List<SSCurrency> getCurrencies() throws SQLException {
        List<SSCurrency> currencies = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT code,description,exchange_rate FROM currency ORDER BY code");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                SSCurrency currency = new SSCurrency();
                currency.setName(result.getString(1));
                currency.setDescription(result.getString(2));
                currency.setExchangeRate(result.getBigDecimal(3));
                currencies.add(currency);
            }
        }
        return currencies;
    }

    /** Reads the shared unit lookup, ordered by name. */
    public List<SSUnit> getUnits() throws SQLException {
        List<SSUnit> units = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name,description FROM unit_definition ORDER BY name");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                units.add(new SSUnit(result.getString(1), result.getString(2)));
            }
        }
        return units;
    }

    /** Reads the shared payment term lookup, ordered by name. */
    public List<SSPaymentTerm> getPaymentTerms() throws SQLException {
        List<SSPaymentTerm> terms = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name,description FROM payment_term ORDER BY name");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                terms.add(new SSPaymentTerm(result.getString(1), result.getString(2)));
            }
        }
        return terms;
    }

    /** Reads the shared delivery term lookup, ordered by name. */
    public List<SSDeliveryTerm> getDeliveryTerms() throws SQLException {
        List<SSDeliveryTerm> terms = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name,description FROM delivery_term ORDER BY name");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                terms.add(new SSDeliveryTerm(result.getString(1), result.getString(2)));
            }
        }
        return terms;
    }

    /** Reads the shared delivery way lookup, ordered by name. */
    public List<SSDeliveryWay> getDeliveryWays() throws SQLException {
        List<SSDeliveryWay> ways = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name,description FROM delivery_way ORDER BY name");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                ways.add(new SSDeliveryWay(result.getString(1), result.getString(2)));
            }
        }
        return ways;
    }

    /** Reads the projects of a company, ordered by number. */
    /** Reconciles company dimensions, retaining keys used elsewhere and guarding other-year vouchers. */
    public void replaceDimensions(int companyLegacyId, int selectedYearLegacyId,
            List<SSNewProject> projects, List<SSNewResultUnit> units) throws SQLException {
        long companyId;
        long yearId;
        try (var query = connection.prepareStatement(
                "SELECT c.id,y.id FROM company c JOIN accounting_year y ON y.company_id=c.id "
                        + "WHERE c.legacy_id=? AND y.legacy_id=?")) {
            query.setInt(1, companyLegacyId);
            query.setInt(2, selectedYearLegacyId);
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) throw new SQLException("Selected SIE company/year does not exist");
                companyId = result.getLong(1);
                yearId = result.getLong(2);
            }
        }
        java.util.Set<String> projectNumbers = new java.util.HashSet<>();
        for (SSNewProject project : projects) {
            if (project.getNumber() == null || !projectNumbers.add(project.getNumber())) {
                throw new SQLException("Duplicate or missing SIE project number");
            }
        }
        java.util.Set<String> unitNumbers = new java.util.HashSet<>();
        for (SSNewResultUnit unit : units) {
            if (unit.getNumber() == null || !unitNumbers.add(unit.getNumber())) {
                throw new SQLException("Duplicate or missing SIE result-unit number");
            }
        }
        removeMissingDimensions("project", "project_number", companyId, yearId, projectNumbers);
        removeMissingDimensions("result_unit", "result_unit_number", companyId, yearId, unitNumbers);
        for (SSNewProject project : projects) {
            try (var update = connection.prepareStatement(
                    "UPDATE project SET name=?,description=?,concluded=?,concluded_on=? WHERE company_id=? AND number=?")) {
                update.setString(1, project.getName());
                update.setString(2, project.getDescription());
                update.setBoolean(3, project.getConcluded());
                update.setObject(4, project.getLocalConcludedDate());
                update.setLong(5, companyId);
                update.setString(6, project.getNumber());
                if (update.executeUpdate() == 0) {
                    try (var insert = connection.prepareStatement(
                            "INSERT INTO project(company_id,number,name,description,concluded,concluded_on) VALUES(?,?,?,?,?,?)")) {
                        insert.setLong(1, companyId);
                        insert.setString(2, project.getNumber());
                        insert.setString(3, project.getName());
                        insert.setString(4, project.getDescription());
                        insert.setBoolean(5, project.getConcluded());
                        insert.setObject(6, project.getLocalConcludedDate());
                        insert.executeUpdate();
                    }
                }
            }
        }
        for (SSNewResultUnit unit : units) {
            try (var update = connection.prepareStatement(
                    "UPDATE result_unit SET name=? WHERE company_id=? AND number=?")) {
                update.setString(1, unit.getName());
                update.setLong(2, companyId);
                update.setString(3, unit.getNumber());
                if (update.executeUpdate() == 0) {
                    try (var insert = connection.prepareStatement(
                            "INSERT INTO result_unit(company_id,number,name) VALUES(?,?,?)")) {
                        insert.setLong(1, companyId);
                        insert.setString(2, unit.getNumber());
                        insert.setString(3, unit.getName());
                        insert.executeUpdate();
                    }
                }
            }
        }
    }

    private void removeMissingDimensions(String table, String rowColumn, long companyId, long selectedYearId,
            java.util.Set<String> retained) throws SQLException {
        List<String> removed = new ArrayList<>();
        try (var query = connection.prepareStatement("SELECT number FROM " + table + " WHERE company_id=?")) {
            query.setLong(1, companyId);
            try (ResultSet result = query.executeQuery()) {
                while (result.next()) if (!retained.contains(result.getString(1))) removed.add(result.getString(1));
            }
        }
        for (String number : removed) {
            try (var query = connection.prepareStatement(
                    "SELECT COUNT(*) FROM voucher_row r JOIN accounting_year y ON y.id=r.accounting_year_id "
                            + "WHERE y.company_id=? AND y.id<>? AND r." + rowColumn + "=?")) {
                query.setLong(1, companyId);
                query.setLong(2, selectedYearId);
                query.setString(3, number);
                try (ResultSet result = query.executeQuery()) {
                    result.next();
                    if (result.getInt(1) != 0) {
                        throw new SQLException("SIE replacement cannot remove " + table + " " + number
                                + " referenced by another accounting year");
                    }
                }
            }
            // Typed foreign keys protect orders/invoices referencing dimensions being removed.
            try (var delete = connection.prepareStatement("DELETE FROM " + table + " WHERE company_id=? AND number=?")) {
                delete.setLong(1, companyId);
                delete.setString(2, number);
                delete.executeUpdate();
            }
        }
    }

    public List<SSNewProject> getProjects(int companyLegacyId) throws SQLException {
        List<SSNewProject> projects = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT p.number,p.name,p.description,p.concluded,p.concluded_on FROM project p "
                        + "WHERE p.company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY p.number")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSNewProject project = new SSNewProject();
                    project.setNumber(result.getString(1));
                    project.setName(result.getString(2));
                    project.setDescription(result.getString(3));
                    project.setConcluded(result.getBoolean(4));
                    java.sql.Date concludedOn = result.getDate(5);
                    if (concludedOn != null) {
                        project.setLocalConcludedDate(concludedOn.toLocalDate());
                    }
                    projects.add(project);
                }
            }
        }
        return projects;
    }

    /** Reads the result units of a company, ordered by number. */
    public List<SSNewResultUnit> getResultUnits(int companyLegacyId) throws SQLException {
        List<SSNewResultUnit> units = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT r.number,r.name,r.description FROM result_unit r "
                        + "WHERE r.company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "ORDER BY r.number")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSNewResultUnit unit = new SSNewResultUnit();
                    unit.setNumber(result.getString(1));
                    unit.setName(result.getString(2));
                    unit.setDescription(result.getString(3));
                    units.add(unit);
                }
            }
        }
        return units;
    }

    // ------------------------------------------------------------------ counters

    /** Returns the current value of a company auto-increment counter, 0 when absent. */
    public int autoIncrementValue(int companyLegacyId, String counter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT counter_value FROM company_auto_increment WHERE counter_name=? "
                        + "AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            statement.setString(1, counter);
            statement.setInt(2, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getInt(1) : 0;
            }
        }
    }

    /** Increments a company auto-increment counter, creating it at 1 when absent. */
    public void bumpAutoIncrement(int companyLegacyId, String counter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE company_auto_increment SET counter_value=counter_value+1 "
                        + "WHERE counter_name=? "
                        + "AND company_id=(SELECT id FROM company WHERE legacy_id=?)")) {
            statement.setString(1, counter);
            statement.setInt(2, companyLegacyId);
            if (statement.executeUpdate() == 1) {
                return;
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO company_auto_increment (company_id,counter_name,counter_value) "
                        + "SELECT id,?,1 FROM company WHERE legacy_id=?")) {
            statement.setString(1, counter);
            statement.setInt(2, companyLegacyId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No company with legacy id " + companyLegacyId);
            }
        }
    }

    // ------------------------------------------------------------------ internals

    private void readProductChildren(int companyLegacyId, Map<Integer, SSProduct> byLegacyId)
            throws SQLException {
        String companyFilter = "JOIN product p ON p.id=d.product_id WHERE p.company_id="
                + "(SELECT id FROM company WHERE legacy_id=?)";
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT p.legacy_id,d.locale_tag,d.description FROM product_description d "
                        + companyFilter + " ORDER BY p.legacy_id,d.locale_tag")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                Map<Integer, Map<Locale, String>> descriptions = new HashMap<>();
                while (result.next()) {
                    descriptions.computeIfAbsent(result.getInt(1), key -> new HashMap<>())
                            .put(Locale.forLanguageTag(result.getString(2)), result.getString(3));
                }
                descriptions.forEach((legacyId, map) -> {
                    SSProduct product = byLegacyId.get(legacyId);
                    if (product != null) {
                        product.setDescriptions(map);
                    }
                });
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT p.legacy_id,d.account_type,d.account_number FROM product_default_account d "
                        + companyFilter + " ORDER BY p.legacy_id,d.account_type")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSProduct product = byLegacyId.get(result.getInt(1));
                    if (product != null) {
                        product.setDefaultAccount(SSDefaultAccount.valueOf(result.getString(2)),
                                nullableInt(result, 3));
                    }
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT p.legacy_id,d.component_product_number,d.description,d.quantity "
                        + "FROM product_component d " + companyFilter
                        + " ORDER BY p.legacy_id,d.row_number")) {
            statement.setInt(1, companyLegacyId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    SSProduct product = byLegacyId.get(result.getInt(1));
                    if (product != null) {
                        SSProductRow component = new SSProductRow();
                        component.setProduct(result.getString(2));
                        component.setDescription(result.getString(3));
                        component.setQuantity(nullableInt(result, 4));
                        product.getParcelRows().add(component);
                    }
                }
            }
        }
    }

    private void insertCustomerAddress(long customerId, int companyLegacyId, String type,
            SSAddress address) throws SQLException {
        if (address == null) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO customer_address (customer_id,company_id,address_type,name,"
                        + "address_line_1,address_line_2,postal_code,city,country) "
                        + "SELECT ?,id,?,?,?,?,?,?,? FROM company WHERE legacy_id=?")) {
            statement.setLong(1, customerId);
            statement.setString(2, type);
            int i = 3;
            statement.setString(i++, address.getName());
            statement.setString(i++, address.getAddress1());
            statement.setString(i++, address.getAddress2());
            statement.setString(i++, address.getZipCode());
            statement.setString(i++, address.getCity());
            statement.setString(i++, address.getCountry());
            statement.setInt(i, companyLegacyId);
            statement.executeUpdate();
        }
    }

    private void deleteCustomerAddresses(int companyLegacyId, String number) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM customer_address WHERE customer_id IN (SELECT id FROM customer "
                        + "WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "AND number=?)")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
    }

    private void insertSupplierAddress(long supplierId, int companyLegacyId, SSAddress address)
            throws SQLException {
        if (address == null) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO supplier_address (supplier_id,company_id,name,address_line_1,"
                        + "address_line_2,postal_code,city,country) "
                        + "SELECT ?,id,?,?,?,?,?,? FROM company WHERE legacy_id=?")) {
            statement.setLong(1, supplierId);
            int i = 2;
            statement.setString(i++, address.getName());
            statement.setString(i++, address.getAddress1());
            statement.setString(i++, address.getAddress2());
            statement.setString(i++, address.getZipCode());
            statement.setString(i++, address.getCity());
            statement.setString(i++, address.getCountry());
            statement.setInt(i, companyLegacyId);
            statement.executeUpdate();
        }
    }

    private void deleteSupplierAddress(int companyLegacyId, String number) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM supplier_address WHERE supplier_id IN (SELECT id FROM supplier "
                        + "WHERE company_id=(SELECT id FROM company WHERE legacy_id=?) "
                        + "AND number=?)")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
    }

    private static SSAddress toAddress(ResultSet result, int offset) throws SQLException {
        SSAddress address = new SSAddress();
        address.setName(result.getString(offset));
        address.setAddress1(result.getString(offset + 1));
        address.setAddress2(result.getString(offset + 2));
        address.setZipCode(result.getString(offset + 3));
        address.setCity(result.getString(offset + 4));
        address.setCountry(result.getString(offset + 5));
        return address;
    }

    private Map<String, SSCurrency> currenciesByCode() throws SQLException {
        Map<String, SSCurrency> currencies = new HashMap<>();
        for (SSCurrency currency : getCurrencies()) {
            currencies.put(currency.getName(), currency);
        }
        return currencies;
    }

    private Map<String, SSUnit> unitsByName() throws SQLException {
        Map<String, SSUnit> units = new HashMap<>();
        for (SSUnit unit : getUnits()) {
            units.put(unit.getName(), unit);
        }
        return units;
    }

    private Map<String, SSPaymentTerm> paymentTermsByName() throws SQLException {
        Map<String, SSPaymentTerm> terms = new HashMap<>();
        for (SSPaymentTerm term : getPaymentTerms()) {
            terms.put(term.getName(), term);
        }
        return terms;
    }

    private Map<String, SSDeliveryTerm> deliveryTermsByName() throws SQLException {
        Map<String, SSDeliveryTerm> terms = new HashMap<>();
        for (SSDeliveryTerm term : getDeliveryTerms()) {
            terms.put(term.getName(), term);
        }
        return terms;
    }

    private Map<String, SSDeliveryWay> deliveryWaysByName() throws SQLException {
        Map<String, SSDeliveryWay> ways = new HashMap<>();
        for (SSDeliveryWay way : getDeliveryWays()) {
            ways.put(way.getName(), way);
        }
        return ways;
    }

    private void deleteByNumber(String table, int companyLegacyId, String number)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM " + table + " WHERE company_id="
                        + "(SELECT id FROM company WHERE legacy_id=?) AND number=?")) {
            statement.setInt(1, companyLegacyId);
            statement.setString(2, number);
            statement.executeUpdate();
        }
    }

    private int nextLegacyId(String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT COALESCE(MAX(legacy_id),0)+1 FROM " + table)) {
            result.next();
            return result.getInt(1);
        }
    }

    private static long generatedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            if (!keys.next()) {
                throw new SQLException("No generated key returned");
            }
            return keys.getLong(1);
        }
    }

    private static Integer nullableInt(ResultSet result, int index) throws SQLException {
        int value = result.getInt(index);
        return result.wasNull() ? null : value;
    }

    private static void setNullableInt(PreparedStatement statement, int index, Integer value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, java.sql.Types.INTEGER);
        } else {
            statement.setInt(index, value);
        }
    }
}
