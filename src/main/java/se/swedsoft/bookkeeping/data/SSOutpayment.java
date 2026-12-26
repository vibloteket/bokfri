package se.swedsoft.bookkeeping.data;


import se.swedsoft.bookkeeping.calc.math.SSOutpaymentMath;
import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.calc.util.SSAutoIncrement;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.table.SSTableSearchable;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;


/**
 * User: Andreas Lago
 * Date: 2006-apr-07
 * Time: 10:43:47
 */
public class SSOutpayment implements SSTableSearchable, Serializable {

    // Constant for serialization versioning.
    static final long serialVersionUID = 1L;

    // Inbetalningsnummer
    private Integer iNumber;
    // Inbetalningsdatum
    private LocalDate iDate;
    // Text
    private String iText;
    // Rader
    private List<SSOutpaymentRow> iRows;
    // Verifikation
    private SSVoucher iVoucher;
    // Differensverifikation
    private SSVoucher iDifference;
    // Bokförd
    private boolean iEntered;

    // Standard konton
    protected Map<SSDefaultAccount, Integer> iDefaultAccounts;

    // //////////////////////////////////////////////////

    /**
     * Default constructor
     */
    public SSOutpayment() {
        this(true);
    }

    private SSOutpayment(boolean legacyDefaults) {
        iRows = new LinkedList<>();
        if (!legacyDefaults) {
            iDefaultAccounts = new HashMap<>();
            return;
        }
        iVoucher = new SSVoucher();
        iDifference = new SSVoucher();
        iEntered = false;
        iDefaultAccounts = new HashMap<>();
        SSNewCompany company = SSDB.getInstance().getCurrentCompany();
        if (company != null) {
            iDefaultAccounts.putAll(company.getDefaultAccounts());
        }

    }

    /** @return an empty payment for typed hydration, without company defaults or voucher snapshots */
    public static SSOutpayment forPersistence() {
        return new SSOutpayment(false);
    }

    /**
     * Copy constructor
     *
     * @param iOutpayment
     */
    public SSOutpayment(SSOutpayment iOutpayment) {
        copyFrom(iOutpayment);
    }

    /**
     * Clone constructor
     *
     * @param iOutpayment
     * @param iNumber
     */
    public SSOutpayment(SSOutpayment iOutpayment, Integer iNumber) {
        copyFrom(iOutpayment);

        this.iNumber = iNumber;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @param iOutpayment
     */
    public void copyFrom(SSOutpayment iOutpayment) {
        iNumber = iOutpayment.iNumber;
        iDate = iOutpayment.iDate;
        iText = iOutpayment.iText;
        iEntered = iOutpayment.iEntered;
        iVoucher = iOutpayment.iVoucher == null ? null : new SSVoucher(iOutpayment.iVoucher);
        iDifference = iOutpayment.iDifference == null ? null : new SSVoucher(iOutpayment.iDifference);
        iRows = new LinkedList<>();
        iDefaultAccounts = new HashMap<>();

        // Copy all rows
        for (SSOutpaymentRow iRow : iOutpayment.iRows) {
            iRows.add(new SSOutpaymentRow(iRow));
        }

        // Copy all default accounts
        iDefaultAccounts.putAll(iOutpayment.getDefaultAccounts());
    }

    // //////////////////////////////////////////////////

    /**
     * Sets the number of this voucher as the maxinum mumber + 1
     */
    public void doAutoIncrecement() {
        List<SSOutpayment> iOutpayments = SSDB.getInstance().getOutpayments();

        int iNumber = SSDB.getInstance().getAutoIncrement().orElse(new SSAutoIncrement()).getNumber("outpayment");

        for (SSOutpayment iOutpayment: iOutpayments) {
            if (iOutpayment.iNumber != null && iOutpayment.iNumber > iNumber) {
                iNumber = iOutpayment.iNumber;
            }
        }
        this.iNumber = iNumber + 1;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public Integer getNumber() {
        return iNumber;
    }

    /**
     *
     * @param iNumber
     */
    public void setNumber(Integer iNumber) {
        this.iNumber = iNumber;
    }

    // //////////////////////////////////////////////////

    /**
     * @return the date as a LocalDate
     */
    public LocalDate getLocalDate() {
        return iDate;
    }

    /**
     * @param iDate the date as a LocalDate
     */
    public void setLocalDate(LocalDate iDate) {
        this.iDate = iDate;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getText() {
        return iText;
    }

    /**
     *
     * @param iText
     */
    public void setText(String iText) {
        this.iText = iText;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public Map<SSDefaultAccount, Integer> getDefaultAccounts() {
        if (iDefaultAccounts == null) {
            SSNewCompany iCompany = SSDB.getInstance().getCurrentCompany();

            if (iCompany != null) {
                iDefaultAccounts = iCompany.getDefaultAccounts();
                iCompany = null;
            }
        }
        return iDefaultAccounts;
    }

    /**
     *
     * @param iAccountPlan
     * @param iDefaultAccount
     * @return
     */
    public Optional<SSAccount> getDefaultAccount(SSAccountPlan iAccountPlan, SSDefaultAccount iDefaultAccount) {
        Integer iAccountNumber = getDefaultAccounts().get(iDefaultAccount);

        if (iAccountNumber == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(iAccountPlan.getAccount(iAccountNumber));
    }

    /**
     *
     * @param iDefaultAccount
     * @return
     */
    public Integer getDefaultAccount(SSDefaultAccount iDefaultAccount) {
        return iDefaultAccounts.get(iDefaultAccount);
    }

    /**
     *
     * @param iDefaultAccounts
     */
    public void setDefaultAccounts(Map<SSDefaultAccount, Integer> iDefaultAccounts) {
        this.iDefaultAccounts = iDefaultAccounts;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public List<SSOutpaymentRow> getRows() {
        if (iRows == null) {
            iRows = new LinkedList<>();
        }
        return iRows;
    }

    /**
     *
     * @param iRows
     */
    public void setRows(List<SSOutpaymentRow> iRows) {
        this.iRows = iRows;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public SSVoucher getVoucher() {
        return iVoucher;
    }

    /**
     *
     * @param iVoucher
     */
    public void setVoucher(SSVoucher iVoucher) {
        this.iVoucher = iVoucher;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public SSVoucher getDifference() {
        if (iDifference == null) {
            iDifference = new SSVoucher();
        }

        return iDifference;
    }

    /** Returns the persisted difference voucher without generating one. */
    public SSVoucher getStoredDifference() {
        return iDifference;
    }

    /**
     *
     * @param iDifference
     */
    public void setDifference(SSVoucher iDifference) {
        this.iDifference = iDifference;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public boolean isEntered() {
        return iEntered;
    }

    /**
     *
     * @param iEntered
     */
    public void setEntered(boolean iEntered) {
        this.iEntered = iEntered;
    }

    /**
     *
     */
    public void setEntered() {
        iEntered = true;
    }

    // //////////////////////////////////////////////////

    /**
     *
     * @param iSupplierInvoices
     */
    public void addInvoices(List<SSSupplierInvoice> iSupplierInvoices) {
        for (SSSupplierInvoice iSupplierInvoice : iSupplierInvoices) {
            SSOutpaymentRow iRow = new SSOutpaymentRow();

            iRow.setSupplierInvoice(iSupplierInvoice);

            iRows.add(iRow);
        }
    }

    public List<SSSupplierInvoice> getSupplierInvoices() {
        List<SSSupplierInvoice> iSupplierInvoices = new LinkedList<>();

        for (SSOutpaymentRow iRow : iRows) {
            if (iRow.getSupplierInvoice(SSDB.getInstance().getSupplierInvoices()) != null) {
                iSupplierInvoices.add(
                        iRow.getSupplierInvoice(SSDB.getInstance().getSupplierInvoices()));
            }
        }
        return iSupplierInvoices;
    }

    // //////////////////////////////////////////////////

    /**
     * Returns true if this inpayment contains the sales, false othervise
     *
     * @param iInvoice
     *
     * @return if the inpayment contains the sales
     */
    public boolean isPaying(SSSupplierInvoice iInvoice) {
        for (SSOutpaymentRow iRow: iRows) {
            if (iRow.isPaying(iInvoice)) {
                return true;
            }
        }
        return false;
    }

    // //////////////////////////////////////////////////

    public String toString() {
        StringBuilder sb = new StringBuilder();

        sb.append(iNumber);
        sb.append(", ");
        sb.append(iText);
        return sb.toString();
    }

    /**
     * Returns the render string to be shown in the tables
     *
     * @return The searchable string
     */
    public String toRenderString() {
        return iNumber == null ? null : iNumber.toString();
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof SSOutpayment)) {
            return false;
        }
        return iNumber.equals(((SSOutpayment) obj).iNumber);
    }

    /**
     *
     * @return
     */
    public SSVoucher generateVoucher() {
        return generateVoucher(SSDB.getInstance().getCurrentAccountPlan(),
                SSDB.getInstance().getProjects(), SSDB.getInstance().getResultUnits());
    }

    /**
     * Generates the booking voucher with the account plan supplied explicitly, so the
     * calculation works without the global database singleton (normalized storage).
     */
    public SSVoucher generateVoucher(SSAccountPlan iAccountPlan) {
        return generateVoucher(iAccountPlan, List.of(), List.of());
    }

    /** Generates a payment voucher using explicit accounts AND dimension resolution. */
    public SSVoucher generateVoucher(SSAccountPlan iAccountPlan, List<SSNewProject> projects,
            List<SSNewResultUnit> resultUnits) {
        iVoucher = SSVoucherMath.compress(generateUncompressedVoucher(iAccountPlan),
                iAccountPlan.getAccounts(), projects, resultUnits);
        return iVoucher;
    }

    /** Builds journal rows before account grouping can hide unresolved accounts. */
    public SSVoucher generateUncompressedVoucher(SSAccountPlan iAccountPlan) {
        String iDescription = SSBundle.getBundle().getString(
                "outpaymentframe.voucherdescription");


        BigDecimal iSum = SSOutpaymentMath.getSum(this);
        BigDecimal iCurrencyRateDifference = SSOutpaymentMath.getCurrencyRateDifference(
                this);
        BigDecimal iDifferenceSum = iDifference == null ? BigDecimal.ZERO
                : SSVoucherMath.getCreditMinusDebetSum(iDifference, iAccountPlan.getAccounts());

        iSum = iSum.add(iCurrencyRateDifference);
        iSum = iSum.add(iDifferenceSum);

        iVoucher = new SSVoucher(0, SSDateUtil.today());
        iVoucher.setDescription(String.format(iDescription, iNumber));

        // Add the sum
        iVoucher.addVoucherRow(
                getDefaultAccount(iAccountPlan, SSDefaultAccount.SupplierDebt).orElse(null), iSum);

        // Add the currency change if not zero
        if (iCurrencyRateDifference.signum() > 0) {
            iVoucher.addVoucherRow(
                    getDefaultAccount(iAccountPlan, SSDefaultAccount.CurrencyProfit).orElse(null),
                    iCurrencyRateDifference.negate());
        } else {
            iVoucher.addVoucherRow(
                    getDefaultAccount(iAccountPlan, SSDefaultAccount.CurrencyLoss).orElse(null),
                    iCurrencyRateDifference.negate());
        }

        // Add all rows from the difference voucher
        if (iDifference != null) {
            for (SSVoucherRow iVoucherRow : iDifference.getRows()) {
                iVoucher.addVoucherRow(new SSVoucherRow(iVoucherRow));
            }
        }

        // Add all sales payments
        for (SSOutpaymentRow iRow : iRows) {
            SSVoucherRow iVoucherRow = new SSVoucherRow();

            BigDecimal iValue = SSOutpaymentMath.convertToLocal(iRow, iRow.getValue());

            iVoucherRow.setValue(iValue.negate());
            iVoucherRow.setAccount(
                    getDefaultAccount(iAccountPlan, SSDefaultAccount.OutPayment).orElse(null));

            iVoucher.addVoucherRow(iVoucherRow);
        }

        return iVoucher;
    }

    /**
     * Custom deserialization to handle backward compatibility.
     * Pre-migration serialized streams stored {@code iDate} as {@code java.util.Date}.
     * This method reads it as a raw object and converts via
     * {@link SSDateUtil#readLocalDate(Object)}.
     */
    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = in.readFields();
        iNumber = (Integer) fields.get("iNumber", null);
        iDate = SSDateUtil.readLocalDate(fields.get("iDate", null));
        iText = (String) fields.get("iText", null);
        iRows = (List<SSOutpaymentRow>) fields.get("iRows", null);
        iVoucher = (SSVoucher) fields.get("iVoucher", null);
        iDifference = (SSVoucher) fields.get("iDifference", null);
        iEntered = fields.get("iEntered", false);
        iDefaultAccounts = (Map<SSDefaultAccount, Integer>) fields.get("iDefaultAccounts", null);
    }

}
