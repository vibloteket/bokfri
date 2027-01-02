import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.design.JRCompilationUnit;
import net.sf.jasperreports.engine.util.JRSaver;
import net.sf.jasperreports.jdt.JRJdtCompiler;
import se.swedsoft.bookkeeping.print.SSReport;
import se.swedsoft.bookkeeping.print.util.SSReportFonts;

/** Compile the complete layouts on the build JVM and put their evaluators on the image classpath. */
public final class BuildTimeBalanceReports extends JRJdtCompiler {
    private final Path output;
    private final Set<String> evaluators = new TreeSet<>();

    private BuildTimeBalanceReports(Path output) {
        super(DefaultJasperReportsContext.getInstance());
        this.output = output;
    }

    @Override
    protected String getCompilerClass() {
        return "BalanceReportEvaluators";
    }

    @Override
    protected String compileUnits(JRCompilationUnit[] units, String classpath, File directory) {
        String errors = super.compileUnits(units, classpath, directory);
        if (errors == null) {
            for (JRCompilationUnit unit : units) {
                String name = unit.getCompileName();
                // The selected layouts generate one top-level class per unit, no helper classes.
                byte[] bytes = toCompiledClasses(name, unit.getCompileData()).getClassBytes(name);
                try {
                    Files.write(output.resolve(name + ".class"), bytes);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                if (!evaluators.add(name)) {
                    throw new IllegalStateException("Duplicate evaluator: " + name);
                }
                unit.setCompileData(name); // Store a class key, not evaluator bytecode, in the .jasper.
            }
        }
        return errors;
    }

    public static void main(String[] args) throws Exception {
        SSReportFonts.register();
        Path output = Path.of(args[0]);
        Path reports = Files.createDirectories(output.resolve("reports/build-time"));
        var compiler = new BuildTimeBalanceReports(output);
        var balance = SSReport.balanceDesignForBuild();
        balance.setName("BuildTimeBalanceSheet");
        JRSaver.saveObject(compiler.compileReport(balance), reports.resolve("balance.jasper").toFile());
        var noPages = SSReport.noPagesDesignForBuild();
        noPages.setName("BuildTimeNoPages");
        JRSaver.saveObject(compiler.compileReport(noPages), reports.resolve("no-pages.jasper").toFile());
        if (compiler.evaluators.isEmpty()) {
            throw new IllegalStateException("No balance sheet evaluator generated");
        }

        // Jasper generates its evaluator classes in the default package. Direct constructor
        // calls make them reachable without defining classes or reflecting on them at runtime.
        StringBuilder cases = new StringBuilder();
        for (String name : compiler.evaluators) {
            cases.append("            case \"").append(name).append("\" -> new ")
                    .append(name).append("();\n");
        }
        Files.writeString(Path.of(args[1]), """
                import net.sf.jasperreports.engine.JRException;
                import net.sf.jasperreports.engine.JasperReportsContext;
                import net.sf.jasperreports.engine.fill.JREvaluator;
                import se.swedsoft.bookkeeping.print.BuildTimeReportCompiler;

                public final class BalanceReportEvaluators extends BuildTimeReportCompiler {
                    public BalanceReportEvaluators(JasperReportsContext context) {
                        super(context);
                    }

                    @Override
                    protected JREvaluator newEvaluator(String name) throws JRException {
                        return switch (name) {
                """ + cases + """
                            default -> throw new JRException("Unknown build-time evaluator: " + name);
                        };
                    }
                }
                """);
        System.out.println("Build-time evaluator classes: " + compiler.evaluators);
    }
}
