-- One invoice per received delivery; no backfill or order-wide invoice link.
CREATE TABLE purchase_receipt_invoice (
  indelivery_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  purchase_order_id BIGINT NOT NULL,
  supplier_invoice_id BIGINT NOT NULL UNIQUE,
  CONSTRAINT fk_receipt_invoice_delivery FOREIGN KEY (indelivery_id,company_id) REFERENCES indelivery(id,company_id),
  CONSTRAINT fk_receipt_invoice_order FOREIGN KEY (purchase_order_id,company_id) REFERENCES purchase_order(id,company_id),
  CONSTRAINT fk_receipt_invoice_workflow FOREIGN KEY (purchase_order_id) REFERENCES purchase_receipt(purchase_order_id),
  CONSTRAINT fk_receipt_invoice_document FOREIGN KEY (supplier_invoice_id,company_id) REFERENCES supplier_invoice(id,company_id)
);
