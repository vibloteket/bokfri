-- Closing a series is independent of historical invoice-generation flags.
ALTER TABLE periodic_invoice ADD COLUMN closed BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE periodic_invoice ADD COLUMN managed BOOLEAN DEFAULT FALSE NOT NULL;
