package se.swedsoft.bookkeeping.gui.util.dialogs;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.math.BigDecimal;


/**
 * $Id$
 *
 */
public class SSCurrencyDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JTextField iDescription;

    private JTextField iName;

    private SSBigDecimalTextField iExchangeRate;

    /**
     * @param iFrame
     */
    public SSCurrencyDialog(JFrame iFrame) {
        super(iFrame, SSBundle.getBundle().getString("currencydialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.getCancelButton().setVerifyInputWhenFocusTarget(false);
        iButtonPanel.addOkActionListener(e -> {
            if (iExchangeRate.commitNumber()) closeDialog(JOptionPane.OK_OPTION);
        });

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

        getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        setLocationRelativeTo(iFrame);
    }

    /**
     * @param iDialog
     */
    public SSCurrencyDialog(JDialog iDialog) {
        super(iDialog, SSBundle.getBundle().getString("currencydialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.getCancelButton().setVerifyInputWhenFocusTarget(false);
        iButtonPanel.addOkActionListener(e -> {
            if (iExchangeRate.commitNumber()) closeDialog(JOptionPane.OK_OPTION);
        });

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));
        setLocationRelativeTo(iDialog);
    }

    // /////////////////////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    @Override
    public String getName() {
        return iName.getText();
    }

    /**
     *
     * @param iName
     */
    @Override
    public void setName(String iName) {
        this.iName.setText(iName);
    }

    // /////////////////////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getDescription() {
        return iDescription.getText();
    }

    /**
     *
     * @param iDescription
     */
    public void setDescription(String iDescription) {
        this.iDescription.setText(iDescription);
    }

    // /////////////////////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public BigDecimal getExchangeRate() {
        return iExchangeRate.getValue();
    }

    /**
     *
     * @param iValue
     */
    public void setExchangeRate(BigDecimal iValue) {
        iExchangeRate.setValue(iValue);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.util.dialogs.SSCurrencyDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iExchangeRate=").append(iExchangeRate);
        sb.append(", iName=").append(iName);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("currencydialog.name"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("currencydialog.description"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iName = new JTextField();
        jPanel2.add(this.iName, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(80, -1), new Dimension(80, -1)));
        this.iDescription = new JTextField();
        jPanel2.add(this.iDescription, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iExchangeRate = new SSBigDecimalTextField();
        this.iExchangeRate.setEditable(true);
        this.iExchangeRate.setFractionDigits(5);
        this.iExchangeRate.setText("1,0000");
        jPanel2.add(this.iExchangeRate, new GridConstraints(2, 1, 1, 1, 8, 0, 1, 3,
                new Dimension(120, -1), new Dimension(120, -1), new Dimension(120, -1)));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("currencydialog.exchangerate"));
        jPanel2.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
