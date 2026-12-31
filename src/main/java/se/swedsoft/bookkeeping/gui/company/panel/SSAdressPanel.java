package se.swedsoft.bookkeeping.gui.company.panel;


import se.swedsoft.bookkeeping.gui.util.SSBundle;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import se.swedsoft.bookkeeping.gui.util.SwingText;
import se.swedsoft.bookkeeping.data.SSAddress;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;


/**
 * Date: 2006-feb-09
 * Time: 16:35:53
 */
public class SSAdressPanel extends JPanel {

    private JLabel iTitle;

    private JPanel iPanel;

    private SSAddress iAdress;

    private JTextField iName;

    private JTextField iAddress;

    private JTextField iStreet;

    private JTextField iCountry;

    private JTextField iZipCode;

    private JTextField iCity;

    // /////////////////////////////////////////////////////////

    /**
     *
     */
    public SSAdressPanel() {
        initializeUi();
        setLayout(new BorderLayout());

        add(iPanel, BorderLayout.CENTER);
    }

    /**
     *
     * @return
     */
    public JPanel getPanel() {
        return iPanel;
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getTitle() {
        return iTitle.getText();
    }

    /**
     *
     * @param iTitle
     */
    public void setTitle(String iTitle) {
        this.iTitle.setText(iTitle);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getAdress() {
        return iAddress.getText();
    }

    /**
     *
     * @param pAdress
     */
    public void setAdress(String pAdress) {
        iAddress.setText(pAdress);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getStreet() {
        return iStreet.getText();
    }

    /**
     *
     * @param pStreet
     */
    public void setStreet(String pStreet) {
        iStreet.setText(pStreet);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getCountry() {
        return iCountry.getText();
    }

    /**
     *
     * @param pCountry
     */
    public void setCountry(String pCountry) {
        iCountry.setText(pCountry);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getZipCode() {
        return iZipCode.getText();
    }

    /**
     *
     * @param pZipCode
     */
    public void setZipCode(String pZipCode) {
        iZipCode.setText(pZipCode);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @return
     */
    public String getCity() {
        return iCity.getText();
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @param pCity
     */
    public void setCity(String pCity) {
        iCity.setText(pCity);
    }

    // /////////////////////////////////////////////////////////

    /**
     *
     * @param iAddress
     */
    public void setAdress(SSAddress iAddress) {
        iAdress = iAddress;

        iName.setText(iAddress.getName());
        this.iAddress.setText(iAddress.getAddress1());
        iStreet.setText(iAddress.getAddress2());
        iCountry.setText(iAddress.getCountry());
        iCity.setText(iAddress.getCity());
        iZipCode.setText(iAddress.getZipCode());
    }

    /**
     *
     * @return
     */
    public SSAddress getAddress() {
        iAdress.setName(iName.getText());
        iAdress.setAddress1(iAddress.getText());
        iAdress.setAddress2(iStreet.getText());
        iAdress.setCountry(iCountry.getText());
        iAdress.setCity(iCity.getText());
        iAdress.setZipCode(iZipCode.getText());

        return iAdress;
    }

    /**
     *
     * @return
     */
    public SSAddress getAddressCloned() {
        return new SSAddress(getAddress());

    }

    /**
     *
     * @param enabled
     */
    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        iName.setEditable(enabled);
        iAddress.setEditable(enabled);
        iStreet.setEditable(enabled);
        iCountry.setEditable(enabled);
        iCity.setEditable(enabled);
        iZipCode.setEditable(enabled);
    }

    public void addKeyListeners() {
        iName.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iAddress.requestFocusInWindow());
                }
            }
        });

        iAddress.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iStreet.requestFocusInWindow());
                }
            }
        });

        iStreet.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iZipCode.requestFocusInWindow());
                }
            }
        });

        iZipCode.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iCity.requestFocusInWindow());
                }
            }
        });

        iCity.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    SwingUtilities.invokeLater(() -> iCountry.requestFocusInWindow());
                }
            }
        });
    }

    public void setFocus() {
        SwingUtilities.invokeLater(() -> iName.requestFocusInWindow());
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.panel.SSAdressPanel");
        sb.append("{iAddress=").append(iAddress);
        sb.append(", iAdress=").append(iAdress);
        sb.append(", iCity=").append(iCity);
        sb.append(", iCountry=").append(iCountry);
        sb.append(", iName=").append(iName);
        sb.append(", iPanel=").append(iPanel);
        sb.append(", iStreet=").append(iStreet);
        sb.append(", iTitle=").append(iTitle);
        sb.append(", iZipCode=").append(iZipCode);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(8, 2, new Insets(0, 0, 0, 0), 2, 1, false, false));
        this.iAddress = new JTextField();
        this.iPanel.add(this.iAddress, new GridConstraints(2, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iStreet = new JTextField();
        this.iPanel.add(this.iStreet, new GridConstraints(3, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iCountry = new JTextField();
        this.iPanel.add(this.iCountry, new GridConstraints(6, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iCity = new JTextField();
        this.iPanel.add(this.iCity, new GridConstraints(5, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iZipCode = new JTextField();
        this.iPanel.add(this.iZipCode, new GridConstraints(4, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(70, -1), null));
        this.iName = new JTextField();
        this.iPanel.add(this.iName, new GridConstraints(1, 1, 1, 1, 8, 0, 6, 0,
                null, new Dimension(150, -1), null));
        this.iTitle = new JLabel();
        this.iTitle.setText("??? titel ???");
        this.iPanel.add(this.iTitle, new GridConstraints(0, 1, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel2 = new JLabel();
        SwingText.setLabel(jLabel2, SSBundle.getBundle().getString("addresspanel.name"));
        this.iPanel.add(jLabel2, new GridConstraints(1, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel3 = new JLabel();
        SwingText.setLabel(jLabel3, SSBundle.getBundle().getString("addresspanel.address1"));
        this.iPanel.add(jLabel3, new GridConstraints(2, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel4 = new JLabel();
        SwingText.setLabel(jLabel4, SSBundle.getBundle().getString("addresspanel.address2"));
        this.iPanel.add(jLabel4, new GridConstraints(3, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel5 = new JLabel();
        SwingText.setLabel(jLabel5, SSBundle.getBundle().getString("addresspanel.zipcode"));
        this.iPanel.add(jLabel5, new GridConstraints(4, 0, 1, 1, 8, 0, 0, 0,
                new Dimension(80, -1), null, null));
        JLabel jLabel6 = new JLabel();
        SwingText.setLabel(jLabel6, SSBundle.getBundle().getString("addresspanel.city"));
        this.iPanel.add(jLabel6, new GridConstraints(5, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        JLabel jLabel7 = new JLabel();
        SwingText.setLabel(jLabel7, SSBundle.getBundle().getString("addresspanel.country"));
        this.iPanel.add(jLabel7, new GridConstraints(6, 0, 1, 1, 8, 0, 0, 0,
                null, null, null));
        Spacer spacer = new Spacer();
        this.iPanel.add(spacer, new GridConstraints(7, 1, 1, 1, 0, 2, 1, 6,
                null, null, null));
    }
}
