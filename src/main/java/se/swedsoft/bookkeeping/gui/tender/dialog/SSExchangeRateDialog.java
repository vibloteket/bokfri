package se.swedsoft.bookkeeping.gui.tender.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.base.SSSale;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSCurrency;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.math.RoundingMode;


/**
 * $Id$
 *
 */
public class SSExchangeRateDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JLabel iLabel1;
    private JLabel iLabel2;

    private SSBigDecimalTextField iExchangeRate;

    /**
     * @param iDialog
     */
    public SSExchangeRateDialog(JDialog iDialog) {
        super(iDialog, SSBundle.getBundle().getString("tenderframe.currencycalculator"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));
        iButtonPanel.getCancelButton().setVerifyInputWhenFocusTarget(false);
        iButtonPanel.addOkActionListener(e -> {
            if (iExchangeRate.commitNumber()) closeDialog(JOptionPane.OK_OPTION);
        });

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iExchangeRate.setValue(new BigDecimal(1));
    }

    /**
     *
     * @return
     */
    public BigDecimal getExchangeRate() {
        return iExchangeRate.getValue();
    }

    /**
     *
     * @param iExchangeRate
     */
    public void setExchangeRate(BigDecimal iExchangeRate) {
        this.iExchangeRate.setValue(iExchangeRate);
    }

    /**
     *
     * @param iOwner
     * @param iSale
     * @param iCompanyCurrency
     * @param iCurrentCurrency
     * @param pModel
     */
    public static void showDialog(final JDialog iOwner, final SSSale iSale, SSCurrency iCompanyCurrency, SSCurrency iCurrentCurrency, final AbstractTableModel pModel) {
        final SSExchangeRateDialog iDialog = new SSExchangeRateDialog(iOwner);

        BigDecimal iExchangeRate = iCurrentCurrency.getExchangeRate();

        iDialog.iLabel2.setText(String.format("%s", iCompanyCurrency.getName()));
        iDialog.iLabel1.setText(String.format("1 %s =", iCurrentCurrency.getName()));

        if (iExchangeRate != null) {
            iDialog.iExchangeRate.setValue(iExchangeRate);
        }

        iDialog.setLocationRelativeTo(iOwner);

        if (iDialog.showDialog() != JOptionPane.OK_OPTION) {
            return;
        }

        iExchangeRate = iDialog.getExchangeRate();

        for (SSSaleRow iRow: iSale.getRows()) {
            BigDecimal iUnitPrice = iRow.getUnitprice();

            if (iUnitPrice != null) {
                iRow.setUnitprice(
                        iUnitPrice.divide(iExchangeRate, 2, RoundingMode.HALF_UP));
            }
        }

        if (pModel != null) {
            pModel.fireTableDataChanged();
        }

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.tender.dialog.SSExchangeRateDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iExchangeRate=").append(iExchangeRate);
        sb.append(", iLabel1=").append(iLabel1);
        sb.append(", iLabel2=").append(iLabel2);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 4, new Insets(4, 4, 4, 4), 0, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("tenderframe.exchangerate"));
        jPanel2.add(jLabel3, new GridConstraints(0, 0, 1, 4, 8, 0, 0, 0,
                null, null, null));
        this.iLabel1 = new JLabel();
        this.iLabel1.setText("Label");
        jPanel2.add(this.iLabel1, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iExchangeRate = new SSBigDecimalTextField();
        this.iExchangeRate.setFractionDigits(5);
        this.iExchangeRate.setText("0,00");
        jPanel2.add(this.iExchangeRate, new GridConstraints(1, 1, 1, 1, 0, 0, 3, 3,
                new Dimension(100, -1), new Dimension(100, -1), new Dimension(-1, 20)));
        this.iLabel2 = new JLabel();
        this.iLabel2.setText("Label");
        jPanel2.add(this.iLabel2, new GridConstraints(1, 2, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(1, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
