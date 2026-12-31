-- Each source can be reversed at most once. Original documents and their rows remain untouched.
CREATE TABLE stock_correction (
  correction_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  inventory_id BIGINT UNIQUE,
  indelivery_id BIGINT UNIQUE,
  outdelivery_id BIGINT UNIQUE,
  CONSTRAINT fk_stock_correction_document FOREIGN KEY (correction_id,company_id) REFERENCES inventory(id,company_id),
  CONSTRAINT fk_stock_correction_inventory FOREIGN KEY (inventory_id,company_id) REFERENCES inventory(id,company_id),
  CONSTRAINT fk_stock_correction_in FOREIGN KEY (indelivery_id,company_id) REFERENCES indelivery(id,company_id),
  CONSTRAINT fk_stock_correction_out FOREIGN KEY (outdelivery_id,company_id) REFERENCES outdelivery(id,company_id),
  CONSTRAINT ck_stock_correction_source CHECK (
    (inventory_id IS NOT NULL AND inventory_id <> correction_id AND indelivery_id IS NULL AND outdelivery_id IS NULL)
    OR (inventory_id IS NULL AND indelivery_id IS NOT NULL AND outdelivery_id IS NULL)
    OR (inventory_id IS NULL AND indelivery_id IS NULL AND outdelivery_id IS NOT NULL)
  )
);
