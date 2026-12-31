package se.swedsoft.bookkeeping.gui.company.pages;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;


/**
 * User: Andreas Lago
 * Date: 2006-aug-25
 * Time: 10:14:40
 */
public class SSCompanyPageAddress extends SSCompanyPage {

    private SSNewCompany iCompany;
    private JCheckBox iUseAdressForDelivery;
    private SSAdressPanel iDelivery;
    private SSAdressPanel iAdress;
    private JPanel iPanel;

    /**
     * @param iDialog
     */
    public SSCompanyPageAddress(JDialog iDialog) {
        super(iDialog);
        initializeUi();
        iAdress.addKeyListeners();
        iDelivery.addKeyListeners();
    }

    /**
     *
     * @return the name and title
     */
    @Override
    public String getName() {
        return SSBundle.getBundle().getString("companyframe.pages.addresse");
    }

    /**
     *
     * @return the panel
     */
    @Override
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * Set the company to edit
     *
     * @param iCompany
     */
    @Override
    public void setCompany(SSNewCompany iCompany) {
        this.iCompany = iCompany;

        iAdress.setAdress(iCompany.getAddress());
        iDelivery.setAdress(iCompany.getDeliveryAddress());

        iUseAdressForDelivery.setSelected(
                iCompany.getDeliveryAddress().equals(iCompany.getAddress()));

    }

    /**
     * Get the edited company
     *
     * @return the company
     */
    @Override
    public SSNewCompany getCompany() {
        if (iUseAdressForDelivery.isSelected()) {
            iCompany.setDeliveryAddress(iAdress.getAddressCloned());
        } else {
            iCompany.setDeliveryAddress(iDelivery.getAddressCloned());
        }

        if (iCompany.getDeliveryAddress().getName() == null
                || iCompany.getDeliveryAddress().getName().length() == 0) {
            iCompany.getDeliveryAddress().setName(iCompany.getName());
        }
        if (iCompany.getAddress().getName() == null
                || iCompany.getAddress().getName().length() == 0) {
            iCompany.getAddress().setName(iCompany.getName());
        }

        return iCompany;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageAddress");
        sb.append("{iAdress=").append(iAdress);
        sb.append(", iCompany=").append(iCompany);
        sb.append(", iDelivery=").append(iDelivery);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iUseAdressForDelivery=").append(iUseAdressForDelivery);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 1, new Insets(0, 4, 0, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), "", 0, 0, null, null));
        this.iAdress = new SSAdressPanel();
        this.iAdress.setTitle(SSBundle.getBundle().getString("companypanel.address"));
        jPanel2.add(this.iAdress, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer2 = new Spacer();
        this.iPanel.add(spacer2, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iDelivery = new SSAdressPanel();
        this.iDelivery.setTitle(SSBundle.getBundle().getString("companypanel.deliveryadress"));
        jPanel3.add(this.iDelivery, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iUseAdressForDelivery = new JCheckBox();
        SwingText.setButton(this.iUseAdressForDelivery, SSBundle.getBundle().getString("companypanel.useadressfordelivery"));
        this.iPanel.add(this.iUseAdressForDelivery, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
    }
}
