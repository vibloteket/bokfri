CREATE TABLE vat_settlement_posting (
  accounting_year_id BIGINT NOT NULL,
  voucher_id BIGINT PRIMARY KEY,
  period_first DATE NOT NULL,
  period_last DATE NOT NULL,
  posted_at TIMESTAMP WITH TIME ZONE NOT NULL,
  posted_by VARCHAR(255) NOT NULL,
  FOREIGN KEY (voucher_id, accounting_year_id) REFERENCES voucher(id, accounting_year_id),
  UNIQUE (accounting_year_id, period_first, period_last),
  CHECK (period_first <= period_last)
);
