package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.calc.math.SSAccountMath;
import se.swedsoft.bookkeeping.data.SSAccount;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSNewAccountingYear;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.SSSelectionListener;
import se.swedsoft.bookkeeping.gui.util.components.SSTableComboBox;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSAccountTableModel;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.List;
import org.fribok.bookkeeping.service.vat.VatReportingPeriod;
import org.fribok.bookkeeping.service.vat.VatReportingPeriod.Range;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * $Id$
 *
 */
public class SSVATReportDialog extends SSDialog {    private static final Logger LOG = LoggerFactory.getLogger(SSVATReportDialog.class);


    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSDateChooser iTo;

    private SSDateChooser iFrom;

    private SSTableComboBox<SSAccount> iAccountA;
    private SSTableComboBox<SSAccount> iAccountR1;
    private SSTableComboBox<SSAccount> iAccountR2;

    private JLabel iPeriodNote;
    private JCheckBox iManualPeriod;
    private Range iSelectedYear;
    private boolean iNeedsManualPeriod;

    private JLabel startVoucherLabel;
    private JTextField txtStartVoucher;
    private JTextField txtAccountR2;
    private JTextField txtAccountR1;
    private JTextField txtAccountA;

    /**
     *
     * @param iMainFrame
     */
    public SSVATReportDialog(SSMainFrame iMainFrame) {
        this(iMainFrame, LocalDate.now(), SSDB.getInstance().getCurrentCompany(),
                SSDB.getInstance().getCurrentYear(), SSDB.getInstance().getYears());
    }

    SSVATReportDialog(SSMainFrame iMainFrame, LocalDate today, SSNewCompany company,
            SSNewAccountingYear selectedYear, List<SSNewAccountingYear> years) {
        super(iMainFrame, SSBundle.getBundle().getString("vatreport2007.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        setStartVoucher(1);

        iAccountA.setModel(SSAccountTableModel.getDropDownModel());
        iAccountA.setSearchColumns(0);
        iAccountA.setAllowCustomValues(false);

        iAccountR1.setModel(SSAccountTableModel.getDropDownModel());
        iAccountR1.setSearchColumns(0);
        iAccountR1.setAllowCustomValues(false);

        iAccountR2.setModel(SSAccountTableModel.getDropDownModel());
        iAccountR2.setSearchColumns(0);
        iAccountR2.setAllowCustomValues(false);

        iAccountR1.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount selected) {
                txtAccountR1.setText(selected == null ? "" : selected.getDescription());
            }
        });
        iAccountR2.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount selected) {
                txtAccountR2.setText(selected == null ? "" : selected.getDescription());
            }
        });
        iAccountA.addSelectionListener(new SSSelectionListener<>() {
            public void selected(SSAccount selected) {
                txtAccountA.setText(selected == null ? "" : selected.getDescription());
            }
        });

        iAccountR1.setSelected(getSettlementAccount(1650, "R1"), true);
        iAccountR2.setSelected(getSettlementAccount(2650, "R2"), true);
        iAccountA.setSelected(getSettlementAccount(3740, "A"), true);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> {
            if (periodIsAllowed()) setModalResult(JOptionPane.OK_OPTION, true);
        });

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iSelectedYear = new Range(selectedYear.getLocalFrom(), selectedYear.getLocalTo());
        var suggestion = VatReportingPeriod.suggest(company.getVatPeriod(), today,
                years.stream().map(y -> new Range(y.getLocalFrom(), y.getLocalTo())).toList());
        iNeedsManualPeriod = suggestion.isEmpty();
        Range dates = suggestion.orElse(iSelectedYear);
        iFrom.setLocalDate(dates.from());
        iTo.setLocalDate(dates.to());
        iManualPeriod.setVisible(iNeedsManualPeriod);
        iManualPeriod.addActionListener(e -> updatePeriodState());
        iFrom.addChangeListener(e -> updatePeriodState());
        iTo.addChangeListener(e -> updatePeriodState());
        updatePeriodState();
    }

    private boolean periodIsAllowed() {
        return VatReportingPeriod.within(new Range(getFrom(), getTo()), iSelectedYear)
                && (!iNeedsManualPeriod || iManualPeriod.isSelected());
    }

    private void updatePeriodState() {
        String key;
        if (getFrom() == null || getTo() == null || getFrom().isAfter(getTo())) {
            key = "vatperiod.report.invalid";
        } else if (!VatReportingPeriod.within(new Range(getFrom(), getTo()), iSelectedYear)) {
            key = "vatperiod.report.outside";
        } else {
            key = iNeedsManualPeriod ? "vatperiod.report.manual" : "vatperiod.report.proposed";
        }
        iPeriodNote.setText("<html><body style='width:320px'>"
                + SSBundle.getBundle().getString(key) + "</body></html>");
        iButtonPanel.getOkButton().setEnabled(periodIsAllowed());
        pack();
    }

    private SSAccount getSettlementAccount(int accountNumber, String vatCode) {
        SSAccount standardAccount = SSDB.getInstance().getCurrentYear()
                .getAccountPlan().getAccount(accountNumber);
        if (standardAccount != null) {
            return standardAccount;
        }
        return SSAccountMath.getAccountWithVATCode(SSDB.getInstance().getAccounts(), vatCode,
                null).orElse(null);
    }

    /**
     *
     * @return
     */
    public LocalDate getTo() {
        return iTo.getLocalDate();
    }

    /**
     *
     * @param to
     */
    public void setTo(LocalDate to) {
        iTo.setLocalDate(to);
        updatePeriodState();
    }

    /**
     *
     * @return
     */
    public LocalDate getFrom() {
        return iFrom.getLocalDate();
    }

    /**
     *
     * @param from
     */
    public void setFrom(LocalDate from) {
        iFrom.setLocalDate(from);
        updatePeriodState();
    }

    /**
     *
     * @return
     */
    public int getStartVoucher() {
	int startVoucher = 1;
        try {
            startVoucher = Integer.parseInt(txtStartVoucher.getText());
        } catch (NumberFormatException e) {
	    LOG.error("Kunde inte hantera som siffra: " + txtStartVoucher.getText());
        }
        return startVoucher;
    }

    /**
     *
     * @param from
     */
    public void setStartVoucher(final int startVoucher) {
        txtStartVoucher.setText(Integer.toString(startVoucher));
    }

    /**
     *
     * @return
     */
    public SSAccount getAccountR1() {
        return iAccountR1.getSelected();
    }

    /**
     *
     * @return
     */
    public SSAccount getAccountR2() {
        return iAccountR2.getSelected();
    }

    /**
     *
     * @return
     */
    public SSAccount getAccountA() {
        return iAccountA.getSelected();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSVATReportDialog");
        sb.append("{iAccountA=").append(iAccountA);
        sb.append(", iAccountR1=").append(iAccountR1);
        sb.append(", iAccountR2=").append(iAccountR2);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iFrom=").append(iFrom);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTo=").append(iTo);
        sb.append(", txtStartVoucher=").append(txtStartVoucher);
        sb.append(", txtAccountA=").append(txtAccountA);
        sb.append(", txtAccountR1=").append(txtAccountR1);
        sb.append(", txtAccountR2=").append(txtAccountR2);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(3, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("vatreport2015.dialog.date"), 0, 0, null, null));
        this.iFrom = new SSDateChooser();
        jPanel2.add(this.iFrom, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("date.separator"));
        jPanel2.add(jLabel3, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTo = new SSDateChooser();
        jPanel2.add(this.iTo, new GridConstraints(0, 2, 1, 1, 8, 0, 3, 3,
                null, new Dimension(160, -1), null));
        this.iPeriodNote = new JLabel();
        jPanel2.add(this.iPeriodNote, new GridConstraints(2, 0, 1, 3, 8, 1, 3, 0,
                null, null, null));
        this.iManualPeriod = new JCheckBox();
        SwingText.setButton(this.iManualPeriod, SSBundle.getBundle().getString("vatperiod.report.confirm"));
        jPanel2.add(this.iManualPeriod, new GridConstraints(3, 0, 1, 3, 8, 1, 3, 0,
                null, null, null));
        this.startVoucherLabel = new JLabel();
        SwingText.setLabel(this.startVoucherLabel, SSBundle.getBundle().getString("vatreport2015.dialog.startvoucher"));
        jPanel2.add(this.startVoucherLabel, new GridConstraints(1, 0, 1, 2, 8, 0, 0, 0,
                new Dimension(-1, 20), null, null));
        this.txtStartVoucher = new JTextField();
        jPanel2.add(this.txtStartVoucher, new GridConstraints(1, 2, 1, 1, 1, 1, 6, 0,
                null, new Dimension(120, -1), null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(2, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 3, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("vatreport2015.dialog.accounts"), 0, 0, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("vatreport2015.dialog.accountR2"));
        jPanel3.add(jLabel4, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iAccountR1 = new SSTableComboBox<>();
        jPanel3.add(this.iAccountR1, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iAccountR2 = new SSTableComboBox<>();
        jPanel3.add(this.iAccountR2, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        this.iAccountA = new SSTableComboBox<>();
        jPanel3.add(this.iAccountA, new GridConstraints(2, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(120, -1), null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("vatreport2015.dialog.accountA"));
        jPanel3.add(jLabel5, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.txtAccountR1 = new JTextField();
        this.txtAccountR1.setEditable(false);
        jPanel3.add(this.txtAccountR1, new GridConstraints(0, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.txtAccountR2 = new JTextField();
        this.txtAccountR2.setEditable(false);
        jPanel3.add(this.txtAccountR2, new GridConstraints(1, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.txtAccountA = new JTextField();
        this.txtAccountA.setEditable(false);
        jPanel3.add(this.txtAccountA, new GridConstraints(2, 2, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("vatreport2015.dialog.accountR1"));
        jPanel3.add(jLabel6, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
    }
}
