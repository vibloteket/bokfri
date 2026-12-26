package org.fribok.bookkeeping;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;

import org.fribok.bookkeeping.app.Path;
import org.fribok.bookkeeping.app.PortableData;
import org.fribok.bookkeeping.app.Version;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.about.panel.SSAboutPanel;
import se.swedsoft.bookkeeping.gui.status.SSMainStatusBar;

/** Packaged-launcher smoke test that initializes and paints representative Swing controls. */
public final class GuiSmokeTest {

    private GuiSmokeTest() {}

    /**
     * Runs the UI smoke test and exits normally when Swing initialized successfully.
     *
     * @param arguments optional company name to verify in the portable database
     * @throws Exception when Look & Feel or component initialization fails
     */
    public static void main(String[] arguments) throws Exception {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException("GUI smoke test requires a display");
        }

        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = null;
            try {
                Bookkeeping.configureLookAndFeel(System.getProperty("os.name"),
                        System.getenv("XDG_CURRENT_DESKTOP"));
                requireFont("Button.font");
                requireFont("Label.font");
                requireFont("Table.font");
                requireFont("TableHeader.font");
                requireBuildLabel();

                JTable table = new JTable(
                        new Object[][] {{Boolean.TRUE, "Bokfri GUI smoke test"}},
                        new Object[] {"Vald", "Företag"});
                JPanel content = new JPanel(new BorderLayout());
                content.add(new JLabel("Bokfri"), BorderLayout.NORTH);
                content.add(new JScrollPane(table), BorderLayout.CENTER);

                JPanel controls = new JPanel();
                controls.add(new JCheckBox("Visa vid start", true));
                controls.add(new JButton("Stäng"));
                JEditorPane html = new JEditorPane("text/html", "<html><b>Bokfri</b></html>");
                html.setEditable(false);
                controls.add(html);
                content.add(controls, BorderLayout.SOUTH);

                frame = new JFrame("Bokfri GUI smoke test");
                frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
                frame.setContentPane(content);
                frame.pack();
                frame.setVisible(true);
                BufferedImage image = new BufferedImage(frame.getWidth(), frame.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = image.createGraphics();
                try {
                    frame.paint(graphics);
                } finally {
                    graphics.dispose();
                }
            } catch (Throwable throwable) {
                failure.set(throwable);
            } finally {
                if (frame != null) {
                    frame.dispose();
                }
            }
        });

        if (failure.get() != null) {
            if (failure.get() instanceof Exception exception) {
                throw exception;
            }
            throw new RuntimeException(failure.get());
        }
        if (arguments.length == 1) {
            var data = Path.get(Path.USER_DATA).toPath();
            if (!PortableData.enabled() || !Bookkeeping.startupDatabase(false)) {
                throw new IllegalStateException("Could not open the portable database at " + data);
            }
            try {
                if (SSDB.getInstance().getCompanies().stream()
                        .noneMatch(company -> arguments[0].equals(company.getName()))) {
                    throw new IllegalStateException("Expected company not found in " + data);
                }
            } finally {
                SSDB.getInstance().shutdown();
            }
            System.out.println("Bokfri packaged GUI smoke test passed: " + arguments[0]);
        } else {
            System.out.println("Bokfri packaged GUI smoke test passed");
        }
    }

    private static void requireBuildLabel() throws BadLocationException {
        String expected = System.getenv().getOrDefault("BOKFRI_SMOKE_EXPECTED_BUILD_LABEL", Version.BUILD_LABEL);
        String statusLabel = new SSMainStatusBar().getNameLabel().getText();
        if (!expected.equals(statusLabel)) {
            throw new IllegalStateException("Expected status label '" + expected + "', got '" + statusLabel + "'");
        }
        if (!hasTextLine(new SSAboutPanel().getPanel(), expected)) {
            throw new IllegalStateException("About panel is missing build label '" + expected + "'");
        }
    }

    private static boolean hasTextLine(Component component, String expected) throws BadLocationException {
        if (component instanceof JEditorPane editor) {
            var document = editor.getDocument();
            return document.getText(0, document.getLength()).lines().anyMatch(expected::equals);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                if (hasTextLine(child, expected)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void requireFont(String key) {
        Font font = UIManager.getFont(key);
        if (font == null || font.getSize2D() <= 0) {
            throw new IllegalStateException("Invalid Swing font default " + key + ": " + font);
        }
    }
}
