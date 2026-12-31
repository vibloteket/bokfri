package se.swedsoft.bookkeeping.importexport.bgmax.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.gui.invoice.util.SSInvoiceTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSCurrencyTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.importexport.bgmax.data.BgMaxBetalning;
import se.swedsoft.bookkeeping.importexport.bgmax.data.BgMaxReferens;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * $Id$
 *
 */
public class BgMaxSelectInvoiceDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JTextField iReference;

    private SSCurrencyTextField iBelopp;

    private SSTableComboBox<SSInvoice> iInvoices;
    private JTextField iCurrency;
    private JTextPane iInformationsText;
    private JTextField iBetalarensNamn;
    private JTextField iBetalarensOrt;
    private JTextField iBetalarensPostnummer;
    private JTextField iBetalarensAdress;
    private JTextField iBetalarensLand;
    private JTextField iBetalarensOrganisationsnr;
    private JList list1;
    private JTextPane textPane1;

    /**
     * @param iFrame
     */
    public BgMaxSelectInvoiceDialog(JFrame iFrame) {
        super(iFrame, SSBundle.getBundle().getString("bgmaximport.selectinvoice.title"));

        initializeUi();
        SSInvoiceTableModel iModel = new SSInvoiceTableModel(
                SSInvoiceMath.getNonPayedOrCreditedInvoices());

        iModel.addColumn(SSInvoiceTableModel.COLUMN_NUMBER);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_OCRNUMBER);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_CUSTOMER_NR);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_CUSTOMER_NAME);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_DATE);
        iModel.addColumn(SSInvoiceTableModel.COLUMN_TOTAL_SUM);
        iModel.addColumn(SSInvoiceTableModel.getSaldoColumn());
        iModel.addColumn(SSInvoiceTableModel.COLUMN_CURRENCY);

        setPanel(iPanel);

        iInvoices.setModel(iModel);

        iButtonPanel.addOkActionListener(e -> closeDialog(JOptionPane.OK_OPTION));

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());
    }

    /**
     *
     * @return
     */
    public SSInvoice getInvoice() {
        return iInvoices.getSelected();
    }

    /**
     *
     * @param iBetalning
     * @return
     */
    public int showDialog(BgMaxBetalning iBetalning) {
        iInvoices.setSelected(null);

        iCurrency.setText(iBetalning.getAvsnitt().getValuta());

        iInformationsText.setText(iBetalning.getInformationsText());

        iReference.setText(getReferenceText(iBetalning));

        iBelopp.setValue(iBetalning.getBelopp());

        iBetalarensNamn.setText(iBetalning.getBetalarensNamn());
        iBetalarensOrt.setText(iBetalning.getBetalarensOrt());
        iBetalarensPostnummer.setText(iBetalning.getBetalarensPostnummer());
        iBetalarensAdress.setText(iBetalning.getBetalarensAdress());
        iBetalarensLand.setText(iBetalning.getBetalarensLand());
        iBetalarensOrganisationsnr.setText(iBetalning.getBetalarensOrganisationsnr());

        pack();

        return super.showDialog();
    }

    /**
     *
     * @param iBetalning
     * @return
     */
    private String getReferenceText(BgMaxBetalning iBetalning) {
        StringBuilder sb = new StringBuilder();

        String iText = iBetalning.getReferens();

        if (iText != null && iText.trim().length() > 0) {
            sb.append(iText).append('\n');
        }

        for (BgMaxReferens iReferens : iBetalning.getReferenser()) {
            iText = iReferens.getReferens();

            if (iText != null && iText.trim().length() > 0) {
                sb.append(iText).append('\n');
            }
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.importexport.bgmax.dialog.BgMaxSelectInvoiceDialog");
        sb.append("{iBelopp=").append(iBelopp);
        sb.append(", iBetalarensAdress=").append(iBetalarensAdress);
        sb.append(", iBetalarensLand=").append(iBetalarensLand);
        sb.append(", iBetalarensNamn=").append(iBetalarensNamn);
        sb.append(", iBetalarensOrganisationsnr=").append(iBetalarensOrganisationsnr);
        sb.append(", iBetalarensOrt=").append(iBetalarensOrt);
        sb.append(", iBetalarensPostnummer=").append(iBetalarensPostnummer);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iCurrency=").append(iCurrency);
        sb.append(", iInformationsText=").append(iInformationsText);
        sb.append(", iInvoices=").append(iInvoices);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iReference=").append(iReference);
        sb.append(", list1=").append(list1);
        sb.append(", textPane1=").append(textPane1);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 0, 2, false, false));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(6, 1, new Insets(4, 4, 4, 4), 0, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        jLabel.setInheritsPopupMenu(true);
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("bgmaximport.selectinvoice.description"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iInvoices = new SSTableComboBox<>();
        jPanel2.add(this.iInvoices, new GridConstraints(5, 0, 1, 1, 8, 0, 3, 3,
                null, new Dimension(400, -1), null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 2, 0, false, false));
        jPanel2.add(jPanel3, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("bgmaximport.selectinvoice.invoicedetails"), 0, 0, null, null));
        JLabel jLabel2 = new JLabel();
        jLabel2.setText("Referensnummer:");
        jPanel3.add(jLabel2, new GridConstraints(0, 0, 1, 1, 9, 0, 0, 0,
                new Dimension(120, -1), null, null));
        JLabel jLabel3 = new JLabel();
        jLabel3.setText("Belopp:");
        jPanel3.add(jLabel3, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBelopp = new SSCurrencyTextField();
        this.iBelopp.setEditable(false);
        jPanel3.add(this.iBelopp, new GridConstraints(1, 1, 1, 1, 8, 0, 2, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel4 = new JLabel();
        jLabel4.setText("Valuta");
        jPanel3.add(jLabel4, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iReference = new JTextField();
        this.iReference.setEditable(false);
        jPanel3.add(this.iReference, new GridConstraints(0, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iCurrency = new JTextField();
        this.iCurrency.setEditable(false);
        jPanel3.add(this.iCurrency, new GridConstraints(2, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel5 = new JLabel();
        jLabel5.setText("V\u00e4lj faktura");
        jPanel2.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(6, 2, new Insets(4, 4, 4, 4), 2, 0, false, false));
        jPanel2.add(jPanel4, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel4.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), "Betalaren", 0, 0, null, null));
        JLabel jLabel6 = new JLabel();
        jLabel6.setText("Namn");
        jPanel4.add(jLabel6, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(120, -1), null, null));
        JLabel jLabel7 = new JLabel();
        jLabel7.setText("Adress");
        jPanel4.add(jLabel7, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel8 = new JLabel();
        jLabel8.setText("Postnummer");
        jPanel4.add(jLabel8, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel9 = new JLabel();
        jLabel9.setText("Ort");
        jPanel4.add(jLabel9, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel10 = new JLabel();
        jLabel10.setText("Land");
        jPanel4.add(jLabel10, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBetalarensNamn = new JTextField();
        this.iBetalarensNamn.setEditable(false);
        jPanel4.add(this.iBetalarensNamn, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iBetalarensAdress = new JTextField();
        this.iBetalarensAdress.setEditable(false);
        jPanel4.add(this.iBetalarensAdress, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iBetalarensPostnummer = new JTextField();
        this.iBetalarensPostnummer.setEditable(false);
        jPanel4.add(this.iBetalarensPostnummer, new GridConstraints(2, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iBetalarensOrt = new JTextField();
        this.iBetalarensOrt.setEditable(false);
        jPanel4.add(this.iBetalarensOrt, new GridConstraints(3, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iBetalarensLand = new JTextField();
        this.iBetalarensLand.setEditable(false);
        jPanel4.add(this.iBetalarensLand, new GridConstraints(4, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iBetalarensOrganisationsnr = new JTextField();
        this.iBetalarensOrganisationsnr.setEditable(false);
        jPanel4.add(this.iBetalarensOrganisationsnr, new GridConstraints(5, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel11 = new JLabel();
        jLabel11.setText("Organisationsnummer");
        jPanel4.add(jLabel11, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), 2, 0, false, false));
        jPanel2.add(jPanel5, new GridConstraints(3, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel5.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("bgmaximport.selectinvoice.informationstext"), 0, 0, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel5.add(jScrollPane, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(200, 50), null, null));
        this.iInformationsText = new JTextPane();
        jScrollPane.setViewportView(this.iInformationsText);
    }
}
