package se.swedsoft.bookkeeping.print;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.design.JRCompilationUnit;
import net.sf.jasperreports.engine.util.JRSaver;
import net.sf.jasperreports.jdt.JRJdtCompiler;
import se.swedsoft.bookkeeping.print.util.SSReportFonts;

/** Build-only runner: preserve Jasper's expression IDs and direct evaluations, replacing bytecode with a class key. */
public final class CompileReports extends JRJdtCompiler {
    private final Path classes;
    private final Set<String> evaluators = new TreeSet<>();

    private CompileReports(Path classes) {
        super(DefaultJasperReportsContext.getInstance());
        this.classes = classes;
    }

    @Override
    protected String getCompilerClass() {
        return "BokfriReportEvaluators";
    }

    @Override
    protected String compileUnits(JRCompilationUnit[] units, String classpath, File directory) {
        String errors = super.compileUnits(units, classpath, directory);
        if (errors == null) {
            for (JRCompilationUnit unit : units) {
                String name = unit.getCompileName();
                // The bundled designs generate one top-level evaluator per unit.
                byte[] bytes = toCompiledClasses(name, unit.getCompileData()).getClassBytes(name);
                try {
                    Files.write(classes.resolve(name + ".class"), bytes);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                if (!evaluators.add(name)) {
                    throw new IllegalStateException("Duplicate evaluator: " + name);
                }
                unit.setCompileData(name);
            }
        }
        return errors;
    }

    public static void main(String[] args) throws IOException {
        SSReportFonts.register();
        Path classes = Path.of(args[0]);
        Path reports = Files.createDirectories(classes.resolve("reports/compiled"));
        var compiler = new CompileReports(classes);
        var assembler = new ReportDesignAssembler();
        for (ReportLayout layout : ReportLayout.values()) {
            try {
                var report = compiler.compileReport(assembler.assemble(layout));
                JRSaver.saveObject(report, reports.resolve(layout.name() + ".jasper").toFile());
            } catch (JRException | RuntimeException e) {
                throw new IllegalStateException("Could not build Jasper layout " + layout, e);
            }
        }
        // Jasper generates evaluator classes in the default package. The generated factory
        // lives there too, so it can instantiate them directly without defining classes.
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

                public final class BokfriReportEvaluators extends BuildTimeReportCompiler {
                    public BokfriReportEvaluators(JasperReportsContext context) {
                        super(context);
                    }

                    @Override
                    protected JREvaluator newEvaluator(String name) throws JRException {
                        return switch (name) {
                """ + cases + """
                            default -> throw new JRException("Unknown packaged report evaluator: " + name);
                        };
                    }
                }
                """);
        System.out.printf("Compiled %d Jasper layouts (%d Java evaluators)%n",
                ReportLayout.values().length, compiler.evaluators.size());
    }
}
