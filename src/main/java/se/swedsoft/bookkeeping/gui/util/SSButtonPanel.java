package se.swedsoft.bookkeeping.gui.util;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.components.SSButton;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;


/**
 * User: Andreas Lago
 * Date: 2006-apr-21
 * Time: 11:15:56
 */
public class SSButtonPanel extends JPanel {
    private JPanel iPanel;

    private SSButton iCancelButton;

    private SSButton iOkButton;

    /**
     * Creates a new {@code JPanel} with a double buffer
     * and a flow layout.
     */
    public SSButtonPanel() {
        initializeUi();
        setLayout(new BorderLayout());

        add(iPanel, BorderLayout.CENTER);
    }

    /**
     * Add a action thats invoked when the ok button is pressed.
     *
     * @param iListener the action listener
     */
    public void addOkActionListener(ActionListener iListener) {
        iOkButton.addActionListener(iListener);
    }

    /**
     *  Add a action thats invoked when the cancel button is pressed.
     *
     * @param iListener the action listener
     */
    public void addCancelActionListener(ActionListener iListener) {
        iCancelButton.addActionListener(iListener);
    }

    /**
     *
     * @return the cancel button
     */
    public SSButton getCancelButton() {
        return iCancelButton;
    }

    /**
     *
     * @return the ok button
     */
    public SSButton getOkButton() {
        return iOkButton;
    }

    /**
     * Used to clean up references making sure the garbage collector
     * is able to clean up the object.
     */
    public void dispose() {
        iPanel.removeAll();
        iPanel = null;
        iCancelButton.dispose();
        iCancelButton = null;
        iOkButton.dispose();
        iOkButton = null;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.util.SSButtonPanel");
        sb.append("{iCancelButton=").append(iCancelButton);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(1, 3, new Insets(0, 0, 0, 0), 2, 0, false, false));
        this.iCancelButton = new SSButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        this.iPanel.add(this.iCancelButton, new GridConstraints(0, 1, 1, 1, 0, 0, 3, 3,
                null, new Dimension(100, -1), new Dimension(-1, 28)));
        this.iOkButton = new SSButton();
        ((Component)this.iOkButton).setEnabled(true);
        this.iOkButton.setIconName("");
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("okcancelpanel.okbutton"));
        this.iPanel.add(this.iOkButton, new GridConstraints(0, 2, 1, 1, 0, 0, 3, 3,
                null, new Dimension(100, -1), null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
    }

    /** Returns the button content for the mail server dialog. */
    public JPanel getContentPanel() {
        return iPanel;
    }
}
