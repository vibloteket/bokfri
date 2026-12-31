package se.swedsoft.bookkeeping.gui.voucher.dialogs;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * $Id$
 *
 */
public class SSCopyReversedVoucherDialog extends SSDialog {

    private JPanel iPanel;
    private JCheckBox iCopyReverse;

    private JTextField iVerificationName;
    private SSButtonPanel iButtonPanel;

    public SSCopyReversedVoucherDialog(SSMainFrame iDialog) {
        super(iDialog, SSBundle.getBundle().getString("voucherframe.copy.title"));

        initializeUi();
        add(iPanel, BorderLayout.CENTER);
        pack();
        iButtonPanel.addOkActionListener(e -> closeDialog(JOptionPane.OK_OPTION));

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());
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
     * @return
     */
    public boolean getCopyInverse() {
        return iCopyReverse.isSelected();
    }

    /**
     *
     * @param iMainFrame
     * @param iVoucher
     * @return
     */
    public static Boolean showDialog(final SSMainFrame iMainFrame, SSVoucher iVoucher) {
        SSCopyReversedVoucherDialog iDialog = new SSCopyReversedVoucherDialog(iMainFrame);

        iDialog.iVerificationName.setText(iVoucher.getDescription());

        iDialog.setLocationRelativeTo(iMainFrame);

        if (iDialog.showDialog() == JOptionPane.OK_OPTION) {
            return iDialog.getCopyInverse();
        }
        return null;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.gui.voucher.dialogs.SSCopyReversedVoucherDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCopyReverse=").append(iCopyReverse);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iVerificationName=").append(iVerificationName);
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
        jPanel2.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("voucherframe.changevoucher.changingvoucher.title"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iVerificationName = new JTextField();
        this.iVerificationName.setEditable(false);
        ((Component)this.iVerificationName).setEnabled(true);
        jPanel2.add(this.iVerificationName, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(-1, 18)));
        this.iCopyReverse = new JCheckBox();
        SwingText.setButton(this.iCopyReverse, SSBundle.getBundle().getString("voucherframe.changevoucher.copyAccountsAndAmounts.title"));
        jPanel2.add(this.iCopyReverse, new GridConstraints(1, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
