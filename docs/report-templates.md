# Report templates

The canonical report source tree is `src/main/resources/reports/report/`.
`ReportLayout` lists the assembled layouts, including subreports and variants.
Printers select a layout and pass live parameters and data when filling it.

Maven assembles and compiles every layout in `process-classes` using the ordinary
JDK. The application JAR contains `.jasper` definitions and normal Java evaluator
classes. The definitions contain evaluator keys, not executable bytecode; the
generated factory constructs the evaluators directly. The runtime neither compiles
JRXML nor writes report caches to the user data directory.

When adding a report, add its JRXML fragments and a `ReportLayout` entry, use it
from the printer, and regenerate this table with `./scripts/report-template-map`.
Run `mvn verify` and the PDF gallery to validate changes.

| Packaged layout | JRXML fragments |
|---|---|
| `ACCOUNTDIAGRAM` | `header_period.jrxml`<br>`accountdiagram.jrxml` |
| `ACCOUNTPLAN` | `header.jrxml`<br>`accountplan.jrxml` |
| `ACCOUNTSPAYABLE` | `header_period.jrxml`<br>`accountspayable.jrxml` |
| `ACCOUNTSPAYABLE_ROWS` | `accountspayable.row.jrxml` |
| `ACCOUNTSRECIEVABLE` | `header_period.jrxml`<br>`accountsrecievable.jrxml` |
| `ACCOUNTSRECIEVABLE_ROWS` | `accountsrecievable.row.jrxml` |
| `BALANCE` | `header_period.jrxml`<br>`balance.jrxml` |
| `BUDGET` | `header_period.jrxml`<br>`budget.jrxml` |
| `BUDGET_ROWS` | `budget.monthly.jrxml` |
| `CREDITINVOICE` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/creditinvoice.jrxml` |
| `CREDITINVOICEJOURNAL` | `header_period.jrxml`<br>`journals/creditinvoicejournal.jrxml` |
| `CREDITINVOICEJOURNAL_ROWS` | `journals/creditinvoicejournal.rows.jrxml` |
| `CREDITINVOICELIST` | `header_period.jrxml`<br>`creditinvoicelist.jrxml` |
| `CREDITINVOICELIST_ROWS` | `creditinvoicelist.row.jrxml` |
| `CREDITINVOICE_ROWS` | `sales/creditinvoice.rows.jrxml` |
| `CUSTOMERCLAIM` | `header_period.jrxml`<br>`customerclaim.jrxml` |
| `CUSTOMERLIST` | `header.jrxml`<br>`customerlist.jrxml` |
| `CUSTOMERREVENUE` | `header_period.jrxml`<br>`customerrevenue.jrxml` |
| `CUSTOMERREVENUE_ROWS` | `customerrevenue.monthly.jrxml` |
| `DELIVERYNOTE` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/deliverynote.jrxml` |
| `DELIVERYNOTE_NO_PRICES` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/deliverynote2.jrxml` |
| `DELIVERYNOTE_ROWS` | `sales/deliverynote.rows.jrxml` |
| `DELIVERYNOTE_ROWS_NO_PRICES` | `sales/deliverynote2.rows.jrxml` |
| `INDELIVERYLIST` | `header_period.jrxml`<br>`indeliverylist.jrxml` |
| `INDELIVERYLIST_ROWS` | `indeliverylist.row.jrxml` |
| `INPAYMENTJOURNAL` | `header_period.jrxml`<br>`journals/inpaymentjournal.jrxml` |
| `INPAYMENTJOURNAL_ROWS` | `journals/inpaymentjournal.rows.jrxml` |
| `INPAYMENTLIST` | `header_period.jrxml`<br>`inpaymentlist.jrxml` |
| `INPAYMENTLIST_ROWS` | `inpaymentlist.row.jrxml` |
| `INQUIRY` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/inquiry.jrxml` |
| `INQUIRY_ROWS` | `sales/inquiry.rows.jrxml` |
| `INVENTORYBASIS` | `header_period.jrxml`<br>`inventorybasis.jrxml` |
| `INVENTORYLIST` | `header_period.jrxml`<br>`inventorylist.jrxml` |
| `INVENTORYLIST_ROWS` | `inventorylist.row.jrxml` |
| `INVOICE` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/invoice.jrxml` |
| `INVOICEJOURNAL` | `header_period.jrxml`<br>`journals/invoicejournal.jrxml` |
| `INVOICEJOURNAL_ROWS` | `journals/invoicejournal.rows.jrxml` |
| `INVOICELIST` | `header_period.jrxml`<br>`invoicelist.jrxml` |
| `INVOICELIST_ROWS` | `invoicelist.row.jrxml` |
| `INVOICE_ROWS` | `sales/invoice.rows.jrxml` |
| `MAINBOOK` | `header_period.jrxml`<br>`mainbook.jrxml` |
| `MULTI` | `multireport.jrxml` |
| `OCRINVOICE` | `sales/sale.header.jrxml`<br>`sales/ocrinvoice.jrxml` |
| `OCRINVOICE_BACKGROUND` | `sales/sale.header.jrxml`<br>`sales/ocrinvoice.jrxml` |
| `ORDER` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/order.jrxml` |
| `ORDERLIST` | `header_period.jrxml`<br>`orderlist.jrxml` |
| `ORDERLIST_ROWS` | `orderlist.row.jrxml` |
| `ORDER_ROWS` | `sales/order.rows.jrxml` |
| `OUTDELIVERYLIST` | `header_period.jrxml`<br>`outdeliverylist.jrxml` |
| `OUTDELIVERYLIST_ROWS` | `outdeliverylist.row.jrxml` |
| `OUTPAYMENTJOURNAL` | `header_period.jrxml`<br>`journals/outpaymentjournal.jrxml` |
| `OUTPAYMENTJOURNAL_ROWS` | `journals/outpaymentjournal.rows.jrxml` |
| `OUTPAYMENTLIST` | `header_period.jrxml`<br>`outpaymentlist.jrxml` |
| `OUTPAYMENTLIST_ROWS` | `outpaymentlist.row.jrxml` |
| `OWNREPORT` | `header_period.jrxml`<br>`resultcolumns.jrxml`<br>`resultown.jrxml` |
| `PICKINGSLIP` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/pickingslip.jrxml` |
| `PICKINGSLIP_ROWS` | `sales/pickingslip.rows.jrxml` |
| `PRODUCTLIST` | `header_period.jrxml`<br>`productlist.jrxml` |
| `PRODUCTLIST_ROWS` | `productlist.parcel.jrxml` |
| `PRODUCTREVENUE` | `header_period.jrxml`<br>`productrevenue.jrxml` |
| `PRODUCTREVENUE_ROWS` | `productrevenue.monthly.jrxml` |
| `PROJECTREVENUE` | `header_period.jrxml`<br>`projectrevenue.jrxml` |
| `PROJECTREVENUE_ROWS` | `projectrevenue.monthly.jrxml` |
| `PROJECTS` | `header.jrxml`<br>`projects.jrxml` |
| `PURCHASEORDER` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/purchaseorder.jrxml` |
| `PURCHASEORDERLIST` | `header_period.jrxml`<br>`purchaseorderlist.jrxml` |
| `PURCHASEORDERLIST_ROWS` | `purchaseorderlist.row.jrxml` |
| `PURCHASEORDER_ROWS` | `sales/purchaseorder.rows.jrxml` |
| `PURCHASEVALUE` | `header_period.jrxml`<br>`purchasevalues.jrxml` |
| `QUARTERREPORT` | `quarterreport.jrxml` |
| `REMINDER` | `sales/reminder.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/reminder.jrxml` |
| `REMINDER_ROWS` | `sales/reminder.rows.jrxml` |
| `RESULT` | `header_period.jrxml`<br>`resultcolumns.jrxml`<br>`result.jrxml` |
| `RESULTUNIT` | `header.jrxml`<br>`resultunits.jrxml` |
| `RESULTUNITREVENUE` | `header_period.jrxml`<br>`resultunitrevenue.jrxml` |
| `RESULTUNITREVENUE_ROWS` | `resultunitrevenue.monthly.jrxml` |
| `SALEREPORT` | `header_period.jrxml`<br>`salereport.jrxml` |
| `SALEVALUES` | `header_period.jrxml`<br>`salevalues.jrxml` |
| `SIMPLESTATEMENT` | `simplestatement.jrxml` |
| `SIMPLESTATEMENT_ROWS` | `simplestatement.group.jrxml` |
| `SRUACCOUNTDIAGRAM` | `srureview.header.jrxml`<br>`srureview.jrxml` |
| `STARTINGAMOUNT` | `header.jrxml`<br>`startingammount.jrxml` |
| `STOCKACCOUNT` | `header_period.jrxml`<br>`stockaccount.jrxml` |
| `STOCKVALUE` | `header_period.jrxml`<br>`stockvalue.jrxml` |
| `SUPPLIERCREDITINVOICEJOURNAL` | `header_period.jrxml`<br>`journals/suppliercreditinvoicejournal.jrxml` |
| `SUPPLIERCREDITINVOICEJOURNAL_ROWS` | `journals/suppliercreditinvoicejournal.rows.jrxml` |
| `SUPPLIERCREDITINVOICELIST` | `header_period.jrxml`<br>`suppliercreditinvoicelist.jrxml` |
| `SUPPLIERCREDITINVOICELIST_ROWS` | `suppliercreditinvoicelist.row.jrxml` |
| `SUPPLIERDEBT` | `header_period.jrxml`<br>`supplierdebt.jrxml` |
| `SUPPLIERINVOICEJOURNAL` | `header_period.jrxml`<br>`journals/supplierinvoicejournal.jrxml` |
| `SUPPLIERINVOICEJOURNAL_ROWS` | `journals/supplierinvoicejournal.rows.jrxml` |
| `SUPPLIERINVOICELIST` | `header_period.jrxml`<br>`supplierinvoicelist.jrxml` |
| `SUPPLIERINVOICELIST_ROWS` | `supplierinvoicelist.row.jrxml` |
| `SUPPLIERLIST` | `header.jrxml`<br>`supplierlist.jrxml` |
| `SUPPLIERREVENUE` | `header_period.jrxml`<br>`supplierrevenue.jrxml` |
| `SUPPLIERREVENUE_ROWS` | `supplierrevenue.monthly.jrxml` |
| `TENDER` | `sales/sale.header.jrxml`<br>`sales/sale.footer.jrxml`<br>`sales/tender.jrxml` |
| `TENDERLIST` | `header_period.jrxml`<br>`tenderlist.jrxml` |
| `TENDERLIST_ROWS` | `tenderlist.row.jrxml` |
| `TENDER_ROWS` | `sales/tender.rows.jrxml` |
| `VATCONTROL` | `header_period.jrxml`<br>`vatcontrol.jrxml` |
| `VATCONTROL2007` | `header_period.jrxml`<br>`vatcontrol2007.jrxml` |
| `VATCONTROL2015` | `header_period.jrxml`<br>`vatcontrol2015.jrxml` |
| `VATREPORT` | `header_period.jrxml`<br>`vatreport.jrxml` |
| `VATREPORT2007` | `header_period.jrxml`<br>`vatreport2007.jrxml` |
| `VATREPORT2007_ROWS` | `vatreport2007.rows.jrxml` |
| `VATREPORT2015` | `header_period.jrxml`<br>`vatreport2015.jrxml` |
| `VATREPORT2015_ROWS` | `vatreport2015.rows.jrxml` |
| `VOUCHER` | `header.jrxml`<br>`voucher.jrxml` |
| `VOUCHERLIST` | `header_period.jrxml`<br>`voucherlist.jrxml` |
| `VOUCHERLIST_ROWS` | `voucherlist.rows.jrxml` |
| `VOUCHER_ROWS` | `voucher.rows.jrxml` |
| `EMPTY` | Built in |
| `NO_PAGES` | Built in |
