package org.fribok.bookkeeping.dataformat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Address;
import org.fribok.bookkeeping.dataformat.NormalizedCustomerProfileStore.Details;
import org.fribok.bookkeeping.service.spreadsheet.CustomerSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.ProductSpreadsheetService;
import org.fribok.bookkeeping.service.spreadsheet.SpreadsheetRow;

import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSUnit;

/** Prepares and revalidates company-scoped workbook writes in caller-owned transactions. */
public final class NormalizedRegisterSpreadsheet {
    public enum Register { CUSTOMERS, ARTICLES }

    /** Detached display data. Imported values are not exposed to the UI. */
    public record Row(int line, String number, String label, String error) {}

    private record Settings(BigDecimal vat1, BigDecimal vat2, BigDecimal vat3,
            Integer sales, Integer purchases, List<Unit> units) {}
    private record Unit(String name, String description) {}

    /** Parsed values and original validation; deliberately opaque to callers. */
    public static final class Review {
        private final Register register;
        private final List<Row> rows;
        private final List<Change> changes;
        private final Settings settings;

        private Review(Register register, List<Row> rows, List<Change> changes, Settings settings) {
            this.register = register;
            this.rows = List.copyOf(rows);
            this.changes = List.copyOf(changes);
            this.settings = settings;
        }

        public List<Row> rows() { return rows; }
    }

    private interface Change {
        void run(NormalizedRegisterSpreadsheet target, boolean write) throws SQLException;
    }

    private final Connection connection;
    private final int company;
    private final NormalizedCustomerProfileStore profiles;
    private final NormalizedRegisterStore registers;

    public NormalizedRegisterSpreadsheet(Connection connection, int company) {
        this.connection = connection;
        this.company = company;
        profiles = new NormalizedCustomerProfileStore(connection, company);
        registers = new NormalizedRegisterStore(connection);
    }

    /** Reads and validates the workbook without writing any data. */
    public Review preview(Register register, Path input) throws IOException, SQLException {
        if (register == Register.CUSTOMERS) {
            return previewCustomers(new CustomerSpreadsheetService().readForNormalizedImport(input));
        }
        return previewArticles(input, false).review();
    }

    public record ArticleWorkbook(Review review, int duplicateCount) {}

    public ArticleWorkbook previewArticles(Path input, boolean skipExisting) throws IOException, SQLException {
        var selected = selectedCompany();
        var units = registers.getUnits();
        var rows = new ProductSpreadsheetService().readForNormalizedImport(input, selected, units);
        var additions = rows;
        if (skipExisting) {
            var existing = registers.getProducts(company).stream().map(se.swedsoft.bookkeeping.data.SSProduct::getNumber)
                    .collect(java.util.stream.Collectors.toSet());
            additions = rows.stream().filter(row -> row.error() != null || !existing.contains(row.number())).toList();
        }
        var review = review(Register.ARTICLES, additions,
                settings(selected, units), article -> (target, write) -> {
                    if (write) target.registers.addProduct(target.company, article);
                    else target.registers.validateImportedArticle(target.company, article);
                });
        return new ArticleWorkbook(review, rows.size() - additions.size());
    }

    public Review previewCustomers(List<SpreadsheetRow<SSCustomer>> rows) throws SQLException {
        return review(Register.CUSTOMERS, rows, null, customer -> {
            var values = details(customer);
            return (target, write) -> {
                if (write) target.profiles.create(values);
                else target.profiles.validateNew(values);
            };
        });
    }

    private <T> Review review(Register register, List<SpreadsheetRow<T>> input, Settings settings,
            Function<T, Change> prepare) throws SQLException {
        var seen = new HashSet<String>();
        var rows = new ArrayList<Row>();
        var changes = new ArrayList<Change>();
        for (var entry : input) {
            String error = entry.error();
            boolean duplicate = !entry.number().isBlank() && !seen.add(entry.number());
            if (error == null && duplicate) error = "Numret förekommer flera gånger i filen.";
            if (error == null) {
                var change = prepare.apply(entry.value());
                try {
                    change.run(this, false);
                    changes.add(change);
                } catch (IllegalArgumentException invalid) {
                    error = invalid.getMessage();
                }
            }
            rows.add(new Row(entry.line(), entry.number(), entry.label(), error));
        }
        return new Review(register, rows, changes, settings);
    }

    /** Rechecks the entire review before inserting anything; the owner commits or rolls back. */
    public int apply(Review review) throws SQLException {
        if (connection.getAutoCommit() || connection.getTransactionIsolation() != Connection.TRANSACTION_SERIALIZABLE) {
            throw new SQLException("Register import requires a caller-owned serializable transaction");
        }
        if (review.changes.isEmpty() || review.changes.size() != review.rows.size()) {
            throw new IllegalArgumentException("Rätta alla fel i arbetsboken och granska den igen.");
        }
        if (review.register == Register.ARTICLES && !review.settings.equals(settings(selectedCompany(), registers.getUnits()))) {
            throw new IllegalArgumentException("Företagets artikelinställningar har ändrats. Granska importen igen.");
        }
        for (var change : review.changes) change.run(this, false);
        for (var change : review.changes) change.run(this, true);
        return review.changes.size();
    }

    /** Exports this company's register to a new XLSX file. No database rows are changed. */
    public Path export(Register register, Path output) throws IOException, SQLException {
        if (register == Register.CUSTOMERS) {
            return new CustomerSpreadsheetService().write(registers.getCustomers(company), output, false);
        }
        var products = registers.getProducts(company);
        var stock = new NormalizedStockStore(connection).read(company, products);
        return new ProductSpreadsheetService().writeNormalized(products, stock, selectedCompany(), output);
    }

    private SSNewCompany selectedCompany() throws SQLException {
        return new NormalizedAccountingReader().companies(connection).stream()
                .filter(row -> row.getId() == company).findFirst()
                .orElseThrow(() -> new SQLException("Selected company does not exist"));
    }

    private static Settings settings(SSNewCompany company, List<SSUnit> units) {
        var accounts = company.getDefaultAccounts();
        return new Settings(company.getTaxRate1(), company.getTaxRate2(), company.getTaxRate3(),
                accounts.get(SSDefaultAccount.Sales), accounts.get(SSDefaultAccount.Purchases),
                units.stream().map(unit -> new Unit(unit.getName(), unit.getDescription())).toList());
    }

    private static Details details(SSCustomer customer) {
        return new Details(customer.getNumber(), customer.getName(), customer.getEMail(), customer.getPhone1(),
                customer.getPhone2(), customer.getTelefax(), customer.getRegistrationNumber(), null,
                customer.getYourContactPerson(), null, customer.getBankgiro(), customer.getPlusgiro(), null, null,
                false, false, false, false, null, null, null, null, null, null, null,
                address(customer.getInvoiceAddress()), address(customer.getDeliveryAddress()));
    }

    private static Address address(SSAddress address) {
        return new Address(address.getName(), address.getAddress1(), address.getAddress2(),
                address.getZipCode(), address.getCity(), address.getCountry());
    }
}
