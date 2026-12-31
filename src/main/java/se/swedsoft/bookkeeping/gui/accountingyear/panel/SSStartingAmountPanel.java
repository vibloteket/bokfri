package se.swedsoft.bookkeeping.gui.accountingyear.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.gui.accountingyear.util.SSStartingAmountTableModel;
import se.swedsoft.bookkeeping.gui.util.components.SSCurrencyTextField;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellRenderer;

import javax.swing.*;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import java.awt.*;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


/**
 * Date: 2006-feb-15
 * Time: 15:59:52
 */
public class SSStartingAmountPanel {

    private JPanel iPanel;

    private SSTable iTable;

    private Map<SSAccount, BigDecimal> iInBalance;

    private SSDefaultTableModel<SSAccount> iModel;

    private SSCurrencyTextField iSumField;

    public SSStartingAmountPanel() {
        initializeUi();
        iInBalance = new HashMap<>();

        iModel = new SSStartingAmountTableModel(iInBalance);

        iTable.setModel(iModel);

        // Set some basic table widths.
        iTable.getColumnModel().getColumn(0).setPreferredWidth(55);
        iTable.getColumnModel().getColumn(0).setMaxWidth(70);
        iTable.getColumnModel().getColumn(0).setMinWidth(50);

        iTable.getColumnModel().getColumn(1).setPreferredWidth(250);

        iTable.getColumnModel().getColumn(2).setPreferredWidth(100);
        iTable.getColumnModel().getColumn(2).setMinWidth(60);
        // iTable.getColumnModel().getColumn(2).setMaxWidth(150);

        iTable.setDefaultEditor(BigDecimal.class, new SSBigDecimalCellEditor(2));
        iTable.setDefaultRenderer(BigDecimal.class, new SSBigDecimalCellRenderer(2));

        // Update the sum if a change occurs in the second column.
        iModel.addTableModelListener(e -> {

                if (e.getColumn() == 2) {
                    updateSumField();
                }

            });

    }

    /**
     *
     * @param pInBalance
     * @param pBalanceAccounts
     */
    public void setInBalance(Map<SSAccount, BigDecimal> pInBalance, List<SSAccount> pBalanceAccounts) {
        iInBalance.clear();

        // Copy monetary amounts without a binary floating-point round trip.
        for (Map.Entry<SSAccount, BigDecimal> ssAccountBigDecimalEntry : pInBalance.entrySet()) {
            iInBalance.put(ssAccountBigDecimalEntry.getKey(),
                    ssAccountBigDecimalEntry.getValue().setScale(2,
                            java.math.RoundingMode.HALF_UP));
        }

        iModel.setObjects(pBalanceAccounts);
        updateSumField();
    }

    /**
     *
     * @param pInBalance
     */
    public void setInBalance(Map<SSAccount, BigDecimal> pInBalance) {
        iInBalance.clear();

        // Copy monetary amounts without a binary floating-point round trip.
        for (Map.Entry<SSAccount, BigDecimal> ssAccountBigDecimalEntry : pInBalance.entrySet()) {
            iInBalance.put(ssAccountBigDecimalEntry.getKey(),
                    ssAccountBigDecimalEntry.getValue().setScale(2,
                            java.math.RoundingMode.HALF_UP));
        }
        updateSumField();
    }

    /**
     *
     * @return
     */
    public Map<SSAccount, BigDecimal> getInBalance() {
        Map<SSAccount, BigDecimal> iResult = new HashMap<>();

        for (Map.Entry<SSAccount, BigDecimal> ssAccountBigDecimalEntry : iInBalance.entrySet()) {
            BigDecimal iValue = ssAccountBigDecimalEntry.getValue();

            if ((iValue != null) && (iValue.signum() != 0)) {
                iResult.put(ssAccountBigDecimalEntry.getKey(), iValue);
            }
        }

        return iResult;
    }

    /**
     *
     */
    private void updateSumField() {
        BigDecimal iSum = new BigDecimal(0);

        // Copy all ammounts
        for (Map.Entry<SSAccount, BigDecimal> ssAccountBigDecimalEntry : iInBalance.entrySet()) {
            BigDecimal iVal = ssAccountBigDecimalEntry.getValue();

            if (iVal == null) {
                iVal = new BigDecimal(0);
                iInBalance.put(ssAccountBigDecimalEntry.getKey(), iVal);
            }
            iSum = iSum.add(iVal);
        }
        iSumField.setValue(iSum);

        if (iSum.signum() == 0) {
            iSumField.setForeground(Color.BLACK);
        } else {
            iSumField.setForeground(Color.RED);
        }
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.accountingyear.panel.SSStartingAmountPanel");
        sb.append("{iInBalance=").append(iInBalance);
        sb.append(", iModel=").append(iModel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iSumField=").append(iSumField);
        sb.append(", iTable=").append(iTable);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, 0, false, false));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 4, new Insets(0, 0, 0, 0), 0, 1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iSumField = new SSCurrencyTextField();
        this.iSumField.setEditable(false);
        jPanel2.add(this.iSumField, new GridConstraints(0, 2, 1, 1, 4, 0, 3, 3,
                new Dimension(120, -1), null, new Dimension(-1, 20)));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("startingammountpanel.sumlabel"));
        jPanel2.add(jLabel, new GridConstraints(0, 1, 1, 1, 0, 0, 0, 0,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel2.add(jPanel3, new GridConstraints(0, 3, 1, 1, 0, 3, 3, 3,
                new Dimension(16, -1), null, new Dimension(16, -1)));
    }
}
