package se.swedsoft.bookkeeping.gui.voucher.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.components.SSCurrencyTextField;
import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.data.*;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.data.util.SSConfig;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSBigDecimalTextField;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.graphics.SSIcon;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSTraversalAction;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherRowTableModel;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherVerifier;
import se.swedsoft.bookkeeping.gui.voucher.util.VoucherAmountCellEditor;
import se.swedsoft.bookkeeping.gui.vouchertemplate.util.SSVoucherTemplateTableModel;

import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;


/**
 * Date: 2006-feb-03
 * Time: 14:01:30
 */
public class SSVoucherPanel implements TableModelListener, ListSelectionListener {

    private JPanel iPanel;

    protected SSTable iTable;

    protected JFormattedTextField iNumber;

    protected SSTableComboBox<SSVoucherTemplate> iDescription;

    protected JCheckBox iStoreAsTemplate;

    protected SSDateChooser iDate;

    protected JButton iMarkRowButton;

    protected JButton iDeleteRowButton;

    protected JFormattedTextField iDebetSum;

    protected JFormattedTextField iCreditSum;

    protected JFormattedTextField iDifference;

    protected JLabel iErrorLabel;

    private JLabel amountMessage;

    protected SSButton iOkButton;

    protected SSButton iCancelButton;

    // The current voucher
    protected SSVoucher iVoucher;

    // protected SSVoucherRowTableModelOld iModel;

    protected SSVoucherRowTableModel iModel;

    protected SSVoucherVerifier iVerifier;

    private JCheckBox iReopenDialog;

    public static boolean iAccountChanged;
    public static boolean iDebetChanged;
    public static boolean iCreditChanged;
    private SSBigDecimalTextField iSaldo;
    private JTextField textField1;
    private SSBigDecimalTextField SSBigDecimalTextField1;
    private SSButton iAddAccountButton;

    /**
     *
     * @param iDialog
     */
    public SSVoucherPanel(final SSDialog  iDialog) {
        iVoucher = null;
        // iModel     =  new SSVoucherRowTableModelOld(false, false);
        initializeUi();
        iModel = new SSVoucherRowTableModel();
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_ACCOUNT, true);
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_DESCRIPTION, true);
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_DEBET, true);
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_CREDIT, true);
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_PROJECT, true);
        iModel.addColumn(SSVoucherRowTableModel.COLUMN_RESULTUNIT, true);

        iTable.setColorReadOnly(true);
        iTable.setSingleSelect();
        iTable.setColumnSortingEnabled(false);
        iTable.addSelectionListener(this);
        iTable.setFocusable(true);

        setupTable();
        iModel.addTableModelListener(this);
        iDialog.setEscapeHandler(() -> {
            if (!(iTable.getCellEditor() instanceof VoucherAmountCellEditor)) return false;
            iTable.getCellEditor().cancelCellEditing();
            iTable.requestFocusInWindow();
            return true;
        });

        iMarkRowButton.setIcon(
                SSIcon.getIcon("ICON_MARKVOUCHERROW", SSIcon.IconState.NORMAL));
        iMarkRowButton.setDisabledIcon(
                SSIcon.getIcon("ICON_MARKVOUCHERROW", SSIcon.IconState.DISABLED));
        iMarkRowButton.setRolloverIcon(
                SSIcon.getIcon("ICON_MARKVOUCHERROW", SSIcon.IconState.HIGHLIGHTED));

        iDeleteRowButton.setIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.NORMAL));
        iDeleteRowButton.setDisabledIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.DISABLED));
        iDeleteRowButton.setRolloverIcon(
                SSIcon.getIcon("ICON_DELETEVOUCHERROW", SSIcon.IconState.HIGHLIGHTED));

        iDescription.setModel(SSVoucherTemplateTableModel.getDropDownModel());
        iDescription.setSearchColumns(0);
        iDescription.setAllowCustomValues(true);

        // Event for selecting a template
        iDescription.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSVoucherTemplate template) {
                if (template != null) {
                    // Remove empty rows.
                    // iVoucher.trim();

                    template.addToVoucher(iVoucher);

                    iModel.fireTableDataChanged();

                    iStoreAsTemplate.setEnabled(false);
                    iStoreAsTemplate.setSelected(false);
                }
            }
        });

        iDescription.getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    iDescription.cancelCellEditing();
                    SwingUtilities.invokeLater(() -> {

                            iTable.requestFocusInWindow();
                            iTable.changeSelection(0, 0, false, false);

                        });
                }
            }
        });

        new SSTraversalAction(iTable) {
            @Override
            protected Point doTraversal(Point iPosition) {

                if (iPosition.x == 0) {
                    iPosition.x = iPosition.x + 2;
                } else if (iPosition.x < 3) {
                    iPosition.x = iPosition.x + 1;
                } else if (iPosition.x == 3) {
                    SSVoucherRow iVoucherRow = iModel.getObject(iPosition.y);

                    iPosition.y = iPosition.y + 1;
                    iPosition.x = 0;

                    if (iPosition.y == iModel.getRowCount()) {
                        iOkButton.requestFocus();
                        return null;
                    } else {
                        setDifferenceToZero(iVoucherRow);
                    }
                } else {
                    iPosition.y = iPosition.y + 1;
                    iPosition.x = 0;
                }

                return iPosition;
            }
        };

        new SSDeleteAction(iTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSVoucherRow iSelected = iModel.getSelectedRow(iTable);

                if (iSelected != null && iModel.allowDeletion(iSelected)) {

                    if (SSQueryDialog.showDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "voucherframe.deleterow",
                            iSelected.toString())
                            != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        iTable.addSelectionListener(
                e -> {

                        if (iTable.getSelectedRow() != -1) {
                            SSVoucherRow iRow = iModel.getObject(iTable.getSelectedRow());

                            if (iRow.getAccount() != null) {
                                List<SSVoucher> iVouchers = SSDB.getInstance().getVouchers();
                                SSNewAccountingYear iYear = SSDB.getInstance().getCurrentYear();
                                BigDecimal iInbalanceSum = iYear.getInBalance(iRow.getAccount());
                                BigDecimal iDebetSum = new BigDecimal(0);
                                BigDecimal iCreditSum = new BigDecimal(0);

                                for (SSVoucher iTempVoucher : iVouchers) {
                                    for (SSVoucherRow iTempRow : iTempVoucher.getRows()) {
                                        if (iTempRow.getAccountNr() != null) {
                                            if (iTempRow.getAccountNr().equals(iRow.getAccountNr())
                                                    && !iTempRow.isCrossed()) {
                                                if (iTempRow.isDebet()) {
                                                    iDebetSum = iDebetSum.add(iTempRow.getDebet());
                                                } else {
                                                    iCreditSum = iCreditSum.add(
                                                            iTempRow.getCredit());
                                                }
                                            }
                                        }
                                    }
                                }
                                BigDecimal iTotalSum = iInbalanceSum.add(
                                        iDebetSum.subtract(iCreditSum));

                                iTotalSum = iTotalSum.setScale(2, RoundingMode.HALF_UP);
                                iSaldo.setValue(iTotalSum);
                            } else {
                                iSaldo.setValue(new BigDecimal(0));
                            }
                        }

                    });

        iDescription.addChangeListener(e -> iVoucher.setDescription(iDescription.getText()));

        iDate.addChangeListener(e -> iVoucher.setLocalDate(iDate.getLocalDate()));

        iDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDescription.getComponent(0).requestFocusInWindow());
                }
            }
        });

        iAddAccountButton.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    SwingUtilities.invokeLater(() -> iOkButton.requestFocusInWindow());
                }
            }
        });

        iOkButton.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    SwingUtilities.invokeLater(() -> iCancelButton.requestFocusInWindow());
                }
            }
        });

        iCancelButton.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                    SwingUtilities.invokeLater(() -> iOkButton.requestFocusInWindow());
                }
            }
        });

        // iMarkRowButton.setVisible( ! iNewVoucher   );
        iMarkRowButton.addActionListener(e -> {

                SSVoucherRow iSelected = iModel.getSelectedRow(iTable);

                String iSignature = getSignature();

                if (iSignature == null) {
                    return;
                }

                iSelected.setCrossed(iSignature);

                iModel.fireTableDataChanged();

            });

        // iDeleteRowButton.setVisible(  iNewVoucher   );
        iDeleteRowButton.addActionListener(
                e -> {

                        SSVoucherRow iSelected = iModel.getSelectedRow(iTable);

                        if (iSelected != null && iModel.allowDeletion(iSelected)) {

                            if (SSQueryDialog.showDialog(SSMainFrame.getInstance(),
                                    SSBundle.getBundle(), "voucherframe.deleterow",
                                    iSelected.toString())
                                    != JOptionPane.YES_OPTION) {
                                return;
                            }

                            iModel.deleteRow(iSelected);
                        }

                    });

        iErrorLabel.setVisible(false);
        iErrorLabel.setForeground(Color.RED);

        iVerifier = new SSVoucherVerifier(iOkButton);
        iVerifier.setOnUpdate(new SSVoucherVerifier.OnUpdate() {
            public void update(boolean valid, String Error) {
                iErrorLabel.setVisible(!valid);
                iErrorLabel.setText(Error);
            }
        });

        iDifference.addPropertyChangeListener(iVerifier);
        iDescription.addPropertyChangeListener(iVerifier);
        iDescription.addChangeListener(iVerifier);

        iReopenDialog.setSelected(
                (Boolean) SSConfig.getInstance().get("reopen_voucher_dialog", true));
        iReopenDialog.addChangeListener(
                e -> {

                        SSConfig.getInstance().set("reopen_voucher_dialog",
                                iReopenDialog.isSelected());

                    });

        iModel.addTableModelListener(
                l -> {


                        int iRow = l.getFirstRow();
                        SSVoucherRow iVoucherRow = iModel.getObject(iRow);

                        if (iAccountChanged) {
                            iAccountChanged = false;
                            SSAutoDist iAutoDist = getAutoDistForAccount(iVoucherRow);

                            if (iAutoDist != null) {
                                if (!iAutoDist.getAmount().equals(new BigDecimal(0))) {
                                    if (SSQueryDialog.showDialog(SSMainFrame.getInstance(),
                                            SSBundle.getBundle(), "voucherframe.doautodist")
                                            == JOptionPane.YES_OPTION) {
                                        doAutoDistributionForAmount(iAutoDist, iVoucherRow);
                                    }
                                }
                            }
                        } else if (iDebetChanged) {
                            iDebetChanged = false;
                            SSAutoDist iAutoDist = getAutoDistForAccount(iVoucherRow);

                            if (iAutoDist != null) {
                                if (SSQueryDialog.showDialog(SSMainFrame.getInstance(),
                                        SSBundle.getBundle(), "voucherframe.doautodist")
                                        == JOptionPane.YES_OPTION) {
                                    doAutoDistributionForRows(iAutoDist, iVoucherRow.getDebet());
                                }
                            }
                        } else if (iCreditChanged) {
                            iCreditChanged = false;
                            SSAutoDist iAutoDist = getAutoDistForAccount(iVoucherRow);

                            if (iAutoDist != null) {
                                if (SSQueryDialog.showDialog(SSMainFrame.getInstance(),
                                        SSBundle.getBundle(), "voucherframe.doautodist")
                                        == JOptionPane.YES_OPTION) {
                                    doAutoDistributionForRows(iAutoDist, iVoucherRow.getCredit());
                                }
                            }
                        }

                    });

    }

    /**
     *
     * @return
     */
    public boolean doReopen() {
        return iReopenDialog.isSelected();
    }

    private SSAutoDist getAutoDistForAccount(SSVoucherRow iVoucherRow) {
        if (iVoucherRow.getAccountNr() != null) {
            for (SSAutoDist iAutoDist : SSDB.getInstance().getAutoDists()) {
                if (iAutoDist.getNumber().equals(iVoucherRow.getAccountNr())) {
                    return iAutoDist;
                }
            }
        }
        return null;
    }

    private void doAutoDistributionForRows(SSAutoDist iAutoDist, BigDecimal iValue) {
        BigDecimal iDebet = null;
        BigDecimal iCredit = null;
        SSNewProject iProject = null;
        SSNewResultUnit iResultUnit = null;

        for (SSAutoDistRow iAutoDistRow : iAutoDist.getRows()) {
            SSVoucherRow iVoucherRow = null;

            iProject = iAutoDistRow.getProject();
            iResultUnit = iAutoDistRow.getResultUnit();
            if (iAutoDistRow.getPercentage() != null && iValue != null) {
                if (iAutoDistRow.getPercentage().doubleValue() < 0.0) {
                    BigDecimal iPercent = iAutoDistRow.getPercentage().multiply(
                            new BigDecimal(-1));

                    iCredit = iPercent.divide(new BigDecimal(100)).multiply(iValue);
                    iDebet = null;
                } else if (iAutoDistRow.getPercentage().doubleValue() > 0.0) {
                    iDebet = iAutoDistRow.getPercentage().divide(new BigDecimal(100)).multiply(
                            iValue);
                    iCredit = null;
                }
            } else if (iAutoDistRow.getDebet() != null) {
                iDebet = iAutoDistRow.getDebet();
                iCredit = null;
            } else if (iAutoDistRow.getCredit() != null) {
                iCredit = iAutoDistRow.getCredit();
                iDebet = null;
            }
            iVoucherRow = new SSVoucherRow(iAutoDistRow.getAccount(), iDebet, iCredit,
                    iProject, iResultUnit);
            iVoucher.addVoucherRow(iVoucherRow);
        }
    }

    private void doAutoDistributionForAmount(SSAutoDist iAutoDist, SSVoucherRow iRow) {
        iVoucher.getRows().remove(iRow);
        BigDecimal iValue = new BigDecimal(0);

        if (iAutoDist.getAmount().doubleValue() < 0.0) {
            iValue = iAutoDist.getAmount().multiply(new BigDecimal(-1));
            iRow.setCredit(iValue);
            iRow.setDebet(null);
        } else if (iAutoDist.getAmount().doubleValue() > 0.0) {
            iValue = iAutoDist.getAmount();
            iRow.setDebet(iValue);
            iRow.setCredit(null);
        }
        iVoucher.getRows().add(iRow);

        List<SSVoucherRow> iRows = iVoucher.getRows();

        for (SSAutoDistRow iAutoDistRow : iAutoDist.getRows()) {
            BigDecimal iDebet = null;
            BigDecimal iCredit = null;
            SSVoucherRow iVoucherRow = null;
            SSNewProject iProject = iAutoDistRow.getProject();
            SSNewResultUnit iResultUnit = iAutoDistRow.getResultUnit();

            if (iAutoDistRow.getPercentage() != null && iAutoDist.getAmount() != null) {
                if (iAutoDistRow.getPercentage().doubleValue() < 0.0) {
                    BigDecimal iPercent = iAutoDistRow.getPercentage().multiply(
                            new BigDecimal(-1));

                    if (iAutoDist.getAmount().doubleValue() < 0.0) {
                        iCredit = iPercent.divide(new BigDecimal(100)).multiply(
                                iAutoDist.getAmount().multiply(new BigDecimal(-1)));
                        iDebet = null;
                    } else {
                        iCredit = iPercent.divide(new BigDecimal(100)).multiply(
                                iAutoDist.getAmount());
                        iDebet = null;
                    }
                } else if (iAutoDistRow.getPercentage().doubleValue() > 0.0) {
                    if (iAutoDist.getAmount().doubleValue() < 0.0) {
                        iDebet = iAutoDistRow.getPercentage().divide(new BigDecimal(100)).multiply(
                                iAutoDist.getAmount().multiply(new BigDecimal(-1)));
                        iCredit = null;
                    } else {
                        iDebet = iAutoDistRow.getPercentage().divide(new BigDecimal(100)).multiply(
                                iAutoDist.getAmount());
                        iCredit = null;
                    }
                }
            } else if (iAutoDistRow.getDebet() != null) {
                iDebet = iAutoDistRow.getDebet();
                iCredit = null;
            } else if (iAutoDistRow.getCredit() != null) {
                iCredit = iAutoDistRow.getCredit();
                iDebet = null;
            }
            iVoucherRow = new SSVoucherRow(iAutoDistRow.getAccount(), iDebet, iCredit,
                    iProject, iResultUnit);
            iRows.add(iVoucherRow);
        }
        iVoucher.setVoucherRows(iRows);
        iModel.setObjects(iVoucher.getRows());
        // doAutoDistributionForRows(iAutoDist);
    }

    /**
     *
     * @param pVoucher
     * @param iEditing
     * @param repop
     */
    public void setVoucher(SSVoucher pVoucher, boolean iEditing, boolean repop) {
        iVoucher = pVoucher;

        if (iEditing) {
            if (!repop) {
                iModel.addColumn(SSVoucherRowTableModel.COLUMN_EDITED_DATE, true);
                iModel.addColumn(SSVoucherRowTableModel.COLUMN_EDITED_SIGNATURE, true);
            }
        } else {
            iModel.removeColumn(SSVoucherRowTableModel.COLUMN_EDITED_DATE);
            iModel.removeColumn(SSVoucherRowTableModel.COLUMN_EDITED_SIGNATURE);
        }

        iModel.setObjects(iVoucher.getRows(), iEditing);
        setupTable();

        // SSVoucherRowTableModelOld.setupTable(iTable, iModel);

        iDescription.setText(pVoucher.getDescription());
        iNumber.setValue(pVoucher.getNumber());
        iDate.setLocalDate(pVoucher.getLocalDate());
        iStoreAsTemplate.setSelected(false);

        iVerifier.setVoucher(iVoucher);
        iVerifier.update();
    }

    /**
     *
     * @return
     */
    public SSVoucher getVoucher() {
        return iVoucher;
    }

    /**
     *
     * @return
     */
    public boolean isValid() {
        return iVerifier.isValid();
    }

    private void setupTable() {
        iModel.setupTable(iTable, true);
        iTable.setDefaultEditor(BigDecimal.class, new VoucherAmountCellEditor(amountMessage::setText));
    }

    /** @return whether the active cell was accepted and the voucher can be validated for saving */
    public boolean commitEdits() {
        return !iTable.isEditing() || iTable.getCellEditor().stopCellEditing();
    }

    /**
     *
     * @return The panel
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     *
     * @param e
     */
    public void addOkAction(ActionListener e) {
        iOkButton.addActionListener(e);
    }

    /**
     *
     * @param e
     */
    public void addCancelAction(ActionListener e) {
        iCancelButton.addActionListener(e);
    }

    public void addAddAccountAction(ActionListener e) {
        iAddAccountButton.addActionListener(e);
    }

    /**
     *
     * @param aFlag
     */
    public void setMarkRowButtonVisible(boolean aFlag) {
        iMarkRowButton.setVisible(aFlag);

    }

    /**
     *
     * @param aFlag
     */
    public void setDeleteRowButtonVisible(boolean aFlag) {
        iDeleteRowButton.setVisible(aFlag);
    }

    /**
     *
     * @return
     */
    public boolean isStoreAsTemplate() {
        return iStoreAsTemplate.isSelected();
    }

    public SSDateChooser getDate() {
        return iDate;
    }

    /**
     *
     * @param iVoucherRow
     */
    private void setDifferenceToZero(SSVoucherRow iVoucherRow) {
        BigDecimal iDebet = iVoucherRow.getDebet();
        BigDecimal iCredit = iVoucherRow.getCredit();

        if ((iDebet == null || iDebet.equals(new BigDecimal(0)))
                && (iCredit == null || iCredit.equals(new BigDecimal(0)))) {
            BigDecimal iDifference = getDifference();

            if (iDifference.signum() < 0) {
                iVoucherRow.setDebet(iDifference.abs());
                iVoucherRow.setCredit(null);
            } else {
                iVoucherRow.setCredit(iDifference.abs());
                iVoucherRow.setDebet(null);
            }
        }
        iModel.fireTableDataChanged();
    }

    /**
     *
     * @return The debet - credit
     */
    private BigDecimal getDifference() {
        if (iVoucher != null) {
            return SSVoucherMath.getDebetMinusCreditSum(iVoucher);
        } else {
            return new BigDecimal(0);
        }
    }

    /**
     *
     * @return The selected row

     protected SSVoucherRow getSelectedRow(){
     int selected = iTable.getSelectedRow();

     return selected < 0 ? null : iModel.getObject(selected);
     }
     */
    
    /**
     *
     * @return The signature
     */
    public String getSignature() {
        return JOptionPane.showInputDialog(iPanel,
                SSBundle.getBundle().getString("voucherframe.markvoucherrow.message"),
                SSBundle.getBundle().getString("voucherframe.markvoucherrow.title"),
                JOptionPane.QUESTION_MESSAGE);
    }

    /**
     *  Deletes the selected voucher row

     private void deleteSelectedRow(){
     SSVoucherRow iSelected = getSelectedRow();

     SSQueryDialog dialog = new SSQueryDialog( SSMainFrame.getInstance(), "voucherframe.deleterow", iSelected.toString() );

     if(  dialog.getResponce() != JOptionPane.YES_OPTION ) return;

     if(! iModel.canDeleteRow(iSelected) ){
     new SSErrorDialog(SSMainFrame.getInstance(), "voucherframe.cannotdeleterow");
     } else {
     iModel.deleteRow(iSelected);
     iModel.fireTableDataChanged();
     }
     }
     */

    public void tableChanged(TableModelEvent e) {
        if (iVoucher == null) {
            return;
        }

        iVerifier.update();

        BigDecimal debetSum = SSVoucherMath.getDebetSum(iVoucher);
        BigDecimal creditSum = SSVoucherMath.getCreditSum(iVoucher);
        BigDecimal difference = debetSum.subtract(creditSum);

        iDebetSum.setValue(debetSum);
        iCreditSum.setValue(creditSum);
        iDifference.setValue(difference);

        iDifference.setForeground(
                difference.setScale(2, RoundingMode.HALF_UP).signum() == 0
                        ? Color.BLACK
                        : Color.RED);

        if (iTable.getSelectedColumn() == 0) {
            iTable.setColumnSelectionInterval(2, 2);
        }

    }

    /**
     *
     * @param e
     */
    public void valueChanged(ListSelectionEvent e) {
        SSVoucherRow iSelected = iModel.getSelectedRow(iTable);

        if (iSelected == null) {
            iMarkRowButton.setEnabled(false);
            iDeleteRowButton.setEnabled(false);

            return;
        }

        boolean allowDeletion = iModel.allowDeletion(iSelected);
        boolean allowMarking = iModel.allowMarking(iSelected);

        iMarkRowButton.setEnabled(allowMarking);
        iDeleteRowButton.setEnabled(allowDeletion);

    }

    public void updateAccounts() {
        iModel.setupTable(iTable);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.voucher.panel.SSVoucherPanel");
        sb.append("{iAddAccountButton=").append(iAddAccountButton);
        sb.append(", iCancelButton=").append(iCancelButton);
        sb.append(", iCreditSum=").append(iCreditSum);
        sb.append(", iDate=").append(iDate);
        sb.append(", iDebetSum=").append(iDebetSum);
        sb.append(", iDeleteRowButton=").append(iDeleteRowButton);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iDifference=").append(iDifference);
        sb.append(", iErrorLabel=").append(iErrorLabel);
        sb.append(", iMarkRowButton=").append(iMarkRowButton);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iReopenDialog=").append(iReopenDialog);
        sb.append(", iSaldo=").append(iSaldo);
        sb.append(", iStoreAsTemplate=").append(iStoreAsTemplate);
        sb.append(", iTable=").append(iTable);
        sb.append(", iVerifier=").append(iVerifier);
        sb.append(", iVoucher=").append(iVoucher);
        sb.append(", SSBigDecimalTextField1=").append(SSBigDecimalTextField1);
        sb.append(", textField1=").append(textField1);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(6, 4, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.amountMessage = new JLabel();
        this.iPanel.add(this.amountMessage, new GridConstraints(5, 0, 1, 4, 8, 0, 1, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jScrollPane.setVerticalScrollBarPolicy(22);
        this.iPanel.add(jScrollPane, new GridConstraints(2, 0, 1, 4, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
        this.iStoreAsTemplate = new JCheckBox();
        this.iStoreAsTemplate.setSelected(false);
        SwingText.setButton(this.iStoreAsTemplate, SSBundle.getBundle().getString("voucherpanel.storeastemplate"));
        this.iPanel.add(this.iStoreAsTemplate, new GridConstraints(1, 0, 1, 1, 9, 0, 3, 0,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(2, 5, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 4, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("voucherpanel.number"));
        jPanel2.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        ((Component)this.iNumber).setEnabled(true);
        this.iNumber.setFocusable(false);
        jPanel2.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                null, new Dimension(80, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("voucherpanel.description"));
        jPanel2.add(jLabel4, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        this.iDescription = new SSTableComboBox<>();
        jPanel2.add(this.iDescription, new GridConstraints(1, 1, 1, 4, 8, 1, 3, 3,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("voucherpanel.date"));
        jPanel2.add(jLabel5, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        jPanel2.add(this.iDate, new GridConstraints(0, 4, 1, 1, 4, 0, 3, 3,
                new Dimension(150, -1), null, null));
        this.iDeleteRowButton = new JButton();
        SwingText.setButton(this.iDeleteRowButton, SSBundle.getBundle().getString("voucherpanel.deleterow"));
        this.iDeleteRowButton.setToolTipText(SSBundle.getBundle().getString("voucherpanel.deleterow"));
        this.iPanel.add(this.iDeleteRowButton, new GridConstraints(1, 3, 1, 1, 0, 1, 3, 0,
                null, new Dimension(80, -1), null));
        this.iMarkRowButton = new JButton();
        SwingText.setButton(this.iMarkRowButton, SSBundle.getBundle().getString("voucherpanel.markrow"));
        this.iMarkRowButton.setToolTipText(SSBundle.getBundle().getString("voucherpanel.markrow"));
        this.iPanel.add(this.iMarkRowButton, new GridConstraints(1, 2, 1, 1, 0, 1, 3, 0,
                null, new Dimension(80, -1), null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 5, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(3, 0, 1, 4, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), 0, 0, false, false));
        ((Component)jPanel4).setEnabled(true);
        jPanel3.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 1, 3,
                null, null, null));
        this.iDebetSum = new SSCurrencyTextField();
        this.iDebetSum.setEditable(false);
        this.iDebetSum.setText("0,00");
        jPanel4.add(this.iDebetSum, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                new Dimension(100, -1), null, null));
        this.iCreditSum = new SSCurrencyTextField();
        this.iCreditSum.setEditable(false);
        this.iCreditSum.setText("0,00");
        jPanel4.add(this.iCreditSum, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                new Dimension(100, -1), null, null));
        this.iDifference = new SSCurrencyTextField();
        this.iDifference.setEditable(false);
        this.iDifference.setText("0,00");
        jPanel4.add(this.iDifference, new GridConstraints(1, 1, 1, 1, 0, 0, 3, 3,
                new Dimension(100, -1), null, null));
        JLabel jLabel6 = new JLabel();
        jLabel6.setInheritsPopupMenu(true);
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("voucherpanel.difference"));
        jPanel4.add(jLabel6, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        Spacer spacer2 = new Spacer();
        jPanel3.add(spacer2, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel5 = new JPanel();
        jPanel5.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel3.add(jPanel5, new GridConstraints(0, 4, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        jLabel7.setText("Saldo:");
        jPanel5.add(jLabel7, new GridConstraints(0, 0, 1, 1, 5, 0, 0, 0,
                null, null, null));
        this.iSaldo = new SSBigDecimalTextField();
        this.iSaldo.setEditable(false);
        jPanel5.add(this.iSaldo, new GridConstraints(0, 1, 1, 1, 9, 0, 7, 3,
                null, new Dimension(100, -1), null));
        this.iErrorLabel = new JLabel();
        this.iErrorLabel.setText("Felmeddelande");
        jPanel3.add(this.iErrorLabel, new GridConstraints(0, 2, 1, 1, 9, 0, 0, 0,
                null, null, null));
        JPanel jPanel6 = new JPanel();
        jPanel6.setLayout(new GridLayoutManager(1, 6, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.iPanel.add(jPanel6, new GridConstraints(4, 0, 1, 4, 2, 3, 3, 3,
                null, null, null));
        this.iOkButton = new SSButton();
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("button.register"));
        jPanel6.add(this.iOkButton, new GridConstraints(0, 4, 1, 1, 2, 0, 3, 3,
                new Dimension(100, -1), null, new Dimension(100, -1)));
        this.iCancelButton = new SSButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("button.cancel"));
        jPanel6.add(this.iCancelButton, new GridConstraints(0, 5, 1, 1, 2, 0, 3, 3,
                new Dimension(100, -1), null, new Dimension(100, -1)));
        this.iReopenDialog = new JCheckBox();
        SwingText.setButton(this.iReopenDialog, SSBundle.getBundle().getString("voucherframe.reopendialog"));
        jPanel6.add(this.iReopenDialog, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iAddAccountButton = new SSButton();
        this.iAddAccountButton.setText("L\u00e4gg till konto");
        jPanel6.add(this.iAddAccountButton, new GridConstraints(0, 2, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), null, new Dimension(120, -1)));
        Spacer spacer3 = new Spacer();
        jPanel6.add(spacer3, new GridConstraints(0, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer4 = new Spacer();
        this.iPanel.add(spacer4, new GridConstraints(1, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
    }
}
