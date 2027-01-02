ALTER TABLE company ADD COLUMN legal_form VARCHAR(255);
ALTER TABLE company ADD COLUMN declaration_type VARCHAR(255);
ALTER TABLE company ADD COLUMN recommended_declaration BOOLEAN DEFAULT FALSE NOT NULL;
CREATE TABLE company_sru_choice (
  company_id BIGINT NOT NULL REFERENCES company(id) ON DELETE CASCADE,
  choice_key VARCHAR(1024) NOT NULL,
  choice_value VARCHAR(4096),
  PRIMARY KEY (company_id, choice_key)
);
