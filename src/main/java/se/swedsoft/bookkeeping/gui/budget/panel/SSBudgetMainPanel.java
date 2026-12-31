/*
 * 2005-2010
 * $Id$
 */
package se.swedsoft.bookkeeping.gui.budget.panel;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.GuiNumbers;


import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSBudget;
import se.swedsoft.bookkeeping.gui.budget.util.SSBudgetTableModels;
import se.swedsoft.bookkeeping.gui.budget.util.SSMonthlyTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBoxOld;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellRenderer;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;


/**
 *
 */
public class SSBudgetMainPanel {

    private JPanel iPanel;

    private SSDefaultTableModel<SSAccount> iBudgetTableModel;

    private SSMonthlyTableModel            iMonthlyTableModel;

    private SSTable iBudgetTable;

    private SSTable iMonthlyTable;

    private JTextField iAccountDescription;

    private JTabbedPane iTabbedPane;

    private SSAccount iCurrentAccount;

    private SSBudget  iBudget;

    private SSTableComboBoxOld<SSAccount>iAccountNumber;

    private JTextField iSumTextField;

    /**
     * Default constructor.
     * @param pBudget
     */
    public SSBudgetMainPanel(SSBudget pBudget) {
        iBudget = pBudget;
        initializeUi();
        iBudgetTableModel = SSBudgetTableModels.createBudgetTableModel(pBudget);
        iMonthlyTableModel = SSBudgetTableModels.createMonthlyTableModel(pBudget, null);

        final List<SSAccount> iAccounts = pBudget.getAccounts();

        // Get the available accounts.
        SSDefaultTableModel<SSAccount> iModel = new SSDefaultTableModel<>(
                iAccounts) {

            @Override
            public Class<?> getType() {
                return SSAccount.class;
            }

            @Override
            public Object getValueAt(int rowIndex, int columnIndex) {

                SSAccount account = getObject(rowIndex);
                Object value = null;

                switch (columnIndex) {
                case 0:
                    value = account.getNumber();
                    break;

                case 1:
                    value = account.getDescription();
                    break;
                }
                return value;
            }
        };

        iModel.addColumn(SSBundle.getBundle().getString("accounttable.column.1"));
        iModel.addColumn(SSBundle.getBundle().getString("accounttable.column.2"));

        iAccountNumber.setModel(iModel);
        iAccountNumber.setSearchColumns(0);
        iAccountNumber.setColumnWidths(60, 270);

        iAccountNumber.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount selected) {
                iMonthlyTable.removeEditor();

                setCurrentAccount(selected);
            }
        });

        iBudgetTable.setModel(iBudgetTableModel);

        iBudgetTable.getColumnModel().getColumn(0).setPreferredWidth(60);
        iBudgetTable.getColumnModel().getColumn(1).setPreferredWidth(600);
        iBudgetTable.getColumnModel().getColumn(2).setPreferredWidth(120);

        iBudgetTable.getColumnModel().getColumn(2).setCellRenderer(
                new SSBigDecimalCellRenderer(2, true));
        iBudgetTable.getColumnModel().getColumn(2).setCellEditor(
                new SSBigDecimalCellEditor(2));

        iMonthlyTable.setDefaultEditor(BigDecimal.class, new SSBigDecimalCellEditor(2));
        iMonthlyTable.setModel(iMonthlyTableModel);

        iMonthlyTable.getColumnModel().getColumn(0).setMaxWidth(60);
        iMonthlyTable.getColumnModel().getColumn(1).setCellRenderer(
                new SSBigDecimalCellRenderer(2, true));
        iMonthlyTable.getColumnModel().getColumn(1).setCellEditor(
                new SSBigDecimalCellEditor(2));

        iBudgetTable.getSelectionModel().addListSelectionListener(
                e -> {


                        if (iBudgetTable.getSelectedRowCount() > 0) {

                            SSAccount account = iBudgetTableModel.getObject(
                                    iBudgetTable.getSelectedRow());

                            if (account != null) {
                                setCurrentAccount(account);
                            }
                        }

                    });

        iBudgetTable.addMouseListener(new MouseListener() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && iBudgetTable.getSelectedColumn() != 2) {
                    iTabbedPane.setSelectedIndex(1);
                }
            }

            public void mousePressed(MouseEvent e) {}

            public void mouseReleased(MouseEvent e) {}

            public void mouseEntered(MouseEvent e) {}

            public void mouseExited(MouseEvent e) {}
        });

        iBudgetTableModel.addTableModelListener(e -> updateSumLabel());
        iMonthlyTableModel.addTableModelListener(e -> updateSumLabel());
        updateSumLabel();
    }

    /**
     *
     * @param pAccount
     */
    private void setCurrentAccount(SSAccount pAccount) {
        iCurrentAccount = pAccount;

        iMonthlyTableModel.setAccount(pAccount);

        updateSumLabel();

        iAccountDescription.setText(pAccount.getDescription());

        iAccountNumber.setSelected(pAccount);
    }

    /**
     *
     */
    private void updateSumLabel() {
        NumberFormat format = GuiNumbers.format();

        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        format.setGroupingUsed(true);

        if (iCurrentAccount == null) {
            iSumTextField.setText(format.format(0));
        } else {
            BigDecimal value = iBudget.getSumForAccount(iCurrentAccount);

            if (value == null) {
                iSumTextField.setText(format.format(0));
            } else {
                iSumTextField.setText(format.format(value));
            }
        }
    }

    /**
     * Returns the panel.
     *
     * @return The main panel.
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     *
     * @return the budget
     */
    public SSBudget getBudget() {
        return iBudget;
    }

    public void setBudget(SSBudget pBudget) {
        iBudget = pBudget;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.budget.panel.SSBudgetMainPanel");
        sb.append("{iAccountDescription=").append(iAccountDescription);
        sb.append(", iAccountNumber=").append(iAccountNumber);
        sb.append(", iBudget=").append(iBudget);
        sb.append(", iBudgetTable=").append(iBudgetTable);
        sb.append(", iBudgetTableModel=").append(iBudgetTableModel);
        sb.append(", iCurrentAccount=").append(iCurrentAccount);
        sb.append(", iMonthlyTable=").append(iMonthlyTable);
        sb.append(", iMonthlyTableModel=").append(iMonthlyTableModel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iSumTextField=").append(iSumTextField);
        sb.append(", iTabbedPane=").append(iTabbedPane);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.iPanel.setFocusTraversalPolicyProvider(false);
        this.iTabbedPane = new JTabbedPane();
        this.iTabbedPane.setFocusTraversalPolicyProvider(true);
        this.iTabbedPane.setInheritsPopupMenu(true);
        this.iTabbedPane.setTabPlacement(1);
        this.iPanel.add(this.iTabbedPane, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 7,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        ((Component)jPanel2).setEnabled(true);
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("budgetframe.panel.resultatbudget.title"), null, jPanel2, null);
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iBudgetTable = new SSTable();
        ((Component)this.iBudgetTable).setEnabled(true);
        jScrollPane.setViewportView(this.iBudgetTable);
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        ((Component)jPanel3).setEnabled(true);
        jPanel3.setRequestFocusEnabled(false);
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("budgetframe.panel.monthlydistribution.title"), null, jPanel3, null);
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(1, 4, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel4.setInheritsPopupMenu(true);
        jPanel3.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 1, 1,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("budgetframe.monthlytable.account"));
        jPanel4.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel4.add(spacer, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iAccountDescription = new JTextField();
        this.iAccountDescription.setEditable(false);
        this.iAccountDescription.setFocusTraversalPolicyProvider(true);
        jPanel4.add(this.iAccountDescription, new GridConstraints(0, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(300, -1), null));
        this.iAccountNumber = new SSTableComboBoxOld<>();
        this.iAccountNumber.setFocusTraversalPolicyProvider(true);
        this.iAccountNumber.setInheritsPopupMenu(true);
        jPanel4.add(this.iAccountNumber, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 1,
                null, new Dimension(80, -1), new Dimension(-1, 20)));
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel3.add(jScrollPane2, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iMonthlyTable = new SSTable();
        jScrollPane2.setViewportView(this.iMonthlyTable);
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(1, 3, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel3.add(jPanel5, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("budgetframe.monthlytable.sum"));
        jLabel2.setVerticalAlignment(1);
        jLabel2.setVerticalTextPosition(1);
        jPanel5.add(jLabel2, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer2 = new Spacer();
        jPanel5.add(spacer2, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iSumTextField = new JTextField();
        this.iSumTextField.setEditable(false);
        ((Component)this.iSumTextField).setEnabled(true);
        this.iSumTextField.setFocusTraversalPolicyProvider(true);
        this.iSumTextField.setHorizontalAlignment(4);
        this.iSumTextField.setText("122");
        jPanel5.add(this.iSumTextField, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(100, -1), new Dimension(100, -1)));
    }
}
