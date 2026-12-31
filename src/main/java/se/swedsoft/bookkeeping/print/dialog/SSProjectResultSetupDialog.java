package se.swedsoft.bookkeeping.print.dialog;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.project.util.SSProjectTableModel;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.List;


/**
 * $Id$
 *
 */
public class SSProjectResultSetupDialog extends SSDialog {

    private SSButtonPanel iButtonPanel;

    private JRadioButton iRadioAll;

    private JRadioButton iRadioSingle;

    private SSDateChooser iFrom;

    private SSDateChooser iTo;

    private SSTableComboBox<SSNewProject> iProjects;

    private JPanel iPanel;

    /**
     *
     * @param iFrame
     * @param title
     */
    public SSProjectResultSetupDialog(JFrame iFrame, String title) {
        super(iFrame, title);

        initializeUi();
        setPanel(iPanel);

        iRadioSingle.addChangeListener(e -> iProjects.setEnabled(iRadioSingle.isSelected()));

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iRadioAll);
        iGroup.add(iRadioSingle);

        iProjects.setModel(SSProjectTableModel.getDropDownModel());
        iProjects.setSelected(iProjects.getFirst());

        LocalDate iFrom = SSDateUtil.today();
        LocalDate iTo = SSDateUtil.today();

        List<SSNewAccountingYear> iYears = SSDB.getInstance().getYears();

        for (SSNewAccountingYear iYear : iYears) {
            if (iFrom.isAfter(iYear.getLocalFrom())) {
                iFrom = iYear.getLocalFrom();
            }
            if (iTo.isBefore(iYear.getLocalTo())) {
                iTo = iYear.getLocalTo();
            }
        }
        this.iFrom.setLocalDate(iFrom);
        this.iTo.setLocalDate(iTo);
    }

    /**
     *
     * @param pDate
     */
    public void setFrom(LocalDate pDate) {
        iFrom.setLocalDate(pDate);
    }

    /**
     *
     * @param pDate
     */
    public void setTo(LocalDate pDate) {
        iTo.setLocalDate(pDate);
    }

    /**
     *
     * @return
     */
    public LocalDate getFrom() {
        return iFrom.getLocalDate();
    }

    /**
     *
     * @return
     */
    public LocalDate getTo() {
        return iTo.getLocalDate();
    }

    /**
     *
     * @return
     */
    public SSNewProject getProject() {
        if (iRadioSingle.isSelected()) {
            return iProjects.getSelected();
        } else {
            return null;
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSProjectResultSetupDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iFrom=").append(iFrom);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProjects=").append(iProjects);
        sb.append(", iRadioAll=").append(iRadioAll);
        sb.append(", iRadioSingle=").append(iRadioSingle);
        sb.append(", iTo=").append(iTo);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), 0, 0, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("report.perioddialog.start"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("report.perioddialog.end"));
        jPanel2.add(jLabel2, new GridConstraints(0, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTo = new SSDateChooser();
        this.iTo.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iTo).setEnabled(true);
        jPanel2.add(this.iTo, new GridConstraints(1, 2, 1, 1, 0, 0, 3, 3,
                new Dimension(160, -1), null, null));
        this.iFrom = new SSDateChooser();
        this.iFrom.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iFrom).setEnabled(true);
        jPanel2.add(this.iFrom, new GridConstraints(1, 0, 1, 1, 0, 0, 3, 3,
                new Dimension(160, -1), null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), 4, 0, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(1, 0, 1, 1, 8, 1, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), "Visa projekt", 0, 0, null, null));
        this.iRadioAll = new JRadioButton();
        this.iRadioAll.setSelected(true);
        this.iRadioAll.setText("Alla oavslutade");
        jPanel3.add(this.iRadioAll, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        this.iRadioSingle = new JRadioButton();
        this.iRadioSingle.setText("Endast:");
        jPanel3.add(this.iRadioSingle, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iProjects = new SSTableComboBox<>();
        ((Component)this.iProjects).setEnabled(false);
        jPanel3.add(this.iProjects, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(3, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
