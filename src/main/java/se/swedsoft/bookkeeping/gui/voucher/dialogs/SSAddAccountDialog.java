package se.swedsoft.bookkeeping.gui.voucher.dialogs;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.common.SSVATCode;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSConfirmDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSErrorDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSVATCodeTableModel;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.LinkedList;
import java.util.List;


/**
 * $Id$
 *
 */
public class SSAddAccountDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;
    private JTextField iAccountNr;
    private JTextField iDescription;
    private JTextField iSruCode;
    private JTextField iReportCode;
    private JCheckBox iProjectRequired;
    private JCheckBox iResultUnitRequired;
    private SSTableComboBox<SSVATCode> iVatCode;

    private SSInputVerifier iInputVerifier;

    public SSAddAccountDialog(final SSMainFrame iDialog) {
        super(iDialog, "Lägg till konto");

        initializeUi();
        SSVATCodeTableModel iModel = new SSVATCodeTableModel();

        iModel.addColumn(SSVATCodeTableModel.COLUMN_NAME);
        iModel.addColumn(SSVATCodeTableModel.COLUMN_DESCRIPTION);
        iVatCode.setModel(iModel);

        add(iPanel, BorderLayout.CENTER);
        pack();
        iButtonPanel.addOkActionListener(
                e -> {

                        if (!iInputVerifier.isValid()) {
                            SSValidationDialog.showIfInvalid(this, "Kontot",
                                    List.of("Kontonummer och beskrivning krävs."));
                            return;
                        }
                        SSAccount iAccount = new SSAccount();

                        try {
                            iAccount.setNumber(Integer.parseInt(iAccountNr.getText()));
                        } catch (NumberFormatException ex) {
                            SSErrorDialog.showDialog(iDialog, "Felaktigt kontonummer",
                                    "Kontonummret får bara innehålla siffror.");
                            return;
                        }

                        SSNewAccountingYear iCurrentYear = SSDB.getInstance().getCurrentYear();
                        List<SSAccount> iExistingAccounts = new LinkedList<>(
                                iCurrentYear.getAccounts());

                        if (iExistingAccounts.contains(iAccount)) {
                            iAccount = iExistingAccounts.get(iExistingAccounts.indexOf(iAccount));
                            if (iAccount.isActive()) {
                                SSErrorDialog.showDialog(iDialog, "Dubblett",
                                        "Kontot " + iAccount.getNumber() + " existerar redan.");
                                return;
                            } else {
                                int result = SSConfirmDialog.showDialog(iDialog, "Kontot inaktivt",
                                        "Kontot " + iAccount.getNumber()
                                        + " är inaktivt. Vill du aktivera det?");

                                if (result == JOptionPane.YES_OPTION) {
                                    iAccount.setActive(true);
                                    SSDB.getInstance().updateAccountingYear(iCurrentYear);
                                } else {
                                    return;
                                }

                            }
                        } else {
                            iAccount.setDescription(iDescription.getText());
                            iAccount.setVATCode(
                                    iVatCode.getSelected() == null
                                            ? null
                                            : iVatCode.getSelected().getName());
                            iAccount.setSRUCode(iSruCode.getText());
                            iAccount.setReportCode(iReportCode.getText());
                            iAccount.setProjectRequired(iProjectRequired.isSelected());
                            iAccount.setResultUnitRequired(iResultUnitRequired.isSelected());

                            iCurrentYear.getAccountPlan().addAccount(iAccount);
                            iCurrentYear.getAccountPlan().setAccounts(
                                    iCurrentYear.getAccountPlan().getAccounts());

                            SSDB.getInstance().updateAccountingYear(iCurrentYear);
                        }

                        closeDialog(JOptionPane.OK_OPTION);

                    });

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iAccountNr);
        iInputVerifier.add(iDescription);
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
     * @param iMainFrame
     */
    public static void showDialog(final SSMainFrame iMainFrame) {
        SSAddAccountDialog iDialog = new SSAddAccountDialog(iMainFrame);

        iDialog.setLocationRelativeTo(iMainFrame);
        iDialog.showDialog();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.voucher.dialogs.SSAddAccountDialog");
        sb.append("{iAccountNr=").append(iAccountNr);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProjectRequired=").append(iProjectRequired);
        sb.append(", iReportCode=").append(iReportCode);
        sb.append(", iResultUnitRequired=").append(iResultUnitRequired);
        sb.append(", iSruCode=").append(iSruCode);
        sb.append(", iVatCode=").append(iVatCode);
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
        jPanel2.setLayout(new GridLayoutManager(7, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        jLabel.setText("Kontonummer:");
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        jLabel2.setText("Beskrivning:");
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        jLabel3.setText("Momskod:");
        jPanel2.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        jLabel4.setText("SRU-kod:");
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        jLabel5.setText("Rapportkod:");
        jPanel2.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        jLabel6.setText("Projekt kr\u00e4vs:");
        jPanel2.add(jLabel6, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        jLabel7.setText("Resultatenhet kr\u00e4vs:");
        jPanel2.add(jLabel7, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDescription = new JTextField();
        jPanel2.add(this.iDescription, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(200, -1), null, new Dimension(200, -1)));
        this.iVatCode = new SSTableComboBox<>();
        jPanel2.add(this.iVatCode, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(75, -1), null, null));
        this.iReportCode = new JTextField();
        jPanel2.add(this.iReportCode, new GridConstraints(4, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(50, -1), null, new Dimension(50, -1)));
        this.iProjectRequired = new JCheckBox();
        this.iProjectRequired.setText("");
        jPanel2.add(this.iProjectRequired, new GridConstraints(5, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iResultUnitRequired = new JCheckBox();
        this.iResultUnitRequired.setText("");
        jPanel2.add(this.iResultUnitRequired, new GridConstraints(6, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iAccountNr = new JTextField();
        jPanel2.add(this.iAccountNr, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(50, -1), null, new Dimension(50, -1)));
        this.iSruCode = new JTextField();
        jPanel2.add(this.iSruCode, new GridConstraints(3, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(50, -1), null, new Dimension(50, -1)));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
