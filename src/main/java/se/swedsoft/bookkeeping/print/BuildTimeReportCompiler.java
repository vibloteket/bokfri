package se.swedsoft.bookkeeping.print;

import java.io.File;
import java.io.Serializable;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.design.JRAbstractJavaCompiler;
import net.sf.jasperreports.engine.design.JRCompilationSourceCode;
import net.sf.jasperreports.engine.design.JRCompilationUnit;
import net.sf.jasperreports.engine.design.JRSourceCompileTask;
import net.sf.jasperreports.engine.fill.JREvaluator;

/** Jasper compiler SPI for the experimental reports. Loads evaluators but never compiles them. */
public abstract class BuildTimeReportCompiler extends JRAbstractJavaCompiler {
    protected BuildTimeReportCompiler(JasperReportsContext context) {
        super(context, false);
    }

    @Override
    protected final JREvaluator loadEvaluator(Serializable data, String name) throws JRException {
        return newEvaluator((String) data);
    }

    /** Instantiates an evaluator class included on the Native Image build classpath. */
    protected abstract JREvaluator newEvaluator(String name) throws JRException;

    @Override
    protected final void checkLanguage(String language) throws JRException {
        throw new JRException("The build-time report compiler does not compile designs");
    }

    @Override
    protected final JRCompilationSourceCode generateSourceCode(JRSourceCompileTask task) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected final String compileUnits(JRCompilationUnit[] units, String classpath, File directory) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected final String getSourceFileName(String name) {
        throw new UnsupportedOperationException();
    }
}
