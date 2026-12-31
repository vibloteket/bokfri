package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSPurchaseOrderMath;
import se.swedsoft.bookkeeping.calc.util.SSFilter;
import se.swedsoft.bookkeeping.calc.util.SSFilterFactory;
import se.swedsoft.bookkeeping.data.SSPurchaseOrder;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.SSSupplierInvoice;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.supplier.util.SSSupplierTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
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
public class SSPurchaseOrderListDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JRadioButton iRadioAll;
    private JRadioButton iRadioNoInvoice;

    private JCheckBox iCheckDate;
    private JCheckBox iCheckSupplier;

    private SSTableComboBox<SSSupplier> iSupplier;
    private SSDateChooser iToDate;
    private SSDateChooser iFromDate;

    /**
     *
     * @param iMainFrame
     */
    public SSPurchaseOrderListDialog(SSMainFrame iMainFrame) {
        super(iMainFrame,
                SSBundle.getBundle().getString("purchaseorderlistreport.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iSupplier.setModel(SSSupplierTableModel.getDropDownModel());
        iSupplier.setSearchColumns(0);

        ChangeListener iChangeListener = e -> {

                iSupplier.setEnabled(iCheckSupplier.isSelected());

                iFromDate.setEnabled(iCheckDate.isSelected());
                iToDate.setEnabled(iCheckDate.isSelected());

            };

        iCheckDate.addChangeListener(iChangeListener);
        iCheckSupplier.addChangeListener(iChangeListener);

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iRadioAll);
        iGroup.add(iRadioNoInvoice);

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
    public List<SSPurchaseOrder> getElementsToPrint() {
        List<SSPurchaseOrder> iPurchaseOrders = SSDB.getInstance().getPurchaseOrders();

        SSFilterFactory<SSPurchaseOrder> iFactory = new SSFilterFactory<>(
                iPurchaseOrders);

        final List<SSSupplierInvoice> iSupplierInvoices = SSDB.getInstance().getSupplierInvoices();

        // Filter by non payed orders
        if (iRadioNoInvoice.isSelected()) {

            iFactory.applyFilter(new SSFilter<>() {
                public boolean applyFilter(SSPurchaseOrder iPurchaseOrder) {

                    return iPurchaseOrder.getInvoice(iSupplierInvoices) == null;
                }
            });
        }

        // Filter by a customer
        if (iCheckSupplier.isSelected() && iSupplier.getSelected() != null) {
            final SSSupplier iSupplier = this.iSupplier.getSelected();

            iFactory.applyFilter(new SSFilter<>() {
                public boolean applyFilter(SSPurchaseOrder iPurchaseOrder) {
                    return iPurchaseOrder.hasSupplier(iSupplier);
                }
            });

        }
        // Filter by date
        if (iCheckDate.isSelected()) {
            final LocalDate iDateFrom = iFromDate.getLocalDate();
            final LocalDate iDateTo = iToDate.getLocalDate();

            iFactory.applyFilter(
                    new SSFilter<>() {
                public boolean applyFilter(SSPurchaseOrder iPurchaseOrder) {
                    return SSPurchaseOrderMath.inPeriod(iPurchaseOrder, iDateFrom, iDateTo);
                }
            });
        }

        return iFactory.getObjects();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSPurchaseOrderListDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCheckDate=").append(iCheckDate);
        sb.append(", iCheckSupplier=").append(iCheckSupplier);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iRadioAll=").append(iRadioAll);
        sb.append(", iRadioNoInvoice=").append(iRadioNoInvoice);
        sb.append(", iSupplier=").append(iSupplier);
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
        this.iRadioAll = new JRadioButton();
        this.iRadioAll.setSelected(true);
        SwingText.setButton(this.iRadioAll, SSBundle.getBundle().getString("purchaseorderlistreport.dialog.all"));
        jPanel2.add(this.iRadioAll, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iRadioNoInvoice = new JRadioButton();
        SwingText.setButton(this.iRadioNoInvoice, SSBundle.getBundle().getString("purchaseorderlistreport.dialog.noinvoice"));
        jPanel2.add(this.iRadioNoInvoice, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel, new GridConstraints(4, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iToDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iToDate, new GridConstraints(4, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("purchaseorderlistreport.dialog.description"));
        jPanel2.add(jLabel2, new GridConstraints(0, 0, 1, 3, 8, 0, 0, 0,
                null, null, null));
        this.iCheckSupplier = new JCheckBox();
        SwingText.setButton(this.iCheckSupplier, SSBundle.getBundle().getString("purchaseorderlistreport.dialog.supplier"));
        jPanel2.add(this.iCheckSupplier, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckDate = new JCheckBox();
        SwingText.setButton(this.iCheckDate, SSBundle.getBundle().getString("purchaseorderlistreport.dialog.date"));
        jPanel2.add(this.iCheckDate, new GridConstraints(4, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iSupplier = new SSTableComboBox<>();
        jPanel2.add(this.iSupplier, new GridConstraints(3, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
