package se.swedsoft.bookkeeping.gui.company.pages;


import se.swedsoft.bookkeeping.data.SSNewCompany;

import javax.swing.*;


/**
 * User: Andreas Lago
 * Date: 2006-aug-25
 * Time: 10:10:40
 */
public abstract class SSCompanyPage {

    protected JDialog iDialog;

    /**
     *
     * @param iDialog
     */
    public SSCompanyPage(JDialog iDialog) {
        this.iDialog = iDialog;
    }

    /**
     *
     * @return the name and title
     */
    public abstract String getName();

    /**
     *
     * @return the panel
     */
    public abstract JPanel getPanel();

    /**
     * Set the company to edit
     *
     * @param iCompany
     */
    public abstract void setCompany(SSNewCompany iCompany);

    /**
     * Get the edited company
     *
     * @return the company
     */
    public abstract SSNewCompany getCompany();

    /**
     *
     * @param iDialog
     */
    public void setDialog(JDialog iDialog) {
        this.iDialog = iDialog;
    }

    /** Keeps an absent legacy text value absent when its editor was left empty. */
    protected static String editedText(String original, JTextField field) {
        String edited = field.getText();
        return original == null && edited.isEmpty() ? null : edited;
    }

    /** Preserves Enter-to-next-field navigation in the reorganized settings pages. */
    protected static void followOnEnter(java.awt.Component... fields) {
        for (int i = 0; i + 1 < fields.length; i++) {
            java.awt.Component next = fields[i + 1];
            fields[i].addKeyListener(new java.awt.event.KeyAdapter() {
                @Override
                public void keyPressed(java.awt.event.KeyEvent event) {
                    if (event.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER) {
                        event.consume();
                        SwingUtilities.invokeLater(next::requestFocusInWindow);
                    }
                }
            });
        }
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.gui.company.pages.SSCompanyPage");
        sb.append("{iDialog=").append(iDialog);
        sb.append('}');
        return sb.toString();
    }
}
