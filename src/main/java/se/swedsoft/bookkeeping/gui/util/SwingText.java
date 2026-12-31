package se.swedsoft.bookkeeping.gui.util;

import javax.swing.AbstractButton;
import javax.swing.JLabel;

/** Applies the existing ampersand mnemonic convention to localized Swing text. */
public final class SwingText {
    private SwingText() {
    }

    /** Sets label text and the first unescaped mnemonic. */
    public static void setLabel(JLabel label, String source) {
        Mnemonic value = parse(source);
        label.setText(value.text());
        if (value.index() >= 0) {
            label.setDisplayedMnemonic(value.key());
            label.setDisplayedMnemonicIndex(value.index());
        }
    }

    /** Sets button text and the first unescaped mnemonic. */
    public static void setButton(AbstractButton button, String source) {
        Mnemonic value = parse(source);
        button.setText(value.text());
        if (value.index() >= 0) {
            button.setMnemonic(value.key());
            button.setDisplayedMnemonicIndex(value.index());
        }
    }

    private static Mnemonic parse(String source) {
        StringBuilder text = new StringBuilder(source.length());
        int index = -1;
        char key = 0;
        for (int i = 0; i < source.length(); i++) {
            char next = source.charAt(i);
            if (next == '&') {
                if (++i == source.length()) {
                    break;
                }
                next = source.charAt(i);
                if (index < 0 && next != '&') {
                    index = text.length();
                    key = next;
                }
            }
            text.append(next);
        }
        return new Mnemonic(text.toString(), key, index);
    }

    private record Mnemonic(String text, char key, int index) {
    }
}
