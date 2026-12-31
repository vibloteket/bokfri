package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSOutdeliveryMath;
import se.swedsoft.bookkeeping.calc.math.SSProductMath;
import se.swedsoft.bookkeeping.calc.util.SSFilter;
import se.swedsoft.bookkeeping.calc.util.SSFilterFactory;
import se.swedsoft.bookkeeping.data.SSOutdelivery;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.product.util.SSProductTableModel;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.List;


/**
 * $Id$
 *
 */
public class SSOutdeliveryListDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JCheckBox iCheckDate;
    private JCheckBox iCheckProduct;

    private SSTableComboBox<SSProduct> iProduct;
    private SSDateChooser iToDate;
    private SSDateChooser iFromDate;

    /**
     *
     * @param iMainFrame
     */
    public SSOutdeliveryListDialog(SSMainFrame iMainFrame) {
        super(iMainFrame,
                SSBundle.getBundle().getString("outdeliverylistreport.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iProduct.setModel(
                SSProductTableModel.getDropDownModel(SSProductMath.getNormalProducts()));
        iProduct.setSearchColumns(0);
        iProduct.setSelected(iProduct.getFirst());

        ChangeListener iChangeListener = e -> {

                iProduct.setEnabled(iCheckProduct.isSelected());

                iFromDate.setEnabled(iCheckDate.isSelected());
                iToDate.setEnabled(iCheckDate.isSelected());

            };

        iCheckDate.addChangeListener(iChangeListener);
        iCheckProduct.addChangeListener(iChangeListener);

        iChangeListener.stateChanged(null);
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * Returns the invoices to print depending on the user selections
     *
     * @return
     */
    public List<SSOutdelivery> getElementsToPrint() {
        List<SSOutdelivery> iOutdeliveries = SSDB.getInstance().getOutdeliveries();

        // Filter by a product
        if (iCheckProduct.isSelected() && iProduct.getSelected() != null) {
            final SSProduct iProduct = this.iProduct.getSelected();

            iOutdeliveries = SSFilterFactory.doFilter(iOutdeliveries,
                    new SSFilter<>() {
                public boolean applyFilter(SSOutdelivery iIndelivery) {
                    return  SSOutdeliveryMath.hasProduct(iIndelivery, iProduct);
                }
            });

        }
        // Filter by date
        if (iCheckDate.isSelected()) {
            final LocalDate iDateFrom = iFromDate.getLocalDate();
            final LocalDate iDateTo = iToDate.getLocalDate();

            iOutdeliveries = SSFilterFactory.doFilter(iOutdeliveries,
                    new SSFilter<>() {
                public boolean applyFilter(SSOutdelivery iIndelivery) {
                    return SSOutdeliveryMath.inPeriod(iIndelivery, iDateFrom, iDateTo);
                }
            });
        }

        return iOutdeliveries;
    }

    /**
     *
     * @return
     */
    public boolean isDateSelected() {
        return iCheckDate.isSelected();
    }

    /**
     *
     * @return
     */
    public boolean isProductSelected() {
        return iCheckProduct.isSelected();
    }

    public LocalDate getLocalDateFrom() {
        return iFromDate.getLocalDate();
    }

    public LocalDate getLocalDateTo() {
        return iToDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public SSProduct getProduct() {
        return iProduct.getSelected();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSOutdeliveryListDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCheckDate=").append(iCheckDate);
        sb.append(", iCheckProduct=").append(iCheckProduct);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProduct=").append(iProduct);
        sb.append(", iToDate=").append(iToDate);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 4, new Insets(4, 4, 4, 4), 4, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel, new GridConstraints(2, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iToDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iToDate, new GridConstraints(2, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("outdeliverylistreport.dialog.description"));
        jPanel2.add(jLabel2, new GridConstraints(0, 0, 1, 3, 8, 0, 0, 0,
                null, null, null));
        this.iCheckProduct = new JCheckBox();
        SwingText.setButton(this.iCheckProduct, SSBundle.getBundle().getString("outdeliverylistreport.dialog.product"));
        jPanel2.add(this.iCheckProduct, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCheckDate = new JCheckBox();
        SwingText.setButton(this.iCheckDate, SSBundle.getBundle().getString("outdeliverylistreport.dialog.date"));
        jPanel2.add(this.iCheckDate, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iProduct = new SSTableComboBox<>();
        jPanel2.add(this.iProduct, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
