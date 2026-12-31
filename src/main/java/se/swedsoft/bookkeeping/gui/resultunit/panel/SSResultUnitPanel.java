/*
 * 2005-2010
 * $Id$
 */
package se.swedsoft.bookkeeping.gui.resultunit.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewResultUnit;

import javax.swing.*;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 */
public class SSResultUnitPanel {

    private SSNewResultUnit iResultUnit;

    protected JPanel iPanel;

    private JButton iOkButton;

    private JButton iCancelButton;

    protected JTextField iName;

    protected JFormattedTextField iNumber;

    protected JTextArea iDescription;

    /**
     * Default constructor.
     * @param iEdit
     */
    public SSResultUnitPanel(boolean iEdit) {
        initializeUi();
        iNumber.setEnabled(!iEdit);

        SwingUtilities.invokeLater(() -> {

                if (iNumber.isEnabled()) {
                    iNumber.requestFocusInWindow();
                } else {
                    iName.requestFocusInWindow();
                }

            });

        iNumber.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iName.requestFocusInWindow());
                }
            }
        });

        iName.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iDescription.requestFocusInWindow());
                }
            }
        });

        iDescription.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOkButton.requestFocusInWindow());
                }
            }
        });

        iOkButton.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    SwingUtilities.invokeLater(() -> iCancelButton.requestFocusInWindow());
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> {

                            for (ActionListener al : iOkButton.getActionListeners()) {
                                al.actionPerformed(null);
                            }

                        });
                }
            }
        });

        iCancelButton.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                    SwingUtilities.invokeLater(() -> iOkButton.requestFocusInWindow());
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> {

                            for (ActionListener al : iCancelButton.getActionListeners()) {
                                al.actionPerformed(null);
                            }

                        });
                }
            }
        });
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
     * @param pActionListener
     */

    public void addOkAction(ActionListener pActionListener) {
        iOkButton.addActionListener(pActionListener);
    }

    /**
     *
     * @param pActionListener
     */
    public void addCancelAction(ActionListener pActionListener) {
        iCancelButton.addActionListener(pActionListener);
    }

    /**
     *
     * @param iResultUnit
     */
    public void setResultUnit(SSNewResultUnit iResultUnit) {
        this.iResultUnit = iResultUnit;

        iNumber.setValue(iResultUnit.getNumber());
        iName.setText(iResultUnit.getName());
        iDescription.setText(iResultUnit.getDescription());
    }

    /**
     *
     * @return
     */
    public SSNewResultUnit getResultUnit() {
        iResultUnit.setNumber(iNumber.getValue().toString());
        iResultUnit.setName(iName.getText());
        iResultUnit.setDescription(iDescription.getText());
        return iResultUnit;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.resultunit.panel.SSResultUnitPanel");
        sb.append("{iCancelButton=").append(iCancelButton);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iName=").append(iName);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iResultUnit=").append(iResultUnit);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 3, new Insets(0, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 1,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel2.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iCancelButton = new JButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        jPanel2.add(this.iCancelButton, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
        this.iOkButton = new JButton();
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("okcancelpanel.okbutton"));
        jPanel2.add(this.iOkButton, new GridConstraints(0, 1, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(3, 2, new Insets(4, 4, 4, 4), 4, 1, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iName = new JTextField();
        this.iName.setInheritsPopupMenu(true);
        jPanel3.add(this.iName, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), new Dimension(-1, 20)));
        JLabel jLabel = new JLabel();
        jLabel.setFocusTraversalPolicyProvider(true);
        jLabel.setInheritsPopupMenu(true);
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("resultunitpanel.number"));
        jPanel3.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        ((Component)jLabel2).setEnabled(true);
        jLabel2.setFocusTraversalPolicyProvider(true);
        jLabel2.setInheritsPopupMenu(true);
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("resultunitpanel.name"));
        jPanel3.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        jLabel3.setInheritsPopupMenu(false);
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("resultunitpanel.description"));
        jLabel3.setVerticalAlignment(0);
        jLabel3.setVerticalTextPosition(0);
        jPanel3.add(jLabel3, new GridConstraints(2, 0, 1, 1, 9, 0, 0, 0,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel3.add(jScrollPane, new GridConstraints(2, 1, 1, 1, 0, 3, 7, 7,
                new Dimension(300, 120), null, null));
        this.iDescription = new JTextArea();
        this.iDescription.setLineWrap(true);
        jScrollPane.setViewportView(this.iDescription);
        this.iNumber = new JFormattedTextField();
        jPanel3.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), new Dimension(80, 20)));
    }
}
