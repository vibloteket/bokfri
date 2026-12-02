package se.swedsoft.bookkeeping.gui.company.pages;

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
}
