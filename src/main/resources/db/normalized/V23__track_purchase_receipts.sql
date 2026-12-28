-- Only orders explicitly created by the normalized receipt workflow are eligible.
CREATE TABLE purchase_receipt (
  purchase_order_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  indelivery_id BIGINT UNIQUE,
  CONSTRAINT fk_receipt_order FOREIGN KEY (purchase_order_id,company_id)
    REFERENCES purchase_order(id,company_id),
  CONSTRAINT fk_receipt_delivery FOREIGN KEY (indelivery_id,company_id)
    REFERENCES indelivery(id,company_id)
);
