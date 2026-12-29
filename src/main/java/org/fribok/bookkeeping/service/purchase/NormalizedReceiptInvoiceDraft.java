package org.fribok.bookkeeping.service.purchase;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.dataformat.NormalizedSupplierInvoiceStore;
import org.fribok.bookkeeping.service.supplierinvoice.NormalizedSupplierInvoiceCreation.Created;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceFactory;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceValidator;
import se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath;
import se.swedsoft.bookkeeping.data.SSSupplierInvoiceRow;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;

/** Creates an unbooked invoice without counting received articles twice. */
public final class NormalizedReceiptInvoiceDraft {
    private NormalizedReceiptInvoiceDraft() {}

    /** Values entered from the supplier's invoice, not inferred from the receipt. */
    public record Input(LocalDate invoiceDate, LocalDate dueDate, String reference, BigDecimal vat,
            int costAccount, String currency, BigDecimal currencyRate) {}

    /** Caller owns the serializable transaction and supplies its scoped accounting view. */
    public static Created create(Connection sql, NormalizedAccountingStore accounting, int company, int year,
            NormalizedReceiptInvoicePreview.Preview expected, Input input) throws SQLException {
        var reviewed = NormalizedReceiptInvoicePreview.read(sql, company, expected.orderId(), expected.deliveryId());
        if (!reviewed.equals(expected)) throw new IllegalArgumentException("Inleveransunderlaget har ändrats. Granska igen.");
        try (var query = sql.prepareStatement("SELECT 1 FROM purchase_receipt_invoice WHERE indelivery_id=?")) {
            query.setLong(1, reviewed.deliveryId());
            try (var row = query.executeQuery()) {
                if (row.next()) throw new IllegalArgumentException("Inleveransen är redan kopplad till en faktura.");
            }
        }
        var companyRow = accounting.getCurrentCompany();
        if (companyRow == null || companyRow.getId() != company) throw new IllegalArgumentException("Fel företag.");
        var fiscalYear = accounting.getYears().stream().filter(y -> y.getId() == year).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Räkenskapsåret tillhör inte företaget."));
        if (input.invoiceDate() == null || fiscalYear.getLocalFrom() == null || fiscalYear.getLocalTo() == null
                || input.invoiceDate().isBefore(fiscalYear.getLocalFrom()) || input.invoiceDate().isAfter(fiscalYear.getLocalTo())) {
            throw new IllegalArgumentException("Fakturadatum måste ligga inom valt räkenskapsår.");
        }
        if (input.reference() == null || input.reference().isBlank() || input.reference().length() > 255) {
            throw new IllegalArgumentException("Ange leverantörens fakturareferens (högst 255 tecken).");
        }
        if (input.vat() == null || input.vat().signum() < 0 || !fits(input.vat())) {
            throw new IllegalArgumentException("Ange ett giltigt momsbelopp, även om det är noll.");
        }
        if (input.currencyRate() == null || input.currencyRate().signum() <= 0 || !fits(input.currencyRate())
                || (reviewed.currency() != null && !reviewed.currency().equals(input.currency()))
                || (reviewed.currencyRate() != null && reviewed.currencyRate().compareTo(input.currencyRate()) != 0)) {
            throw new IllegalArgumentException("Valuta och kurs måste stämma med angivna värden på ordern.");
        }
        if (accounting.getAccounts(fiscalYear).stream().noneMatch(a -> Objects.equals(a.getNumber(), input.costAccount())
                && a.isActive() && !a.isProjectRequired() && !a.isResultUnitRequired())) {
            throw new IllegalArgumentException("Välj ett aktivt konto i året utan obligatoriska dimensioner.");
        }
        var registers = new NormalizedRegisterStore(sql);
        if (registers.getSuppliers(company).stream().filter(s -> reviewed.supplierNumber().equals(s.getNumber())).count() != 1
                || reviewed.supplierName() == null || reviewed.supplierName().isBlank()) {
            throw new IllegalArgumentException("Orderns leverantör saknas eller är inte entydig.");
        }
        var currency = registers.getCurrencies().stream().filter(c -> c.getName().equals(input.currency())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ange en registrerad fakturavaluta."));
        var invoice = SupplierInvoiceFactory.create(companyRow, input.invoiceDate());
        invoice.setSupplierNr(reviewed.supplierNumber());
        invoice.setSupplierName(reviewed.supplierName());
        invoice.setReferencenumber(input.reference());
        invoice.setLocalDueDate(input.dueDate());
        invoice.setTaxSum(input.vat());
        invoice.setCurrency(currency);
        invoice.setCurrencyRate(input.currencyRate());
        invoice.setStockInfluencing(false);
        for (var received : reviewed.rows()) {
            var row = new SSSupplierInvoiceRow();
            row.setProductNr(received.product());
            row.setDescription(received.product());
            row.setQuantity(received.quantity());
            row.setUnitprice(received.unitPrice());
            row.setAccountNr(input.costAccount());
            invoice.getRows().add(row);
        }
        var validation = SupplierInvoiceValidator.validate(invoice);
        if (!validation.valid()) throw new IllegalArgumentException(validation.issues().getFirst().message());
        var store = new NormalizedSupplierInvoiceStore(sql);
        int number = store.nextSupplierInvoiceNumber(company);
        if (number <= 0) throw new IllegalArgumentException("Inga fler fakturanummer kan tilldelas.");
        invoice.setNumber(number);
        long invoiceId = store.addSupplierInvoice(company, invoice);
        try (var link = sql.prepareStatement("""
                INSERT INTO purchase_receipt_invoice(indelivery_id,company_id,purchase_order_id,supplier_invoice_id)
                SELECT ?,id,?,? FROM company WHERE legacy_id=?
                """)) {
            link.setLong(1, reviewed.deliveryId());
            link.setLong(2, reviewed.orderId());
            link.setLong(3, invoiceId);
            link.setInt(4, company);
            if (link.executeUpdate() != 1) throw new SQLException("Fakturakopplingen kunde inte sparas.");
        }
        return new Created(invoiceId, number, SSSupplierInvoiceMath.getTotalSum(invoice));
    }

    private static boolean fits(BigDecimal value) {
        var exact = value.stripTrailingZeros();
        return exact.scale() <= 30 && (long) exact.precision() - exact.scale() <= 70;
    }
}
