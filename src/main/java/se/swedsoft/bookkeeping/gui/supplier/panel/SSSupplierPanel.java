package se.swedsoft.bookkeeping.gui.supplier.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.components.SSIntegerTextField;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryWayTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSPaymentTermTableModel;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * User: Andreas Lago
 * Date: 2006-mar-24
 * Time: 10:00:21
 */
public class SSSupplierPanel {

    private SSSupplier iSupplier;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JTextField iHomepage;
    private JTextField iOurContact;
    private JTextField iYourContact;
    private JTextField iRegistrationNumber;
    private JTextField iEmail;
    private JTextField iTeleFax;
    private JTextField iPhone;
    private JTextField iPhone2;
    private JTextField iName;
    private JTextField iSupplierNr;
    private SSAdressPanel iAddress;

    private SSEditableTableComboBox<SSDeliveryWay > iDeliveryWay;
    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;
    private SSEditableTableComboBox<SSPaymentTerm > iPaymentTerm;
    private SSEditableTableComboBox<SSCurrency    > iCurrency;

    private JTextField iOurCustomerNr;

    private JTextField iPlusGiroNumber;

    private JTextField iBankGiroNumber;

    private SSIntegerTextField iOutpaymentNumber;

    private SSInputVerifier iInputVerifier;

    private JTextPane iComment;

    /**
     *
     * @param iOwner
     * @param iEdit
     */
    public SSSupplierPanel(final SSDialog iOwner, boolean iEdit) {

        initializeUi();
        iSupplierNr.setEnabled(!iEdit);

        iCurrency.getComboBox().setModel(SSCurrencyTableModel.getDropDownModel());
        iCurrency.getComboBox().setSearchColumns();
        iCurrency.setEditingFactory(SSCurrencyTableModel.getEditingFactory(iOwner));

        iDeliveryWay.getComboBox().setModel(SSDeliveryWayTableModel.getDropDownModel());
        iDeliveryWay.getComboBox().setSearchColumns();
        iDeliveryWay.setEditingFactory(SSDeliveryWayTableModel.getEditingFactory(iOwner));

        iDeliveryTerm.getComboBox().setModel(SSDeliveryTermTableModel.getDropDownModel());
        iDeliveryTerm.getComboBox().setSearchColumns();
        iDeliveryTerm.setEditingFactory(SSDeliveryTermTableModel.getEditingFactory(iOwner));

        iPaymentTerm.getComboBox().setModel(SSPaymentTermTableModel.getDropDownModel());
        iPaymentTerm.getComboBox().setSearchColumns();
        iPaymentTerm.setEditingFactory(SSPaymentTermTableModel.getEditingFactory(iOwner));

        iInputVerifier = new SSInputVerifier();

        iInputVerifier.add(iSupplierNr);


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
        return SSValidationDialog.showIfInvalid(iPanel, "Leverantören", java.util.List.of("Leverantörsnummer saknas."));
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
    public SSSupplier getSupplier() {
        // Leverantörsnummer
        iSupplier.setNumber(iSupplierNr.getText());
        // Namn
        iSupplier.setName(iName.getText());
        // Telefon
        iSupplier.setPhone1(iPhone.getText());
        // Telefon 2
        iSupplier.setPhone2(iPhone2.getText());
        // Fax nummer
        iSupplier.setTelefax(iTeleFax.getText());
        // E-Post
        iSupplier.setEMail(iEmail.getText());
        // Hemsida
        iSupplier.setHomepage(iHomepage.getText());
        // Orginisationsnummer
        iSupplier.setRegistrationNumber(iRegistrationNumber.getText());
        // Er kontaktperson
        iSupplier.setYourContact(iYourContact.getText());
        // Vår kontaktperson
        iSupplier.setOurContact(iOurContact.getText());
        // Vårt kund nummer
        iSupplier.setOurCustomerNr(iOurCustomerNr.getText());
        // Bankgiro nummer:
        iSupplier.setBankGiro(iBankGiroNumber.getText());
        // Plusgiro nummer:
        iSupplier.setPlusGiro(iPlusGiroNumber.getText());
        // Utbetalningsnummer
        iSupplier.setOutpaymentNumber(iOutpaymentNumber.getValue());
        // Valuta
        iSupplier.setCurrency(iCurrency.getSelected());
        // Betalningsvilkor
        iSupplier.setPaymentTerm(iPaymentTerm.getSelected());
        // Leveransvilkor
        iSupplier.setDeliveryTerm(iDeliveryTerm.getSelected());
        // Leveranssätt
        iSupplier.setDeliveryWay(iDeliveryWay.getSelected());
        // Address
        iSupplier.setAddress(iAddress.getAddress());

        iSupplier.setComment(iComment.getText());

        if (iSupplier.getAddress().getName() == null
                || iSupplier.getAddress().getName().length() == 0) {
            iSupplier.getAddress().setName(iSupplier.getName());
        }

        return iSupplier;

    }

    /**
     * @param iSupplier
     * @param newSupplier
     */
    public void setSupplier(SSSupplier iSupplier, boolean newSupplier) {
        this.iSupplier = iSupplier;

        // Leverantörsnummer
        iSupplierNr.setText(iSupplier.getNumber());
        // Namn
        iName.setText(iSupplier.getName());
        // Telefon
        iPhone.setText(iSupplier.getPhone1());
        // Telefon 2
        iPhone2.setText(iSupplier.getPhone2());
        // Fax nummer
        iTeleFax.setText(iSupplier.getTelefax());
        // E-Post
        iEmail.setText(iSupplier.getEMail());
        // Hemsida
        iHomepage.setText(iSupplier.getHomepage());
        // Orginisationsnummer
        iRegistrationNumber.setText(iSupplier.getRegistrationNumber());
        // Er kontaktperson
        iYourContact.setText(iSupplier.getYourContact());
        // Vår kontaktperson
        iOurContact.setText(iSupplier.getOurContact());
        // Vårt kund nummer
        iOurCustomerNr.setText(iSupplier.getOurCustomerNr());
        // Bankgiro nummer:
        iBankGiroNumber.setText(iSupplier.getBankgiro());
        // Plusgiro nummer:
        iPlusGiroNumber.setText(iSupplier.getPlusgiro());
        // Utbetalningsnummer
        if (newSupplier) {
            iOutpaymentNumber.setValue(null);
        } else {
            iOutpaymentNumber.setValue(iSupplier.getOutpaymentNumber());
        }
        // Valuta
        iCurrency.setSelected(iSupplier.getCurrency());
        // Betalningsvilkor
        iPaymentTerm.setSelected(iSupplier.getPaymentTerm());
        // Leveransvilkor
        iDeliveryTerm.setSelected(iSupplier.getDeliveryTerm());
        // Leveranssätt
        iDeliveryWay.setSelected(iSupplier.getDeliveryWay());
        // Address
        iAddress.setAdress(iSupplier.getAddress());

        iComment.setText(iSupplier.getComment());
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
        iSupplierNr.setEditable(!iEdit);
    }

    public void addKeyListeners() {
        SwingUtilities.invokeLater(() -> {

                if (iSupplierNr.isEnabled()) {
                    iSupplierNr.requestFocusInWindow();
                } else {
                    iName.requestFocusInWindow();
                }

            });

        iSupplierNr.addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iHomepage.requestFocusInWindow());
                }
            }
        });

        iHomepage.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iEmail.requestFocusInWindow());
                }
            }
        });

        iEmail.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iRegistrationNumber.requestFocusInWindow());
                }
            }
        });

        iRegistrationNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOurContact.requestFocusInWindow());
                }
            }
        });

        iOurContact.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iYourContact.requestFocusInWindow());
                }
            }
        });

        iYourContact.addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iTeleFax.requestFocusInWindow());
                }
            }
        });

        iTeleFax.addKeyListener(new KeyAdapter() {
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

        iCurrency.getComboBox().getComponent(0).addKeyListener(new KeyAdapter() {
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
                    SwingUtilities.invokeLater(() -> iOurCustomerNr.requestFocusInWindow());
                }
            }
        });

        iOurCustomerNr.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOutpaymentNumber.requestFocusInWindow());
                }
            }
        });

        iOutpaymentNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iBankGiroNumber.requestFocusInWindow());
                }
            }
        });

        iBankGiroNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iPlusGiroNumber.requestFocusInWindow());
                }
            }
        });

        iPlusGiroNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iComment.requestFocusInWindow());
                }
            }
        });

        iAddress.addKeyListeners();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.supplier.panel.SSSupplierPanel");
        sb.append("{iAddress=").append(iAddress);
        sb.append(", iBankGiroNumber=").append(iBankGiroNumber);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iComment=").append(iComment);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iDeliveryTerm=").append(iDeliveryTerm);
        sb.append(", iDeliveryWay=").append(iDeliveryWay);
        sb.append(", iEmail=").append(iEmail);
        sb.append(", iHomepage=").append(iHomepage);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iName=").append(iName);
        sb.append(", iOurContact=").append(iOurContact);
        sb.append(", iOurCustomerNr=").append(iOurCustomerNr);
        sb.append(", iOutpaymentNumber=").append(iOutpaymentNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPaymentTerm=").append(iPaymentTerm);
        sb.append(", iPhone=").append(iPhone);
        sb.append(", iPhone2=").append(iPhone2);
        sb.append(", iPlusGiroNumber=").append(iPlusGiroNumber);
        sb.append(", iRegistrationNumber=").append(iRegistrationNumber);
        sb.append(", iSupplier=").append(iSupplier);
        sb.append(", iSupplierNr=").append(iSupplierNr);
        sb.append(", iTeleFax=").append(iTeleFax);
        sb.append(", iYourContact=").append(iYourContact);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 4, 4, false, false));
        JTabbedPane jTabbedPane = new JTabbedPane();
        this.iPanel.add(jTabbedPane, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierframe.panel.1"), null, jPanel2, null);
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer2 = new Spacer();
        jPanel2.add(spacer2, new GridConstraints(1, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer3 = new Spacer();
        jPanel2.add(spacer3, new GridConstraints(3, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(7, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iSupplierNr = new JTextField();
        this.iSupplierNr.setText("A-122145");
        jPanel3.add(this.iSupplierNr, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, new Dimension(150, -1), null));
        this.iName = new JTextField();
        this.iName.setText("Bokfri");
        jPanel3.add(this.iName, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(300, -1), null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("supplierframe.name"));
        jPanel3.add(jLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("supplierframe.suppliernr"));
        jPanel3.add(jLabel2, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("supplierframe.yourcontact"));
        jPanel3.add(jLabel3, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iYourContact = new JTextField();
        this.iYourContact.setText("Bokfri");
        jPanel3.add(this.iYourContact, new GridConstraints(6, 1, 1, 1, 8, 0, 2, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("supplierframe.ourcontact"));
        jPanel3.add(jLabel4, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOurContact = new JTextField();
        this.iOurContact.setText("Bokfri");
        jPanel3.add(this.iOurContact, new GridConstraints(5, 1, 1, 1, 8, 0, 2, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("supplierframe.homepage"));
        jPanel3.add(jLabel5, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iHomepage = new JTextField();
        this.iHomepage.setText("http://");
        jPanel3.add(this.iHomepage, new GridConstraints(2, 1, 1, 1, 8, 0, 2, 0,
                null, new Dimension(300, -1), null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("supplierframe.organisationnumber"));
        jPanel3.add(jLabel6, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iRegistrationNumber = new JTextField();
        this.iRegistrationNumber.setText("999999-9999");
        jPanel3.add(this.iRegistrationNumber, new GridConstraints(4, 1, 1, 1, 8, 0, 2, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, 20)));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("supplierframe.email"));
        jPanel3.add(jLabel7, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(60, -1), null, null));
        this.iEmail = new JTextField();
        this.iEmail.setInheritsPopupMenu(false);
        this.iEmail.setText("aa@bb.com");
        jPanel3.add(this.iEmail, new GridConstraints(3, 1, 1, 1, 8, 0, 2, 0,
                null, new Dimension(300, -1), null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel2.add(jPanel4, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("supplierframe.phone"));
        jPanel4.add(jLabel8, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("supplierframe.phone2"));
        jPanel4.add(jLabel9, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("supplierframe.telefax"));
        jPanel4.add(jLabel10, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPhone = new JTextField();
        this.iPhone.setInheritsPopupMenu(false);
        this.iPhone.setText("035-18 77 46");
        jPanel4.add(this.iPhone, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iPhone2 = new JTextField();
        this.iPhone2.setInheritsPopupMenu(false);
        this.iPhone2.setText("035-18 77 46");
        jPanel4.add(this.iPhone2, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iTeleFax = new JTextField();
        this.iTeleFax.setInheritsPopupMenu(false);
        this.iTeleFax.setText("035-18 77 46");
        jPanel4.add(this.iTeleFax, new GridConstraints(2, 1, 1, 1, 8, 0, 6, 0,
                new Dimension(150, -1), new Dimension(150, -1), new Dimension(150, 20)));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierframe.panel.2"), null, jPanel5, null);
        Spacer spacer4 = new Spacer();
        jPanel5.add(spacer4, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(3, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel5.add(jPanel6, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JPanel jPanel7 = new JPanel();
        jPanel7.setLayout(new GridLayoutManager(6, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel6.add(jPanel7, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel7.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("supplierframe.currency"));
        jPanel7.add(jLabel11, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        this.iCurrency = new SSEditableTableComboBox<>();
        jPanel7.add(this.iCurrency, new GridConstraints(0, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("supplierframe.paymentterm"));
        jPanel7.add(jLabel12, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        jPanel7.add(this.iPaymentTerm, new GridConstraints(1, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("supplierframe.deliveryterm"));
        jPanel7.add(jLabel13, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        jPanel7.add(this.iDeliveryTerm, new GridConstraints(2, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("supplierframe.delivaryway"));
        jPanel7.add(jLabel14, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        jPanel7.add(this.iDeliveryWay, new GridConstraints(3, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("supplierframe.ourcustomernr"));
        jPanel7.add(jLabel15, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iOurCustomerNr = new JTextField();
        this.iOurCustomerNr.setText("");
        jPanel7.add(this.iOurCustomerNr, new GridConstraints(4, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iOutpaymentNumber = new SSIntegerTextField();
        this.iOutpaymentNumber.setHorizontalAlignment(2);
        jPanel7.add(this.iOutpaymentNumber, new GridConstraints(5, 1, 1, 1, 8, 0, 7, 3,
                null, new Dimension(150, -1), null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("supplierframe.outpaymentnumber"));
        jPanel7.add(jLabel16, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel8 = new JPanel();
        jPanel8.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), 2, 1, false, false));
        jPanel6.add(jPanel8, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel8.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel17 = new JLabel();
        SwingText.setLabel(jLabel17, SSBundle.getBundle().getString("supplierframe.bankaccount"));
        jPanel8.add(jLabel17, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(120, -1), null));
        JLabel jLabel18 = new JLabel();
        SwingText.setLabel(jLabel18, SSBundle.getBundle().getString("supplierframe.plusaccount"));
        jPanel8.add(jLabel18, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBankGiroNumber = new JTextField();
        this.iBankGiroNumber.setText("999999-9999");
        jPanel8.add(this.iBankGiroNumber, new GridConstraints(0, 1, 1, 1, 4, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iPlusGiroNumber = new JTextField();
        this.iPlusGiroNumber.setText("999999-9999");
        jPanel8.add(this.iPlusGiroNumber, new GridConstraints(1, 1, 1, 1, 4, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JPanel jPanel9 = new JPanel();
        jPanel9.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel6.add(jPanel9, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel9.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel19 = new JLabel();
        jLabel19.setText("Kommentar:");
        jPanel9.add(jLabel19, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel9.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 0, 0,
                null, new Dimension(150, 75), null));
        this.iComment = new JTextPane();
        jScrollPane.setViewportView(this.iComment);
        Spacer spacer5 = new Spacer();
        jPanel5.add(spacer5, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel10 = new JPanel();
        jPanel10.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        jTabbedPane.addTab(SSBundle.getBundle().getString("supplierframe.panel.3"), null, jPanel10, null);
        Spacer spacer6 = new Spacer();
        jPanel10.add(spacer6, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer7 = new Spacer();
        jPanel10.add(spacer7, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel11 = new JPanel();
        jPanel11.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), 0, 0, false, false));
        jPanel10.add(jPanel11, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel11.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iAddress = new SSAdressPanel();
        ((Component)this.iAddress).setEnabled(true);
        this.iAddress.setTitle(SSBundle.getBundle().getString("supplierframe.address"));
        jPanel11.add(this.iAddress, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
