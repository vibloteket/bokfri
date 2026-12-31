package se.swedsoft.bookkeeping.gui.customer.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.util.SSButtonGroup;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryWayTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSPaymentTermTableModel;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * User: Andreas Lago
 * Date: 2006-mar-22
 * Time: 16:36:34
 */
public class SSCustomerPanel {

    private SSCustomer iCustomer;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSBigDecimalTextField iDiscount;
    private JCheckBox iEuSaleCommodity;
    private JTextField iYourContactPerson;
    private JTextField iOurContactPerson;
    private JTextField iOrginisationNumber;
    private JTextField iEMail;
    private JTextField iTelefax;
    private JTextField iPhone;
    private JTextField iPhone2;
    private JTextField iName;
    private JTextField iCustomerNr;
    private JCheckBox iVatFreeSale;
    private JCheckBox iEuSaleYhirdPartCommodity;
    private SSAdressPanel iInvoiceAddress;
    private SSAdressPanel iDeliveryAddress;
    private SSBigDecimalTextField iCreditLimit;
    private JTextField iVATNumber;
    private JTextField iBankAccountNumber;
    private JTextField iPlusAccountNumber;

    private SSEditableTableComboBox<SSDeliveryWay > iDeliveryWay;
    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;
    private SSEditableTableComboBox<SSPaymentTerm > iPaymentTerm;
    private SSEditableTableComboBox<SSCurrency    > iInvoiceCurrency;

    private JCheckBox iUseInvoiceForDelivery;

    private JLabel iCreditLimitCurrency;

    private SSInputVerifier iInputVerifier;
    private JCheckBox iHideUnitPrice;
    private JTextPane iComment;

    public SSCustomerPanel(final SSDialog iOwner, boolean iEdit) {
        initializeUi();
        iCustomerNr.setEnabled(!iEdit);

        iUseInvoiceForDelivery.addActionListener(e -> {

                iDeliveryAddress.setEnabled(!iUseInvoiceForDelivery.isSelected());

                SwingUtilities.invokeLater(() -> {

                        if (!iUseInvoiceForDelivery.isSelected()) {
                            iDeliveryAddress.setFocus();
                        } else {
                            iInvoiceAddress.setFocus();
                        }

                    });

            });

        iInvoiceCurrency.getComboBox().setModel(SSCurrencyTableModel.getDropDownModel());
        iInvoiceCurrency.getComboBox().setSearchColumns(0);
        iInvoiceCurrency.setEditingFactory(SSCurrencyTableModel.getEditingFactory(iOwner));

        iDeliveryWay.getComboBox().setModel(SSDeliveryWayTableModel.getDropDownModel());
        iDeliveryWay.getComboBox().setSearchColumns(0);
        iDeliveryWay.setEditingFactory(SSDeliveryWayTableModel.getEditingFactory(iOwner));

        iDeliveryTerm.getComboBox().setModel(SSDeliveryTermTableModel.getDropDownModel());
        iDeliveryTerm.getComboBox().setSearchColumns(0);
        iDeliveryTerm.setEditingFactory(SSDeliveryTermTableModel.getEditingFactory(iOwner));

        iPaymentTerm.getComboBox().setModel(SSPaymentTermTableModel.getDropDownModel());
        iPaymentTerm.getComboBox().setSearchColumns(0);
        iPaymentTerm.setEditingFactory(SSPaymentTermTableModel.getEditingFactory(iOwner));

        SSCurrency iCurrency = SSDB.getInstance().getCurrentCompany().getCurrency();

        iCreditLimitCurrency.setText(iCurrency == null ? "" : iCurrency.getName());

        SSButtonGroup iGroup = new SSButtonGroup(true);

        iGroup.add(iEuSaleCommodity);
        iGroup.add(iEuSaleYhirdPartCommodity);

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iCustomerNr);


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
        return SSValidationDialog.showIfInvalid(iPanel, "Kunden", java.util.List.of("Kundnummer saknas."));
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * @return
     */
    public SSCustomer getCustomer() {
        // Kund nr:
        iCustomer.setNumber(iCustomerNr.getText());
        // Namn
        iCustomer.setName(iName.getText());
        // E-post
        iCustomer.setEMail(iEMail.getText());
        // Telefon
        iCustomer.setPhone1(iPhone.getText());
        // Telefon 2
        iCustomer.setPhone2(iPhone2.getText());
        // Fax
        iCustomer.setTelefax(iTelefax.getText());
        // Orginisationsnummer
        iCustomer.setRegistrationNumber(iOrginisationNumber.getText());
        // Vår kontaktperson:
        iCustomer.setOurContactPerson(iOurContactPerson.getText());
        // Er kontaktperson:
        iCustomer.setYourContactPerson(iYourContactPerson.getText());

        // VAT nr:
        iCustomer.setVATNumber(iVATNumber.getText());
        // Bankgiro nummer:
        iCustomer.setBankgiro(iBankAccountNumber.getText());
        // Plusgiro nummer:
        iCustomer.setPlusgiro(iPlusAccountNumber.getText());

        /* // Kontonummer:
         iCustomer.setAccountNumber(iAccountNumber.getText());
         // Clearingnummer:
         iCustomer.setClearingNumber(iClearingNumber.getText());*/
        // EU-försäljning varor
        iCustomer.setEuSaleCommodity(iEuSaleCommodity.isSelected());
        // EU-försäljning trepart varor
        iCustomer.setEuSaleYhirdPartCommodity(iEuSaleYhirdPartCommodity.isSelected());
        // Momsfri försäljning
        iCustomer.setTaxFree(iVatFreeSale.isSelected());
        // Göm enhetspris på följesedel
        iCustomer.setHideUnitprice(iHideUnitPrice.isSelected());

        // Fakureringsvaluta
        iCustomer.setInvoiceCurrency(iInvoiceCurrency.getSelected());
        // Betalningsvilkor
        iCustomer.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iCustomer.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iCustomer.setDeliveryWay(iDeliveryWay.getSelected());

        // Kreditgräns
        iCustomer.setCreditLimit(iCreditLimit.getValue());
        // Rabatt
        iCustomer.setDiscount(iDiscount.getValue());

        // Fakturaadress
        iCustomer.setInvoiceAddress(iInvoiceAddress.getAddress());

        if (iUseInvoiceForDelivery.isSelected()) {
            // Leveransadress
            iCustomer.setDeliveryAddress(iInvoiceAddress.getAddressCloned());
        } else {
            // Leveransadress
            iCustomer.setDeliveryAddress(iDeliveryAddress.getAddress());
        }

        iCustomer.setComment(iComment.getText());

        if (iCustomer.getDeliveryAddress().getName() == null
                || iCustomer.getDeliveryAddress().getName().length() == 0) {
            iCustomer.getDeliveryAddress().setName(iCustomer.getName());
        }
        if (iCustomer.getInvoiceAddress().getName() == null
                || iCustomer.getInvoiceAddress().getName().length() == 0) {
            iCustomer.getInvoiceAddress().setName(iCustomer.getName());
        }

        return iCustomer;
    }

    /**
     * @param iCustomer
     */
    public void setCustomer(SSCustomer iCustomer) {
        // Kund nr:
        iCustomerNr.setText(iCustomer.getNumber());
        // Namn
        iName.setText(iCustomer.getName());
        // E-post
        iEMail.setText(iCustomer.getEMail());
        // Telefon
        iPhone.setText(iCustomer.getPhone1());
        // Telefon 2
        iPhone2.setText(iCustomer.getPhone2());
        // Fax
        iTelefax.setText(iCustomer.getTelefax());
        // Orginisationsnummer
        iOrginisationNumber.setText(iCustomer.getRegistrationNumber());
        // Vår kontaktperson:
        iOurContactPerson.setText(iCustomer.getOurContactPerson());
        // Er kontaktperson:
        iYourContactPerson.setText(iCustomer.getYourContactPerson());

        // VAT nr:
        iVATNumber.setText(iCustomer.getVATNumber());
        // Bankgiro nummer:
        iBankAccountNumber.setText(iCustomer.getBankgiro());
        // Plusgiro nummer:
        iPlusAccountNumber.setText(iCustomer.getPlusgiro());

        /* // Clearingnummer:
         iClearingNumber.setText(iCustomer.getClearingNumber());
         // Kontonummer:
         iAccountNumber.setText(iCustomer.getAccountNumber());*/
        // EU-försäljning varor
        iEuSaleCommodity.setSelected(iCustomer.getEuSaleCommodity());
        // EU-försäljning trepart varor
        iEuSaleYhirdPartCommodity.setSelected(iCustomer.getEuSaleYhirdPartCommodity());
        // Momsfri försäljning
        iVatFreeSale.setSelected(iCustomer.getTaxFree());
        // Göm enhetspris på följesedel
        iHideUnitPrice.setSelected(iCustomer.getHideUnitprice());
        // Fakureringsvaluta
        iInvoiceCurrency.setSelected(iCustomer.getInvoiceCurrency());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iCustomer.getPaymentTerm());
        // Leveransvilkor
        iDeliveryTerm.setSelected(iCustomer.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iCustomer.getDeliveryWay());

        // Kreditgräns
        iCreditLimit.setValue(iCustomer.getCreditLimit());
        // Rabatt
        iDiscount.setValue(iCustomer.getDiscount());

        // Fakturaadress
        iInvoiceAddress.setAdress(iCustomer.getInvoiceAddress());
        // Leveransadress
        iDeliveryAddress.setAdress(iCustomer.getDeliveryAddress());

        iUseInvoiceForDelivery.setSelected(
                iCustomer.getDeliveryAddress().equals(iCustomer.getInvoiceAddress()));

        iDeliveryAddress.setEnabled(!iUseInvoiceForDelivery.isSelected());

        iComment.setText(iCustomer.getComment());

        this.iCustomer = iCustomer;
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

    public void setEditPanel(boolean iEdit) {
        iCustomerNr.setEditable(!iEdit);
    }

    public void addKeyListeners() {
        SwingUtilities.invokeLater(() -> {

                if (iCustomerNr.isEnabled()) {
                    iCustomerNr.requestFocusInWindow();
                } else {
                    iName.requestFocusInWindow();
                }

            });

        iCustomerNr.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iName.requestFocusInWindow());
                }
            }
        });

        iName.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iEMail.requestFocusInWindow());
                }
            }
        });

        iEMail.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOrginisationNumber.requestFocusInWindow());
                }
            }
        });

        iOrginisationNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iVATNumber.requestFocusInWindow());
                }
            }
        });

        iVATNumber.addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iTelefax.requestFocusInWindow());
                }
            }
        });

        iTelefax.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPhone.requestFocusInWindow());
                }
            }
        });

        iPhone.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPhone2.requestFocusInWindow());
                }
            }
        });

        iPhone2.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iEuSaleCommodity.requestFocusInWindow());
                }
            }
        });

        iEuSaleCommodity.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iEuSaleYhirdPartCommodity.requestFocusInWindow());
                }
            }
        });

        iEuSaleYhirdPartCommodity.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iVatFreeSale.requestFocusInWindow());
                }
            }
        });

        iVatFreeSale.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iHideUnitPrice.requestFocusInWindow());
                }
            }
        });

        iHideUnitPrice.addKeyListener(new KeyAdapter() {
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

        iInvoiceCurrency.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iCreditLimit.requestFocusInWindow());
                }
            }
        });

        iCreditLimit.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDiscount.requestFocusInWindow());
                }
            }
        });

        iDiscount.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iBankAccountNumber.requestFocusInWindow());
                }
            }
        });

        iBankAccountNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPlusAccountNumber.requestFocusInWindow());
                }
            }
        });

        iPlusAccountNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iComment.requestFocusInWindow());
                }
            }
        });

        iInvoiceAddress.addKeyListeners();
        iDeliveryAddress.addKeyListeners();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.customer.panel.SSCustomerPanel");
        sb.append("{iBankAccountNumber=").append(iBankAccountNumber);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iComment=").append(iComment);
        sb.append(", iCreditLimit=").append(iCreditLimit);
        sb.append(", iCreditLimitCurrency=").append(iCreditLimitCurrency);
        sb.append(", iCustomer=").append(iCustomer);
        sb.append(", iCustomerNr=").append(iCustomerNr);
        sb.append(", iDeliveryAddress=").append(iDeliveryAddress);
        sb.append(", iDeliveryTerm=").append(iDeliveryTerm);
        sb.append(", iDeliveryWay=").append(iDeliveryWay);
        sb.append(", iDiscount=").append(iDiscount);
        sb.append(", iEMail=").append(iEMail);
        sb.append(", iEuSaleCommodity=").append(iEuSaleCommodity);
        sb.append(", iEuSaleYhirdPartCommodity=").append(iEuSaleYhirdPartCommodity);
        sb.append(", iHideUnitPrice=").append(iHideUnitPrice);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iInvoiceAddress=").append(iInvoiceAddress);
        sb.append(", iInvoiceCurrency=").append(iInvoiceCurrency);
        sb.append(", iName=").append(iName);
        sb.append(", iOrginisationNumber=").append(iOrginisationNumber);
        sb.append(", iOurContactPerson=").append(iOurContactPerson);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iPhone=").append(iPhone);
        sb.append(", iPhone2=").append(iPhone2);
        sb.append(", iPlusAccountNumber=").append(iPlusAccountNumber);
        sb.append(", iTelefax=").append(iTelefax);
        sb.append(", iUseInvoiceForDelivery=").append(iUseInvoiceForDelivery);
        sb.append(", iVatFreeSale=").append(iVatFreeSale);
        sb.append(", iVATNumber=").append(iVATNumber);
        sb.append(", iYourContactPerson=").append(iYourContactPerson);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JTabbedPane jTabbedPane = new JTabbedPane();
        ((Component)jTabbedPane).setEnabled(true);
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), 4, 4, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("customerframe.panel.1"), null, jPanel2, null);
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer2 = new Spacer();
        jPanel2.add(spacer2, new GridConstraints(3, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(7, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iCustomerNr = new JTextField();
        this.iCustomerNr.setText("A-122145");
        jPanel3.add(this.iCustomerNr, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(120, -1), null));
        this.iName = new JTextField();
        this.iName.setText("Bokfri");
        jPanel3.add(this.iName, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(300, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("customerframe.name"));
        jPanel3.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("customerframe.customernr"));
        jPanel3.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("customerframe.yourcontact"));
        jPanel3.add(jLabel4, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("customerframe.ourcontact"));
        jPanel3.add(jLabel5, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("customerframe.vatnr"));
        jPanel3.add(jLabel6, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("customerframe.organisationnumber"));
        jPanel3.add(jLabel7, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iYourContactPerson = new JTextField();
        this.iYourContactPerson.setText("Bokfri");
        jPanel3.add(this.iYourContactPerson, new GridConstraints(6, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iOurContactPerson = new JTextField();
        this.iOurContactPerson.setText("Bokfri");
        jPanel3.add(this.iOurContactPerson, new GridConstraints(5, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iVATNumber = new JTextField();
        this.iVATNumber.setText("999999-9999");
        jPanel3.add(this.iVATNumber, new GridConstraints(4, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iOrginisationNumber = new JTextField();
        this.iOrginisationNumber.setText("999999-9999");
        jPanel3.add(this.iOrginisationNumber, new GridConstraints(3, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("customerframe.email"));
        jPanel3.add(jLabel8, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(60, -1), null, null));
        this.iEMail = new JTextField();
        this.iEMail.setInheritsPopupMenu(false);
        this.iEMail.setText("aa@bb.com");
        jPanel3.add(this.iEMail, new GridConstraints(2, 1, 1, 1, 4, 1, 6, 0,
                null, new Dimension(300, -1), null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("customerframe.telefax"));
        jPanel4.add(jLabel9, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("customerframe.phone"));
        jPanel4.add(jLabel10, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("customerframe.phone2"));
        jPanel4.add(jLabel11, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTelefax = new JTextField();
        this.iTelefax.setInheritsPopupMenu(false);
        this.iTelefax.setText("035-18 77 46");
        jPanel4.add(this.iTelefax, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iPhone = new JTextField();
        this.iPhone.setInheritsPopupMenu(false);
        this.iPhone.setText("035-18 77 46");
        jPanel4.add(this.iPhone, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iPhone2 = new JTextField();
        this.iPhone2.setInheritsPopupMenu(false);
        this.iPhone2.setText("035-18 77 46");
        jPanel4.add(this.iPhone2, new GridConstraints(2, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(4, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel2.add(jPanel5, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iEuSaleCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleCommodity, SSBundle.getBundle().getString("customerframe.eusalecommodity"));
        jPanel5.add(this.iEuSaleCommodity, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iEuSaleYhirdPartCommodity = new JCheckBox();
        SwingText.setButton(this.iEuSaleYhirdPartCommodity, SSBundle.getBundle().getString("customerframe.eusalethirdpartcommodity"));
        jPanel5.add(this.iEuSaleYhirdPartCommodity, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iVatFreeSale = new JCheckBox();
        SwingText.setButton(this.iVatFreeSale, SSBundle.getBundle().getString("customerframe.vatfreesale"));
        jPanel5.add(this.iVatFreeSale, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iHideUnitPrice = new JCheckBox();
        this.iHideUnitPrice.setText("D\u00f6lj enhetspris p\u00e5 f\u00f6ljesedel");
        jPanel5.add(this.iHideUnitPrice, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("customerframe.panel.2"), null, jPanel6, null);
        Spacer spacer3 = new Spacer();
        jPanel6.add(spacer3, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel6.add(jPanel7, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(6, 3, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel7.add(jPanel8, new GridConstraints(0, 0, 1, 1, 8, 3, 3, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("customerframe.invoicecurrency"));
        jPanel8.add(jLabel12, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        this.iInvoiceCurrency = new SSEditableTableComboBox<>();
        jPanel8.add(this.iInvoiceCurrency, new GridConstraints(0, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("customerframe.paymentterm"));
        jPanel8.add(jLabel13, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        jPanel8.add(this.iPaymentTerm, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("customerframe.deliveryterm"));
        jPanel8.add(jLabel14, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel8.add(this.iDeliveryTerm, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("customerframe.delivaryway"));
        jPanel8.add(jLabel15, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel8.add(this.iDeliveryWay, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("customerframe.creditlimit"));
        jPanel8.add(jLabel16, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCreditLimit = new SSBigDecimalTextField();
        this.iCreditLimit.setText("2.223.245,50");
        jPanel8.add(this.iCreditLimit, new GridConstraints(4, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("customerframe.discount"));
        jPanel8.add(jLabel17, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDiscount = new SSBigDecimalTextField();
        this.iDiscount.setInheritsPopupMenu(false);
        this.iDiscount.setText("25.00");
        jPanel8.add(this.iDiscount, new GridConstraints(5, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel18 = new JLabel();
        jLabel18.setText("%");
        jPanel8.add(jLabel18, new GridConstraints(5, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCreditLimitCurrency = new JLabel();
        this.iCreditLimitCurrency.setText("Label");
        jPanel8.add(this.iCreditLimitCurrency, new GridConstraints(4, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel7.add(jPanel9, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        jPanel9.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel19 = new JLabel();
        SwingText.setLabel(jLabel19, SSBundle.getBundle().getString("customerframe.bankaccount"));
        jPanel9.add(jLabel19, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel20 = new JLabel();
        SwingText.setLabel(jLabel20, SSBundle.getBundle().getString("customerframe.plusaccount"));
        jPanel9.add(jLabel20, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBankAccountNumber = new JTextField();
        this.iBankAccountNumber.setText("999999-9999");
        jPanel9.add(this.iBankAccountNumber, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iPlusAccountNumber = new JTextField();
        this.iPlusAccountNumber.setText("999999-9999");
        jPanel9.add(this.iPlusAccountNumber, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel6.add(jPanel10, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel10.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel21 = new JLabel();
        jLabel21.setText("Kommentar:");
        jPanel10.add(jLabel21, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel10.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 0, 0,
                null, new Dimension(150, 100), null));
        this.iComment = new JTextPane();
        jScrollPane.setViewportView(this.iComment);
        Spacer spacer4 = new Spacer();
        jPanel6.add(spacer4, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("customerframe.panel.3"), null, jPanel11, null);
        Spacer spacer5 = new Spacer();
        jPanel11.add(spacer5, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer6 = new Spacer();
        jPanel11.add(spacer6, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel12 = new JPanel();
        jPanel12.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), 4, 1, false, false));
        jPanel11.add(jPanel12, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel12.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), "", 0, 0, null, null));
        this.iInvoiceAddress = new SSAdressPanel();
        ((Component)this.iInvoiceAddress).setEnabled(true);
        this.iInvoiceAddress.setTitle(SSBundle.getBundle().getString("customerframe.invoiceadress"));
        jPanel12.add(this.iInvoiceAddress, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        JPanel jPanel13 = new JPanel();
        jPanel13.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), 0, 0, false, false));
        ((Component)jPanel13).setEnabled(false);
        jPanel11.add(jPanel13, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel13.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), "", 0, 0, null, null));
        this.iDeliveryAddress = new SSAdressPanel();
        ((Component)this.iDeliveryAddress).setEnabled(false);
        this.iDeliveryAddress.setTitle(SSBundle.getBundle().getString("companypanel.deliveryadress"));
        jPanel13.add(this.iDeliveryAddress, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iUseInvoiceForDelivery = new JCheckBox();
        ((Component)this.iUseInvoiceForDelivery).setEnabled(true);
        this.iUseInvoiceForDelivery.setSelected(true);
        SwingText.setButton(this.iUseInvoiceForDelivery, SSBundle.getBundle().getString("customerframe.useinvoiceasdelivery"));
        jPanel11.add(this.iUseInvoiceForDelivery, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
