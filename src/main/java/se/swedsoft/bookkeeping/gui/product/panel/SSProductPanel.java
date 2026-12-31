package se.swedsoft.bookkeeping.gui.product.panel;



import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSProductMath;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.common.SSUnit;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.product.util.SSProductRowTableModel;
import se.swedsoft.bookkeeping.gui.project.util.SSProjectTableModel;
import se.swedsoft.bookkeeping.gui.resultunit.util.SSResultUnitTableModel;
import se.swedsoft.bookkeeping.gui.supplier.util.SSSupplierTableModel;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.*;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSTaxCodeTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSUnitTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSProductCellEditor;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.util.Locale;


/**
 * User: Andreas Lago
 * Date: 2006-mar-21
 * Time: 10:55:12
 */
public class SSProductPanel {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSProduct iProduct;

    private JTextField iProductNr;

    private JTextField iDescription;

    private SSCurrencyTextField iUnitprice;

    private SSTableComboBox<SSTaxCode> iTax;

    private SSCurrencyTextField iPurchasePrice;

    private SSBigDecimalTextField iWeight;

    private SSBigDecimalTextField iVolume;

    private SSEditableTableComboBox<SSUnit> iUnit;

    private SSTableComboBox<SSAccount> iPurchaseAccount;

    private SSTableComboBox<SSAccount> iSellingAccount;

    private SSTableComboBox<SSNewProject> iProject;

    private SSTableComboBox<SSNewResultUnit> iResultUnit;

    private JCheckBox iExpired;

    private JCheckBox iStockGoods;

    private SSIntegerTextField iOrderpoint;

    private SSIntegerTextField iOrdercount;

    private JTextField iWarehouseLocation;

    private SSTableComboBox<SSSupplier> iSupplier;

    private JTextField iSupplierProductNr;

    private SSCurrencyTextField iFreight;

    private SSButton iCalculateButton;

    private JTextField iSellingAccountDescription;

    private JTextField iPurchaseAccountDescription;

    private JTextField iProjectDescription;

    private JTextField iResultUnitDescription;

    private SSLocalizedTextField iDescriptions;

    private SSTable iParcel;

    private SSDefaultTableModel<SSProductRow> iParcelModel;

    private JLabel iVolumeUnit;

    private JLabel iWeightUnit;

    private JButton iDeleteParcelButton;

    private SSButton iUpdateContributionButton;

    private SSCurrencyTextField iInprice;

    private SSCurrencyTextField iContribution;

    private SSBigDecimalTextField iContributionRate;

    private SSInputVerifier iInputVerifier;
    private SSBigDecimalTextField iStockPrice;

    /**
     *
     * @param iOwner
     * @param iEdit
     */
    public SSProductPanel(final SSDialog iOwner, boolean iEdit) {
        initializeUi();
        iProductNr.setEnabled(!iEdit);

        iParcelModel = new SSProductRowTableModel();
        iParcelModel.addDeleteAction(iParcel);

        iParcel.setModel(iParcelModel);
        iParcel.setColorReadOnly(true);

        iParcel.setDefaultEditor(SSProduct.class,
                new SSProductCellEditor(SSProductMath.getNormalProducts(), false));

        SSNewCompany iCompany = SSDB.getInstance().getCurrentCompany();

        if (iCompany != null) {
            iVolumeUnit.setText(iCompany.getVolumeUnit());
            iWeightUnit.setText(iCompany.getWeightUnit());
        }

        iSupplier.setModel(SSSupplierTableModel.getDropDownModel());
        iSupplier.setSearchColumns(0);

        iOrderpoint.setValue(0);
        iOrdercount.setValue(0);

        iSellingAccount.setModel(SSAccountTableModel.getDropDownModel());
        iSellingAccount.setSearchColumns(0);
        iSellingAccount.addSelectionListener(
                new SSSelectionListener<SSAccount>() {
            public void selected(SSAccount selected) {
                SSAccount iSelected = iSellingAccount.getSelected();

                iSellingAccountDescription.setText(
                        iSelected == null ? "" : iSelected.getDescription());
            }
        });
        iSellingAccount.setSelected(
                iCompany == null ? null : iCompany.getDefaultAccount(
                        SSDB.getInstance().getCurrentAccountPlan(),
                        SSDefaultAccount.Sales).orElse(null), true);

        iPurchaseAccount.setModel(SSAccountTableModel.getDropDownModel());
        iPurchaseAccount.setSearchColumns(0);
        iPurchaseAccount.addSelectionListener(
                new SSSelectionListener<SSAccount>() {
            public void selected(SSAccount selected) {
                SSAccount iSelected = iPurchaseAccount.getSelected();

                iPurchaseAccountDescription.setText(
                        iSelected == null ? "" : iSelected.getDescription());
            }
        });
        iPurchaseAccount.setSelected(
                iCompany == null ? null : iCompany.getDefaultAccount(
                        SSDB.getInstance().getCurrentAccountPlan(),
                        SSDefaultAccount.Purchases).orElse(null), true);

        iProject.setModel(SSProjectTableModel.getDropDownModel());
        iProject.setSearchColumns(0);
        iProject.addSelectionListener(
                new SSSelectionListener<SSNewProject>() {
            public void selected(SSNewProject selected) {
                SSNewProject iSelected = iProject.getSelected();

                if (iProject.getText() != null && iProject.getText().length() != 0) {
                    iProjectDescription.setText(
                            iSelected == null ? "" : iSelected.getName());
                } else {
                    iProjectDescription.setText(null);
                }
            }
        });

        iProject.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE) {
                    iProject.cancelCellEditing();
                    iProject.setSelected(null);

                    iProjectDescription.setText(null);
                }
            }
        });
        iResultUnit.setModel(SSResultUnitTableModel.getDropDownModel());
        iResultUnit.setSearchColumns(0);
        iResultUnit.addSelectionListener(
                new SSSelectionListener<SSNewResultUnit>() {
            public void selected(SSNewResultUnit selected) {
                SSNewResultUnit iSelected = iResultUnit.getSelected();

                if (iResultUnit.getText() != null && iResultUnit.getText().length() != 0) {
                    iResultUnitDescription.setText(
                            iSelected == null ? "" : iSelected.getName());
                } else {
                    iResultUnitDescription.setText(null);
                }
            }
        });
        iResultUnit.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE) {
                    iResultUnit.cancelCellEditing();
                    iResultUnit.setSelected(null);
                    iResultUnitDescription.setText(null);
                }
            }
        });

        iTax.setModel(SSTaxCodeTableModel.getDropDownModel());
        iTax.setSearchColumns(0);

        iUnit.getComboBox().setModel(SSUnitTableModel.getDropDownModel());
        iUnit.getComboBox().setSearchColumns(0);
        iUnit.setEditingFactory(SSUnitTableModel.getEditingFactory(iOwner));

        iCalculateButton.addActionListener(e -> calculateFields());

        iDeleteParcelButton.addActionListener(e -> {

                iProduct.getParcelRows().clear();

                iParcelModel.fireTableDataChanged();

            });

        iUpdateContributionButton.addActionListener(e -> {

                getProduct();

                updateContribution();

            });

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iProductNr);
        iInputVerifier.add(iUnitprice);


        iDescriptions.addLocale(Locale.of("se"), "Svenska:");
        iDescriptions.addLocale(Locale.of("en"), "Engelska:");

        // if (SSVersion.app_title.contains("JFS Fakturering")) {
        // iSupplier.setEnabled(false);
        // }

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
        return SSValidationDialog.showIfInvalid(iPanel, "Produkten", java.util.List.of("Produktnummer och försäljningspris krävs."));
    }

    /**
     *
     */
    private void updateContribution() {
        BigDecimal iInprice = SSProductMath.getInprice(iProduct).orElse(null);
        BigDecimal iContribution = SSProductMath.getContribution(iProduct).orElse(null);
        BigDecimal iContributionRate = SSProductMath.getContributionRate(iProduct).orElse(null);

        if (iInprice != null) {
            this.iInprice.setValue(iInprice);
            this.iContribution.setValue(iContribution);
            this.iContributionRate.setValue(iContributionRate);
        } else {
            this.iInprice.setValue(new BigDecimal(0));
            this.iContribution.setValue(iProduct.getSellingPrice());
            this.iContributionRate.setValue(new BigDecimal(100));
        }
    }

    /**
     * @param pProduct
     */
    public void setProduct(SSProduct pProduct) {
        iProduct = pProduct;

        iProductNr.setText(iProduct.getNumber());
        iDescription.setText(iProduct.getDescription());
        iUnitprice.setValue(iProduct.getSellingPrice());
        iTax.setSelected(iProduct.getTaxCode());
        iPurchasePrice.setValue(iProduct.getPurchasePrice());
        iStockPrice.setValue(iProduct.getStockPrice());
        iFreight.setValue(iProduct.getUnitFreight());
        iWeight.setValue(iProduct.getWeight());
        iVolume.setValue(iProduct.getVolume());
        iUnit.setSelected(iProduct.getUnit());
        iExpired.setSelected(iProduct.isExpired());
        iStockGoods.setSelected(iProduct.isStockProduct());
        iOrderpoint.setValue(iProduct.getOrderpoint());
        iOrdercount.setValue(iProduct.getOrdercount());
        iWarehouseLocation.setText(iProduct.getWarehouseLocation());
        iSupplierProductNr.setText(iProduct.getSupplierProductNr());
        iSupplier.setSelected(iProduct.getSupplier(SSDB.getInstance().getSuppliers()));

        // Beskrivningar på alternativa språk
        iDescriptions.setValues(iProduct.getDescriptions());

        SSAccountPlan iAccountPlan = SSDB.getInstance().getCurrentAccountPlan();

        // SSNewCompany     iCompany     = SSDB.getInstance().getCurrentCompany();

        // Integer iSalesAccountNumber     = iProduct.getDefaultAccount(SSDefaultAccount.Sales    );//, iCompany.getDefaultAccount(SSDefaultAccount.Sales    ));
        // Integer iPurchasesAccountNumber = iProduct.getDefaultAccount(SSDefaultAccount.Purchases);// iCompany.getDefaultAccount(SSDefaultAccount.Purchases));

        if (iAccountPlan != null) {
            iSellingAccount.setSelected(
                    iAccountPlan.getAccount(
                            iProduct.getDefaultAccount(SSDefaultAccount.Sales)),
                            true);
            iPurchaseAccount.setSelected(
                    iAccountPlan.getAccount(
                            iProduct.getDefaultAccount(SSDefaultAccount.Purchases)),
                            true);
        }
        if (iProduct.getProjectNr() != null) {
            for (SSNewProject pProject : SSDB.getInstance().getProjects()) {
                if (pProject.getNumber().equals(iProduct.getProjectNr())) {
                    iProject.setSelected(pProject);
                    iProjectDescription.setText(pProject.getName());
                }
            }
        } else {
            iProject.setSelected(null);
            iProject.setText(null);
        }
        if (iProduct.getResultUnitNr() != null) {
            for (SSNewResultUnit pResultUnit : SSDB.getInstance().getResultUnits()) {
                if (pResultUnit.getNumber().equals(iProduct.getResultUnitNr())) {
                    iResultUnit.setSelected(pResultUnit);
                    iResultUnitDescription.setText(pResultUnit.getName());
                }
            }
        } else {
            iResultUnit.setSelected(null);
            iResultUnit.setText(null);
        }

        SSProductRowTableModel.setupTable(iParcel, iProduct);

        iParcelModel.setObjects(iProduct.getParcelRows());

        updateContribution();
    }

    /**
     * @return
     */
    public SSProduct getProduct() {
        iProduct.setNumber(iProductNr.getText());
        iProduct.setDescription(iDescription.getText());
        iProduct.setSellingPrice(iUnitprice.getValue());
        iProduct.setTaxCode(iTax.getSelected());
        iProduct.setPurchasePrice(iPurchasePrice.getValue());
        iProduct.setStockPrice(iStockPrice.getValue());
        iProduct.setUnitFreight(iFreight.getValue());
        iProduct.setWeight(iWeight.getValue());
        iProduct.setVolume(iVolume.getValue());
        iProduct.setUnit(iUnit.getSelected());
        iProduct.setExpired(iExpired.isSelected());
        iProduct.setStockProduct(iStockGoods.isSelected());
        // beställningsantal
        iProduct.setOrdercount(iOrdercount.getValue());
        // Beställningspunkt
        iProduct.setOrderpoint(iOrderpoint.getValue());
        iProduct.setWarehouseLocation(iWarehouseLocation.getText());
        iProduct.setSupplierProductNr(iSupplierProductNr.getText());
        iProduct.setSupplier(iSupplier.getSelected());

        // Beskrivningar på alternativa språk
        iProduct.setDescriptions(iDescriptions.getValues());

        iProduct.setDefaultAccount(SSDefaultAccount.Purchases,
                iPurchaseAccount.getSelected());
        iProduct.setDefaultAccount(SSDefaultAccount.Sales, iSellingAccount.getSelected());

        if (iProject.getText() != null && iProject.getText().length() != 0) {
            iProduct.setProject(iProject.getSelected());
        } else {
            iProduct.setProject(null);
        }
        if (iResultUnit.getText() != null && iResultUnit.getText().length() != 0) {
            iProduct.setResultUnit(iResultUnit.getSelected());
        } else {
            iProduct.setResultUnit(null);
        }

        iProduct.setParcelRows(iParcelModel.getObjects());
        return iProduct;
    }

    /**
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * @param pActionListener
     */

    public void addOkAction(ActionListener pActionListener) {
        iButtonPanel.addOkActionListener(pActionListener);
    }

    /**
     * @param pActionListener
     */
    public void addCancelAction(ActionListener pActionListener) {
        iButtonPanel.addCancelActionListener(pActionListener);
    }

    /**
     *
     */
    private void calculateFields() {
        BigDecimal iUnitpriceSum = new BigDecimal(0);
        BigDecimal iVolumeSum = new BigDecimal(0);
        BigDecimal iWeightSum = new BigDecimal(0);
        BigDecimal iPurchasePriceSum = new BigDecimal(0);
        BigDecimal iFreightSum = new BigDecimal(0);

        for (SSProductRow iRow : iProduct.getParcelRows()) {
            SSProduct iProduct = iRow.getProduct();
            Integer   iCount = iRow.getQuantity();

            if (iCount == null || iProduct == null) {
                continue;
            }

            BigDecimal iUnitprice = iProduct.getSellingPrice();
            BigDecimal iVolume = iProduct.getVolume();
            BigDecimal iWeight = iProduct.getWeight();
            BigDecimal iPurchasePrice = iProduct.getPurchasePrice();
            BigDecimal iFreightPrice = iProduct.getUnitFreight();

            BigDecimal dCount = new BigDecimal(iCount);

            if (iUnitprice != null) {
                iUnitpriceSum = iUnitpriceSum.add(iUnitprice.multiply(dCount));
            }
            if (iVolume != null) {
                iVolumeSum = iVolumeSum.add(iVolume.multiply(dCount));
            }
            if (iWeight != null) {
                iWeightSum = iWeightSum.add(iWeight.multiply(dCount));
            }
            if (iPurchasePrice != null) {
                iPurchasePriceSum = iPurchasePriceSum.add(iPurchasePrice.multiply(dCount));
            }
            if (iFreightPrice != null) {
                iFreightSum = iFreightSum.add(iFreightPrice.multiply(dCount));
            }

        }

        iUnitprice.setValue(iUnitpriceSum);
        iVolume.setValue(iVolumeSum);
        iWeight.setValue(iWeightSum);
        iPurchasePrice.setValue(iPurchasePriceSum);
        iFreight.setValue(iFreightSum);

    }

    public void setEditPanel() {
        iProductNr.setEditable(false);
    }

    public void addKeyListeners() {

        SwingUtilities.invokeLater(() -> {

                if (iProductNr.isEnabled()) {
                    iProductNr.requestFocusInWindow();
                } else {
                    iDescription.requestFocusInWindow();
                }

            });

        iProductNr.addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iUnitprice.requestFocusInWindow());
                }
            }
        });

        iUnitprice.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iTax.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iTax.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPurchasePrice.requestFocusInWindow());
                }
            }
        });

        iPurchasePrice.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iFreight.requestFocusInWindow());
                }
            }
        });

        iFreight.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iUnit.getComboBox().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iUnit.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iWeight.requestFocusInWindow());
                }
            }
        });

        iWeight.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iVolume.requestFocusInWindow());
                }
            }
        });

        iVolume.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iSellingAccount.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iSellingAccount.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPurchaseAccount.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iPurchaseAccount.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iProject.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iProject.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iResultUnit.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iResultUnit.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iExpired.requestFocusInWindow());
                }
            }
        });

        iExpired.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iStockGoods.requestFocusInWindow());
                }
            }
        });

        iStockGoods.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iButtonPanel.getOkButton().requestFocusInWindow());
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

        iWarehouseLocation.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOrderpoint.requestFocusInWindow());
                }
            }
        });

        iOrderpoint.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOrdercount.requestFocusInWindow());
                }
            }
        });

        iOrdercount.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iSupplier.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iSupplier.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iSupplierProductNr.requestFocusInWindow());
                }
            }
        });
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.product.panel.SSProductPanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCalculateButton=").append(iCalculateButton);
        sb.append(", iContribution=").append(iContribution);
        sb.append(", iContributionRate=").append(iContributionRate);
        sb.append(", iDeleteParcelButton=").append(iDeleteParcelButton);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iDescriptions=").append(iDescriptions);
        sb.append(", iExpired=").append(iExpired);
        sb.append(", iFreight=").append(iFreight);
        sb.append(", iInprice=").append(iInprice);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iOrdercount=").append(iOrdercount);
        sb.append(", iOrderpoint=").append(iOrderpoint);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iParcel=").append(iParcel);
        sb.append(", iParcelModel=").append(iParcelModel);
        sb.append(", iProduct=").append(iProduct);
        sb.append(", iProductNr=").append(iProductNr);
        sb.append(", iProject=").append(iProject);
        sb.append(", iProjectDescription=").append(iProjectDescription);
        sb.append(", iPurchaseAccount=").append(iPurchaseAccount);
        sb.append(", iPurchaseAccountDescription=").append(iPurchaseAccountDescription);
        sb.append(", iPurchasePrice=").append(iPurchasePrice);
        sb.append(", iResultUnit=").append(iResultUnit);
        sb.append(", iResultUnitDescription=").append(iResultUnitDescription);
        sb.append(", iSellingAccount=").append(iSellingAccount);
        sb.append(", iSellingAccountDescription=").append(iSellingAccountDescription);
        sb.append(", iStockGoods=").append(iStockGoods);
        sb.append(", iStockPrice=").append(iStockPrice);
        sb.append(", iSupplier=").append(iSupplier);
        sb.append(", iSupplierProductNr=").append(iSupplierProductNr);
        sb.append(", iTax=").append(iTax);
        sb.append(", iUnit=").append(iUnit);
        sb.append(", iUnitprice=").append(iUnitprice);
        sb.append(", iUpdateContributionButton=").append(iUpdateContributionButton);
        sb.append(", iVolume=").append(iVolume);
        sb.append(", iVolumeUnit=").append(iVolumeUnit);
        sb.append(", iWarehouseLocation=").append(iWarehouseLocation);
        sb.append(", iWeight=").append(iWeight);
        sb.append(", iWeightUnit=").append(iWeightUnit);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
        JTabbedPane jTabbedPane = new JTabbedPane();
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 7,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(5, 2, new Insets(4, 4, 4, 4), 4, 4, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("productpanel.panel.1"), null, jPanel2, null);
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(7, 7, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("productpanel.productnr"));
        jPanel3.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(100, -1), null));
        this.iProductNr = new JTextField();
        jPanel3.add(this.iProductNr, new GridConstraints(0, 1, 1, 5, 8, 1, 6, 0,
                null, new Dimension(380, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("productpanel.description"));
        jPanel3.add(jLabel4, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDescription = new JTextField();
        jPanel3.add(this.iDescription, new GridConstraints(1, 1, 1, 5, 8, 1, 6, 0,
                null, new Dimension(380, -1), null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("productpanel.unitprice"));
        jPanel3.add(jLabel5, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("productpanel.tax"));
        jPanel3.add(jLabel6, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("productpanel.purchasePrice"));
        jPanel3.add(jLabel7, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPurchasePrice = new SSCurrencyTextField();
        jPanel3.add(this.iPurchasePrice, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("productpanel.unit"));
        jPanel3.add(jLabel8, new GridConstraints(2, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("productpanel.weight"));
        jPanel3.add(jLabel9, new GridConstraints(3, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("productpanel.volume"));
        jPanel3.add(jLabel10, new GridConstraints(4, 4, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCalculateButton = new SSButton();
        this.iCalculateButton.setIconName("ICON_CALCULATOR16");
        this.iCalculateButton.setToolTipText(SSBundle.getBundle().getString("productpanel.calculatefromrows.tooltip"));
        jPanel3.add(this.iCalculateButton, new GridConstraints(2, 2, 1, 1, 4, 0, 3, 3,
                new Dimension(20, 20), new Dimension(20, 20), new Dimension(20, 20)));
        this.iWeight = new SSBigDecimalTextField();
        this.iWeight.setFractionDigits(3);
        jPanel3.add(this.iWeight, new GridConstraints(3, 5, 1, 1, 4, 0, 7, 3,
                null, new Dimension(120, -1), null));
        this.iVolume = new SSBigDecimalTextField();
        this.iVolume.setFractionDigits(3);
        jPanel3.add(this.iVolume, new GridConstraints(4, 5, 1, 1, 4, 0, 7, 3,
                null, new Dimension(120, -1), null));
        Spacer spacer2 = new Spacer();
        jPanel3.add(spacer2, new GridConstraints(2, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("productpanel.freight"));
        jPanel3.add(jLabel11, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iFreight = new SSCurrencyTextField();
        jPanel3.add(this.iFreight, new GridConstraints(5, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iUnitprice = new SSCurrencyTextField();
        jPanel3.add(this.iUnitprice, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iWeightUnit = new JLabel();
        this.iWeightUnit.setText("Label");
        jPanel3.add(this.iWeightUnit, new GridConstraints(3, 6, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iVolumeUnit = new JLabel();
        this.iVolumeUnit.setText("Label");
        jPanel3.add(this.iVolumeUnit, new GridConstraints(4, 6, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iUnit = new SSEditableTableComboBox<>();
        jPanel3.add(this.iUnit, new GridConstraints(2, 5, 1, 1, 4, 0, 7, 3,
                null, new Dimension(120, -1), null));
        this.iTax = new SSTableComboBox<>();
        jPanel3.add(this.iTax, new GridConstraints(3, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(120, -1), null));
        Spacer spacer3 = new Spacer();
        jPanel2.add(spacer3, new GridConstraints(4, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(2, 4, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("productpanel.sellingaccount"));
        jPanel4.add(jLabel12, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(100, -1), null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("productpanel.purchaseaccount"));
        jPanel4.add(jLabel13, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSellingAccountDescription = new JTextField();
        this.iSellingAccountDescription.setEditable(false);
        jPanel4.add(this.iSellingAccountDescription, new GridConstraints(0, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(228, -1), null));
        this.iPurchaseAccountDescription = new JTextField();
        this.iPurchaseAccountDescription.setEditable(false);
        jPanel4.add(this.iPurchaseAccountDescription, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(228, -1), null));
        Spacer spacer4 = new Spacer();
        jPanel4.add(spacer4, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iSellingAccount = new SSTableComboBox<>();
        jPanel4.add(this.iSellingAccount, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iPurchaseAccount = new SSTableComboBox<>();
        jPanel4.add(this.iPurchaseAccount, new GridConstraints(1, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel2.add(jPanel5, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iExpired = new JCheckBox();
        SwingText.setButton(this.iExpired, SSBundle.getBundle().getString("productpanel.expired"));
        jPanel5.add(this.iExpired, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iStockGoods = new JCheckBox();
        SwingText.setButton(this.iStockGoods, SSBundle.getBundle().getString("productpanel.stockgoods"));
        jPanel5.add(this.iStockGoods, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(2, 4, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel2.add(jPanel6, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel6.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel14 = new JLabel();
        jLabel14.setText("Projekt:");
        jPanel6.add(jLabel14, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(100, -1), null));
        JLabel jLabel15 = new JLabel();
        jLabel15.setText("Resultatenhet:");
        jPanel6.add(jLabel15, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iProjectDescription = new JTextField();
        this.iProjectDescription.setEditable(false);
        jPanel6.add(this.iProjectDescription, new GridConstraints(0, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(228, -1), null));
        this.iResultUnitDescription = new JTextField();
        this.iResultUnitDescription.setEditable(false);
        jPanel6.add(this.iResultUnitDescription, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(228, -1), null));
        Spacer spacer5 = new Spacer();
        jPanel6.add(spacer5, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iProject = new SSTableComboBox<>();
        jPanel6.add(this.iProject, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iResultUnit = new SSTableComboBox<>();
        jPanel6.add(this.iResultUnit, new GridConstraints(1, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("productpanel.panel.2"), null, jPanel7, null);
        Spacer spacer6 = new Spacer();
        jPanel7.add(spacer6, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel7.add(spacer7, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel7.add(jPanel8, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("productpanel.orderpoint"));
        jPanel8.add(jLabel16, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("productpanel.warehouselocation"));
        jPanel8.add(jLabel17, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(100, -1), null));
        this.iWarehouseLocation = new JTextField();
        jPanel8.add(this.iWarehouseLocation, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iOrderpoint = new SSIntegerTextField();
        this.iOrderpoint.setHorizontalAlignment(2);
        jPanel8.add(this.iOrderpoint, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        this.iOrdercount = new SSIntegerTextField();
        this.iOrdercount.setHorizontalAlignment(2);
        jPanel8.add(this.iOrdercount, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel18 = new JLabel();
        SwingText.setLabel(jLabel18, SSBundle.getBundle().getString("productpanel.ordercount"));
        jPanel8.add(jLabel18, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iStockPrice = new SSBigDecimalTextField();
        jPanel8.add(this.iStockPrice, new GridConstraints(3, 1, 1, 1, 0, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel19 = new JLabel();
        jLabel19.setText("Lagerpris:");
        jPanel8.add(jLabel19, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel7.add(jPanel9, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel9.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel20 = new JLabel();
        SwingText.setLabel(jLabel20, SSBundle.getBundle().getString("productpanel.supplierproductnr"));
        jPanel9.add(jLabel20, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSupplierProductNr = new JTextField();
        jPanel9.add(this.iSupplierProductNr, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel21 = new JLabel();
        SwingText.setLabel(jLabel21, SSBundle.getBundle().getString("productpanel.mainsupplier"));
        jPanel9.add(jLabel21, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(100, -1), null));
        this.iSupplier = new SSTableComboBox<>();
        jPanel9.add(this.iSupplier, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(150, -1), null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("productpanel.panel.3"), null, jPanel10, null);
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(2, 1, new Insets(4, 4, 4, 4), -1, -1, true, false));
        jPanel10.add(jPanel11, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel11.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iDescriptions = new SSLocalizedTextField();
        jPanel11.add(this.iDescriptions, new GridConstraints(1, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        JLabel jLabel22 = new JLabel();
        SwingText.setLabel(jLabel22, SSBundle.getBundle().getString("productframe.descriptions"));
        jPanel11.add(jLabel22, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer8 = new Spacer();
        jPanel10.add(spacer8, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        Spacer spacer9 = new Spacer();
        jPanel10.add(spacer9, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel12 = new JPanel();
        jPanel12.setLayout(new GridLayoutManager(5, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        jPanel10.add(jPanel12, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel12.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel23 = new JLabel();
        SwingText.setLabel(jLabel23, SSBundle.getBundle().getString("productframe.inprice"));
        jPanel12.add(jLabel23, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel24 = new JLabel();
        SwingText.setLabel(jLabel24, SSBundle.getBundle().getString("productframe.contribution"));
        jPanel12.add(jLabel24, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel25 = new JLabel();
        SwingText.setLabel(jLabel25, SSBundle.getBundle().getString("productframe.contributionrate"));
        jPanel12.add(jLabel25, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel26 = new JLabel();
        jLabel26.setText("%");
        jPanel12.add(jLabel26, new GridConstraints(3, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel27 = new JLabel();
        SwingText.setLabel(jLabel27, SSBundle.getBundle().getString("productframe.contributioncalculation"));
        jPanel12.add(jLabel27, new GridConstraints(0, 0, 1, 2, 8, 0, 0, 0,
                null, null, null));
        this.iInprice = new SSCurrencyTextField();
        this.iInprice.setEditable(false);
        jPanel12.add(this.iInprice, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iContribution = new SSCurrencyTextField();
        this.iContribution.setEditable(false);
        jPanel12.add(this.iContribution, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iUpdateContributionButton = new SSButton();
        this.iUpdateContributionButton.setIconName("ICON_REFRESH16");
        jPanel12.add(this.iUpdateContributionButton, new GridConstraints(1, 2, 1, 1, 4, 0, 3, 3,
                new Dimension(22, 22), new Dimension(22, 22), new Dimension(22, 22)));
        this.iContributionRate = new SSBigDecimalTextField();
        this.iContributionRate.setEditable(false);
        jPanel12.add(this.iContributionRate, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JPanel jPanel13 = new JPanel();
        jPanel13.setLayout(new GridLayoutManager(2, 1, new Insets(8, 8, 8, 8), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("productpanel.panel.4"), null, jPanel13, null);
        JPanel jPanel14 = new JPanel();
        jPanel14.setLayout(new GridLayoutManager(2, 1, new Insets(4, 4, 4, 0), -1, -1, false, false));
        jPanel13.add(jPanel14, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel14.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel14.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iParcel = new SSTable();
        this.iParcel.setFocusTraversalPolicyProvider(true);
        jScrollPane.setViewportView(this.iParcel);
        JPanel jPanel15 = new JPanel();
        jPanel15.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel14.add(jPanel15, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        Spacer spacer10 = new Spacer();
        jPanel15.add(spacer10, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDeleteParcelButton = new JButton();
        SwingText.setButton(this.iDeleteParcelButton, SSBundle.getBundle().getString("productpanel.deleteparcel"));
        jPanel15.add(this.iDeleteParcelButton, new GridConstraints(0, 1, 1, 1, 0, 1, 3, 0,
                null, null, null));
    }
}
