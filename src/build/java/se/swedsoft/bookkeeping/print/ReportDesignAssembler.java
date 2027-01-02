package se.swedsoft.bookkeeping.print;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.awt.Color;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.design.*;
import net.sf.jasperreports.engine.type.HorizontalTextAlignEnum;
import net.sf.jasperreports.engine.type.WhenNoDataTypeEnum;
import se.swedsoft.bookkeeping.print.ReportLayout.Band;

/** Assembles fixed report layouts on the build JVM, not in the application. */
final class ReportDesignAssembler {
    private final Map<String, JasperReport> fragments = new HashMap<>();

    private JasperReport fragment(String name) throws JRException {
        JasperReport report = fragments.get(name);
        if (report != null) {
            return report;
        }
        try (var input = ReportDesignAssembler.class.getResourceAsStream("/reports/report/" + name)) {
            if (input == null) {
                throw new JRException("Missing report fragment: " + name);
            }
            report = JasperCompileManager.compileReport(input);
            fragments.put(name, report);
            return report;
        } catch (IOException e) {
            throw new JRException("Could not read report fragment: " + name, e);
        }
    }

    JasperDesign assemble(ReportLayout layout) throws JRException {
        if (layout == ReportLayout.EMPTY || layout == ReportLayout.NO_PAGES) {
            return fallback(layout);
        }
        JasperDesign design = new JasperDesign();
        design.setResourceBundle("book");
        design.setName("BokfriLayout_" + layout.name());
        design.setWhenNoDataType(WhenNoDataTypeEnum.ALL_SECTIONS_NO_DETAIL);
        design.setTopMargin(layout.top);
        design.setBottomMargin(layout.bottom);
        design.setLeftMargin(layout.left);
        design.setRightMargin(layout.right);
        design.setPageWidth(layout.width);
        design.setPageHeight(layout.height);
        design.setColumnCount(layout.columns);
        design.setColumnSpacing(layout.spacing);
        design.setColumnWidth(layout.columnWidth);

        // The legacy assembler visited bands in this order; the first definition of a name wins.
        for (Band band : Band.values()) {
            String template = layout.bands.get(band);
            if (template == null) {
                continue;
            }
            JasperReport part = fragment(template);
            switch (band) {
                case PAGE_HEADER -> design.setPageHeader(part.getPageHeader());
                case PAGE_FOOTER -> design.setPageFooter(part.getPageFooter());
                case COLUMN_HEADER -> design.setColumnHeader(part.getColumnHeader());
                case COLUMN_FOOTER -> design.setColumnFooter(part.getColumnFooter());
                case DETAIL -> copyDetail(design, part.getDetailSection());
                case SUMMARY -> design.setSummary(part.getSummary());
                case BACKGROUND -> design.setBackground(part.getBackground());
                case LAST_PAGE_FOOTER -> design.setLastPageFooter(part.getLastPageFooter());
            }
            addDefinitions(design, part);
        }
        return design;
    }

    private static void copyDetail(JasperDesign design, JRSection detail) {
        if (detail == null) {
            return;
        }
        for (JRBand source : detail.getBands()) {
            JRDesignBand band = new JRDesignBand();
            band.setSplitType(source.getSplitType());
            band.setHeight(source.getHeight());
            band.setPrintWhenExpression(source.getPrintWhenExpression());
            if (source.getReturnValues() != null) {
                source.getReturnValues().forEach(band::addReturnValue);
            }
            if (source.getElements() != null) {
                for (JRElement element : source.getElements()) {
                    band.addElement(element);
                }
            }
            ((JRDesignSection) design.getDetailSection()).addBand(band);
        }
    }

    private static void addDefinitions(JasperDesign design, JasperReport part) throws JRException {
        var templates = part.getTemplates();
        if (templates != null) {
            for (JRReportTemplate template : templates) {
                if (!design.getTemplatesList().contains(template)) {
                    design.addTemplate(template);
                }
            }
        }
        var styles = part.getStyles();
        if (styles != null) {
            for (JRStyle style : styles) {
                if (!design.getStylesMap().containsKey(style.getName())) {
                    design.addStyle(style);
                }
            }
        }
        var dataset = design.getMainDesignDataset();
        var fields = part.getFields();
        if (fields != null) {
            for (JRField field : fields) {
                if (!dataset.getFieldsMap().containsKey(field.getName())) {
                    design.addField(field);
                }
            }
        }
        var parameters = part.getParameters();
        if (parameters != null) {
            for (JRParameter parameter : parameters) {
                if (!dataset.getParametersMap().containsKey(parameter.getName())) {
                    design.addParameter(parameter);
                }
            }
        }
        // The fragments supply compiled JRGroup/JRVariable objects, not JRDesign* objects.
        var groups = part.getGroups();
        if (groups != null) {
            for (JRGroup group : groups) {
                if (dataset.getGroupsMap().putIfAbsent(group.getName(), group) == null) {
                    dataset.getGroupsList().add(group);
                }
            }
        }
        var variables = part.getVariables();
        if (variables != null) {
            for (JRVariable variable : variables) {
                if (dataset.getVariablesMap().putIfAbsent(variable.getName(), variable) == null) {
                    dataset.getVariablesList().add(variable);
                }
            }
        }
    }

    private static JasperDesign fallback(ReportLayout layout) {
        JasperDesign iDesign = new JasperDesign();

        iDesign.setResourceBundle("book");
        iDesign.setName("BokfriLayout_" + layout.name());
        iDesign.setWhenNoDataType(WhenNoDataTypeEnum.ALL_SECTIONS_NO_DETAIL);

        if (layout == ReportLayout.EMPTY) {
            return iDesign;
        }

        JRDesignBand iTitle = new JRDesignBand();

        iTitle.setHeight(25);

        JRDesignTextField iTextField = new JRDesignTextField();

        iTextField.setX(0);
        iTextField.setY(0);
        iTextField.setWidth(515);
        iTextField.setHeight(25);
        iTextField.setForecolor(new Color(255, 0, 0));

        iTextField.setHorizontalTextAlign(HorizontalTextAlignEnum.LEFT);
        iTextField.setFontSize(12.f);
        iTextField.setItalic(true);

        JRDesignExpression iEpression = new JRDesignExpression();

        iEpression.setText("$R{report.nopages}");

        iTextField.setExpression(iEpression);

        iTitle.addElement(iTextField);

        iDesign.setTitle(iTitle);
        return iDesign;
    }
}
