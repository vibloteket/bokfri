package se.swedsoft.bookkeeping.gui.sie.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.importexport.sie.util.SIEType;

import javax.swing.*;
import java.awt.event.ActionListener;


/**
 * Date: 2006-feb-22
 * Time: 13:11:54
 */
public class SSExportSIEPanel {

    private JPanel iPanel;

    protected JPanel iSetupPanel;

    private SSButtonPanel iButtonPanel;

    protected JTextField iComment;

    protected JLabel iCommentLabel;

    private JRadioButton iSIERadio1;
    private JRadioButton iSIERadio2;
    private JRadioButton iSIERadio3;
    private JRadioButton iSIERadio4;

    public SSExportSIEPanel() {
        initializeUi();
        ButtonGroup iButtonGroup = new ButtonGroup();

        iButtonGroup.add(iSIERadio1);
        iButtonGroup.add(iSIERadio2);
        iButtonGroup.add(iSIERadio3);
        iButtonGroup.add(iSIERadio4);
    }

    /**
     *
     * @return
     */
    public String getComment() {
        String text = iComment.getText();

        if (text == null) {
            return null;
        }

        return text.length() > 0 ? text : null;
    }

    /**
     *
     * @return
     */
    public SIEType getType() {
        if (iSIERadio1.isSelected()) {
            return SIEType.SIE_1;
        }
        if (iSIERadio2.isSelected()) {
            return SIEType.SIE_2;
        }
        if (iSIERadio3.isSelected()) {
            return SIEType.SIE_3;
        }
        if (iSIERadio4.isSelected()) {
            return SIEType.SIE_4E;
        }

        return SIEType.SIE_NULL;
    }

    /**
     *
     * @param e
     */
    public void addOkAction(ActionListener e) {
        iButtonPanel.addOkActionListener(e);
    }

    /**
     *
     * @param e
     */
    public void addCancelAction(ActionListener e) {
        iButtonPanel.addCancelActionListener(e);
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.sie.panel.SSExportSIEPanel");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iComment=").append(iComment);
        sb.append(", iCommentLabel=").append(iCommentLabel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iSetupPanel=").append(iSetupPanel);
        sb.append(", iSIERadio1=").append(iSIERadio1);
        sb.append(", iSIERadio2=").append(iSIERadio2);
        sb.append(", iSIERadio3=").append(iSIERadio3);
        sb.append(", iSIERadio4=").append(iSIERadio4);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(4, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iSetupPanel = new JPanel();
        this.iSetupPanel.setLayout(new GridLayoutManager(4, 1, new Insets(0, 0, 0, 0), 4, 0, false, false));
        this.iPanel.add(this.iSetupPanel, new GridConstraints(1, 0, 1, 2, 0, 3, 3, 3,
                null, null, null));
        this.iSetupPanel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), SSBundle.getBundle().getString("siepanel.selecttype"), 0, 0, null, null));
        this.iSIERadio1 = new JRadioButton();
        this.iSIERadio1.setSelected(true);
        SwingText.setButton(this.iSIERadio1, SSBundle.getBundle().getString("siepanel.selecttype.1"));
        this.iSetupPanel.add(this.iSIERadio1, new GridConstraints(0, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iSIERadio3 = new JRadioButton();
        SwingText.setButton(this.iSIERadio3, SSBundle.getBundle().getString("siepanel.selecttype.3"));
        this.iSetupPanel.add(this.iSIERadio3, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iSIERadio4 = new JRadioButton();
        SwingText.setButton(this.iSIERadio4, SSBundle.getBundle().getString("siepanel.selecttype.4"));
        this.iSetupPanel.add(this.iSIERadio4, new GridConstraints(3, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iSIERadio2 = new JRadioButton();
        SwingText.setButton(this.iSIERadio2, SSBundle.getBundle().getString("siepanel.selecttype.2"));
        this.iSetupPanel.add(this.iSIERadio2, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iCommentLabel = new JLabel();
        SwingText.setLabel(this.iCommentLabel, SSBundle.getBundle().getString("siepanel.comment"));
        this.iPanel.add(this.iCommentLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iComment = new JTextField();
        this.iPanel.add(this.iComment, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                new Dimension(250, -1), new Dimension(150, -1), new Dimension(250, 20)));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(3, 1, 1, 1, 0, 3, 7, 1,
                null, null, null));
    }
}
