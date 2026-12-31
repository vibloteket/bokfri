package se.swedsoft.bookkeeping.gui.invoice.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * User: Andreas Lago
 * Date: 2006-apr-05
 * Time: 09:23:41
 */
public class SSInvoiceTypeDialog extends SSDialog {

    private SSInvoiceType iInvoiceType;

    private JButton iType1Button;
    private JButton iType2Button;

    private JPanel iPanel;

    private JButton iCancelButton;

    /**
     *
     * @param iMainFrame
     */
    public SSInvoiceTypeDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("invoiceframe.type.title"));

        initializeUi();
        add(iPanel, BorderLayout.CENTER);
        pack();

        iInvoiceType = null;

        iType1Button.addActionListener(e -> {

                iInvoiceType = SSInvoiceType.NORMAL;
                setModalResult(JOptionPane.OK_OPTION, true);

            });
        iType2Button.addActionListener(e -> {

                iInvoiceType = SSInvoiceType.CASH;
                setModalResult(JOptionPane.OK_OPTION, true);

            });
        iCancelButton.addActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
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
    public SSInvoiceType getInvoiceType() {
        return iInvoiceType;
    }

    /**
     *
     * @param iMainFrame
     * @return
     */
    public static SSInvoiceType showDialog(final SSMainFrame iMainFrame) {
        SSInvoiceTypeDialog iDialog = new SSInvoiceTypeDialog(iMainFrame);

        iDialog.setLocationRelativeTo(iMainFrame);

        if (iDialog.showDialog() == JOptionPane.OK_OPTION) {
            return iDialog.iInvoiceType;
        }
        return null;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.invoice.dialog.SSInvoiceTypeDialog");
        sb.append("{iCancelButton=").append(iCancelButton);
        sb.append(", iInvoiceType=").append(iInvoiceType);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iType1Button=").append(iType1Button);
        sb.append(", iType2Button=").append(iType2Button);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iType1Button = new JButton();
        SwingText.setButton(this.iType1Button, SSBundle.getBundle().getString("invoiceframe.type.1"));
        jPanel2.add(this.iType1Button, new GridConstraints(0, 0, 1, 1, 0, 1, 3, 0,
                null, new Dimension(150, -1), null));
        this.iType2Button = new JButton();
        SwingText.setButton(this.iType2Button, SSBundle.getBundle().getString("invoiceframe.type.2"));
        jPanel2.add(this.iType2Button, new GridConstraints(1, 0, 1, 1, 0, 1, 3, 0,
                null, new Dimension(150, -1), null));
        this.iCancelButton = new JButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        this.iPanel.add(this.iCancelButton, new GridConstraints(2, 0, 1, 1, 4, 1, 3, 0,
                null, new Dimension(100, -1), new Dimension(100, -1)));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
