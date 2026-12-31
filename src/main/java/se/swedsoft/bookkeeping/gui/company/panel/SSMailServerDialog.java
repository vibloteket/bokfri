package se.swedsoft.bookkeeping.gui.company.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import org.fribok.bookkeeping.data.util.ConnectionSecurity;
import se.swedsoft.bookkeeping.data.system.SSMail;
import se.swedsoft.bookkeeping.data.util.SSMailServer;
import se.swedsoft.bookkeeping.data.util.SSMailServerException;
import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * A dialog where the user can enter info about a mail server to send mail with.
 *
 * When opened it takes a SSMailServer and sets the fields of the dialog, and
 * returns a new SSMailServer with the new information.
 *
 * Opened from SSCompanyPageAdditional.
 *
 * @author jensli
 *
 * $Id$
 *
 */
public class SSMailServerDialog extends SSDialog {    private static final Logger LOG = LoggerFactory.getLogger(SSMailServerDialog.class);


    private JPanel contentPane;
    private JTextField addressText;
    private JLabel addressLabel;
    private JTextField bccAddressesText;
    private JLabel bccAddressesLabel;
    private JCheckBox authCheckbox;
    private JLabel connectionSecurityLabel;
    private JComboBox<ConnectionSecurity> connectionSecurityCombobox;
    private JLabel userNameLabel;
    private JTextField usernameText;
    private JPasswordField passwordField;
    private JLabel passwordLabel;
    private JLabel portLabel;
    private JTextField portField;
    private SSButtonPanel iButtonPanel;

    private JDialog iParent;

    private SSMailServer iMailServer;

    private boolean shouldSave;

    public SSMailServerDialog(JDialog iParent) {

        super(iParent,
                SSBundle.getBundle().getString("companypanel.basic.server_dialog_title"));

        this.iParent = iParent;

        initializeUi();
        setLocationRelativeTo(iParent);

        setContentPane(contentPane);
        setModal(true);

        iButtonPanel.getOkButton().addActionListener(e -> onOK());

        iButtonPanel.getCancelButton().addActionListener(e -> onCancel());

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        authCheckbox.addItemListener(e -> onNewAuthState(e.getStateChange() == ItemEvent.SELECTED));
	for (ConnectionSecurity type : ConnectionSecurity.values()) {
	    connectionSecurityCombobox.addItem(type);
	}

        pack();
    }

    /**
     * Sets the text of the fields in the dialog from the data in server.
     * @param server
     */
    private void loadFieldsFromServer(SSMailServer server) {

        addressText.setText(server.getURI().getHost());
        bccAddressesText.setText(server.getBccAddresses());
        authCheckbox.setSelected(server.isAuth());
	try {
	    connectionSecurityCombobox.setSelectedIndex(server.getConnectionSecurity().getIndex());
	} catch (NullPointerException ex) { 
	    LOG.info("Just missing new connection security values of dialogue. Nothing to worry about.");
	}
        usernameText.setText(server.getUsername());
        passwordField.setText(SSMail.crypter.decrypt(server.getPassword()));
        portField.setText(Integer.toString(server.getURI().getPort()));

        onNewAuthState(server.isAuth());
    }

    /**
     * Reads the fields of the dialog and constructs a SSMailServer from
     * that, throwing if there was a format error in the fields.
     * @throws SSMailServerException
     * @return
     */
    private SSMailServer getServerFromFields() throws SSMailServerException {

        int port;

        try {
            port = Integer.parseInt(portField.getText());
        } catch (NumberFormatException e) {
            throw new SSMailServerException("parse error for portField",
                    "mailserver.number_error");
        }

        return SSMailServer.makeIfValid("NONAME", addressText.getText(), port,
                bccAddressesText.getText(), authCheckbox.isSelected(),
                (ConnectionSecurity) connectionSecurityCombobox.getSelectedItem(), usernameText.getText(),
                SSMail.crypter.encrypt(String.valueOf(passwordField.getPassword())));
    }

    /**
     * The method for opening the dialog. The data from server will be
     * copied to the text fields of the dialog, a SSMailServer constructed
     * from the edited fields will be returned.
     * @param server
     * @return
     */
    public SSMailServer showServerQuery(SSMailServer server) {

        if (server != null) {
            loadFieldsFromServer(server);
        }

        iMailServer = server;

        setVisible();

        return iMailServer;
    }

    /**
     * Disables/enables the authorisation components
     * @param isEnabled
     */
    private void onNewAuthState(boolean isEnabled) {
        passwordField.setEnabled(isEnabled);
        passwordLabel.setEnabled(isEnabled);
        usernameText.setEnabled(isEnabled);
        userNameLabel.setEnabled(isEnabled);
    }

    /**
     * Called when the Ok button is clicked. Reads the fields of the dialog, constructs a
     * SSMailServer from them and sets iMailServer with that. Then close the dialog.
     *
     * If there was an error in the fields, open a dialog to inform about that.
     */
    private void onOK() {

        boolean shouldDiscard = true;

        try {
            iMailServer = getServerFromFields();
        } catch (SSMailServerException exc) {
            shouldDiscard = queryShouldDiscard(
                    SSBundle.getBundle().getString(exc.getResourceName()));
        }

        // Close the dialog, else leave dialog open and let user
        // fix the data
        if (shouldDiscard) {
            closeDialog(JOptionPane.OK_OPTION);
        }

    }

    /**
     * Opends a dialog asking if the user wants to discard the faulty info.
     * @param message
     * @return
     */
    private boolean queryShouldDiscard(String message) {

        int res = JOptionPane.showConfirmDialog(this,
                message + "\n\n"
                + SSBundle.getBundle().getString("companypanel.basic.server_error_message"),
                SSBundle.getBundle().getString("companypanel.basic.server_error_title"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.ERROR_MESSAGE);

        return res == JOptionPane.OK_OPTION;
    }

    /**
     * Closes the dialog without saving
     */
    private void onCancel() {
        closeDialog(JOptionPane.CANCEL_OPTION);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.panel.SSMailServerDialog");
        sb.append("{addressLabel=").append(addressLabel);
        sb.append(", addressText=").append(addressText);
        sb.append(", bccAddressesText=").append(bccAddressesText);
        sb.append(", authCheckbox=").append(authCheckbox);
        sb.append(", connectionSecurityLabel=").append(connectionSecurityLabel);
        sb.append(", connectionSecurityCombobox=").append(connectionSecurityCombobox);
        sb.append(", contentPane=").append(contentPane);
        sb.append(", iButtonPanel=").append(iButtonPanel);
        sb.append(", iMailServer=").append(iMailServer);
        sb.append(", iParent=").append(iParent);
        sb.append(", passwordField=").append(passwordField);
        sb.append(", passwordLabel=").append(passwordLabel);
        sb.append(", portField=").append(portField);
        sb.append(", portLabel=").append(portLabel);
        sb.append(", shouldSave=").append(shouldSave);
        sb.append(", userNameLabel=").append(userNameLabel);
        sb.append(", usernameText=").append(usernameText);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.contentPane = new JPanel();
        this.contentPane.setLayout(new GridLayoutManager(2, 1, new Insets(10, 10, 10, 10), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(7, 2, new Insets(5, 5, 5, 5), -1, -1, false, true));
        this.contentPane.add(jPanel2, new GridConstraints(0, 0, 1, 1, 8, 0, 7, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, new Color(-16777216)));
        this.addressLabel = new JLabel();
        SwingText.setLabel(this.addressLabel, SSBundle.getBundle().getString("companypanel.basic.server_address"));
        jPanel2.add(this.addressLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(-1, 20), null, null));
        this.addressText = new JTextField();
        jPanel2.add(this.addressText, new GridConstraints(0, 1, 1, 1, 1, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.bccAddressesLabel = new JLabel();
        SwingText.setLabel(this.bccAddressesLabel, SSBundle.getBundle().getString("companypanel.basic.bccaddresses"));
        jPanel2.add(this.bccAddressesLabel, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.bccAddressesText = new JTextField();
        jPanel2.add(this.bccAddressesText, new GridConstraints(2, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.connectionSecurityLabel = new JLabel();
        SwingText.setLabel(this.connectionSecurityLabel, SSBundle.getBundle().getString("companypanel.basic.server_connectionsecurity"));
        jPanel2.add(this.connectionSecurityLabel, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(-1, 20), null, null));
        this.connectionSecurityCombobox = new JComboBox<>();
        jPanel2.add(this.connectionSecurityCombobox, new GridConstraints(3, 1, 1, 1, 8, 1, 2, 0,
                null, null, null));
        this.authCheckbox = new JCheckBox();
        this.authCheckbox.setSelected(true);
        SwingText.setButton(this.authCheckbox, SSBundle.getBundle().getString("companypanel.basic.use_auth"));
        jPanel2.add(this.authCheckbox, new GridConstraints(4, 0, 1, 1, 9, 0, 0, 0,
                null, null, null));
        this.userNameLabel = new JLabel();
        SwingText.setLabel(this.userNameLabel, SSBundle.getBundle().getString("companypanel.basic.username"));
        jPanel2.add(this.userNameLabel, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.usernameText = new JTextField();
        jPanel2.add(this.usernameText, new GridConstraints(5, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.passwordLabel = new JLabel();
        SwingText.setLabel(this.passwordLabel, SSBundle.getBundle().getString("companypanel.basic.password"));
        jPanel2.add(this.passwordLabel, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.passwordField = new JPasswordField();
        this.passwordField.setEchoChar('\u25cf');
        jPanel2.add(this.passwordField, new GridConstraints(6, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.portLabel = new JLabel();
        SwingText.setLabel(this.portLabel, SSBundle.getBundle().getString("companypanel.basic.server_port"));
        jPanel2.add(this.portLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.portField = new JTextField();
        jPanel2.add(this.portField, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), null));
        this.iButtonPanel = new SSButtonPanel();
        JComponent jComponent = this.iButtonPanel.getContentPanel();
        this.contentPane.add(jComponent, new GridConstraints(1, 0, 1, 1, 4, 0, 7, 1,
                null, null, null));
        this.bccAddressesLabel.setLabelFor(this.bccAddressesText);
        this.userNameLabel.setLabelFor(this.usernameText);
    }
}
