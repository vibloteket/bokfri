package se.swedsoft.bookkeeping.gui.periodicinvoice.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSPeriodicInvoice;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInvoiceTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.components.SSIntegerTextField;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.model.SSTableColumn;
import se.swedsoft.bookkeeping.gui.util.table.model.SSTableModel;

import javax.swing.*;


/**
 * User: Andreas Lago
 * Date: 2006-okt-17
 * Time: 09:59:28
 */
public class SSListInvoicesPanel {

    private JPanel iPanel;

    private SSPeriodicInvoice iPeriodicInvoice;

    private SSTable iTable;

    private SSIntegerTextField iNumber;

    private SSIntegerTextField iPeriod;

    private JTextField iDescription;

    private SSDateChooser iDate;

    private SSDateChooser iNext;

    private SSIntegerTextField iCount;

    private SSTableModel<SSInvoice> iModel;

    /**
     *
     * @param iPeriodicInvoice
     */
    public SSListInvoicesPanel(SSPeriodicInvoice iPeriodicInvoice) {
        this.iPeriodicInvoice = iPeriodicInvoice;

        initializeUi();
        iModel = new SSInvoiceTableModel();
        iModel.addColumn(new AddedColumn());
        iModel.addColumn(SSInvoiceTableModel.COLUMN_NUMBER);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_DATE);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_DUEDATE);
        iModel.setupTable(iTable);
        iModel.setObjects(iPeriodicInvoice.getInvoices());

        // Nummer
        iNumber.setValue(iPeriodicInvoice.getNumber());
        // Första faktueringsdatum
        iDate.setLocalDate(iPeriodicInvoice.getLocalDate());
        // Nästa fakturadatum
        iNext.setLocalDate(iPeriodicInvoice.getNextLocalDate().orElse(null));
        // Antal fakturor
        iCount.setValue(iPeriodicInvoice.getCount());
        // Periodtid i månader
        iPeriod.setValue(iPeriodicInvoice.getPeriod());
        // Beskrivning
        iDescription.setText(iPeriodicInvoice.getDescription());
    }

    /**
     *
     * @param iMainFrame
     * @param iPeriodicInvoice
     */
    public static void showDialog(SSMainFrame iMainFrame, SSPeriodicInvoice iPeriodicInvoice) {
        SSListInvoicesPanel iPanel = new SSListInvoicesPanel(iPeriodicInvoice);

        JOptionPane.showMessageDialog(iMainFrame, iPanel.iPanel,
                SSBundle.getBundle().getString("periodicinvoiceframe.invoicelist.title"),
                JOptionPane.PLAIN_MESSAGE);
    }

    /**
     * Datum
     */
    private class AddedColumn extends SSTableColumn<SSInvoice> {

        public AddedColumn() {
            super(SSBundle.getBundle().getString("periodicinvoicetable.column.6"));
        }

        @Override
        public Object getValue(SSInvoice iInvoice) {
            return iPeriodicInvoice.isAdded(iInvoice);
        }

        @Override
        public void setValue(SSInvoice iInvoice, Object iValue) {}

        @Override
        public Class getColumnClass() {
            return Boolean.class;
        }

        @Override
        public int getDefaultWidth() {
            return 80;
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.periodicinvoice.panel.SSListInvoicesPanel");
        sb.append("{iCount=").append(iCount);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNext=").append(iNext);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPeriod=").append(iPeriod);
        sb.append(", iPeriodicInvoice=").append(iPeriodicInvoice);
        sb.append(", iTable=").append(iTable);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        this.iTable.setPreferredScrollableViewportSize(new Dimension(450, 200));
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(6, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("periodicinvoiceframe.startdate"));
        jPanel2.add(jLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iDate).setEnabled(false);
        this.iDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iDate, new GridConstraints(1, 1, 1, 1, 8, 0, 1, 3,
                null, new Dimension(200, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("periodicinvoiceframe.description"));
        jPanel2.add(jLabel2, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDescription = new JTextField();
        this.iDescription.setEditable(false);
        this.iDescription.setFocusTraversalPolicyProvider(false);
        this.iDescription.setText("");
        jPanel2.add(this.iDescription, new GridConstraints(3, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("periodicinvoiceframe.period"));
        jPanel2.add(jLabel3, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPeriod = new SSIntegerTextField();
        this.iPeriod.setEditable(false);
        this.iPeriod.setText("");
        jPanel2.add(this.iPeriod, new GridConstraints(4, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("periodicinvoiceframe.count"));
        jPanel2.add(jLabel4, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCount = new SSIntegerTextField();
        this.iCount.setEditable(false);
        this.iCount.setText("");
        jPanel2.add(this.iCount, new GridConstraints(5, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        this.iNumber = new SSIntegerTextField();
        this.iNumber.setEditable(false);
        this.iNumber.setText("");
        jPanel2.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("periodicinvoiceframe.number"));
        jPanel2.add(jLabel5, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("periodicinvoiceframe.nextdate"));
        jPanel2.add(jLabel6, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNext = new SSDateChooser();
        this.iNext.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iNext).setEnabled(false);
        this.iNext.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iNext, new GridConstraints(2, 1, 1, 1, 8, 0, 1, 3,
                null, new Dimension(200, -1), null));
    }
}
