package se.swedsoft.bookkeeping.gui.accountplans.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.accountplans.util.SSAccountPlanTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * $Id$
 *
 */
public class SSImportAccountplanDialog extends SSDialog {

    private SSTableComboBox<SSAccountPlan> iAccountPlan;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JCheckBox iCheckSRU;
    private JCheckBox iCheckREC;
    private JCheckBox iCheckVAT;

    /**
     *
     * @param iMainFrame
     */
    public SSImportAccountplanDialog(SSMainFrame iMainFrame) {
        super(iMainFrame,
                SSBundle.getBundle().getString("accountplanframe.importfield.title"));

        initializeUi();
        setLayout(new BorderLayout());
        add(iPanel, BorderLayout.CENTER);

        pack();

        iButtonPanel.addCancelActionListener(e -> {

                setModalResult(JOptionPane.CANCEL_OPTION);
                setVisible(false);

            });

        iButtonPanel.addOkActionListener(e -> {

                setModalResult(JOptionPane.OK_OPTION);
                setVisible(false);

            });

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iAccountPlan.setModel(SSAccountPlanTableModel.getDropDownModel());
        iAccountPlan.setSelected(iAccountPlan.getFirst());
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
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
     *
     * @return
     */
    public SSAccountPlan geAccountPlan() {
        return iAccountPlan.getSelected();
    }

    /**
     *
     * @return
     */
    public boolean isSRUSelected() {
        return iCheckSRU.isSelected();
    }

    /**
     *
     * @return
     */
    public boolean isRECSelected() {
        return iCheckREC.isSelected();
    }

    /**
     *
     * @return
     */
    public boolean isVATSelected() {
        return iCheckVAT.isSelected();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.gui.accountplans.dialog.SSImportAccountplanDialog");
        sb.append("{iAccountPlan=").append(iAccountPlan);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iCheckREC=").append(iCheckREC);
        sb.append(", iCheckSRU=").append(iCheckSRU);
        sb.append(", iCheckVAT=").append(iCheckVAT);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(6, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("accountplanpanel.selectaccountplan"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCheckSRU = new JCheckBox();
        this.iCheckSRU.setInheritsPopupMenu(false);
        SwingText.setButton(this.iCheckSRU, SSBundle.getBundle().getString("accountplanframe.importfield.sru"));
        jPanel2.add(this.iCheckSRU, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckVAT = new JCheckBox();
        this.iCheckVAT.setInheritsPopupMenu(false);
        SwingText.setButton(this.iCheckVAT, SSBundle.getBundle().getString("accountplanframe.importfield.vat"));
        jPanel2.add(this.iCheckVAT, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckREC = new JCheckBox();
        this.iCheckREC.setInheritsPopupMenu(false);
        SwingText.setButton(this.iCheckREC, SSBundle.getBundle().getString("accountplanframe.importfield.rec"));
        jPanel2.add(this.iCheckREC, new GridConstraints(4, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iAccountPlan = new SSTableComboBox<>();
        jPanel2.add(this.iAccountPlan, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, new Dimension(250, -1), null));
    }
}
