package se.swedsoft.bookkeeping.print;


import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.view.JasperViewer;
import se.swedsoft.bookkeeping.gui.SSMainFrame;
import se.swedsoft.bookkeeping.gui.util.dialogs.SSErrorDialog;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.util.SSDefaultJasperDataSource;
import se.swedsoft.bookkeeping.print.view.SSJasperPreviewFrame;
import se.swedsoft.bookkeeping.util.SSException;

import javax.swing.*;
import javax.swing.event.InternalFrameListener;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Date: 2006-feb-16
 * Time: 10:50:24
 */
public class SSReport {
    private static final Logger LOG = LoggerFactory.getLogger(SSReport.class);


    private JasperPrint iPrinter;
    private JasperReport iReport;
    private ReportLayout layout = ReportLayout.EMPTY;
    private SSDefaultJasperDataSource iDataSource;
    protected Map<String, Object> iParameters = new HashMap<>();

    void setLayout(ReportLayout layout) {
        this.layout = java.util.Objects.requireNonNull(layout);
    }

    /**
     *
     * @param pModel
     */
    public void setModel(SSDefaultTableModel pModel) {
        iDataSource = new SSDefaultJasperDataSource(pModel);
    }

    /**
     *
     * @param pName
     * @param pValue
     */
    public void addParameter(String pName, Object pValue) {
        iParameters.put(pName, pValue);
    }

    /**
     *
     * @param iParameters
     */
    public void addParameters(Map<String, Object> iParameters) {
        iParameters.putAll(iParameters);
    }

    /**
     *
     * @throws SSException
     */
    public void generateReport() throws SSException {
        try {
            iReport = CompiledReports.get(layout);
            iPrinter = JasperFillManager.fillReport(iReport, iParameters, iDataSource);
            if (iPrinter.getPages().isEmpty()) {
                iReport = CompiledReports.get(ReportLayout.NO_PAGES);
                iPrinter = JasperFillManager.fillReport(iReport, iParameters, iDataSource);
            }
        } catch (JRException e) {
            LOG.error("Unexpected error", e);
            throw new SSException("Kunde inte skapa rapporten: " + e.getLocalizedMessage(), e);
        }
    }

    /**
     *
     * @return
     */
    public JasperPrint getPrinter() {
        return iPrinter;
    }

    /**
     *
     * @return
     */
    public JasperReport getReport() {
        return iReport;
    }

    /**
     *
     * @return
     */
    public Map<String, Object> getParameters() {
        return iParameters;
    }

    /**
     *
     * @param iName
     * @return
     * @param iName
     */
    public Object getParameter(String iName) {
        return iParameters.get(iName);
    }

    /**
     *
     * @return
     */
    public SSDefaultJasperDataSource getDataSource() {
        return iDataSource;
    }

    /**
     *
     */
    public void viewReport() {
        try {
            generateReport();
        } catch (SSException ex) {
            LOG.error("Unexpected error", ex);
        }

        JasperViewer.viewReport(iPrinter, false);
    }

    /**
     *
     * @param iMainFrame
     */
    public void viewReport(SSMainFrame iMainFrame) {
        try {
            generateReport();
        } catch (SSException ex) {
            new SSErrorDialog(iMainFrame, "exceptiondialog", ex.getLocalizedMessage());
        }

        SSJasperPreviewFrame iJasperPreviewFrame = new SSJasperPreviewFrame(iMainFrame,
                800, 600);

        iJasperPreviewFrame.setInCenter(iMainFrame);
        iJasperPreviewFrame.setReport(this);
        iJasperPreviewFrame.setPrinter(iPrinter);
        iJasperPreviewFrame.setVisible(true);
    }

    /**
     *
     * @param iDialog
     */
    public void viewReport(JDialog iDialog) {
        try {
            generateReport();
        } catch (SSException ex) {
            new SSErrorDialog(SSMainFrame.getInstance(), "exceptiondialog",
                    ex.getLocalizedMessage());
        }

        SSJasperPreviewFrame iJasperPreviewFrame = new SSJasperPreviewFrame(
                SSMainFrame.getInstance(), 800, 600);

        iJasperPreviewFrame.setInCenter(iDialog);
        iJasperPreviewFrame.setReport(this);
        iJasperPreviewFrame.setPrinter(iPrinter);
        iJasperPreviewFrame.setVisible(true);
    }

    /**
     *
     * @param iMainFrame
     * @param listener
     */
    public void viewReport(SSMainFrame iMainFrame, InternalFrameListener listener) {
        try {
            generateReport();
        } catch (SSException ex) {
            new SSErrorDialog(iMainFrame, "exceptiondialog", ex.getLocalizedMessage());
        }

        SSJasperPreviewFrame iJasperPreviewFrame = new SSJasperPreviewFrame(iMainFrame,
                800, 600);

        iJasperPreviewFrame.addInternalFrameListener(listener);
        iJasperPreviewFrame.setReport(this);
        iJasperPreviewFrame.setPrinter(iPrinter);
        iJasperPreviewFrame.setInCenter(iMainFrame);
        iJasperPreviewFrame.setVisible(true);
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.SSReport");
        sb.append("{layout=").append(layout);
        sb.append(", iDataSource=").append(iDataSource);
        sb.append(", iParameters=").append(iParameters);
        sb.append(", iPrinter=").append(iPrinter);
        sb.append(", iReport=").append(iReport);
        sb.append('}');
        return sb.toString();
    }
}
