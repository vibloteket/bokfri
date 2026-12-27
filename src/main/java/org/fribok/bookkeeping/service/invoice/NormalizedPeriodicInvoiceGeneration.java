package org.fribok.bookkeeping.service.invoice;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedPeriodicInvoiceStore.PendingSnapshot;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import se.swedsoft.bookkeeping.data.SSAddress;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.common.SSUnit;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;

/** Issues one stored periodic installment as an ordinary unbooked customer invoice. */
public final class NormalizedPeriodicInvoiceGeneration {
    public record Created(long id, int number) {}

    private final Connection connection;

    public NormalizedPeriodicInvoiceGeneration(Connection connection) {
        this.connection = Objects.requireNonNull(connection);
    }

    /**
     * Compare the complete approved snapshot in the caller's serializable write transaction.
     * The caller serializes writers and owns commit/rollback. The savepoint covers the invoice
     * and both added flags; neither the schedule nor the stored installment is regenerated.
     * The issue date replaces the scheduled date, and due date is recalculated from the stored
     * payment-term code, as in the legacy pending-invoice action.
     */
    public Created generate(int companyId, int yearId, LocalDate issueDate, PendingSnapshot expected)
            throws SQLException {
        Objects.requireNonNull(issueDate, "issueDate");
        Objects.requireNonNull(expected, "expected");
        var selected = expected.installment();
        var periodic = new NormalizedPeriodicInvoiceStore(connection);
        var snapshot = periodic.pendingSnapshot(companyId, selected.periodicId(), selected.ordinal(), issueDate)
                .filter(expected::equals)
                .orElseThrow(() -> new SQLException("PERIODIC_INSTALLMENT_STALE: installment changed or no longer pending"));
        var accounting = new NormalizedAccountingReader();
        var year = accounting.years(connection, companyId).stream().filter(y -> y.getId() == yearId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Accounting year does not belong to company"));
        if (year.getLocalFrom() == null || year.getLocalTo() == null
                || issueDate.isBefore(year.getLocalFrom()) || issueDate.isAfter(year.getLocalTo())) {
            throw new IllegalArgumentException("Invoice date must be within the selected accounting year");
        }
        var invoice = invoice(snapshot, issueDate);
        var products = new NormalizedRegisterStore(connection).getProducts(companyId);
        var validation = InvoiceValidator.validateWithProducts(invoice, accounting.accounts(connection, yearId), products);
        if (!validation.valid()) throw new InvoiceValidationException(validation);

        var store = new NormalizedInvoiceStore(connection);
        int number = store.nextInvoiceNumber(companyId);
        if (number <= 0) throw new SQLException("Invoice number exhausted");
        invoice.setNumber(number);
        var savepoint = connection.setSavepoint();
        try {
            long id = store.addInvoice(companyId, invoice);
            markAdded(companyId, selected.periodicId(), selected.ordinal(), selected.installmentNumber());
            connection.releaseSavepoint(savepoint);
            return new Created(id, number);
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.rollback(savepoint);
                connection.releaseSavepoint(savepoint);
            } catch (SQLException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    private void markAdded(int companyId, long periodicId, int ordinal, int installmentNumber) throws SQLException {
        try (var instance = connection.prepareStatement("""
                UPDATE periodic_invoice_instance SET added=TRUE
                WHERE periodic_invoice_id=? AND row_number=? AND invoice_number=? AND added=FALSE
                  AND periodic_invoice_id IN (SELECT p.id FROM periodic_invoice p
                      JOIN company c ON c.id=p.company_id WHERE c.legacy_id=?)
                """)) {
            instance.setLong(1, periodicId);
            instance.setInt(2, ordinal);
            instance.setInt(3, installmentNumber);
            instance.setInt(4, companyId);
            if (instance.executeUpdate() != 1) throw new SQLException("Periodic installment no longer pending");
        }
        try (var state = connection.prepareStatement("""
                UPDATE periodic_invoice_added_state SET added=TRUE
                WHERE periodic_invoice_id=? AND invoice_number=? AND added=FALSE
                  AND periodic_invoice_id IN (SELECT p.id FROM periodic_invoice p
                      JOIN company c ON c.id=p.company_id WHERE c.legacy_id=?)
                """)) {
            state.setLong(1, periodicId);
            state.setInt(2, installmentNumber);
            state.setInt(3, companyId);
            if (state.executeUpdate() != 1) throw new SQLException("Periodic added state no longer pending");
        }
    }

    private static SSInvoice invoice(PendingSnapshot snapshot, LocalDate issueDate) throws SQLException {
        var details = snapshot.details();
        if (details.entered() || snapshot.voucher().filter(v -> !v.lines().isEmpty()).isPresent()) {
            throw new SQLException("PERIODIC_SNAPSHOT_UNSUPPORTED: booked installment or voucher rows");
        }
        var invoice = SSInvoice.forPersistence();
        invoice.setLocalDate(issueDate);
        invoice.setCustomerNr(snapshot.installment().customerNumber());
        invoice.setCustomerName(snapshot.installment().customerName());
        invoice.setOurContactPerson(details.ourContact());
        invoice.setYourContactPerson(details.customerContact());
        invoice.setDelayInterest(details.delayInterest());
        // Header/row foreign keys already identify these references. Do not copy current defaults.
        if (details.currency() != null) invoice.setCurrency(new SSCurrency(details.currency(), null));
        if (details.paymentTerm() != null) invoice.setPaymentTerm(new SSPaymentTerm(details.paymentTerm(), null));
        if (details.deliveryTerm() != null) invoice.setDeliveryTerm(new SSDeliveryTerm(details.deliveryTerm(), null));
        if (details.deliveryWay() != null) invoice.setDeliveryWay(new SSDeliveryWay(details.deliveryWay(), null));
        invoice.setDueDate();
        invoice.setTaxFree(details.taxFree());
        invoice.setText(details.text());
        invoice.setStoredTaxRates(details.taxRate1(), details.taxRate2(), details.taxRate3());
        invoice.setEuSaleCommodity(details.euCommodity());
        invoice.setEuSaleYhirdPartCommodity(details.euThirdPartyCommodity());
        invoice.setPrinted(details.printed());
        invoice.setType(storedEnum(SSInvoiceType.class, details.type()));
        invoice.setCurrencyRate(details.currencyRate());
        invoice.setYourOrderNumber(details.customerOrderNumber());
        invoice.setOCRNumber(details.ocr());
        invoice.setNumRemainders(details.reminderCount());
        invoice.setInterestInvoiced(details.interestInvoiced());
        invoice.setStockInfluencing(details.stockInfluencing());
        invoice.setOrderNumbers(details.orderNumbers());
        for (var address : snapshot.addresses()) {
            var copy = new SSAddress();
            copy.setName(address.name());
            copy.setAddress1(address.line1());
            copy.setAddress2(address.line2());
            copy.setZipCode(address.postalCode());
            copy.setCity(address.city());
            copy.setCountry(address.country());
            if ("invoice".equals(address.type())) invoice.setInvoiceAddress(copy);
            else invoice.setDeliveryAddress(copy);
        }
        for (var account : snapshot.defaultAccounts()) {
            invoice.getDefaultAccounts().put(storedEnum(SSDefaultAccount.class, account.type()), account.number());
        }
        for (var line : snapshot.lines()) {
            var row = new SSSaleRow();
            row.setProductNr(line.productNumber());
            row.setDescription(line.description());
            row.setUnitprice(line.unitPrice());
            row.setQuantity(line.quantity());
            if (line.unit() != null) row.setUnit(new SSUnit(line.unit(), null));
            row.setDiscount(line.discount());
            row.setTaxCode(storedEnum(SSTaxCode.class, line.taxCode()));
            row.setAccountNr(line.account());
            row.setProjectNr(line.project());
            row.setResultUnitNr(line.resultUnit());
            invoice.getRows().add(row);
        }
        snapshot.voucher().ifPresent(v -> {
            var voucher = new SSVoucher(v.number(), v.date());
            voucher.setDescription(v.description());
            invoice.setVoucher(voucher);
        });
        return invoice;
    }

    private static <E extends Enum<E>> E storedEnum(Class<E> type, String value) throws SQLException {
        if (value == null) return null;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ex) {
            throw new SQLException("PERIODIC_SNAPSHOT_UNSUPPORTED: unknown " + type.getSimpleName(), ex);
        }
    }
}
