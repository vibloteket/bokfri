package org.fribok.bookkeeping.service.order;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;
import org.fribok.bookkeeping.service.order.NormalizedCustomerOrders.Line;

import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.base.SSSale;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;

/** Shared customer and row snapshots for guarded sales drafts. */
final class SaleDraftSupport {
    private SaleDraftSupport() {}

    static SSCustomer populateCustomer(Connection connection, int company, NormalizedRegisterStore registers,
            SSSale order, String customerNumber) throws SQLException {
        if (customerNumber == null || customerNumber.isBlank()) throw invalid("Ange ett kundnummer.");
        var customers = registers.getCustomers(company).stream()
                .filter(customer -> customerNumber.equals(customer.getNumber())).toList();
        if (customers.size() != 1) throw invalid("Kundnumret saknas eller är inte unikt i företaget.");
        var customer = customers.getFirst();
        var defaults = new NormalizedAccountingReader().companies(connection).stream()
                .filter(value -> value.getId() == company).findFirst().orElseThrow();
        order.setCustomerNr(customer.getNumber());
        order.setCustomerName(customer.getName());
        order.setYourContactPerson(customer.getYourContactPerson());
        order.setOurContactPerson(customer.getOurContactPerson() == null ? defaults.getContactPerson()
                : customer.getOurContactPerson());
        order.setInvoiceAddress(customer.getInvoiceAddress());
        order.setDeliveryAddress(customer.getDeliveryAddress());
        order.setPaymentTerm(customer.getPaymentTerm() == null ? defaults.getPaymentTerm() : customer.getPaymentTerm());
        order.setDeliveryTerm(customer.getDeliveryTerm());
        order.setDeliveryWay(customer.getDeliveryWay());
        var currency = customer.getStoredInvoiceCurrency() == null ? defaults.getCurrency() : customer.getStoredInvoiceCurrency();
        order.setCurrency(currency);
        order.setDelayInterest(defaults.getDelayInterest());
        order.setStoredTaxRates(defaults.getTaxRate1(), defaults.getTaxRate2(), defaults.getTaxRate3());
        order.setDefaultAccounts(defaults.getDefaultAccounts());
        order.setTaxFree(customer.getTaxFree());
        order.setEuSaleCommodity(customer.getEuSaleCommodity());
        order.setEuSaleYhirdPartCommodity(customer.getEuSaleYhirdPartCommodity());


        return customer;
    }

    static List<SSSaleRow> rows(SSSale order, List<Line> inputs, List<SSProduct> products,
            BigDecimal defaultDiscount, boolean wholeUnits) {
        if (inputs.isEmpty()) throw invalid("Lägg till minst en orderrad.");
        var seen = new HashSet<Integer>();
        List<SSSaleRow> previous = order.getRows();
        List<SSSaleRow> updated = new ArrayList<>();
        for (Line input : inputs) {
            SSSaleRow row = null;
            if (input.source() != null) {
                int index = input.source();
                if (index < 0 || index >= previous.size() || !seen.add(index)) throw stale();
                row = previous.get(index);
                if (!Objects.equals(row.getProductNr(), input.article())) row = null;
            }
            if (row != null && sameValues(row, input)) {
                updated.add(row);
                continue;
            }
            String article = input.article();
            if (row == null) {
                row = new SSSaleRow();
                if (article != null && !article.isBlank()) {
                    var matches = products.stream().filter(p -> article.equals(p.getNumber())).toList();
                    if (matches.size() != 1 || matches.getFirst().isExpired() || (wholeUnits && matches.getFirst().isParcel())) {
                        throw invalid(wholeUnits ? "Välj en unik, aktiv artikel som inte är ett paket." : "Välj en unik, aktiv artikel.");
                    }
                    var product = matches.getFirst();
                    row.setProductNr(product.getNumber());
                    row.setUnit(product.getUnit());
                    row.setTaxCode(product.getTaxCode());
                    row.setAccountNr(product.getDefaultAccount(SSDefaultAccount.Sales,
                            order.getDefaultAccount(SSDefaultAccount.Sales)));
                    row.setProjectNr(product.getProjectNr());
                    row.setResultUnitNr(product.getResultUnitNr());
                    row.setDiscount(defaultDiscount);
                }
            }
            if (input.description() == null || input.description().isBlank()) throw invalid("Ange en radbeskrivning.");
            checkLength(input.description(), 4096);
            if (row.getQuantity() == null || !sameAmount(input.quantity(), row.getQuantity())) {
                try {
                    if (input.quantity() == null || input.quantity().signum() <= 0
                            || (wholeUnits && input.quantity().intValueExact() <= 0)) throw new ArithmeticException();
                } catch (ArithmeticException invalid) {
                    throw invalid(wholeUnits ? "Antalet måste vara ett positivt heltal inom tillåtet intervall."
                            : "Antalet måste vara positivt.");
                }
            }
            if (!wholeUnits && !sameAmount(input.quantity(), row.getQuantity())) checkDecimal(input.quantity());
            if (!sameAmount(input.price(), row.getUnitprice()) || row.getUnitprice() == null) checkPrice(input.price());
            row.setDescription(input.description());
            row.setQuantity(input.quantity());
            row.setUnitprice(input.price());
            updated.add(row);
        }
        return updated;
    }

    private static boolean sameValues(SSSaleRow row, Line line) {
        return Objects.equals(row.getDescription(), line.description()) && sameAmount(row.getQuantity(), line.quantity())
                && sameAmount(row.getUnitprice(), line.price());
    }

    private static boolean sameAmount(BigDecimal one, BigDecimal two) {
        return one == null ? two == null : two != null && one.compareTo(two) == 0;
    }

    private static void checkPrice(BigDecimal price) {
        if (price == null || price.signum() < 0) throw invalid("Ange ett radpris som är noll eller positivt.");
        checkDecimal(price);
    }

    private static void checkDecimal(BigDecimal amount) {
        var exact = amount.stripTrailingZeros();
        if (exact.scale() > 30 || (long) exact.precision() - exact.scale() > 70) throw invalid("Radens belopp eller antal ryms inte.");
    }

    private static void checkLength(String value, int limit) {
        if (value != null && value.length() > limit) throw invalid("Radbeskrivningen är för lång.");
    }

    private static IllegalArgumentException stale() { return invalid("Dokumentraden har ändrats. Läs in dokumentet igen."); }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
}
