package se.swedsoft.bookkeeping.gui.periodicinvoice.panel;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;


import se.swedsoft.bookkeeping.calc.math.SSDateMath;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSPeriodicInvoice;
import se.swedsoft.bookkeeping.data.SSVoucher;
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
import se.swedsoft.bookkeeping.gui.util.components.*;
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
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSTaxCodeCellRenderer;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherRowTableModelOld;
import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import java.awt.*;
import java.awt.event.*;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Map;


/**
 * User: Andreas Lago
 * Date: 2006-mar-24
 * Time: 11:21:13
 */
public class SSPeriodicInvoicePanel {

    private SSPeriodicInvoice iPeriodicInvoice;

    private SSInvoice iInvoice;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JFormattedTextField iNumber;

    private SSBigDecimalTextField iCurrencyRate;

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

    private SSInvoiceRowTableModel  iModel;

    private SSTable iVoucherTable;

    private SSVoucherRowTableModelOld iVoucherTableModel;

    private JButton iRefreshVoucher;

    private SSInputVerifier iInputVerifier;

    // Periodfaktura fält
    private SSDateChooser iDate;

    private SSIntegerTextField iCount;

    private SSIntegerTextField iPeriod;

    private JTextField iDescription;

    private JCheckBox iAppendPeriod;

    private SSDateChooser iPeriodStart;

    private SSDateChooser iPeriodEnd;

    private SSTable iInvoices;
    private JTabbedPane iTabbedPane;
    private JCheckBox isStockInfluencing;

    private JCheckBox iAddInfo;
    private JTextField iInformation;
    private JTextField textField1;

    /**
     *
     * @param iOwner
     */
    public SSPeriodicInvoicePanel(final SSDialog iOwner) {

        initializeUi();
        iTable.setColorReadOnly(true);
        iTable.setColumnSortingEnabled(false);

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
                    iInvoice.setCustomer(selected);
                    iInvoice.setCurrencyRate(
                            selected.getInvoiceCurrency() == null
                                    ? new BigDecimal(1)
                                    : selected.getInvoiceCurrency().getExchangeRate());
                    if (selected.getDiscount() != null) {
                        for (SSSaleRow iRow : iModel.getObjects()) {
                            iRow.setDiscount(
                                    selected.getDiscount().doubleValue()
                                            == new BigDecimal(0).doubleValue()
                                                    ? null
                                                    : selected.getDiscount());
                        }
                    }
                    setPeriodicInvoice(iPeriodicInvoice);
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

        iCurrencyRate.addPropertyChangeListener("value", e -> {

                iInvoice.setCurrencyRate(iCurrencyRate.getValue());
                updateSumFields();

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
                iInvoice.setTaxRate1(iTaxRate1.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate2.addPropertyChangeListener("value", evt -> {

                // Momssats 2
                iInvoice.setTaxRate2(iTaxRate2.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxRate3.addPropertyChangeListener("value", evt -> {

                // Momssats
                iInvoice.setTaxRate3(iTaxRate3.getValue());

                updateTaxTexts();
                updateSumFields();

            });
        iTaxFree.addActionListener(e -> {

                // Momsfritt
                iInvoice.setTaxFree(iTaxFree.isSelected());

                updateSumFields();

            });

        iCurrencyCalculatorButton.addActionListener(
                e -> {

                        SSCurrency iCompanyCurrency = SSDB.getInstance().getCurrentCompany().getCurrency();
                        SSCurrency iCurrentCurrency = iCurrency.getSelected();

                        if (iCompanyCurrency == null || iCurrentCurrency == null) {
                            new SSInformationDialog(iOwner, "invoiceframe.selectcurrency");
                            return;
                        }
                        SSExchangeRateDialog.showDialog(iOwner, iInvoice, iCompanyCurrency,
                                iCurrentCurrency, iModel);

                    });

        iRefreshVoucher.addActionListener(e -> {

                SSVoucher iVoucher = iInvoice.generateVoucher();

                iVoucherTableModel.setVoucher(iVoucher);

            });
        SSButtonGroup iGroup = new SSButtonGroup(true);

        iGroup.add(iEuSaleCommodity);
        iGroup.add(iEuSaleYhirdPartCommodity);

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iCustomer);
        iInputVerifier.add(iCustomerName);


        iDate.addChangeListener(e -> {

                java.time.LocalDate iDate = SSPeriodicInvoicePanel.this.iDate.getLocalDate();
                Integer iPeriod = SSPeriodicInvoicePanel.this.iPeriod.getValue();

                if (iPeriod == null || iDate == null) {
                    return;
                }

                java.time.LocalDate iPeriodStart = SSDateMath.getFirstDayInMonth(iDate);
                java.time.LocalDate iPeriodEnd = SSDateMath.addMonths(iPeriodStart, iPeriod);

                SSPeriodicInvoicePanel.this.iPeriodStart.setLocalDate(iPeriodStart);
                SSPeriodicInvoicePanel.this.iPeriodEnd.setLocalDate(iPeriodEnd);

            });

        iCount.addActionListener(e -> {

                java.time.LocalDate iDate = SSPeriodicInvoicePanel.this.iDate.getLocalDate();
                Integer iPeriod = SSPeriodicInvoicePanel.this.iPeriod.getValue();

                if (iPeriod == null || iDate == null) {
                    return;
                }

                java.time.LocalDate iPeriodStart = SSDateMath.getFirstDayInMonth(iDate);
                java.time.LocalDate iPeriodEnd = SSDateMath.addMonths(iPeriodStart, iPeriod);

                SSPeriodicInvoicePanel.this.iPeriodStart.setLocalDate(iPeriodStart);
                SSPeriodicInvoicePanel.this.iPeriodEnd.setLocalDate(iPeriodEnd);

            });

        iSavecustomerandproducts.setSelected(true);

        addKeyListeners();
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
        iYourOrderNumber = null;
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
        iVoucherTable.dispose();
        iVoucherTable = null;
        ActionListener[] iActionListeners = iRefreshVoucher.getActionListeners();

        for (ActionListener iActionListener : iActionListeners) {
            iRefreshVoucher.removeActionListener(iActionListener);
        }
        iRefreshVoucher.removeAll();
        iRefreshVoucher = null;
        iVoucherTableModel = null;
        isStockInfluencing = null;
        iCount.dispose();
        iCount = null;
        iPeriod.dispose();
        iPeriod = null;
        iAppendPeriod.removeAll();
        iAppendPeriod = null;
        iPeriodStart.dispose();
        iPeriodStart = null;
        iPeriodEnd.dispose();
        iPeriodEnd = null;
        iInputVerifier = null;
        iTabbedPane.removeAll();
        iTabbedPane = null;
    }

    /**
     *
     * @return
     */
    public boolean isValid() {
        if (iInputVerifier.isValid()) {
            return true;
        }
        return SSValidationDialog.showIfInvalid(iPanel, "Periodfakturan", java.util.List.of("Giltig kund och kundnamn krävs."));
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
     * @param iPeriodicInvoice
     */
    public void setPeriodicInvoice(SSPeriodicInvoice iPeriodicInvoice) {
        this.iPeriodicInvoice = iPeriodicInvoice;
        iInvoice = iPeriodicInvoice.getTemplate();

        // Första faktueringsdatum
        iDate.setLocalDate(iPeriodicInvoice.getLocalDate());
        // Antal fakturor
        iCount.setValue(iPeriodicInvoice.getCount());
        // Periodtid i månader
        iPeriod.setValue(iPeriodicInvoice.getPeriod());
        // Beskrivning
        iDescription.setText(iPeriodicInvoice.getDescription());
        // Lägg till perioden som en rad i fakturan
        iAppendPeriod.setSelected(iPeriodicInvoice.getAppendPeriod());
        // Första datum i perioden:
        iPeriodStart.setLocalDate(iPeriodicInvoice.getLocalPeriodStart());
        // Sista datum i perioden:
        iPeriodEnd.setLocalDate(iPeriodicInvoice.getLocalPeriodEnd());

        iAddInfo.setSelected(iPeriodicInvoice.isAppendInformation());

        iInformation.setText(iPeriodicInvoice.getInformation());

        iVoucherTableModel.setVoucher(iInvoice.getVoucher());

        iModel.setObjects(iInvoice.getRows());

        // Fakturatnummer
        iNumber.setValue(iPeriodicInvoice.getNumber());

        // Erat ordernummer
        iYourOrderNumber.setText(iInvoice.getYourOrderNumber());
        // Kund nummer
        iCustomer.setText(iInvoice.getCustomerNr());
        for (SSCustomer pCustomer : SSDB.getInstance().getCustomers()) {
            if (pCustomer.getNumber().equals(iCustomer.getText())) {
                iModel.setCustomer(pCustomer);
            }
        }
        // Kund namn
        iCustomerName.setText(iInvoice.getCustomerName());
        // Vår kontaktperson:
        iOurContactPerson.setText(iInvoice.getOurContactPerson());
        // Er kontaktperson:
        iYourContactPerson.setText(iInvoice.getYourContactPerson());
        // Dröjsmålsränta
        iDelayInterest.setValue(iInvoice.getDelayInterest());

        // Valuta
        iCurrency.setSelected(iInvoice.getCurrency());
        // Valutakurs
        iCurrencyRate.setValue(iInvoice.getCurrencyRate());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iInvoice.getPaymentTerm(), true);
        // Leveransvilkor
        iDeliveryTerm.setSelected(iInvoice.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iInvoice.getDeliveryWay());

        // Momsfritt
        iTaxFree.setSelected(iInvoice.getTaxFree());
        // Momssats 1
        iTaxRate1.setValue(iInvoice.getTaxRate1());
        // Momssats 2
        iTaxRate2.setValue(iInvoice.getTaxRate2());
        // Momssats 3
        iTaxRate3.setValue(iInvoice.getTaxRate3());
        // EU-försäljning varor
        iEuSaleCommodity.setSelected(iInvoice.getEuSaleCommodity());
        // EU-försäljning trepart varor
        iEuSaleYhirdPartCommodity.setSelected(iInvoice.getEuSaleThirdPartCommodity());
        // Offerttext
        iText.setText(iInvoice.getText());

        // Fakturaadress
        iInvoiceAddress.setAdress(iInvoice.getInvoiceAddress());
        // Leveransadress
        iDeliveryAddress.setAdress(iInvoice.getDeliveryAddress());
        // Standard konton
        iDefaultAccounts.setDefaultAccounts(iInvoice.getDefaultAccounts());

        isStockInfluencing.setSelected(iInvoice.isStockInfluencing());

        updateSumFields();
        updateTaxTexts();

        iInputVerifier.update();

    }

    /**
     * @return
     */
    public SSPeriodicInvoice getPeriodicInvoice() {
        // Första faktueringsdatum
        iPeriodicInvoice.setLocalDate(iDate.getLocalDate());
        // Antal fakturor
        iPeriodicInvoice.setCount(iCount.getValue());
        // Periodtid i månader
        iPeriodicInvoice.setPeriod(iPeriod.getValue());
        // Beskrivning
        iPeriodicInvoice.setDescription(iDescription.getText());
        // Lägg till perioden som en rad i fakturan
        iPeriodicInvoice.setAppendPeriod(iAppendPeriod.isSelected());
        // Första datum i perioden:
        iPeriodicInvoice.setLocalPeriodStart(iPeriodStart.getLocalDate());
        // Sista datum i perioden:
        iPeriodicInvoice.setLocalPeriodEnd(iPeriodEnd.getLocalDate());

        iPeriodicInvoice.setAppendInformation(iAddInfo.isSelected());

        iPeriodicInvoice.setInformation(iInformation.getText());
        // Kund nummer
        iInvoice.setCustomerNr(iCustomer.getText());
        // Kund namn
        iInvoice.setCustomerName(iCustomerName.getText());
        // Vår kontaktperson:
        iInvoice.setOurContactPerson(iOurContactPerson.getText());
        // Er kontaktperson:
        iInvoice.setYourContactPerson(iYourContactPerson.getText());
        // Dröjsmålsränta
        iInvoice.setDelayInterest(iDelayInterest.getValue());
        // Erat ordernummer
        iInvoice.setYourOrderNumber(iYourOrderNumber.getText());
        // Valuta
        iInvoice.setCurrency(iCurrency.getSelected());
        // Valutakurs
        iInvoice.setCurrencyRate(iCurrencyRate.getValue());
        // Betalningsvilkor
        iInvoice.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iInvoice.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iInvoice.setDeliveryWay(iDeliveryWay.getSelected());
        // Momsfritt
        iInvoice.setTaxFree(iTaxFree.isSelected());
        // EU-försäljning varor
        iInvoice.setEuSaleCommodity(iEuSaleCommodity.isSelected());
        // EU-försäljning trepart varor
        iInvoice.setEuSaleYhirdPartCommodity(iEuSaleYhirdPartCommodity.isSelected());

        // Momssats 1
        iInvoice.setTaxRate1(iTaxRate1.getValue());
        // Momssats 2
        iInvoice.setTaxRate2(iTaxRate2.getValue());
        // Momssats
        iInvoice.setTaxRate3(iTaxRate3.getValue());

        // Offerttext
        iInvoice.setText(iText.getText());

        // Fakturaadress
        iInvoice.setInvoiceAddress(iInvoiceAddress.getAddress());
        // Leveransadress
        iInvoice.setDeliveryAddress(iDeliveryAddress.getAddress());
        // Standard konton
        iInvoice.setDefaultAccounts(iDefaultAccounts.getDefaultAccounts());
        // Bokförd
        iInvoice.setEntered(false);
        // Utskriven
        iInvoice.setPrinted(false);
        // Lagerför
        iInvoice.setStockInfluencing(isStockInfluencing.isSelected());
        // Räntefakturerad
        iInvoice.setInterestInvoiced(false);

        // Generera verifikationen
        iInvoice.generateVoucher();

        iPeriodicInvoice.setTemplate(iInvoice);

        iPeriodicInvoice.createInvoices();

        return iPeriodicInvoice;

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
     */
    private void updateSumFields() {
        BigDecimal                 iNetSum = SSInvoiceMath.getNetSum(iInvoice);
        Map<SSTaxCode, BigDecimal> iTaxSum = SSInvoiceMath.getTaxSum(iInvoice);
        BigDecimal                 iTotalSum = SSInvoiceMath.getTotalSum(iInvoice);
        BigDecimal                 iRounding = SSInvoiceMath.getRounding(iInvoice);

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

        iDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDescription.requestFocusInWindow());
                }
            }
        });

        iDescription.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPeriod.requestFocusInWindow());
                }
            }
        });

        iPeriod.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iCount.requestFocusInWindow());
                }
            }
        });

        iCount.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iAppendPeriod.requestFocusInWindow());
                }
            }
        });

        iAppendPeriod.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iPeriodStart.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iPeriodStart.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPeriodEnd.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iPeriodEnd.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iAddInfo.requestFocusInWindow());
                }
            }
        });

        iAddInfo.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iInformation.requestFocusInWindow());
                }
            }
        });

        iInvoiceAddress.addKeyListeners();
        iDeliveryAddress.addKeyListeners();

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.gui.periodicinvoice.panel.SSPeriodicInvoicePanel");
        sb.append("{iAddInfo=").append(iAddInfo);
        sb.append(", iAppendPeriod=").append(iAppendPeriod);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iCount=").append(iCount);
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
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iEuSaleCommodity=").append(iEuSaleCommodity);
        sb.append(", iEuSaleYhirdPartCommodity=").append(iEuSaleYhirdPartCommodity);
        sb.append(", iInformation=").append(iInformation);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iInvoice=").append(iInvoice);
        sb.append(", iInvoiceAddress=").append(iInvoiceAddress);
        sb.append(", iInvoices=").append(iInvoices);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNetSum=").append(iNetSum);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOurContactPerson=").append(iOurContactPerson);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iPeriod=").append(iPeriod);
        sb.append(", iPeriodEnd=").append(iPeriodEnd);
        sb.append(", iPeriodicInvoice=").append(iPeriodicInvoice);
        sb.append(", iPeriodStart=").append(iPeriodStart);
        sb.append(", iRefreshVoucher=").append(iRefreshVoucher);
        sb.append(", iRoundingSum=").append(iRoundingSum);
        sb.append(", iSavecustomerandproducts=").append(iSavecustomerandproducts);
        sb.append(", isStockInfluencing=").append(isStockInfluencing);
        sb.append(", iTabbedPane=").append(iTabbedPane);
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
        sb.append(", iYourOrderNumber=").append(iYourOrderNumber);
        sb.append(", textField1=").append(textField1);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        this.iTabbedPane = new JTabbedPane();
        this.iPanel.add(this.iTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(5, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("periodicinvoiceframe.panel.1"), null, jPanel2, null);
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
        jPanel4.setLayout(new GridLayoutManager(6, 6, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("invoiceframe.number"));
        jPanel4.add(jLabel7, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel4.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        Spacer spacer = new Spacer();
        jPanel4.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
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
        jPanel4.add(this.iCustomerName, new GridConstraints(2, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("tenderframe.ourcontactperson"));
        jPanel4.add(jLabel10, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOurContactPerson = new JTextField();
        jPanel4.add(this.iOurContactPerson, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("tenderframe.yourcontactperson"));
        jPanel4.add(jLabel11, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourContactPerson = new JTextField();
        jPanel4.add(this.iYourContactPerson, new GridConstraints(4, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("tenderframe.deliveryterm"));
        jPanel4.add(jLabel12, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryTerm, new GridConstraints(0, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("tenderframe.paymentterm"));
        jPanel4.add(jLabel13, new GridConstraints(1, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        jPanel4.add(this.iPaymentTerm, new GridConstraints(1, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("tenderframe.deliveryway"));
        jPanel4.add(jLabel14, new GridConstraints(2, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel4.add(this.iDeliveryWay, new GridConstraints(2, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("tenderframe.currency"));
        jPanel4.add(jLabel15, new GridConstraints(3, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrency = new SSEditableTableComboBox<>();
        jPanel4.add(this.iCurrency, new GridConstraints(3, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCurrencyCalculatorButton = new SSButton();
        this.iCurrencyCalculatorButton.setIconName("ICON_CALCULATOR16");
        this.iCurrencyCalculatorButton.setToolTipText(SSBundle.getBundle().getString("tenderframe.currencycalculator"));
        jPanel4.add(this.iCurrencyCalculatorButton, new GridConstraints(3, 5, 1, 1, 6, 0, 3, 3,
                new Dimension(20, 20), new Dimension(20, 20), new Dimension(20, 20)));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("invoiceframe.currencyrate"));
        jPanel4.add(jLabel16, new GridConstraints(4, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrencyRate = new SSBigDecimalTextField();
        this.iCurrencyRate.setEditable(true);
        this.iCurrencyRate.setFractionDigits(5);
        jPanel4.add(this.iCurrencyRate, new GridConstraints(4, 4, 1, 1, 4, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCustomer = new SSTableComboBox<>();
        jPanel4.add(this.iCustomer, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(150, -1), null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(5, 4, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("periodicinvoiceframe.panel.2"), null, jPanel5, null);
        Spacer spacer2 = new Spacer();
        jPanel5.add(spacer2, new GridConstraints(4, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer3 = new Spacer();
        jPanel5.add(spacer3, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(5, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel5.add(jPanel6, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel6.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("periodicinvoiceframe.startdate"));
        jPanel6.add(jLabel17, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iDate).setEnabled(true);
        jPanel6.add(this.iDate, new GridConstraints(0, 1, 1, 1, 8, 0, 1, 3,
                null, new Dimension(200, -1), null));
        JLabel jLabel18 = new JLabel();
        SwingText.setLabel(jLabel18, SSBundle.getBundle().getString("periodicinvoiceframe.count"));
        jPanel6.add(jLabel18, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCount = new SSIntegerTextField();
        this.iCount.setText("");
        jPanel6.add(this.iCount, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel19 = new JLabel();
        SwingText.setLabel(jLabel19, SSBundle.getBundle().getString("periodicinvoiceframe.period"));
        jPanel6.add(jLabel19, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPeriod = new SSIntegerTextField();
        this.iPeriod.setText("");
        jPanel6.add(this.iPeriod, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        this.iDescription = new JTextField();
        this.iDescription.setFocusTraversalPolicyProvider(false);
        this.iDescription.setText("");
        jPanel6.add(this.iDescription, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel20 = new JLabel();
        SwingText.setLabel(jLabel20, SSBundle.getBundle().getString("periodicinvoiceframe.description"));
        jPanel6.add(jLabel20, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel5.add(jPanel7, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iPeriodStart = new SSDateChooser();
        this.iPeriodStart.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iPeriodStart).setEnabled(true);
        jPanel7.add(this.iPeriodStart, new GridConstraints(1, 1, 1, 1, 4, 0, 1, 3,
                null, new Dimension(200, -1), null));
        this.iPeriodEnd = new SSDateChooser();
        this.iPeriodEnd.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iPeriodEnd).setEnabled(true);
        jPanel7.add(this.iPeriodEnd, new GridConstraints(2, 1, 1, 1, 4, 0, 1, 3,
                null, new Dimension(200, -1), null));
        JLabel jLabel21 = new JLabel();
        SwingText.setLabel(jLabel21, SSBundle.getBundle().getString("periodicinvoiceframe.fistperioddate"));
        jPanel7.add(jLabel21, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel22 = new JLabel();
        SwingText.setLabel(jLabel22, SSBundle.getBundle().getString("periodicinvoiceframe.lastperioddate"));
        jPanel7.add(jLabel22, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iAppendPeriod = new JCheckBox();
        SwingText.setButton(this.iAppendPeriod, SSBundle.getBundle().getString("periodicinvoiceframe.appendperiod"));
        jPanel7.add(this.iAppendPeriod, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel5.add(jPanel8, new GridConstraints(2, 0, 2, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iAddInfo = new JCheckBox();
        this.iAddInfo.setText("L\u00e4gg till informationsrad i fakturan");
        jPanel8.add(this.iAddInfo, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        JLabel jLabel23 = new JLabel();
        jLabel23.setText("Information:");
        jPanel8.add(jLabel23, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iInformation = new JTextField();
        this.iInformation.setText("");
        jPanel8.add(this.iInformation, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel24 = new JLabel();
        jLabel24.setText("Skriv [FAK] f\u00f6r fakturanummer och [TOT] f\u00f6r totalt antal fakturor.");
        jPanel8.add(jLabel24, new GridConstraints(2, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(5, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("periodicinvoiceframe.panel.3"), null, jPanel9, null);
        Spacer spacer4 = new Spacer();
        jPanel9.add(spacer4, new GridConstraints(4, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel9.add(jPanel10, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel10.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iInvoiceAddress = new SSAdressPanel();
        this.iInvoiceAddress.setTitle(SSBundle.getBundle().getString("tenderframe.invoiceaddress"));
        jPanel10.add(this.iInvoiceAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 4, 0, false, false));
        jPanel9.add(jPanel11, new GridConstraints(1, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        jPanel11.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel11.add(jScrollPane2, new GridConstraints(1, 0, 1, 1, 8, 3, 7, 7,
                new Dimension(-1, 60), new Dimension(-1, 60), new Dimension(500, 60)));
        this.iText = new JTextArea();
        jScrollPane2.setViewportView(this.iText);
        JLabel jLabel25 = new JLabel();
        SwingText.setLabel(jLabel25, SSBundle.getBundle().getString("invoiceframe.invoicetext"));
        jPanel11.add(jLabel25, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel12 = new JPanel();
        jPanel12.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel9.add(jPanel12, new GridConstraints(3, 0, 1, 2, 8, 0, 3, 3,
                null, null, null));
        this.iEuSaleCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleCommodity, SSBundle.getBundle().getString("customerframe.eusalecommodity"));
        jPanel12.add(this.iEuSaleCommodity, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iEuSaleYhirdPartCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleYhirdPartCommodity, SSBundle.getBundle().getString("customerframe.eusalethirdpartcommodity"));
        jPanel12.add(this.iEuSaleYhirdPartCommodity, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel13 = new JPanel();
        jPanel13.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel9.add(jPanel13, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel13.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iDeliveryAddress = new SSAdressPanel();
        this.iDeliveryAddress.setTitle(SSBundle.getBundle().getString("tenderframe.deliveryaddress"));
        jPanel13.add(this.iDeliveryAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel14 = new JPanel();
        jPanel14.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel9.add(jPanel14, new GridConstraints(2, 0, 1, 2, 8, 0, 3, 3,
                null, null, null));
        jPanel14.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel26 = new JLabel();
        SwingText.setLabel(jLabel26, SSBundle.getBundle().getString("orderframe.yourordernumber"));
        jPanel14.add(jLabel26, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourOrderNumber = new JTextField();
        this.iYourOrderNumber.setColumns(2);
        jPanel14.add(this.iYourOrderNumber, new GridConstraints(1, 1, 1, 2, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel27 = new JLabel();
        SwingText.setLabel(jLabel27, SSBundle.getBundle().getString("tenderframe.delayinterest"));
        jPanel14.add(jLabel27, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDelayInterest = new SSBigDecimalTextField();
        this.iDelayInterest.setFractionDigits(2);
        jPanel14.add(this.iDelayInterest, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel28 = new JLabel();
        jLabel28.setText("%");
        jPanel14.add(jLabel28, new GridConstraints(0, 2, 1, 1, 8, 0, 6, 0,
                null, null, null));
        Spacer spacer5 = new Spacer();
        jPanel9.add(spacer5, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel15 = new JPanel();
        jPanel15.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("periodicinvoiceframe.panel.4"), null, jPanel15, null);
        Spacer spacer6 = new Spacer();
        jPanel15.add(spacer6, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel15.add(spacer7, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel15.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        JPanel jPanel16 = new JPanel();
        jPanel16.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel15.add(jPanel16, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        Spacer spacer8 = new Spacer();
        jPanel16.add(spacer8, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel17 = new JPanel();
        jPanel17.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel16.add(jPanel17, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel17.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel29 = new JLabel();
        SwingText.setLabel(jLabel29, SSBundle.getBundle().getString("companyframe.taxrate1"));
        jPanel17.add(jLabel29, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel30 = new JLabel();
        SwingText.setLabel(jLabel30, SSBundle.getBundle().getString("companyframe.taxrate2"));
        jPanel17.add(jLabel30, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel31 = new JLabel();
        SwingText.setLabel(jLabel31, SSBundle.getBundle().getString("companyframe.taxrate3"));
        jPanel17.add(jLabel31, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate1 = new SSBigDecimalTextField();
        jPanel17.add(this.iTaxRate1, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        JLabel jLabel32 = new JLabel();
        jLabel32.setText("%");
        jPanel17.add(jLabel32, new GridConstraints(1, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel33 = new JLabel();
        jLabel33.setText("%");
        jPanel17.add(jLabel33, new GridConstraints(2, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel34 = new JLabel();
        jLabel34.setText("%");
        jPanel17.add(jLabel34, new GridConstraints(3, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate2 = new SSBigDecimalTextField();
        jPanel17.add(this.iTaxRate2, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        this.iTaxRate3 = new SSBigDecimalTextField();
        jPanel17.add(this.iTaxRate3, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(100, 20)));
        this.iTaxFree = new JCheckBox();
        SwingText.setButton(this.iTaxFree, SSBundle.getBundle().getString("tenderframe.taxfree"));
        jPanel17.add(this.iTaxFree, new GridConstraints(0, 0, 1, 2, 8, 0, 3, 0,
                null, null, null));
        Spacer spacer9 = new Spacer();
        jPanel16.add(spacer9, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel18 = new JPanel();
        jPanel18.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 0, 0, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("periodicinvoiceframe.panel.5"), null, jPanel18, null);
        Spacer spacer10 = new Spacer();
        jPanel18.add(spacer10, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer11 = new Spacer();
        jPanel18.add(spacer11, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel19 = new JPanel();
        jPanel19.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel18.add(jPanel19, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel19.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane3 = new JScrollPane();
        jPanel19.add(jScrollPane3, new GridConstraints(1, 0, 1, 3, 0, 3, 3, 3,
                null, new Dimension(600, 250), null));
        this.iVoucherTable = new SSTable();
        jScrollPane3.setViewportView(this.iVoucherTable);
        this.iRefreshVoucher = new JButton();
        SwingText.setButton(this.iRefreshVoucher, SSBundle.getBundle().getString("invoiceframe.voucherrefresh"));
        jPanel19.add(this.iRefreshVoucher, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, null, null));
        Spacer spacer12 = new Spacer();
        jPanel19.add(spacer12, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel35 = new JLabel();
        jLabel35.setHorizontalAlignment(2);
        jLabel35.setHorizontalTextPosition(2);
        SwingText.setLabel(jLabel35, SSBundle.getBundle().getString("invoiceframe.voucher"));
        jLabel35.setVerticalAlignment(1);
        jLabel35.setVerticalTextPosition(1);
        jPanel19.add(jLabel35, new GridConstraints(0, 0, 1, 1, 8, 3, 0, 0,
                null, null, null));
        this.isStockInfluencing = new JCheckBox();
        SwingText.setButton(this.isStockInfluencing, SSBundle.getBundle().getString("invoiceframe.updatestock"));
        jPanel18.add(this.isStockInfluencing, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
    }
}
