package se.swedsoft.bookkeeping.gui.company.pages;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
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
        initializeUi();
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

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), 8, 4, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(1, 0, 1, 1, 8, 1, 3, 0,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("companypanel.basic.VAT_period"), 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("vatperiod.choice.label"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iVatPeriod = new JComboBox<>();
        this.iVatPeriod.setEditable(false);
        this.iVatPeriod.setToolTipText(SSBundle.getBundle().getString("vatperiod.choice.help"));
        jPanel2.add(this.iVatPeriod, new GridConstraints(0, 1, 1, 1, 8, 1, 3, 0,
                new Dimension(190, -1), null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("vatperiod.choice.explanation"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 2, 8, 1, 3, 0,
                null, null, null));
        Spacer spacer2 = new Spacer();
        this.iPanel.add(spacer2, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), 2, 2, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("companyframe.taxrate1"));
        jPanel3.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(70, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("companyframe.taxrate2"));
        jPanel3.add(jLabel4, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("companyframe.taxrate3"));
        jPanel3.add(jLabel5, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate1 = new SSBigDecimalTextField();
        jPanel3.add(this.iTaxRate1, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 3,
                null, new Dimension(200, -1), null));
        JLabel jLabel6 = new JLabel();
        jLabel6.setText("%");
        jPanel3.add(jLabel6, new GridConstraints(0, 2, 1, 1, 8, 0, 7, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        jLabel7.setText("%");
        jPanel3.add(jLabel7, new GridConstraints(1, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        jLabel8.setText("%");
        jPanel3.add(jLabel8, new GridConstraints(2, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTaxRate2 = new SSBigDecimalTextField();
        jPanel3.add(this.iTaxRate2, new GridConstraints(1, 1, 1, 1, 8, 0, 0, 3,
                null, new Dimension(200, -1), null));
        this.iTaxRate3 = new SSBigDecimalTextField();
        jPanel3.add(this.iTaxRate3, new GridConstraints(2, 1, 1, 1, 8, 0, 0, 3,
                null, new Dimension(200, -1), null));
        jLabel.setLabelFor(this.iVatPeriod);
    }
}
