-- New journal postings carry explicit payment-to-ledger links. Older payments remain unlinked;
-- no historical relationship is inferred from voucher numbers or dates.
CREATE TABLE inpayment_journal_link (
  inpayment_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  accounting_year_id BIGINT NOT NULL,
  voucher_id BIGINT NOT NULL,
  journal_number INTEGER NOT NULL,
  period_from DATE NOT NULL,
  period_to DATE NOT NULL,
  CONSTRAINT fk_injournal_payment FOREIGN KEY(inpayment_id,company_id) REFERENCES inpayment(id,company_id),
  CONSTRAINT fk_injournal_year FOREIGN KEY(accounting_year_id,company_id) REFERENCES accounting_year(id,company_id),
  CONSTRAINT fk_injournal_voucher FOREIGN KEY(voucher_id,accounting_year_id) REFERENCES voucher(id,accounting_year_id),
  CONSTRAINT ck_injournal_dates CHECK(period_from <= period_to)
);
CREATE TABLE outpayment_journal_link (
  outpayment_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  accounting_year_id BIGINT NOT NULL,
  voucher_id BIGINT NOT NULL,
  journal_number INTEGER NOT NULL,
  period_from DATE NOT NULL,
  period_to DATE NOT NULL,
  CONSTRAINT fk_outjournal_payment FOREIGN KEY(outpayment_id,company_id) REFERENCES outpayment(id,company_id),
  CONSTRAINT fk_outjournal_year FOREIGN KEY(accounting_year_id,company_id) REFERENCES accounting_year(id,company_id),
  CONSTRAINT fk_outjournal_voucher FOREIGN KEY(voucher_id,accounting_year_id) REFERENCES voucher(id,accounting_year_id),
  CONSTRAINT ck_outjournal_dates CHECK(period_from <= period_to)
);
