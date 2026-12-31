package se.swedsoft.bookkeeping.print.dialog;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Locale;


/**
 * $Id$
 *
 */
public class SSLanguageDialog extends SSDialog {

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;
    private JRadioButton iLanguageRadioSwedish;
    private JRadioButton iLanguageRadioEnglish;

    /**
     *
     * @param iMainFrame
     * @param iTitle
     */
    public SSLanguageDialog(SSMainFrame iMainFrame, String iTitle) {
        super(iMainFrame, iTitle);

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iLanguageRadioSwedish);
        iGroup.add(iLanguageRadioEnglish);

    }

    /**
     *
     * @param iOwner
     * @param iTitle
     */
    public SSLanguageDialog(SSDialog iOwner, String iTitle) {
        super(iOwner, iTitle);

        initializeUi();
        setPanel(iPanel);

        iButtonPanel.addCancelActionListener(e -> setModalResult(JOptionPane.CANCEL_OPTION, true));
        iButtonPanel.addOkActionListener(e -> setModalResult(JOptionPane.OK_OPTION, true));

        ButtonGroup iGroup = new ButtonGroup();

        iGroup.add(iLanguageRadioSwedish);
        iGroup.add(iLanguageRadioEnglish);
    }

    /**
     *
     * @return
     */
    public Locale getLanguage() {
        if (iLanguageRadioSwedish.isSelected()) {
            return Locale.forLanguageTag("sv-SE");
        }
        if (iLanguageRadioEnglish.isSelected()) {
            return Locale.of("en");
        }

        return Locale.forLanguageTag("sv-SE");
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.dialog.SSLanguageDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iLanguageRadioEnglish=").append(iLanguageRadioEnglish);
        sb.append(", iLanguageRadioSwedish=").append(iLanguageRadioSwedish);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), -1, -1, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(2, 0, 1, 1, 0, 1, 7, 1,
                new Dimension(300, -1), null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(3, 1, new Insets(4, 4, 4, 4), 2, 0, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iLanguageRadioSwedish = new JRadioButton();
        this.iLanguageRadioSwedish.setSelected(true);
        SwingText.setButton(this.iLanguageRadioSwedish, SSBundle.getBundle().getString("language.swedish"));
        jPanel2.add(this.iLanguageRadioSwedish, new GridConstraints(1, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        this.iLanguageRadioEnglish = new JRadioButton();
        SwingText.setButton(this.iLanguageRadioEnglish, SSBundle.getBundle().getString("language.english"));
        jPanel2.add(this.iLanguageRadioEnglish, new GridConstraints(2, 0, 1, 1, 8, 0, 3, 0,
                null, null, null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("report.languagedialog.message"));
        jPanel2.add(jLabel, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
    }
}
