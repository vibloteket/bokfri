package se.swedsoft.bookkeeping.print.report.sales;


import se.swedsoft.bookkeeping.calc.math.SSInvoiceMath;
import se.swedsoft.bookkeeping.data.SSCreditInvoice;
import se.swedsoft.bookkeeping.data.SSCustomer;
import se.swedsoft.bookkeeping.data.SSInvoice;
import se.swedsoft.bookkeeping.data.SSNewCompany;
import se.swedsoft.bookkeeping.data.SSProduct;
import se.swedsoft.bookkeeping.data.base.SSSaleRow;
import se.swedsoft.bookkeeping.data.common.SSTaxCode;
import se.swedsoft.bookkeeping.data.system.SSDB;
import se.swedsoft.bookkeeping.gui.util.model.SSDefaultTableModel;
import se.swedsoft.bookkeeping.print.SSPrinter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * Date: 2006-mar-03
 * Time: 15:32:42
 */
public class SSCreditinvoicePrinter extends SSPrinter {

    private SSCreditInvoice iCreditInvoice;

    private Locale iLocale;

    private final SSNewCompany company;
    private final SSCustomer customer;
    private final SSInvoice creditedInvoice;
    private final boolean explicit;
    private final List<SSProduct> products;

    /**
     *
     * @param iInvoice
     * @param iLocale
     */
    public SSCreditinvoicePrinter(SSCreditInvoice iInvoice, Locale iLocale) {
        company = SSDB.getInstance().getCurrentCompany();
        customer = iInvoice.getCustomer(SSDB.getInstance().getCustomers());
        creditedInvoice = iInvoice.getCrediting();
        explicit = false;
        products = List.of();
        initialize(iInvoice, iLocale);
    }

    /**
     * Creates a report from explicit company and reference data, without legacy storage access.
     *
     * @param iInvoice credit invoice with stored row and address snapshots
     * @param iLocale report language
     * @param company selected company
     * @param customer current customer, or null if no longer present
     * @param creditedInvoice original invoice, or null if no longer present
     * @param products current company products for localized descriptions
     */
    public SSCreditinvoicePrinter(SSCreditInvoice iInvoice, Locale iLocale, SSNewCompany company,
            SSCustomer customer, SSInvoice creditedInvoice, List<SSProduct> products) {
        super(company);
        this.company = company;
        this.customer = customer;
        this.creditedInvoice = creditedInvoice;
        explicit = true;
        this.products = List.copyOf(products);
        initialize(iInvoice, iLocale);
    }

    private void initialize(SSCreditInvoice iInvoice, Locale iLocale) {
        iCreditInvoice = iInvoice;
        this.iLocale = iLocale;

        ResourceBundle iBundle = ResourceBundle.getBundle("reports.creditinvoicereport",
                iLocale);

        setBundle(iBundle);
        setLocale(iLocale);

        setMargins(0, 0, 0, 0);

        setPageHeader("sales/sale.header.jrxml");
        setPageFooter("sales/sale.footer.jrxml");

        setDetail("sales/creditinvoice.jrxml");
        setColumnHeader("sales/creditinvoice.jrxml");
        setColumnFooter("sales/creditinvoice.jrxml");

        addParameters();

    }

    /**
     * Gets the title file for this repport
     *
     * @return
     */
    @Override
    public String getTitle() {
        addParameter("title.date", iBundle.getString("creditinvoicereport.title.date"));
        addParameter("title.number", iBundle.getString("creditinvoicereport.title.number"));

        return iBundle.getString("creditinvoicereport.title");
    }

    /**
     *
     */
    private void addParameters() {
        SSNewCompany iCompany = company;
        SSCustomer iCustomer = customer;

        // Company parameters
        SSSalePrinterUtils.addParametersForCompany(iCompany, this);

        // Sale parameters
        addParameter("number", iCreditInvoice.getNumber());
        addParameter("date", iCreditInvoice.getLocalDate());
        addParameter("text", iCreditInvoice.getText());

        addParameter("creditinvoice.hasdiscount",
                SSInvoiceMath.hasDiscount(iCreditInvoice));

        addParameter("creditinvoice.deliveryadress.name",
                iCreditInvoice.getDeliveryAddress().getName());
        addParameter("creditinvoice.deliveryadress.address1",
                iCreditInvoice.getDeliveryAddress().getAddress1());
        addParameter("creditinvoice.deliveryadress.address2",
                iCreditInvoice.getDeliveryAddress().getAddress2());
        addParameter("creditinvoice.deliveryadress.zipcode",
                iCreditInvoice.getDeliveryAddress().getZipCode());
        addParameter("creditinvoice.deliveryadress.city",
                iCreditInvoice.getDeliveryAddress().getCity());
        addParameter("creditinvoice.deliveryadress.country",
                iCreditInvoice.getDeliveryAddress().getCountry());

        addParameter("creditinvoice.invoiceadress.name",
                iCreditInvoice.getInvoiceAddress().getName());
        addParameter("creditinvoice.invoiceadress.address1",
                iCreditInvoice.getInvoiceAddress().getAddress1());
        addParameter("creditinvoice.invoiceadress.address2",
                iCreditInvoice.getInvoiceAddress().getAddress2());
        addParameter("creditinvoice.invoiceadress.zipcode",
                iCreditInvoice.getInvoiceAddress().getZipCode());
        addParameter("creditinvoice.invoiceadress.city",
                iCreditInvoice.getInvoiceAddress().getCity());
        addParameter("creditinvoice.invoiceadress.country",
                iCreditInvoice.getInvoiceAddress().getCountry());

        SSInvoice iInvoice = creditedInvoice;

        addParameter("creditinvoice.ourcontact", iCreditInvoice.getOurContactPerson());
        addParameter("creditinvoice.deliveryterm", iCreditInvoice.getDeliveryTerm(), true);
        addParameter("creditinvoice.deliveryway", iCreditInvoice.getDeliveryWay(), true);
        addParameter("creditinvoice.paymentterm", iCreditInvoice.getPaymentTerm(), true);
        addParameter("creditinvoice.delayinterest", formatReportDecimal(iCreditInvoice.getDelayInterest()));
        addParameter("creditinvoice.currency", iCreditInvoice.getCurrency(), true);
        addParameter("creditinvoice.customernr", iCreditInvoice.getCustomerNr());
        addParameter("creditinvoice.yourcontact", iCreditInvoice.getYourContactPerson());
        addParameter("creditinvoice.yourordernumber", iCreditInvoice.getYourOrderNumber());
        addParameter("creditinvoice.paymentday", iCreditInvoice.getLocalDueDate());

        if (iInvoice != null && iInvoice.getOCRNumber() != null) {
            addParameter("creditinvoice.invoicenumber", iInvoice.getOCRNumber());
        } else {
            addParameter("creditinvoice.invoicenumber", iCreditInvoice.getCreditingNr(),
                    true);
        }

        addParameter("creditinvoice.taxrate1", formatReportDecimal(iCreditInvoice.getTaxRate1()));
        addParameter("creditinvoice.taxrate2", formatReportDecimal(iCreditInvoice.getTaxRate2()));
        addParameter("creditinvoice.taxrate3", formatReportDecimal(iCreditInvoice.getTaxRate3()));

        if (iCustomer != null) {
            addParameter("creditinvoice.vatnumber", iCustomer.getVATNumber());
        }

        // Calculate the sum fields...
        BigDecimal                 iNetSum = SSInvoiceMath.getNetSum(iCreditInvoice);
        Map<SSTaxCode, BigDecimal> iTaxSum = SSInvoiceMath.getTaxSum(iCreditInvoice);
        BigDecimal                 iTotalSum = SSInvoiceMath.getTotalSum(iCreditInvoice, company.isRoundingOff());
        BigDecimal                 iRounding = SSInvoiceMath.getRounding(iCreditInvoice, company.isRoundingOff());

        // ... add them to the report
        addParameter("creditinvoice.netsum", iNetSum);
        addParameter("creditinvoice.taxsum1", iTaxSum.get(SSTaxCode.TAXRATE_1));
        addParameter("creditinvoice.taxsum2", iTaxSum.get(SSTaxCode.TAXRATE_2));
        addParameter("creditinvoice.taxsum3", iTaxSum.get(SSTaxCode.TAXRATE_3));
        addParameter("creditinvoice.rounding", iRounding);
        addParameter("creditinvoice.totalsum", iTotalSum);

    }

    /**
     *
     * @return
     */
    @Override
    protected SSDefaultTableModel getModel() {
        final SSPrinter iPrinter = explicit ? new SSRowReport(company) : new SSRowReport();

        iPrinter.setBundle(iBundle);
        iPrinter.setLocale(iLocale);
        iPrinter.generateReport();

        addParameter("subreport.report", iPrinter.getReport());
        addParameter("subreport.parameters", iPrinter.getParameters());
        addParameter("subreport.datasource", iPrinter.getDataSource());

        SSDefaultTableModel<SSInvoice> iModel = new SSDefaultTableModel<>() {

            @Override
            public Class<?> getType() {
                return SSInvoice.class;
            }

            public Object getValueAt(int rowIndex, int columnIndex) {
                iPrinter.getDataSource().reset();

                return iPrinter.getDataSource();
            }
        };

        iModel.addColumn("subreport.datasource");

        iModel.setObjects(iCreditInvoice);

        return iModel;
    }

    /**
     *
     */
    private class SSRowReport extends SSPrinter {

        /**
         *
         */
        public SSRowReport() {
            initialize();
        }

        private SSRowReport(SSNewCompany company) {
            super(company);
            initialize();
        }

        private void initialize() {
            setMargins(0, 0, 0, 0);

            setColumnHeader("sales/creditinvoice.rows.jrxml");
            setDetail("sales/creditinvoice.rows.jrxml");


        }

        /**
         * Gets the data model for this report
         *
         * @return SSDefaultTableModel
         */
        @Override
        protected SSDefaultTableModel getModel() {
            SSDefaultTableModel<SSSaleRow> iModel = new SSDefaultTableModel<>() {

                @Override
                public Class<?> getType() {
                    return SSSaleRow.class;
                }

                public Object getValueAt(int rowIndex, int columnIndex) {
                    Object value = null;

                    SSSaleRow iRow = getObject(rowIndex);

                    switch (columnIndex) {
                    case 0:
                        value = iRow.getProductNr();
                        break;

                    case 1:
                        value = explicit ? products.stream()
                                .filter(product -> Objects.equals(product.getNumber(), iRow.getProductNr()))
                                .findFirst().flatMap(product -> product.getDescription(iLocale))
                                .orElse(iRow.getDescription()) : iRow.getDescription(iLocale);
                        break;

                    case 2:
                        value = iRow.getQuantity();
                        break;

                    case 3:
                        value = iRow.getUnit() == null ? null : iRow.getUnit().getName();
                        break;

                    case 4:
                        value = iRow.getUnitprice();
                        break;

                    case 5:
                        value = iRow.getDiscount();
                        break;

                    case 6:
                        value = iRow.getSum().orElse(null);
                        break;
                    }

                    return value;
                }
            };

            iModel.addColumn("row.number");
            iModel.addColumn("row.description");
            iModel.addColumn("row.count");
            iModel.addColumn("row.unit");
            iModel.addColumn("row.unitprice");
            iModel.addColumn("row.discount");
            iModel.addColumn("row.sum");

            iModel.setObjects(iCreditInvoice.getRows());

            return iModel;
        }

        /**
         * Gets the title for this report
         *
         * @return The title
         */
        @Override
        public String getTitle() {
            return null;
        }

    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();

        sb.append("se.swedsoft.bookkeeping.print.report.sales.SSCreditinvoicePrinter");
        sb.append("{iCreditInvoice=").append(iCreditInvoice);
        sb.append(", iLocale=").append(iLocale);
        sb.append('}');
        return sb.toString();
    }
}
