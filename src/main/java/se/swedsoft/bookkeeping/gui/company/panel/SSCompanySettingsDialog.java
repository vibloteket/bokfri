package se.swedsoft.bookkeeping.gui.company.panel;


import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.company.pages.*;
import se.swedsoft.bookkeeping.gui.util.SSButtonPanel;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSDialog;
import se.swedsoft.bookkeeping.gui.util.graphics.SSIcon;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.LinkedList;
import java.util.List;


/**
 * $Id$
 *
 */
public class SSCompanySettingsDialog extends SSDialog implements ListSelectionListener {

    private List<SSCompanyPage> iPages;

    private SSNewCompany iCompany;

    private JPanel iPanel;

    private SSButtonPanel iButtonPanel;

    private JPanel iContainer;

    private JList<SSCompanyPage> iNavigator;
    private JScrollPane iNavigationScroll;
    private final JScrollPane iPageScroll;

    /**
     *
     * @param iMainFrame
     * @param iDialogTitle
     */
    public SSCompanySettingsDialog(SSMainFrame iMainFrame, String iDialogTitle) {
        super(iMainFrame, iDialogTitle);
        initializeUi();
        iPageScroll = new JScrollPane();

        iPages = new LinkedList<>();
        iPages.add(new SSCompanyPageGeneral(this));
        iPages.add(new SSCompanyPageAddress(this));
        iPages.add(new SSCompanyPageInvoicePayment(this));
        iPages.add(new SSCompanyPageStandardText(this));
        iPages.add(new SSCompanyPageDefaultAccount(this));
        iPages.add(new SSCompanyPageTax(this));
        iPages.add(new SSCompanyPageAutoIncrement(this));

        iButtonPanel.addOkActionListener(e -> closeDialog(JOptionPane.OK_OPTION));

        iButtonPanel.addCancelActionListener(e -> closeDialog(JOptionPane.CANCEL_OPTION));

	getRootPane().setDefaultButton(iButtonPanel.getOkButton());

        iContainer.setLayout(new BorderLayout());
        iContainer.add(iPageScroll, BorderLayout.CENTER);
        iPageScroll.getVerticalScrollBar().setUnitIncrement(iNavigator.getFontMetrics(iNavigator.getFont()).getHeight());

        iNavigator.setModel(new DefaultComboBoxModel<>(iPages.toArray(SSCompanyPage[]::new)));
        iNavigator.addListSelectionListener(this);
        iNavigator.setCellRenderer(new NavigatorCellRenderer());
        iNavigationScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        int navigationWidth = 0;
        int navigationHeight = 0;
        for (int index = 0; index < iPages.size(); index++) {
            var cell = iNavigator.getCellRenderer().getListCellRendererComponent(
                    iNavigator, iPages.get(index), index, false, false).getPreferredSize();
            navigationWidth = Math.max(navigationWidth, cell.width);
            navigationHeight = Math.max(navigationHeight, cell.height);
            keepFocusedFieldsVisible(iPages.get(index).getPanel());
        }
        iNavigator.setFixedCellHeight(navigationHeight + 8);
        navigationWidth += iNavigationScroll.getVerticalScrollBar().getPreferredSize().width + 12;
        iNavigationScroll.setPreferredSize(new Dimension(navigationWidth, 0));
        iNavigationScroll.setMinimumSize(new Dimension(navigationWidth, 0));
        iNavigator.setSelectedIndex(0);
        setPanel(iPanel);
        sizeToScreen();
    }

    private static void keepFocusedFieldsVisible(Container parent) {
        for (Component component : parent.getComponents()) {
            if (component instanceof JComponent field) {
                field.addFocusListener(new java.awt.event.FocusAdapter() {
                    @Override
                    public void focusGained(java.awt.event.FocusEvent event) {
                        SwingUtilities.invokeLater(() -> {
                            // JTextField.scrollRectToVisible scrolls its text, not the enclosing viewport.
                            // Scroll the editor's parent coordinates, and ignore stale focus notifications.
                            if (field.isFocusOwner() && field.getParent() instanceof JComponent parent) {
                                parent.scrollRectToVisible(field.getBounds());
                            }
                        });
                    }
                });
            }
            if (component instanceof Container child) keepFocusedFieldsVisible(child);
        }
    }

    /** Sizes the real dialog from page/font metrics, bounded by the usable screen. */
    public void sizeToScreen() {
        Dimension page = new Dimension();
        for (SSCompanyPage item : iPages) {
            Dimension preferred = item.getPanel().getPreferredSize();
            page.width = Math.max(page.width, preferred.width);
            page.height = Math.max(page.height, preferred.height);
        }
        Rectangle available = usableScreen();
        int navigationWidth = iNavigationScroll.getPreferredSize().width;
        // Bound the viewport BEFORE packing. Packing an entire long page then shrinking
        // queued an oversized native resize that could arrive after setSize on Windows/X11.
        iPageScroll.setPreferredSize(new Dimension(
                Math.min(page.width + 24, Math.max(1, available.width - navigationWidth - 48)),
                Math.min(page.height + 8, Math.max(1, available.height - iButtonPanel.getPreferredSize().height - 80))));
        pack();
        Dimension desired = getSize();
        desired.width = Math.min(desired.width, available.width);
        desired.height = Math.min(desired.height, available.height);
        setMinimumSize(new Dimension(Math.min(desired.width, navigationWidth + 180),
                Math.min(desired.height, iButtonPanel.getPreferredSize().height + 120)));
        setSize(desired);
        keepInsideUsableScreen();
    }

    /** Centers relative to the owner without allowing an oversized owner to push actions offscreen. */
    @Override
    public void setLocationRelativeTo(Component owner) {
        super.setLocationRelativeTo(owner);
        keepInsideUsableScreen();
    }

    private Rectangle usableScreen() {
        GraphicsConfiguration configuration = getGraphicsConfiguration();
        Rectangle available = new Rectangle(configuration.getBounds());
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        available.x += insets.left + 12;
        available.y += insets.top + 12;
        available.width -= insets.left + insets.right + 24;
        available.height -= insets.top + insets.bottom + 24;
        return available;
    }

    private void keepInsideUsableScreen() {
        Rectangle available = usableScreen();
        setLocation(Math.max(available.x, Math.min(getX(), available.x + available.width - getWidth())),
                Math.max(available.y, Math.min(getY(), available.y + available.height - getHeight())));
    }

    /**
     * Called whenever the value of the selection changes.
     *
     * @param e the event that characterizes the change.
     */
    public void valueChanged(ListSelectionEvent e) {
        int iSelected = iNavigator.getSelectedIndex();
        if (e.getValueIsAdjusting() || iSelected < 0) return;

        SSCompanyPage iPage = iPages.get(iSelected);

        iPage.setDialog(this);

        iPageScroll.setViewportView(iPage.getPanel());
        iPageScroll.getViewport().setViewPosition(new Point());
        iContainer.revalidate();
        iContainer.validate();
        iPageScroll.validate();
        repaint();
    }

    /**
     * Set the company to edit
     *
     * @param iCompany
     */
    public void setCompany(SSNewCompany iCompany) {
        this.iCompany = iCompany;

        iPages.forEach(iPage -> iPage.setCompany(iCompany));
        sizeToScreen();
        setLocationRelativeTo(getOwner());
    }

    /**
     * Get the edited company
     *
     * @return the company
     */
    public SSNewCompany getCompany() {
        for (SSCompanyPage iPage : iPages) {
            iPage.getCompany();
        }
        return iCompany;
    }

    /**
     *
     */
    private class NavigatorCellRenderer extends JLabel implements ListCellRenderer<SSCompanyPage> {

        public Component getListCellRendererComponent(JList<? extends SSCompanyPage> list,
                SSCompanyPage value, int index, boolean isSelected, boolean cellHasFocus) {
            String s = Integer.toString(index + 1) + ". " + value.getName();

            setText(s);

            setIcon(
                    cellHasFocus
                            ? SSIcon.getIcon("ICON_TASKLIST16",
                            SSIcon.IconState.HIGHLIGHTED)
                            : SSIcon.getIcon("ICON_TASKLIST16", SSIcon.IconState.NORMAL));

            if (isSelected) {
                setBackground(list.getSelectionBackground());
                setForeground(list.getSelectionForeground());
            } else {
                setBackground(list.getBackground());
                setForeground(list.getForeground());
            }
            setEnabled(list.isEnabled());
            setFont(list.getFont());
            setOpaque(true);
            setBorder(new EmptyBorder(0, 3, 0, 0));
            return this;
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.panel.SSCompanySettingsDialog");
        sb.append("{iButtonPanel=").append(iButtonPanel);
        sb.append(", iCompany=").append(iCompany);
        sb.append(", iContainer=").append(iContainer);
        sb.append(", iNavigator=").append(iNavigator);
        sb.append(", iPages=").append(iPages);
        sb.append(", iPanel=").append(iPanel);
        sb.append('}');
        return sb.toString();
    }

    private void initializeUi() {
        this.iPanel = new JPanel();
        this.iPanel.setLayout(new GridLayoutManager(2, 1, new Insets(4, 4, 4, 4), 2, 4, false, false));
        this.iButtonPanel = new SSButtonPanel();
        this.iPanel.add(this.iButtonPanel, new GridConstraints(1, 0, 1, 1, 0, 1, 7, 1,
                null, null, null));
        JPanel jPanel3 = new JPanel();
        jPanel3.setLayout(new GridLayoutManager(1, 2, new Insets(4, 4, 4, 4), 4, 2, false, false));
        this.iPanel.add(jPanel3, new GridConstraints(0, 0, 1, 1, 0, 3, 3, 3,
                null, null, null));
        jPanel3.setBorder(BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), null, 0, 0, null, null));
        this.iNavigationScroll = new JScrollPane();
        jPanel3.add(this.iNavigationScroll, new GridConstraints(0, 0, 1, 1, 0, 3, 0, 7,
                null, null, null));
        this.iNavigator = new JList<>();
        this.iNavigator.setSelectionMode(0);
        this.iNavigationScroll.setViewportView(this.iNavigator);
        JPanel jPanel4 = new JPanel();
        jPanel4.setLayout(new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), 0, 0, false, false));
        jPanel3.add(jPanel4, new GridConstraints(0, 1, 1, 1, 0, 3, 7, 7,
                null, null, null));
        this.iContainer = new JPanel();
        this.iContainer.setLayout(new GridLayoutManager(1, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
        jPanel4.add(this.iContainer, new GridConstraints(0, 0, 1, 1, 0, 3, 7, 7,
                null, null, null));
    }
}
