package se.swedsoft.bookkeeping.gui.accountingyear.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.accountplans.util.SSAccountPlanTableModel;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;


/**
 * Date: 2006-feb-15
 * Time: 12:20:25
 */
public class SSAccountingYearPanel {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    protected SSDateChooser iFrom;

    protected SSDateChooser iTo;

    protected JPanel iAccountPlanPanel;

    protected SSTableComboBox<SSAccountPlan> iAccountPlan;

    protected JRadioButton iRadioUseLast;

    protected JRadioButton iRadioAccountPlan;

    private SSNewAccountingYear iAccountingYear;

    /**
     *
     */
    public SSAccountingYearPanel() {
        initializeUi();
        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iRadioUseLast);
        iGroup.add(iRadioAccountPlan);

        iRadioAccountPlan.addChangeListener(e -> iAccountPlan.setEnabled(iRadioAccountPlan.isSelected()));

        iAccountPlan.setModel(SSAccountPlanTableModel.getDropDownModel());
        iAccountPlan.setSelected(iAccountPlan.getFirst());
    }

    /**
     *
     * @param pAccountingYear
     */
    public void setAccountingYear(SSNewAccountingYear pAccountingYear) {
        iAccountingYear = pAccountingYear;

        iFrom.setLocalDate(iAccountingYear.getLocalFrom());
        iTo.setLocalDate(iAccountingYear.getLocalTo());
        iAccountPlan.setSelected(iAccountingYear.getAccountPlan());
    }

    /**
     *
     * @return
     */
    public SSNewAccountingYear getAccountingYear() {
        iAccountingYear.setLocalFrom(iFrom.getLocalDate());
        iAccountingYear.setLocalTo(iTo.getLocalDate());

        if (iAccountPlanPanel.isVisible()) {
            SSAccountPlan iAccountPlan = getAccountPlan();

            iAccountingYear.setAccountPlan(new SSAccountPlan(iAccountPlan, true));
        }
        return iAccountingYear;
    }

    /**
     *
     * @return
     */
    public SSAccountPlan getAccountPlan() {
        SSNewAccountingYear iLast = SSDB.getInstance().getLastYear().orElse(null);

        if (iRadioUseLast.isSelected() && iLast != null && iLast.getAccountPlan() != null) {
            return iLast.getAccountPlan();
        } else {
            return iAccountPlan.getSelected();
        }

    }

    /**
     * Computes the next accounting year's from and to dates based on the last year,
     * or defaults to the current calendar year if no previous year exists.
     */
    public void setYearFromAndTo() {
        SSNewAccountingYear iLast = SSDB.getInstance().getLastYear().orElse(null);

        iRadioUseLast.setEnabled(iLast != null);
        iRadioAccountPlan.setEnabled(iAccountPlan.getFirst() != null);

        if (iLast == null && iAccountPlan.getFirst() == null) {
            iButtonPanel.getOkButton().setEnabled(false);
            return;
        }

        if (iLast != null) {
            iRadioUseLast.setSelected(true);

            LocalDate lastFrom = iLast.getLocalFrom();
            LocalDate lastTo = iLast.getLocalTo();

            // Compute the length of the last accounting year in months
            // (lastTo + 1 day) - lastFrom gives the exclusive end
            LocalDate lastExclEnd = lastTo.plusDays(1);
            long diffMonths = ChronoUnit.MONTHS.between(lastFrom, lastExclEnd);

            // New year starts on the day after the last year ended
            LocalDate newFrom = lastExclEnd;
            // Set to first day of the month for the start
            newFrom = newFrom.withDayOfMonth(1);

            // New year ends after the same number of months
            LocalDate newTo = newFrom.plusMonths(diffMonths).minusDays(1);

            this.iFrom.setLocalDate(newFrom);
            this.iTo.setLocalDate(newTo);
        } else {
            int year = LocalDate.now().getYear();

            LocalDate yearStart = LocalDate.of(year, 1, 1);
            LocalDate yearEnd = LocalDate.of(year, 12, 31);

            iFrom.setLocalDate(yearStart);
            iTo.setLocalDate(yearEnd);

            iAccountPlan.setSelected(iAccountPlan.getFirst());
        }
    }

    /**
     *
     * @return  The main panel
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     *
     * @param e
     */
    public void addOkAction(ActionListener e) {
        iButtonPanel.addOkActionListener(e);
    }

    /**
     *
     * @param e
     */
    public void addCancelAction(ActionListener e) {
        iButtonPanel.addCancelActionListener(e);
    }

    /**
     *
     * @param iShow
     */
    public void setShowAccountPlanPanel(boolean iShow) {
        iAccountPlanPanel.setVisible(iShow);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.accountingyear.panel.SSAccountingYearPanel");
        sb.append("{iAccountingYear=").append(iAccountingYear);
        sb.append(", iAccountPlan=").append(iAccountPlan);
        sb.append(", iAccountPlanPanel=").append(iAccountPlanPanel);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iFrom=").append(iFrom);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iRadioAccountPlan=").append(iRadioAccountPlan);
        sb.append(", iRadioUseLast=").append(iRadioUseLast);
        sb.append(", iTo=").append(iTo);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("accountingyearpanel.datefrom"));
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iFrom = new SSDateChooser();
        this.iFrom.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel3.add(this.iFrom, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(220, -1), null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("accountingyearpanel.dateto"));
        jPanel3.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTo = new SSDateChooser();
        this.iTo.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iTo).setEnabled(true);
        jPanel3.add(this.iTo, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(220, -1), null, null));
        this.iAccountPlanPanel = new JPanel();
        this.iAccountPlanPanel.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel3.add(this.iAccountPlanPanel, new GridConstraints(2, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        this.iAccountPlanPanel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iRadioUseLast = new JRadioButton();
        this.iRadioUseLast.setInheritsPopupMenu(false);
        this.iRadioUseLast.setSelected(false);
        SwingText.setButton(this.iRadioUseLast, SSBundle.getBundle().getString("accountingyearpanel.uselast"));
        this.iAccountPlanPanel.add(this.iRadioUseLast, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        this.iRadioAccountPlan = new JRadioButton();
        this.iRadioAccountPlan.setSelected(true);
        SwingText.setButton(this.iRadioAccountPlan, SSBundle.getBundle().getString("accountingyearpanel.accountplan"));
        this.iAccountPlanPanel.add(this.iRadioAccountPlan, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iAccountPlan = new SSTableComboBox<>();
        this.iAccountPlanPanel.add(this.iAccountPlan, new GridConstraints(1, 1, 1, 1, 8, 1, 3, 3,
                null, new Dimension(220, -1), null));
    }
}
