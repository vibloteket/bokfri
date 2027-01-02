package se.swedsoft.bookkeeping.print;

import java.util.EnumMap;
import java.util.Map;

/** Every packaged Jasper layout, including nested reports and document variants. */
public enum ReportLayout {
    ACCOUNTDIAGRAM(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("accountdiagram.jrxml")
            .detail("accountdiagram.jrxml")),
    ACCOUNTPLAN(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("accountplan.jrxml")
            .detail("accountplan.jrxml")),
    ACCOUNTSPAYABLE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("accountspayable.jrxml")
            .detail("accountspayable.jrxml")
            .summary("accountspayable.jrxml")),
    ACCOUNTSPAYABLE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("accountspayable.row.jrxml")
            .summary("accountspayable.row.jrxml")),
    ACCOUNTSRECIEVABLE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("accountsrecievable.jrxml")
            .detail("accountsrecievable.jrxml")
            .summary("accountsrecievable.jrxml")),
    ACCOUNTSRECIEVABLE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("accountsrecievable.row.jrxml")
            .summary("accountsrecievable.row.jrxml")),
    BALANCE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("balance.jrxml")
            .detail("balance.jrxml")
            .summary("balance.jrxml")),
    BUDGET(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("budget.jrxml")
            .detail("budget.jrxml")),
    BUDGET_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("budget.monthly.jrxml")
            .summary("budget.monthly.jrxml")),
    CREDITINVOICE(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/creditinvoice.jrxml")
            .columnHeader("sales/creditinvoice.jrxml")
            .columnFooter("sales/creditinvoice.jrxml")),
    CREDITINVOICEJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/creditinvoicejournal.jrxml")
            .detail("journals/creditinvoicejournal.jrxml")
            .summary("journals/creditinvoicejournal.jrxml")),
    CREDITINVOICEJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/creditinvoicejournal.rows.jrxml")),
    CREDITINVOICELIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("creditinvoicelist.jrxml")
            .detail("creditinvoicelist.jrxml")
            .summary("creditinvoicelist.jrxml")),
    CREDITINVOICELIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("creditinvoicelist.row.jrxml")
            .summary("creditinvoicelist.row.jrxml")),
    CREDITINVOICE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/creditinvoice.rows.jrxml")
            .detail("sales/creditinvoice.rows.jrxml")),
    CUSTOMERCLAIM(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("customerclaim.jrxml")
            .detail("customerclaim.jrxml")
            .summary("customerclaim.jrxml")),
    CUSTOMERLIST(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("customerlist.jrxml")
            .detail("customerlist.jrxml")),
    CUSTOMERREVENUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("customerrevenue.jrxml")
            .detail("customerrevenue.jrxml")),
    CUSTOMERREVENUE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("customerrevenue.monthly.jrxml")
            .summary("customerrevenue.monthly.jrxml")),
    DELIVERYNOTE(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/deliverynote.jrxml")
            .columnHeader("sales/deliverynote.jrxml")),
    DELIVERYNOTE_NO_PRICES(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/deliverynote2.jrxml")
            .columnHeader("sales/deliverynote2.jrxml")),
    DELIVERYNOTE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/deliverynote.rows.jrxml")
            .detail("sales/deliverynote.rows.jrxml")
            .pageFooter("sales/deliverynote.rows.jrxml")
            .lastPageFooter("sales/deliverynote.rows.jrxml")),
    DELIVERYNOTE_ROWS_NO_PRICES(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/deliverynote2.rows.jrxml")
            .detail("sales/deliverynote2.rows.jrxml")
            .pageFooter("sales/deliverynote2.rows.jrxml")
            .lastPageFooter("sales/deliverynote2.rows.jrxml")),
    INDELIVERYLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("indeliverylist.jrxml")
            .detail("indeliverylist.jrxml")),
    INDELIVERYLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("indeliverylist.row.jrxml")
            .summary("indeliverylist.row.jrxml")),
    INPAYMENTJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/inpaymentjournal.jrxml")
            .detail("journals/inpaymentjournal.jrxml")
            .summary("journals/inpaymentjournal.jrxml")),
    INPAYMENTJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/inpaymentjournal.rows.jrxml")),
    INPAYMENTLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("inpaymentlist.jrxml")
            .detail("inpaymentlist.jrxml")
            .summary("inpaymentlist.jrxml")),
    INPAYMENTLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("inpaymentlist.row.jrxml")
            .summary("inpaymentlist.row.jrxml")),
    INQUIRY(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/inquiry.jrxml")
            .columnHeader("sales/inquiry.jrxml")
            .background("sales/inquiry.jrxml")),
    INQUIRY_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/inquiry.rows.jrxml")
            .detail("sales/inquiry.rows.jrxml")
            .pageFooter("sales/inquiry.rows.jrxml")
            .lastPageFooter("sales/inquiry.rows.jrxml")),
    INVENTORYBASIS(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("inventorybasis.jrxml")
            .detail("inventorybasis.jrxml")),
    INVENTORYLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("inventorylist.jrxml")
            .detail("inventorylist.jrxml")),
    INVENTORYLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("inventorylist.row.jrxml")
            .summary("inventorylist.row.jrxml")),
    INVOICE(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/invoice.jrxml")
            .columnHeader("sales/invoice.jrxml")
            .summary("sales/invoice.jrxml")),
    INVOICEJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/invoicejournal.jrxml")
            .detail("journals/invoicejournal.jrxml")
            .summary("journals/invoicejournal.jrxml")),
    INVOICEJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/invoicejournal.rows.jrxml")),
    INVOICELIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("invoicelist.jrxml")
            .detail("invoicelist.jrxml")
            .summary("invoicelist.jrxml")),
    INVOICELIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("invoicelist.row.jrxml")
            .summary("invoicelist.row.jrxml")),
    INVOICE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/invoice.rows.jrxml")
            .detail("sales/invoice.rows.jrxml")),
    MAINBOOK(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("mainbook.jrxml")
            .detail("mainbook.jrxml")),
    MULTI(new Layout()
            .margins(0, 0, 0, 0)
            .detail("multireport.jrxml")),
    OCRINVOICE(new Layout()
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/ocrinvoice.jrxml")
            .detail("sales/ocrinvoice.jrxml")
            .columnHeader("sales/ocrinvoice.jrxml")
            .columnFooter("sales/ocrinvoice.jrxml")
            .margins(0, 0, 0, 0)),
    OCRINVOICE_BACKGROUND(new Layout()
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/ocrinvoice.jrxml")
            .detail("sales/ocrinvoice.jrxml")
            .columnHeader("sales/ocrinvoice.jrxml")
            .columnFooter("sales/ocrinvoice.jrxml")
            .background("sales/ocrinvoice.jrxml")
            .margins(0, 0, 0, 0)),
    ORDER(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/order.jrxml")
            .columnHeader("sales/order.jrxml")),
    ORDERLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("orderlist.jrxml")
            .detail("orderlist.jrxml")
            .summary("orderlist.jrxml")),
    ORDERLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("orderlist.row.jrxml")
            .summary("orderlist.row.jrxml")),
    ORDER_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/order.rows.jrxml")
            .detail("sales/order.rows.jrxml")
            .pageFooter("sales/order.rows.jrxml")
            .lastPageFooter("sales/order.rows.jrxml")),
    OUTDELIVERYLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("outdeliverylist.jrxml")
            .detail("outdeliverylist.jrxml")),
    OUTDELIVERYLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("outdeliverylist.row.jrxml")
            .summary("outdeliverylist.row.jrxml")),
    OUTPAYMENTJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/outpaymentjournal.jrxml")
            .detail("journals/outpaymentjournal.jrxml")
            .summary("journals/outpaymentjournal.jrxml")),
    OUTPAYMENTJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/outpaymentjournal.rows.jrxml")),
    OUTPAYMENTLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("outpaymentlist.jrxml")
            .detail("outpaymentlist.jrxml")
            .summary("outpaymentlist.jrxml")),
    OUTPAYMENTLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("outpaymentlist.row.jrxml")
            .summary("outpaymentlist.row.jrxml")),
    OWNREPORT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("resultcolumns.jrxml")
            .detail("resultown.jrxml")
            .summary("resultown.jrxml")),
    PICKINGSLIP(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/pickingslip.jrxml")
            .columnHeader("sales/pickingslip.jrxml")),
    PICKINGSLIP_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/pickingslip.rows.jrxml")
            .detail("sales/pickingslip.rows.jrxml")
            .pageFooter("sales/pickingslip.rows.jrxml")
            .lastPageFooter("sales/pickingslip.rows.jrxml")),
    PRODUCTLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("productlist.jrxml")
            .detail("productlist.jrxml")),
    PRODUCTLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("productlist.parcel.jrxml")),
    PRODUCTREVENUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("productrevenue.jrxml")
            .detail("productrevenue.jrxml")),
    PRODUCTREVENUE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("productrevenue.monthly.jrxml")
            .summary("productrevenue.monthly.jrxml")),
    PROJECTREVENUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("projectrevenue.jrxml")
            .detail("projectrevenue.jrxml")),
    PROJECTREVENUE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("projectrevenue.monthly.jrxml")
            .summary("projectrevenue.monthly.jrxml")),
    PROJECTS(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("projects.jrxml")
            .detail("projects.jrxml")),
    PURCHASEORDER(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/purchaseorder.jrxml")
            .columnHeader("sales/purchaseorder.jrxml")
            .background("sales/purchaseorder.jrxml")),
    PURCHASEORDERLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("purchaseorderlist.jrxml")
            .detail("purchaseorderlist.jrxml")
            .summary("purchaseorderlist.jrxml")),
    PURCHASEORDERLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("purchaseorderlist.row.jrxml")
            .summary("purchaseorderlist.row.jrxml")),
    PURCHASEORDER_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/purchaseorder.rows.jrxml")
            .detail("sales/purchaseorder.rows.jrxml")
            .pageFooter("sales/purchaseorder.rows.jrxml")
            .lastPageFooter("sales/purchaseorder.rows.jrxml")),
    PURCHASEVALUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("purchasevalues.jrxml")
            .detail("purchasevalues.jrxml")
            .summary("purchasevalues.jrxml")),
    QUARTERREPORT(new Layout()
            .pageHeader("quarterreport.jrxml")
            .detail("quarterreport.jrxml")
            .columnHeader("quarterreport.jrxml")
            .summary("quarterreport.jrxml")
            .pageFooter("quarterreport.jrxml")),
    REMINDER(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/reminder.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/reminder.jrxml")
            .columnHeader("sales/reminder.jrxml")),
    REMINDER_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/reminder.rows.jrxml")
            .detail("sales/reminder.rows.jrxml")
            .summary("sales/reminder.rows.jrxml")),
    RESULT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("resultcolumns.jrxml")
            .detail("result.jrxml")
            .summary("result.jrxml")),
    RESULTUNIT(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("resultunits.jrxml")
            .detail("resultunits.jrxml")),
    RESULTUNITREVENUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("resultunitrevenue.jrxml")
            .detail("resultunitrevenue.jrxml")),
    RESULTUNITREVENUE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("resultunitrevenue.monthly.jrxml")
            .summary("resultunitrevenue.monthly.jrxml")),
    SALEREPORT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("salereport.jrxml")
            .detail("salereport.jrxml")),
    SALEVALUES(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("salevalues.jrxml")
            .detail("salevalues.jrxml")
            .summary("salevalues.jrxml")),
    SIMPLESTATEMENT(new Layout()
            .pageHeader("simplestatement.jrxml")
            .detail("simplestatement.jrxml")
            .pageFooter("simplestatement.jrxml")
            .columnCount(2)
            .columnWidth(275)
            .columnSpacing(5)),
    SIMPLESTATEMENT_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .size(250, 842)
            .columnWidth(250)
            .detail("simplestatement.group.jrxml")
            .summary("simplestatement.group.jrxml")),
    SRUACCOUNTDIAGRAM(new Layout()
            .margins(30, 40, 30, 40)
            .columnWidth(515)
            .pageHeader("srureview.header.jrxml")
            .columnHeader("srureview.jrxml")
            .detail("srureview.jrxml")),
    STARTINGAMOUNT(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("startingammount.jrxml")
            .detail("startingammount.jrxml")
            .summary("startingammount.jrxml")),
    STOCKACCOUNT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("stockaccount.jrxml")
            .detail("stockaccount.jrxml")),
    STOCKVALUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("stockvalue.jrxml")
            .detail("stockvalue.jrxml")
            .summary("stockvalue.jrxml")),
    SUPPLIERCREDITINVOICEJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/suppliercreditinvoicejournal.jrxml")
            .detail("journals/suppliercreditinvoicejournal.jrxml")
            .summary("journals/suppliercreditinvoicejournal.jrxml")),
    SUPPLIERCREDITINVOICEJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/suppliercreditinvoicejournal.rows.jrxml")),
    SUPPLIERCREDITINVOICELIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("suppliercreditinvoicelist.jrxml")
            .detail("suppliercreditinvoicelist.jrxml")
            .summary("suppliercreditinvoicelist.jrxml")),
    SUPPLIERCREDITINVOICELIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("suppliercreditinvoicelist.row.jrxml")
            .summary("suppliercreditinvoicelist.row.jrxml")),
    SUPPLIERDEBT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("supplierdebt.jrxml")
            .detail("supplierdebt.jrxml")
            .summary("supplierdebt.jrxml")),
    SUPPLIERINVOICEJOURNAL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("journals/supplierinvoicejournal.jrxml")
            .detail("journals/supplierinvoicejournal.jrxml")
            .summary("journals/supplierinvoicejournal.jrxml")),
    SUPPLIERINVOICEJOURNAL_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("journals/supplierinvoicejournal.rows.jrxml")),
    SUPPLIERINVOICELIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("supplierinvoicelist.jrxml")
            .detail("supplierinvoicelist.jrxml")
            .summary("supplierinvoicelist.jrxml")),
    SUPPLIERINVOICELIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("supplierinvoicelist.row.jrxml")
            .summary("supplierinvoicelist.row.jrxml")),
    SUPPLIERLIST(new Layout()
            .pageHeader("header.jrxml")
            .columnHeader("supplierlist.jrxml")
            .detail("supplierlist.jrxml")),
    SUPPLIERREVENUE(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("supplierrevenue.jrxml")
            .detail("supplierrevenue.jrxml")),
    SUPPLIERREVENUE_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("supplierrevenue.monthly.jrxml")
            .summary("supplierrevenue.monthly.jrxml")),
    TENDER(new Layout()
            .margins(0, 0, 0, 0)
            .pageHeader("sales/sale.header.jrxml")
            .pageFooter("sales/sale.footer.jrxml")
            .detail("sales/tender.jrxml")
            .columnHeader("sales/tender.jrxml")),
    TENDERLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("tenderlist.jrxml")
            .detail("tenderlist.jrxml")
            .summary("tenderlist.jrxml")),
    TENDERLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("tenderlist.row.jrxml")
            .summary("tenderlist.row.jrxml")),
    TENDER_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .columnHeader("sales/tender.rows.jrxml")
            .detail("sales/tender.rows.jrxml")
            .pageFooter("sales/tender.rows.jrxml")
            .lastPageFooter("sales/tender.rows.jrxml")),
    VATCONTROL(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatcontrol.jrxml")
            .detail("vatcontrol.jrxml")
            .summary("vatcontrol.jrxml")),
    VATCONTROL2007(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatcontrol2007.jrxml")
            .detail("vatcontrol2007.jrxml")
            .summary("vatcontrol2007.jrxml")),
    VATCONTROL2015(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatcontrol2015.jrxml")
            .detail("vatcontrol2015.jrxml")
            .summary("vatcontrol2015.jrxml")),
    VATREPORT(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatreport.jrxml")
            .detail("vatreport.jrxml")
            .summary("vatreport.jrxml")),
    VATREPORT2007(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatreport2007.jrxml")
            .detail("vatreport2007.jrxml")),
    VATREPORT2007_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("vatreport2007.rows.jrxml")),
    VATREPORT2015(new Layout()
            .pageHeader("header_period.jrxml")
            .columnHeader("vatreport2015.jrxml")
            .detail("vatreport2015.jrxml")),
    VATREPORT2015_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("vatreport2015.rows.jrxml")),
    VOUCHER(new Layout()
            .pageHeader("header.jrxml")
            .detail("voucher.jrxml")
            .columnHeader("voucher.jrxml")),
    VOUCHERLIST(new Layout()
            .pageHeader("header_period.jrxml")
            .detail("voucherlist.jrxml")
            .columnHeader("voucherlist.jrxml")
            .summary("voucherlist.jrxml")),
    VOUCHERLIST_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("voucherlist.rows.jrxml")
            .summary("voucherlist.rows.jrxml")),
    VOUCHER_ROWS(new Layout()
            .margins(0, 0, 0, 0)
            .detail("voucher.rows.jrxml")
            .summary("voucher.rows.jrxml")),
    EMPTY(new Layout()),
    NO_PAGES(new Layout());

    final Map<Band, String> bands;
    final int top, left, bottom, right, width, height, columns, spacing, columnWidth;

    ReportLayout(Layout layout) {
        bands = Map.copyOf(layout.bands);
        top = layout.top;
        left = layout.left;
        bottom = layout.bottom;
        right = layout.right;
        width = layout.width;
        height = layout.height;
        columns = layout.columns;
        spacing = layout.spacing;
        columnWidth = layout.columnWidth;
    }

    enum Band {
        PAGE_HEADER, PAGE_FOOTER, COLUMN_HEADER, COLUMN_FOOTER, DETAIL, SUMMARY, BACKGROUND, LAST_PAGE_FOOTER
    }

    private static final class Layout {
        private final Map<Band, String> bands = new EnumMap<>(Band.class);
        private int top = 30, left = 20, bottom = 30, right = 20;
        private int width = 595, height = 842, columns = 1, spacing = 0, columnWidth = 555;

        Layout pageHeader(String template) {
            bands.put(Band.PAGE_HEADER, template);
            return this;
        }

        Layout pageFooter(String template) {
            bands.put(Band.PAGE_FOOTER, template);
            return this;
        }

        Layout columnHeader(String template) {
            bands.put(Band.COLUMN_HEADER, template);
            return this;
        }

        Layout columnFooter(String template) {
            bands.put(Band.COLUMN_FOOTER, template);
            return this;
        }

        Layout detail(String template) {
            bands.put(Band.DETAIL, template);
            return this;
        }

        Layout summary(String template) {
            bands.put(Band.SUMMARY, template);
            return this;
        }

        Layout background(String template) {
            bands.put(Band.BACKGROUND, template);
            return this;
        }

        Layout lastPageFooter(String template) {
            bands.put(Band.LAST_PAGE_FOOTER, template);
            return this;
        }

        Layout margins(int top, int left, int bottom, int right) {
            this.top = top;
            this.left = left;
            this.bottom = bottom;
            this.right = right;
            return this;
        }

        Layout size(int width, int height) {
            this.width = width;
            this.height = height;
            return this;
        }

        Layout columnCount(int value) {
            columns = value;
            return this;
        }

        Layout columnSpacing(int value) {
            spacing = value;
            return this;
        }

        Layout columnWidth(int value) {
            columnWidth = value;
            return this;
        }
    }
}
