package se.swedsoft.bookkeeping.print.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.base.JRBasePrintPage;
import org.junit.jupiter.api.Test;

import se.swedsoft.bookkeeping.gui.util.NativeGuiTestSupport;

class ContinuousReportPreviewTest {
    @Test
    void scrollbarAndPageButtonsAgreeAndZoomKeepsTheSamePlace() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var viewer = new SSViewer();
            var scroll = new JScrollPane(viewer);
            scroll.setSize(300, 240);
            scroll.doLayout();
            JViewport viewport = scroll.getViewport();
            var changed = new ArrayList<Integer>();
            viewer.addPropertyChangeListener("page_change", event -> changed.add(viewer.getCurrentPage()));
            viewer.setPrinter(report(3));
            assertEquals(3, viewer.getPageCount());
            assertEquals(new Point(), viewport.getViewPosition());

            viewer.nextPage();
            int pageTwo = viewport.getViewPosition().y;
            assertTrue(pageTwo > viewport.getExtentSize().height);
            assertEquals(1, viewer.getCurrentPage());
            viewer.firstPage();
            scroll.getVerticalScrollBar().setValue(pageTwo - 20);
            assertEquals(0, viewer.getCurrentPage());
            scroll.dispatchEvent(new MouseWheelEvent(scroll, MouseWheelEvent.MOUSE_WHEEL,
                    0, 0, 20, 20, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1));
            assertEquals(1, viewer.getCurrentPage());
            scroll.getVerticalScrollBar().setValue(pageTwo + 50);

            viewer.setZoom(200);
            int readingPosition = viewport.getViewPosition().y;
            assertEquals(1, viewer.getCurrentPage());
            viewer.setCurrentPage(1);
            assertEquals(100, readingPosition - viewport.getViewPosition().y);
            viewer.lastPage();
            assertEquals(2, viewer.getCurrentPage());
            viewer.prevPage();
            assertEquals(1, viewer.getCurrentPage());
            assertTrue(changed.containsAll(java.util.List.of(0, 1, 2)));

            viewer.setPrinter(report(1));
            assertEquals(100, viewer.getZoom());
            assertEquals(0, viewer.getCurrentPage());
            assertEquals(new Point(), viewport.getViewPosition());
            viewer.setPrinter(report(0));
            viewer.lastPage();
            assertEquals(new Dimension(), viewer.getPreferredSize());
        });
    }

    @Test
    void rendersOnlyVisibleAndNearbyPagesOffTheEventThread() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var requested = new CopyOnWriteArrayList<Integer>();
        var viewer = new SSViewer((print, page, scale) -> {
            assertTrue(!SwingUtilities.isEventDispatchThread());
            var image = new BufferedImage(300, 500, BufferedImage.TYPE_INT_RGB);
            var graphics = image.createGraphics();
            graphics.setColor(Color.GREEN);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.dispose();
            requested.add(page);
            return image;
        });
        var frame = new JFrame();
        try {
            SwingUtilities.invokeAndWait(() -> {
                frame.add(new JScrollPane(viewer));
                frame.setSize(350, 240);
                frame.setVisible(true);
                viewer.setPrinter(report(100));
            });
            NativeGuiTestSupport.await(() -> requested.contains(1), "Preview prefetches page two");
            assertEquals(java.util.List.of(0, 1), requested);
            SwingUtilities.invokeAndWait(() -> viewer.setCurrentPage(50));
            NativeGuiTestSupport.await(() -> requested.contains(51), "Jump renders page 51 and its neighbor");
            NativeGuiTestSupport.await(() -> {
                var viewport = (JViewport) viewer.getParent();
                var image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                viewport.paint(graphics);
                graphics.dispose();
                return image.getRGB(80, 80) == Color.GREEN.getRGB();
            }, "Rendered page is visible in the viewport");
            assertTrue(requested.stream().allMatch(page -> page <= 1 || (page >= 49 && page <= 51)));
            assertNotEquals(-1, requested.indexOf(50));
            assertTrue(requested.indexOf(50) < requested.indexOf(51));
        } finally {
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    private static JasperPrint report(int count) {
        var print = new JasperPrint();
        print.setPageWidth(300);
        print.setPageHeight(500);
        for (int i = 0; i < count; i++) print.addPage(new JRBasePrintPage());
        return print;
    }
}
