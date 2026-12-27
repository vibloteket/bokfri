package org.fribok.bookkeeping.service.invoice;

import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests for UI-independent customer invoice validation. */
class InvoiceValidatorTest {
    @Test
    void acceptsMinimalProductLikeInvoice() {
        SSInvoice invoice = validInvoice();

        InvoiceValidationResult result = InvoiceValidator.validate(invoice);

        assertThat(result.valid()).isTrue();
        assertThat(result.issues()).isEmpty();
    }

    @Test
    void reportsRequiredHeaderAndRowFields() {
        SSInvoice invoice = new SSInvoice();
        invoice.setLocalDate(null);
        invoice.setLocalDueDate(null);
        invoice.setRows(List.of(new SSSaleRow()));

        InvoiceValidationResult result = InvoiceValidator.validate(invoice);

        assertThat(result.issues()).extracting(InvoiceValidationIssue::code)
                .contains("INVOICE_CUSTOMER_REQUIRED", "INVOICE_DATE_REQUIRED",
                        "INVOICE_DUE_DATE_REQUIRED", "INVOICE_ROW_DESCRIPTION_REQUIRED",
                        "INVOICE_ROW_QUANTITY_INVALID", "INVOICE_ROW_PRICE_INVALID",
                        "INVOICE_ROW_ACCOUNT_REQUIRED", "INVOICE_ROW_VAT_REQUIRED");
    }

    @Test
    void acceptsFractionalServiceQuantityAndCalculatesExactAmount() {
        SSInvoice invoice = validInvoice();
        SSSaleRow row = invoice.getRows().get(0);
        row.setQuantity(new BigDecimal("0.5"));

        InvoiceValidationResult result = InvoiceValidator.validate(invoice);

        assertThat(result.valid()).isTrue();
        assertThat(row.getSum()).contains(new BigDecimal("500.0"));
    }

    @Test
    void rejectsFractionalQuantityForStockProduct() {
        SSInvoice invoice = validInvoice();
        SSProduct product = new SSProduct();
        product.setStockProduct(true);
        product.setNumber("STOCK-1");
        invoice.getRows().get(0).setProduct(product);
        invoice.getRows().get(0).setQuantity(new BigDecimal("0.5"));

        InvoiceValidationResult result = InvoiceValidator.validate(invoice);

        assertThat(result.issues()).extracting(InvoiceValidationIssue::code)
                .contains("INVOICE_ROW_STOCK_QUANTITY_FRACTIONAL");
    }

    @Test
    void explicitCatalogueValidatesStockWithoutReadingOrMutatingTheRowProductCache() {
        SSInvoice invoice = validInvoice();
        var line = new SSSaleRow(invoice.getRows().getFirst()) {
            @Override
            public SSProduct getProduct() {
                throw new AssertionError("Ambient product lookup");
            }

            @Override
            public SSProduct getProduct(List<SSProduct> products) {
                throw new AssertionError("Mutable product resolver");
            }
        };
        line.setProductNr("ITEM");
        line.setQuantity(new BigDecimal("0.5"));
        invoice.setRows(List.of(line));
        var stock = SSProduct.forPersistence();
        stock.setNumber("ITEM");
        stock.setStockProduct(true);
        var service = SSProduct.forPersistence();
        service.setNumber("ITEM");
        var accounts = List.of(new SSAccount(3001));

        assertThat(InvoiceValidator.validateWithProducts(invoice, accounts, List.of(stock)).issues())
                .extracting(InvoiceValidationIssue::code)
                .containsExactly("INVOICE_ROW_STOCK_QUANTITY_FRACTIONAL");
        assertThat(InvoiceValidator.validateWithProducts(invoice, accounts, List.of(service)).valid())
                .isTrue();
        assertThat(InvoiceValidator.validateWithProducts(invoice, accounts, List.of(service, stock)).valid())
                .isTrue();
        assertThat(line.getQuantity()).isEqualByComparingTo("0.5");
        line.setProductNr(null);
        assertThat(InvoiceValidator.validateWithProducts(invoice, accounts, List.of()).valid()).isTrue();
    }

    @Test
    void acceptsUpToSixQuantityDecimals() {
        SSInvoice invoice = validInvoice();
        invoice.getRows().get(0).setQuantity(new BigDecimal("0.123456"));

        assertThat(InvoiceValidator.validate(invoice).valid()).isTrue();
    }

    @Test
    void rejectsMoreThanSixQuantityDecimals() {
        SSInvoice invoice = validInvoice();
        invoice.getRows().get(0).setQuantity(new BigDecimal("0.1234567"));

        assertThat(InvoiceValidator.validate(invoice).issues())
                .extracting(InvoiceValidationIssue::code)
                .contains("INVOICE_ROW_QUANTITY_INVALID");
    }

    @Test
    void rejectsMissingSalesAccount() {
        SSInvoice invoice = validInvoice();
        invoice.getRows().get(0).setAccount(null);

        InvoiceValidationResult result = InvoiceValidator.validate(invoice,
                List.of(new SSAccount(3001)));

        assertThat(result.issues()).extracting(InvoiceValidationIssue::code)
                .containsExactly("INVOICE_ROW_ACCOUNT_REQUIRED");
    }

    @Test
    void rejectsSalesAccountOutsideSelectedAccountingYear() {
        SSInvoice invoice = validInvoice();
        invoice.getRows().get(0).setAccountNr(9999);

        InvoiceValidationResult result = InvoiceValidator.validate(invoice,
                List.of(new SSAccount(3001)));

        assertThat(result.issues()).extracting(InvoiceValidationIssue::code)
                .containsExactly("INVOICE_ROW_ACCOUNT_NOT_FOUND");
    }

    @Test
    void rejectsDueDateBeforeInvoiceDate() {
        SSInvoice invoice = validInvoice();
        invoice.setLocalDueDate(invoice.getLocalDate().minusDays(1));

        InvoiceValidationResult result = InvoiceValidator.validate(invoice);

        assertThat(result.issues()).extracting(InvoiceValidationIssue::code)
                .containsExactly("INVOICE_DUE_DATE_INVALID");
    }

    private static SSInvoice validInvoice() {
        SSInvoice invoice = new SSInvoice();
        invoice.setCustomerNr("1001");
        invoice.setCustomerName("Exempel AB");
        invoice.setLocalDate(LocalDate.of(2026, 8, 5));
        invoice.setLocalDueDate(LocalDate.of(2026, 9, 4));
        SSSaleRow row = new SSSaleRow();
        row.setDescription("Konsultarbete");
        row.setQuantity(1);
        row.setUnitprice(new BigDecimal("1000"));
        row.setAccountNr(3001);
        row.setTaxCode(SSTaxCode.TAXRATE_1);
        invoice.setRows(List.of(row));
        return invoice;
    }
}
