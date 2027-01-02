package se.swedsoft.bookkeeping.print.report;


import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static se.swedsoft.bookkeeping.print.ReportLayout.STARTINGAMOUNT;


/**
 * Date: 2006-feb-16
 * Time: 10:34:40
 */
public class SSStartingAmountPrinter extends SSPrinter {

    private Map<SSAccount, BigDecimal> iInBalance;
    private LocalDate iFrom;
    private LocalDate iTo;

    /**
     *
     */
    public SSStartingAmountPrinter() {
        this(SSDB.getInstance().getCurrentYear());
    }

    /**
     *
     * @param iAccountingYear
     */
    public SSStartingAmountPrinter(SSNewAccountingYear iAccountingYear) {
        this(iAccountingYear.getInBalance(), iAccountingYear.getLocalFrom(),
                iAccountingYear.getLocalTo());
    }

    /**
     *
     * @param iInBalance
     * @param iFrom
     * @param iTo
     */
    public SSStartingAmountPrinter(Map<SSAccount, BigDecimal> iInBalance, LocalDate iFrom, LocalDate iTo) {
        this.iInBalance = iInBalance;
        this.iFrom = iFrom;
        this.iTo = iTo;

        setReportLayout(STARTINGAMOUNT);
    }

    /**
     * Gets the title file for this repport
     *
     * @return
     */
    @Override
    public String getTitle() {
        return SSBundle.getBundle().getString("inbalancereport.title");
    }

    /**
     * @return SSDefaultTableModel
     */
    @Override
    protected SSDefaultTableModel getModel() {
        addParameter("dateFrom", iFrom);
        addParameter("dateTo", iTo);

        List<SSAccount> iAccounts = new LinkedList<>();

        // Extract all accounts
        for (SSAccount iAccount: iInBalance.keySet()) {
            iAccounts.add(iAccount);
        }

        SSDefaultTableModel<SSAccount> iModel = new SSDefaultTableModel<>() {

            @Override
            public Class<?> getType() {
                return SSAccount.class;

            }

            public Object getValueAt(int rowIndex, int columnIndex) {
                SSAccount iAccount = getObject(rowIndex);

                Object value = null;

                switch (columnIndex) {
                case 0:
                    value = iAccount.getNumber();
                    break;

                case 1:
                    value = iAccount.getDescription();
                    break;

                case 2:
                    value = iInBalance.get(iAccount);
                    break;
                }

                return value;
            }

        };

        iModel.addColumn("account");
        iModel.addColumn("description");
        iModel.addColumn("inbalance");

        Collections.sort(iAccounts, (o1, o2) -> o1.getNumber() - o2.getNumber());

        iModel.setObjects(iAccounts);

        return iModel;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.report.SSStartingAmountPrinter");
        sb.append("{iFrom=").append(iFrom);
        sb.append(", iInBalance=").append(iInBalance);
        sb.append(", iTo=").append(iTo);
        sb.append('}');
        return sb.toString();
    }
}
