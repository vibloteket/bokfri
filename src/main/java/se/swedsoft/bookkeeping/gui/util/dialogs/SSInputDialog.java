package se.swedsoft.bookkeeping.gui.util.dialogs;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.components.SSImagePanel;

import javax.swing.*;
import java.awt.event.*;


public class SSInputDialog extends JDialog {
    private JPanel contentPane;
    private JButton buttonOK;
    private JButton buttonCancel;
    private JTextField iIpAddressTextField;
    private SSImagePanel iImage;
    private static String iAddress;

    public SSInputDialog() {
        initializeUi();
        setLocation(400, 300);
        setContentPane(contentPane);
        setModal(true);
        getRootPane().setDefaultButton(buttonOK);
        setTitle("Välj server");
        buttonOK.addActionListener(e -> onOK());

        buttonCancel.addActionListener(e -> onCancel());

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                onCancel();
            }
        });

        contentPane.registerKeyboardAction(e -> onCancel(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    }

    private void onOK() {
        iAddress = iIpAddressTextField.getText();
        dispose();
    }

    private void onCancel() {
        iAddress = null;
        dispose();
    }

    public static String showDialog() {
        SSInputDialog dialog = new SSInputDialog();

        dialog.pack();
        dialog.setVisible(true);
        return iAddress;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.util.dialogs.SSInputDialog");
        sb.append("{buttonCancel=").append(buttonCancel);
        sb.append(", buttonOK=").append(buttonOK);
        sb.append(", contentPane=").append(contentPane);
        sb.append(", iImage=").append(iImage);
        sb.append(", iIpAddressTextField=").append(iIpAddressTextField);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.contentPane = new JPanel();
        this.contentPane.setLayout(new GridLayoutManager(2, 1, new Insets(10, 10, 10, 10), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.contentPane.add(jPanel2, new GridConstraints(1, 0, 1, 1, 0, 3, 3, 1,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), -1, -1, true, false));
        jPanel2.add(jPanel3, new GridConstraints(0, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        this.buttonOK = new JButton();
        this.buttonOK.setText("OK");
        jPanel3.add(this.buttonOK, new GridConstraints(0, 0, 1, 1, 0, 1, 3, 0,
                null, null, null));
        this.buttonCancel = new JButton();
        this.buttonCancel.setText("Avbryt");
        jPanel3.add(this.buttonCancel, new GridConstraints(0, 1, 1, 1, 0, 1, 3, 0,
                null, null, null));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(3, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.contentPane.add(jPanel4, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        JLabel jLabel = new JLabel();
        jLabel.setText("Mata in ip-adressen till datorn som k\u00f6r serverapplikationen");
        jPanel4.add(jLabel, new GridConstraints(0, 0, 1, 2, 8, 0, 0, 0,
                null, null, null));
        SSImagePanel sSImagePanel = new SSImagePanel();
        sSImagePanel.setFocusTraversalPolicyProvider(false);
        sSImagePanel.setImageName("SERVER");
        jPanel4.add(sSImagePanel, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 3,
                null, null, null));
        this.iIpAddressTextField = new JTextField();
        jPanel4.add(this.iIpAddressTextField, new GridConstraints(1, 1, 1, 1, 4, 1, 6, 0,
                new Dimension(75, -1), new Dimension(75, -1), new Dimension(150, -1)));
        SSImagePanel sSImagePanel2 = new SSImagePanel();
        jPanel4.add(sSImagePanel2, new GridConstraints(1, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
    }
}
