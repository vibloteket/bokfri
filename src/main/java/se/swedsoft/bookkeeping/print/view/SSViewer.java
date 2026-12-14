package se.swedsoft.bookkeeping.print.view;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.ChangeListener;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperPrintManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import se.swedsoft.bookkeeping.gui.util.SSBundle;

/** A continuously scrolling report preview. Rendering is demand-driven and off the EDT. */
public class SSViewer extends JPanel implements Scrollable {
    private static final Logger LOG = LoggerFactory.getLogger(SSViewer.class);
    private static final int MARGIN = 12;
    private static final int GAP = 16;
    private static final int MAX_ZOOM = 500;
    private static final int CACHE_PAGES = 64;
    private static final long CACHE_PIXELS = 24_000_000L;
    private static final long MAX_PAGE_PIXELS = 12_000_000L;

    @FunctionalInterface
    interface PageRenderer {
        Image render(JasperPrint print, int page, float scale) throws JRException;
    }

    private record Page(int top, int width, int height) {
        int bottom() { return top + height; }
    }

    private final PageRenderer renderer;
    // Null entries represent failed renders; retain them so paint does not retry in a loop.
    private final LinkedHashMap<Integer, Image> cache = new LinkedHashMap<>(16, 0.75f, true);
    private final ChangeListener scrollListener = event -> viewportChanged();
    private JasperPrint print;
    private List<Page> pages = List.of();
    private Dimension document = new Dimension();
    private JViewport viewport;
    private Point scrollPosition = new Point();
    private int zoom = 100;
    private int currentPage;
    private boolean adjustingViewport;
    private boolean renderQueued;
    private boolean rendering;
    private long generation;
    private long cachedPixels;
    private double deviceScale = 1;

    /** Creates the standard JasperReports preview. */
    public SSViewer() {
        this(JasperPrintManager::printPageToImage);
    }

    SSViewer(PageRenderer renderer) {
        this.renderer = renderer;
        setBackground(Color.GRAY);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0) {
                if (viewport != null) viewport.removeChangeListener(scrollListener);
                viewport = getParent() instanceof JViewport parent ? parent : null;
                if (viewport != null) viewport.addChangeListener(scrollListener);
                updateCache();
                viewportChanged();
            }
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (!isShowing()) updateCache();
                else queueRender();
            }
        });
        var pan = new MouseAdapter() {
            private Point start;

            @Override
            public void mousePressed(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && viewport != null) {
                    start = SwingUtilities.convertPoint(SSViewer.this, event.getPoint(), viewport);
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                }
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (start == null || viewport == null) return;
                Point here = SwingUtilities.convertPoint(SSViewer.this, event.getPoint(), viewport);
                Point view = viewport.getViewPosition();
                moveViewport(new Point(view.x + start.x - here.x, view.y + start.y - here.y));
                start = here;
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                start = null;
                setCursor(Cursor.getDefaultCursor());
            }
        };
        addMouseListener(pan);
        addMouseMotionListener(pan);
    }

    /** @param report the report to display, or null to clear the preview */
    public void setPrinter(JasperPrint report) {
        int oldZoom = zoom;
        print = report;
        zoom = 100;
        updateCache();
        layoutPages(new Point());
        currentPage = 0;
        // Refresh controls even when the index is unchanged but the total changes.
        firePropertyChange("page_change", null, currentPage);
        firePropertyChange("page_zoom", oldZoom, zoom);
    }

    /** Jumps to the top of the first page. */
    public void firstPage() { setCurrentPage(0); }

    /** Jumps to the preceding page. */
    public void prevPage() { setCurrentPage(currentPage - 1); }

    /** Jumps to the following page. */
    public void nextPage() { setCurrentPage(currentPage + 1); }

    /** Jumps to the final page. */
    public void lastPage() { setCurrentPage(getPageCount() - 1); }

    /** @return the number of pages in the preview */
    public int getPageCount() { return pages.size(); }

    /** @return the zoom percentage */
    public int getZoom() { return zoom; }

    /** @param percent the zoom percentage (1 to 500) */
    public void setZoom(int percent) {
        if (percent < 1 || percent > MAX_ZOOM || percent == zoom) return;
        int oldZoom = zoom;
        Point oldPosition = viewport == null ? new Point() : viewport.getViewPosition();
        int anchor = pages.isEmpty() ? 0 : pageAt(oldPosition.y);
        Page oldPage = pages.isEmpty() ? null : pages.get(anchor);
        double fraction = oldPage == null ? 0 : (oldPosition.y - oldPage.top()) / (double) oldPage.height();
        zoom = percent;
        updateCache();
        rebuildPages();
        Point position = new Point();
        if (oldPage != null) {
            Page newPage = pages.get(anchor);
            position.y = newPage.top() + (int) Math.round(fraction * newPage.height());
            // Anchor horizontal zoom on the point at the center of the viewport.
            int extent = viewport == null ? 0 : viewport.getExtentSize().width;
            int oldLeft = pageLeft(oldPage, getWidth());
            double x = (oldPosition.x + extent / 2.0 - oldLeft) / oldPage.width();
            int newLeft = pageLeft(newPage, Math.max(document.width, extent));
            position.x = (int) Math.round(newLeft + x * newPage.width() - extent / 2.0);
        }
        installLayout(position);
        updateCurrentPage(currentPageAtScroll());
        firePropertyChange("page_zoom", oldZoom, zoom);
    }

    /** @param index the zero-based page to bring into view */
    public void setCurrentPage(int index) {
        if (index < 0 || index >= getPageCount()) return;
        adjustingViewport = true;
        try {
            if (viewport != null) {
                moveViewport(new Point(viewport.getViewPosition().x, index == 0 ? 0 : pages.get(index).top()));
                scrollPosition = viewport.getViewPosition();
            }
        } finally {
            adjustingViewport = false;
        }
        updateCurrentPage(index);
        queueRender();
    }

    /** @return the zero-based current page, or zero when there is no report */
    public int getCurrentPage() { return currentPage; }

    private void updateCurrentPage(int index) {
        int previous = currentPage;
        currentPage = index;
        firePropertyChange("page_change", previous, index);
    }

    private void layoutPages(Point position) {
        rebuildPages();
        installLayout(position);
    }

    private void rebuildPages() {
        var layout = new ArrayList<Page>();
        int top = MARGIN;
        int widest = 0;
        if (print != null) {
            for (int index = 0; index < print.getPages().size(); index++) {
                var format = print.getPageFormat(index);
                Dimension size = ReportPreviewScale.logicalPageSize(format.getPageWidth(), format.getPageHeight(), zoom);
                int height = Math.max(1, size.height);
                layout.add(new Page(top, Math.max(1, size.width), height));
                widest = Math.max(widest, size.width);
                top += height + GAP;
            }
        }
        pages = List.copyOf(layout);
        document = pages.isEmpty() ? new Dimension() : new Dimension(widest + 2 * MARGIN, top - GAP + MARGIN);
    }

    private void installLayout(Point position) {
        adjustingViewport = true;
        try {
            revalidate();
            if (viewport != null) {
                Dimension extent = viewport.getExtentSize();
                viewport.setViewSize(new Dimension(Math.max(extent.width, document.width),
                        Math.max(extent.height, document.height)));
                moveViewport(position);
                scrollPosition = viewport.getViewPosition();
            }
        } finally {
            adjustingViewport = false;
        }
        repaint();
        queueRender();
    }

    private void moveViewport(Point point) {
        Dimension size = viewport.getViewSize();
        Dimension extent = viewport.getExtentSize();
        viewport.setViewPosition(new Point(clamp(point.x, size.width - extent.width),
                clamp(point.y, size.height - extent.height)));
    }

    private static int clamp(int value, int max) { return Math.max(0, Math.min(value, max)); }

    private void viewportChanged() {
        if (adjustingViewport || viewport == null) return;
        Point position = viewport.getViewPosition();
        if (position.y != scrollPosition.y) updateCurrentPage(currentPageAtScroll());
        scrollPosition = position;
        queueRender();
    }

    private int currentPageAtScroll() {
        if (viewport == null || pages.isEmpty()) return 0;
        Rectangle visible = viewport.getViewRect();
        if (visible.y > 0 && visible.y + visible.height >= document.height) return pages.size() - 1;
        return pageAt(visible.y);
    }

    // Gaps belong to the following page. Use binary search for long reports.
    private int pageAt(int y) {
        int low = 0;
        int high = pages.size() - 1;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (y >= pages.get(middle).bottom()) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    private static int pageLeft(Page page, int width) { return Math.max(MARGIN, (width - page.width()) / 2); }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (pages.isEmpty()) return;
        double scale = ReportPreviewScale.deviceScale(getGraphicsConfiguration());
        if (Double.compare(scale, deviceScale) != 0) {
            deviceScale = scale;
            updateCache();
        }
        Rectangle clip = graphics.getClipBounds();
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if (clip == null) clip = new Rectangle(getSize());
            for (int i = pageAt(clip.y); i < pages.size() && pages.get(i).top() < clip.y + clip.height; i++) {
                Page page = pages.get(i);
                int left = pageLeft(page, getWidth());
                g.setColor(Color.WHITE);
                g.fillRect(left, page.top(), page.width(), page.height());
                Image image = cache.get(i);
                if (image != null) {
                    g.drawImage(image, left, page.top(), page.width(), page.height(), this);
                } else if (cache.containsKey(i)) {
                    g.setColor(Color.DARK_GRAY);
                    g.drawString(SSBundle.getBundle().getString("printpreviewframe.rendererror"),
                            left + MARGIN, page.top() + MARGIN + g.getFontMetrics().getAscent());
                }
                g.setColor(Color.DARK_GRAY);
                g.drawRect(left, page.top(), page.width() - 1, page.height() - 1);
            }
        } finally {
            g.dispose();
        }
        queueRender();
    }

    private void updateCache() {
        generation++;
        cache.clear();
        cachedPixels = 0;
    }

    private void queueRender() {
        if (renderQueued || rendering || pages.isEmpty() || viewport == null || !isShowing()) return;
        renderQueued = true;
        SwingUtilities.invokeLater(() -> {
            renderQueued = false;
            renderNextPage();
        });
    }

    private void renderNextPage() {
        if (viewport == null || !isShowing() || pages.isEmpty()) return;
        Rectangle visible = viewport.getViewRect();
        if (visible.isEmpty()) return;
        int first = pageAt(visible.y);
        int last = pageAt(visible.y + visible.height - 1);
        // Paint visible pages before prefetching one page either side.
        for (int index = first; index <= last; index++) {
            if (!cache.containsKey(index)) {
                render(index);
                return;
            }
        }
        if (last + 1 < pages.size() && !cache.containsKey(last + 1) && canPrefetch(last + 1)) render(last + 1);
        else if (first > 0 && !cache.containsKey(first - 1) && canPrefetch(first - 1)) render(first - 1);
    }

    private float rasterScale(int index) {
        var format = print.getPageFormat(index);
        double area = (double) format.getPageWidth() * format.getPageHeight();
        return (float) Math.min(ReportPreviewScale.renderScale(zoom, deviceScale), Math.sqrt(MAX_PAGE_PIXELS / area));
    }

    private boolean canPrefetch(int index) {
        if (cache.size() >= CACHE_PAGES) return false;
        var format = print.getPageFormat(index);
        float scale = rasterScale(index);
        return cachedPixels + (long) Math.ceil(format.getPageWidth() * scale)
                * (long) Math.ceil(format.getPageHeight() * scale) <= CACHE_PIXELS;
    }

    private void render(int index) {
        rendering = true;
        long request = generation;
        JasperPrint source = print;
        float scale = rasterScale(index);
        new SwingWorker<Image, Void>() {
            @Override
            protected Image doInBackground() throws JRException {
                return renderer.render(source, index, scale);
            }

            @Override
            protected void done() {
                rendering = false;
                if (request == generation) {
                    Image image = null;
                    try {
                        image = get();
                    } catch (ExecutionException ex) {
                        LOG.error("Could not render report page {}", index + 1, ex.getCause());
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    cache.put(index, image);
                    cachedPixels += pixels(image);
                    trimCache();
                    Page page = pages.get(index);
                    repaint(pageLeft(page, getWidth()), page.top(), page.width(), page.height());
                }
                queueRender();
            }
        }.execute();
    }

    private void trimCache() {
        // Never evict a page currently on screen: otherwise a large visible set rerenders in a loop.
        Rectangle visible = viewport.getViewRect();
        int first = pageAt(visible.y);
        int last = pageAt(visible.y + visible.height - 1);
        var entries = cache.entrySet().iterator();
        while ((cachedPixels > CACHE_PIXELS || cache.size() > CACHE_PAGES) && entries.hasNext()) {
            var entry = entries.next();
            if (entry.getKey() < first || entry.getKey() > last) {
                cachedPixels -= pixels(entry.getValue());
                entries.remove();
            }
        }
    }

    private static long pixels(Image image) {
        return image == null ? 0 : (long) image.getWidth(null) * image.getHeight(null);
    }

    @Override
    public Dimension getPreferredSize() { return new Dimension(document); }

    @Override
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 24; }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(24, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 24);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return viewport != null && viewport.getExtentSize().width >= document.width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return viewport != null && viewport.getExtentSize().height >= document.height;
    }
}
