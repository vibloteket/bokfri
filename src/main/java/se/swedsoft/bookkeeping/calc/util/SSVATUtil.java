package se.swedsoft.bookkeeping.calc.util;


import se.swedsoft.bookkeeping.calc.math.SSAccountMath;
import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Collection;
import java.util.List;
import java.util.Map;


/**
 * $Id$
 */
public class SSVATUtil {
    private SSVATUtil() {}

    /**
     * @param creditMinusDebetSum The map of the summirised vouchers for the account
     *
     * @return The result
     */
    public static BigDecimal getVatToPayOrRetrieve(Map<SSAccount, BigDecimal> creditMinusDebetSum) {
	// Lagt till momskoder för importmoms: UI1 UI2 UI3
        return SSAccountMath.getSumByVATCodeForAccounts(creditMinusDebetSum, "U1", "UVL",
                "U2", "U3", "UEU", "UTFU", "U1MI", "U2MI", "U3MI", "I", "IVL", "UI1", "UI2", "UI3");
    }

    /**
     * @param creditMinusDebetSum The map of the summirised vouchers for the account
     *
     * @return The rounded result
     */
    public static BigDecimal getVatToPayOrRetrieveRounded(Map<SSAccount, BigDecimal> creditMinusDebetSum) {
        return getVatToPayOrRetrieve(creditMinusDebetSum).setScale(0, RoundingMode.DOWN);
    }

    /**
     * Sums all VAT-account balances before dropping öre for the declaration.
     * Rounding each account first can create artificial whole-krona differences.
     */
    public static BigDecimal getRoundedSettlementTotal(Collection<BigDecimal> accountBalances) {
        BigDecimal total = accountBalances.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return total.setScale(0, RoundingMode.DOWN);
    }

    /**
     * Adds a new account to the required lists
     * @param account
     * @param accounts
     * @param creditMinusDebetSum
     * @param debetMinusCreditSum
     */
    private static void addAccount(SSAccount account, List<SSAccount>accounts, Map<SSAccount, BigDecimal> creditMinusDebetSum, Map<SSAccount, BigDecimal> debetMinusCreditSum) {
        accounts.add(account);
        creditMinusDebetSum.put(account, new BigDecimal(0));
        debetMinusCreditSum.put(account, new BigDecimal(0));
    }

    public static SSVoucher generateVATVoucher(String name, LocalDate iDateFrom, LocalDate iDateTo, SSAccount iAccountR1, SSAccount iAccountR2, SSAccount iAccountA) {

        SSVoucher voucher =
                generateVATVoucherInternal(
                        name,
                        iDateFrom,
                        iDateTo,
                        iAccountR1,
                        iAccountR2,
                        iAccountA,
                        SSDB.getInstance().getAccounts(),
                        SSDB.getInstance().getVouchers(),
                        false);
        voucher.doAutoIncrecement();
        return voucher;
    }

    /** Generates a settlement using explicit inputs, without reading or numbering through SSDB. */
    public static SSVoucher generateVATVoucher(String name, LocalDate iDateFrom, LocalDate iDateTo,
            SSAccount iAccountR1, SSAccount iAccountR2, SSAccount iAccountA,
            List<SSAccount> accounts, List<SSVoucher> vouchers) {
        return generateVATVoucherInternal(
                name,
                iDateFrom,
                iDateTo,
                iAccountR1,
                iAccountR2,
                iAccountA,
                accounts,
                vouchers,
                true);
    }

    private static SSVoucher generateVATVoucherInternal(
            String name,
            LocalDate iDateFrom,
            LocalDate iDateTo,
            SSAccount iAccountR1,
            SSAccount iAccountR2,
            SSAccount iAccountA,
            List<SSAccount> accounts,
            List<SSVoucher> vouchers,
            boolean explicit) {
        DateTimeFormatter iFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT);

        String iDescription = String.format(
                SSBundle.getBundle().getString("vatreport2015.voucherdescription"),
                iDateFrom.format(iFormat), iDateTo.format(iFormat));
	// Lagt till momskoder för importmoms: UI1 UI2 UI3
        List<SSAccount> iAccounts = SSAccountMath.getAccountsByVATCode(
                accounts, "U1", "U2", "U3", "UVL", "UEU", "UTFU", "U1MI", "U2MI", "U3MI",
                "I", "IVL", "UI1", "UI2", "UI3");
        List<SSVoucher> iVouchers = SSVoucherMath.getVouchers(
                vouchers, iDateFrom, iDateTo);

        Map<SSAccount, BigDecimal> iCreditMinusDebetSum =
                explicit
                        ? SSVoucherMath.getCreditMinusDebetSum(iVouchers, accounts)
                        : SSVoucherMath.getCreditMinusDebetSum(iVouchers);
        Map<SSAccount, BigDecimal> debetMinusCreditSum =
                explicit
                        ? SSVoucherMath.getDebetMinusCreditSum(iVouchers, accounts)
                        : SSVoucherMath.getDebetMinusCreditSum(iVouchers);

        // Numbering is assigned only by an explicit writer, never the ambient legacy year.
        SSVoucher iVoucher = explicit ? new SSVoucher(0, iDateTo) : new SSVoucher();

        iVoucher.setDescription(iDescription);
        iVoucher.setLocalDate(iDateTo);

        BigDecimal iSum = new BigDecimal(0);
        SSVoucherRow iRow;

        for (SSAccount iAccount : iAccounts) {

            BigDecimal iValue = iCreditMinusDebetSum.get(iAccount);

            if (iValue == null || iValue.signum() == 0) {
                continue;
            }

            iRow = new SSVoucherRow();
            iRow.setAccount(iAccount);
            iRow.setValue(iValue);

            iVoucher.addVoucherRow(iRow);

            iSum = iSum.add(iValue);
        }

        if (iSum.signum() != 0) {
            iRow = new SSVoucherRow();

            BigDecimal iRounded = iSum.setScale(0, RoundingMode.DOWN);

            if (iRounded.signum() > 0) {
                iRow.setAccount(iAccountR2);
                iRow.setCredit(iRounded);
            } else {
                iRow.setAccount(iAccountR1);
                iRow.setDebet(iRounded.abs());
            }

            iVoucher.addVoucherRow(iRow);

            if (iRounded.subtract(iSum).signum() != 0) {
                iRow = new SSVoucherRow();
                iRow.setAccount(iAccountA);
                iRow.setValue(iRounded.subtract(iSum));

                iVoucher.addVoucherRow(iRow);
            }
        }

        return iVoucher;

        /*
         SSNewAccountingYear iAccountingYear = SSDB.getInstance().getCurrentYear();

         List<SSAccount> accounts = SSAccountMath.getAccountsByVATCode( accounts, "U1", "U2", "U3", "UVL", "UEU", "UTFU", "I", "IVL");

         BigDecimal vatToPayOrRetrieve        = SSVATUtil.getVatToPayOrRetrieve       (debetMinusCreditSum);
         BigDecimal vatToPayOrRetrieveRounded = SSVATUtil.getVatToPayOrRetrieveRounded(debetMinusCreditSum);

         // Add the account for Öresutjämmning
         addAccount(accountA, accounts, creditMinusDebetSum, debetMinusCreditSum);

         // Check so the sum arent zero
         if(vatToPayOrRetrieve.signum() != 0 ){

         // debet - credit < 0 ==> Credit > Debet
         if(vatToPayOrRetrieve.signum() < 0  ){
         addAccount(accountR2, accounts, creditMinusDebetSum, debetMinusCreditSum);

         vatToPayOrRetrieve        = vatToPayOrRetrieve       .negate();
         vatToPayOrRetrieveRounded = vatToPayOrRetrieveRounded.negate();

         debetMinusCreditSum.put(accountR2, vatToPayOrRetrieveRounded );
         creditMinusDebetSum.put(accountA , vatToPayOrRetrieveRounded.subtract(vatToPayOrRetrieve));
         }
         // debet - credit > 0 ==> Debet > Credit
         else {
         addAccount(accountR1, accounts, creditMinusDebetSum, debetMinusCreditSum);

         creditMinusDebetSum.put(accountR1, vatToPayOrRetrieveRounded );
         creditMinusDebetSum.put(accountA , vatToPayOrRetrieve.subtract(vatToPayOrRetrieveRounded));
         }
         }
         SSVoucher voucher = SSVoucher.newVoucher();

         voucher.setDescription(name);
         voucher.setDate  ( to );
         for(SSAccount account: accounts ){

         BigDecimal debet  = creditMinusDebetSum.get(account);
         BigDecimal credit = debetMinusCreditSum.get(account);

         if( debet  != null && debet.signum()  <= 0) debet  = null;
         if( credit != null && credit.signum() <= 0) credit = null;

         if( debet != null || credit != null){
         SSVoucherRow iVoucherRow = new SSVoucherRow();
         iVoucherRow.setAccount(account);
         iVoucherRow.setDebet  (debet);
         iVoucherRow.setCredit (credit);

         voucher.addVoucherRow(iVoucherRow);
         }
         }

         return voucher;    */
    }

}
