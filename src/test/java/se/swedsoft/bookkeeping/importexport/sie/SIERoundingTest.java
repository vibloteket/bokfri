package se.swedsoft.bookkeeping.importexport.sie;

import org.junit.jupiter.api.Test;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSVoucher;

import se.swedsoft.bookkeeping.importexport.util.SSExportException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SIERoundingTest {
    @Test
    void balancedTwoDecimalAmountsNeedNoAdjustment() {
        SSVoucher voucher = new SSVoucher();
        voucher.addVoucherRow(new SSAccount(1930), new BigDecimal("0.17999999999999999"), null);
        voucher.addVoucherRow(new SSAccount(8311), null, new BigDecimal("0.17999999999999999"));

        assertThat(SIERounding.voucherAdjustment(voucher)).isZero();
    }

    @Test
    void separatelyRoundedRowsGetBalancingAdjustment() {
        SSVoucher voucher = new SSVoucher();
        voucher.addVoucherRow(new SSAccount(1930), new BigDecimal("100.004"), null);
        voucher.addVoucherRow(new SSAccount(1940), new BigDecimal("50.004"), null);
        voucher.addVoucherRow(new SSAccount(2099), null, new BigDecimal("150.008"));

        assertThat(SIERounding.voucherAdjustment(voucher)).isEqualByComparingTo("0.01");
    }

    @Test
    void rejectsExistingDifferencesEvenWhenRoundingWouldHideThem() {
        for (String amount : new String[]{"149.00", "0.01", "0.004"}) {
            SSVoucher voucher = new SSVoucher();
            voucher.addVoucherRow(new SSAccount(1930), new BigDecimal("1000.00"), null);
            voucher.addVoucherRow(new SSAccount(2081), null,
                    new BigDecimal("1000.00").subtract(new BigDecimal(amount)));
            assertThatThrownBy(() -> SIERounding.voucherAdjustment(voucher))
                    .isInstanceOf(SSExportException.class).hasMessageContaining(amount);
        }
    }
}
