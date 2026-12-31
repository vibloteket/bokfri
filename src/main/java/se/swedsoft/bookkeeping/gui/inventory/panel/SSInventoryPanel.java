package se.swedsoft.bookkeeping.gui.inventory.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSProductMath;
import se.swedsoft.bookkeeping.data.SSInventory;
import se.swedsoft.bookkeeping.data.SSInventoryRow;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSStock;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.inventory.util.SSInventoryRowTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSQueryDialog;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.actions.SSDeleteAction;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSProductCellEditor;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * User: Andreas Lago
 * Date: 2006-sep-26
 * Time: 11:49:51
 */
public class SSInventoryPanel {

    private SSInventory iInventory;

    private SSStock iStock;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSTable iTable;

    private JTextField iText;

    private SSDateChooser iDate;

    private JFormattedTextField iNumber;

    private SSInventoryRowTableModel iModel;

    /**
     *
     * @param iDialog
     */
    public SSInventoryPanel(SSDialog iDialog) {
        initializeUi();
        iStock = new SSStock();
        iStock.update();

        iTable.setColorReadOnly(true);
        // iTable.setColumnSortingEnabled(false);
        iTable.setSingleSelect();

        iModel = new SSInventoryRowTableModel(iStock);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_PRODUCT, true);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_DESCRIPTION);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_STOCKQUANTITY);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_INVENTORYQUANTITY, true);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_CHANGE, true);
        iModel.addColumn(SSInventoryRowTableModel.COLUMN_WAREHOUSELOCATION, false);
        iModel.setupTable(iTable);

        iTable.setDefaultEditor(SSProduct.class,
                new SSProductCellEditor(SSProductMath.getNormalProducts(), false));

        iTable.setColorReadOnly(true);

        iDate.addChangeListener(e -> {

                iStock.update(iDate.getLocalDate());

                for (SSInventoryRow iRow : iInventory.getRows()) {
                    SSProduct iProduct = iRow.getProduct();

                    if (iProduct != null) {
                        iRow.setStockQuantity(iStock.getQuantity(iProduct));
                    }

                }
                iModel.fireTableDataChanged();

            });

        new SSDeleteAction(iTable) {
            @Override
            protected Point doDelete(Point iPosition) {
                SSInventoryRow iSelected = iModel.getSelectedRow(iTable);

                if (iSelected != null) {

                    SSQueryDialog dialog = new SSQueryDialog(SSMainFrame.getInstance(),
                            SSBundle.getBundle(), "tenderframe.deleterow",
                            iSelected.toString());

                    if (dialog.getResponce() != JOptionPane.YES_OPTION) {
                        return null;
                    }

                    iModel.deleteRow(iSelected);
                }
                return iPosition;
            }
        };

        SwingUtilities.invokeLater(() -> iDate.getEditor().getComponent(0).requestFocusInWindow());

        iDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iText.requestFocusInWindow());
                }
            }
        });

        iText.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> {

                            iTable.requestFocusInWindow();
                            iTable.changeSelection(0, 0, false, false);

                        });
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
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     *
     * @return
     */
    public SSInventory getInventory() {
        // Text
        iInventory.setText(iText.getText());
        // Datum
        iInventory.setLocalDate(iDate.getLocalDate());

        return iInventory;
    }

    /**
     *
     * @param iInventory
     */
    public void setInventory(SSInventory iInventory) {
        this.iInventory = iInventory;

        iModel.setObjects(iInventory.getRows());

        // Number
        iNumber.setValue(iInventory.getNumber());
        // Text
        iText.setText(iInventory.getText());
        // Datum
        iDate.setLocalDate(iInventory.getLocalDate());
    }

    /**
     *
     * @param l
     */
    public void addOkActionListener(ActionListener l) {
        iButtonPanel.addOkActionListener(l);
    }

    /**
     *
     * @param l
     */
    public void addCancelActionListener(ActionListener l) {
        iButtonPanel.addCancelActionListener(l);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.inventory.panel.SSInventoryPanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iDate=").append(iDate);
        sb.append(", iInventory=").append(iInventory);
        sb.append(", iModel=").append(iModel);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iStock=").append(iStock);
        sb.append(", iTable=").append(iTable);
        sb.append(", iText=").append(iText);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 6, new Insets(4, 4, 4, 4), 4, 1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("inventortyframe.number"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iNumber = new JFormattedTextField();
        this.iNumber.setEditable(false);
        jPanel2.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 2, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("inventortyframe.date"));
        jPanel2.add(jLabel2, new GridConstraints(0, 3, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 2, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iDate = new SSDateChooser();
        this.iDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iDate).setEnabled(true);
        jPanel2.add(this.iDate, new GridConstraints(0, 4, 1, 1, 4, 0, 1, 3,
                null, new Dimension(200, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("inventortyframe.text"));
        jPanel2.add(jLabel3, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iText = new JTextField();
        jPanel2.add(this.iText, new GridConstraints(1, 1, 1, 4, 8, 1, 2, 0,
                null, new Dimension(250, -1), null));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                new Dimension(-1, 120), null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
    }
}
