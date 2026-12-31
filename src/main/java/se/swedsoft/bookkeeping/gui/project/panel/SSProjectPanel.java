/*
 * 2005-2010
 * $Id$
 */
package se.swedsoft.bookkeeping.gui.project.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewProject;
import se.swedsoft.bookkeeping.gui.util.datechooser.SSDateChooser;
import se.swedsoft.bookkeeping.util.SSDateUtil;

import javax.swing.*;
import java.awt.event.*;
/**
 * @author
 */
public class SSProjectPanel {

    private SSNewProject iProject;

    protected JPanel iPanel;

    private JButton iOkButton;

    private JButton iCancelButton;

    protected JTextArea iDescription;

    protected JTextField iName;

    protected JFormattedTextField iNumber;

    protected JCheckBox iConcluded;

    protected SSDateChooser iConcludedDate;

    /**
     * Default constructor.
     * @param iEdit
     */
    public SSProjectPanel(boolean iEdit) {
        initializeUi();
        iNumber.setEnabled(!iEdit);
        iNumber.setValue("");

        iConcluded.addItemListener(e -> iConcludedDate.setEnabled(iConcluded.isSelected()));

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
                    SwingUtilities.invokeLater(() -> iConcluded.requestFocusInWindow());
                }
            }
        });

        iConcluded.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> {

                                    if (iConcluded.isSelected()) {
                                        iConcludedDate.getEditor().getComponent(0).requestFocusInWindow();
                                    } else {
                                        iOkButton.requestFocusInWindow();
                                    }

                                });
                }
            }
        });

        iConcludedDate.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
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
     * @param iProject
     */
    public void setProject(SSNewProject iProject) {
        this.iProject = iProject;

        iNumber.setValue(iProject.getNumber());
        iName.setText(iProject.getName());
        iDescription.setText(iProject.getDescription());
        iConcluded.setSelected(iProject.getConcluded());
        iConcludedDate.setLocalDate(
                iProject.getLocalConcludedDate() != null
                        ? iProject.getLocalConcludedDate()
                        : SSDateUtil.today());
    }

    /**
     *
     * @return
     */
    public SSNewProject getProject() {
        iProject.setNumber(iNumber.getText());
        iProject.setName(iName.getText());
        iProject.setDescription(iDescription.getText());
        iProject.setConcluded(iConcluded.isSelected());
        iProject.setLocalConcludedDate(iConcludedDate.getLocalDate());

        return iProject;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.project.panel.SSProjectPanel");
        sb.append("{iCancelButton=").append(iCancelButton);
        sb.append(", iConcluded=").append(iConcluded);
        sb.append(", iConcludedDate=").append(iConcludedDate);
        sb.append(", iDescription=").append(iDescription);
        sb.append(", iName=").append(iName);
        sb.append(", iNumber=").append(iNumber);
        sb.append(", iOkButton=").append(iOkButton);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iProject=").append(iProject);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(4, 3, new Insets(4, 4, 4, 4), 4, 1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iNumber = new JFormattedTextField();
        jPanel2.add(this.iNumber, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(150, -1), new Dimension(80, 20)));
        this.iName = new JTextField();
        jPanel2.add(this.iName, new GridConstraints(1, 1, 1, 2, 8, 1, 6, 0,
                null, new Dimension(150, -1), new Dimension(-1, 20)));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(2, 1, 1, 2, 0, 3, 7, 7,
                new Dimension(300, 120), null, null));
        this.iDescription = new JTextArea();
        this.iDescription.setLineWrap(true);
        jScrollPane.setViewportView(this.iDescription);
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("projectpanel.name"));
        jPanel2.add(jLabel, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        jLabel2.setFocusTraversalPolicyProvider(true);
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("projectpanel.number"));
        jPanel2.add(jLabel2, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        jLabel3.setInheritsPopupMenu(false);
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("projectpanel.description"));
        jLabel3.setVerticalAlignment(0);
        jLabel3.setVerticalTextPosition(0);
        jPanel2.add(jLabel3, new GridConstraints(2, 0, 1, 1, 9, 0, 0, 0,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 2, new Insets(0, 0, 0, 0), 4, 1, false, false));
        jPanel2.add(jPanel3, new GridConstraints(3, 1, 1, 1, 0, 3, 3, 3,
                null, null, null));
        this.iConcluded = new JCheckBox();
        SwingText.setButton(this.iConcluded, SSBundle.getBundle().getString("projectpanel.concluded"));
        jPanel3.add(this.iConcluded, new GridConstraints(0, 0, 1, 1, 8, 0, 1, 0,
                null, null, null));
        this.iConcludedDate = new SSDateChooser();
        this.iConcludedDate.setDateFormatString(SSBundle.getBundle().getString("date.formatstring"));
        ((Component)this.iConcludedDate).setEnabled(false);
        jPanel3.add(this.iConcludedDate, new GridConstraints(0, 1, 1, 1, 8, 0, 3, 3,
                new Dimension(160, -1), null, new Dimension(-1, 20)));
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(1, 3, new Insets(0, 4, 4, 4), -1, -1, false, false));
        this.iPanel.add(jPanel4, new GridConstraints(2, 0, 1, 1, 0, 3, 3, 1,
                null, null, null));
        Spacer spacer = new Spacer();
        jPanel4.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
        this.iCancelButton = new JButton();
        SwingText.setButton(this.iCancelButton, SSBundle.getBundle().getString("okcancelpanel.cancelbutton"));
        jPanel4.add(this.iCancelButton, new GridConstraints(0, 2, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
        this.iOkButton = new JButton();
        SwingText.setButton(this.iOkButton, SSBundle.getBundle().getString("okcancelpanel.okbutton"));
        jPanel4.add(this.iOkButton, new GridConstraints(0, 1, 1, 1, 0, 1, 3, 0,
                null, new Dimension(100, -1), null));
    }
}
