/*
 * 2005-2010
 * $Id$
 */
package se.swedsoft.bookkeeping.gui.ownreport.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.common.SSHeadingType;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportAccountRow;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportAccountTableModel;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportMonthlyTableModel;
import se.swedsoft.bookkeeping.gui.ownreport.util.SSOwnReportRowTableModel;
import se.swedsoft.bookkeeping.gui.project.util.SSProjectTableModel;
import se.swedsoft.bookkeeping.gui.resultunit.util.SSResultUnitTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSInputVerifier;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSValidationDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellEditor;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSBigDecimalCellRenderer;

import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;


/**
 *
 */
public class SSOwnReportPanel {

    private JPanel iPanel;

    private SSTable iHeadingTable;
    private SSOwnReportRowTableModel iHeadingTableModel;

    private SSTable iAccountTable;
    private SSOwnReportAccountTableModel iAccountTableModel;

    private SSTable iMonthlyTable;
    private SSOwnReportMonthlyTableModel iMonthlyTableModel;

    private JTabbedPane iTabbedPane;

    private JTextField iName;

    private SSButton iAddRowButton;
    private SSTableComboBox<SSOwnReportRow> iHeadingComboBox;
    private SSTableComboBox<SSAccount> iAccountComboBox;
    private SSTableComboBox<SSNewProject> iProjectComboBox;
    private SSTableComboBox<SSNewResultUnit> iResultUnitComboBox;
    SSOwnReport iOwnReport;

    SSInputVerifier iInputVerifier;

    private SSButtonPanel iButtonPanel;

    List<SSOwnReportRow> iOwnReportRows;

    /**
     * Default constructor.
     * @param pOwnReport
     */
    public SSOwnReportPanel(SSOwnReport pOwnReport) {
        iOwnReport = pOwnReport;
        initializeUi();
        iOwnReportRows = iOwnReport.getHeadings();

        iName.setText(iOwnReport.getName());

        iInputVerifier = new SSInputVerifier();
        iInputVerifier.add(iName);


        iHeadingTable.setColorReadOnly(true);
        iHeadingTable.setColumnSortingEnabled(false);
        iHeadingTable.setSingleSelect();

        iHeadingTableModel = new SSOwnReportRowTableModel();
        iHeadingTableModel.addColumn(SSOwnReportRowTableModel.COLUMN_TYPE, true);
        iHeadingTableModel.addColumn(SSOwnReportRowTableModel.COLUMN_HEADING, true);
        iHeadingTableModel.setObjects(iOwnReportRows);
        iHeadingTableModel.setupTable(iHeadingTable);

        iHeadingComboBox.setModel(SSOwnReportRowTableModel.getDropDownModel());
        iHeadingComboBox.setSearchColumns(0);
        iHeadingComboBox.setAllowCustomValues(false);

        iAccountComboBox.setModel(SSAccountTableModel.getDropDownModel(getAccounts()));
        iAccountComboBox.setSearchColumns(0, 1);
        iAccountComboBox.setAllowCustomValues(false);

        iProjectComboBox.setModel(SSProjectTableModel.getDropDownModel());
        iProjectComboBox.setSearchColumns(0, 1);
        iProjectComboBox.setAllowCustomValues(false);
        iProjectComboBox.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSNewProject iProject) {
                if (iProject != null) {
                    iResultUnitComboBox.setSelected(null);
                }
            }
        });
        iProjectComboBox.setSelected(
                SSDB.getInstance().getProject(iOwnReport.getProjectNr()).orElse(null));
        iProjectComboBox.getComponent(0).addKeyListener(
                new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE
                        || e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    iProjectComboBox.setSelected(null);
                }
            }
        });

        iResultUnitComboBox.setModel(SSResultUnitTableModel.getDropDownModel());
        iResultUnitComboBox.setSearchColumns(0, 1);
        iResultUnitComboBox.setAllowCustomValues(false);
        iResultUnitComboBox.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSNewResultUnit iResultUnit) {
                if (iResultUnit != null) {
                    iProjectComboBox.setSelected(null);
                }
            }
        });
        iResultUnitComboBox.setSelected(
                SSDB.getInstance().getResultUnit(iOwnReport.getResultUnitNr()).orElse(null));
        iResultUnitComboBox.getComponent(0).addKeyListener(
                new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE
                        || e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    iResultUnitComboBox.setSelected(null);
                }
            }
        });

        iHeadingTable.addSelectionDependentComponent(iAddRowButton);

        iAccountTable.setColorReadOnly(true);
        iAccountTable.setColumnSortingEnabled(false);
        iAccountTable.setSingleSelect();

        iAccountTableModel = new SSOwnReportAccountTableModel();
        iAccountTableModel.addColumn(SSOwnReportAccountTableModel.COLUMN_ACCOUNT, true);
        iAccountTableModel.addColumn(SSOwnReportAccountTableModel.COLUMN_DESCRIPTION,
                false);
        iAccountTableModel.addColumn(SSOwnReportAccountTableModel.COLUMN_BUDGET, true);
        iAccountTableModel.setupTable(iAccountTable);
        iAccountTable.setEnabled(false);

        iMonthlyTable.setColorReadOnly(true);
        iMonthlyTable.setColumnSortingEnabled(false);
        iMonthlyTable.setSingleSelect();

        iMonthlyTableModel = new SSOwnReportMonthlyTableModel(null, iOwnReportRows);

        List<SSMonth> iMonths = SSMonth.splitYearIntoMonths(
                SSDB.getInstance().getCurrentYear());

        iMonthlyTableModel = new SSOwnReportMonthlyTableModel(null, iOwnReportRows);
        iMonthlyTableModel.addColumn(
                SSBundle.getBundle().getString("ownreport.monthtable.column.1"));
        iMonthlyTableModel.addColumn(
                SSBundle.getBundle().getString("ownreport.monthtable.column.2"));

        Collections.sort(iMonths, (o1, o2) -> o1.getLocalFrom().compareTo(o2.getLocalFrom()));
        iMonthlyTableModel.setObjects(iMonths);
        iMonthlyTable.setModel(iMonthlyTableModel);

        iMonthlyTable.getColumnModel().getColumn(0).setMaxWidth(75);
        iMonthlyTable.getColumnModel().getColumn(1).setMaxWidth(100);
        iMonthlyTable.getColumnModel().getColumn(1).setCellRenderer(
                new SSBigDecimalCellRenderer(2, true));
        iMonthlyTable.getColumnModel().getColumn(1).setCellEditor(
                new SSBigDecimalCellEditor(2));

        new SSDeleteAction(iHeadingTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSOwnReportRow iSelected = iHeadingTableModel.getSelectedRow(iHeadingTable);

                if (iSelected != null) {

                    SSQueryDialog dialog = new SSQueryDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "tenderframe.deleterow",
                            iSelected.toString());

                    if (dialog.getResponce() != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iHeadingTableModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        new SSDeleteAction(iAccountTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSOwnReportAccountRow iSelected = iAccountTableModel.getSelectedRow(
                        iAccountTable);

                if (iSelected != null) {

                    SSQueryDialog dialog = new SSQueryDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "tenderframe.deleterow",
                            iSelected.toString());

                    if (dialog.getResponce() != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iAccountTableModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        iAddRowButton.addActionListener(e -> {

                int selected = iHeadingTable.getSelectedRow();
                List<SSOwnReportRow> iObjects = iHeadingTableModel.getObjects();

                iObjects.add(selected, new SSOwnReportRow());
                iHeadingTableModel.fireTableDataChanged();

            });

        iTabbedPane.addChangeListener(
                e -> {

                        switch (iTabbedPane.getSelectedIndex()) {
                        case 0:
                            break;

                        case 1:
                            for (SSOwnReportRow iRow : iOwnReportRows) {
                                if (!iHeadingComboBox.getModel().getObjects().contains(iRow)
                                        && iRow.getType() == SSHeadingType.HEADING2) {
                                    iHeadingComboBox.getModel().add(iRow);
                                }
                            }
                            iHeadingComboBox.getModel().fireTableDataChanged();

                            break;

                        case 2:
                            iAccountComboBox.setModel(
                                    SSAccountTableModel.getDropDownModel(getAccounts()));
                            break;
                        }

                    });

        iHeadingComboBox.addSelectionListener(
                new SSSelectionListener<>() {
            public void selected(SSOwnReportRow selected) {
                if (selected != null) {
                    if (selected.getHeading() != null
                            && selected.getHeading().length() != 0) {
                        iAccountTable.setEnabled(true);
                    } else {
                        iAccountTable.setEnabled(false);
                    }

                    iAccountTableModel.setObjects(selected.getAccountRows());
                } else {
                    iAccountTable.setEnabled(false);
                }
            }
        });

        iAccountComboBox.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount iAccount) {
                iMonthlyTableModel.setAccount(iAccount);
            }
        });
    }

    public SSOwnReport getOwnReport() {
        iOwnReport.setName(iName.getText());

        if (iProjectComboBox.getText() != null && iProjectComboBox.getText().length() != 0) {
            iOwnReport.setProjectNr(iProjectComboBox.getText());
        } else {
            iOwnReport.setProjectNr(null);
        }

        if (iResultUnitComboBox.getText() != null
                && iResultUnitComboBox.getText().length() != 0) {
            iOwnReport.setResultUnitNr(iResultUnitComboBox.getText());
        } else {
            iOwnReport.setResultUnitNr(null);
        }

        iOwnReport.setHeadings(iOwnReportRows);

        return iOwnReport;
    }

    public boolean isValid() {
        if (iInputVerifier.isValid()) {
            return true;
        }
        return SSValidationDialog.showIfInvalid(iPanel, "Rapporten", java.util.List.of("Namn saknas."));
    }

    /**
     * Returns the panel.
     *
     * @return The main panel.
     */
    public JPanel getPanel() {
        return iPanel;
    }

    public void addOkAction(ActionListener al) {
        iButtonPanel.addOkActionListener(al);
    }

    public void addCancelAction(ActionListener al) {
        iButtonPanel.addCancelActionListener(al);
    }

    public List<SSAccount> getAccounts() {
        List<SSAccount> iAccounts = new LinkedList<>();

        for (SSOwnReportRow iRow : iOwnReportRows) {
            for (SSOwnReportAccountRow iAccountRow : iRow.getAccountRows()) {
                if (iAccountRow.getAccount() != null) {
                    iAccounts.add(iAccountRow.getAccount());
                }
            }
        }
        return iAccounts;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.ownreport.panel.SSOwnReportPanel");
        sb.append("{iAccountComboBox=").append(iAccountComboBox);
        sb.append(", iAccountTable=").append(iAccountTable);
        sb.append(", iAccountTableModel=").append(iAccountTableModel);
        sb.append(", iAddRowButton=").append(iAddRowButton);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iHeadingComboBox=").append(iHeadingComboBox);
        sb.append(", iHeadingTable=").append(iHeadingTable);
        sb.append(", iHeadingTableModel=").append(iHeadingTableModel);
        sb.append(", iInputVerifier=").append(iInputVerifier);
        sb.append(", iMonthlyTable=").append(iMonthlyTable);
        sb.append(", iMonthlyTableModel=").append(iMonthlyTableModel);
        sb.append(", iName=").append(iName);
        sb.append(", iOwnReport=").append(iOwnReport);
        sb.append(", iOwnReportRows=").append(iOwnReportRows);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProjectComboBox=").append(iProjectComboBox);
        sb.append(", iResultUnitComboBox=").append(iResultUnitComboBox);
        sb.append(", iTabbedPane=").append(iTabbedPane);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.iPanel.setFocusTraversalPolicyProvider(false);
        this.iTabbedPane = new JTabbedPane();
        this.iTabbedPane.setFocusTraversalPolicyProvider(true);
        this.iTabbedPane.setInheritsPopupMenu(true);
        this.iTabbedPane.setTabPlacement(1);
        this.iPanel.add(this.iTabbedPane, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 7,
                null, new Dimension(200, 200), null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        ((Component)jPanel2).setEnabled(true);
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("ownreportpanel.tab1"), null, jPanel2, null);
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iHeadingTable = new SSTable();
        ((Component)this.iHeadingTable).setEnabled(true);
        jScrollPane.setViewportView(this.iHeadingTable);
        this.iAddRowButton = new SSButton();
        this.iAddRowButton.setIconName("ICON_BOTTOM16");
        this.iAddRowButton.setToolTipText("L\u00e4gg till rad ovanf\u00f6r markerad");
        jPanel2.add(this.iAddRowButton, new GridConstraints(0, 0, 1, 1, 4, 0, 3, 3,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        ((Component)jPanel3).setEnabled(true);
        jPanel3.setRequestFocusEnabled(false);
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("ownreportpanel.tab2"), null, jPanel3, null);
        JScrollPane jScrollPane2 = new JScrollPane();
        jPanel3.add(jScrollPane2, new GridConstraints(1, 0, 1, 2, 0, 3, 7, 7,
                null, null, null));
        this.iAccountTable = new SSTable();
        jScrollPane2.setViewportView(this.iAccountTable);
        this.iHeadingComboBox = new SSTableComboBox<>();
        jPanel3.add(this.iHeadingComboBox, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(250, -1), null, null));
        JLabel jLabel = new JLabel();
        jLabel.setText("Rubrik:");
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iTabbedPane.addTab(SSBundle.getBundle().getString("ownreportpanel.tab4"), null, jPanel4, null);
        JScrollPane jScrollPane3 = new JScrollPane();
        jPanel4.add(jScrollPane3, new GridConstraints(1, 0, 1, 2, 0, 3, 7, 7,
                null, null, null));
        this.iMonthlyTable = new SSTable();
        jScrollPane3.setViewportView(this.iMonthlyTable);
        this.iAccountComboBox = new SSTableComboBox<>();
        ((Component)this.iAccountComboBox).setEnabled(true);
        jPanel4.add(this.iAccountComboBox, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(75, -1), null, new Dimension(75, -1)));
        JLabel jLabel2 = new JLabel();
        jLabel2.setText("Konto:");
        jPanel4.add(jLabel2, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 4, 0, 7, 1,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(3, 4, new Insets(5, 5, 5, 0), -1, -1, false, false));
        this.iPanel.add(jPanel5, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel5.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("ownreportpanel.name"));
        jPanel5.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iName = new JTextField();
        jPanel5.add(this.iName, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(200, -1), new Dimension(150, -1), new Dimension(200, -1)));
        JLabel jLabel4 = new JLabel();
        jLabel4.setText("Projekt:");
        jPanel5.add(jLabel4, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        jLabel5.setText("Resultatenhet:");
        jPanel5.add(jLabel5, new GridConstraints(2, 0, 1, 1, 4, 0, 0, 0,
                null, null, null));
        this.iProjectComboBox = new SSTableComboBox<>();
        jPanel5.add(this.iProjectComboBox, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(75, -1), null, new Dimension(75, -1)));
        this.iResultUnitComboBox = new SSTableComboBox<>();
        jPanel5.add(this.iResultUnitComboBox, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(75, -1), null, new Dimension(75, -1)));
    }
}
