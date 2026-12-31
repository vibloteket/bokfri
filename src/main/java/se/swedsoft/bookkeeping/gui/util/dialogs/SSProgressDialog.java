package se.swedsoft.bookkeeping.gui.util.dialogs;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.components.SSProgressBar;
import se.swedsoft.bookkeeping.gui.SSMainFrame;

import javax.swing.*;
import java.awt.*;


/**
 * User: Fredrik Stigsson
 * Date: 2006-feb-01
 * Time: 16:32:05
 */
public class SSProgressDialog extends SSDialog {

    private JPanel iPanel;

    /**
     *
     * @param iFrame
     * @param iTitle
     */
    public SSProgressDialog(JFrame iFrame, String iTitle) {
        super(iFrame, iTitle, false);

        initializeUi();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        setPanel(iPanel);

        pack();
        setLocationRelativeTo(iFrame);
    }

    /**
     *
     * @param iDialog
     * @param iTitle
     */
    public SSProgressDialog(JDialog iDialog, String iTitle) {
        super(iDialog, iTitle, false);

        initializeUi();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        setPanel(iPanel);

        pack();
        setLocationRelativeTo(iDialog);
    }

    /**
     *
     * @param iFrame
     * @param iAction
     */
    public static void runProgress(JFrame iFrame, final Runnable iAction) {
        runProgress(iFrame, "", iAction);
    }

    /**
     *
     * @param iFrame
     * @param iTitle
     * @param iAction
     */
    public static void runProgress(JFrame iFrame, String iTitle, final Runnable iAction) {
        final SSProgressDialog dialog = new SSProgressDialog(iFrame, iTitle);

        dialog.setCursor(new Cursor(Cursor.WAIT_CURSOR));
        dialog.setVisible();

        new Thread(() -> {
                try {
                    iAction.run();
                } catch (RuntimeException e) {
                    SwingUtilities.invokeLater(() -> SSUnexpectedErrorDialog.showDialog(iFrame,
                            "Ett oväntat fel har inträffat", e.getLocalizedMessage(), e));
                } finally {
                    dialog.setCursor(new Cursor(Cursor.DEFAULT_CURSOR));
                    dialog.setVisible(false);
                    dialog.dispose();
                }
        }).start();
    }

    /**
     *
     * @param iDialog
     * @param iAction
     */
    public static void runProgress(JDialog iDialog, final Runnable iAction) {
        runProgress(iDialog, "", iAction);
    }

    /**
     *
     * @param iDialog
     * @param iTitle
     * @param iAction
     */
    public static void runProgress(JDialog iDialog, String iTitle, final Runnable iAction) {
        final SSProgressDialog dialog = new SSProgressDialog(iDialog, iTitle);

        dialog.setCursor(new Cursor(Cursor.WAIT_CURSOR));
        dialog.setVisible();

        new Thread(() -> {
                try {
                    iAction.run();
                } catch (RuntimeException e) {
                    SwingUtilities.invokeLater(() -> SSUnexpectedErrorDialog.showDialog(
                            SSMainFrame.getInstance(), "Ett oväntat fel har inträffat",
                            e.getLocalizedMessage(), e));
                } finally {
                    dialog.setCursor(new Cursor(Cursor.DEFAULT_CURSOR));
                    dialog.setVisible(false);
                    dialog.dispose();
                }
        }).start();
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.util.dialogs.SSProgressDialog");
        sb.append("{iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        ((Component)this.iPanel).setEnabled(false);
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 1, new Insets(12, 12, 0, 12), -1, -1, true, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("report.progressdialog.message"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 1, new Insets(0, 12, 12, 12), -1, -1, false, true));
        this.iPanel.add(jPanel3, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        SSProgressBar sSProgressBar = new SSProgressBar();
        sSProgressBar.setBorderPainted(true);
        sSProgressBar.setStringPainted(false);
        sSProgressBar.setValue(50);
        jPanel3.add(sSProgressBar, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                new Dimension(250, -1), null, null));
    }
}
