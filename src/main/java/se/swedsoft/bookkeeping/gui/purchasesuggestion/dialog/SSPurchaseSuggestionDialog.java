package se.swedsoft.bookkeeping.gui.purchasesuggestion.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Insets;
import se.swedsoft.bookkeeping.calc.math.SSPurchaseOrderMath;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.SSPurchaseOrder;
import se.swedsoft.bookkeeping.data.SSStock;
import se.swedsoft.bookkeeping.data.SSSupplier;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.purchasesuggestion.util.SSPurchaseSuggestionTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSErrorDialog;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSInformationDialog;
import se.swedsoft.bookkeeping.gui.util.table.SSTable;
import se.swedsoft.bookkeeping.gui.util.table.editors.SSSupplierCellEditor;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.LinkedList;
import java.util.List;


/**
 * User: Andreas Lago
 * Date: 2006-aug-14
 * Time: 12:19:27
 */
public class SSPurchaseSuggestionDialog extends SSDialog {

    private SSPurchaseSuggestionTableModel iModel;

    private SSButtonPanel iButtonPanel;

    private JPanel iPanel;

    private SSTable iTable;

    private List<SSProduct> iProducts;

    /**
     *
     * @param iMainFrame
     */
    public SSPurchaseSuggestionDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("purchasesuggestiondialog.title"));

        initializeUi();
        iProducts = getProductsForPurchaseSuggestion();

        iModel = new SSPurchaseSuggestionTableModel(iProducts);
        iModel.addColumn(iModel.getSelectionColumn(), true);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_NUMBER);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_DESCRIPTION);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_ORDERPOINT);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_STOCK_QUANTITY);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_INCOMMING);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_ORDER_VOLUME, true);
        iModel.addColumn(SSPurchaseSuggestionTableModel.COLUMN_SUPPLIER, true);

        iModel.setupTable(iTable);
        iModel.selectAll();

        iTable.setDefaultEditor(SSSupplier.class, new SSSupplierCellEditor());

        iButtonPanel.addCancelActionListener(e -> {

                setModalResult(JOptionPane.CANCEL_OPTION);
                setVisible(false);

            });

        iButtonPanel.addOkActionListener(
                e -> {

                        if (iModel.getSelected() == null) {
                            new SSErrorDialog(SSMainFrame.getInstance(),
                                    "purchasesuggestiondialog.nosupplier");
                            return;
                        }
                        setModalResult(JOptionPane.OK_OPTION);
                        setVisible(false);

                    });
        iButtonPanel.getOkButton().setEnabled(!iProducts.isEmpty());

        setPanel(iPanel);
    }

    /**
     * Returnar de produkter som ska finnas med i inköpsförslaget. Detta inkluderar
     * produkter med lagerantal mindre än beställningspunkten förutsatt att det är en
     * lagervara samt inte en paketprodukt.
     *
     * @return iProducts
     */
    private List<SSProduct> getProductsForPurchaseSuggestion() {
        List<SSProduct> iProducts = new LinkedList<>();
        SSStock iStock = new SSStock(true);

        for (SSProduct iProduct : SSDB.getInstance().getProducts()) {
            if (!iProduct.isParcel() && iProduct.isStockProduct()) {
                Integer iStockQuantity = iStock.getQuantity(iProduct) == null
                        ? 0
                        : iStock.getQuantity(iProduct);
                Integer iOrderPoint = iProduct.getOrderpoint() == null
                        ? 0
                        : iProduct.getOrderpoint();
                Integer iIncomming = SSPurchaseOrderMath.getNumberOfIncommingProducts(
                        iProduct);

                if (iStockQuantity + iIncomming < iOrderPoint) {
                    iProducts.add(iProduct);
                }
            }
        }
        return iProducts;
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

    /**
     *
     * @param iMainFrame
     */
    public static void showDialog(SSMainFrame iMainFrame) {
        SSPurchaseSuggestionDialog iDialog = new SSPurchaseSuggestionDialog(iMainFrame);

        iDialog.setSize(800, 600);
        iDialog.setLocationRelativeTo(iMainFrame);
        iDialog.setVisible(true);

        if (iDialog.getModalResult() != JOptionPane.OK_OPTION) {
            return;
        }
        List<SSProduct> iProducts = iDialog.iModel.getSelected();
        List<SSProduct> iUseForPurchaseOrder = new LinkedList<>();
        String iAddedOrders = "";

        for (SSSupplier iSupplier : SSDB.getInstance().getSuppliers()) {
            iUseForPurchaseOrder.clear();
            for (SSProduct iProduct : iProducts) {
                if (iProduct.getOrdercount() == null) {
                    continue;
                }

                if (iSupplier.getNumber().equals(iProduct.getSupplierNr())
                        && iProduct.getOrdercount() > 0) {
                    iUseForPurchaseOrder.add(iProduct);
                }
            }
            if (!iUseForPurchaseOrder.isEmpty()) {
                if (iAddedOrders.length() != 0) {
                    iAddedOrders += ", ";
                }
                SSPurchaseOrder iPurchaseOrder = new SSPurchaseOrder(iUseForPurchaseOrder,
                        iSupplier);

                SSDB.getInstance().addPurchaseOrder(iPurchaseOrder);
                iAddedOrders += iPurchaseOrder.getNumber();
            }
        }

        if (iAddedOrders.length() > 0) {
            SSInformationDialog.showDialog(SSMainFrame.getInstance(),
                    "purchasesuggestiondialog.success", iAddedOrders);
        } else {
            SSInformationDialog.showDialog(SSMainFrame.getInstance(),
                    "purchasesuggestiondialog.noordersadded");
        }

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append(
                "se.swedsoft.bookkeeping.gui.purchasesuggestion.dialog.SSPurchaseSuggestionDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iModel=").append(iModel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProducts=").append(iProducts);
        sb.append(", iTable=").append(iTable);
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
        jPanel2.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), 0, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(1, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTable = new SSTable();
        jScrollPane.setViewportView(this.iTable);
    }
}
