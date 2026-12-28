-- V23 closed orders stay closed; no allocation history is inferred for them.
CREATE TABLE purchase_receipt_line (
  purchase_order_id BIGINT NOT NULL,
  order_row_number INTEGER NOT NULL,
  company_id BIGINT NOT NULL,
  indelivery_id BIGINT NOT NULL,
  delivery_row_number INTEGER NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  PRIMARY KEY (purchase_order_id, order_row_number, indelivery_id),
  UNIQUE (indelivery_id, delivery_row_number),
  CONSTRAINT fk_receipt_line_workflow FOREIGN KEY (purchase_order_id) REFERENCES purchase_receipt(purchase_order_id),
  CONSTRAINT fk_receipt_line_order FOREIGN KEY (purchase_order_id, company_id) REFERENCES purchase_order(id, company_id),
  CONSTRAINT fk_receipt_line_delivery FOREIGN KEY (indelivery_id, company_id) REFERENCES indelivery(id, company_id),
  CONSTRAINT fk_receipt_line_order_row FOREIGN KEY (purchase_order_id, order_row_number)
    REFERENCES purchase_order_row(purchase_order_id, row_number),
  CONSTRAINT fk_receipt_line_delivery_row FOREIGN KEY (indelivery_id, delivery_row_number)
    REFERENCES indelivery_row(indelivery_id, row_number)
);
