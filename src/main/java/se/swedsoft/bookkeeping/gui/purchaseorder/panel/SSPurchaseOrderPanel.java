package se.swedsoft.bookkeeping.gui.purchaseorder.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSPurchaseOrder;
import se.swedsoft.bookkeeping.data.SSPurchaseOrderRow;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.purchaseorder.util.SSPurchaseOrderRowTableModel;
import se.swedsoft.bookkeeping.gui.supplier.util.SSSupplierTableModel;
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

import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.NumberFormatter;
import java.awt.*;
import java.awt.event.*;
import java.math.BigDecimal;
import java.text.DecimalFormat;


/**
 * User: Andreas Lago
 * Date: 2006-mar-24
 * Time: 11:21:13
 */
public class SSPurchaseOrderPanel {

    private SSPurchaseOrder iPurchaseOrder;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JFormattedTextField iNumber;

    private SSDateChooser iDate;

    private SSTableComboBox<SSSupplier> iSupplier;

    private JTextField iSupplierName;

    private SSAdressPanel iSupplierAddress;

    private SSAdressPanel iDeliveryAddress;

    private JTextArea iText;

    private JTextField iYourContactPerson;

    private JTextField iOurContactPerson;

    private SSDateChooser iEstimatedDelivery;

    private SSEditableTableComboBox<SSDeliveryWay > iDeliveryWay;

    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;

    private SSEditableTableComboBox<SSPaymentTerm > iPaymentTerm;

    private SSEditableTableComboBox<SSCurrency    > iCurrency;

    private SSTable iTable;

    private SSDefaultAccountPanel iDefaultAccounts;

    private SSBigDecimalTextField iTotalSum;

    private SSPurchaseOrderRowTableModel  iModel;

    private SSInputVerifier iInputVerifier;
    private SSBigDecimalTextField iCurrencyRate;

    /**
     *
     * @param iOwner
     */
    public SSPurchaseOrderPanel(final SSDialog iOwner) {
        initializeUi();
        iNumber.setFormatterFactory(
                new DefaultFormatterFactory(new NumberFormatter(new DecimalFormat("0"))));
        iNumber.setHorizontalAlignment(JTextField.RIGHT);

        iTable.setColorReadOnly(true);
        iTable.setColumnSortingEnabled(false);
        iTable.setSingleSelect();

        iModel = new SSPurchaseOrderRowTableModel();
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_PRODUCT, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_DESCRIPTION, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_SUPPLIER_ARTICLE_NR, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_UNITPRICE, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_QUANTITY, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_UNIT, true);
        iModel.addColumn(SSPurchaseOrderRowTableModel.COLUMN_SUM, false);

        iModel.setupTable(iTable);

        iModel.addTableModelListener(e -> updateSumFields());

        iSupplier.setModel(SSSupplierTableModel.getDropDownModel());
        iSupplier.setSearchColumns(0, 1);
        iSupplier.setAllowCustomValues(true);

        iSupplier.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSSupplier selected) {
                if (selected != null) {
                    iPurchaseOrder.setSupplier(selected);
                    iPurchaseOrder.setCurrencyRate(
                            selected.getCurrency() == null
                                    ? new BigDecimal(1)
                                    : selected.getCurrency().getExchangeRate());
                    setOrder(iPurchaseOrder);
                }
            }
        });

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
                SSPurchaseOrderRow iSelected = iModel.getSelectedRow(iTable);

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

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iSupplier);
        iInputVerifier.add(iSupplierName);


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
        return SSValidationDialog.showIfInvalid(iPanel, "Inköpsordern", java.util.List.of("Giltig leverantör och leverantörsnamn krävs."));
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
     * @param iPurchaseOrder
     */
    public void setOrder(SSPurchaseOrder iPurchaseOrder) {
        this.iPurchaseOrder = iPurchaseOrder;

        iModel.setObjects(iPurchaseOrder.getRows());

        // Offfertnummer
        iNumber.setValue(iPurchaseOrder.getNumber());
        // Offertdatum
        iDate.setLocalDate(iPurchaseOrder.getLocalDate());
        // Leveransdatum
        iEstimatedDelivery.setLocalDate(iPurchaseOrder.getLocalEstimatedDelivery());

        // Kund nummer
        iSupplier.setSelected(
                iPurchaseOrder.getSupplier(SSDB.getInstance().getSuppliers()));
        // Kund namn
        iSupplierName.setText(iPurchaseOrder.getSupplierName());
        // Vår kontaktperson:
        iOurContactPerson.setText(iPurchaseOrder.getOurContact());
        // Er kontaktperson:
        iYourContactPerson.setText(iPurchaseOrder.getYourContact());

        // Valuta
        iCurrency.setSelected(iPurchaseOrder.getCurrency());
        // Valutakurs
        iCurrencyRate.setValue(iPurchaseOrder.getCurrencyRate());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iPurchaseOrder.getPaymentTerm());
        // Leveransvilkor
        iDeliveryTerm.setSelected(iPurchaseOrder.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iPurchaseOrder.getDeliveryWay());

        // Offerttext
        iText.setText(iPurchaseOrder.getText());

        // Leverantörens adress
        iSupplierAddress.setAdress(iPurchaseOrder.getSupplierAddress());
        // Leveransadress
        iDeliveryAddress.setAdress(iPurchaseOrder.getDeliveryAddress());
        // Standard konton
        iDefaultAccounts.setDefaultAccounts(iPurchaseOrder.getDefaultAccounts());

        updateSumFields();

        iInputVerifier.update();
    }

    /**
     * @return
     */
    public SSPurchaseOrder getOrder() {
        // Offertdatum
        iPurchaseOrder.setLocalDate(iDate.getLocalDate());

        // Leveransdatum
        iPurchaseOrder.setLocalEstimatedDelivery(iEstimatedDelivery.getLocalDate());

        // Kund nummer
        iPurchaseOrder.setSupplier(iSupplier.getSelected());
        // Kund namn
        iPurchaseOrder.setSupplierName(iSupplierName.getText());
        // Vår kontaktperson:
        iPurchaseOrder.setOurContact(iOurContactPerson.getText());
        // Er kontaktperson:
        iPurchaseOrder.setYourContact(iYourContactPerson.getText());

        // Valuta
        iPurchaseOrder.setCurrency(iCurrency.getSelected());
        // Valutakurs
        iPurchaseOrder.setCurrencyRate(iCurrencyRate.getValue());
        // Betalningsvilkor
        iPurchaseOrder.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iPurchaseOrder.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iPurchaseOrder.setDeliveryWay(iDeliveryWay.getSelected());

        // Offerttext
        iPurchaseOrder.setText(iText.getText());

        // Fakturaadress
        iPurchaseOrder.setSupplierAddress(iSupplierAddress.getAddress());
        // Leveransadress
        iPurchaseOrder.setDeliveryAddress(iDeliveryAddress.getAddress());

        return iPurchaseOrder;

    }

    /**
     *
     */
    private void updateSumFields() {
        BigDecimal iTotalSum = iPurchaseOrder.getSum();

        this.iTotalSum.setValue(iTotalSum);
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
        iSupplierAddress = null;
        iSupplierName = null;
        iDeliveryAddress = null;
        iText.removeAll();
        iText = null;
        iYourContactPerson.removeAll();
        iYourContactPerson = null;
        iOurContactPerson.removeAll();
        iOurContactPerson = null;
        iEstimatedDelivery = null;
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
        iTotalSum.removeAll();
        iTotalSum = null;
        iModel = null;
        iInputVerifier = null;
        iCurrencyRate.removeAll();
        iCurrencyRate = null;
    }

    public void addKeyListeners() {

        SwingUtilities.invokeLater(() -> iSupplier.getComponent(0).requestFocusInWindow());

        iSupplier.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iSupplierName.requestFocusInWindow());
                }
            }
        });

        iSupplierName.addKeyListener(new KeyAdapter() {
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
                            () -> iEstimatedDelivery.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iEstimatedDelivery.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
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
                            () -> iDeliveryTerm.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iDeliveryTerm.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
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
                SwingUtilities.invokeLater(() -> iSupplier.getComponent(0).requestFocusInWindow());
            }
        });

        iSupplierAddress.addKeyListeners();
        iDeliveryAddress.addKeyListeners();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.purchaseorder.panel.SSPurchaseOrderPanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iCurrencyRate=").append(iCurrencyRate);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iDeliveryAddress=").append(iDeliveryAddress);
        sb.append(", iDeliveryTerm=").append(iDeliveryTerm);
        sb.append(", iDeliveryWay=").append(iDeliveryWay);
        sb.append(", iEstimatedDelivery=").append(iEstimatedDelivery);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOurContactPerson=").append(iOurContactPerson);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iPurchaseOrder=").append(iPurchaseOrder);
        sb.append(", iSupplier=").append(iSupplier);
        sb.append(", iSupplierAddress=").append(iSupplierAddress);
        sb.append(", iSupplierName=").append(iSupplierName);
        sb.append(", iTable=").append(iTable);
        sb.append(", iText=").append(iText);
        sb.append(", iTotalSum=").append(iTotalSum);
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
        jPanel2.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("purchaseorderframe.panel.1"), null, jPanel2, null);
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 120), null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(7, 7, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("purchaseorderframe.number"));
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("purchaseorderframe.supplier"));
        jPanel3.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("purchaseorderframe.suppliername"));
        jPanel3.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSupplierName = new JTextField();
        jPanel3.add(this.iSupplierName, new GridConstraints(2, 1, 1, 2, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel3.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("purchaseorderframe.estimateddelivery"));
        jPanel3.add(jLabel4, new GridConstraints(1, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel3.add(this.iDate, new GridConstraints(0, 5, 1, 1, 4, 0, 3, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("purchaseorderframe.date"));
        jPanel3.add(jLabel5, new GridConstraints(0, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel3.add(spacer, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        ((Component)this.iPaymentTerm).setEnabled(true);
        jPanel3.add(this.iPaymentTerm, new GridConstraints(2, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel3.add(this.iDeliveryTerm, new GridConstraints(3, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel3.add(this.iDeliveryWay, new GridConstraints(4, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        this.iCurrency = new SSEditableTableComboBox<>();
        jPanel3.add(this.iCurrency, new GridConstraints(5, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("tenderframe.currency"));
        jPanel3.add(jLabel6, new GridConstraints(5, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("purchaseorderframe.deliveryway"));
        jPanel3.add(jLabel7, new GridConstraints(4, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer2 = new Spacer();
        jPanel3.add(spacer2, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("purchaseorderframe.ourcontact"));
        jPanel3.add(jLabel8, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOurContactPerson = new JTextField();
        jPanel3.add(this.iOurContactPerson, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("purchaseorderframe.yourcontact"));
        jPanel3.add(jLabel9, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourContactPerson = new JTextField();
        jPanel3.add(this.iYourContactPerson, new GridConstraints(4, 1, 1, 1, 8, 1, 2, 0,
                new Dimension(250, -1), new Dimension(250, -1), new Dimension(250, -1)));
        this.iEstimatedDelivery = new SSDateChooser();
        this.iEstimatedDelivery.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel3.add(this.iEstimatedDelivery, new GridConstraints(1, 5, 1, 1, 4, 0, 3, 3,
                new Dimension(200, -1), new Dimension(200, -1), new Dimension(200, -1)));
        this.iSupplier = new SSTableComboBox<>();
        jPanel3.add(this.iSupplier, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, -1)));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("purchaseorderframe.paymentterm"));
        jPanel3.add(jLabel10, new GridConstraints(2, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("purchaseorderframe.deliveryterm"));
        jPanel3.add(jLabel11, new GridConstraints(3, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrencyRate = new SSBigDecimalTextField();
        this.iCurrencyRate.setFractionDigits(5);
        this.iCurrencyRate.setText("1,00000");
        jPanel3.add(this.iCurrencyRate, new GridConstraints(6, 5, 1, 1, 4, 0, 7, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel12 = new JLabel();
        jLabel12.setText("Valutakurs:");
        jPanel3.add(jLabel12, new GridConstraints(6, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(3, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 1, new Insets(0, 2, 4, 2), 2, 0, false, false));
        jPanel4.add(jPanel5, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel5.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("purchaseorderframe.sum"));
        jPanel5.add(jLabel13, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTotalSum = new SSBigDecimalTextField();
        this.iTotalSum.setEditable(false);
        jPanel5.add(this.iTotalSum, new GridConstraints(1, 0, 1, 1, 0, 1, 7, 3,
                new Dimension(150, -1), new Dimension(150, -1), null));
        Spacer spacer3 = new Spacer();
        jPanel4.add(spacer3, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("purchaseorderframe.panel.2"), null, jPanel6, null);
        Spacer spacer4 = new Spacer();
        jPanel6.add(spacer4, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer5 = new Spacer();
        jPanel6.add(spacer5, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(1, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jPanel6.add(jPanel7, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iDeliveryAddress = new SSAdressPanel();
        this.iDeliveryAddress.setTitle(SSBundle.getBundle().getString("purchaseorderframe.ourdeliveryaddress"));
        jPanel7.add(this.iDeliveryAddress, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        this.iSupplierAddress = new SSAdressPanel();
        this.iSupplierAddress.setTitle(SSBundle.getBundle().getString("purchaseorderframe.supplieraddress"));
        jPanel7.add(this.iSupplierAddress, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 4, 0, false, false));
        jPanel6.add(jPanel8, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel8.add(jScrollPane2, new GridConstraints(1, 0, 1, 1, 8, 3, 0, 0,
                new Dimension(-1, 60), new Dimension(60, 60), new Dimension(500, 60)));
        this.iText = new JTextArea();
        jScrollPane2.setViewportView(this.iText);
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("purchaseorderframe.text"));
        jPanel8.add(jLabel14, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(2, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("purchaseorderframe.panel.3"), null, jPanel9, null);
        Spacer spacer6 = new Spacer();
        jPanel9.add(spacer6, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel9.add(spacer7, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDefaultAccounts = new SSDefaultAccountPanel();
        jPanel9.add(this.iDefaultAccounts, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
