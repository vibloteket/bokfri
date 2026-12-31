package se.swedsoft.bookkeeping.print.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.datechooser.panel.SSQuarterChooser;
import se.swedsoft.bookkeeping.gui.util.datechooser.panel.SSYearChooser;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;


/**
 * $Id$
 *
 */
public class SSQuarterReportDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private SSQuarterChooser iQuarterChooser;

    private SSYearChooser iYearChooser;

    /**
     * @param iFrame
     */
    public SSQuarterReportDialog(SSMainFrame iFrame) {
        super(iFrame, SSBundle.getBundle().getString("quarterreport.dialog.title"));

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iYearChooser.addChangeListener(e -> iQuarterChooser.setLocalDate(iYearChooser.getLocalDate()));
    }

    /**
     *
     * @return
     */
    public LocalDate getDate() {
        return iQuarterChooser.getLocalDate();
    }

    /**
     *
     * @return
     */
    public LocalDate getEndDate() {
        return iQuarterChooser.getLocalEndDate();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSQuarterReportDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iQuarterChooser=").append(iQuarterChooser);
        sb.append(", iYearChooser=").append(iYearChooser);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 4, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("quarterreport.dialog.description"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 4, 8, 0, 0, 0,
                null, null, null));
        this.iYearChooser = new SSYearChooser();
        jPanel2.add(this.iYearChooser, new GridConstraints(1, 1, 1, 1, 8, 0, 3, 3,
                null, new Dimension(80, -1), null));
        this.iQuarterChooser = new SSQuarterChooser();
        jPanel2.add(this.iQuarterChooser, new GridConstraints(1, 2, 1, 1, 8, 0, 3, 3,
                null, new Dimension(60, -1), null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(1, 3, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("quarterreport.dialog.quarter"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
    }
}
