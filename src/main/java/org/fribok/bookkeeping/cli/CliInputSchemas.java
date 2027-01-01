package org.fribok.bookkeeping.cli;

import static org.fribok.bookkeeping.cli.CliCommandTree.command;


/** Schema subcommands for all JSON input contracts exposed by the CLI. */
final class CliInputSchemas {
    private CliInputSchemas() {}

    static final class Company extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated company input JSON Schema",
                    Company::new, Company::bindArguments);
        }
         Company() { super("company", CompanyInput.class); } }

    static final class Year extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated accounting-year input JSON Schema",
                    Year::new, Year::bindArguments);
        }
         Year() { super("year", AccountingYearInput.class); } }

    static final class OpeningBalance extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated opening-balance input JSON Schema",
                    OpeningBalance::new, OpeningBalance::bindArguments);
        }

        OpeningBalance() { super("opening-balance", OpeningBalanceInput.class); }
    }

    static final class Customer extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated customer input JSON Schema",
                    Customer::new, Customer::bindArguments);
        }
         Customer() { super("customer", CustomerInput.class); } }

    static final class Product extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated product input JSON Schema",
                    Product::new, Product::bindArguments);
        }
         Product() { super("product", ProductInput.class); } }

    static final class Supplier extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated supplier input JSON Schema",
                    Supplier::new, Supplier::bindArguments);
        }
         Supplier() { super("supplier", SupplierInput.class); } }

    static final class SupplierInvoice extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated supplier-invoice input JSON Schema",
                    SupplierInvoice::new, SupplierInvoice::bindArguments);
        }

        SupplierInvoice() { super("supplier-invoice", SupplierInvoiceInput.class); }
    }

    static final class SupplierCreditInvoice extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated supplier-credit input JSON Schema",
                    SupplierCreditInvoice::new, SupplierCreditInvoice::bindArguments);
        }

        SupplierCreditInvoice() { super("supplier-credit-invoice", SupplierCreditInvoiceInput.class); }
    }

    static final class Invoice extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated invoice input JSON Schema",
                    Invoice::new, Invoice::bindArguments);
        }
         Invoice() { super("invoice", InvoiceInput.class); } }

    static final class CreditInvoice extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated credit-invoice input JSON Schema",
                    CreditInvoice::new, CreditInvoice::bindArguments);
        }

        CreditInvoice() { super("credit-invoice", CreditInvoiceInput.class); }
    }

    static final class Inpayment extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated inpayment input JSON Schema",
                    Inpayment::new, Inpayment::bindArguments);
        }
         Inpayment() { super("inpayment", InpaymentInput.class); } }

    static final class Outpayment extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated outpayment input JSON Schema",
                    Outpayment::new, Outpayment::bindArguments);
        }
         Outpayment() { super("outpayment", OutpaymentInput.class); } }

    static final class Voucher extends JsonSchemaCommand {
        static CliCommandTree.Definition<?> definition() {
            return command("schema", "Print the generated voucher input JSON Schema",
                    Voucher::new, Voucher::bindArguments);
        }
         Voucher() { super("voucher", VoucherInput.class); } }
}
