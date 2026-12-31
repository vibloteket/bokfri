package se.swedsoft.bookkeeping.gui.order.panel;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;


import se.swedsoft.bookkeeping.calc.math.SSOrderMath;
import se.swedsoft.bookkeeping.calc.math.SSProductMath;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSOrder;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.*;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.customer.util.SSCustomerTableModel;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInvoiceRowTableModel;
import se.swedsoft.bookkeeping.gui.tender.dialog.SSExchangeRateDialog;
import se.swedsoft.bookkeeping.gui.util.*;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSInformationDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryWayTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSPaymentTermTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.util.SSDateUtil;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellRenderer;
import se.swedsoft.bookkeeping.gui.util.table.model.SSTableColumn;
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
public class SSOrderPanel {

    private SSOrder iOrder;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JFormattedTextField iNumber;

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

    private JTextField iEstimatedDelivery;

    private JTextField iYourOrderNumber;

    private JCheckBox iEuSaleCommodity;

    private JCheckBox iEuSaleYhirdPartCommodity;

    private SSEditableTableComboBox<SSDeliveryWay > iDeliveryWay;

    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;

    private SSEditableTableComboBox<SSPaymentTerm > iPaymentTerm;

    private SSEditableTableComboBox<SSCurrency    > iCurrency;

    private SSTable iTable;

    private SSDefaultAccountPanel iDefaultAccounts;

    private SSButton iCurrencyCalculatorButton;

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

    private SSInvoiceRowTableModel iModel;

    private SSInputVerifier iInputVerifier;
    private JCheckBox iUseInvoiceForDelivery;
    private JCheckBox iHideUnitprice;
    private JCheckBox checkBox1;
    private SSBigDecimalTextField iCurrencyRate;

    /**
     *
     * @param iOwner
     */
    public SSOrderPanel(final SSDialog iOwner) {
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
        iModel.addColumn(new ContributionRateColumn(), false);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_QUANTITY, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_UNIT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_DISCOUNT, true);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_SUM, false);
        iModel.addColumn(SSInvoiceRowTableModel.COLUMN_TAX, true);
        iModel.setupTable(iTable);

        iModel.addTableModelListener(e -> updateSumFields());

        iUseInvoiceForDelivery.addActionListener(e -> iDeliveryAddress.setEnabled(!iUseInvoiceForDelivery.isSelected()));

        iCustomer.setModel(SSCustomerTableModel.getDropDownModel());
        iCustomer.setSearchColumns(0, 1);
        iCustomer.setAllowCustomValues(true);
        iCustomer.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSCustomer selected) {
                if (selected != null) {
                    iModel.setCustomer(iCustomer.getSelected());
                    iOrder.setCustomer(selected);
                    iOrder.setCurrencyRate(
                            iOrder.getCustomer().getInvoiceCurrency() == null
                                    ? new BigDecimal(1)
                                    : iOrder.getCustomer().getInvoiceCurrency().getExchangeRate());
                    if (selected.getDiscount() != null) {
                        for (SSSaleRow iRow : iModel.getObjects()) {
                            iRow.setDiscount(
                                    selected.getDiscount().doubleValue()
                                            == new BigDecimal(0).doubleValue()
                                                    ? null
                                                    : selected.getDiscount());
                        }
                    }
                    setOrder(iOrder);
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

        iCurrency.getComboBox().addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSCurrency selected) {
                if (selected != null) {
                    iCurrencyRate.setValue(selected.getExchangeRate());
                }
                iModel.fireTableDataChanged();
            }
        });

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
                iOrder.setTaxRate1(iTaxRate1.getValue());
                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate2.addPropertyChangeListener("value", evt -> {

                // Momssats 2
                iOrder.setTaxRate2(iTaxRate2.getValue());
                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate3.addPropertyChangeListener("value", evt -> {

                // Momssats
                iOrder.setTaxRate3(iTaxRate3.getValue());
                updateTaxTexts();
                updateSumFields();

            });

        /**
         *
         */
        iTaxFree.addActionListener(e -> {

                // Momsfritt
                iOrder.setTaxFree(iTaxFree.isSelected());
                updateSumFields();

            });

        iCustomer.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSCustomer selected) {
                if (selected != null) {
                    iHideUnitprice.setSelected(selected.getHideUnitprice());
                }
            }
        });

        iCurrencyCalculatorButton.addActionListener(
                e -> {

                        SSCurrency iCompanyCurrency = SSDB.getInstance().getCurrentCompany().getCurrency();
                        SSCurrency iCurrentCurrency = iCurrency.getSelected();

                        if (iCompanyCurrency == null || iCurrentCurrency == null) {
                            new SSInformationDialog(iOwner, "orderframe.selectcurrency");
                            return;
                        }
                        SSExchangeRateDialog.showDialog(iOwner, iOrder, iCompanyCurrency,
                                iCurrentCurrency, iModel);

                    });

        SSButtonGroup iGroup = new SSButtonGroup(true);

        iGroup.add(iEuSaleCommodity);
        iGroup.add(iEuSaleYhirdPartCommodity);

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iCustomer);
        iInputVerifier.add(iCustomerName);


        iSavecustomerandproducts.setSelected(true);

        addKeyListeners();
    }

    /**
     *
     * @return
     */
    public boolean isValid() {
        if (iInputVerifier.isValid()) {
            return true;
        }
        return SSValidationDialog.showIfInvalid(iPanel, "Ordern", java.util.List.of("Giltig kund och kundnamn krävs."));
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
    public void setOrder(SSOrder pOrder) {
        iOrder = pOrder;

        iModel.setObjects(iOrder.getRows());

        // Offfertnummer
        iNumber.setValue(iOrder.getNumber());
        // Offertdatum
        iDate.setLocalDate(iOrder.getLocalDate());
        // Leveransdatum
        iEstimatedDelivery.setText(iOrder.getEstimatedDelivery());
        // Ert ordernummer
        iYourOrderNumber.setText(iOrder.getYourOrderNumber());

        // Kund nummer
        iCustomer.setText(iOrder.getCustomerNr());

        for (SSCustomer pCustomer : SSDB.getInstance().getCustomers()) {
            if (pCustomer.getNumber().equals(iCustomer.getText())) {
                iModel.setCustomer(pCustomer);
            }
        }

        // Kund namn
        iCustomerName.setText(iOrder.getCustomerName());
        // Vår kontaktperson:
        iOurContactPerson.setText(iOrder.getOurContactPerson());
        // Er kontaktperson:
        iYourContactPerson.setText(iOrder.getYourContactPerson());
        // Dröjsmålsränta
        iDelayInterest.setValue(iOrder.getDelayInterest());

        // Valuta
        iCurrency.setSelected(iOrder.getCurrency());
        // Valutakurs
        iCurrencyRate.setValue(iOrder.getCurrencyRate());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iOrder.getPaymentTerm());
        // Leveransvilkor
        iDeliveryTerm.setSelected(iOrder.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iOrder.getDeliveryWay());

        // Momsfritt
        iTaxFree.setSelected(iOrder.getTaxFree());
        // Momssats 1
        iTaxRate1.setValue(iOrder.getTaxRate1());
        // Momssats 2
        iTaxRate2.setValue(iOrder.getTaxRate2());
        // Momssats 3
        iTaxRate3.setValue(iOrder.getTaxRate3());
        // EU-försäljning varor
        iEuSaleCommodity.setSelected(iOrder.getEuSaleCommodity());
        // EU-försäljning trepart varor
        iEuSaleYhirdPartCommodity.setSelected(iOrder.getEuSaleThirdPartCommodity());
        // Göm enhetspris på följesedel
        iHideUnitprice.setSelected(iOrder.getHideUnitprice());

        // Offerttext
        iText.setText(iOrder.getText());

        // Fakturaadress
        iInvoiceAddress.setAdress(iOrder.getInvoiceAddress());
        // Leveransadress
        iDeliveryAddress.setAdress(iOrder.getDeliveryAddress());
        // Standard konton
        iDefaultAccounts.setDefaultAccounts(iOrder.getDefaultAccounts());

        iUseInvoiceForDelivery.setSelected(
                iOrder.getDeliveryAddress().equals(iOrder.getInvoiceAddress()));

        iDeliveryAddress.setEnabled(!iUseInvoiceForDelivery.isSelected());

        updateSumFields();
        updateTaxTexts();

        iInputVerifier.update();
    }

    /**
     * @return
     */
    public SSOrder getOrder() {
        // Offertdatum
        iOrder.setLocalDate(iDate.getLocalDate());
        // Leveransdatum
        iOrder.setEstimatedDelivery(iEstimatedDelivery.getText());
        // Ert ordernummer
        iOrder.setYourOrderNumber(iYourOrderNumber.getText());
        // Kund nummer
        iOrder.setCustomerNr(iCustomer.getText());
        // Kund namn
        iOrder.setCustomerName(iCustomerName.getText());
        // Vår kontaktperson:
        iOrder.setOurContactPerson(iOurContactPerson.getText());
        // Er kontaktperson:
        iOrder.setYourContactPerson(iYourContactPerson.getText());
        // Dröjsmålsränta
        iOrder.setDelayInterest(iDelayInterest.getValue());

        // Valuta
        iOrder.setCurrency(iCurrency.getSelected());
        // Valutakurs
        iOrder.setCurrencyRate(iCurrencyRate.getValue());
        // Betalningsvilkor
        iOrder.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iOrder.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iOrder.setDeliveryWay(iDeliveryWay.getSelected());
        // Momsfritt
        iOrder.setTaxFree(iTaxFree.isSelected());
        // EU-försäljning varor
        iOrder.setEuSaleCommodity(iEuSaleCommodity.isSelected());
        // EU-försäljning trepart varor
        iOrder.setEuSaleYhirdPartCommodity(iEuSaleYhirdPartCommodity.isSelected());
        // Dölj enhetspris på följesedel
        iOrder.setHideUnitprice(iHideUnitprice.isSelected());
        // Momssats 1
        iOrder.setTaxRate1(iTaxRate1.getValue());
        // Momssats 2
        iOrder.setTaxRate2(iTaxRate2.getValue());
        // Momssats
        iOrder.setTaxRate3(iTaxRate3.getValue());

        // Offerttext
        iOrder.setText(iText.getText());

        // Standard konton
        iOrder.setDefaultAccounts(iDefaultAccounts.getDefaultAccounts());

        // Fakturaadress
        iOrder.setInvoiceAddress(iInvoiceAddress.getAddress());
        if (iUseInvoiceForDelivery.isSelected()) {
            // Leveransadress
            iOrder.setDeliveryAddress(iInvoiceAddress.getAddressCloned());
        } else {
            // Leveransadress
            iOrder.setDeliveryAddress(iDeliveryAddress.getAddress());
        }

        return iOrder;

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
    private void updateSumFields() {
        BigDecimal                 iNetSum = SSOrderMath.getNetSum(iOrder);
        Map<SSTaxCode, BigDecimal> iTaxSum = SSOrderMath.getTaxSum(iOrder);
        BigDecimal                 iTotalSum = SSOrderMath.getTotalSum(iOrder);
        BigDecimal                 iRounding = SSOrderMath.getRounding(iOrder);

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

        iEditor.setValue(SSTaxCode.TAXRATE_0, new BigDecimal(0));
        iEditor.setValue(SSTaxCode.TAXRATE_1, iTaxRate1);
        iEditor.setValue(SSTaxCode.TAXRATE_2, iTaxRate2);
        iEditor.setValue(SSTaxCode.TAXRATE_3, iTaxRate3);

        iRenderer.setValue(SSTaxCode.TAXRATE_0, new BigDecimal(0));
        iRenderer.setValue(SSTaxCode.TAXRATE_1, iTaxRate1);
        iRenderer.setValue(SSTaxCode.TAXRATE_2, iTaxRate2);
        iRenderer.setValue(SSTaxCode.TAXRATE_3, iTaxRate3);

        NumberFormat iFormat = GuiNumbers.format();

        iTaxLabel1.setText(iTaxText + ' ' + iFormat.format(iTaxRate1) + '%');
        iTaxLabel2.setText(iTaxText + ' ' + iFormat.format(iTaxRate2) + '%');
        iTaxLabel3.setText(iTaxText + ' ' + iFormat.format(iTaxRate3) + '%');

        iTable.setDefaultEditor(SSTaxCode.class, iEditor);
        iTable.setDefaultRenderer(SSTaxCode.class, iRenderer);
        iModel.fireTableDataChanged();
    }

    /**
     *
     * @param iSelected
     */
    public void setSavecustomerandproductsSelected(boolean iSelected) {
        iSavecustomerandproducts.setSelected(iSelected);

    }

    public void dispose() {
        iModel.setCustomer(null);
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
        iCustomer.dispose();
        iCustomer = null;
        iCustomerName = null;
        iYourOrderNumber = null;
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
        iEstimatedDelivery = null;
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

        iCurrencyCalculatorButton.dispose();
        iCurrencyCalculatorButton = null;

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
        iUseInvoiceForDelivery = null;
        iHideUnitprice = null;
        iCurrencyRate.removeAll();
        iCurrencyRate = null;
    }

    public void addKeyListeners() {

        SwingUtilities.invokeLater(() -> iCustomer.getComponent(0).requestFocusInWindow());

        iCustomer.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iCustomerName.requestFocusInWindow());
                }
            }
        });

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
                    SwingUtilities.invokeLater(() -> iEstimatedDelivery.requestFocusInWindow());
                }
            }
        });

        iEstimatedDelivery.addKeyListener(new KeyAdapter() {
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
                SwingUtilities.invokeLater(() -> iCustomer.getComponent(0).requestFocusInWindow());
            }
        });

        iInvoiceAddress.addKeyListeners();
        iDeliveryAddress.addKeyListeners();

        iUseInvoiceForDelivery.addActionListener(e -> {

                if (!iUseInvoiceForDelivery.isSelected()) {
                    iDeliveryAddress.setFocus();
                } else {
                    iInvoiceAddress.setFocus();
                }

            });
    }

    /**
     * Contribution Rate
     */
    private class ContributionRateColumn extends SSTableColumn<SSSaleRow> {

        /**
         *
         */
        public ContributionRateColumn() {
            super(SSBundle.getBundle().getString("salerowtable.column.12"));
        }

        private BigDecimal getExchangeRate() {
            BigDecimal iValue = iCurrencyRate.getValue();

            if (iValue != null) {
                return iValue;
            }

            SSCurrency iSelected = iCurrency.getSelected();

            if (iSelected != null) {
                return iSelected.getExchangeRate();
            }
            return null;
        }

        /**
         *
         * @param iRow
         * @return the value
         */
        @Override
        public Object getValue(SSSaleRow iRow) {
            SSProduct iProduct = iRow.getProduct();

            if (iProduct == null) {
                return null;
            }

            BigDecimal iInprice = SSProductMath.getInprice(iProduct,
                    iDate.getLocalDate()).orElse(null);
            BigDecimal iUnitprice = iRow.getUnitprice();
            BigDecimal iExchangeRate = getExchangeRate();

            if (iInprice == null || iUnitprice == null) {
                return null;
            }

            if (iExchangeRate != null) {
                return iUnitprice.multiply(iExchangeRate).subtract(iInprice);
            } else {
                return iUnitprice.subtract(iInprice);
            }
        }

        @Override
        public void setValue(SSSaleRow iObject, Object iValue) {}

        @Override
        public Class getColumnClass() {
            return BigDecimal.class;
        }

        @Override
        public int getDefaultWidth() {
            return 100;
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.order.panel.SSOrderPanel");
        sb.append("{checkBox1=").append(checkBox1);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iCurrencyCalculatorButton=").append(iCurrencyCalculatorButton);
        sb.append(", iCurrencyRate=").append(iCurrencyRate);
        sb.append(", iCustomer=").append(iCustomer);
        sb.append(", iCustomerName=").append(iCustomerName);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iDelayInterest=").append(iDelayInterest);
        sb.append(", iDeliveryAddress=").append(iDeliveryAddress);
        sb.append(", iDeliveryTerm=").append(iDeliveryTerm);
        sb.append(", iDeliveryWay=").append(iDeliveryWay);
        sb.append(", iEstimatedDelivery=").append(iEstimatedDelivery);
        sb.append(", iEuSaleCommodity=").append(iEuSaleCommodity);
        sb.append(", iEuSaleYhirdPartCommodity=").append(iEuSaleYhirdPartCommodity);
        sb.append(", iHideUnitprice=").append(iHideUnitprice);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iInvoiceAddress=").append(iInvoiceAddress);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNetSum=").append(iNetSum);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOrder=").append(iOrder);
        sb.append(", iOurContactPerson=").append(iOurContactPerson);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iRoundingSum=").append(iRoundingSum);
        sb.append(", iSavecustomerandproducts=").append(iSavecustomerandproducts);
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
        sb.append(", iUseInvoiceForDelivery=").append(iUseInvoiceForDelivery);
        sb.append(", iYourContactPerson=").append(iYourContactPerson);
        sb.append(", iYourOrderNumber=").append(iYourOrderNumber);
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
        jTabbedPane.addTab(SSBundle.getBundle().getString("orderframe.panel.1"), null, jPanel2, null);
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
                null, null, null));
        this.iTaxSum1 = new SSBigDecimalTextField();
        this.iTaxSum1.setEditable(false);
        jPanel3.add(this.iTaxSum1, new GridConstraints(1, 1, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), null));
        this.iTaxSum2 = new SSBigDecimalTextField();
        this.iTaxSum2.setEditable(false);
        this.iTaxSum2.setText("");
        jPanel3.add(this.iTaxSum2, new GridConstraints(1, 2, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), null));
        this.iTaxSum3 = new SSBigDecimalTextField();
        this.iTaxSum3.setEditable(false);
        jPanel3.add(this.iTaxSum3, new GridConstraints(1, 3, 1, 1, 8, 1, 3, 3,
                null, new Dimension(100, -1), null));
        this.iRoundingSum = new SSBigDecimalTextField();
        this.iRoundingSum.setEditable(false);
        jPanel3.add(this.iRoundingSum, new GridConstraints(1, 4, 1, 1, 0, 1, 7, 3,
                null, null, null));
        this.iTotalSum = new SSBigDecimalTextField();
        this.iTotalSum.setEditable(false);
        jPanel3.add(this.iTotalSum, new GridConstraints(1, 5, 1, 1, 0, 1, 7, 3,
                null, null, null));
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
        jPanel4.setLayout(new GridLayoutManager(7, 7, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("orderframe.number"));
        jPanel4.add(jLabel7, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("tenderframe.customernr"));
        jPanel4.add(jLabel8, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("tenderframe.customername"));
        jPanel4.add(jLabel9, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCustomerName = new JTextField();
        jPanel4.add(this.iCustomerName, new GridConstraints(2, 1, 1, 2, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel4.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("orderframe.deliverydate"));
        jPanel4.add(jLabel10, new GridConstraints(1, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel4.add(this.iDate, new GridConstraints(0, 5, 1, 1, 4, 0, 3, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("orderframe.date"));
        jPanel4.add(jLabel11, new GridConstraints(0, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel4.add(spacer, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryWay, new GridConstraints(4, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCurrency = new SSEditableTableComboBox<>();
        jPanel4.add(this.iCurrency, new GridConstraints(5, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("tenderframe.currency"));
        jPanel4.add(jLabel12, new GridConstraints(5, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("tenderframe.deliveryway"));
        jPanel4.add(jLabel13, new GridConstraints(4, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("tenderframe.paymentterm"));
        jPanel4.add(jLabel14, new GridConstraints(3, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("tenderframe.deliveryterm"));
        jPanel4.add(jLabel15, new GridConstraints(2, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrencyCalculatorButton = new SSButton();
        this.iCurrencyCalculatorButton.setIconName("ICON_CALCULATOR16");
        this.iCurrencyCalculatorButton.setToolTipText(SSBundle.getBundle().getString("tenderframe.currencycalculator"));
        jPanel4.add(this.iCurrencyCalculatorButton, new GridConstraints(5, 6, 1, 1, 6, 0, 3, 3,
                new Dimension(20, 20), new Dimension(20, 20), new Dimension(20, 20)));
        Spacer spacer2 = new Spacer();
        jPanel4.add(spacer2, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("tenderframe.ourcontactperson"));
        jPanel4.add(jLabel16, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOurContactPerson = new JTextField();
        jPanel4.add(this.iOurContactPerson, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("tenderframe.yourcontactperson"));
        jPanel4.add(jLabel17, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourContactPerson = new JTextField();
        jPanel4.add(this.iYourContactPerson, new GridConstraints(4, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        this.iEstimatedDelivery = new JTextField();
        jPanel4.add(this.iEstimatedDelivery, new GridConstraints(1, 5, 1, 1, 4, 1, 6, 0,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iPaymentTerm, new GridConstraints(3, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryTerm, new GridConstraints(2, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCustomer = new SSTableComboBox<>();
        jPanel4.add(this.iCustomer, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(150, -1), null));
        this.iCurrencyRate = new SSBigDecimalTextField();
        this.iCurrencyRate.setFractionDigits(5);
        this.iCurrencyRate.setText("1,00000");
        jPanel4.add(this.iCurrencyRate, new GridConstraints(6, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel18 = new JLabel();
        jLabel18.setText("Valutakurs:");
        jPanel4.add(jLabel18, new GridConstraints(6, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(6, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("orderframe.panel.2"), null, jPanel5, null);
        Spacer spacer3 = new Spacer();
        jPanel5.add(spacer3, new GridConstraints(5, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer4 = new Spacer();
        jPanel5.add(spacer4, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel5.add(jPanel6, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel6.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iInvoiceAddress = new SSAdressPanel();
        this.iInvoiceAddress.setTitle(SSBundle.getBundle().getString("tenderframe.invoiceaddress"));
        jPanel6.add(this.iInvoiceAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 4, 0, false, false));
        jPanel5.add(jPanel7, new GridConstraints(2, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel7.add(jScrollPane2, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 60), null, null));
        this.iText = new JTextArea();
        jScrollPane2.setViewportView(this.iText);
        JLabel jLabel19 = new JLabel();
        SwingText.setLabel(jLabel19, SSBundle.getBundle().getString("orderframe.ordertext"));
        jPanel7.add(jLabel19, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(3, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel5.add(jPanel8, new GridConstraints(4, 0, 1, 2, 8, 0, 3, 3,
                null, null, null));
        this.iEuSaleCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleCommodity, SSBundle.getBundle().getString("customerframe.eusalecommodity"));
        jPanel8.add(this.iEuSaleCommodity, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iEuSaleYhirdPartCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleYhirdPartCommodity, SSBundle.getBundle().getString("customerframe.eusalethirdpartcommodity"));
        jPanel8.add(this.iEuSaleYhirdPartCommodity, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iHideUnitprice = new JCheckBox();
        this.iHideUnitprice.setText("D\u00f6lj enhetspris p\u00e5 f\u00f6ljesedel");
        jPanel8.add(this.iHideUnitprice, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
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
        jPanel10.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel5.add(jPanel10, new GridConstraints(3, 0, 1, 2, 8, 0, 3, 3,
                null, null, null));
        jPanel10.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel20 = new JLabel();
        SwingText.setLabel(jLabel20, SSBundle.getBundle().getString("orderframe.yourordernumber"));
        jPanel10.add(jLabel20, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourOrderNumber = new JTextField();
        this.iYourOrderNumber.setColumns(2);
        jPanel10.add(this.iYourOrderNumber, new GridConstraints(1, 1, 1, 2, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel21 = new JLabel();
        SwingText.setLabel(jLabel21, SSBundle.getBundle().getString("tenderframe.delayinterest"));
        jPanel10.add(jLabel21, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDelayInterest = new SSBigDecimalTextField();
        this.iDelayInterest.setFractionDigits(2);
        jPanel10.add(this.iDelayInterest, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel22 = new JLabel();
        jLabel22.setText("%");
        jPanel10.add(jLabel22, new GridConstraints(0, 2, 1, 1, 8, 0, 6, 0,
                null, null, null));
        this.iUseInvoiceForDelivery = new JCheckBox();
        ((Component)this.iUseInvoiceForDelivery).setEnabled(true);
        this.iUseInvoiceForDelivery.setSelected(true);
        SwingText.setButton(this.iUseInvoiceForDelivery, SSBundle.getBundle().getString("customerframe.useinvoiceasdelivery"));
        jPanel5.add(this.iUseInvoiceForDelivery, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("orderframe.panel.3"), null, jPanel11, null);
        Spacer spacer5 = new Spacer();
        jPanel11.add(spacer5, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer6 = new Spacer();
        jPanel11.add(spacer6, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel11.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        JPanel jPanel12 = new JPanel();
        jPanel12.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel11.add(jPanel12, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel12.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel23 = new JLabel();
        SwingText.setLabel(jLabel23, SSBundle.getBundle().getString("companyframe.taxrate1"));
        jPanel12.add(jLabel23, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel24 = new JLabel();
        SwingText.setLabel(jLabel24, SSBundle.getBundle().getString("companyframe.taxrate2"));
        jPanel12.add(jLabel24, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel25 = new JLabel();
        SwingText.setLabel(jLabel25, SSBundle.getBundle().getString("companyframe.taxrate3"));
        jPanel12.add(jLabel25, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate1 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate1, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, -1)));
        JLabel jLabel26 = new JLabel();
        jLabel26.setText("%");
        jPanel12.add(jLabel26, new GridConstraints(1, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel27 = new JLabel();
        jLabel27.setText("%");
        jPanel12.add(jLabel27, new GridConstraints(2, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel28 = new JLabel();
        jLabel28.setText("%");
        jPanel12.add(jLabel28, new GridConstraints(3, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate2 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate2, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, -1)));
        this.iTaxRate3 = new SSBigDecimalTextField();
        jPanel12.add(this.iTaxRate3, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        this.iTaxFree = new JCheckBox();
        SwingText.setButton(this.iTaxFree, SSBundle.getBundle().getString("tenderframe.taxfree"));
        jPanel12.add(this.iTaxFree, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
