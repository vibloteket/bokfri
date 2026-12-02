package se.swedsoft.bookkeeping.gui.company.pages;

import java.text.MessageFormat;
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
    private JButton iUseDeclarationSuggestion;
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
        CompanyIdentityChoices.load(iLegalForm, true, null);
        CompanyIdentityChoices.load(iDeclarationType, false, null);
        iLegalForm.addActionListener(event -> updateSuggestion());
        iUseDeclarationSuggestion.addActionListener(event ->
                CompanyIdentityChoices.suggestedDeclaration(CompanyIdentityChoices.selectedId(iLegalForm))
                        .ifPresent(id -> CompanyIdentityChoices.load(iDeclarationType, false, id)));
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
        updateSuggestion();
    }

    private void updateSuggestion() {
        var suggestion = CompanyIdentityChoices.suggestedDeclaration(CompanyIdentityChoices.selectedId(iLegalForm));
        iUseDeclarationSuggestion.setEnabled(suggestion.isPresent());
        iUseDeclarationSuggestion.setText(suggestion.map(id -> MessageFormat.format(
                SSBundle.getBundle().getString("companypanel.identity.use_suggestion"),
                id.toUpperCase(java.util.Locale.ROOT)))
                .orElseGet(() -> SSBundle.getBundle().getString("companypanel.identity.no_suggestion")));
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
        updateSuggestion();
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
        return iCompany;
    }
}
