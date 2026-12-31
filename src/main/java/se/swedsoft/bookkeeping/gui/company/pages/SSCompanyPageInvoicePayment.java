package se.swedsoft.bookkeeping.gui.company.pages;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Insets;
import javax.swing.JLabel;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTextField;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.data.common.SSDeliveryTerm;
import se.swedsoft.bookkeeping.data.common.SSDeliveryWay;
import se.swedsoft.bookkeeping.data.common.SSPaymentTerm;
import se.swedsoft.bookkeeping.data.common.SSUnit;
import se.swedsoft.bookkeeping.data.util.SSMailServer;
import se.swedsoft.bookkeeping.gui.company.panel.SSMailServerDialog;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.components.SSCurrencyTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSEditableTableComboBox;
import se.swedsoft.bookkeeping.gui.util.model.SSCurrencyTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSDeliveryWayTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSPaymentTermTableModel;
import se.swedsoft.bookkeeping.gui.util.model.SSUnitTableModel;

/** Existing invoice, delivery, banking, email and payment settings, without changing their meaning. */
public class SSCompanyPageInvoicePayment extends SSCompanyPage {
    private SSNewCompany iCompany;
    private JPanel iPanel;
    private SSCurrencyTextField iDelayintrest;
    private SSCurrencyTextField iReminderfee;
    private SSEditableTableComboBox<SSPaymentTerm> iPaymentTerm;
    private JCheckBox iRoundingOff;
    private SSEditableTableComboBox<SSCurrency> iCurrency;
    private SSEditableTableComboBox<SSDeliveryTerm> iDeliveryTerm;
    private SSEditableTableComboBox<SSDeliveryWay> iDeliveryWay;
    private JTextField iEstimatedDelivery;
    private JTextField iVolumeUnit;
    private JTextField iWeightUnit;
    private SSEditableTableComboBox<SSUnit> iStandardUnit;
    private JTextField iBank;
    private JTextField iBankGiroNumber;
    private JTextField iPlusGiroNumber;
    private JTextField iSwiftCode;
    private JTextField iIBAN;
    private JTextField severField;
    private JButton iEditMailServerButton;
    private SSMailServer iMailServer;

    /** Creates the invoice and payment settings page. */
    public SSCompanyPageInvoicePayment(JDialog dialog) {
        super(dialog);
        initializeUi();
        iPaymentTerm.getComboBox().setModel(SSPaymentTermTableModel.getDropDownModel());
        iPaymentTerm.getComboBox().setSearchColumns(0);
        iPaymentTerm.setEditingFactory(SSPaymentTermTableModel.getEditingFactory(dialog));
        iCurrency.getComboBox().setModel(SSCurrencyTableModel.getDropDownModel());
        iCurrency.getComboBox().setSearchColumns(0);
        iCurrency.setEditingFactory(SSCurrencyTableModel.getEditingFactory(dialog));
        iDeliveryTerm.getComboBox().setModel(SSDeliveryTermTableModel.getDropDownModel());
        iDeliveryTerm.getComboBox().setSearchColumns(0);
        iDeliveryTerm.setEditingFactory(SSDeliveryTermTableModel.getEditingFactory(dialog));
        iDeliveryWay.getComboBox().setModel(SSDeliveryWayTableModel.getDropDownModel());
        iDeliveryWay.getComboBox().setSearchColumns(0);
        iDeliveryWay.setEditingFactory(SSDeliveryWayTableModel.getEditingFactory(dialog));
        iStandardUnit.getComboBox().setModel(SSUnitTableModel.getDropDownModel());
        iStandardUnit.getComboBox().setSearchColumns(0);
        iStandardUnit.setEditingFactory(SSUnitTableModel.getEditingFactory(dialog));
        iEditMailServerButton.addActionListener(event -> {
            var editor = new SSMailServerDialog(iDialog);
            try { setMailServer(editor.showServerQuery(iMailServer)); }
            finally { editor.dispose(); }
        });
        followOnEnter(iDelayintrest,
                iReminderfee,
                iPaymentTerm.getComboBox().getComponent(0),
                iRoundingOff,
                iCurrency.getComboBox().getComponent(0),
                iDeliveryTerm.getComboBox().getComponent(0),
                iDeliveryWay.getComboBox().getComponent(0),
                iEstimatedDelivery,
                iVolumeUnit,
                iWeightUnit,
                iStandardUnit.getComboBox().getComponent(0),
                iBank,
                iBankGiroNumber,
                iPlusGiroNumber,
                iSwiftCode,
                iIBAN, iEditMailServerButton);
    }

    @Override
    public String getName() { return SSBundle.getBundle().getString("companyframe.pages.invoice_payment"); }

    @Override
    public JPanel getPanel() { return iPanel; }

    @Override
    public void setCompany(SSNewCompany company) {
        iCompany = company;
        iDelayintrest.setValue(company.getDelayInterest());
        iReminderfee.setValue(company.getReminderfee());
        iPaymentTerm.setSelected(company.getPaymentTerm());
        iRoundingOff.setSelected(!company.isRoundingOff());
        iCurrency.setSelected(company.getCurrency());
        iDeliveryTerm.setSelected(company.getDeliveryTerm());
        iDeliveryWay.setSelected(company.getDeliveryWay());
        iEstimatedDelivery.setText(company.getEstimatedDelivery());
        iVolumeUnit.setText(company.getVolumeUnit());
        iWeightUnit.setText(company.getWeightUnit());
        iStandardUnit.setSelected(company.getStandardUnit());
        iBank.setText(company.getBank());
        iBankGiroNumber.setText(company.getBankGiroNumber());
        iPlusGiroNumber.setText(company.getPlusGiroNumber());
        iSwiftCode.setText(company.getBIC());
        iIBAN.setText(company.getIBAN());
        setMailServer(company.getMailServer());
    }

    private void setMailServer(SSMailServer server) {
        iMailServer = server;
        severField.setText(server == null ? "" : server.getURI().getHost());
    }

    @Override
    public SSNewCompany getCompany() {
        iCompany.setDelayInterest(iDelayintrest.getValue());
        iCompany.setReminderfee(iReminderfee.getValue());
        iCompany.setPaymentTerm(iPaymentTerm.getSelected());
        iCompany.setRoundingOff(!iRoundingOff.isSelected());
        iCompany.setCurrency(iCurrency.getSelected());
        iCompany.setDeliveryTerm(iDeliveryTerm.getSelected());
        iCompany.setDeliveryWay(iDeliveryWay.getSelected());
        iCompany.setEstimatedDelivery(editedText(iCompany.getEstimatedDelivery(), iEstimatedDelivery));
        iCompany.setVolumeUnit(editedText(iCompany.getVolumeUnit(), iVolumeUnit));
        iCompany.setWeightUnit(editedText(iCompany.getWeightUnit(), iWeightUnit));
        iCompany.setStandardUnit(iStandardUnit.getSelected());
        iCompany.setBank(editedText(iCompany.getBank(), iBank));
        iCompany.setBankGiroNumber(editedText(iCompany.getBankGiroNumber(), iBankGiroNumber));
        iCompany.setPlusGiroNumber(editedText(iCompany.getPlusGiroNumber(), iPlusGiroNumber));
        iCompany.setBIC(editedText(iCompany.getBIC(), iSwiftCode));
        iCompany.setIBAN(editedText(iCompany.getIBAN(), iIBAN));
        iCompany.setMailServer(iMailServer);
        return iCompany;
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(18, 3, new Insets(8, 8, 8, 8), 8, 6, false, false));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("companypanel.invoice.interest"));
        this.iPanel.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDelayintrest = new SSCurrencyTextField();
        this.iDelayintrest.setText("0,00");
        this.iPanel.add(this.iDelayintrest, new GridConstraints(0, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("companypanel.basic.reminderfee"));
        this.iPanel.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iReminderfee = new SSCurrencyTextField();
        this.iReminderfee.setText("0,00");
        this.iPanel.add(this.iReminderfee, new GridConstraints(1, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("companypanel.invoice.paymentterm"));
        this.iPanel.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPaymentTerm = new SSEditableTableComboBox<>();
        this.iPanel.add(this.iPaymentTerm, new GridConstraints(2, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        this.iRoundingOff = new JCheckBox();
        SwingText.setButton(this.iRoundingOff, SSBundle.getBundle().getString("companypanel.basic.round_total"));
        this.iPanel.add(this.iRoundingOff, new GridConstraints(3, 0, 1, 3, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("companypanel.basic.currency"));
        this.iPanel.add(jLabel4, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCurrency = new SSEditableTableComboBox<>();
        this.iPanel.add(this.iCurrency, new GridConstraints(4, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("companypanel.invoice.deliveryterm"));
        this.iPanel.add(jLabel5, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryTerm = new SSEditableTableComboBox<>();
        this.iPanel.add(this.iDeliveryTerm, new GridConstraints(5, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("companypanel.invoice.deliveryway"));
        this.iPanel.add(jLabel6, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeliveryWay = new SSEditableTableComboBox<>();
        this.iPanel.add(this.iDeliveryWay, new GridConstraints(6, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("companypanel.deliverytime"));
        this.iPanel.add(jLabel7, new GridConstraints(7, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iEstimatedDelivery = new JTextField();
        this.iPanel.add(this.iEstimatedDelivery, new GridConstraints(7, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("companyframe.volumeunit"));
        this.iPanel.add(jLabel8, new GridConstraints(8, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iVolumeUnit = new JTextField();
        this.iPanel.add(this.iVolumeUnit, new GridConstraints(8, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("companyframe.weightunit"));
        this.iPanel.add(jLabel9, new GridConstraints(9, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iWeightUnit = new JTextField();
        this.iPanel.add(this.iWeightUnit, new GridConstraints(9, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("companypanel.basic.standardunit"));
        this.iPanel.add(jLabel10, new GridConstraints(10, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iStandardUnit = new SSEditableTableComboBox<>();
        this.iPanel.add(this.iStandardUnit, new GridConstraints(10, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("companypanel.bank.bank"));
        this.iPanel.add(jLabel11, new GridConstraints(11, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBank = new JTextField();
        this.iPanel.add(this.iBank, new GridConstraints(11, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("companypanel.bank.bankaccount"));
        this.iPanel.add(jLabel12, new GridConstraints(12, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBankGiroNumber = new JTextField();
        this.iPanel.add(this.iBankGiroNumber, new GridConstraints(12, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("companypanel.bank.plusaccount"));
        this.iPanel.add(jLabel13, new GridConstraints(13, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPlusGiroNumber = new JTextField();
        this.iPanel.add(this.iPlusGiroNumber, new GridConstraints(13, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("companypanel.bank.swiftcode"));
        this.iPanel.add(jLabel14, new GridConstraints(14, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSwiftCode = new JTextField();
        this.iPanel.add(this.iSwiftCode, new GridConstraints(14, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("companypanel.bank.iban"));
        this.iPanel.add(jLabel15, new GridConstraints(15, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iIBAN = new JTextField();
        this.iPanel.add(this.iIBAN, new GridConstraints(15, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel16 = new JLabel();
        SwingText.setLabel(jLabel16, SSBundle.getBundle().getString("companypanel.invoice.mailserver"));
        this.iPanel.add(jLabel16, new GridConstraints(16, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.severField = new JTextField();
        this.severField.setEditable(false);
        ((Component)this.severField).setEnabled(false);
        this.iPanel.add(this.severField, new GridConstraints(16, 1, 1, 1, 8, 1, 7, 0,
                null, null, null));
        this.iEditMailServerButton = new JButton();
        SwingText.setButton(this.iEditMailServerButton, SSBundle.getBundle().getString("companypanel.basic.change_server"));
        this.iPanel.add(this.iEditMailServerButton, new GridConstraints(16, 2, 1, 1, 8, 1, 7, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(17, 0, 1, 3, 0, 2, 1, 6,
                null, null, null));
        jLabel.setLabelFor(this.iDelayintrest);
        jLabel2.setLabelFor(this.iReminderfee);
        jLabel3.setLabelFor(this.iPaymentTerm);
        jLabel4.setLabelFor(this.iCurrency);
        jLabel5.setLabelFor(this.iDeliveryTerm);
        jLabel6.setLabelFor(this.iDeliveryWay);
        jLabel7.setLabelFor(this.iEstimatedDelivery);
        jLabel8.setLabelFor(this.iVolumeUnit);
        jLabel9.setLabelFor(this.iWeightUnit);
        jLabel10.setLabelFor(this.iStandardUnit);
        jLabel11.setLabelFor(this.iBank);
        jLabel12.setLabelFor(this.iBankGiroNumber);
        jLabel13.setLabelFor(this.iPlusGiroNumber);
        jLabel14.setLabelFor(this.iSwiftCode);
        jLabel15.setLabelFor(this.iIBAN);
        jLabel16.setLabelFor(this.severField);
    }
}
