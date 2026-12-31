package se.swedsoft.bookkeeping.gui.creditinvoice.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInvoiceTableModel;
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
public class SSSelectInvoiceDialog extends SSDialog {

    private SSTableComboBox<SSInvoice> iInvoice;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    /**
     *
     * @param iMainFrame
     */
    public SSSelectInvoiceDialog(SSMainFrame iMainFrame) {
        super(iMainFrame,
                SSBundle.getBundle().getString("creditinvoiceframe.selectinvoice.title"));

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

        iInvoice.setModel(SSInvoiceTableModel.getDropDownModel());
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
     * @param iMainFrame
     * @return
     */
    public static SSInvoice showDialog(SSMainFrame iMainFrame) {
        SSSelectInvoiceDialog iDialog = new SSSelectInvoiceDialog(iMainFrame);

        iDialog.setLocationRelativeTo(iMainFrame);
        iDialog.setVisible(true);
        int iResult = iDialog.getModalResult();

        if (iResult != JOptionPane.OK_OPTION) {
            SSInvoice iTemp = new SSInvoice();

            iTemp.setNumber(-1);
            return iTemp;
        }

        SSInvoice selected = iDialog.iInvoice.getSelected();

        return SSDB.getInstance().getInvoice(selected).orElse(null);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.creditinvoice.dialog.SSSelectInvoiceDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iInvoice=").append(iInvoice);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("creditinvoiceframe.newdialog.descrioption"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iInvoice = new SSTableComboBox<>();
        jPanel2.add(this.iInvoice, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, new Dimension(250, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
