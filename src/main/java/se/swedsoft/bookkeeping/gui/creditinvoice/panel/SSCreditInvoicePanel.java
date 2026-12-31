package se.swedsoft.bookkeeping.gui.creditinvoice.panel;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;


import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.*;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.customer.util.SSCustomerTableModel;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInvoiceRowTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryWayTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSPaymentTermTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellRenderer;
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
import java.text.NumberFormat;
import java.util.Map;


/**
 * User: Andreas Lago
 * Date: 2006-mar-24
 * Time: 11:21:13
 */
public class SSCreditInvoicePanel {

    private SSCreditInvoice iCreditInvoice;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JFormattedTextField iNumber;

    private JFormattedTextField iCrediting;

    private SSBigDecimalTextField iCurrencyRate;

    private SSDateChooser iDate;

    private SSTableComboBox<SSCustomer> iCustomer;

    private JTextField iCustomerName;

    private JCheckBox iTaxFree;

    private SSBigDecimalTextField iDelayInterest;

    private SSAdressPanel iDeliveryAddress;

    private SSAdressPanel iInvoiceAddress;

    private JTextArea iText;

    private JTextField iYourContactPerson;

    private JTextField iOurContactPerson;

    private SSBigDecimalTextField iTaxRate1;

    private SSBigDecimalTextField iTaxRate2;

    private SSBigDecimalTextField iTaxRate3;

    private JCheckBox iEuSaleCommodity;

    private JCheckBox iEuSaleYhirdPartCommodity;

    private SSEditableTableComboBox<SSDeliveryWay > iDeliveryWay;

    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;

    private SSEditableTableComboBox<SSPaymentTerm > iPaymentTerm;

    private SSEditableTableComboBox<SSCurrency    > iCurrency;

    private SSTable iTable;

    private SSDefaultAccountPanel iDefaultAccounts;

    private JCheckBox iEntered;

    private SSBigDecimalTextField iNetSum;
    private SSBigDecimalTextField iTaxSum1;
    private SSBigDecimalTextField iTaxSum2;
    private SSBigDecimalTextField iTaxSum3;
    private SSBigDecimalTextField iRoundingSum;
    private SSBigDecimalTextField iTotalSum;

    private JLabel iTaxLabel1;
    private JLabel iTaxLabel2;
    private JLabel iTaxLabel3;

    private JCheckBox iSavecustomerandproducts;

    private SSInvoiceRowTableModel  iModel;

    private SSTable iVoucherTable;

    private SSVoucherRowTableModelOld iVoucherTableModel;

    private JButton iRefreshVoucher;

    private SSInputVerifier iInputVerifier;
    private JCheckBox isStockInfluencing;

    /**
     *
     * @param iOwner
     */
    public SSCreditInvoicePanel(final SSDialog iOwner) {
        initializeUi();
        iNumber.setFormatterFactory(
                new DefaultFormatterFactory(new NumberFormatter(new DecimalFormat("0"))));
        iNumber.setHorizontalAlignment(JTextField.RIGHT);

        iTable.setColorReadOnly(true);
        iTable.setColumnSortingEnabled(false);
        iTable.setSingleSelect();

        iModel = new SSInvoiceRowTableModel();
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_PRODUCT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_DESCRIPTION, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_UNITPRICE, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_QUANTITY, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_UNIT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_DISCOUNT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_SUM, false);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_TAX, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_ACCOUNT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_PROJECT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_RESULTUNIT, true);
        iModel.setupTable(iTable);

        iModel.addTableModelListener(e -> updateSumFields());
        iVoucherTableModel = new SSVoucherRowTableModelOld(false, true);

        iVoucherTable.setModel(iVoucherTableModel);

        SSVoucherRowTableModelOld.setupTable(iVoucherTable, iVoucherTableModel);

        iCustomer.setModel(SSCustomerTableModel.getDropDownModel());
        iCustomer.setSearchColumns(0, 1);
        iCustomer.setAllowCustomValues(true);

        iCustomer.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSCustomer selected) {
                if (selected != null) {
                    iModel.setCustomer(selected);
                    iCreditInvoice.setCustomer(selected);
                    if (selected.getDiscount() != null) {
                        for (SSSaleRow iRow : iModel.getObjects()) {
                            iRow.setDiscount(
                                    selected.getDiscount().doubleValue()
                                            == new BigDecimal(0).doubleValue()
                                                    ? null
                                                    : selected.getDiscount());
                        }
                    }
                    setCreditInvoice(iCreditInvoice);
                }
            }
        });

        new SSTraversalAction(iTable) {
            @Override
            protected Point doTraversal(Point iPosition) {
                if (iPosition.x <= 4) {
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
                SSSaleRow iSelected = iModel.getSelectedRow(iTable);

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

        iDeliveryWay.getComboBox().setModel(SSDeliveryWayTableModel.getDropDownModel());
        iDeliveryWay.getComboBox().setSearchColumns(0);
        iDeliveryWay.setEditingFactory(SSDeliveryWayTableModel.getEditingFactory(iOwner));

        iDeliveryTerm.getComboBox().setModel(SSDeliveryTermTableModel.getDropDownModel());
        iDeliveryTerm.getComboBox().setSearchColumns(0);
        iDeliveryTerm.setEditingFactory(SSDeliveryTermTableModel.getEditingFactory(iOwner));

        iPaymentTerm.getComboBox().setModel(SSPaymentTermTableModel.getDropDownModel());
        iPaymentTerm.getComboBox().setSearchColumns(0);
        iPaymentTerm.setEditingFactory(SSPaymentTermTableModel.getEditingFactory(iOwner));

        iTaxRate1.addPropertyChangeListener("value", evt -> {

                // Momssats 1
                iCreditInvoice.setTaxRate1(iTaxRate1.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate2.addPropertyChangeListener("value", evt -> {

                // Momssats 2
                iCreditInvoice.setTaxRate2(iTaxRate2.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate3.addPropertyChangeListener("value", evt -> {

                // Momssats
                iCreditInvoice.setTaxRate3(iTaxRate3.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxFree.addActionListener(e -> {

                // Momsfritt
                iCreditInvoice.setTaxFree(iTaxFree.isSelected());

                updateSumFields();

            });

        iRefreshVoucher.addActionListener(e -> {

                SSVoucher iVoucher = iCreditInvoice.generateVoucher();

                iVoucherTableModel.setVoucher(iVoucher);

            });

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iCustomer);
        iInputVerifier.add(iCustomerName);


        addKeyListeners();

    }

    public void dispose() {
        iModel.setCustomer(null);
        iPanel.removeAll();
        iPanel = null;
        iButtonPanel.dispose();
        iButtonPanel = null;
        iCrediting.removeAll();
        iCrediting = null;
        iTable.dispose();
        iTable = null;
        iNumber.removeAll();
        iNumber = null;
        iCurrencyRate.removeAll();
        iCurrencyRate = null;
        iDate.dispose();
        iDate = null;
        iCustomer.dispose();
        iCustomer = null;
        iCustomerName = null;
        iTaxFree = null;
        iDelayInterest = null;
        iDeliveryAddress = null;
        iInvoiceAddress = null;
        iText.removeAll();
        iText = null;
        iYourContactPerson.removeAll();
        iYourContactPerson = null;
        iOurContactPerson.removeAll();
        iOurContactPerson = null;
        PropertyChangeListener[] iPropertyChangeListeners = iTaxRate1.getPropertyChangeListeners();

        for (PropertyChangeListener iPropertyChangeListener : iPropertyChangeListeners) {
            iTaxRate1.removePropertyChangeListener(iPropertyChangeListener);
        }
        iTaxRate1.removeAll();
        iTaxRate1 = null;
        iPropertyChangeListeners = iTaxRate2.getPropertyChangeListeners();
        for (PropertyChangeListener iPropertyChangeListener : iPropertyChangeListeners) {
            iTaxRate2.removePropertyChangeListener(iPropertyChangeListener);
        }
        iTaxRate2.removeAll();
        iTaxRate2 = null;
        iPropertyChangeListeners = iTaxRate3.getPropertyChangeListeners();
        for (PropertyChangeListener iPropertyChangeListener : iPropertyChangeListeners) {
            iTaxRate3.removePropertyChangeListener(iPropertyChangeListener);
        }
        iTaxRate3.removeAll();
        iTaxRate3 = null;
        iEuSaleCommodity.removeAll();
        iEuSaleCommodity = null;
        iEuSaleYhirdPartCommodity.removeAll();
        iEuSaleYhirdPartCommodity = null;
        iDeliveryWay.dispose();
        iDeliveryWay = null;
        iDeliveryTerm.dispose();
        iDeliveryTerm = null;
        iPaymentTerm.dispose();
        iPaymentTerm = null;
        iCurrency.dispose();
        iCurrency = null;
        iDefaultAccounts.dispose();
        iDefaultAccounts = null;
        iNetSum.removeAll();
        iNetSum = null;
        iTaxSum1.removeAll();
        iTaxSum1 = null;
        iTaxSum2.removeAll();
        iTaxSum2 = null;
        iTaxSum3.removeAll();
        iTaxSum3 = null;
        iRoundingSum.removeAll();
        iRoundingSum = null;
        iTotalSum.removeAll();
        iTotalSum = null;

        iTaxLabel1 = null;
        iTaxLabel2 = null;
        iTaxLabel3 = null;

        iSavecustomerandproducts = null;

        iModel = null;

        iInputVerifier = null;
        iVoucherTable.dispose();
        iVoucherTable = null;
        ActionListener[] iActionListeners = iRefreshVoucher.getActionListeners();

        for (ActionListener iActionListener : iActionListeners) {
            iRefreshVoucher.removeActionListener(iActionListener);
        }
        iRefreshVoucher.removeAll();
        iRefreshVoucher = null;

        // iModel.dispose();
        iModel = null;
        iVoucherTableModel = null;

        iEntered = null;
        isStockInfluencing = null;
        iInputVerifier = null;
    }

    /**
     *
     * @return
     */
    public boolean isValid() {
        if (iInputVerifier.isValid()) {
            return true;
        }
        return SSValidationDialog.showIfInvalid(iPanel, "Kreditfakturan", java.util.List.of("Giltig kund och kundnamn krävs."));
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
     * @param pOrder
     */
    public void setCreditInvoice(SSCreditInvoice pOrder) {
        iCreditInvoice = pOrder;

        iVoucherTableModel.setVoucher(iCreditInvoice.getVoucher());

        iModel.setObjects(iCreditInvoice.getRows());

        // Fakturatnummer
        iNumber.setValue(iCreditInvoice.getNumber());
        // Ordernummer
        iCrediting.setValue(iCreditInvoice.getCreditingNr());
        // iCrediting.setSelected(iCreditInvoice.getCrediting( SSDB.getInstance().getInvoices() ) );
        // Offertdatum
        iDate.setLocalDate(iCreditInvoice.getLocalDate());
        // Kund nummer
        iCustomer.setText(iCreditInvoice.getCustomerNr());
        for (SSCustomer pCustomer : SSDB.getInstance().getCustomers()) {
            if (pCustomer.getNumber().equals(iCustomer.getText())) {
                iModel.setCustomer(pCustomer);
            }
        }
        // Kund namn
        iCustomerName.setText(iCreditInvoice.getCustomerName());
        // Vår kontaktperson:
        iOurContactPerson.setText(iCreditInvoice.getOurContactPerson());
        // Er kontaktperson:
        iYourContactPerson.setText(iCreditInvoice.getYourContactPerson());
        // Dröjsmålsränta
        iDelayInterest.setValue(iCreditInvoice.getDelayInterest());

        // Valuta
        iCurrency.setSelected(iCreditInvoice.getCurrency());
        // Valutakurs
        iCurrencyRate.setValue(iCreditInvoice.getCurrencyRate());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iCreditInvoice.getPaymentTerm(), true);
        // Leveransvilkor
        iDeliveryTerm.setSelected(iCreditInvoice.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iCreditInvoice.getDeliveryWay());

        // Bokförd
        iEntered.setSelected(iCreditInvoice.isEntered());
        // Lagerför
        isStockInfluencing.setSelected(iCreditInvoice.isStockInfluencing());

        // Momsfritt
        iTaxFree.setSelected(iCreditInvoice.getTaxFree());
        // Momssats 1
        iTaxRate1.setValue(iCreditInvoice.getTaxRate1());
        // Momssats 2
        iTaxRate2.setValue(iCreditInvoice.getTaxRate2());
        // Momssats 3
        iTaxRate3.setValue(iCreditInvoice.getTaxRate3());
        // EU-försäljning varor
        iEuSaleCommodity.setSelected(iCreditInvoice.getEuSaleCommodity());
        // EU-försäljning trepart varor
        iEuSaleYhirdPartCommodity.setSelected(iCreditInvoice.getEuSaleThirdPartCommodity());

        // Offerttext
        iText.setText(iCreditInvoice.getText());

        // Fakturaadress
        iInvoiceAddress.setAdress(iCreditInvoice.getInvoiceAddress());
        // Leveransadress
        iDeliveryAddress.setAdress(iCreditInvoice.getDeliveryAddress());
        // Standard konton
        iDefaultAccounts.setDefaultAccounts(iCreditInvoice.getDefaultAccounts());

        updateSumFields();
        updateTaxTexts();

        iSavecustomerandproducts.setSelected(true);

        iInputVerifier.update();
    }

    /**
     * @return
     */
    public SSCreditInvoice getCreditInvoice() {
        // Offertdatum
        iCreditInvoice.setLocalDate(iDate.getLocalDate());
        // Kund nummer
        iCreditInvoice.setCustomerNr(iCustomer.getText());
        // Kund namn
        iCreditInvoice.setCustomerName(iCustomerName.getText());
        // Vår kontaktperson:
        iCreditInvoice.setOurContactPerson(iOurContactPerson.getText());
        // Er kontaktperson:
        iCreditInvoice.setYourContactPerson(iYourContactPerson.getText());
        // Dröjsmålsränta
        iCreditInvoice.setDelayInterest(iDelayInterest.getValue());
        // Valuta
        iCreditInvoice.setCurrency(iCurrency.getSelected());
        // Valutakurs
        iCreditInvoice.setCurrencyRate(iCurrencyRate.getValue());
        // Betalningsvilkor
        iCreditInvoice.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iCreditInvoice.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iCreditInvoice.setDeliveryWay(iDeliveryWay.getSelected());
        // Momsfritt
        iCreditInvoice.setTaxFree(iTaxFree.isSelected());

        // Momssats 1
        iCreditInvoice.setTaxRate1(iTaxRate1.getValue());
        // Momssats 2
        iCreditInvoice.setTaxRate2(iTaxRate2.getValue());
        // Momssats
        iCreditInvoice.setTaxRate3(iTaxRate3.getValue());
        // Bokförd
        iCreditInvoice.setEntered(iEntered.isSelected());
        // Lagerför
        iCreditInvoice.setStockInfluencing(isStockInfluencing.isSelected());

        // Offerttext
        iCreditInvoice.setText(iText.getText());

        // Fakturaadress
        iCreditInvoice.setInvoiceAddress(iInvoiceAddress.getAddress());
        // Leveransadress
        iCreditInvoice.setDeliveryAddress(iDeliveryAddress.getAddress());
        // Standard konton
        iCreditInvoice.setDefaultAccounts(iDefaultAccounts.getDefaultAccounts());

        // Generera verifikationen
        iCreditInvoice.generateVoucher();

        return iCreditInvoice;

    }

    public void addKeyListeners() {

        SwingUtilities.invokeLater(() -> iCustomerName.requestFocusInWindow());

        iCustomerName.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOurContactPerson.requestFocusInWindow());
                }
            }
        });

        iOurContactPerson.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iYourContactPerson.requestFocusInWindow());
                }
            }
        });

        iYourContactPerson.addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(
                            () -> iDeliveryTerm.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iDeliveryTerm.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iPaymentTerm.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iPaymentTerm.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iDeliveryWay.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iDeliveryWay.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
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
                SwingUtilities.invokeLater(() -> iCustomerName.requestFocusInWindow());
            }
        });

        iInvoiceAddress.addKeyListeners();
        iDeliveryAddress.addKeyListeners();
    }

    /**
     *
     * @return
     */
    public boolean doSaveCustomerAndProducts() {
        return iSavecustomerandproducts.isSelected();
    }

    /**
     *
     */
    private void updateTaxTexts() {
        SSTaxCodeCellEditor   iEditor = new SSTaxCodeCellEditor();
        SSTaxCodeCellRenderer iRenderer = new SSTaxCodeCellRenderer();

        String iTaxText = SSBundle.getBundle().getString("tenderframe.tax");

        BigDecimal iTaxRate1 = this.iTaxRate1.getValue() == null
                ? new BigDecimal(25)
                : this.iTaxRate1.getValue();
        BigDecimal iTaxRate2 = this.iTaxRate2.getValue() == null
                ? new BigDecimal(12)
                : this.iTaxRate2.getValue();
        BigDecimal iTaxRate3 = this.iTaxRate3.getValue() == null
                ? new BigDecimal(6)
                : this.iTaxRate3.getValue();

        NumberFormat iFormat = GuiNumbers.format();

        iEditor.setValue(SSTaxCode.TAXRATE_0, new BigDecimal(0));
        iEditor.setValue(SSTaxCode.TAXRATE_1, iTaxRate1);
        iEditor.setValue(SSTaxCode.TAXRATE_2, iTaxRate2);
        iEditor.setValue(SSTaxCode.TAXRATE_3, iTaxRate3);

        iRenderer.setValue(SSTaxCode.TAXRATE_0, new BigDecimal(0));
        iRenderer.setValue(SSTaxCode.TAXRATE_1, iTaxRate1);
        iRenderer.setValue(SSTaxCode.TAXRATE_2, iTaxRate2);
        iRenderer.setValue(SSTaxCode.TAXRATE_3, iTaxRate3);

        iTaxLabel1.setText(iTaxText + ' ' + iFormat.format(iTaxRate1) + '%');
        iTaxLabel2.setText(iTaxText + ' ' + iFormat.format(iTaxRate2) + '%');
        iTaxLabel3.setText(iTaxText + ' ' + iFormat.format(iTaxRate3) + '%');

        iTable.setDefaultEditor(SSTaxCode.class, iEditor);
        iTable.setDefaultRenderer(SSTaxCode.class, iRenderer);

        iModel.fireTableDataChanged();
    }

    /**
     *
     */
    private void updateSumFields() {
        BigDecimal                 iNetSum = SSInvoiceMath.getNetSum(iCreditInvoice);
        Map<SSTaxCode, BigDecimal> iTaxSum = SSInvoiceMath.getTaxSum(iCreditInvoice);
        BigDecimal                 iTotalSum = SSInvoiceMath.getTotalSum(iCreditInvoice);
        BigDecimal                 iRounding = SSInvoiceMath.getRounding(iCreditInvoice);

        this.iNetSum.setValue(iNetSum);
        iTaxSum1.setValue(iTaxSum.get(SSTaxCode.TAXRATE_1));
        iTaxSum2.setValue(iTaxSum.get(SSTaxCode.TAXRATE_2));
        iTaxSum3.setValue(iTaxSum.get(SSTaxCode.TAXRATE_3));
        if (!SSDB.getInstance().getCurrentCompany().isRoundingOff()) {
            iRoundingSum.setValue(iRounding);
        }
        this.iTotalSum.setValue(iTotalSum);
    }

    /**
     *
     * @param iSelected
     */
    public void setSavecustomerandproductsSelected(boolean iSelected) {
        iSavecustomerandproducts.setSelected(iSelected);

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.creditinvoice.panel.SSCreditInvoicePanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCrediting=").append(iCrediting);
        sb.append(", iCreditInvoice=").append(iCreditInvoice);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iCurrencyRate=").append(iCurrencyRate);
        sb.append(", iCustomer=").append(iCustomer);
        sb.append(", iCustomerName=").append(iCustomerName);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iDelayInterest=").append(iDelayInterest);
        sb.append(", iDeliveryAddress=").append(iDeliveryAddress);
        sb.append(", iDeliveryTerm=").append(iDeliveryTerm);
        sb.append(", iDeliveryWay=").append(iDeliveryWay);
        sb.append(", iEntered=").append(iEntered);
        sb.append(", iEuSaleCommodity=").append(iEuSaleCommodity);
        sb.append(", iEuSaleYhirdPartCommodity=").append(iEuSaleYhirdPartCommodity);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iInvoiceAddress=").append(iInvoiceAddress);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNetSum=").append(iNetSum);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOurContactPerson=").append(iOurContactPerson);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iRefreshVoucher=").append(iRefreshVoucher);
        sb.append(", iRoundingSum=").append(iRoundingSum);
        sb.append(", iSavecustomerandproducts=").append(iSavecustomerandproducts);
        sb.append(", isStockInfluencing=").append(isStockInfluencing);
        sb.append(", iTable=").append(iTable);
        sb.append(", iTaxFree=").append(iTaxFree);
        sb.append(", iTaxLabel1=").append(iTaxLabel1);
        sb.append(", iTaxLabel2=").append(iTaxLabel2);
        sb.append(", iTaxLabel3=").append(iTaxLabel3);
        sb.append(", iTaxRate1=").append(iTaxRate1);
        sb.append(", iTaxRate2=").append(iTaxRate2);
        sb.append(", iTaxRate3=").append(iTaxRate3);
        sb.append(", iTaxSum1=").append(iTaxSum1);
        sb.append(", iTaxSum2=").append(iTaxSum2);
        sb.append(", iTaxSum3=").append(iTaxSum3);
        sb.append(", iText=").append(iText);
        sb.append(", iTotalSum=").append(iTotalSum);
        sb.append(", iVoucherTable=").append(iVoucherTable);
        sb.append(", iVoucherTableModel=").append(iVoucherTableModel);
        sb.append(", iYourContactPerson=").append(iYourContactPerson);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        JTabbedPane jTabbedPane = new JTabbedPane();
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(5, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("invoiceframe.panel.1"), null, jPanel2, null);
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 120), null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(2, 6, new Insets(0, 2, 4, 2), 2, 0, false, false));
        jPanel2.add(jPanel3, new GridConstraints(3, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("tenderframe.netsum"));
        jPanel3.add(jLabel4, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxLabel1 = new JLabel();
        SwingText.setLabel(this.iTaxLabel1, SSBundle.getBundle().getString("tenderframe.tax"));
        jPanel3.add(this.iTaxLabel1, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, new Dimension(80, -1), null));
        this.iTaxLabel2 = new JLabel();
        SwingText.setLabel(this.iTaxLabel2, SSBundle.getBundle().getString("tenderframe.tax"));
        jPanel3.add(this.iTaxLabel2, new GridConstraints(0, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxLabel3 = new JLabel();
        SwingText.setLabel(this.iTaxLabel3, SSBundle.getBundle().getString("tenderframe.tax"));
        jPanel3.add(this.iTaxLabel3, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("tenderframe.rounding"));
        jPanel3.add(jLabel5, new GridConstraints(0, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("tenderframe.totalsum"));
        jPanel3.add(jLabel6, new GridConstraints(0, 5, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNetSum = new SSBigDecimalTextField();
        this.iNetSum.setEditable(false);
        jPanel3.add(this.iNetSum, new GridConstraints(1, 0, 1, 1, 0, 1, 7, 3,
                null, null, new Dimension(-1, 20)));
        this.iTaxSum1 = new SSBigDecimalTextField();
        this.iTaxSum1.setEditable(false);
        jPanel3.add(this.iTaxSum1, new GridConstraints(1, 1, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), new Dimension(-1, 20)));
        this.iTaxSum2 = new SSBigDecimalTextField();
        this.iTaxSum2.setEditable(false);
        jPanel3.add(this.iTaxSum2, new GridConstraints(1, 2, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), new Dimension(-1, 20)));
        this.iTaxSum3 = new SSBigDecimalTextField();
        this.iTaxSum3.setEditable(false);
        jPanel3.add(this.iTaxSum3, new GridConstraints(1, 3, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), new Dimension(-1, 20)));
        this.iRoundingSum = new SSBigDecimalTextField();
        this.iRoundingSum.setEditable(false);
        jPanel3.add(this.iRoundingSum, new GridConstraints(1, 4, 1, 1, 0, 1, 7, 3,
                null, null, new Dimension(-1, 20)));
        this.iTotalSum = new SSBigDecimalTextField();
        this.iTotalSum.setEditable(false);
        jPanel3.add(this.iTotalSum, new GridConstraints(1, 5, 1, 1, 0, 1, 7, 3,
                null, null, new Dimension(-1, 20)));
        this.iSavecustomerandproducts = new JCheckBox();
        this.iSavecustomerandproducts.setHorizontalAlignment(2);
        this.iSavecustomerandproducts.setInheritsPopupMenu(false);
        this.iSavecustomerandproducts.setSelected(true);
        SwingText.setButton(this.iSavecustomerandproducts, SSBundle.getBundle().getString("tenderframe.dontsavecustomerandproducts"));
        this.iSavecustomerandproducts.setVerticalAlignment(3);
        this.iSavecustomerandproducts.setVerticalTextPosition(0);
        jPanel2.add(this.iSavecustomerandproducts, new GridConstraints(1, 0, 1, 1, 10, 0, 3, 0,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(8, 6, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("creditinvoiceframe.number"));
        jPanel4.add(jLabel7, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel4.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("invoiceframe.date"));
        jPanel4.add(jLabel8, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel4.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("tenderframe.yourcontactperson"));
        jPanel4.add(jLabel9, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourContactPerson = new JTextField();
        jPanel4.add(this.iYourContactPerson, new GridConstraints(5, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, 20)));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("tenderframe.ourcontactperson"));
        jPanel4.add(jLabel10, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOurContactPerson = new JTextField();
        jPanel4.add(this.iOurContactPerson, new GridConstraints(4, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, 20)));
        this.iCustomerName = new JTextField();
        jPanel4.add(this.iCustomerName, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, 20)));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("tenderframe.customername"));
        jPanel4.add(jLabel11, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("tenderframe.customernr"));
        jPanel4.add(jLabel12, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("creditinvoiceframe.crediting"));
        jPanel4.add(jLabel13, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iDate).setEnabled(true);
        jPanel4.add(this.iDate, new GridConstraints(0, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, 22)));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("tenderframe.deliveryterm"));
        jPanel4.add(jLabel14, new GridConstraints(1, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("tenderframe.paymentterm"));
        jPanel4.add(jLabel15, new GridConstraints(2, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("tenderframe.deliveryway"));
        jPanel4.add(jLabel16, new GridConstraints(3, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("tenderframe.currency"));
        jPanel4.add(jLabel17, new GridConstraints(4, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel18 = new JLabel();
        SwingText.setLabel(jLabel18, SSBundle.getBundle().getString("invoiceframe.currencyrate"));
        jPanel4.add(jLabel18, new GridConstraints(5, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryTerm, new GridConstraints(1, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iPaymentTerm, new GridConstraints(2, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryWay, new GridConstraints(3, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        this.iCurrency = new SSEditableTableComboBox<>();
        ((Component)this.iCurrency).setEnabled(false);
        jPanel4.add(this.iCurrency, new GridConstraints(4, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        this.iCurrencyRate = new SSBigDecimalTextField();
        this.iCurrencyRate.setEditable(false);
        this.iCurrencyRate.setFractionDigits(5);
        jPanel4.add(this.iCurrencyRate, new GridConstraints(5, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        this.iCrediting = new JFormattedTextField();
        this.iCrediting.setEditable(false);
        jPanel4.add(this.iCrediting, new GridConstraints(1, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        this.iCustomer = new SSTableComboBox<>();
        ((Component)this.iCustomer).setEnabled(false);
        jPanel4.add(this.iCustomer, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(150, -1), null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(5, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("invoiceframe.panel.2"), null, jPanel5, null);
        Spacer spacer2 = new Spacer();
        jPanel5.add(spacer2, new GridConstraints(4, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer3 = new Spacer();
        jPanel5.add(spacer3, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(1, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel5.add(jPanel6, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel6.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iInvoiceAddress = new SSAdressPanel();
        ((Component)this.iInvoiceAddress).setEnabled(true);
        this.iInvoiceAddress.setTitle(SSBundle.getBundle().getString("tenderframe.invoiceaddress"));
        jPanel6.add(this.iInvoiceAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 4, 0, false, false));
        jPanel5.add(jPanel7, new GridConstraints(1, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel7.add(jScrollPane2, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 60), new Dimension(-1, 60), new Dimension(-1, 60)));
        this.iText = new JTextArea();
        jScrollPane2.setViewportView(this.iText);
        JLabel jLabel19 = new JLabel();
        SwingText.setLabel(jLabel19, SSBundle.getBundle().getString("invoiceframe.invoicetext"));
        jPanel7.add(jLabel19, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel5.add(jPanel8, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iEuSaleCommodity = new JCheckBox();
        ((Component)this.iEuSaleCommodity).setEnabled(false);
        SwingText.setButton(this.iEuSaleCommodity, SSBundle.getBundle().getString("customerframe.eusalecommodity"));
        jPanel8.add(this.iEuSaleCommodity, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iEuSaleYhirdPartCommodity = new JCheckBox();
        ((Component)this.iEuSaleYhirdPartCommodity).setEnabled(false);
        SwingText.setButton(this.iEuSaleYhirdPartCommodity, SSBundle.getBundle().getString("customerframe.eusalethirdpartcommodity"));
        jPanel8.add(this.iEuSaleYhirdPartCommodity, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel5.add(jPanel9, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel9.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iDeliveryAddress = new SSAdressPanel();
        this.iDeliveryAddress.setTitle(SSBundle.getBundle().getString("tenderframe.deliveryaddress"));
        jPanel9.add(this.iDeliveryAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(1, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel5.add(jPanel10, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel10.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel20 = new JLabel();
        SwingText.setLabel(jLabel20, SSBundle.getBundle().getString("tenderframe.delayinterest"));
        jPanel10.add(jLabel20, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDelayInterest = new SSBigDecimalTextField();
        this.iDelayInterest.setFractionDigits(2);
        jPanel10.add(this.iDelayInterest, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, 20)));
        JLabel jLabel21 = new JLabel();
        jLabel21.setText("%");
        jPanel10.add(jLabel21, new GridConstraints(0, 2, 1, 1, 8, 0, 6, 0,
                null, null, null));
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("invoiceframe.panel.3"), null, jPanel11, null);
        Spacer spacer4 = new Spacer();
        jPanel11.add(spacer4, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer5 = new Spacer();
        jPanel11.add(spacer5, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel11.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        JPanel jPanel12 = new JPanel();
        jPanel12.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel11.add(jPanel12, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel12.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel22 = new JLabel();
        SwingText.setLabel(jLabel22, SSBundle.getBundle().getString("companyframe.taxrate1"));
        jPanel12.add(jLabel22, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel23 = new JLabel();
        SwingText.setLabel(jLabel23, SSBundle.getBundle().getString("companyframe.taxrate2"));
        jPanel12.add(jLabel23, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel24 = new JLabel();
        SwingText.setLabel(jLabel24, SSBundle.getBundle().getString("companyframe.taxrate3"));
        jPanel12.add(jLabel24, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate1 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate1, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        JLabel jLabel25 = new JLabel();
        jLabel25.setText("%");
        jPanel12.add(jLabel25, new GridConstraints(1, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel26 = new JLabel();
        jLabel26.setText("%");
        jPanel12.add(jLabel26, new GridConstraints(2, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel27 = new JLabel();
        jLabel27.setText("%");
        jPanel12.add(jLabel27, new GridConstraints(3, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate2 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate2, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        this.iTaxRate3 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate3, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        this.iTaxFree = new JCheckBox();
        ((Component)this.iTaxFree).setEnabled(false);
        SwingText.setButton(this.iTaxFree, SSBundle.getBundle().getString("tenderframe.taxfree"));
        jPanel12.add(this.iTaxFree, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel13 = new JPanel();
        jPanel13.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("invoiceframe.panel.4"), null, jPanel13, null);
        Spacer spacer6 = new Spacer();
        jPanel13.add(spacer6, new GridConstraints(3, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel13.add(spacer7, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel14 = new JPanel();
        jPanel14.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel13.add(jPanel14, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel14.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane3 = new JScrollPane();
        jPanel14.add(jScrollPane3, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iVoucherTable = new SSTable();
        jScrollPane3.setViewportView(this.iVoucherTable);
        this.iRefreshVoucher = new JButton();
        SwingText.setButton(this.iRefreshVoucher, SSBundle.getBundle().getString("invoiceframe.voucherrefresh"));
        jPanel14.add(this.iRefreshVoucher, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, null, null));
        Spacer spacer8 = new Spacer();
        jPanel14.add(spacer8, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel28 = new JLabel();
        jLabel28.setHorizontalAlignment(2);
        jLabel28.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel28, SSBundle.getBundle().getString("invoiceframe.voucher"));
        jLabel28.setVerticalAlignment(1);
        jLabel28.setVerticalTextPosition(1);
        jPanel14.add(jLabel28, new GridConstraints(0, 0, 1, 1, 8, 3, 0, 0,
                null, null, null));
        this.iEntered = new JCheckBox();
        SwingText.setButton(this.iEntered, SSBundle.getBundle().getString("creditinvoiceframe.entered"));
        jPanel13.add(this.iEntered, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.isStockInfluencing = new JCheckBox();
        SwingText.setButton(this.isStockInfluencing, SSBundle.getBundle().getString("invoiceframe.updatestock"));
        jPanel13.add(this.isStockInfluencing, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
