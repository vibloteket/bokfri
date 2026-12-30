package se.swedsoft.bookkeeping.gui.about.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import se.swedsoft.bookkeeping.gui.util.SSBundle;
import se.swedsoft.bookkeeping.gui.util.components.SSImagePanel;

class SSAboutPanelTest {
    @Test
    void keepsLogoAndCloseButtonClearOfExpandingText() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SSAboutPanel about = new SSAboutPanel();
            JPanel panel = about.getPanel();
            SSImagePanel logo = find(panel, SSImagePanel.class);
            JEditorPane text = find(panel, JEditorPane.class);
            JButton close = find(panel, JButton.class);
            assertEquals("ABOUT_LOGO", logo.getImageName());
            assertEquals("text/html", text.getContentType());
            assertFalse(text.isEditable());
            assertEquals(SSBundle.getBundle().getString("aboutframe.closebutton.title"), close.getText());

            var size = panel.getPreferredSize();
            for (int extra : new int[]{0, 120}) {
                panel.setSize(size.width + extra, size.height + extra);
                components(panel).forEach(Component::doLayout);
                Rectangle image = bounds(panel, logo);
                Rectangle editor = bounds(panel, text);
                Rectangle button = bounds(panel, close);
                assertEquals(logo.getPreferredSize(), image.getSize());
                assertTrue(image.getMaxX() < editor.x);
                assertTrue(editor.width >= 560 + extra && editor.height >= 340 + extra);
                assertTrue(editor.getMaxY() < button.y);
                assertEquals(editor.getMaxX(), button.getMaxX());
                assertTrue(panel.contains(button.x + button.width - 1, button.y + button.height - 1));
            }
            AtomicBoolean closed = new AtomicBoolean();
            about.addCloseButtonListener(event -> closed.set(true));
            close.doClick(0);
            assertTrue(closed.get());
        });
    }

    private static Rectangle bounds(JPanel panel, Component child) {
        return SwingUtilities.convertRectangle(child.getParent(), child.getBounds(), panel);
    }

    private static <T> T find(Container panel, Class<T> type) {
        return components(panel).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component component) {
        if (component instanceof Container container) {
            return Stream.concat(Stream.of(component), Stream.of(container.getComponents())
                    .flatMap(SSAboutPanelTest::components));
        }
        return Stream.of(component);
    }
}
