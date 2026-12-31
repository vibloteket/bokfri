package se.swedsoft.bookkeeping.gui.supplierpayments;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSSupplierInvoice;
import se.swedsoft.bookkeeping.data.system.SSDB;

import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.supplierpayments.util.SSSupplierPaymentTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSErrorDialog;
import se.swedsoft.bookkeeping.gui.util.filechooser.SSFileChooser;
import se.swedsoft.bookkeeping.gui.util.filechooser.util.SSFilterTXT;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.importexport.supplierpayments.SSSupplierPaymentExporter;
import se.swedsoft.bookkeeping.importexport.supplierpayments.data.SupplierPayment;
import se.swedsoft.bookkeeping.importexport.supplierpayments.data.SupplierPaymentConfig;
import se.swedsoft.bookkeeping.importexport.util.SSExportException;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * $Id$
 *
 */
public class SSSupplierPaymentDialog extends SSDialog {    private static final Logger LOG = LoggerFactory.getLogger(SSSupplierPaymentDialog.class);


    private JPanel iPanel;

    private SSTable iTable;

    private SSSupplierPaymentTableModel iModel;

    private SSButtonPanel iButtonPanel;

    private JTextField iOurBankGiroNumber;

    private JTextField iMessage;

    /**
     *
     * @param iMainFrame
     * @param iSupplierInvoices
     */
    public SSSupplierPaymentDialog(final SSMainFrame iMainFrame, List<SSSupplierInvoice> iSupplierInvoices) {
        super(iMainFrame, SSBundle.getBundle().getString("supplierpaymentframe.title"));
        initializeUi();
        setPanel(iPanel);
        iTable.setColumnSortingEnabled(false);
        iTable.setColorReadOnly(true);

        iModel = new SSSupplierPaymentTableModel(iSupplierInvoices);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_NUMBER);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_SUPPLIER_NUMBER);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_SUPPLIER_NAME);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_DATE, true);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_VALUE, true);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_CURRENCY);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_PAYMENT_METHOD, true);
        iModel.addColumn(SSSupplierPaymentTableModel.COLUMN_ACCOUNT, true);

        iModel.setupTable(iTable);

        iOurBankGiroNumber.setText(
                SSDB.getInstance().getCurrentCompany().getBankGiroNumber());

        iButtonPanel.addOkActionListener(
                e -> {

                        List<SupplierPayment> iSupplierPayments = iModel.getObjects();

                        for (SupplierPayment iPayment : iSupplierPayments) {
                            SSSupplierInvoice pSupplierInvoice = iPayment.getSupplierInvoice();

                            if (SSDB.getInstance().getSupplierInvoice(pSupplierInvoice) == null) {
                                iSupplierPayments.remove(iPayment);
                                new SSErrorDialog(iMainFrame,
                                        "supplierinvoiceframe.supplierinvoicegone",
                                        pSupplierInvoice.getNumber());
                            }

                        }
                        iModel.setObjects(iSupplierPayments);
                        if (iSupplierPayments.isEmpty()) {
                            new SSErrorDialog(iMainFrame,
                                    "supplierinvoiceframe.nosupplierpayments");
                            return;
                        }

                        SSFileChooser iFileChooser = new SSFileChooser(new SSFilterTXT());

                        iFileChooser.setSelectedFile(new File("Leverantörsbetalning.txt"));
                        int iResponce = iFileChooser.showSaveDialog(iMainFrame);

                        if (iResponce != SSFileChooser.APPROVE_OPTION) {
                            return;
                        }

                        for (SupplierPayment iPayment : iSupplierPayments) {
                            SSSupplierInvoice pSupplierInvoice = iPayment.getSupplierInvoice();

                            if (SSDB.getInstance().getSupplierInvoice(pSupplierInvoice) == null) {
                                iSupplierPayments.remove(iPayment);
                                new SSErrorDialog(iMainFrame,
                                        "supplierinvoiceframe.supplierinvoicegone",
                                        pSupplierInvoice.getNumber());
                            }

                        }
                        iModel.setObjects(iSupplierPayments);
                        if (iSupplierPayments.isEmpty()) {
                            new SSErrorDialog(iMainFrame,
                                    "supplierinvoiceframe.nosupplierpayments");
                            return;
                        }
                        LocalDate iDate = null;

                        for (SupplierPayment iSupplierPayment : iSupplierPayments) {
                            LocalDate iPaymentDate = iSupplierPayment.getLocalDate();
                            if (iDate == null || (iPaymentDate != null && iPaymentDate.isAfter(iDate))) {
                                iDate = iPaymentDate;
                            }
                            iSupplierPayment.getSupplierInvoice().setBGCEntered();
                            SSDB.getInstance().updateSupplierInvoice(
                                    iSupplierPayment.getSupplierInvoice());
                        }
                        SupplierPaymentConfig.setOurBankGiroAccount(iOurBankGiroNumber.getText());
                        SupplierPaymentConfig.setMessage(iMessage.getText());
                        SupplierPaymentConfig.setMessageDate(iDate);

                        try {
                            SSSupplierPaymentExporter.Export(iFileChooser.getSelectedFile(),
                                    iSupplierPayments);
                        } catch (SSExportException e1) {
                            SSErrorDialog.showDialog(iMainFrame,
                                    SSBundle.getBundle().getString("supplierpaymentframe.error"),
                                    e1.getMessage());

                            LOG.error("Unexpected error", e1);

                            return;
                        }

                        closeDialog(JOptionPane.OK_OPTION);

                    });

        iButtonPanel.addCancelActionListener(
                e -> {

                        closeDialog();

                    });

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.supplierpayments.SSSupplierPaymentDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iMessage=").append(iMessage);
        sb.append(", iModel=").append(iModel);
        sb.append(", iOurBankGiroNumber=").append(iOurBankGiroNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTable=").append(iTable);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(3, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 4, new Insets(4, 4, 4, 4), 2, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iOurBankGiroNumber = new JTextField();
        jPanel2.add(this.iOurBankGiroNumber, new GridConstraints(0, 2, 1, 1, 8, 1, 2, 0,
                null, new Dimension(250, -1), null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("supplierpaymentframe.ourbankgironumber"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 2, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iMessage = new JTextField();
        jPanel2.add(this.iMessage, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(250, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("supplierpaymentframe.message"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 2, 8, 0, 0, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
    }
}
