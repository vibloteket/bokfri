-- Preserve nanosecond-precision modification times during legacy conversion.
ALTER TABLE voucher_template ALTER COLUMN modified_at TIMESTAMP(9) WITH TIME ZONE;
