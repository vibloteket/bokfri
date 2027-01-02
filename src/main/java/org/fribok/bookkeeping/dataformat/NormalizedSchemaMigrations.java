package org.fribok.bookkeeping.dataformat;

import java.io.IOException;
import java.util.List;

/** Immutable migration catalogue for a new normalized staging catalog. */
public final class NormalizedSchemaMigrations {
    private static final List<String> RESOURCES = List.of(
            "/db/normalized/V1__create_accounting_core.sql",
            "/db/normalized/V2__create_shared_lookups.sql",
            "/db/normalized/V3__expand_company.sql",
            "/db/normalized/V4__create_accounting_dimensions.sql",
            "/db/normalized/V5__create_accounting_templates.sql",
            "/db/normalized/V6__create_customer_register.sql",
            "/db/normalized/V7__create_supplier_register.sql",
            "/db/normalized/V8__create_product_register.sql",
            "/db/normalized/V9__create_customer_invoices.sql",
            "/db/normalized/V10__create_customer_credit_invoices.sql",
            "/db/normalized/V11__create_periodic_invoices.sql",
            "/db/normalized/V12__create_payments.sql",
            "/db/normalized/V13__create_supplier_invoices.sql",
            "/db/normalized/V14__create_supplier_credit_invoices.sql",
            "/db/normalized/V15__create_orders_and_tenders.sql",
            "/db/normalized/V16__create_purchase_orders.sql",
            "/db/normalized/V17__create_stock_documents.sql",
            "/db/normalized/V18__create_own_reports.sql",
            "/db/normalized/V19__create_account_plan_catalog.sql",
            "/db/normalized/V20__preserve_periodic_invoice_snapshots.sql",
            "/db/normalized/V21__preserve_supplier_voucher_nanoseconds.sql",
            "/db/normalized/V22__create_vat_history_evidence.sql",
            "/db/normalized/V23__track_purchase_receipts.sql",
            "/db/normalized/V24__allocate_purchase_receipt_lines.sql",
            "/db/normalized/V25__link_receipt_invoice_drafts.sql",
            "/db/normalized/V26__link_stock_corrections.sql",
            "/db/normalized/V27__guard_periodic_lifecycle.sql",
            "/db/normalized/V28__link_payment_journals.sql",
            "/db/normalized/V29__approve_vat_history_claims.sql",
            "/db/normalized/V30__lock_posting_periods.sql",
            "/db/normalized/V31__record_vat_settlements.sql",
            "/db/normalized/V32__preserve_voucher_template_nanoseconds.sql",
            "/db/normalized/V33__preserve_company_declaration_metadata.sql");

    private NormalizedSchemaMigrations() {}

    /** Loads every packaged migration in version order and computes its resource checksum. */
    public static List<SchemaMigration> load() throws IOException {
        var migrations = new java.util.ArrayList<SchemaMigration>();
        for (String resource : RESOURCES) {
            migrations.add(SchemaMigrationRunner.loadResource(
                    NormalizedSchemaMigrations.class, resource));
        }
        return List.copyOf(migrations);
    }
}
