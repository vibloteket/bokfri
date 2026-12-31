package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.calc.util.SSFilter;
import se.swedsoft.bookkeeping.calc.util.SSFilterFactory;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.customer.util.SSCustomerDropdownModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBoxOld;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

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
public class SSInvoiceListDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JRadioButton iRadioAll;
    private JRadioButton iRadioNotpayed;
    private JRadioButton iRadioExpired;

    private JCheckBox iCheckDate;
    private JCheckBox iCheckCustomer;

    private SSTableComboBoxOld<SSCustomer> iCustomer;
    private SSDateChooser iToDate;
    private SSDateChooser iFromDate;

    /**
     *
     * @param iMainFrame
     */
    public SSInvoiceListDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("invoicelistreport.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iCustomer.setModel(new SSCustomerDropdownModel());
        iCustomer.setSearchColumns(0);
        iCustomer.setColumnWidths(60, 200);
        iCustomer.setPopupSize(250, 150);

        ChangeListener iChangeListener = e -> {

                iCustomer.setEnabled(iCheckCustomer.isSelected());

                iFromDate.setEnabled(iCheckDate.isSelected());
                iToDate.setEnabled(iCheckDate.isSelected());

            };

        iCheckDate.addChangeListener(iChangeListener);
        iCheckCustomer.addChangeListener(iChangeListener);

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iRadioAll);
        iGroup.add(iRadioNotpayed);
        iGroup.add(iRadioExpired);

        iChangeListener.stateChanged(null);
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * Returns the invoices to print depending on the user selections
     *
     * @return
     */
    public List<SSInvoice> getInvoicesToPrint() {

        // final List<SSInvoice>  iInvoices  = SSDB.getInstance().getInvoices();
        final List<SSCustomer> iCustomers = SSDB.getInstance().getCustomers();

        List<SSInvoice> iInvoices = SSDB.getInstance().getInvoices();

        SSFilterFactory<SSInvoice> iFactory = new SSFilterFactory<>(iInvoices);

        // Filter by non payed invoices
        if (iRadioNotpayed.isSelected()) {

            iFactory.applyFilter(new SSFilter<>() {
                public boolean applyFilter(SSInvoice iInvoice) {
                    return SSInvoiceMath.getSaldo(iInvoice.getNumber()).signum() != 0;
                }
            });
        }

        // Filter by expired
        if (iRadioExpired.isSelected()) {

            iFactory.applyFilter(
                    new SSFilter<>() {
                public boolean applyFilter(SSInvoice iInvoice) {
                    return SSInvoiceMath.getSaldo(iInvoice.getNumber()).signum() != 0
                            && SSInvoiceMath.expired(iInvoice);
                }
            });
        }

        // Filter by a customer
        if (iCheckCustomer.isSelected() && iCustomer.hasSelected()) {
            final SSCustomer iCustomer = this.iCustomer.getSelected();

            iFactory.applyFilter(new SSFilter<>() {
                public boolean applyFilter(SSInvoice iInvoice) {
                    return iCustomer.equals(iInvoice.getCustomer(iCustomers));
                }
            });

        }
        // Filter by date
        if (iCheckDate.isSelected()) {
            final LocalDate iDateFrom = iFromDate.getLocalDate();
            final LocalDate iDateTo = iToDate.getLocalDate();

            iFactory.applyFilter(new SSFilter<>() {
                public boolean applyFilter(SSInvoice iInvoice) {
                    return SSInvoiceMath.inPeriod(iInvoice, iDateFrom, iDateTo);
                }
            });
        }

        return iFactory.getObjects();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSInvoiceListDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCheckCustomer=").append(iCheckCustomer);
        sb.append(", iCheckDate=").append(iCheckDate);
        sb.append(", iCustomer=").append(iCustomer);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iRadioAll=").append(iRadioAll);
        sb.append(", iRadioExpired=").append(iRadioExpired);
        sb.append(", iRadioNotpayed=").append(iRadioNotpayed);
        sb.append(", iToDate=").append(iToDate);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(7, 4, new Insets(4, 4, 4, 4), 2, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iRadioAll = new JRadioButton();
        this.iRadioAll.setSelected(true);
        SwingText.setButton(this.iRadioAll, SSBundle.getBundle().getString("invoicelistreport.dialog.all"));
        jPanel2.add(this.iRadioAll, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iRadioNotpayed = new JRadioButton();
        SwingText.setButton(this.iRadioNotpayed, SSBundle.getBundle().getString("invoicelistreport.dialog.notpayed"));
        jPanel2.add(this.iRadioNotpayed, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel, new GridConstraints(5, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(5, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iToDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iToDate, new GridConstraints(5, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("invoicelistreport.dialog.description"));
        jPanel2.add(jLabel2, new GridConstraints(0, 0, 1, 3, 8, 0, 0, 0,
                null, null, null));
        this.iCheckCustomer = new JCheckBox();
        SwingText.setButton(this.iCheckCustomer, SSBundle.getBundle().getString("invoicelistreport.dialog.customer"));
        jPanel2.add(this.iCheckCustomer, new GridConstraints(4, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckDate = new JCheckBox();
        SwingText.setButton(this.iCheckDate, SSBundle.getBundle().getString("invoicelistreport.dialog.date"));
        jPanel2.add(this.iCheckDate, new GridConstraints(5, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iRadioExpired = new JRadioButton();
        SwingText.setButton(this.iRadioExpired, SSBundle.getBundle().getString("invoicelistreport.dialog.expired"));
        jPanel2.add(this.iRadioExpired, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCustomer = new SSTableComboBoxOld<>();
        jPanel2.add(this.iCustomer, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
