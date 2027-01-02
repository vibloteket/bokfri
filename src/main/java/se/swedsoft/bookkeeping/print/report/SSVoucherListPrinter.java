package se.swedsoft.bookkeeping.print.report;


import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.SSVoucherRow;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;
import se.swedsoft.bookkeeping.print.util.SSDefaultJasperDataSource;

import java.util.Collections;
import java.util.List;


/**
 * Date: 2006-feb-16
 * Time: 15:04:00
 */
public class SSVoucherListPrinter extends SSPrinter {

    private final List<SSVoucher> iVouchers;
    private final List<SSAccount> accounts;
    private final SSNewCompany company;
    private final SSNewAccountingYear year;

    private SSVoucherRowPrinter iPrinter;

    private SSDefaultJasperDataSource iDataSource;

    /**
     *
     * @param pVouchers The vouchers
     */
    public SSVoucherListPrinter(List<SSVoucher> pVouchers) {
        iVouchers = pVouchers;
        accounts = null;
        company = null;
        year = null;
        configure();
    }

    /** Detached format-3 snapshot, using the same layout without consulting legacy selection. */
    public SSVoucherListPrinter(List<SSVoucher> vouchers, SSNewCompany company, SSNewAccountingYear year) {
        super(company, year);
        this.iVouchers = vouchers;
        this.company = company;
        this.year = year;
        this.accounts = List.copyOf(year.getAccounts());
        configure();
    }

    private void configure() {

        setPageHeader("header_period.jrxml");

        setDetail("voucherlist.jrxml");
        setColumnHeader("voucherlist.jrxml");
        setSummary("voucherlist.jrxml");
    }

    /**
     * Gets the title file for this repport
     *
     * @return
     */
    @Override
    public String getTitle() {
        return SSBundle.getBundle().getString("voucherlistreport.title");
    }

    /**
     * @return SSDefaultTableModel
     */
    @Override
    protected SSDefaultTableModel getModel() {
        iPrinter = accounts == null ? new SSVoucherRowPrinter() : new SSVoucherRowPrinter(company, year);
        iPrinter.generateReport();

        addParameter("Report", iPrinter.getReport());
        addParameter("Parameters", iPrinter.getParameters());

        iDataSource = new SSDefaultJasperDataSource(iPrinter.getModel());

        SSDefaultTableModel<SSVoucher> iModel = new SSDefaultTableModel<>() {

            @Override
            public Class<?> getType() {
                return SSInvoice.class;
            }

            public Object getValueAt(int rowIndex, int columnIndex) {
                Object value = null;

                SSVoucher iVoucher = getObject(rowIndex);

                switch (columnIndex) {
                case 0:
                    value = iVoucher.getNumber();
                    break;

                case 1:
                    value = formatReportDate(iVoucher.getLocalDate());
                    break;

                case 2:
                    value = iVoucher.getDescription();
                    break;

                case 3:
                    value = accounts == null ? SSVoucherMath.getDebetSum(iVoucher)
                            : SSVoucherMath.getDebetSum(iVoucher, accounts);
                    break;

                case 4:
                    value = accounts == null ? SSVoucherMath.getCreditSum(iVoucher)
                            : SSVoucherMath.getCreditSum(iVoucher, accounts);
                    break;

                case 5:
                    iPrinter.setRows(iVoucher.getRows());

                    iDataSource.reset();

                    value = iDataSource;
                    break;
                }

                return value;
            }
        };

        iModel.addColumn("voucher.number");
        iModel.addColumn("voucher.date");
        iModel.addColumn("voucher.description");
        iModel.addColumn("voucher.debet");
        iModel.addColumn("voucher.credet");

        iModel.addColumn("voucher.rows");

        Collections.sort(iVouchers, (o1, o2) -> o1.getNumber() - o2.getNumber());

        iModel.setObjects(iVouchers);

        return iModel;
    }

    private class SSVoucherRowPrinter extends SSPrinter {

        private SSDefaultTableModel<SSVoucherRow> iModel;

        /**
         *
         */
        public SSVoucherRowPrinter() {
            configureRows();
        }

        SSVoucherRowPrinter(SSNewCompany company, SSNewAccountingYear year) {
            super(company, year);
            configureRows();
        }

        private void configureRows() {
            setMargins(0, 0, 0, 0);

            setDetail("voucherlist.rows.jrxml");
            setSummary("voucherlist.rows.jrxml");

            iModel = new SSDefaultTableModel<>() {

                @Override
                public Class<?> getType() {
                    return SSVoucherRow.class;
                }

                public Object getValueAt(int rowIndex, int columnIndex) {
                    Object value = null;

                    SSVoucherRow iRow = getObject(rowIndex);
                    SSAccount account = columnIndex > 1 ? null
                            : accounts == null ? iRow.getAccount() : iRow.getAccount(accounts);

                    switch (columnIndex) {
                    case 0:
                        value = account == null
                                ? null
                                : account.getNumber();
                        break;

                    case 1:
                        value = account == null
                                ? null
                                : account.getDescription();
                        break;

                    case 2:
                        value = iRow.getDebet();
                        break;

                    case 3:
                        value = iRow.getCredit();
                        break;

                    case 4:
                        value = accounts != null ? iRow.getProjectNr() : iRow.getProject() == null
                                ? null
                                : iRow.getProject().getNumber();
                        break;

                    case 5:
                        value = accounts != null ? iRow.getResultUnitNr() : iRow.getResultUnit() == null
                                ? null
                                : iRow.getResultUnit().getNumber();
                        break;

                    case 6:
                        value = iRow.isAdded();
                        break;

                    case 7:
                        value = iRow.isCrossed();
                        break;

                    }

                    return value;
                }
            };

            iModel.addColumn("voucherrow.account");
            iModel.addColumn("voucherrow.description");
            iModel.addColumn("voucherrow.debet");
            iModel.addColumn("voucherrow.credet");
            iModel.addColumn("voucherrow.project");
            iModel.addColumn("voucherrow.resultunit");
            iModel.addColumn("voucherrow.isadded");
            iModel.addColumn("voucherrow.iscrossed");
        }

        /**
         * Gets the data model for this report
         *
         * @return SSDefaultTableModel
         */
        @Override
        protected SSDefaultTableModel getModel() {
            return iModel;
        }

        /**
         * Gets the title for this report
         *
         * @return The title
         */
        @Override
        public String getTitle() {
            return null;
        }

        /**
         *
         * @param iRows
         */
        public void setRows(List<SSVoucherRow> iRows) {

            iModel.setObjects(iRows);
        }

        @Override
        public String toString() {
            final StringBuilder sb = new StringBuilder();

            sb.append(
                    "se.swedsoft.bookkeeping.print.report.SSVoucherListPrinter.SSVoucherRowPrinter");
            sb.append("{iModel=").append(iModel);
            sb.append('}');
            return sb.toString();
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.report.SSVoucherListPrinter");
        sb.append("{iDataSource=").append(iDataSource);
        sb.append(", iPrinter=").append(iPrinter);
        sb.append(", iVouchers=").append(iVouchers);
        sb.append('}');
        return sb.toString();
    }
}
