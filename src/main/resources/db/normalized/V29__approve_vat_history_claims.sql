-- A claim is not approved by its presence. No existing records are approved by migration.
CREATE TABLE vat_history_approval (
  evidence_id BIGINT PRIMARY KEY REFERENCES vat_history_evidence(id) ON DELETE CASCADE,
  approved_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
  approved_by VARCHAR(255) NOT NULL,
  evidence_fingerprint CHAR(64) NOT NULL,
  CONSTRAINT ck_vat_approval_actor CHECK (CHAR_LENGTH(TRIM(approved_by)) > 0)
);
