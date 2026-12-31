package se.swedsoft.bookkeeping.gui.company.pages;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.util.SSBundle;

import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * User: Andreas Lago
 * Date: 2006-aug-25
 * Time: 10:14:40
 */
public class SSCompanyPageAutoIncrement extends SSCompanyPage implements ChangeListener {

    private SSNewCompany iCompany;

    private JPanel iPanel;

    private JSpinner iInvoice;
    private JSpinner iOrder;
    private JSpinner iTender;
    private JSpinner iOutpayment;
    private JSpinner iSupplierCreditInvoice;
    private JSpinner iSupplierInvoice;
    private JSpinner iInpayment;
    private JSpinner iCreditInvoice;
    private JSpinner iPurchaseOrder;

    /**
     *
     * @param iDialog
     */
    public SSCompanyPageAutoIncrement(JDialog iDialog) {
        super(iDialog);

        initializeUi();
        iInvoice.setEditor(new JSpinner.NumberEditor(iInvoice, "0"));
        iOrder.setEditor(new JSpinner.NumberEditor(iOrder, "0"));
        iTender.setEditor(new JSpinner.NumberEditor(iTender, "0"));
        iOutpayment.setEditor(new JSpinner.NumberEditor(iOutpayment, "0"));
        iSupplierCreditInvoice.setEditor(
                new JSpinner.NumberEditor(iSupplierCreditInvoice, "0"));
        iSupplierInvoice.setEditor(new JSpinner.NumberEditor(iSupplierInvoice, "0"));
        iInpayment.setEditor(new JSpinner.NumberEditor(iInpayment, "0"));
        iCreditInvoice.setEditor(new JSpinner.NumberEditor(iCreditInvoice, "0"));
        iPurchaseOrder.setEditor(new JSpinner.NumberEditor(iPurchaseOrder, "0"));

        iInvoice.addChangeListener(this);
        iOrder.addChangeListener(this);
        iTender.addChangeListener(this);
        iOutpayment.addChangeListener(this);
        iSupplierCreditInvoice.addChangeListener(this);
        iSupplierInvoice.addChangeListener(this);
        iInpayment.addChangeListener(this);
        iCreditInvoice.addChangeListener(this);
        iPurchaseOrder.addChangeListener(this);

        addKeyListeners();
    }

    /**
     *
     * @return the name and title
     */
    @Override
    public String getName() {
        return SSBundle.getBundle().getString("companyframe.pages.autoincrement");
    }

    /**
     *
     * @return the panel
     */
    @Override
    public JPanel getPanel() {
        return iPanel;
    }

    /**
     * Set the company to edit
     *
     * @param iCompany
     */
    @Override
    public void setCompany(SSNewCompany iCompany) {
        this.iCompany = iCompany;

        iInvoice.setValue(iCompany.getAutoIncrement().getNumber("invoice"));
        iOrder.setValue(iCompany.getAutoIncrement().getNumber("order"));
        iTender.setValue(iCompany.getAutoIncrement().getNumber("tender"));

        iOutpayment.setValue(iCompany.getAutoIncrement().getNumber("outpayment"));
        iSupplierCreditInvoice.setValue(
                iCompany.getAutoIncrement().getNumber("suppliercreditinvoice"));
        iSupplierInvoice.setValue(iCompany.getAutoIncrement().getNumber("supplierinvoice"));
        iInpayment.setValue(iCompany.getAutoIncrement().getNumber("inpayment"));
        iCreditInvoice.setValue(iCompany.getAutoIncrement().getNumber("creditinvoice"));
        iPurchaseOrder.setValue(iCompany.getAutoIncrement().getNumber("purchaseorder"));

    }

    /**
     * Get the edited company
     *
     * @return the company
     */
    @Override
    public SSNewCompany getCompany() {

        iCompany.getAutoIncrement().setNumber("invoice",
                ((Number) iInvoice.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("order",
                ((Number) iOrder.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("tender",
                ((Number) iTender.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("outpayment",
                ((Number) iOutpayment.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("suppliercreditinvoice",
                ((Number) iSupplierCreditInvoice.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("supplierinvoice",
                ((Number) iSupplierInvoice.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("inpayment",
                ((Number) iInpayment.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("creditinvoice",
                ((Number) iCreditInvoice.getValue()).intValue());
        iCompany.getAutoIncrement().setNumber("purchaseorder",
                ((Number) iPurchaseOrder.getValue()).intValue());

        return iCompany;
    }

    /**
     * Invoked when the target of the listener has changed its state.
     *
     * @param e a ChangeEvent object
     */
    public void stateChanged(ChangeEvent e) {
        JSpinner iSpinner = (JSpinner) e.getSource();

        Number iNumber = (Number) iSpinner.getValue();

        if (iNumber.intValue() < 0) {
            iSpinner.setValue(0);
        }
    }

    public void addKeyListeners() {
        SwingUtilities.invokeLater(() -> iTender.requestFocusInWindow());

        iTender.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iOrder.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iOrder.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iInvoice.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iInvoice.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iCreditInvoice.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iCreditInvoice.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iInpayment.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iInpayment.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iPurchaseOrder.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iPurchaseOrder.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iSupplierInvoice.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iSupplierInvoice.getEditor().getComponent(0).addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iSupplierCreditInvoice.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });

        iSupplierCreditInvoice.getEditor().getComponent(0).addKeyListener(
                new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(
                            () -> iOutpayment.getEditor().getComponent(0).requestFocusInWindow());
                }
            }
        });
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPageAutoIncrement");
        sb.append("{iCompany=").append(iCompany);
        sb.append(", iCreditInvoice=").append(iCreditInvoice);
        sb.append(", iInpayment=").append(iInpayment);
        sb.append(", iInvoice=").append(iInvoice);
        sb.append(", iOrder=").append(iOrder);
        sb.append(", iOutpayment=").append(iOutpayment);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iPurchaseOrder=").append(iPurchaseOrder);
        sb.append(", iSupplierCreditInvoice=").append(iSupplierCreditInvoice);
        sb.append(", iSupplierInvoice=").append(iSupplierInvoice);
        sb.append(", iTender=").append(iTender);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 2, new Insets(4, 4, 4, 4), -1, -1, false, false));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(0, 1, 1, 1, 0, 1, 6, 1,
                null, null, null));
        Spacer spacer2 = new Spacer();
        this.iPanel.add(spacer2, new GridConstraints(1, 0, 1, 1, 0, 2, 1, 6,
                null, null, null));
        JPanel jPanel2 = new JPanel();
        jPanel2.setLayout(new GridLayoutManager(9, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel2, new GridConstraints(0, 0, 1, 1, 0, 0, 3, 3,
                null, null, null));
        jPanel2.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iOrder = new JSpinner();
        jPanel2.add(this.iOrder, new GridConstraints(1, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel = new JLabel();
        SwingText.setLabel(jLabel, SSBundle.getBundle().getString("companyframe.autoincrement.invoice"));
        jPanel2.add(jLabel, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iInvoice = new JSpinner();
        jPanel2.add(this.iInvoice, new GridConstraints(2, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("companyframe.autoincrement.order"));
        jPanel2.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iTender = new JSpinner();
        jPanel2.add(this.iTender, new GridConstraints(0, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("companyframe.autoincrement.tender"));
        jPanel2.add(jLabel3, new GridConstraints(0, 0, 1, 1, 8, 0, 0, 0,
                null, new Dimension(75, -1), null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("companyframe.autoincrement.creditinvoice"));
        jPanel2.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iCreditInvoice = new JSpinner();
        jPanel2.add(this.iCreditInvoice, new GridConstraints(3, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("companyframe.autoincrement.inpayment"));
        jPanel2.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iInpayment = new JSpinner();
        jPanel2.add(this.iInpayment, new GridConstraints(4, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("companyframe.autoincrement.purchaseorder"));
        jPanel2.add(jLabel6, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iPurchaseOrder = new JSpinner();
        jPanel2.add(this.iPurchaseOrder, new GridConstraints(5, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("companyframe.autoincrement.supplierinvoice"));
        jPanel2.add(jLabel7, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSupplierInvoice = new JSpinner();
        jPanel2.add(this.iSupplierInvoice, new GridConstraints(6, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel8 = new JLabel();
        SwingText.setLabel(jLabel8, SSBundle.getBundle().getString("companyframe.autoincrement.suppliercreditinvoice"));
        jPanel2.add(jLabel8, new GridConstraints(7, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iSupplierCreditInvoice = new JSpinner();
        jPanel2.add(this.iSupplierCreditInvoice, new GridConstraints(7, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
        JLabel jLabel9 = new JLabel();
        SwingText.setLabel(jLabel9, SSBundle.getBundle().getString("companyframe.autoincrement.outpayment"));
        jPanel2.add(jLabel9, new GridConstraints(8, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        this.iOutpayment = new JSpinner();
        jPanel2.add(this.iOutpayment, new GridConstraints(8, 1, 1, 1, 8, 1, 6, 0,
                null, new Dimension(200, -1), null));
    }
}
