package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;

import static se.swedsoft.bookkeeping.print.report.SSSaleReportPrinter.SortingMode;


/**
 * $Id$
 *
 */
public class SSSaleReportDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSDateChooser iToDate;
    private SSDateChooser iFromDate;

    private JRadioButton iSortAscending;
    private JRadioButton iSortDescending;

    private JComboBox<SortingMode> iSort;

    /**
     *
     * @param iMainFrame
     */
    public SSSaleReportDialog(SSMainFrame iMainFrame) {
        super(iMainFrame, SSBundle.getBundle().getString("salereport.dialog.title"));

        initializeUi();
        SSNewAccountingYear iCurrentYear = SSDB.getInstance().getCurrentYear();

        if (iCurrentYear != null) {
            iFromDate.setLocalDate(iCurrentYear.getLocalFrom());
            iToDate.setLocalDate(iCurrentYear.getLocalTo());
        }

        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iSort.setModel(new DefaultComboBoxModel<>(SortingMode.values()));
        iSort.setSelectedItem(SortingMode.Product);

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iSortAscending);
        iGroup.add(iSortDescending);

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
    public SortingMode getSortingMode() {
        return (SortingMode) iSort.getSelectedItem();
    }

    /**
     *
     * @return
     */
    public boolean getAscending() {
        return iSortAscending.isSelected();
    }

    /**
     *
     * @return
     */
    public LocalDate getFrom() {
        return iFromDate.getLocalDate();
    }

    /**
     *
     * @return
     */
    public LocalDate getTo() {
        return iToDate.getLocalDate();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSSaleReportDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iFromDate=").append(iFromDate);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iSort=").append(iSort);
        sb.append(", iSortAscending=").append(iSortAscending);
        sb.append(", iSortDescending=").append(iSortDescending);
        sb.append(", iToDate=").append(iToDate);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(5, 4, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("salereport.dialog.description"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 4, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("salereport.dialog.datum"));
        jPanel2.add(jLabel2, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iFromDate = new SSDateChooser();
        this.iFromDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iFromDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iFromDate, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel3, new GridConstraints(2, 2, 1, 1, 0, 0, 0, 0,
                null, null, null));
        this.iToDate = new SSDateChooser();
        this.iToDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        this.iToDate.setFocusTraversalPolicyProvider(false);
        jPanel2.add(this.iToDate, new GridConstraints(2, 3, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("salereport.dialog.sort"));
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSort = new JComboBox<>();
        jPanel2.add(this.iSort, new GridConstraints(3, 1, 1, 3, 8, 1, 2, 0,
                null, new Dimension(160, -1), null));
        this.iSortAscending = new JRadioButton();
        this.iSortAscending.setSelected(true);
        SwingText.setButton(this.iSortAscending, SSBundle.getBundle().getString("salereport.dialog.sort.ascending"));
        jPanel2.add(this.iSortAscending, new GridConstraints(4, 1, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iSortDescending = new JRadioButton();
        SwingText.setButton(this.iSortDescending, SSBundle.getBundle().getString("salereport.dialog.sort.descending"));
        jPanel2.add(this.iSortDescending, new GridConstraints(4, 3, 1, 1, 8, 0, 3, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
