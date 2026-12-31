package se.swedsoft.bookkeeping.print.dialog;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.time.LocalDate;


/**
 * $Id$
 *
 */
public class SSResultPrinterSetupPanel {

    /** Creates the report setup controls. */
    public SSResultPrinterSetupPanel() {
        initializeUi();
    }
    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSDateChooser iTo;

    private SSDateChooser iFrom;

    private JCheckBox iBudgetCheckbox;

    private JCheckBox iLastyearCheckBox;

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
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
     * @param to
     */
    public void setTo(LocalDate to) {
        iTo.setLocalDate(to);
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
     * @param from
     */
    public void setFrom(LocalDate from) {
        iFrom.setLocalDate(from);
    }

    /**
     *
     * @param pPrintBudget
     */
    public void setPrintBudget(boolean pPrintBudget) {
        iBudgetCheckbox.setSelected(pPrintBudget);
    }

    /**
     *
     * @return
     */
    public boolean getPrintBudget() {
        return iBudgetCheckbox.isSelected();
    }

    /**
     *
     * @param pLastyear
     */
    public void setPrintLastyear(boolean pLastyear) {
        iLastyearCheckBox.setSelected(pLastyear);
    }

    /**
     *
     * @return
     */
    public boolean getPrintLastyear() {
        return iLastyearCheckBox.isSelected();
    }

    /**
     *
     * @param pLastyearEnabled
     */
    public void setPrintLastyearEnabled(boolean pLastyearEnabled) {
        iLastyearCheckBox.setEnabled(pLastyearEnabled);
    }

    /**
     *
     * @param iListener
     */
    public void addCancelActionListener(ActionListener iListener) {
        iButtonPanel.addCancelActionListener(iListener);
    }

    /**
     *
     * @param iListener
     */
    public void addOkActionListener(ActionListener iListener) {
        iButtonPanel.addOkActionListener(iListener);
    }

    public SSButtonPanel getButtonPanel() {
	return iButtonPanel;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSResultPrinterSetupPanel");
        sb.append("{iBudgetCheckbox=").append(iBudgetCheckbox);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iFrom=").append(iFrom);
        sb.append(", iLastyearCheckBox=").append(iLastyearCheckBox);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTo=").append(iTo);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), 8, 0, false, false));
        ((Component)jPanel2).setEnabled(true);
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("report.perioddialog.start"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iFrom = new SSDateChooser();
        jPanel2.add(this.iFrom, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                new Dimension(180, -1), null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("report.perioddialog.end"));
        jPanel2.add(jLabel2, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTo = new SSDateChooser();
        jPanel2.add(this.iTo, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(180, -1), null, null));
        this.iBudgetCheckbox = new JCheckBox();
        SwingText.setButton(this.iBudgetCheckbox, SSBundle.getBundle().getString("resultreport.dialog.budget"));
        jPanel2.add(this.iBudgetCheckbox, new GridConstraints(2, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        this.iLastyearCheckBox = new JCheckBox();
        SwingText.setButton(this.iLastyearCheckBox, SSBundle.getBundle().getString("resultreport.dialog.lastyear"));
        jPanel2.add(this.iLastyearCheckBox, new GridConstraints(3, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
