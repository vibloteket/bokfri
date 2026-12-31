package se.swedsoft.bookkeeping.gui.company.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.common.SSDefaultAccount;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;

import javax.swing.*;
import java.awt.*;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;


/**
 * User: Andreas Lago
 * Date: 2006-mar-28
 * Time: 14:11:17
 */
public class SSDefaultAccountPanel extends JPanel {

    private Map<SSDefaultAccount, Integer                   > iDefaultAccounts;

    private Map<SSDefaultAccount, SSTableComboBox<SSAccount>> iComboBoxes;

    private Map<SSDefaultAccount, JTextField                > iTextFields;

    private JPanel iPanel;
    private Set<SSDefaultAccount> shownAccounts;

    // Kundfodran
    private SSTableComboBox<SSAccount> iCustomerClaim;
    // Inbetalning
    private SSTableComboBox<SSAccount> iInPayment;
    // Utbetalning
    private SSTableComboBox<SSAccount> iOutPayment;
    // Kontant
    private SSTableComboBox<SSAccount> iCash;
    // Leverantörsskuld
    private SSTableComboBox<SSAccount> iSupplierDebt;
    // Moms 1
    private SSTableComboBox<SSAccount> iTax1;
    // Moms 2
    private SSTableComboBox<SSAccount> iTax2;
    // Moms 3
    private SSTableComboBox<SSAccount> iTax3;
    // Försäljning
    private SSTableComboBox<SSAccount> iSales;
    // Inköp
    private SSTableComboBox<SSAccount> iPurchases;
    // Valutakursvinst
    private SSTableComboBox<SSAccount> iCurrencyProfit;
    // Valutakursförlust
    private SSTableComboBox<SSAccount> iCurrencyLoss;
    // Öresavrundning
    private SSTableComboBox<SSAccount> iRounding;
    // Ränteintäkt
    private SSTableComboBox<SSAccount> iInterestProfit;
    // ingående moms
    private SSTableComboBox<SSAccount> iIncommingTax;

    // Kundfodran
    private JTextField iCustomerClaimText;
    // Inbetalning
    private JTextField iInPaymentText;
    // Utbetalning
    private JTextField iOutPaymentText;
    // Kontant
    private JTextField iCashText;
    // Leverantörsskuld
    private JTextField iSupplierDebtText;
    // Moms 1
    private JTextField iTax1Text;
    // Moms 2
    private JTextField iTax2Text;
    // Moms 3
    private JTextField iTax3Text;
    // Försäljning
    private JTextField iSalesText;
    // Inköp
    private JTextField iPurchasesText;
    // Valutakursvinst
    private JTextField iCurrencyProfitText;
    // Valutakursförlust
    private JTextField iCurrencyLossText;
    // Öresavrundning
    private JTextField iRoundingText;
    // Ränteintäkt
    private JTextField iInterestProfitText;
    // ingående moms
    private JTextField iIncommingTaxText;

    public SSDefaultAccountPanel() {
        initializeUi();
        shownAccounts = EnumSet.allOf(SSDefaultAccount.class);
        setLayout(new BorderLayout());

        add(iPanel, BorderLayout.CENTER);

        iDefaultAccounts = new HashMap<>();

        iComboBoxes = new HashMap<>();

        // Kundfodran
        iComboBoxes.put(SSDefaultAccount.CustomerClaim, iCustomerClaim);
        // Inbetalning
        iComboBoxes.put(SSDefaultAccount.InPayment, iInPayment);
        // Utbetalning
        iComboBoxes.put(SSDefaultAccount.OutPayment, iOutPayment);
        // Kontant
        iComboBoxes.put(SSDefaultAccount.Cash, iCash);
        // Leverantörsskuld
        iComboBoxes.put(SSDefaultAccount.SupplierDebt, iSupplierDebt);
        // Moms 1
        iComboBoxes.put(SSDefaultAccount.Tax1, iTax1);
        // Moms 2
        iComboBoxes.put(SSDefaultAccount.Tax2, iTax2);
        // Moms 3
        iComboBoxes.put(SSDefaultAccount.Tax3, iTax3);
        // Försäljning
        iComboBoxes.put(SSDefaultAccount.Sales, iSales);
        // Inköp
        iComboBoxes.put(SSDefaultAccount.Purchases, iPurchases);
        // Valutakursvinst
        iComboBoxes.put(SSDefaultAccount.CurrencyProfit, iCurrencyProfit);
        // Valutakursförlust
        iComboBoxes.put(SSDefaultAccount.CurrencyLoss, iCurrencyLoss);
        // Öresavrundning
        iComboBoxes.put(SSDefaultAccount.Rounding, iRounding);
        // Ränteintäkt
        iComboBoxes.put(SSDefaultAccount.InterestProfit, iInterestProfit);
        // Ingående moms
        iComboBoxes.put(SSDefaultAccount.IncommingTax, iIncommingTax);

        iTextFields = new HashMap<>();

        // Kundfodran
        iTextFields.put(SSDefaultAccount.CustomerClaim, iCustomerClaimText);
        // Inbetalning
        iTextFields.put(SSDefaultAccount.InPayment, iInPaymentText);
        // Utbetalning
        iTextFields.put(SSDefaultAccount.OutPayment, iOutPaymentText);
        // Kontant
        iTextFields.put(SSDefaultAccount.Cash, iCashText);
        // Leverantörsskuld
        iTextFields.put(SSDefaultAccount.SupplierDebt, iSupplierDebtText);
        // Moms 1
        iTextFields.put(SSDefaultAccount.Tax1, iTax1Text);
        // Moms 2
        iTextFields.put(SSDefaultAccount.Tax2, iTax2Text);
        // Moms 3
        iTextFields.put(SSDefaultAccount.Tax3, iTax3Text);
        // Försäljning
        iTextFields.put(SSDefaultAccount.Sales, iSalesText);
        // Inköp
        iTextFields.put(SSDefaultAccount.Purchases, iPurchasesText);
        // Valutakursvinst
        iTextFields.put(SSDefaultAccount.CurrencyProfit, iCurrencyProfitText);
        // Valutakursförlust
        iTextFields.put(SSDefaultAccount.CurrencyLoss, iCurrencyLossText);
        // Öresavrundning
        iTextFields.put(SSDefaultAccount.Rounding, iRoundingText);
        // Ränteintäkt
        iTextFields.put(SSDefaultAccount.InterestProfit, iInterestProfitText);
        // Ingående moms
        iTextFields.put(SSDefaultAccount.IncommingTax, iIncommingTaxText);

        for (int i = 0; i < SSDefaultAccount.values().length; i++) {
            SSDefaultAccount iDefaultAccount = SSDefaultAccount.values()[i];
            SSTableComboBox<SSAccount> iComboBox = iComboBoxes.get(iDefaultAccount);

            iComboBox.setModel(SSAccountTableModel.getDropDownModel());
            iComboBox.setSearchColumns(0);
            iComboBox.setAllowCustomValues(true);
            iComboBox.addSelectionListener(new SelectionListener(iDefaultAccount));
        }

    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /** Filter whole form rows, including the unbound labels. Other dialogs show all accounts. */
    public void showAccounts(Set<SSDefaultAccount> accounts) {
        shownAccounts = EnumSet.copyOf(accounts);
        Container grid = iSales.getParent();
        GridLayoutManager layout = (GridLayoutManager) grid.getLayout();
        Set<Integer> rows = new HashSet<>();
        for (SSDefaultAccount account : shownAccounts) {
            rows.add(layout.getConstraintsForComponent(iComboBoxes.get(account)).getRow());
        }
        for (Component component : grid.getComponents()) {
            component.setVisible(rows.contains(layout.getConstraintsForComponent(component).getRow()));
        }
    }

    /**
     *
     * @param iDefaultAccounts
     */
    public void setDefaultAccounts(Map<SSDefaultAccount, Integer> iDefaultAccounts) {
        this.iDefaultAccounts = iDefaultAccounts;

        SSAccountPlan iAccountPlan = SSDB.getInstance().getCurrentAccountPlan();

        for (SSDefaultAccount iCurrent : shownAccounts) {
            SSTableComboBox<SSAccount> iComboBox = iComboBoxes.get(iCurrent);

            Integer iAccountNumber = iDefaultAccounts.get(iCurrent);

            if (iAccountNumber == null) {
                iAccountNumber = iCurrent.getDefaultAccountNumber();
            }

            if (iAccountPlan != null) {
                iComboBox.setSelected(iAccountPlan.getAccount(iAccountNumber), true);
            } else {
                iComboBox.setText(iAccountNumber.toString());
            }
        }

    }

    /**
     *
     * @return
     */
    public Map<SSDefaultAccount, Integer> getDefaultAccounts() {

        for (SSDefaultAccount iCurrent : shownAccounts) {
            SSTableComboBox<SSAccount> iComboBox = iComboBoxes.get(iCurrent);

            Integer iAccountNumber;

            if (iComboBox.getSelected() != null) {
                iAccountNumber = iComboBox.getSelected().getNumber();
            } else {

                try {
                    iAccountNumber = Integer.decode(iComboBox.getText());
                } catch (NumberFormatException e) {
                    iAccountNumber = iCurrent.getDefaultAccountNumber();
                }
            }
            iDefaultAccounts.put(iCurrent, iAccountNumber);
        }
        return iDefaultAccounts;
    }

    /**
     * Used to clean up references making sure the garbage collector
     * is able to clean up the object.
     */
    public void dispose() {

        // iDefaultAccounts.clear();
        // iDefaultAccounts=null;

        iComboBoxes.clear();
        iComboBoxes = null;

        iTextFields.clear();
        iTextFields = null;

        iPanel.removeAll();
        iPanel = null;

        iCustomerClaim.dispose();
        iCustomerClaim = null;

        iInPayment.dispose();
        iInPayment = null;
        iOutPayment.dispose();
        iOutPayment = null;
        iCash.dispose();
        iCash = null;
        iSupplierDebt.dispose();
        iSupplierDebt = null;
        iTax1.dispose();
        iTax1 = null;
        iTax2.dispose();
        iTax2 = null;
        iTax3.dispose();
        iTax3 = null;
        iSales.dispose();
        iSales = null;
        iPurchases.dispose();
        iPurchases = null;
        iCurrencyProfit.dispose();
        iCurrencyProfit = null;
        iCurrencyLoss.dispose();
        iCurrencyLoss = null;
        iRounding.dispose();
        iRounding = null;
        iInterestProfit.dispose();
        iInterestProfit = null;
        iIncommingTax.dispose();
        iIncommingTax = null;
        iCustomerClaimText.removeAll();
        iCustomerClaimText = null;
        iInPaymentText.removeAll();
        iInPaymentText = null;
        iOutPaymentText.removeAll();
        iOutPaymentText = null;
        iCashText.removeAll();
        iCashText = null;
        iSupplierDebtText.removeAll();
        iSupplierDebtText = null;
        iTax1Text.removeAll();
        iTax1Text = null;
        iTax2Text.removeAll();
        iTax2Text = null;
        iTax3Text.removeAll();
        iTax3Text = null;
        iSalesText.removeAll();
        iSalesText = null;
        iPurchasesText.removeAll();
        iPurchasesText = null;
        iCurrencyProfitText.removeAll();
        iCurrencyProfitText = null;
        iCurrencyLossText.removeAll();
        iCurrencyLossText = null;
        iRoundingText.removeAll();
        iRoundingText = null;
        iInterestProfitText.removeAll();
        iInterestProfitText = null;
        iIncommingTaxText.removeAll();
        iIncommingTaxText = null;
    }

    private class SelectionListener implements SSSelectionListener<SSAccount> {
        private SSDefaultAccount iDefaultAccount;

        public SelectionListener(SSDefaultAccount iDefaultAccount) {
            this.iDefaultAccount = iDefaultAccount;
        }

        public void selected(SSAccount selected) {
            JTextField iTextField = iTextFields.get(iDefaultAccount);

            if (selected != null) {
                iDefaultAccounts.put(iDefaultAccount, selected.getNumber());
            }

            if (iTextField != null) {

                if (selected != null) {
                    iTextField.setText(selected.getDescription());
                } else {
                    iTextField.setText("");
                }

            }

        }

        @Override
        public String toString() {
            final StringBuilder sb = new StringBuilder();

            sb.append(
                    "se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel.SelectionListener");
            sb.append("{iDefaultAccount=").append(iDefaultAccount);
            sb.append('}');
            return sb.toString();
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.panel.SSDefaultAccountPanel");
        sb.append("{iCash=").append(iCash);
        sb.append(", iCashText=").append(iCashText);
        sb.append(", iComboBoxes=").append(iComboBoxes);
        sb.append(", iCurrencyLoss=").append(iCurrencyLoss);
        sb.append(", iCurrencyLossText=").append(iCurrencyLossText);
        sb.append(", iCurrencyProfit=").append(iCurrencyProfit);
        sb.append(", iCurrencyProfitText=").append(iCurrencyProfitText);
        sb.append(", iCustomerClaim=").append(iCustomerClaim);
        sb.append(", iCustomerClaimText=").append(iCustomerClaimText);
        sb.append(", iDefaultAccounts=").append(iDefaultAccounts);
        sb.append(", iIncommingTax=").append(iIncommingTax);
        sb.append(", iIncommingTaxText=").append(iIncommingTaxText);
        sb.append(", iInPayment=").append(iInPayment);
        sb.append(", iInPaymentText=").append(iInPaymentText);
        sb.append(", iInterestProfit=").append(iInterestProfit);
        sb.append(", iInterestProfitText=").append(iInterestProfitText);
        sb.append(", iOutPayment=").append(iOutPayment);
        sb.append(", iOutPaymentText=").append(iOutPaymentText);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPurchases=").append(iPurchases);
        sb.append(", iPurchasesText=").append(iPurchasesText);
        sb.append(", iRounding=").append(iRounding);
        sb.append(", iRoundingText=").append(iRoundingText);
        sb.append(", iSales=").append(iSales);
        sb.append(", iSalesText=").append(iSalesText);
        sb.append(", iSupplierDebt=").append(iSupplierDebt);
        sb.append(", iSupplierDebtText=").append(iSupplierDebtText);
        sb.append(", iTax1=").append(iTax1);
        sb.append(", iTax1Text=").append(iTax1Text);
        sb.append(", iTax2=").append(iTax2);
        sb.append(", iTax2Text=").append(iTax2Text);
        sb.append(", iTax3=").append(iTax3);
        sb.append(", iTax3Text=").append(iTax3Text);
        sb.append(", iTextFields=").append(iTextFields);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(15, 3, new Insets(4, 4, 4, 4), 2, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("companyframe.defaultaccount.customerclaim"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCustomerClaim = new SSTableComboBox<>();
        jPanel2.add(this.iCustomerClaim, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iCustomerClaimText = new JTextField();
        this.iCustomerClaimText.setEditable(false);
        jPanel2.add(this.iCustomerClaimText, new GridConstraints(0, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(250, -1), null));
        this.iInPayment = new SSTableComboBox<>();
        jPanel2.add(this.iInPayment, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iOutPayment = new SSTableComboBox<>();
        jPanel2.add(this.iOutPayment, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iCash = new SSTableComboBox<>();
        jPanel2.add(this.iCash, new GridConstraints(3, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iSupplierDebt = new SSTableComboBox<>();
        jPanel2.add(this.iSupplierDebt, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iTax1 = new SSTableComboBox<>();
        jPanel2.add(this.iTax1, new GridConstraints(5, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iTax2 = new SSTableComboBox<>();
        jPanel2.add(this.iTax2, new GridConstraints(6, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iTax3 = new SSTableComboBox<>();
        jPanel2.add(this.iTax3, new GridConstraints(7, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iSales = new SSTableComboBox<>();
        jPanel2.add(this.iSales, new GridConstraints(8, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iPurchases = new SSTableComboBox<>();
        jPanel2.add(this.iPurchases, new GridConstraints(9, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iCurrencyProfit = new SSTableComboBox<>();
        jPanel2.add(this.iCurrencyProfit, new GridConstraints(10, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iCurrencyLoss = new SSTableComboBox<>();
        jPanel2.add(this.iCurrencyLoss, new GridConstraints(11, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iRounding = new SSTableComboBox<>();
        jPanel2.add(this.iRounding, new GridConstraints(12, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iInPaymentText = new JTextField();
        this.iInPaymentText.setEditable(false);
        jPanel2.add(this.iInPaymentText, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iOutPaymentText = new JTextField();
        this.iOutPaymentText.setEditable(false);
        jPanel2.add(this.iOutPaymentText, new GridConstraints(2, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iCashText = new JTextField();
        this.iCashText.setEditable(false);
        jPanel2.add(this.iCashText, new GridConstraints(3, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iSupplierDebtText = new JTextField();
        this.iSupplierDebtText.setEditable(false);
        jPanel2.add(this.iSupplierDebtText, new GridConstraints(4, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iTax1Text = new JTextField();
        this.iTax1Text.setEditable(false);
        jPanel2.add(this.iTax1Text, new GridConstraints(5, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iTax2Text = new JTextField();
        this.iTax2Text.setEditable(false);
        jPanel2.add(this.iTax2Text, new GridConstraints(6, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iTax3Text = new JTextField();
        this.iTax3Text.setEditable(false);
        jPanel2.add(this.iTax3Text, new GridConstraints(7, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iSalesText = new JTextField();
        this.iSalesText.setEditable(false);
        jPanel2.add(this.iSalesText, new GridConstraints(8, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iPurchasesText = new JTextField();
        this.iPurchasesText.setEditable(false);
        jPanel2.add(this.iPurchasesText, new GridConstraints(9, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iCurrencyProfitText = new JTextField();
        this.iCurrencyProfitText.setEditable(false);
        jPanel2.add(this.iCurrencyProfitText, new GridConstraints(10, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iCurrencyLossText = new JTextField();
        this.iCurrencyLossText.setEditable(false);
        jPanel2.add(this.iCurrencyLossText, new GridConstraints(11, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iRoundingText = new JTextField();
        this.iRoundingText.setEditable(false);
        jPanel2.add(this.iRoundingText, new GridConstraints(12, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iInterestProfit = new SSTableComboBox<>();
        jPanel2.add(this.iInterestProfit, new GridConstraints(13, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iInterestProfitText = new JTextField();
        this.iInterestProfitText.setEditable(false);
        jPanel2.add(this.iInterestProfitText, new GridConstraints(13, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        this.iIncommingTax = new SSTableComboBox<>();
        jPanel2.add(this.iIncommingTax, new GridConstraints(14, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(80, -1), new Dimension(80, -1), new Dimension(80, -1)));
        this.iIncommingTaxText = new JTextField();
        this.iIncommingTaxText.setEditable(false);
        jPanel2.add(this.iIncommingTaxText, new GridConstraints(14, 2, 1, 1, 8, 1, 6, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("companyframe.defaultaccount.inpayment"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("companyframe.defaultaccount.outpayment"));
        jPanel2.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("companyframe.defaultaccount.cash"));
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("companyframe.defaultaccount.supplierdebt"));
        jPanel2.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("companyframe.defaultaccount.tax1"));
        jPanel2.add(jLabel6, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("companyframe.defaultaccount.tax2"));
        jPanel2.add(jLabel7, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("companyframe.defaultaccount.tax3"));
        jPanel2.add(jLabel8, new GridConstraints(7, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("companyframe.defaultaccount.sales"));
        jPanel2.add(jLabel9, new GridConstraints(8, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        SwingText.setLabel(jLabel10, SSBundle.getBundle().getString("companyframe.defaultaccount.purchases"));
        jPanel2.add(jLabel10, new GridConstraints(9, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel11 = new JLabel();
        SwingText.setLabel(jLabel11, SSBundle.getBundle().getString("companyframe.defaultaccount.currencyprofit"));
        jPanel2.add(jLabel11, new GridConstraints(10, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel12 = new JLabel();
        SwingText.setLabel(jLabel12, SSBundle.getBundle().getString("companyframe.defaultaccount.currencyloss"));
        jPanel2.add(jLabel12, new GridConstraints(11, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel13 = new JLabel();
        SwingText.setLabel(jLabel13, SSBundle.getBundle().getString("companyframe.defaultaccount.rounding"));
        jPanel2.add(jLabel13, new GridConstraints(12, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel14 = new JLabel();
        SwingText.setLabel(jLabel14, SSBundle.getBundle().getString("companyframe.defaultaccount.interestprofit"));
        jPanel2.add(jLabel14, new GridConstraints(13, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel15 = new JLabel();
        SwingText.setLabel(jLabel15, SSBundle.getBundle().getString("companyframe.defaultaccount.incommingtax"));
        jPanel2.add(jLabel15, new GridConstraints(14, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
    }
}
