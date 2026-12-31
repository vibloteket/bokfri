package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSVoucherMath;
import se.swedsoft.bookkeeping.calc.util.SSFilter;
import se.swedsoft.bookkeeping.calc.util.SSFilterFactory;
import se.swedsoft.bookkeeping.data.SSVoucher;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.voucher.util.SSVoucherTableModel;
import se.swedsoft.bookkeeping.util.SSDateUtil;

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
public class SSVoucherListDialog extends SSDialog {

    public enum SSVoucherRange {
        ALL_VOUCHERS, BETWEEN_NUMBER, BETWEEN_DATE
    }

    private JPanel iPanel;

    private SSDateChooser iFromDate;

    private SSDateChooser iToDate;

    private SSTableComboBox<SSVoucher> iToVoucher;

    private SSTableComboBox<SSVoucher> iFromVoucher;

    private JRadioButton iRadioNumber;

    private JRadioButton iRadioDate;

    private JRadioButton iRadioAll;

    private SSButtonPanel iButtonPanel;

    /**
     *
     * @param iMainFrame
     */
    public SSVoucherListDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("voucherlistreport.dialog.title"));

        initializeUi();
        List<SSVoucher> iVouchers = SSDB.getInstance().getCurrentYear().getVouchers();

        setPanel(iPanel);

        ButtonGroup iButtonGroup = new ButtonGroup();

        iButtonGroup.add(iRadioNumber);
        iButtonGroup.add(iRadioDate);
        iButtonGroup.add(iRadioAll);

        ChangeListener iChangeListener = e -> {

                iFromVoucher.setEnabled(iRadioNumber.isSelected());
                iToVoucher.setEnabled(iRadioNumber.isSelected());

                iFromDate.setEnabled(iRadioDate.isSelected());
                iToDate.setEnabled(iRadioDate.isSelected());

            };

        iButtonPanel.addOkActionListener(e -> closeDialog(JOptionPane.OK_OPTION));

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iRadioAll.addChangeListener(iChangeListener);
        iRadioDate.addChangeListener(iChangeListener);
        iRadioNumber.addChangeListener(iChangeListener);

        iFromVoucher.setModel(SSVoucherTableModel.getDropDownModel());
        iToVoucher.setModel(SSVoucherTableModel.getDropDownModel());

        iFromVoucher.setSelected(SSVoucherMath.getFirst(iVouchers).orElse(null));
        iToVoucher.setSelected(SSVoucherMath.getLast(iVouchers).orElse(null));

        iFromVoucher.setSearchColumns(0);
        iToVoucher.setSearchColumns(0);

        iRadioAll.setSelected(true);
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
    public SSVoucherRange getVoucherRange() {
        if (iRadioNumber.isSelected()) {
            return SSVoucherRange.BETWEEN_NUMBER;
        }
        if (iRadioDate.isSelected()) {
            return SSVoucherRange.BETWEEN_DATE;
        }

        return SSVoucherRange.ALL_VOUCHERS;
    }

    /**
     *
     * @param pDateFrom
     */
    public void setDateFrom(LocalDate pDateFrom) {
        iFromDate.setLocalDate(pDateFrom);
    }

    /**
     *
     * @param pDateTo
     */
    public void setDateTo(LocalDate pDateTo) {
        iToDate.setLocalDate(pDateTo);
    }

    /**
     *
     * @return
     */
    public Integer getNumberFrom() {
        SSVoucher iSelected = iFromVoucher.getSelected();

        return iSelected == null ? 0 : iSelected.getNumber();
    }

    /**
     *
     * @return
     */
    public Integer getNumberTo() {
        SSVoucher iSelected = iToVoucher.getSelected();

        return iSelected == null ? 0 : iSelected.getNumber();
    }

    /**
     *
     * @return
     */
    public LocalDate getLocalDateFrom() {
        return iFromDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public LocalDate getLocalDateTo() {
        return iToDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public boolean isNumberSelected() {
        return iRadioNumber.isSelected();
    }

    /**
     *
     * @return
     */
    public boolean isDateSelected() {
        return iRadioDate.isSelected();
    }

    /**
     * Returns the invoices to print depending on the user selections
     *
     * @return
     */
    public List<SSVoucher> getElementsToPrint() {

        List<SSVoucher> iVouchers = SSDB.getInstance().getVouchers();

        // Filter by non payed invoices
        if (iRadioNumber.isSelected()) {
            final Integer iNumberFrom = iFromVoucher.getSelected().getNumber();
            final Integer iNumberTo = iToVoucher.getSelected().getNumber();

            iVouchers = SSFilterFactory.doFilter(iVouchers, new SSFilter<>() {
                public boolean applyFilter(SSVoucher iObject) {
                    Integer iNumber = iObject.getNumber();

                    return iNumber >= iNumberFrom && iNumber <= iNumberTo;
                }
            });

        }
        // Filter by date
        if (iRadioDate.isSelected()) {
            final LocalDate iDateFrom = iFromDate.getLocalDate();
            final LocalDate iDateTo = iToDate.getLocalDate();

            iVouchers = SSFilterFactory.doFilter(iVouchers, new SSFilter<>() {
                public boolean applyFilter(SSVoucher iInvoice) {
                    return SSVoucherMath.inPeriod(iInvoice, iDateFrom, iDateTo);
                }
            });
        }

        return iVouchers;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSVoucherListDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iFromVoucher=").append(iFromVoucher);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iRadioAll=").append(iRadioAll);
        sb.append(", iRadioDate=").append(iRadioDate);
        sb.append(", iRadioNumber=").append(iRadioNumber);
        sb.append(", iToDate=").append(iToDate);
        sb.append(", iToVoucher=").append(iToVoucher);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(6, 4, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iRadioAll = new JRadioButton();
        SwingText.setButton(this.iRadioAll, SSBundle.getBundle().getString("voucherlistreport.dialog.filter.all"));
        jPanel2.add(this.iRadioAll, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iRadioNumber = new JRadioButton();
        SwingText.setButton(this.iRadioNumber, SSBundle.getBundle().getString("voucherlistreport.dialog.number"));
        jPanel2.add(this.iRadioNumber, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iRadioDate = new JRadioButton();
        SwingText.setButton(this.iRadioDate, SSBundle.getBundle().getString("voucherlistreport.dialog.date"));
        jPanel2.add(this.iRadioDate, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("voucherlistreport.dialog.message"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 4, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel2, new GridConstraints(2, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(3, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel3, new GridConstraints(3, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iToDate).setEnabled(true);
        jPanel2.add(this.iToDate, new GridConstraints(3, 3, 1, 1, 8, 0, 3, 3,
                new Dimension(120, -1), null, null));
        this.iFromVoucher = new SSTableComboBox<>();
        jPanel2.add(this.iFromVoucher, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iToVoucher = new SSTableComboBox<>();
        jPanel2.add(this.iToVoucher, new GridConstraints(2, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
