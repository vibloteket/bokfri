package se.swedsoft.bookkeeping.gui.accountplans.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSAccountPlan;
import se.swedsoft.bookkeeping.data.SSAccountPlanType;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.accountplans.dialog.SSImportAccountplanDialog;
import se.swedsoft.bookkeeping.gui.accountplans.util.SSAccountPlanRowTableModel;
import se.swedsoft.bookkeeping.gui.accountplans.util.SSAccountPlanTypeModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.graphics.SSIcon;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;


/**
 * Date: 2006-feb-13
 * Time: 13:50:23
 */
public class SSAccountPlanPanel {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    protected JTextField iName;

    protected JTextField iBase;

    protected JLabel iBaseLabel;

    protected JTextField iAssessementYear;

    protected SSTableComboBox<SSAccountPlanType> iType;

    protected SSButton iImportFields;

    private SSTable iTable;

    private SSAccountPlan iAccountPlan;

    private SSAccountPlanRowTableModel iModel;

    private JButton iDeleteRowButton;

    private SSInputVerifier iInputVerifier;

    /**
     *
     * @param iMainFrame
     */
    public SSAccountPlanPanel(final SSMainFrame iMainFrame) {
        initializeUi();
        iModel = new SSAccountPlanRowTableModel();
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_ACTIVE, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_NUMBER, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_DESCRIPTION, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_VATCODE, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_SRUCODE, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_REPORTCODE, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_PROJECT, true);
        iModel.addColumn(SSAccountPlanRowTableModel.COLUMN_RESULTUNIT, true);

        iModel.setupTable(iTable);

        iDeleteRowButton.setIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.NORMAL));
        iDeleteRowButton.setDisabledIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.DISABLED));
        iDeleteRowButton.setRolloverIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.HIGHLIGHTED));

        // The traversal action.
        Action iTraversal = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                int col = iTable.getSelectedColumn();
                int row = iTable.getSelectedRow();

                if (iTable.isEditing()) {
                    col = iTable.getEditingColumn();
                    row = iTable.getEditingRow();

                    if (!iTable.getCellEditor(row, col).stopCellEditing()) {
                        return;
                    }
                }

                if (col >= 0 && col <= 4) {
                    iTable.changeSelection(row, col + 1, false, false);
                }
                if (col == 5) {
                    iTable.changeSelection(row + 1, 1, false, false);
                }
            }
        };
        // The delete action.
        Action iDelete = new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (iTable.isEditing()) {
                    return;
                }

                List<SSAccount> iSelected = iModel.getSelectedRows(iTable);

                if (iSelected != null) {
                    int col = iTable.getSelectedColumn();
                    int row = iTable.getSelectedRow();

                    if (SSQueryDialog.showDialog(iMainFrame, SSBundle.getBundle(),
                            "accountplanpanel.delete")
                            != JOptionPane.YES_OPTION) {
                        return;
                    }

                    iModel.delete(iSelected);

                    iTable.changeSelection(row - 1, col, false, false);
                }
            }
        };

        iTable.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0),
                "ENTER_TRAVERSAL");
        iTable.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0),
                "DELETE_ROW");

        iTable.getActionMap().put("ENTER_TRAVERSAL", iTraversal);
        iTable.getActionMap().put("DELETE_ROW", iDelete);

        iModel.addTableModelListener(e -> {

                if (iTable.getSelectedColumn() == -1) {
                    iTable.setColumnSelectionInterval(1, 1);
                }

            });

        iDeleteRowButton.setEnabled(false);
        iTable.addSelectionListener(e -> iDeleteRowButton.setEnabled(iTable.getSelectedRowCount() > 0));

        iDeleteRowButton.addActionListener(iDelete);

        iType.setModel(SSAccountPlanTypeModel.getDropDownModel());

        iImportFields.addActionListener(
                e -> {

                        SSImportAccountplanDialog iDialog = new SSImportAccountplanDialog(
                                iMainFrame);

                        iDialog.setLocationRelativeTo(iMainFrame);
                        iDialog.setVisible(true);

                        if (iDialog.getModalResult() != JOptionPane.OK_OPTION) {
                            return;
                        }

                        SSAccountPlan iSelected = iDialog.geAccountPlan();

                        if (iSelected != null) {
                            getAccountPlan();

                            if (iDialog.isSRUSelected()) {
                                iAccountPlan.importSRUCodesFrom(iSelected);
                            }
                            if (iDialog.isVATSelected()) {
                                iAccountPlan.importVATCodesFrom(iSelected);
                            }
                            if (iDialog.isRECSelected()) {
                                iAccountPlan.importReportCodesFrom(iSelected);
                            }

                            setAccountPlan(iAccountPlan);
                        }

                    });

        iInputVerifier = new SSInputVerifier();
        iInputVerifier.add(iName);


        SwingUtilities.invokeLater(() -> iName.requestFocusInWindow());

        iName.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iAssessementYear.requestFocusInWindow());
                }
            }
        });

        iAssessementYear.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iType.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iButtonPanel.getOkButton().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    SwingUtilities.invokeLater(() -> iButtonPanel.getCancelButton().requestFocusInWindow());
                }
            }
        });

        iButtonPanel.getCancelButton().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                    SwingUtilities.invokeLater(() -> iButtonPanel.getOkButton().requestFocusInWindow());
                }
            }
        });
    }

    /**
     *
     * @return The selected row
     */
    protected SSAccount getSelectedRow() {
        int selected = iTable.getSelectedRow();

        return selected < 0 ? null : iModel.getObject(selected);
    }

    /**
     *
     * @param pAccountPlan
     */
    public void setAccountPlan(SSAccountPlan pAccountPlan) {
        iAccountPlan = pAccountPlan;

        iModel.setObjects(pAccountPlan.getAccounts());

        iName.setText(pAccountPlan.getName());
        iBase.setText(pAccountPlan.getBaseName());
        iType.setSelected(pAccountPlan.getType());
        iAssessementYear.setText(pAccountPlan.getAssessementYear());
    }

    /**
     *
     * @return The current accountplan
     */
    public SSAccountPlan getAccountPlan() {
        iAccountPlan.setName(iName.getText());
        iAccountPlan.setType(iType.getSelected());
        iAccountPlan.setAssessementYear(iAssessementYear.getText());

        Set<SSAccount> iAccounts = new HashSet<>(iAccountPlan.getAccounts());

        iAccountPlan.setAccounts(new LinkedList<>(iAccounts));

        return iAccountPlan;
    }

    /**
     *
     * @return  The main panel
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     *
     * @param e
     */
    public void addOkAction(ActionListener e) {
        iButtonPanel.addOkActionListener(e);
    }

    /**
     *
     * @param e
     */
    public void addCancelAction(ActionListener e) {
        iButtonPanel.addCancelActionListener(e);
    }

    /**
     *
     * @param iShowBase
     */
    public void setShowBase(boolean iShowBase) {
        iBase.setVisible(iShowBase);
        iBaseLabel.setVisible(iShowBase);
    }

    public boolean isValid() {
        if (iInputVerifier.isValid()) {
            return true;
        }
        return SSValidationDialog.showIfInvalid(iPanel, "Kontoplanen", java.util.List.of("Namn saknas."));
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.accountplans.panel.SSAccountPlanPanel");
        sb.append("{iAccountPlan=").append(iAccountPlan);
        sb.append(", iAssessementYear=").append(iAssessementYear);
        sb.append(", iBase=").append(iBase);
        sb.append(", iBaseLabel=").append(iBaseLabel);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iDeleteRowButton=").append(iDeleteRowButton);
        sb.append(", iImportFields=").append(iImportFields);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iModel=").append(iModel);
        sb.append(", iName=").append(iName);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTable=").append(iTable);
        sb.append(", iType=").append(iType);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), 4, 4, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(3, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(5, 4, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 3, 5, 1, 5, 2, 3, 7,
                null, null, null));
        this.iImportFields = new SSButton();
        this.iImportFields.setHorizontalAlignment(0);
        this.iImportFields.setIconName("ICON_IMPORT");
        SwingText.setButton(this.iImportFields, SSBundle.getBundle().getString("accountplanframe.importfield"));
        this.iImportFields.setToolTipText(SSBundle.getBundle().getString("accountplanframe.importfield.tooltip"));
        jPanel3.add(this.iImportFields, new GridConstraints(0, 0, 1, 1, 4, 0, 3, 0,
                null, new Dimension(130, -1), new Dimension(-1, 28)));
        Spacer spacer = new Spacer();
        jPanel3.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.iDeleteRowButton = new JButton();
        SwingText.setButton(this.iDeleteRowButton, SSBundle.getBundle().getString("accountplanframe.deleterow"));
        this.iDeleteRowButton.setToolTipText(SSBundle.getBundle().getString("voucherpanel.deleterow"));
        jPanel3.add(this.iDeleteRowButton, new GridConstraints(2, 0, 1, 1, 4, 0, 3, 0,
                null, new Dimension(130, -1), new Dimension(-1, 28)));
        Spacer spacer2 = new Spacer();
        jPanel2.add(spacer2, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("accountplanpanel.name"));
        jPanel2.add(jLabel2, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iName = new JTextField();
        jPanel2.add(this.iName, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(300, -1), null));
        this.iBaseLabel = new JLabel();
        SwingText.setLabel(this.iBaseLabel, SSBundle.getBundle().getString("accountplanpanel.base"));
        jPanel2.add(this.iBaseLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iBase = new JTextField();
        this.iBase.setEditable(false);
        jPanel2.add(this.iBase, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(300, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("accountplanpanel.assessementyear"));
        jPanel2.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iAssessementYear = new JTextField();
        jPanel2.add(this.iAssessementYear, new GridConstraints(2, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("accountplanpanel.type"));
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iType = new SSTableComboBox<>();
        jPanel2.add(this.iType, new GridConstraints(3, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(150, -1), null));
        Spacer spacer3 = new Spacer();
        jPanel2.add(spacer3, new GridConstraints(4, 1, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
    }
}
