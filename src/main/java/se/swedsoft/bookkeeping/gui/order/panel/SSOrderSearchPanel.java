package se.swedsoft.bookkeeping.gui.order.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.data.SSOrder;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.order.SSOrderFrame;
import se.swedsoft.bookkeeping.gui.order.util.SSOrderTableModel;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.LinkedList;
import java.util.List;


/**
 * User: Andreas Lago
 * Date: 2006-nov-15
 * Time: 14:57:36
 */
public class SSOrderSearchPanel extends JPanel {
    private JPanel iPanel;

    private JTextField iTextField;

    private SSOrderTableModel iModel;

    public SSOrderSearchPanel(SSOrderTableModel iModel) {
        this.iModel = iModel;

        initializeUi();
        setLayout(new BorderLayout());
        setVisible(true);
        add(iPanel, BorderLayout.CENTER);

        iTextField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                ApplyFilter(SSDB.getInstance().getOrders());
            }
        });
    }

    public void ApplyFilter(List<SSOrder> iList) {
        List<SSOrder> iFiltered = new LinkedList<>();

        String iText = iTextField.getText();

        if (iText == null) {
            iText = "";
        }

        iText = iText.toLowerCase();

        for (SSOrder iOrder : iList) {
            String iNumber = iOrder.getNumber() == null
                    ? ""
                    : iOrder.getNumber().toString();
            String iDescription = iOrder.getCustomerName();
            String iCustomerNumber = iOrder.getCustomerNr();

            if ((iText.length() == 0)
                    || (iNumber != null && iNumber.toLowerCase().startsWith(iText))
                    || (iDescription != null
                            && iDescription.toLowerCase().startsWith(iText))
                            || (iCustomerNumber != null
                                    && iCustomerNumber.toLowerCase().startsWith(iText))) {
                iFiltered.add(iOrder);
            }
        }
        SSOrderFrame.getInstance().setFilterIndex(
                SSOrderFrame.getInstance().getTabbedPane().getSelectedIndex(), iFiltered);
        // iModel.setObjects(iFiltered);

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.order.panel.SSOrderSearchPanel");
        sb.append("{iModel=").append(iModel);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iTextField=").append(iTextField);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(1, 3, new Insets(2, 4, 2, 4), 0, 0, false, false));
        this.iTextField = new JTextField();
        this.iPanel.add(this.iTextField, new GridConstraints(0, 2, 1, 1, 8, 1, 2, 0,
                null, new Dimension(150, -1), null));
        JLabel jLabel = new JLabel();
        jLabel.setText("S\u00f6kord:");
        this.iPanel.add(jLabel, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 0, 1, 1, 0, 1, 6, 1,
                null, null, null));
    }
}
