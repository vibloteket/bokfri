package se.swedsoft.bookkeeping.gui.util.dialogs;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;


/**
 * User: Andreas Lago
 * Date: 2006-mar-23
 * Time: 14:25:51
 */
public class SSNameDescriptionDialog extends SSDialog {

    private JPanel iPanel;

    private JButton iOkButton;

    private JButton iCancelButton;

    private JTextField iDescription;

    private JTextField iName;

    private int iModalResult;

    /**
     * @param iFrame
     * @param title
     */
    public SSNameDescriptionDialog(JFrame iFrame, String title) {
        super(iFrame, title);
        initializeUi();
        add(iPanel, BorderLayout.CENTER);

        iModalResult = JOptionPane.CANCEL_OPTION;
        iOkButton.addActionListener(e -> {

                iModalResult = JOptionPane.OK_OPTION;

                closeDialog();

            });

        iCancelButton.addActionListener(e -> {

                iModalResult = JOptionPane.CANCEL_OPTION;
                closeDialog();

            });
        pack();
        setLocationRelativeTo(iFrame);
    }

    /**
     * @param iDialog
     * @param title
     */
    public SSNameDescriptionDialog(JDialog iDialog, String title) {
        super(iDialog, title);
        initializeUi();
        add(iPanel, BorderLayout.CENTER);

        iModalResult = JOptionPane.CANCEL_OPTION;
        iOkButton.addActionListener(e -> {

                iModalResult = JOptionPane.OK_OPTION;

                closeDialog();

            });

        iCancelButton.addActionListener(e -> {

                iModalResult = JOptionPane.CANCEL_OPTION;
                closeDialog();

            });
        pack();
        setLocationRelativeTo(iDialog);
    }

    /**
     *
     * @return
     */
    @Override
    public String getName() {
        return iName.getText();
    }

    /**
     *
     * @param iName
     */
    @Override
    public void setName(String iName) {
        this.iName.setText(iName);
    }

    /**
     *
     * @return
     */
    public String getDescription() {
        return iDescription.getText();
    }

    /**
     *
     * @param iDescription
     */
    public void setDescription(String iDescription) {
        this.iDescription.setText(iDescription);
    }

    /**
     *
     * @return
     */
    @Override
    public int showDialog() {
        setVisible(true);
        return iModalResult;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.util.dialogs.SSNameDescriptionDialog");
        sb.append("{iCancelButton=").append(iCancelButton);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iModalResult=").append(iModalResult);
        sb.append(", iName=").append(iName);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 3, new Insets(0, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iOkButton = new JButton();
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("okcancelpanel.okbutton"));
        jPanel2.add(this.iOkButton, new GridConstraints(0, 1, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
        this.iCancelButton = new JButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        jPanel2.add(this.iCancelButton, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("namedescriptionpanel.name"));
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("namedescriptionpanel.description"));
        jPanel3.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iName = new JTextField();
        jPanel3.add(this.iName, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(80, -1), new Dimension(80, -1)));
        this.iDescription = new JTextField();
        jPanel3.add(this.iDescription, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        Spacer spacer2 = new Spacer();
        this.iPanel.add(spacer2, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
