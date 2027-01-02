import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

/** Compare a native demo balance sheet with the JVM on the same host, regardless of default locale. */
public final class NativePdfLocaleTest {
    private NativePdfLocaleTest() {}

    /**
     * Render and compare isolated demo reports.
     * @param args assembled JAR and native executable
     * @throws Exception if rendering or comparison fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length == 4 && args[0].equals("--compare")) {
            compare(Path.of(args[2]), Path.of(args[3]), args[1], args[1].startsWith("empty/"));
            return;
        }
        if (args.length != 2) {
            throw new IllegalArgumentException("Expected <assembled.jar> <native-executable>");
        }
        Path work = Files.createTempDirectory("bokfri-native-locale-");
        try {
            for (String tag : List.of("en-US", "sv-SE")) {
                Locale locale = Locale.forLanguageTag(tag);
                Path reference = render(work, args[0], locale, false);
                Path actual = render(work, args[1], locale, true);
                compare(reference, actual, tag, false);
            }
        } finally {
            try (var files = Files.walk(work)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }

    private static Path render(Path work, String launcher, Locale locale, boolean nativeImage) throws Exception {
        Path pdf = work.resolve(locale + (nativeImage ? "-native.pdf" : "-jvm.pdf"));
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder process = new ProcessBuilder(nativeImage ? launcher : java.toString(),
                "-Duser.language=" + locale.getLanguage(), "-Duser.country=" + locale.getCountry());
        if (nativeImage) {
            process.command().add("-Djava.home=" + Path.of(launcher).toAbsolutePath().getParent());
        } else {
            process.command().addAll(List.of("-jar", launcher));
        }
        process.command().addAll(List.of("--config", work.resolve("database.config").toString(),
                "--data-dir", Files.createDirectories(work.resolve("data")).toString(),
                "--company-id", "0", "--year-id", "1", "--format", "json",
                "balance-sheet", "--output", pdf.toString()));
        Process child = process.inheritIO().start();
        if (!child.waitFor(90, TimeUnit.SECONDS)) {
            child.destroyForcibly().waitFor();
            throw new AssertionError("Timeout: " + pdf);
        }
        if (child.exitValue() != 0) {
            throw new AssertionError("Rendering failed: " + pdf);
        }
        return pdf;
    }

    private static void compare(Path reference, Path actual, String tag, boolean empty) throws IOException {
        try (var jvm = Loader.loadPDF(reference.toFile()); var image = Loader.loadPDF(actual.toFile())) {
            String expected = new PDFTextStripper().getText(jvm);
            if (empty) {
                if (!expected.contains("Empty balance sheet ÅÄÖ") || expected.contains("Kundfordringar")) {
                    throw new AssertionError(tag + ": expected the empty company's header and no demo rows");
                }
            } else if (!expected.contains("9\u00a0375,00") || !expected.contains("\u221225\u00a0000,00")) {
                throw new AssertionError(tag + ": expected Swedish grouping, decimals and minus in demo report");
            }
            if (!expected.equals(new PDFTextStripper().getText(image))
                    || jvm.getNumberOfPages() != image.getNumberOfPages()) {
                throw new AssertionError(tag + ": native PDF text or page count differs from JVM");
            }
            var left = new PDFRenderer(jvm);
            var right = new PDFRenderer(image);
            for (int page = 0; page < jvm.getNumberOfPages(); page++) {
                var a = left.renderImageWithDPI(page, 120);
                var b = right.renderImageWithDPI(page, 120);
                int w = a.getWidth();
                int h = a.getHeight();
                if (w != b.getWidth() || h != b.getHeight()
                        || !Arrays.equals(a.getRGB(0, 0, w, h, null, 0, w), b.getRGB(0, 0, w, h, null, 0, w))) {
                    throw new AssertionError(tag + ": raster mismatch on page " + (page + 1));
                }
            }
            System.out.println(tag + ": identical Swedish PDF text and 120 DPI rendering");
        }
    }
}
