package se.swedsoft.bookkeeping.print;

import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.compilers.ReportExpressionEvaluationData;
import net.sf.jasperreports.engine.design.JRReportCompileData;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies that the canonical report resources are complete, compilable, and reachable. */
class ReportTemplateInventoryTest {
    private static final Path REPORT_ROOT = Path.of("src/main/resources/reports/report");
    private static final Pattern STYLE_REFERENCE = Pattern.compile(
            "<template>\\s*<!\\[CDATA\\[\\\"([^\\\"]+\\.jrtx)\\\"\\]\\]>\\s*</template>");

    @Test
    void everyCanonicalFragmentIsUsedByABuildTimeLayout() throws Exception {
        Set<String> references = new LinkedHashSet<>();
        for (ReportLayout layout : ReportLayout.values()) {
            references.addAll(layout.bands.values());
        }
        assertThat(references).containsExactlyInAnyOrderElementsOf(reportTemplates());
    }

    @Test
    void everyLayoutLoadsAndLinksItsPackagedEvaluator() throws Exception {
        for (ReportLayout layout : ReportLayout.values()) {
            var report = CompiledReports.get(layout);
            assertThat(CompiledReports.get(layout)).isSameAs(report);
            assertThat(report.getCompilerClass()).isEqualTo("BokfriReportEvaluators");
            var compiled = (JRReportCompileData) report.getCompileData();
            var expressions = (ReportExpressionEvaluationData) compiled.getMainDatasetCompileData();
            assertThat(expressions.getCompileData() == null || expressions.getCompileData() instanceof String)
                    .as("Layout %s stores no evaluator bytecode", layout).isTrue();
            var evaluator = JasperCompileManager.loadEvaluator(report);
            assertThat(evaluator).as("Packaged evaluator for %s", layout).isNotNull();
            if (expressions.getCompileData() instanceof String className) {
                assertThat(evaluator.getClass().getName()).isEqualTo(className);
                assertThat(JasperCompileManager.loadEvaluator(report)).isNotSameAs(evaluator);
            }
        }
    }

    @Test
    void externalStyleTemplatesExist() throws Exception {
        try (Stream<Path> files = Files.walk(REPORT_ROOT)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".jrxml")).toList()) {
                Matcher matcher = STYLE_REFERENCE.matcher(
                        Files.readString(file, StandardCharsets.ISO_8859_1));
                while (matcher.find()) {
                    String resource = "/" + matcher.group(1);
                    try (var input = getClass().getResourceAsStream(resource)) {
                        assertThat(input).as("Style template referenced by %s", file).isNotNull();
                    }
                }
            }
        }
    }

    @Test
    void checkedInDependencyMapContainsEveryCanonicalTemplate() throws Exception {
        String dependencyMap = Files.readString(Path.of("docs/report-templates.md"));

        for (String template : reportTemplates()) {
            assertThat(dependencyMap).as("Dependency map entry for %s", template)
                    .contains("`" + template + "`");
        }
    }

    @Test
    void repositoryHasNoLegacyOrCompiledReportTree() throws Exception {
        assertThat(Files.exists(Path.of("data/report"))).isFalse();

        try (Stream<Path> files = Files.walk(Path.of("."))) {
            List<Path> compiled = files.filter(Files::isRegularFile)
                    .filter(path -> !path.startsWith(Path.of("./target")))
                    .filter(path -> path.toString().endsWith(".jasperreport") || path.toString().endsWith(".jasper"))
                    .toList();
            assertThat(compiled).as("Compiled report artifacts checked into source directories")
                    .isEmpty();
        }
    }

    private Set<String> reportTemplates() throws Exception {
        Set<String> templates = new LinkedHashSet<>();
        try (Stream<Path> files = Files.walk(REPORT_ROOT)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".jrxml"))
                    .map(REPORT_ROOT::relativize)
                    .map(Path::toString)
                    .map(path -> path.replace('\\', '/'))
                    .sorted()
                    .forEach(templates::add);
        }
        return templates;
    }

}
