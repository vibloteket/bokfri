package se.swedsoft.bookkeeping.gui.inpayment.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSInpaymentMath;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.inpayment.util.SSInpaymentRowTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSInvoiceCellEditor;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherRowTableModelOld;

import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;


/**
 * User: Andreas Lago
 * Date: 2006-apr-07
 * Time: 11:24:03
 */
public class SSInpaymentPanel {

    private SSInpayment iInpayment;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSTable iTable;

    private JFormattedTextField iNumber;

    private SSDateChooser iDate;

    private JTextField iText;

    private JCheckBox iEntered;

    private SSDefaultAccountPanel iDefaultAccounts;

    private SSTable iVoucherTable;

    private JButton iRefreshVoucher;

    private SSBigDecimalTextField iSum;

    private SSTable iDifferenceTable;

    private SSInpaymentRowTableModel iModel;

    private SSVoucherRowTableModelOld iVoucherTableModel;

    private SSVoucherRowTableModelOld iDifferenceTableModel;

    /**
     *
     * @param iDialog
     */
    public SSInpaymentPanel(SSDialog iDialog) {

        initializeUi();
        iModel = new SSInpaymentRowTableModel();
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_INVOICE, true);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_CURRENCY);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_INVOICE_CURRENCYRATE);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_VALUE, true);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_CURRENCYRATE, true);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_PAYED, true);
        iModel.addColumn(SSInpaymentRowTableModel.COLUMN_CURRENCYRATEDIFFERENCE);
        iModel.setupTable(iTable);

        iTable.setDefaultEditor(SSInvoice.class,
                new SSInvoiceCellEditor(SSInvoiceMath.getNonPayedOrCreditedInvoices()));

        iTable.setColorReadOnly(true);
        iTable.setSingleSelect();

        iVoucherTableModel = new SSVoucherRowTableModelOld(false, true) {
            @Override
            public int getColumnCount() {
                // Hide the project and result unit columns
                return 4;
            }
        };

        iVoucherTable.setModel(iVoucherTableModel);

        SSVoucherRowTableModelOld.setupTable(iVoucherTable, iVoucherTableModel);

        iDifferenceTableModel = new SSVoucherRowTableModelOld(false, false) {
            @Override
            public int getColumnCount() {
                // Hide the project and result unit columns
                return 4;
            }
        };
        iDifferenceTable.setModel(iDifferenceTableModel);

        SSVoucherRowTableModelOld.setupTable(iDifferenceTable, iDifferenceTableModel);

        new SSTraversalAction(iTable) {
            @Override
            protected Point doTraversal(Point iPosition) {
                if (iPosition.x <= 2) {
                    iPosition.x = 3;
                } else if (iPosition.x <= 4) {
                    iPosition.x = iPosition.x + 1;
                }
                if (iPosition.x == 5) {

                    iPosition.y = iPosition.y + 1;
                    iPosition.x = 0;

                    if (iPosition.y == iModel.getRowCount()) {
                        iButtonPanel.getOkButton().requestFocus();
                        return null;
                    }

                }
                return iPosition;
            }
        };

        new SSDeleteAction(iTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSInpaymentRow iSelected = iModel.getSelectedRow(iTable);

                if (iSelected != null) {

                    SSQueryDialog dialog = new SSQueryDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "inpaymentframe.deleterow",
                            iSelected.toString());

                    if (dialog.getResponce() != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        new SSDeleteAction(iDifferenceTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSVoucherRow iSelected = iDifferenceTableModel.getSelectedRow(
                        iDifferenceTable);

                if (iSelected != null) {
                    iDifferenceTableModel.deleteRow(iSelected);
                }
                iDifferenceTableModel.fireTableDataChanged();
                return iPosition;
            }
        };

        new SSTraversalAction(iDifferenceTable) {
            @Override
            protected Point doTraversal(Point iPosition) {

                if (iPosition.x == 0) {
                    iPosition.x = iPosition.x + 2;
                } else if (iPosition.x < 3) {
                    iPosition.x = iPosition.x + 1;
                } else if (iPosition.x == 3) {
                    SSVoucherRow iVoucherRow = iDifferenceTableModel.getObject(iPosition.y);

                    iPosition.y = iPosition.y + 1;
                    iPosition.x = 0;

                    setDifferenceToZero(iVoucherRow);

                } else {
                    iPosition.y = iPosition.y + 1;
                    iPosition.x = 0;
                }

                return iPosition;
            }
        };

        iRefreshVoucher.addActionListener(e -> {

                SSVoucher iVoucher = iInpayment.generateVoucher();

                iVoucherTableModel.setVoucher(iVoucher);

            });

        iModel.addTableModelListener(e -> updateSumFields());

        SwingUtilities.invokeLater(() -> iDate.getEditor().getComponent(0).requestFocusInWindow());

        iDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iText.requestFocusInWindow());
                }
            }
        });

        iText.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> {

                            iTable.requestFocusInWindow();
                            iTable.changeSelection(0, 0, false, false);

                        });
                }
            }
        });

        iButtonPanel.getOkButton().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    SwingUtilities.invokeLater(() -> iButtonPanel.getCancelButton().requestFocusInWindow());
                }
            }
        });

        iButtonPanel.getCancelButton().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                    SwingUtilities.invokeLater(() -> iButtonPanel.getOkButton().requestFocusInWindow());
                }
            }
        });

        /* iTabbedPane.addFocusListener(new FocusListener(){
         public void focusGained(FocusEvent e){
         SSErrorDialog.showDialog(new JFrame(), "Fokus", "Fick fokus!!!!");
         }

         public void focusLost(FocusEvent e){
         SSErrorDialog.showDialog(new JFrame(), "Fokus", "Blev av med fokus!!!!");
         }

         }); */

    }

    private void setDifferenceToZero(SSVoucherRow iVoucherRow) {
        BigDecimal iDebet = iVoucherRow.getDebet();
        BigDecimal iCredit = iVoucherRow.getCredit();

        if (iDebet == null && iCredit == null) {
            BigDecimal iDifference = getDifference();

            if (iDifference.signum() < 0) {
                iVoucherRow.setDebet(iDifference.abs());
            } else {
                iVoucherRow.setCredit(iDifference.abs());
            }
        }
        iDifferenceTableModel.fireTableDataChanged();
    }

    /**
     *
     * @return The debet - credit
     */
    private BigDecimal getDifference() {
        BigDecimal iCreditSum = new BigDecimal(0);
        BigDecimal iDebetSum = new BigDecimal(0);

        for (SSVoucherRow iRow : iDifferenceTableModel.getObjects()) {
            if (iRow.getDebet() != null) {
                iDebetSum = iDebetSum.add(iRow.getDebet());
            } else if (iRow.getCredit() != null) {
                iCreditSum = iCreditSum.add(iRow.getCredit());
            }
        }
        return iDebetSum.subtract(iCreditSum);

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
        iButtonPanel.addOkActionListener(pActionListener);
    }

    /**
     *
     * @param pActionListener
     */
    public void addCancelAction(ActionListener pActionListener) {
        iButtonPanel.addCancelActionListener(pActionListener);
    }

    /**
     *
     * @return
     */
    public SSInpayment getInpayment() {

        // Inbetalningsdatum
        iInpayment.setLocalDate(iDate.getLocalDate());
        // Text
        iInpayment.setText(iText.getText());
        // Standardkonton
        iInpayment.setDefaultAccounts(iDefaultAccounts.getDefaultAccounts());
        // Bokförd
        iInpayment.setEntered(iEntered.isSelected());

        // Generate the voucher
        iInpayment.generateVoucher();

        return iInpayment;
    }

    /**
     *
     * @param pInpayment
     */
    public void setInpayment(SSInpayment pInpayment) {

        iInpayment = pInpayment;

        // Inbetalningsnummer
        iNumber.setValue(iInpayment.getNumber());
        // Inbetalningsdatum
        iDate.setLocalDate(iInpayment.getLocalDate());
        // Text
        iText.setText(iInpayment.getText());
        // Bokförd
        iEntered.setSelected(iInpayment.isEntered());
        // Standardkonton
        iDefaultAccounts.setDefaultAccounts(iInpayment.getDefaultAccounts());
        // Kontering
        iVoucherTableModel.setVoucher(iInpayment.getVoucher());
        // Differens verifikation
        iDifferenceTableModel.setVoucher(iInpayment.getDifference());

        iModel.setObjects(iInpayment.getRows());

        updateSumFields();
    }

    /**
     *
     *
     */
    private void updateSumFields() {
        BigDecimal iSum = SSInpaymentMath.getSum(iInpayment);

        this.iSum.setValue(iSum);
    }

    /**
     * Used to clean up references making sure the garbage collector
     * is able to clean up the object.
     */
    public void dispose() {

        iPanel.removeAll();
        iPanel = null;
        iButtonPanel.dispose();
        iButtonPanel = null;
        iTable.dispose();
        iTable = null;
        iNumber.removeAll();
        iNumber = null;
        iDate.dispose();
        iDate = null;
        iText.removeAll();
        iText = null;
        iEntered.removeAll();
        iEntered = null;

        iVoucherTable.dispose();
        iVoucherTable = null;
        ActionListener[] iActionListeners = iRefreshVoucher.getActionListeners();

        for (ActionListener iActionListener : iActionListeners) {
            iRefreshVoucher.removeActionListener(iActionListener);
        }
        iRefreshVoucher.removeAll();
        iRefreshVoucher = null;
        iSum = null;
        iDifferenceTable.dispose();
        iDifferenceTable = null;

        // iModel.dispose();
        iModel = null;
        iVoucherTableModel = null;
        iDifferenceTableModel = null;
        iDefaultAccounts.dispose();
        iDefaultAccounts = null;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.inpayment.panel.SSInpaymentPanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iDifferenceTable=").append(iDifferenceTable);
        sb.append(", iDifferenceTableModel=").append(iDifferenceTableModel);
        sb.append(", iEntered=").append(iEntered);
        sb.append(", iInpayment=").append(iInpayment);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iRefreshVoucher=").append(iRefreshVoucher);
        sb.append(", iSum=").append(iSum);
        sb.append(", iTable=").append(iTable);
        sb.append(", iText=").append(iText);
        sb.append(", iVoucherTable=").append(iVoucherTable);
        sb.append(", iVoucherTableModel=").append(iVoucherTableModel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JTabbedPane jTabbedPane = new JTabbedPane();
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("inpaymentframe.panel.1"), null, jPanel2, null);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("inpaymentframe.date"));
        jPanel3.add(jLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("inpaymentframe.text"));
        jPanel3.add(jLabel2, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel3.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel3.add(this.iDate, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, 20)));
        this.iText = new JTextField();
        jPanel3.add(this.iText, new GridConstraints(2, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, 20)));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("inpaymentframe.number"));
        jPanel3.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(1, 0, 1, 2, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(2, 2, new Insets(0, 2, 2, 2), 2, 0, false, false));
        jPanel2.add(jPanel4, new GridConstraints(2, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("inpaymentframe.sum"));
        jPanel4.add(jLabel4, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSum = new SSBigDecimalTextField();
        this.iSum.setEditable(false);
        jPanel4.add(this.iSum, new GridConstraints(1, 1, 1, 1, 0, 1, 1, 3,
                null, new Dimension(120, -1), new Dimension(-1, 20)));
        Spacer spacer2 = new Spacer();
        jPanel4.add(spacer2, new GridConstraints(1, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("inpaymentframe.panel.2"), null, jPanel5, null);
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel5.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        Spacer spacer3 = new Spacer();
        jPanel5.add(spacer3, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer4 = new Spacer();
        jPanel5.add(spacer4, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("inpaymentframe.panel.3"), null, jPanel6, null);
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel6.add(jPanel7, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel7.add(jScrollPane2, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iDifferenceTable = new SSTable();
        jScrollPane2.setViewportView(this.iDifferenceTable);
        JLabel jLabel5 = new JLabel();
        jLabel5.setHorizontalAlignment(2);
        jLabel5.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("inpaymentframe.difference"));
        jLabel5.setVerticalAlignment(1);
        jLabel5.setVerticalTextPosition(1);
        jPanel7.add(jLabel5, new GridConstraints(0, 0, 1, 3, 8, 3, 0, 0,
                null, null, null));
        Spacer spacer5 = new Spacer();
        jPanel6.add(spacer5, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer6 = new Spacer();
        jPanel6.add(spacer6, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("inpaymentframe.panel.4"), null, jPanel8, null);
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel8.add(jPanel9, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel9.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane3 = new JScrollPane();
        jPanel9.add(jScrollPane3, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iVoucherTable = new SSTable();
        jScrollPane3.setViewportView(this.iVoucherTable);
        this.iRefreshVoucher = new JButton();
        SwingText.setButton(this.iRefreshVoucher, SSBundle.getBundle().getString("inpaymentframe.voucherrefresh"));
        jPanel9.add(this.iRefreshVoucher, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel9.add(spacer7, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        jLabel6.setHorizontalAlignment(2);
        jLabel6.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("inpaymentframe.voucher"));
        jLabel6.setVerticalAlignment(1);
        jLabel6.setVerticalTextPosition(1);
        jPanel9.add(jLabel6, new GridConstraints(0, 0, 1, 1, 8, 3, 0, 0,
                null, null, null));
        Spacer spacer8 = new Spacer();
        jPanel8.add(spacer8, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer9 = new Spacer();
        jPanel8.add(spacer9, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.iEntered = new JCheckBox();
        SwingText.setButton(this.iEntered, SSBundle.getBundle().getString("inpaymentframe.entered"));
        jPanel8.add(this.iEntered, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
