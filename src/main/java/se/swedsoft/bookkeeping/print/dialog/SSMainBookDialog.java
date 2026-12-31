package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSAccountMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.project.util.SSProjectTableModel;
import se.swedsoft.bookkeeping.gui.resultunit.util.SSResultUnitTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;


/**
 * Date: 2006-feb-07
 * Time: 16:14:10
 */
public class SSMainBookDialog extends SSDialog {

    private JPanel iPanel;

    private SSDateChooser iFromDate;

    private SSDateChooser iToDate;

    private SSTableComboBox<SSAccount> iToAccount;

    private SSTableComboBox<SSAccount> iFromAccount;

    private SSButtonPanel iButtonPanel;

    private JCheckBox iCheckProject;
    private JCheckBox iCheckResultunit;

    private SSTableComboBox<SSNewProject> iProject;
    private SSTableComboBox<SSNewResultUnit> iResultunit;

    /**
     *
     * @param iMainFrame
     */
    public SSMainBookDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("mainbookreport.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        iProject.setModel(SSProjectTableModel.getDropDownModel());
        iResultunit.setModel(SSResultUnitTableModel.getDropDownModel());

        iFromAccount.setModel(SSAccountTableModel.getDropDownModel());
        iFromAccount.setSearchColumns(0);

        iToAccount.setModel(SSAccountTableModel.getDropDownModel());
        iToAccount.setSearchColumns(0);

        iFromAccount.setSelected(
                SSAccountMath.getFirstAccount(SSDB.getInstance().getAccounts()));
        iToAccount.setSelected(
                SSAccountMath.getLastAccount(SSDB.getInstance().getAccounts()));

        iCheckProject.addActionListener(this);
        iCheckResultunit.addActionListener(this);

        actionPerformed(null);
    }

    /**
     *
     * @param pDateFrom
     */
    public void setDateFrom(LocalDate pDateFrom) {
        iFromDate.setLocalDate(pDateFrom);
    }

    /**
     *
     * @param pDateTo
     */
    public void setDateTo(LocalDate pDateTo) {
        iToDate.setLocalDate(pDateTo);
    }

    /**
     *
     * @return
     */
    public SSAccount getAccountFrom() {
        return iFromAccount.getSelected();
    }

    /**
     *
     * @return
     */
    public SSAccount getAccountTo() {

        return iToAccount.getSelected();
    }

    /**
     *
     * @return
     */
    public LocalDate getDateFrom() {
        return iFromDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public LocalDate getDateTo() {
        return iToDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public SSNewProject getProject() {
        if (iCheckProject.isSelected()) {
            return iProject.getSelected();
        } else {
            return null;
        }
    }

    /**
     *
     * @return
     */
    public SSNewResultUnit getResultUnit() {
        if (iCheckResultunit.isSelected()) {
            return iResultunit.getSelected();
        } else {
            return null;
        }
    }

    /**
     *
     * @return
     */
    public boolean isProjectSelected() {
        return iCheckProject.isSelected();
    }

    /**
     *
     * @return
     */
    public boolean isResultUnitSelected() {
        return iCheckResultunit.isSelected();
    }

    /**
     *
     * @param l
     */
    public void addOkActionListener(ActionListener l) {
        iButtonPanel.addOkActionListener(l);
    }

    /**
     *
     * @param l
     */
    public void addCancelActionListener(ActionListener l) {
        iButtonPanel.addCancelActionListener(l);
    }

    /**
     * Invoked when an action occurs.
     */
    @Override
    public void actionPerformed(ActionEvent e) {
        iProject.setEnabled(iCheckProject.isSelected());
        iResultunit.setEnabled(iCheckResultunit.isSelected());
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSMainBookDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCheckProject=").append(iCheckProject);
        sb.append(", iCheckResultunit=").append(iCheckResultunit);
        sb.append(", iFromAccount=").append(iFromAccount);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProject=").append(iProject);
        sb.append(", iResultunit=").append(iResultunit);
        sb.append(", iToAccount=").append(iToAccount);
        sb.append(", iToDate=").append(iToDate);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(6, 4, new Insets(4, 4, 4, 4), 4, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel, new GridConstraints(3, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iToDate).setEnabled(true);
        jPanel2.add(this.iToDate, new GridConstraints(4, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel2, new GridConstraints(4, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iToAccount = new SSTableComboBox<>();
        jPanel2.add(this.iToAccount, new GridConstraints(3, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iFromAccount = new SSTableComboBox<>();
        jPanel2.add(this.iFromAccount, new GridConstraints(3, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("mainbookreport.dialog.description"));
        jPanel2.add(jLabel3, new GridConstraints(0, 0, 1, 4, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("mainbookreport.dialog.account"));
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("mainbookreport.dialog.date"));
        jPanel2.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCheckProject = new JCheckBox();
        SwingText.setButton(this.iCheckProject, SSBundle.getBundle().getString("mainbookreport.dialog.project"));
        jPanel2.add(this.iCheckProject, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckResultunit = new JCheckBox();
        SwingText.setButton(this.iCheckResultunit, SSBundle.getBundle().getString("mainbookreport.dialog.resultunit"));
        jPanel2.add(this.iCheckResultunit, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iProject = new SSTableComboBox<>();
        jPanel2.add(this.iProject, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iResultunit = new SSTableComboBox<>();
        jPanel2.add(this.iResultunit, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
