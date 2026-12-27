package se.swedsoft.bookkeeping.print.report;


import org.fribok.bookkeeping.service.report.NormalizedOwnReportCalculation;
import se.swedsoft.bookkeeping.calc.SSOwnReportCalculator;
import se.swedsoft.bookkeeping.calc.data.SSOwnReportAccountGroup;
import se.swedsoft.bookkeeping.calc.data.SSOwnReportAccountSchema;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.SSOwnReport;
import se.swedsoft.bookkeeping.data.SSOwnReportRow;
import se.swedsoft.bookkeeping.data.common.SSHeadingType;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportAccountRow;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;


/**
 * Date: 2006-feb-17
 * Time: 09:25:44
 */
public class SSOwnReportPrinter extends SSPrinter {

    private static ResourceBundle bundle = SSBundle.getBundle();

    SSOwnReport iOwnReport;
    SSNewProject iProject;
    SSNewResultUnit iResultUnit;

    private final NormalizedOwnReportCalculation.Figures normalizedFigures;

    SSOwnReportAccountSchema iAccountSchema;

    LocalDate iDateFrom;

    LocalDate iDateTo;

    Map<Integer, String> iSummaries;

    /**
     *
     * @param pFrom
     * @param pTo
     * @param pOwnReport
     */

    public SSOwnReportPrinter(LocalDate pFrom, LocalDate pTo, SSOwnReport pOwnReport) {
        normalizedFigures = null;
        iDateFrom = pFrom;
        iDateTo = pTo;
        iOwnReport = pOwnReport;

        iProject = iOwnReport.getProjectNr() == null
                ? null
                : SSDB.getInstance().getProject(iOwnReport.getProjectNr()).orElse(null);
        iResultUnit = iOwnReport.getResultUnitNr() == null
                ? null
                : SSDB.getInstance().getResultUnit(iOwnReport.getResultUnitNr()).orElse(null);

        initializeTemplates();
    }

    /** Renders a captured normalized report without consulting the active database or selection. */
    public SSOwnReportPrinter(String companyName, int lastVoucherNumber,
            NormalizedOwnReportCalculation.Figures figures, String projectName, String resultUnitName) {
        super(companyName, lastVoucherNumber);
        normalizedFigures = Objects.requireNonNull(figures, "figures");
        iDateFrom = figures.from();
        iDateTo = figures.to();
        iOwnReport = new SSOwnReport();
        iOwnReport.setName(figures.definition().summary().name());
        for (var heading : figures.definition().headings()) {
            var row = new SSOwnReportRow();
            row.setHeading(heading.text());
            if (heading.type() != null) row.setType(SSHeadingType.valueOf(heading.type()));
            for (var account : heading.accounts()) {
                if (account.accountNumber() != null) {
                    var snapshot = new SSAccount(account.accountNumber());
                    snapshot.setDescription(account.description());
                    row.getAccountRows().add(new SSOwnReportAccountRow(snapshot, Map.of()));
                }
            }
            iOwnReport.getHeadings().add(row);
        }
        initializeTemplates();
        var summary = figures.definition().summary();
        if (summary.projectNumber() != null) setDimensionLabel("projectperiod", projectName);
        if (summary.resultUnitNumber() != null) setDimensionLabel("resultunitperiod", resultUnitName);
    }

    private void initializeTemplates() {
        iAccountSchema = SSOwnReportAccountSchema.getSchema(iOwnReport);

        iSummaries = new HashMap<>();

        setPageHeader("header_period.jrxml");
        setColumnHeader("resultcolumns.jrxml");
        setDetail("resultown.jrxml");
        setSummary("resultown.jrxml");
    }

    /**
     * Gets the title file for this repport
     *
     * @return
     */
    @Override
    public String getTitle() {
        return iOwnReport.getName();
    }

    /**
     *
     * @param iRow
     * @param iLastVisibleRow
     * @return
     */
    private int getSummaryGroup(ResultRow iRow, ResultRow iLastVisibleRow) {
        int iSummaryGroup = -1;

        for (Integer iSummary : iSummaries.keySet()) {
            if (iRow.getLevelGroup(1) == iSummary) {
                iSummaryGroup = iSummary;
                break;
            }
        }
        return iSummaryGroup;

        /* if(iRow.getLevelGroup(1) >= 1  &&  iRow.getLevelGroup(1) <= 5  ) iSummaryGroup = 1;
         if(iRow.getLevelGroup(1) >= 6  &&  iRow.getLevelGroup(1) <= 7  ) iSummaryGroup = 2;
         if(iRow.getLevelGroup(1) >= 8  &&  iRow.getLevelGroup(1) <= 9  ) iSummaryGroup = 3;
         if(iRow.getLevelGroup(1) >= 10 &&  iRow.getLevelGroup(1) <= 10 ) iSummaryGroup = 4;
         if(iRow.getLevelGroup(1) >= 11 &&  iRow.getLevelGroup(1) <= 11 ) iSummaryGroup = 5;
         if(iRow.getLevelGroup(1) >= 12 &&  iRow.getLevelGroup(1) <= 12 ) iSummaryGroup = 6;*/

        /* if(iLastVisibleSummaryGroup != iSummaryGroup){
         if(iLastVisibleRow != null) iLastVisibleRow.iSummaryGroup = iLastVisibleSummaryGroup;

         iLastVisibleSummaryGroup = iSummaryGroup;

         return -1;
         } else {
         return -1;
         } */
    }

    /**
     * @return SSDefaultTableModel
     */
    @Override
    protected SSDefaultTableModel getModel() {

        addParameter("dateFrom", iDateFrom);
        addParameter("dateTo", iDateTo);

        if (normalizedFigures == null) {
            if (iProject != null) setDimensionLabel("projectperiod", iProject.getName());
            if (iResultUnit != null) setDimensionLabel("resultunitperiod", iResultUnit.getName());
            SSOwnReportCalculator calculator = getCalculator();
            calculator.calculate();
            getColumns(calculator);
        } else {
            setColumnLabels();
            iColumn1 = accountAmounts(normalizedFigures.budget());
            iColumn2 = accountAmounts(normalizedFigures.actual());
            iColumn3 = accountAmounts(normalizedFigures.deviation());
        }

        List<SSOwnReportAccountGroup> iResultGroups = iAccountSchema.getResultGroups();

        getSummaries(iResultGroups);

        List<ResultRow> iRows = new LinkedList<>();

        ResultRow iLastVisibleRow = null;

        for (SSOwnReportAccountGroup iResultGroup: iResultGroups) {
            List<ResultRow> iCurrentRows = getRows(iResultGroup, 0);

            for (ResultRow iRow: iCurrentRows) {
                SSAccount iAccount = iRow.iAccount;

                boolean isColumn1 = iColumn1 != null && iColumn1.containsKey(iAccount);
                boolean isColumn2 = iColumn2 != null && iColumn2.containsKey(iAccount);
                boolean isColumn3 = iColumn3 != null && iColumn3.containsKey(iAccount);

                // Only add the row if any field from the result report is not null
                if (isColumn1 || isColumn2 || isColumn3) {
                    iRows.add(iRow);

                    // if( iRow.iSummaryGroup != -1) iLastVisibleSummaryGroup = iRow.iSummaryGroup;

                    iRow.iSummaryGroup = getSummaryGroup(iRow, iLastVisibleRow);

                    iLastVisibleRow = iRow;
                }
            }
        }

        SSDefaultTableModel<ResultRow> iModel = new SSDefaultTableModel<>() {

            @Override
            public Class<?> getType() {
                return ResultRow.class;

            }

            public Object getValueAt(int rowIndex, int columnIndex) {
                ResultRow iRow = getObject(rowIndex);

                SSAccount iAccount = iRow.iAccount;

                Object value = null;

                switch (columnIndex) {
                case 0:
                    // account.number
                    value = iAccount.getNumber();
                    break;

                case 1:
                    // account.description
                    value = iAccount.getDescription();
                    break;

                case 2:
                    // account.group.1
                    value = iRow.getLevelGroup(0);
                    break;

                case 3:
                    // account.group.2
                    value = iRow.getLevelGroup(1);
                    break;

                case 4:
                    // account.value.1
                    value = (iColumn1 == null) ? null : iColumn1.get(iAccount);
                    break;

                case 5:
                    // account.value.2
                    value = (iColumn2 == null) ? null : iColumn2.get(iAccount);
                    break;

                case 6:
                    // account.value.3
                    value = (iColumn3 == null) ? null : iColumn3.get(iAccount);
                    break;

                case 7:
                    // group.1.title
                    value = iRow.iLevelGroups[0] != null
                            ? iRow.iLevelGroups[0].getName()
                            : "";
                    break;

                case 8:
                    // group.2.title
                    value = iRow.iLevelGroups[1] != null
                            ? iRow.iLevelGroups[1].getName()
                            : "";
                    break;

                case 9:
                    // group.1.sumtitle
                    value = iRow.iLevelGroups[0] != null
                            ? iRow.iLevelGroups[0].getSumTitle()
                            : "";
                    break;

                case 10:
                    // group.2.sumtitle
                    value = iRow.iLevelGroups[1] != null
                            ? iRow.iLevelGroups[1].getSumTitle()
                            : "";
                    break;

                case 11:
                    // summary.index
                    value = iRow.iSummaryGroup;
                    break;

                case 12:
                    // summary.title
                    value = iSummaries.get(iRow.iSummaryGroup);
                    break;
                }

                return value;
            }

        };

        iModel.addColumn("account.number");
        iModel.addColumn("account.description");
        iModel.addColumn("account.group.1");
        iModel.addColumn("account.group.2");

        iModel.addColumn("account.value.1");
        iModel.addColumn("account.value.2");
        iModel.addColumn("account.value.3");

        iModel.addColumn("group.1.title");
        iModel.addColumn("group.2.title");

        iModel.addColumn("group.1.sumtitle");
        iModel.addColumn("group.2.sumtitle");

        iModel.addColumn("summary.index");
        iModel.addColumn("summary.title");

        iModel.setObjects(iRows);

        return iModel;
    }

    /**
     *
     * @return iCalculator
     */
    protected SSOwnReportCalculator getCalculator() {
        return new SSOwnReportCalculator(getLocalDateFrom(), getLocalDateTo(), iOwnReport, iProject,
                iResultUnit);
    }

    protected LocalDate getLocalDateFrom() {
        return iDateFrom;
    }

    protected LocalDate getLocalDateTo() {
        return iDateTo;
    }

    protected Map<SSAccount, BigDecimal> iColumn1;
    protected Map<SSAccount, BigDecimal> iColumn2;
    protected Map<SSAccount, BigDecimal> iColumn3;

    /**
     *
     * @param iCalculator
     */
    protected void getColumns(SSOwnReportCalculator iCalculator) {

        setColumnLabels();
        iColumn1 = iCalculator.getChangeBudget();
        iColumn2 = iCalculator.getChangePeriod();
        iColumn3 = iCalculator.getDeviation(iColumn1, iColumn2);
    }

    private void setColumnLabels() {
        addParameter("column.text.1", bundle.getString("resultreport.column.4"));
        addParameter("column.text.2", bundle.getString("resultreport.column.1"));
        addParameter("column.text.3", bundle.getString("resultreport.column.5"));
    }

    private void setDimensionLabel(String key, String name) {
        addParameter("periodTitle", bundle.getString("resultreport." + key));
        addParameter("periodText", name);
    }

    private static Map<SSAccount, BigDecimal> accountAmounts(Map<Integer, BigDecimal> amounts) {
        Map<SSAccount, BigDecimal> result = new HashMap<>();
        amounts.forEach((number, amount) -> result.put(new SSAccount(number), amount));
        return result;
    }

    private List<ResultRow> getRows(SSOwnReportAccountGroup iGroup, int iLevel) {
        List<SSAccount> iGroupAccounts = iGroup.getAccounts();

        List<ResultRow> iRows = new LinkedList<>();

        // This is a leaf node, add this node's groups to the list
        if (iGroup.getGroups() == null && iGroup.getAccounts() != null) {

            for (SSAccount iAccount: iGroupAccounts) {
                ResultRow iRow = new ResultRow();

                iRow.iAccount = iAccount;
                iRow.iLevelGroups[iLevel] = iGroup;

                iRows.add(iRow);
            }
        } else if (iGroup.getGroups() != null) {
            for (SSOwnReportAccountGroup iBalanceGroup: iGroup.getGroups()) {
                iRows.addAll(getRows(iBalanceGroup, iLevel + 1));
            }
            for (ResultRow iRow: iRows) {
                iRow.iLevelGroups[iLevel] = iGroup;
            }

        }
        return iRows;
    }

    private void getSummaries(List<SSOwnReportAccountGroup> iGroups) {
        for (SSOwnReportAccountGroup iGroup : iGroups) {
            if (iGroup.getGroups() != null) {
                for (SSOwnReportAccountGroup iBalanceGroup: iGroup.getGroups()) {
                    if (iBalanceGroup.getAccounts() == null) {
                        iSummaries.put(iBalanceGroup.getId(), iBalanceGroup.getName());
                    }
                }
            }
        }
    }

    private class ResultRow {

        SSAccount iAccount;

        SSOwnReportAccountGroup[] iLevelGroups = new SSOwnReportAccountGroup[2];

        Integer iSummaryGroup;

        public int getLevelGroup(int iLevel) {
            if (iLevelGroups[iLevel] == null) {
                return -1;
            }

            return iLevelGroups[iLevel].getId();
        }

        @Override
        public String toString() {
            final StringBuilder sb = new StringBuilder();

            sb.append("se.swedsoft.bookkeeping.print.report.SSOwnReportPrinter.ResultRow");
            sb.append("{iAccount=").append(iAccount);
            sb.append(", iLevelGroups=").append(
                    iLevelGroups == null ? "null" : Arrays.asList(iLevelGroups).toString());
            sb.append(", iSummaryGroup=").append(iSummaryGroup);
            sb.append('}');
            return sb.toString();
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.report.SSOwnReportPrinter");
        sb.append("{iAccountSchema=").append(iAccountSchema);
        sb.append(", iColumn1=").append(iColumn1);
        sb.append(", iColumn2=").append(iColumn2);
        sb.append(", iColumn3=").append(iColumn3);
        sb.append(", iDateFrom=").append(iDateFrom);
        sb.append(", iDateTo=").append(iDateTo);
        sb.append(", iOwnReport=").append(iOwnReport);
        sb.append(", iProject=").append(iProject);
        sb.append(", iResultUnit=").append(iResultUnit);
        sb.append(", iSummaries=").append(iSummaries);
        sb.append('}');
        return sb.toString();
    }
}
