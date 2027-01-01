package org.fribok.bookkeeping.service.report;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import org.fribok.bookkeeping.dataformat.NormalizedAccountingReader;
import org.fribok.bookkeeping.dataformat.NormalizedInvoiceStore;
import org.fribok.bookkeeping.dataformat.NormalizedRegisterStore;

import net.sf.jasperreports.engine.JRException;
import se.swedsoft.bookkeeping.print.ReportService;
import se.swedsoft.bookkeeping.print.SSPrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSCreditinvoicePrinter;
import se.swedsoft.bookkeeping.print.report.sales.SSInvoicePrinter;

/** Read-only customer document PDF capture; publishing is independent of print metadata. */
public final class NormalizedCustomerDocumentPdf {
    private static final Locale SWEDISH = Locale.forLanguageTag("sv-SE");

    private NormalizedCustomerDocumentPdf() {}

    public static final class Snapshot {
        private final Supplier<SSPrinter> printer;

        private Snapshot(Supplier<SSPrinter> printer) { this.printer = printer; }

        /** Renders the captured document without reopening the database. */
        public se.swedsoft.bookkeeping.print.RenderedReport render() {
            return new ReportService().render(printer);
        }

        public Path export(Path destination) throws IOException, JRException {
            var reports = new ReportService();
            return FinancialReportSnapshotPdf.publish(destination,
                    temporary -> reports.exportPdf(reports.render(printer), temporary, true));
        }
    }

    public static Snapshot capture(Connection sql, int companyId, boolean credit, long id) throws SQLException {
        var company = new NormalizedAccountingReader().companies(sql).stream().filter(c -> c.getId() == companyId)
                .findFirst().orElseThrow(() -> new SQLException("Selected company no longer exists"));
        var store = new NormalizedInvoiceStore(sql);
        var registers = new NormalizedRegisterStore(sql);
        var invoice = (credit ? store.findCreditInvoice(companyId, id) : store.findInvoice(companyId, id))
                .orElseThrow(() -> new SQLException("Document unavailable in selected company")).document();
        if (invoice.getNumber() == null) throw new SQLException("Document lacks an invoice number");
        if (invoice.getInvoiceAddress() == null || invoice.getDeliveryAddress() == null) {
            throw new SQLException("Dokumentet saknar sparad faktura- eller leveransadress och kan inte exporteras.");
        }
        var customers = registers.getCustomers(companyId).stream()
                .filter(c -> Objects.equals(c.getNumber(), invoice.getCustomerNr())).toList();
        var customer = customers.size() == 1 ? customers.getFirst() : null;
        var products = registers.getProducts(companyId);
        if (invoice instanceof se.swedsoft.bookkeeping.data.SSCreditInvoice creditInvoice) {
            var originalMatches = creditInvoice.getCreditingNr() == null ? java.util.List.<NormalizedInvoiceStore.Stored<se.swedsoft.bookkeeping.data.SSInvoice>>of()
                    : store.listInvoices(companyId).stream()
                            .filter(row -> Objects.equals(row.document().getNumber(), creditInvoice.getCreditingNr())).toList();
            var original = originalMatches.size() == 1 ? originalMatches.getFirst().document() : null;
            return new Snapshot(() -> new SSCreditinvoicePrinter(creditInvoice, SWEDISH, company, customer, original, products));
        }
        return new Snapshot(() -> new SSInvoicePrinter(invoice, SWEDISH, company, customer, products));
    }
}
