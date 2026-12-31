package se.swedsoft.bookkeeping.gui.company.pages;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;


/**
 * User: Andreas Lago
 * Date: 2006-aug-25
 * Time: 10:14:40
 */
public class SSCompanyPageDefaultAccount extends SSCompanyPage {

    private SSNewCompany iCompany;

    private JPanel iPanel;

    private SSDefaultAccountPanel iDefaultAccountPanel;

    /**
     * @param iDialog
     */
    public SSCompanyPageDefaultAccount(JDialog iDialog) {
        super(iDialog);
        initializeUi();
    }

    /**
     *
     * @return the name and title
     */
    @Override
    public String getName() {
        return SSBundle.getBundle().getString("companyframe.pages.defaultaccounts");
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

        iDefaultAccountPanel.setDefaultAccounts(iCompany.getDefaultAccounts());
    }

    /**
     * Get the edited company
     *
     * @return the company
     */
    @Override
    public SSNewCompany getCompany() {
        iCompany.setDefaultAccounts(iDefaultAccountPanel.getDefaultAccounts());

        return iCompany;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageDefaultAccount");
        sb.append("{iCompany=").append(iCompany);
        sb.append(", iDefaultAccountPanel=").append(iDefaultAccountPanel);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iDefaultAccountPanel = new SSDefaultAccountPanel();
        this.iPanel.add(this.iDefaultAccountPanel, new GridConstraints(0, 0, 1, 1, 9, 0, 3, 3,
                null, new Dimension(400, -1), null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer2 = new Spacer();
        this.iPanel.add(spacer2, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
