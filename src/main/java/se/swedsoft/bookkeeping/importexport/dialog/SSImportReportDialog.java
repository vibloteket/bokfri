package se.swedsoft.bookkeeping.importexport.dialog;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * $Id$
 *
 */
public class SSImportReportDialog extends SSDialog {

    private JPanel iPanel;

    private JTextPane iTextPane;
    private SSButtonPanel iButtonPanel;

    /**
     * @param iFrame
     * @param title
     */
    public SSImportReportDialog(JFrame iFrame, String title) {
        super(iFrame, title);

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addOkActionListener(e -> closeDialog(JOptionPane.OK_OPTION));

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());
    }

    /**
     *
     * @param t
     */
    public void setText(String t) {
        iTextPane.setText(t);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.importexport.dialog.SSImportReportDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTextPane=").append(iTextPane);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JScrollPane jScrollPane = new JScrollPane();
        this.iPanel.add(jScrollPane, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iTextPane = new JTextPane();
        this.iTextPane.setContentType("text/html");
        this.iTextPane.setEditable(false);
        jScrollPane.setViewportView(this.iTextPane);
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
