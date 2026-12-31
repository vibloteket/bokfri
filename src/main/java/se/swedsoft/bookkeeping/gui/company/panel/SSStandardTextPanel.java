package se.swedsoft.bookkeeping.gui.company.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.data.SSStandardText;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;


/**
 * Date: 2006-feb-10
 * Time: 13:35:43
 */
public class SSStandardTextPanel extends JPanel {

    public static ResourceBundle bundle = SSBundle.getBundle();

    private JPanel iPanel;

    private JComboBox<StandardText> iComboBox;

    private JTextPane iTextPane;

    private Map<SSStandardText, String> iTexts;

    private SSStandardText iSelected;

    /**
     *
     */
    public SSStandardTextPanel() {
        initializeUi();
        setLayout(new BorderLayout());
        add(iPanel, BorderLayout.CENTER);

        DefaultComboBoxModel<StandardText> iModel = new DefaultComboBoxModel<>();

        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.1"),
                SSStandardText.Tender));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.2"),
                SSStandardText.Saleorder));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.3"),
                SSStandardText.Customerinvoice));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.4"),
                SSStandardText.Creditinvoice));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.5"),
                SSStandardText.Purchaseorder));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.6"),
                SSStandardText.Reminder));
        iModel.addElement(
                new StandardText(bundle.getString("companypanel.standardtext.7"),
                SSStandardText.Email));

        iSelected = null;
        iTexts = new HashMap<>();

        iComboBox.setModel(iModel);

        iComboBox.addActionListener(e -> {

                if (iSelected != null) {
                    iTexts.put(iSelected, iTextPane.getText());
                }
                iSelected = ((StandardText) iComboBox.getSelectedItem()).getField();

                if (iSelected != null) {
                    iTextPane.setText(iTexts.get(iSelected));
                }

            });
        iComboBox.setSelectedIndex(0);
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
     * @param pData
     */
    public void setData(Map<SSStandardText, String> pData) {
        iTexts.put(SSStandardText.Tender, pData.get(SSStandardText.Tender));
        iTexts.put(SSStandardText.Saleorder, pData.get(SSStandardText.Saleorder));
        iTexts.put(SSStandardText.Customerinvoice,
                pData.get(SSStandardText.Customerinvoice));
        iTexts.put(SSStandardText.Creditinvoice, pData.get(SSStandardText.Creditinvoice));
        iTexts.put(SSStandardText.Purchaseorder, pData.get(SSStandardText.Purchaseorder));
        iTexts.put(SSStandardText.Reminder, pData.get(SSStandardText.Reminder));
        iTexts.put(SSStandardText.Email, pData.get(SSStandardText.Email));

        if (iSelected != null) {
            iTextPane.setText(iTexts.get(iSelected));
        }
    }

    /**
     *
     * @param pData
     */
    public void getData(Map<SSStandardText, String> pData) {
        if (iSelected != null) {
            iTexts.put(iSelected, iTextPane.getText());
        }
        pData.put(SSStandardText.Tender, iTexts.get(SSStandardText.Tender));
        pData.put(SSStandardText.Saleorder, iTexts.get(SSStandardText.Saleorder));
        pData.put(SSStandardText.Customerinvoice,
                iTexts.get(SSStandardText.Customerinvoice));
        pData.put(SSStandardText.Creditinvoice, iTexts.get(SSStandardText.Creditinvoice));
        pData.put(SSStandardText.Purchaseorder, iTexts.get(SSStandardText.Purchaseorder));
        pData.put(SSStandardText.Reminder, iTexts.get(SSStandardText.Reminder));
        pData.put(SSStandardText.Email, iTexts.get(SSStandardText.Email));

    }

    private class StandardText {

        private String         iDescription;
        private SSStandardText iField;

        public StandardText(String pDescription, SSStandardText pField) {
            iDescription = pDescription;
            iField = pField;
        }

        public String toString() {
            return iDescription;
        }

        public SSStandardText getField() {
            return iField;
        }
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 3, new Insets(0, 0, 0, 0), -1, -1, false, false));
        this.iPanel.setInheritsPopupMenu(false);
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(1, 1, new Insets(2, 2, 2, 2), -1, -1, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(1, 0, 1, 2, 0, 3, 3, 7,
                null, null, null));
        JScrollPane jScrollPane = new JScrollPane();
        jPanel2.add(jScrollPane, new GridConstraints(0, 0, 1, 1, 9, 3, 7, 7,
                new Dimension(400, 120), null, new Dimension(400, 120)));
        this.iTextPane = new JTextPane();
        ((Component)this.iTextPane).setEnabled(true);
        jScrollPane.setViewportView(this.iTextPane);
        this.iComboBox = new JComboBox<>();
        this.iPanel.add(this.iComboBox, new GridConstraints(0, 0, 1, 1, 8, 0, 2, 0,
                new Dimension(150, -1), null, new Dimension(-1, 22)));
    }
}
