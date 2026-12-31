package se.swedsoft.bookkeeping.gui.invoice.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSInpaymentMath;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSInvoiceType;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInterestInvoiceTableModel;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedList;
import java.util.List;


/**
 * User: Andreas Lago
 * Date: 2006-apr-12
 * Time: 10:30:06
 */
public class SSInterestInvoicePanel {
    private JPanel iPanel;
    private SSButton iCancelButton;
    private SSButton iOkButton;
    private SSTable iTable;

    private JTextField iDescription;

    private SSTableComboBox<SSAccount> iAccount;

    private SSInterestInvoiceTableModel iModel;
    private JTextField iAccountText;

    public SSInterestInvoicePanel(List<SSInvoice> iRows) {
        initializeUi();
        iModel = new SSInterestInvoiceTableModel(iRows);

        iTable.setModel(iModel);

        SSAccount iSelected = SSDB.getInstance().getCurrentCompany().getDefaultAccount(
                SSDB.getInstance().getCurrentAccountPlan(),
                SSDefaultAccount.InterestProfit).orElse(null);

        iAccount.setModel(SSAccountTableModel.getDropDownModel());
        iAccount.setSearchColumns(0);
        iAccount.setAllowCustomValues(true);
        iAccount.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount selected) {
                if (selected != null) {
                    iAccountText.setText(selected.getDescription());
                } else {
                    iAccount.setText("");
                }
            }
        });
        iAccount.setSelected(iSelected, true);

        SSInterestInvoiceTableModel.setupTable(iTable);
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
     * @param pActionListener
     */

    public void addOkAction(ActionListener pActionListener) {
        iOkButton.addActionListener(pActionListener);
    }

    /**
     *
     * @param pActionListener
     */
    public void addCancelAction(ActionListener pActionListener) {
        iCancelButton.addActionListener(pActionListener);
    }

    /**
     *
     * @return
     */
    public List<SSInvoice> getInterestInvoices() {
        String    iDescription = this.iDescription.getText();
        SSAccount iAccount = this.iAccount.getSelected();

        return iModel.getInterestInvoices(iDescription, iAccount);
    }

    /**
     *
     * @return
     */
    public static List<SSInvoice> getRows() {
        // Get all invoices from the DB
        List<SSInvoice> iInvoices = SSDB.getInstance().getInvoices();

        // Get all the rows
        List<SSInvoice> iRows = new LinkedList<>();

        for (SSInvoice iInvoice : iInvoices) {
            // Skip invoices that is flagged as interest invoiced or is a cash sales
            if (iInvoice.isInterestInvoiced() || iInvoice.getType() == SSInvoiceType.CASH) {
                continue;
            }

            BigDecimal iSaldo = SSInvoiceMath.getSaldo(iInvoice.getNumber());

            LocalDate iLastInpayment = SSInpaymentMath.getLastLocalInpaymentForInvoice(iInvoice);

            if (iLastInpayment == null) {
                iLastInpayment = SSDateUtil.today();
            }

            LocalDate dueDate = iInvoice.getLocalDueDate();

            if (iSaldo.signum() == 0 && dueDate != null && iLastInpayment.isAfter(dueDate)) {
                iRows.add(iInvoice);
            }
        }

        return iRows;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.invoice.panel.SSInterestInvoicePanel");
        sb.append("{iAccount=").append(iAccount);
        sb.append(", iAccountText=").append(iAccountText);
        sb.append(", iCancelButton=").append(iCancelButton);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iModel=").append(iModel);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTable=").append(iTable);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 4, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iAccountText = new JTextField();
        this.iAccountText.setEditable(false);
        jPanel2.add(this.iAccountText, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iDescription = new JTextField();
        this.iDescription.setText(SSBundle.getBundle().getString("interestinvoice.defaultdescription"));
        jPanel2.add(this.iDescription, new GridConstraints(0, 1, 1, 2, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        Spacer spacer2 = new Spacer();
        jPanel2.add(spacer2, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("interestinvoice.description"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("interestinvoice.account"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iAccount = new SSTableComboBox<>();
        jPanel2.add(this.iAccount, new GridConstraints(1, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(80, -1), null));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 3, new Insets(0, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(3, 0, 1, 1, 0, 3, 3, 1,
                null, null, null));
        this.iCancelButton = new SSButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        jPanel3.add(this.iCancelButton, new GridConstraints(0, 2, 1, 1, 0, 0, 3, 3,
                null, new Dimension(100, -1), null));
        Spacer spacer3 = new Spacer();
        jPanel3.add(spacer3, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iOkButton = new SSButton();
        ((Component)this.iOkButton).setEnabled(true);
        this.iOkButton.setFocusTraversalPolicyProvider(false);
        this.iOkButton.setIconName("");
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("okcancelpanel.okbutton"));
        jPanel3.add(this.iOkButton, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(100, -1), new Dimension(-1, 28)));
    }
}
