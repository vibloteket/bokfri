package se.swedsoft.bookkeeping.gui.company.pages;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Insets;
import javax.swing.JLabel;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JTextField;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.filechooser.SSImageFileChooser;

/** Company identity and contact information; declaration suggestions require explicit acceptance. */
public class SSCompanyPageGeneral extends SSCompanyPage {
    private SSNewCompany iCompany;
    private JPanel iPanel;
    private JButton iBrowseForLogoButton;
    private JCheckBox iUseRecommendedDeclarationType;
    private JTextField iName;
    private JTextField iResidence;
    private JTextField iCorporateID;
    private JTextField iVATNumber;
    private JCheckBox iTaxRegistered;
    private JComboBox<CompanyIdentityChoices.Choice> iLegalForm;
    private JComboBox<CompanyIdentityChoices.Choice> iDeclarationType;
    private JTextField iLogotype;
    private JTextField iContactPerson;
    private JTextField iPhone;
    private JTextField iPhone2;
    private JTextField iTelefax;
    private JTextField iEMail;
    private JTextField iWebAddress;

    /** Creates the general settings page. */
    public SSCompanyPageGeneral(JDialog dialog) {
        super(dialog);
        initializeUi();
        CompanyIdentityChoices.load(iLegalForm, true, null);
        CompanyIdentityChoices.load(iDeclarationType, false, null);
        iLegalForm.addActionListener(event -> updateDeclarationSelection());
        iUseRecommendedDeclarationType.addItemListener(event -> updateDeclarationSelection());
        iBrowseForLogoButton.addActionListener(event -> {
            var chooser = SSImageFileChooser.getInstance();
            if (chooser.showDialog(iBrowseForLogoButton) == JFileChooser.APPROVE_OPTION) {
                iLogotype.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        followOnEnter(iName,
                iResidence,
                iCorporateID,
                iVATNumber,
                iTaxRegistered,
                iLogotype,
                iContactPerson,
                iPhone,
                iPhone2,
                iTelefax,
                iEMail,
                iWebAddress);
        updateDeclarationSelection();
    }

    private void updateDeclarationSelection() {
        boolean recommended = iUseRecommendedDeclarationType.isSelected();
        if (recommended) {
            var type = CompanyIdentityChoices.suggestedDeclaration(CompanyIdentityChoices.selectedId(iLegalForm));
            CompanyIdentityChoices.load(iDeclarationType, false, type.orElse(null));
        }
        iDeclarationType.setEnabled(!recommended);
    }

    @Override
    public String getName() { return SSBundle.getBundle().getString("companyframe.pages.general"); }

    @Override
    public JPanel getPanel() { return iPanel; }

    @Override
    public void setCompany(SSNewCompany company) {
        iCompany = company;
        iName.setText(company.getName());
        iResidence.setText(company.getResidence());
        iCorporateID.setText(company.getCorporateID());
        iVATNumber.setText(company.getVATNumber());
        iTaxRegistered.setSelected(company.getTaxRegistered());
        iLogotype.setText(company.getLogotype());
        iContactPerson.setText(company.getContactPerson());
        iPhone.setText(company.getPhone());
        iPhone2.setText(company.getPhone2());
        iTelefax.setText(company.getTelefax());
        iEMail.setText(company.getEMail());
        iWebAddress.setText(company.getHomepage());
        CompanyIdentityChoices.load(iLegalForm, true, company.getLegalForm());
        CompanyIdentityChoices.load(iDeclarationType, false, company.getDeclarationType());
        iUseRecommendedDeclarationType.setSelected(company.isUsingRecommendedDeclarationType());
        updateDeclarationSelection();
    }

    @Override
    public SSNewCompany getCompany() {
        iCompany.setName(editedText(iCompany.getName(), iName));
        iCompany.setResidence(editedText(iCompany.getResidence(), iResidence));
        iCompany.setCorporateID(editedText(iCompany.getCorporateID(), iCorporateID));
        iCompany.setVATNumber(editedText(iCompany.getVATNumber(), iVATNumber));
        iCompany.setTaxRegistered(iTaxRegistered.isSelected());
        iCompany.setLogotype(editedText(iCompany.getLogotype(), iLogotype));
        iCompany.setContactPerson(editedText(iCompany.getContactPerson(), iContactPerson));
        iCompany.setPhone(editedText(iCompany.getPhone(), iPhone));
        iCompany.setPhone2(editedText(iCompany.getPhone2(), iPhone2));
        iCompany.setTelefax(editedText(iCompany.getTelefax(), iTelefax));
        iCompany.setEMail(editedText(iCompany.getEMail(), iEMail));
        iCompany.setHomepage(editedText(iCompany.getHomepage(), iWebAddress));
        iCompany.setLegalForm(CompanyIdentityChoices.selectedId(iLegalForm));
        iCompany.setDeclarationType(CompanyIdentityChoices.selectedId(iDeclarationType));
        iCompany.setUseRecommendedDeclarationType(iUseRecommendedDeclarationType.isSelected());
        return iCompany;
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(16, 3, new Insets(8, 8, 8, 8), 8, 6, false, false));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("companypanel.basic.name"));
        this.iPanel.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iName = new JTextField();
        this.iPanel.add(this.iName, new GridConstraints(0, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("companypanel.basic.residence"));
        this.iPanel.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iResidence = new JTextField();
        this.iPanel.add(this.iResidence, new GridConstraints(1, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("companypanel.basic.registrationnumber"));
        this.iPanel.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCorporateID = new JTextField();
        this.iCorporateID.setEditable(true);
        this.iPanel.add(this.iCorporateID, new GridConstraints(2, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("companypanel.basic.vatregistrationnumber"));
        this.iPanel.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iVATNumber = new JTextField();
        this.iPanel.add(this.iVATNumber, new GridConstraints(3, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        this.iTaxRegistered = new JCheckBox();
        this.iTaxRegistered.setSelected(true);
        SwingText.setButton(this.iTaxRegistered, SSBundle.getBundle().getString("companypanel.basic.taxregistered"));
        this.iPanel.add(this.iTaxRegistered, new GridConstraints(4, 0, 1, 3, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("companypanel.identity.form"));
        this.iPanel.add(jLabel5, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iLegalForm = new JComboBox<>();
        this.iPanel.add(this.iLegalForm, new GridConstraints(5, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("companypanel.identity.declaration"));
        this.iPanel.add(jLabel6, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDeclarationType = new JComboBox<>();
        this.iPanel.add(this.iDeclarationType, new GridConstraints(6, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        this.iUseRecommendedDeclarationType = new JCheckBox();
        SwingText.setButton(this.iUseRecommendedDeclarationType, SSBundle.getBundle().getString("companypanel.identity.use_recommended"));
        this.iPanel.add(this.iUseRecommendedDeclarationType, new GridConstraints(7, 0, 1, 3, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("companypanel.basic.logotype"));
        this.iPanel.add(jLabel7, new GridConstraints(8, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iLogotype = new JTextField();
        this.iLogotype.setEditable(false);
        this.iPanel.add(this.iLogotype, new GridConstraints(8, 1, 1, 1, 8, 1, 7, 0,
                null, null, null));
        this.iBrowseForLogoButton = new JButton();
        this.iBrowseForLogoButton.setText("...");
        this.iPanel.add(this.iBrowseForLogoButton, new GridConstraints(8, 2, 1, 1, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("companypanel.basic.contactperson"));
        this.iPanel.add(jLabel8, new GridConstraints(9, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iContactPerson = new JTextField();
        this.iPanel.add(this.iContactPerson, new GridConstraints(9, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("companypanel.basic.phone1"));
        this.iPanel.add(jLabel9, new GridConstraints(10, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPhone = new JTextField();
        this.iPhone.setInheritsPopupMenu(false);
        this.iPhone.setText("035-18 77 46");
        this.iPanel.add(this.iPhone, new GridConstraints(10, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("companypanel.basic.phone2"));
        this.iPanel.add(jLabel10, new GridConstraints(11, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPhone2 = new JTextField();
        this.iPanel.add(this.iPhone2, new GridConstraints(11, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("companypanel.basic.telefax"));
        this.iPanel.add(jLabel11, new GridConstraints(12, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTelefax = new JTextField();
        this.iPanel.add(this.iTelefax, new GridConstraints(12, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("companypanel.basic.email"));
        this.iPanel.add(jLabel12, new GridConstraints(13, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iEMail = new JTextField();
        this.iPanel.add(this.iEMail, new GridConstraints(13, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("companypanel.basic.webaddress"));
        this.iPanel.add(jLabel13, new GridConstraints(14, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iWebAddress = new JTextField();
        this.iWebAddress.setText("http://");
        this.iPanel.add(this.iWebAddress, new GridConstraints(14, 1, 1, 2, 8, 1, 7, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(15, 0, 1, 3, 0, 2, 1, 6,
                null, null, null));
        jLabel.setLabelFor(this.iName);
        jLabel2.setLabelFor(this.iResidence);
        jLabel3.setLabelFor(this.iCorporateID);
        jLabel4.setLabelFor(this.iVATNumber);
        jLabel5.setLabelFor(this.iLegalForm);
        jLabel6.setLabelFor(this.iDeclarationType);
        jLabel7.setLabelFor(this.iLogotype);
        jLabel8.setLabelFor(this.iContactPerson);
        jLabel9.setLabelFor(this.iPhone);
        jLabel10.setLabelFor(this.iPhone2);
        jLabel11.setLabelFor(this.iTelefax);
        jLabel12.setLabelFor(this.iEMail);
        jLabel13.setLabelFor(this.iWebAddress);
    }
}
