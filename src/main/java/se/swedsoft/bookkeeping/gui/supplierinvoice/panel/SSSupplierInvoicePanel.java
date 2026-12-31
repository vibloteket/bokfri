package se.swedsoft.bookkeeping.gui.supplierinvoice.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSPurchaseOrderMath;
import org.fribok.bookkeeping.service.supplierinvoice.SupplierInvoiceValidator;
import se.swedsoft.bookkeeping.calc.math.SSSupplierInvoiceMath;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.supplier.util.SSSupplierTableModel;
import se.swedsoft.bookkeeping.gui.supplierinvoice.util.SSSupplierInvoiceRowTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherRowTableModelOld;

import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.NumberFormatter;
import java.awt.*;
import java.awt.event.*;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;


/**
 * User: Andreas Lago
 * Date: 2006-mar-24
 * Time: 11:21:13
 */
public class SSSupplierInvoicePanel implements ActionListener {

    private SSSupplierInvoice iSupplierInvoice;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JFormattedTextField iNumber;

    private SSBigDecimalTextField iCurrencyRate;

    private SSDateChooser iDate;

    private SSTableComboBox<SSSupplier> iSupplier;

    private JFormattedTextField iPurchaseOrder;

    private JTextField iReferencenumber;

    private SSEditableTableComboBox<SSCurrency    > iCurrency;

    private SSTable iTable;

    private SSDefaultAccountPanel iDefaultAccounts;

    private SSBigDecimalTextField iNetSum;
    private SSBigDecimalTextField iTotalSum;

    private SSSupplierInvoiceRowTableModel  iModel;

    private SSTable iVoucherTable;

    private SSVoucherRowTableModelOld iVoucherTableModel;

    private SSDateChooser iDueDate;

    private JButton iRefreshVoucher;

    private SSInputVerifier iInputVerifier;

    private JCheckBox iEntered;

    private JCheckBox iBGCEntered;

    private SSBigDecimalTextField iTaxSum;

    private SSBigDecimalTextField iRoundingSum;

    private SSTable iCorrectionTable;

    private SSVoucherRowTableModelOld  iCorrectionTableModel;
    private JCheckBox isStockInfluencing;

    private boolean bNewSupplierInvoice;

    private SSPaymentTerm iPaymentTerm;

    /**
     *
     * @param iOwner
     */
    public SSSupplierInvoicePanel(final SSDialog iOwner) {
        initializeUi();
        iNumber.setFormatterFactory(
                new DefaultFormatterFactory(new NumberFormatter(new DecimalFormat("0"))));
        iNumber.setHorizontalAlignment(JTextField.RIGHT);

        iTable.setColorReadOnly(true);
        iTable.setColumnSortingEnabled(false);
        iTable.setSingleSelect();

        iModel = new SSSupplierInvoiceRowTableModel();
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_PRODUCT, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_DESCRIPTION, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_UNITPRICE, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_UNITFREIGHT, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_QUANTITY, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_UNIT, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_SUM, false);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_ACCOUNT, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_PROJECT, true);
        iModel.addColumn(SSSupplierInvoiceRowTableModel.COLUMN_RESULTUNIT, true);

        iModel.setupTable(iTable);

        iModel.addTableModelListener(e -> updateSumFields());
        iVoucherTableModel = new SSVoucherRowTableModelOld(false, true);

        iVoucherTable.setModel(iVoucherTableModel);

        SSVoucherRowTableModelOld.setupTable(iVoucherTable, iVoucherTableModel);

        iCorrectionTableModel = new SSVoucherRowTableModelOld(false, false) {
            @Override
            public int getColumnCount() {
                // Hide the project and result unit columns
                return 4;
            }
        };

        iCorrectionTable.setModel(iCorrectionTableModel);

        SSVoucherRowTableModelOld.setupTable(iCorrectionTable, iCorrectionTableModel);

        new SSDeleteAction(iCorrectionTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSVoucherRow iSelected = iCorrectionTableModel.getSelectedRow(
                        iCorrectionTable);

                if (iSelected != null) {
                    iCorrectionTableModel.deleteRow(iSelected);
                }
                iCorrectionTableModel.fireTableDataChanged();
                return iPosition;
            }
        };

        new SSTraversalAction(iCorrectionTable) {
            @Override
            protected Point doTraversal(Point iPosition) {

                if (iPosition.x == 0) {
                    iPosition.x = iPosition.x + 2;
                } else if (iPosition.x < 3) {
                    iPosition.x = iPosition.x + 1;
                } else if (iPosition.x == 3) {
                    SSVoucherRow iVoucherRow = iCorrectionTableModel.getObject(iPosition.y);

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

        iSupplier.setModel(SSSupplierTableModel.getDropDownModel());
        iSupplier.setSearchColumns(0, 1);
        iSupplier.setAllowCustomValues(false);

        iSupplier.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSSupplier selected) {
                if (selected != null) {
                    iSupplierInvoice.setSupplier(selected);
                    iSupplierInvoice.setCurrencyRate(
                            selected.getCurrency() == null
                                    ? new BigDecimal(1)
                                    : selected.getCurrency().getExchangeRate());
                    iPaymentTerm = selected.getPaymentTerm();
                    iSupplierInvoice.setPaymentTerm(iPaymentTerm);
                    iSupplierInvoice.setDueDate();
                    setSupplierInvoice(iSupplierInvoice, bNewSupplierInvoice);
                }
            }
        });

        iDate.addChangeListener(this);

        new SSTraversalAction(iTable) {
            @Override
            protected Point doTraversal(Point iPosition) {
                if (iPosition.x <= 5) {
                    iPosition.x = iPosition.x + 1;
                }
                if (iPosition.x == 6) {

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
                SSSupplierInvoiceRow iSelected = iModel.getSelectedRow(iTable);

                if (iSelected != null) {

                    SSQueryDialog dialog = new SSQueryDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "tenderframe.deleterow",
                            iSelected.toString());

                    if (dialog.getResponce() != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        iCurrency.getComboBox().setModel(SSCurrencyTableModel.getDropDownModel());
        iCurrency.getComboBox().setSearchColumns(0);
        iCurrency.setEditingFactory(SSCurrencyTableModel.getEditingFactory(iOwner));

        iCurrency.getComboBox().addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSCurrency selected) {
                if (selected != null) {
                    iCurrencyRate.setValue(selected.getExchangeRate());
                }

                iModel.fireTableDataChanged();
            }
        });

        iCurrencyRate.addPropertyChangeListener("value", evt -> {

                iSupplierInvoice.setCurrencyRate(iCurrencyRate.getValue());
                updateSumFields();

            });

        iRefreshVoucher.addActionListener(e -> {

                SSVoucher iVoucher = iSupplierInvoice.generateVoucher();

                iVoucherTableModel.setVoucher(iVoucher);

            });

        iTaxSum.addPropertyChangeListener("value", evt -> {

                iSupplierInvoice.setTaxSum(iTaxSum.getValue());
                updateSumFields();

            });

        iRoundingSum.addPropertyChangeListener("value", evt -> {

                iSupplierInvoice.setRoundingSum(iRoundingSum.getValue());
                updateSumFields();

            });

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iSupplier);
        iInputVerifier.update();

        addKeyListeners();

    }

    public void actionPerformed(ActionEvent e) {
        SSSupplier nSupplier = iSupplierInvoice.getSupplier();

        if (nSupplier != null) {
            iSupplierInvoice.setLocalDate(iDate.getLocalDate());
            iPaymentTerm = nSupplier.getPaymentTerm();
            iSupplierInvoice.setPaymentTerm(iPaymentTerm);
            iSupplierInvoice.setDueDate();
            iDueDate.setLocalDate(iSupplierInvoice.getLocalDueDate());
        }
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
        iCorrectionTableModel.fireTableDataChanged();
    }

    /**
     *
     * @return The debet - credit
     */
    private BigDecimal getDifference() {
        BigDecimal iCreditSum = new BigDecimal(0);
        BigDecimal iDebetSum = new BigDecimal(0);

        for (SSVoucherRow iRow : iCorrectionTableModel.getObjects()) {
            if (iRow.getDebet() != null) {
                iDebetSum = iDebetSum.add(iRow.getDebet());
            } else if (iRow.getCredit() != null) {
                iCreditSum = iCreditSum.add(iRow.getCredit());
            }
        }
        return iDebetSum.subtract(iCreditSum);

    }

    public void dispose() {

        iSupplier.dispose();
        iSupplier = null;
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
        // if(iPaymentTerm!=null)
        // iPaymentTerm.dispose();

        // iPaymentTerm=null;
        iCurrency.dispose();
        iCurrency = null;
        iDefaultAccounts.dispose();
        iDefaultAccounts = null;
        iTotalSum.removeAll();
        iTotalSum = null;
        iModel = null;
        iInputVerifier = null;
        iCurrencyRate.removeAll();
        iCurrencyRate = null;
        iPurchaseOrder.removeAll();
        iPurchaseOrder = null;
        iReferencenumber.removeAll();
        iReferencenumber = null;
        iNetSum.removeAll();
        iNetSum = null;
        iVoucherTable.dispose();
        iVoucherTable = null;
        iVoucherTableModel = null;
        iDueDate.dispose();
        iDueDate = null;
        ActionListener[] iActionListeners = iRefreshVoucher.getActionListeners();

        for (ActionListener iActionListener : iActionListeners) {
            iRefreshVoucher.removeActionListener(iActionListener);
        }
        iRefreshVoucher = null;
        iInputVerifier = null;
        iEntered = null;
        iBGCEntered = null;
        iTaxSum = null;
        iCorrectionTable.dispose();
        iCorrectionTable = null;
        iCorrectionTableModel = null;
        isStockInfluencing = null;
    }

    /**
     *
     * @return
     */
    public boolean isValid() {
        var validation = SupplierInvoiceValidator.validate(getSupplierInvoice());
        return SSValidationDialog.showIfInvalid(iPanel, "Leverantörsfakturan",
                validation.issues().stream().map(issue -> SSValidationDialog.formatIssue(issue.row(), issue.message())).toList());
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
     * @param iSupplierInvoice
     * @param iNewSupplierInvoice
     */
    public void setSupplierInvoice(SSSupplierInvoice iSupplierInvoice, boolean iNewSupplierInvoice) {
        bNewSupplierInvoice = iNewSupplierInvoice;
        SSNewCompany iCompany = SSDB.getInstance().getCurrentCompany();

        this.iSupplierInvoice = iSupplierInvoice;

        List<SSSupplier     > iSuppliers = SSDB.getInstance().getSuppliers();
        List<SSPurchaseOrder> iOrders = SSDB.getInstance().getPurchaseOrders();

        iVoucherTableModel.setVoucher(iSupplierInvoice.getVoucher());
        iCorrectionTableModel.setVoucher(iSupplierInvoice.getCorrection());

        iModel.setObjects(this.iSupplierInvoice.getRows());

        // Fakturatnummer
        iNumber.setValue(this.iSupplierInvoice.getNumber());
        // Offertdatum

        iDate.setLocalDate(this.iSupplierInvoice.getLocalDate());
        // Kund nummer
        iSupplier.setSelected(this.iSupplierInvoice.getSupplier(iSuppliers));

        // Betalningsvillkor
        /* if(!bNewSupplierInvoice)
         {
         iPaymentTerm=this.iSupplierInvoice.getSupplier(iSuppliers).getPaymentTerm();
         }
         else
         {

         }*/

        // Ordernummer
        iPurchaseOrder.setValue(getPurchaseOrderNumbers(iSupplierInvoice));

        iTaxSum.setValue(iSupplierInvoice.getTaxSum());

        iRoundingSum.setValue(
                iSupplierInvoice.getRoundingSum() == null
                        ? new BigDecimal(0)
                        : iSupplierInvoice.getRoundingSum());
        // OCR/Referens nummer
        iReferencenumber.setText(this.iSupplierInvoice.getReferencenumber());

        // Valuta
        iCurrency.setSelected(this.iSupplierInvoice.getCurrency());
        // Valutakurs
        iCurrencyRate.setValue(this.iSupplierInvoice.getCurrencyRate());
        // Förfallodag
        iDueDate.setLocalDate(this.iSupplierInvoice.getLocalDueDate());

        // Standard konton
        iDefaultAccounts.setDefaultAccounts(this.iSupplierInvoice.getDefaultAccounts());
        // Bokförd
        iEntered.setSelected(this.iSupplierInvoice.isEntered());
        // Betald via bankgirocentralen
        iBGCEntered.setSelected(iSupplierInvoice.isBGCEntered());
        // lagerför
        isStockInfluencing.setSelected(this.iSupplierInvoice.isStockInfluencing());

        updateSumFields();

        iInputVerifier.update();
    }

    /**
     * @return
     */
    public SSSupplierInvoice getSupplierInvoice() {
        // Offertdatum
        iSupplierInvoice.setLocalDate(iDate.getLocalDate());
        // Kund nummer
        iSupplierInvoice.setSupplier(iSupplier.getSelected());
        // OCR/Referens nummer
        iSupplierInvoice.setReferencenumber(iReferencenumber.getText());
        // Valuta
        iSupplierInvoice.setCurrency(iCurrency.getSelected());
        // Valutakurs
        iSupplierInvoice.setCurrencyRate(iCurrencyRate.getValue());
        // Förfallodag
        iSupplierInvoice.setLocalDueDate(iDueDate.getLocalDate());

        iSupplierInvoice.setTaxSum(iTaxSum.getValue());

        iSupplierInvoice.setRoundingSum(iRoundingSum.getValue());
        // Standard konton
        iSupplierInvoice.setDefaultAccounts(iDefaultAccounts.getDefaultAccounts());
        // Bokförd
        iSupplierInvoice.setEntered(iEntered.isSelected());
        // Betald via bankgirocentralen
        iSupplierInvoice.setBGCEntered(iBGCEntered.isSelected());

        // Lagerför
        iSupplierInvoice.setStockInfluencing(isStockInfluencing.isSelected());

        // Generera verifikationen
        iSupplierInvoice.generateVoucher();

        return iSupplierInvoice;

    }

    public void addKeyListeners() {

        SwingUtilities.invokeLater(() -> iSupplier.getComponent(0).requestFocusInWindow());

        iSupplier.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iReferencenumber.requestFocusInWindow());
                }
            }
        });

        iReferencenumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDate.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDueDate.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iDueDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iCurrency.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iCurrency.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iCurrencyRate.requestFocusInWindow());
                }
            }
        });

        iCurrencyRate.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iTaxSum.requestFocusInWindow());
                }
            }
        });

        iTaxSum.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iRoundingSum.requestFocusInWindow());
                }
            }
        });

        iRoundingSum.addKeyListener(new KeyAdapter() {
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

        iNumber.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                SwingUtilities.invokeLater(() -> iSupplier.getComponent(0).requestFocusInWindow());
            }
        });

    }

    /**
     *
     * @param iInvoice
     * @return
     */
    private String getPurchaseOrderNumbers(SSSupplierInvoice iInvoice) {
        List<SSPurchaseOrder> iOrders = SSPurchaseOrderMath.getOrdersForInvoice(iInvoice);

        if (iOrders.isEmpty()) {
            return "Fakturan har inga ordrar";
        }

        Collections.sort(iOrders, (o1, o2) -> o1.getNumber() - o2.getNumber());

        StringBuilder sb = new StringBuilder();

        for (SSPurchaseOrder iOrder : iOrders) {

            if (sb.length() > 0) {
                sb.append(", ");
            }

            sb.append(iOrder.getNumber());
        }
        return sb.toString();
    }

    public void setOrderNumbers(List<SSPurchaseOrder> iOrders) {
        String iOrdersForInvoice = "";

        for (SSPurchaseOrder iOrder : iOrders) {
            iOrdersForInvoice += iOrder.getNumber() + ", ";
        }
        iOrdersForInvoice = iOrdersForInvoice.substring(0,
                iOrdersForInvoice.lastIndexOf(", "));
        iPurchaseOrder.setText(iOrdersForInvoice);
    }

    /**
     *
     */
    private void updateSumFields() {
        BigDecimal iNetSum = SSSupplierInvoiceMath.getNetSum(iSupplierInvoice);
        BigDecimal iTotalSum = SSSupplierInvoiceMath.getTotalSum(iSupplierInvoice);

        this.iNetSum.setValue(iNetSum);
        this.iTotalSum.setValue(iTotalSum);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.gui.supplierinvoice.panel.SSSupplierInvoicePanel");
        sb.append("{bNewSupplierInvoice=").append(bNewSupplierInvoice);
        sb.append(", iBGCEntered=").append(iBGCEntered);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iCorrectionTable=").append(iCorrectionTable);
        sb.append(", iCorrectionTableModel=").append(iCorrectionTableModel);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iCurrencyRate=").append(iCurrencyRate);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iDueDate=").append(iDueDate);
        sb.append(", iEntered=").append(iEntered);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNetSum=").append(iNetSum);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iPurchaseOrder=").append(iPurchaseOrder);
        sb.append(", iReferencenumber=").append(iReferencenumber);
        sb.append(", iRefreshVoucher=").append(iRefreshVoucher);
        sb.append(", iRoundingSum=").append(iRoundingSum);
        sb.append(", isStockInfluencing=").append(isStockInfluencing);
        sb.append(", iSupplier=").append(iSupplier);
        sb.append(", iSupplierInvoice=").append(iSupplierInvoice);
        sb.append(", iTable=").append(iTable);
        sb.append(", iTaxSum=").append(iTaxSum);
        sb.append(", iTotalSum=").append(iTotalSum);
        sb.append(", iVoucherTable=").append(iVoucherTable);
        sb.append(", iVoucherTableModel=").append(iVoucherTableModel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JTabbedPane jTabbedPane = new JTabbedPane();
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierinvoiceframe.panel.1"), null, jPanel2, null);
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 120), null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(6, 6, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("supplierinvoiceframe.number"));
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel3.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("invoiceframe.date"));
        jPanel3.add(jLabel2, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel3.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iReferencenumber = new JTextField();
        jPanel3.add(this.iReferencenumber, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("supplierinvoiceframe.referencenumber"));
        jPanel3.add(jLabel3, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("supplierinvoiceframe.supplier"));
        jPanel3.add(jLabel4, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("supplierinvoiceframe.ordernr"));
        jPanel3.add(jLabel5, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iDate).setEnabled(true);
        jPanel3.add(this.iDate, new GridConstraints(0, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        this.iDueDate = new SSDateChooser();
        this.iDueDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel3.add(this.iDueDate, new GridConstraints(1, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("invoiceframe.paymentday"));
        jPanel3.add(jLabel6, new GridConstraints(1, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("supplierinvoiceframe.currency"));
        jPanel3.add(jLabel7, new GridConstraints(2, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrency = new SSEditableTableComboBox<>();
        jPanel3.add(this.iCurrency, new GridConstraints(2, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iTaxSum = new SSBigDecimalTextField();
        this.iTaxSum.setEditable(true);
        this.iTaxSum.setFractionDigits(2);
        jPanel3.add(this.iTaxSum, new GridConstraints(4, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCurrencyRate = new SSBigDecimalTextField();
        this.iCurrencyRate.setEditable(true);
        this.iCurrencyRate.setFractionDigits(5);
        jPanel3.add(this.iCurrencyRate, new GridConstraints(3, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("supplierinvoiceframe.currencyrate"));
        jPanel3.add(jLabel8, new GridConstraints(3, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("supplierinvoiceframe.taxsum"));
        jPanel3.add(jLabel9, new GridConstraints(4, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPurchaseOrder = new JFormattedTextField();
        this.iPurchaseOrder.setEditable(false);
        jPanel3.add(this.iPurchaseOrder, new GridConstraints(1, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        this.iSupplier = new SSTableComboBox<>();
        jPanel3.add(this.iSupplier, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel10 = new JLabel();
        jLabel10.setText("\u00d6resavrundning:");
        jPanel3.add(jLabel10, new GridConstraints(5, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iRoundingSum = new SSBigDecimalTextField();
        this.iRoundingSum.setEditable(true);
        this.iRoundingSum.setFractionDigits(2);
        jPanel3.add(this.iRoundingSum, new GridConstraints(5, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(3, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        Spacer spacer2 = new Spacer();
        jPanel4.add(spacer2, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 2, new Insets(0, 2, 4, 2), 2, 0, false, false));
        jPanel4.add(jPanel5, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel5.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("supplierinvoiceframe.totalsum"));
        jPanel5.add(jLabel11, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTotalSum = new SSBigDecimalTextField();
        this.iTotalSum.setEditable(false);
        jPanel5.add(this.iTotalSum, new GridConstraints(1, 1, 1, 1, 0, 1, 7, 3,
                new Dimension(150, -1), new Dimension(150, -1), null));
        this.iNetSum = new SSBigDecimalTextField();
        this.iNetSum.setEditable(false);
        jPanel5.add(this.iNetSum, new GridConstraints(1, 0, 1, 1, 0, 1, 7, 3,
                new Dimension(150, -1), new Dimension(150, -1), null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("supplierinvoiceframe.netsum"));
        jPanel5.add(jLabel12, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierinvoiceframe.panel.2"), null, jPanel6, null);
        Spacer spacer3 = new Spacer();
        jPanel6.add(spacer3, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer4 = new Spacer();
        jPanel6.add(spacer4, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel6.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierinvoiceframe.panel.3"), null, jPanel7, null);
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel7.add(jPanel8, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel8.add(jScrollPane2, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iCorrectionTable = new SSTable();
        jScrollPane2.setViewportView(this.iCorrectionTable);
        JLabel jLabel13 = new JLabel();
        jLabel13.setHorizontalAlignment(2);
        jLabel13.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("supplierinvoiceframe.correction"));
        jLabel13.setVerticalAlignment(1);
        jLabel13.setVerticalTextPosition(1);
        jPanel8.add(jLabel13, new GridConstraints(0, 0, 1, 3, 8, 3, 0, 0,
                null, null, null));
        Spacer spacer5 = new Spacer();
        jPanel7.add(spacer5, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer6 = new Spacer();
        jPanel7.add(spacer6, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(5, 2, new Insets(4, 4, 4, 4), 0, 0, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierinvoiceframe.panel.4"), null, jPanel9, null);
        Spacer spacer7 = new Spacer();
        jPanel9.add(spacer7, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel9.add(jPanel10, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel10.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane3 = new JScrollPane();
        jPanel10.add(jScrollPane3, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iVoucherTable = new SSTable();
        jScrollPane3.setViewportView(this.iVoucherTable);
        this.iRefreshVoucher = new JButton();
        SwingText.setButton(this.iRefreshVoucher, SSBundle.getBundle().getString("invoiceframe.voucherrefresh"));
        jPanel10.add(this.iRefreshVoucher, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, null, null));
        Spacer spacer8 = new Spacer();
        jPanel10.add(spacer8, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel14 = new JLabel();
        jLabel14.setHorizontalAlignment(2);
        jLabel14.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("supplierinvoiceframe.voucher"));
        jLabel14.setVerticalAlignment(1);
        jLabel14.setVerticalTextPosition(1);
        jPanel10.add(jLabel14, new GridConstraints(0, 0, 1, 1, 8, 3, 0, 0,
                null, null, null));
        this.iEntered = new JCheckBox();
        SwingText.setButton(this.iEntered, SSBundle.getBundle().getString("supplierinvoiceframe.entered"));
        jPanel9.add(this.iEntered, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        Spacer spacer9 = new Spacer();
        jPanel9.add(spacer9, new GridConstraints(4, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.isStockInfluencing = new JCheckBox();
        SwingText.setButton(this.isStockInfluencing, SSBundle.getBundle().getString("invoiceframe.updatestock"));
        jPanel9.add(this.isStockInfluencing, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iBGCEntered = new JCheckBox();
        SwingText.setButton(this.iBGCEntered, SSBundle.getBundle().getString("supplierinvoiceframe.bgcentered"));
        jPanel9.add(this.iBGCEntered, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
    }
}
