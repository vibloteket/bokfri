package org.fribok.bookkeeping.dataformat;

import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

/** Writes the accounting core into normalized tables; the caller controls the transaction. */
public final class NormalizedAccountingWriter {
    private final java.time.Clock clock;

    public NormalizedAccountingWriter(java.time.Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Inserts a company with CLI creation settings/default accounts and returns the generated key. */
    public long addCompany(Connection connection, SSNewCompany company) throws SQLException {
        requireSupportedCompanyIdentity(company);
        ensureCompanyLookups(connection, company);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO company (legacy_id,name,corporate_id,vat_number,"
                        + "tax_rate_1,tax_rate_2,tax_rate_3,rounding_off,currency_code,phone,email,"
                        + "contact_person,bank_account_number,logotype_path,vat_period,delay_interest,"
                        + "reminder_fee,standard_unit_name,payment_term_name) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, company.getId());
            statement.setString(2, company.getName());
            statement.setString(3, company.getCorporateID());
            statement.setString(4, company.getVATNumber());
            statement.setBigDecimal(5, company.getTaxRate1());
            statement.setBigDecimal(6, company.getTaxRate2());
            statement.setBigDecimal(7, company.getTaxRate3());
            statement.setBoolean(8, company.isRoundingOff());
            statement.setString(9, company.getCurrency() == null ? null : company.getCurrency().getName());
            statement.setString(10, company.getPhone());
            statement.setString(11, company.getEMail());
            statement.setString(12, company.getContactPerson());
            statement.setString(13, company.getBankGiroNumber());
            statement.setString(14, company.getLogotype());
            statement.setObject(15, company.getVatPeriod());
            statement.setBigDecimal(16, company.getDelayInterest());
            statement.setBigDecimal(17, company.getReminderfee());
            statement.setString(18, company.getStandardUnit() == null ? null : company.getStandardUnit().getName());
            statement.setString(19, company.getPaymentTerm() == null ? null : company.getPaymentTerm().getName());
            statement.executeUpdate();
            long id = generatedKey(statement);
            for (var entry : company.getDefaultAccounts().entrySet()) {
                try (var defaults = connection.prepareStatement("INSERT INTO company_default_account "
                        + "(company_id,account_type,account_number) VALUES (?,?,?)")) {
                    defaults.setLong(1, id);
                    defaults.setString(2, entry.getKey().name());
                    defaults.setObject(3, entry.getValue());
                    defaults.executeUpdate();
                }
            }
            return id;
        }
    }

    // The normalized-format project is paused. Fail before writing rather than silently
    // discarding identity metadata that its current schema cannot represent.
    static void requireSupportedCompanyIdentity(SSNewCompany company) throws SQLException {
        if (company.getLegalForm() != null || company.getDeclarationType() != null
                || company.isUsingRecommendedDeclarationType() || !company.getSruReportChoices().isEmpty()) {
            throw new SQLException("Company identity/report metadata is not supported by the paused normalized format");
        }
    }

    private static void ensureCompanyLookups(Connection connection, SSNewCompany company) throws SQLException {
        if (company.getCurrency() != null) {
            var currency = company.getCurrency();
            try (var insert = connection.prepareStatement("INSERT INTO currency (code,description,exchange_rate) "
                    + "SELECT ?,?,? FROM (VALUES(0)) WHERE NOT EXISTS (SELECT 1 FROM currency WHERE code=?)")) {
                insert.setString(1, currency.getName());
                insert.setString(2, currency.getDescription());
                insert.setBigDecimal(3, currency.getExchangeRate());
                insert.setString(4, currency.getName());
                insert.executeUpdate();
            }
        }
        if (company.getStandardUnit() != null) {
            ensureNamedLookup(connection, "unit_definition", company.getStandardUnit().getName(),
                    company.getStandardUnit().getDescription());
        }
        if (company.getPaymentTerm() != null) {
            ensureNamedLookup(connection, "payment_term", company.getPaymentTerm().getName(),
                    company.getPaymentTerm().getDescription());
        }
    }

    private static void ensureNamedLookup(Connection connection, String table, String name, String description)
            throws SQLException {
        try (var insert = connection.prepareStatement("INSERT INTO " + table + " (name,description) "
                + "SELECT ?,? FROM (VALUES(0)) WHERE NOT EXISTS (SELECT 1 FROM " + table + " WHERE name=?)")) {
            insert.setString(1, name);
            insert.setString(2, description);
            insert.setString(3, name);
            insert.executeUpdate();
        }
    }

    /** Updates the company identified by its legacy id. */
    public void updateCompany(Connection connection, SSNewCompany company) throws SQLException {
        requireSupportedCompanyIdentity(company);
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE company SET name=?,corporate_id=?,vat_number=?,"
                        + "tax_rate_1=?,tax_rate_2=?,tax_rate_3=?,rounding_off=? WHERE legacy_id=?")) {
            statement.setString(1, company.getName());
            statement.setString(2, company.getCorporateID());
            statement.setString(3, company.getVATNumber());
            statement.setBigDecimal(4, company.getTaxRate1());
            statement.setBigDecimal(5, company.getTaxRate2());
            statement.setBigDecimal(6, company.getTaxRate3());
            statement.setBoolean(7, company.isRoundingOff());
            statement.setInt(8, company.getId());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No company with legacy id " + company.getId());
            }
        }
    }

    /** Deletes the company and everything beneath it in dependency order. */
    public void deleteCompany(Connection connection, int companyLegacyId) throws SQLException {
        long companyId = companyId(connection, companyLegacyId);
        NormalizedPostingPeriods.requireNoLock(connection, companyId);
        NormalizedCompanyDeletion.deleteDocumentsAndRegisters(connection, companyId);
        deleteWhere(connection,
                "DELETE FROM voucher_row WHERE voucher_id IN "
                        + "(SELECT v.id FROM voucher v JOIN accounting_year y ON y.id=v.accounting_year_id "
                        + "WHERE y.company_id=?)", companyId);
        deleteWhere(connection,
                "DELETE FROM voucher WHERE accounting_year_id IN "
                        + "(SELECT id FROM accounting_year WHERE company_id=?)", companyId);
        deleteWhere(connection,
                "DELETE FROM budget_entry WHERE accounting_year_id IN "
                        + "(SELECT id FROM accounting_year WHERE company_id=?)", companyId);
        deleteWhere(connection,
                "DELETE FROM opening_balance WHERE accounting_year_id IN "
                        + "(SELECT id FROM accounting_year WHERE company_id=?)", companyId);
        deleteWhere(connection,
                "DELETE FROM account WHERE accounting_year_id IN "
                        + "(SELECT id FROM accounting_year WHERE company_id=?)", companyId);
        deleteWhere(connection,
                "DELETE FROM account_plan WHERE accounting_year_id IN "
                        + "(SELECT id FROM accounting_year WHERE company_id=?)", companyId);
        deleteWhere(connection, "DELETE FROM accounting_year WHERE company_id=?", companyId);
        NormalizedCompanyDeletion.deleteDimensions(connection, companyId);
        deleteWhere(connection, "DELETE FROM company_address WHERE company_id=?", companyId);
        deleteWhere(connection, "DELETE FROM company_standard_text WHERE company_id=?", companyId);
        deleteWhere(connection, "DELETE FROM company_default_account WHERE company_id=?", companyId);
        deleteWhere(connection, "DELETE FROM company_auto_increment WHERE company_id=?", companyId);
        deleteWhere(connection, "DELETE FROM company WHERE id=?", companyId, true);
    }

    private static void deleteWhere(Connection connection, String sql, long id)
            throws SQLException {
        deleteWhere(connection, sql, id, false);
    }

    private static void deleteWhere(Connection connection, String sql, long id, boolean required)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            int deleted = statement.executeUpdate();
            if (required && deleted != 1) {
                throw new SQLException("Expected to delete one row, got " + deleted);
            }
        }
    }

    /** Inserts an accounting year with its plan and accounts; returns the generated key. */
    public long addAccountingYear(Connection connection, int companyLegacyId,
                                  SSNewAccountingYear year) throws SQLException {
        long companyId = companyId(connection, companyLegacyId);
        long yearId;
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO accounting_year (legacy_id,company_id,starts_on,ends_on) VALUES (?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, year.getId());
            statement.setLong(2, companyId);
            statement.setObject(3, year.getLocalFrom());
            statement.setObject(4, year.getLocalTo());
            statement.executeUpdate();
            yearId = generatedKey(statement);
        }
        SSAccountPlan plan = year.getAccountPlan();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO account_plan (accounting_year_id,legacy_id,name,base_name,"
                        + "assessment_year,plan_type) VALUES (?,?,?,?,?,?)")) {
            statement.setLong(1, yearId);
            if (plan.getId() == null) statement.setNull(2, java.sql.Types.INTEGER);
            else statement.setInt(2, plan.getId());
            statement.setString(3, plan.getName());
            statement.setString(4, plan.getBaseName());
            statement.setString(5, plan.getAssessementYear());
            statement.setString(6, plan.getType() == null ? null : plan.getType().getName());
            statement.executeUpdate();
        }
        for (SSAccount account : plan.getAccounts()) {
            addAccount(connection, yearId, account);
        }
        return yearId;
    }

    /** Inserts an account into the year identified by its generated key. */
    public void addAccount(Connection connection, long yearGeneratedId, SSAccount account)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO account (accounting_year_id,number,description,sru_code,vat_code,"
                        + "report_code,active,project_required,result_unit_required) "
                        + "VALUES (?,?,?,?,?,?,?,?,?)")) {
            statement.setLong(1, yearGeneratedId);
            statement.setInt(2, account.getNumber());
            statement.setString(3, account.getDescription());
            statement.setString(4, account.getSRUCode());
            statement.setString(5, account.getVATCode());
            statement.setString(6, account.getReportCode());
            statement.setBoolean(7, account.isActive());
            statement.setBoolean(8, account.isProjectRequired());
            statement.setBoolean(9, account.isResultUnitRequired());
            statement.executeUpdate();
        }
    }

    /** Replaces only the selected year's accounting graph, retaining its identity and company. */
    public void replaceAccountingYear(Connection connection, SSNewAccountingYear year) throws SQLException {
        long yearId = yearId(connection, year.getId());
        try (var query = connection.prepareStatement("""
                SELECT y.starts_on, MIN(v.voucher_date), COUNT(v.id), COUNT(v.voucher_date)
                FROM accounting_year y LEFT JOIN voucher v ON v.accounting_year_id=y.id
                WHERE y.id=? GROUP BY y.starts_on
                """)) {
            query.setLong(1, yearId);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Accounting year not found");
                var from = rows.getObject(1, java.time.LocalDate.class);
                var earliest = rows.getLong(3) == 0 ? from : rows.getObject(2, java.time.LocalDate.class);
                if (rows.getLong(3) != rows.getLong(4)) earliest = null;
                NormalizedPostingPeriods.requireOpen(connection, yearId, from, earliest, year.getLocalFrom());
            }
        }
        requireNoPaymentJournalLinks(connection, "accounting_year_id", yearId);
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM voucher WHERE accounting_year_id=?
                AND (corrects_voucher_id IS NOT NULL OR corrected_by_voucher_id IS NOT NULL)
                FETCH FIRST 1 ROWS ONLY
                """)) {
            query.setLong(1, yearId);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new SQLException("Cannot replace an accounting year containing linked corrections");
            }
        }
        for (String table : List.of("voucher_row", "voucher", "budget_entry", "opening_balance", "account")) {
            try (var delete = connection.prepareStatement("DELETE FROM " + table + " WHERE accounting_year_id=?")) {
                delete.setLong(1, yearId);
                delete.executeUpdate();
            }
        }
        try (var update = connection.prepareStatement(
                "UPDATE accounting_year SET starts_on=?,ends_on=? WHERE id=?")) {
            update.setObject(1, year.getLocalFrom());
            update.setObject(2, year.getLocalTo());
            update.setLong(3, yearId);
            update.executeUpdate();
        }
        SSAccountPlan plan = year.getAccountPlan();
        try (var update = connection.prepareStatement(
                "UPDATE account_plan SET name=?,base_name=?,assessment_year=?,plan_type=? WHERE accounting_year_id=?")) {
            update.setString(1, plan.getName());
            update.setString(2, plan.getBaseName());
            update.setString(3, plan.getAssessementYear());
            update.setString(4, plan.getType() == null ? null : plan.getType().getName());
            update.setLong(5, yearId);
            if (update.executeUpdate() != 1) throw new SQLException("Selected year has no account plan");
        }
        for (SSAccount account : plan.getAccounts()) addAccount(connection, yearId, account);
        Map<Integer, BigDecimal> balances = new java.util.LinkedHashMap<>();
        year.getInBalance().forEach((account, amount) -> balances.put(account.getNumber(), amount));
        replaceOpeningBalances(connection, year.getId(), balances);
        try (var insert = connection.prepareStatement(
                "INSERT INTO budget_entry(accounting_year_id,account_id,period_start,period_end,amount) VALUES(?,?,?,?,?)")) {
            for (var month : year.getBudget().getBudget().entrySet()) {
                for (var amount : month.getValue().entrySet()) {
                    insert.setLong(1, yearId);
                    insert.setLong(2, accountId(connection, yearId, amount.getKey().getNumber()));
                    insert.setObject(3, month.getKey().getLocalFrom());
                    insert.setObject(4, month.getKey().getLocalTo());
                    insert.setBigDecimal(5, amount.getValue());
                    insert.executeUpdate();
                }
            }
        }
        for (SSVoucher voucher : year.getVouchers()) addVoucher(connection, year.getId(), voucher);
    }

    /** Inserts a voucher with its ordered rows into the year; returns the generated key. */
    public long addVoucher(Connection connection, int yearLegacyId, SSVoucher voucher)
            throws SQLException {
        long yearId = yearId(connection, yearLegacyId);
        NormalizedPostingPeriods.requireOpen(connection, yearId, voucher.getLocalDate());
        NormalizedPostingPeriods.requireUnsettled(connection, yearId, voucher.getLocalDate());
        long voucherId;
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO voucher (accounting_year_id,number,voucher_date,description) "
                        + "VALUES (?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, yearId);
            statement.setInt(2, voucher.getNumber());
            statement.setObject(3, voucher.getLocalDate());
            statement.setString(4, voucher.getDescription());
            statement.executeUpdate();
            voucherId = generatedKey(statement);
        }
        int rowNumber = 0;
        for (SSVoucherRow row : voucher.getRows()) {
            addVoucherRow(connection, voucherId, yearId, rowNumber++, row);
        }
        return voucherId;
    }

    private void addVoucherRow(Connection connection, long voucherId, long yearId, int rowNumber,
                               SSVoucherRow row) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO voucher_row (voucher_id,accounting_year_id,row_number,account_id,"
                        + "project_number,result_unit_number,debit,credit,edited_at,edited_signature,"
                        + "crossed,added) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)")) {
            statement.setLong(1, voucherId);
            statement.setLong(2, yearId);
            statement.setInt(3, rowNumber);
            if (row.getAccountNr() == null) {
                statement.setNull(4, java.sql.Types.BIGINT);
            } else {
                statement.setLong(4, accountId(connection, yearId, row.getAccountNr()));
            }
            statement.setString(5, row.getProjectNr());
            statement.setString(6, row.getResultUnitNr());
            statement.setBigDecimal(7, row.getDebet());
            statement.setBigDecimal(8, row.getCredit());
            java.time.LocalDateTime edited = row.getLocalEditedDate();
            statement.setObject(9, edited == null ? null
                    : OffsetDateTime.ofInstant(LegacySwedishTimeResolver.resolve(edited).instant(),
                            ZoneOffset.UTC));
            statement.setString(10, row.getEditedSignature());
            statement.setBoolean(11, row.isCrossed());
            statement.setBoolean(12, row.isAdded());
            statement.executeUpdate();
        }
    }

    /** Updates a voucher's header and replaces its rows. */
    public void updateVoucher(Connection connection, int yearLegacyId, SSVoucher voucher)
            throws SQLException {
        long yearId = yearId(connection, yearLegacyId);
        long voucherId = voucherId(connection, yearId, voucher.getNumber());
        var originalDate = voucherDate(connection, voucherId);
        NormalizedPostingPeriods.requireOpen(connection, yearId, originalDate, voucher.getLocalDate());
        NormalizedPostingPeriods.requireUnsettled(connection, yearId, originalDate, voucher.getLocalDate());
        requireNoVatSettlement(connection, voucherId);
        requireNoPaymentJournalLinks(connection, "voucher_id", voucherId);
        requireNoCorrectionLinks(connection, voucherId);
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE voucher SET voucher_date=?,description=? WHERE id=?")) {
            statement.setObject(1, voucher.getLocalDate());
            statement.setString(2, voucher.getDescription());
            statement.setLong(3, voucherId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM voucher_row WHERE voucher_id=?")) {
            statement.setLong(1, voucherId);
            statement.executeUpdate();
        }
        int rowNumber = 0;
        for (SSVoucherRow row : voucher.getRows()) {
            addVoucherRow(connection, voucherId, yearId, rowNumber++, row);
        }
    }

    /** Deletes the voucher identified by year and number, including its rows. */
    public void deleteVoucher(Connection connection, int yearLegacyId, int number)
            throws SQLException {
        long yearId = yearId(connection, yearLegacyId);
        long voucherId = voucherId(connection, yearId, number);
        var originalDate = voucherDate(connection, voucherId);
        NormalizedPostingPeriods.requireOpen(connection, yearId, originalDate);
        NormalizedPostingPeriods.requireUnsettled(connection, yearId, originalDate);
        requireNoVatSettlement(connection, voucherId);
        requireNoPaymentJournalLinks(connection, "voucher_id", voucherId);
        requireNoCorrectionLinks(connection, voucherId);
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM voucher_row WHERE voucher_id=?")) {
            statement.setLong(1, voucherId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM voucher WHERE id=?")) {
            statement.setLong(1, voucherId);
            statement.executeUpdate();
        }
    }

    private static void requireNoCorrectionLinks(Connection connection, long voucherId) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT 1 FROM voucher WHERE (id=? AND (corrects_voucher_id IS NOT NULL
                    OR corrected_by_voucher_id IS NOT NULL)) OR corrects_voucher_id=? OR corrected_by_voucher_id=?
                FETCH FIRST 1 ROWS ONLY
                """)) {
            for (int i = 1; i <= 3; i++) query.setLong(i, voucherId);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new SQLException("Linked correction vouchers cannot be edited or deleted");
            }
        }
    }

    /** A settlement voucher can neither be edited nor reversed as a standalone voucher. */
    public static void requireNoVatSettlement(Connection connection, long voucherId) throws SQLException {
        try (var tables = connection.getMetaData().getTables(null, "PUBLIC", "VAT_SETTLEMENT_POSTING", null)) {
            if (!tables.next()) return;
        }
        try (var query = connection.prepareStatement("SELECT 1 FROM vat_settlement_posting WHERE voucher_id=?")) {
            query.setLong(1, voucherId);
            try (var rows = query.executeQuery()) {
                if (rows.next()) throw new SQLException("Voucher belongs to a posted VAT settlement");
            }
        }
    }

    /** Refuses destructive generic voucher operations on linked payment journals. */
    public static void requireNoPaymentJournalLinks(Connection connection, String scope, long id) throws SQLException {
        if (!scope.equals("voucher_id") && !scope.equals("accounting_year_id")) throw new IllegalArgumentException("Invalid journal scope");
        for (String table : List.of("INPAYMENT_JOURNAL_LINK", "OUTPAYMENT_JOURNAL_LINK")) {
            try (var tables = connection.getMetaData().getTables(null, "PUBLIC", table, null)) {
                if (!tables.next()) continue;
            }
            try (var query = connection.prepareStatement("SELECT 1 FROM " + table + " WHERE " + scope + "=? FETCH FIRST 1 ROWS ONLY")) {
                query.setLong(1, id);
                try (var rows = query.executeQuery()) {
                    if (rows.next()) throw new SQLException("Payment-journal voucher requires payment-specific correction");
                }
            }
        }
    }

    /** Replaces the opening balances of the year with the given account-number keyed values. */
    public void replaceOpeningBalances(Connection connection, int yearLegacyId,
                                       java.util.Map<Integer, java.math.BigDecimal> balances)
            throws SQLException {
        long yearId = yearId(connection, yearLegacyId);
        try (var query = connection.prepareStatement("SELECT starts_on FROM accounting_year WHERE id=?")) {
            query.setLong(1, yearId);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Accounting year not found");
                NormalizedPostingPeriods.requireOpen(connection, yearId, rows.getObject(1, java.time.LocalDate.class));
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM opening_balance WHERE accounting_year_id=?")) {
            statement.setLong(1, yearId);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO opening_balance (accounting_year_id,account_id,amount) "
                        + "VALUES (?,?,?)")) {
            for (var entry : balances.entrySet()) {
                statement.setLong(1, yearId);
                statement.setLong(2, accountId(connection, yearId, entry.getKey()));
                statement.setBigDecimal(3, entry.getValue());
                statement.executeUpdate();
            }
        }
    }

    /**
     * Upserts a voucher template with its ordered rows, keyed by company and description
     * (the legacy template name), mirroring SSDB.addVoucherTemplate.
     */
    public void addVoucherTemplate(Connection connection, int companyLegacyId,
                                   se.swedsoft.bookkeeping.data.SSVoucherTemplate template)
            throws SQLException {
        long companyId = companyId(connection, companyLegacyId);
        String name = template.getDescription();
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM voucher_template_row WHERE company_id=? AND template_name=?")) {
            statement.setLong(1, companyId);
            statement.setString(2, name);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM voucher_template WHERE company_id=? AND name=?")) {
            statement.setLong(1, companyId);
            statement.setString(2, name);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO voucher_template (company_id,name,description,modified_at) "
                        + "VALUES (?,?,?,?)")) {
            statement.setLong(1, companyId);
            statement.setString(2, name);
            statement.setString(3, template.getDescription());
            java.time.LocalDateTime modified = template.getLocalDateTime();
            statement.setObject(4, modified == null ? null
                    : OffsetDateTime.ofInstant(LegacySwedishTimeResolver.resolve(modified).instant(),
                            ZoneOffset.UTC));
            statement.executeUpdate();
        }
        int rowNumber = 0;
        for (se.swedsoft.bookkeeping.data.SSVoucherTemplate.SSVoucherTemplateRow row
                : template.getRows()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO voucher_template_row (company_id,template_name,row_number,"
                            + "account_number,debit) VALUES (?,?,?,?,?)")) {
                statement.setLong(1, companyId);
                statement.setString(2, name);
                statement.setInt(3, rowNumber++);
                if (row.getAccountNr() == null) {
                    statement.setNull(4, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(4, row.getAccountNr());
                }
                statement.setBoolean(5, row.getDebet() != null);
                statement.executeUpdate();
            }
        }
    }

    private long accountId(Connection connection, long yearId, int accountNumber) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM account WHERE accounting_year_id=? AND number=?")) {
            statement.setLong(1, yearId);
            statement.setInt(2, accountNumber);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("No account " + accountNumber + " in year id " + yearId);
                }
                return result.getLong(1);
            }
        }
    }

    private long companyId(Connection connection, int legacyId) throws SQLException {
        return requireId(connection, "company", legacyId);
    }

    private long yearId(Connection connection, int legacyId) throws SQLException {
        return requireId(connection, "accounting_year", legacyId);
    }

    private java.time.LocalDate voucherDate(Connection connection, long id) throws SQLException {
        try (var query = connection.prepareStatement("SELECT voucher_date FROM voucher WHERE id=?")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new SQLException("Voucher not found");
                return rows.getObject(1, java.time.LocalDate.class);
            }
        }
    }

    private long voucherId(Connection connection, long yearId, int number) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM voucher WHERE accounting_year_id=? AND number=?")) {
            statement.setLong(1, yearId);
            statement.setInt(2, number);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("No voucher " + number + " in year id " + yearId);
                }
                return result.getLong(1);
            }
        }
    }

    private static long requireId(Connection connection, String table, int legacyId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM " + table + " WHERE legacy_id=?")) {
            statement.setInt(1, legacyId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("No " + table + " with legacy id " + legacyId);
                }
                return result.getLong(1);
            }
        }
    }

    private static long generatedKey(PreparedStatement statement) throws SQLException {
        try (ResultSet result = statement.getGeneratedKeys()) {
            if (!result.next()) throw new SQLException("Missing generated key");
            return result.getLong(1);
        }
    }
}
