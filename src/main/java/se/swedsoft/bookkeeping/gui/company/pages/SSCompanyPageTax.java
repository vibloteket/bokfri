package se.swedsoft.bookkeeping.gui.company.pages;


import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;

import javax.swing.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * User: Andreas Lago
 * Date: 2006-aug-25
 * Time: 10:14:40
 */
public class SSCompanyPageTax extends SSCompanyPage {

    private SSNewCompany iCompany;

    private JPanel iPanel;
    private JComboBox<PeriodChoice> iVatPeriod;

    private record PeriodChoice(Integer months, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private SSBigDecimalTextField iTaxRate1;
    private SSBigDecimalTextField iTaxRate2;
    private SSBigDecimalTextField iTaxRate3;

    /**
     * @param iDialog
     */
    public SSCompanyPageTax(JDialog iDialog) {
        super(iDialog);
        addKeyListeners();
    }

    /**
     *
     * @return the name and title
     */
    @Override
    public String getName() {
        return SSBundle.getBundle().getString("companyframe.pages.tax");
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
        iVatPeriod.removeAllItems();
        Integer value = iCompany.getVatPeriod();
        if (value == null || (value != 1 && value != 3 && value != 12)) {
            String key = value == null ? "vatperiod.unspecified" : "vatperiod.legacy";
            iVatPeriod.addItem(new PeriodChoice(value, String.format(SSBundle.getBundle().getString(key), value)));
        }
        for (int months : new int[]{1, 3, 12}) {
            var choice = new PeriodChoice(months, SSBundle.getBundle().getString("vatperiod.months." + months));
            iVatPeriod.addItem(choice);
            if (Integer.valueOf(months).equals(value)) iVatPeriod.setSelectedItem(choice);
        }

        iTaxRate1.setValue(iCompany.getTaxRate1());
        iTaxRate2.setValue(iCompany.getTaxRate2());
        iTaxRate3.setValue(iCompany.getTaxRate3());
    }

    /**
     * Get the edited company
     *
     * @return the company
     */
    @Override
    public SSNewCompany getCompany() {
        iCompany.setVatPeriod(((PeriodChoice) iVatPeriod.getSelectedItem()).months());
        iCompany.setTaxrate1(iTaxRate1.getValue());
        iCompany.setTaxrate2(iTaxRate2.getValue());
        iCompany.setTaxrate3(iTaxRate3.getValue());

        return iCompany;
    }

    public void addKeyListeners() {
        SwingUtilities.invokeLater(() -> iTaxRate1.requestFocusInWindow());

        iTaxRate1.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iTaxRate2.requestFocusInWindow());
                }
            }
        });

        iTaxRate2.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iTaxRate3.requestFocusInWindow());
                }
            }
        });
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageTax");
        sb.append("{iCompany=").append(iCompany);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTaxRate1=").append(iTaxRate1);
        sb.append(", iTaxRate2=").append(iTaxRate2);
        sb.append(", iTaxRate3=").append(iTaxRate3);
        sb.append('}');
        return sb.toString();
    }
}
