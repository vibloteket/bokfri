package se.swedsoft.bookkeeping.print;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.util.JRLoader;

/** Loads only build-produced, bundled report definitions, never user-supplied serialized files. */
final class CompiledReports {
    private static final Map<ReportLayout, JasperReport> REPORTS = new EnumMap<>(ReportLayout.class);

    private CompiledReports() {}

    static synchronized JasperReport get(ReportLayout layout) throws JRException {
        JasperReport existing = REPORTS.get(layout);
        if (existing != null) {
            return existing;
        }
        String resource = "/reports/compiled/" + layout.name() + ".jasper";
        try (var input = CompiledReports.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw new JRException("Missing packaged Jasper layout: " + layout);
            }
            JasperReport report = (JasperReport) JRLoader.loadObject(input);
            REPORTS.put(layout, report);
            return report;
        } catch (IOException e) {
            throw new JRException("Could not load packaged Jasper layout: " + layout, e);
        }
    }
}
