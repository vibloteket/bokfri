package se.swedsoft.bookkeeping.calc.math;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;

/** Locks down existing calculation semantics; only the settings UI should change. */
class SSSaleRoundingTest {
    @Test
    void enabledWholeKronaRoundingRetainsTaxAndRoundsBothSigns() {
        for (boolean credit : List.of(false, true)) {
            for (int sign : List.of(1, -1)) {
                var invoice = invoice(credit, new BigDecimal("100.48").multiply(BigDecimal.valueOf(sign)), false);
                assertThat(SSSaleMath.getTotalTaxSum(invoice)).isEqualByComparingTo(sign > 0 ? "25.12" : "-25.12");
                assertThat(SSSaleMath.getTotalSum(invoice, false)).isEqualByComparingTo(sign > 0 ? "126" : "-126");
                assertThat(SSSaleMath.getRounding(invoice, false)).isEqualByComparingTo(sign > 0 ? "0.40" : "-0.40");
            }
        }
    }

    @Test
    void disabledWholeKronaRoundingPreservesOreOnInvoicesAndCredits() {
        for (boolean credit : List.of(false, true)) {
            for (int sign : List.of(1, -1)) {
                var invoice = invoice(credit, new BigDecimal("100.48").multiply(BigDecimal.valueOf(sign)), false);
                assertThat(SSSaleMath.getTotalSum(invoice, true)).isEqualByComparingTo(sign > 0 ? "125.60" : "-125.60");
                assertThat(SSSaleMath.getRounding(invoice, true)).isEqualByComparingTo("0");
            }
        }
    }

    @Test
    void halfUpBoundariesAndTaxFreeTotalsRemainUnchanged() {
        for (boolean credit : List.of(false, true)) {
            for (String amount : List.of("125.49", "125.50", "-125.49", "-125.50")) {
                var exact = new BigDecimal(amount);
                var invoice = invoice(credit, exact, true);
                var rounded = exact.setScale(0, java.math.RoundingMode.HALF_UP);
                assertThat(SSSaleMath.getTotalSum(invoice, false)).isEqualByComparingTo(rounded);
                assertThat(SSSaleMath.getRounding(invoice, false)).isEqualByComparingTo(rounded.subtract(exact));
                assertThat(SSSaleMath.getTotalSum(invoice, true)).isEqualByComparingTo(exact);
                assertThat(SSSaleMath.getRounding(invoice, true)).isEqualByComparingTo("0");
            }
        }
    }

    private SSInvoice invoice(boolean credit, BigDecimal price, boolean taxFree) {
        SSInvoice invoice = credit ? SSCreditInvoice.forPersistence() : new SSInvoice();
        invoice.setTaxRate1(new BigDecimal("25"));
        invoice.setTaxRate2(new BigDecimal("12"));
        invoice.setTaxRate3(new BigDecimal("6"));
        invoice.setTaxFree(taxFree);
        var row = new SSSaleRow();
        row.setQuantity(BigDecimal.ONE);
        row.setUnitprice(price);
        row.setTaxCode(SSTaxCode.TAXRATE_1);
        invoice.getRows().add(row);
        return invoice;
    }
}
