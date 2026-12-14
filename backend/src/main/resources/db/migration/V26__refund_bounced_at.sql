-- Lát 26 dòng 82: when the bank last sent this refund back; the next bank file skips it until the student saves the account again.
ALTER TABLE refunds ADD COLUMN bounced_at TIMESTAMPTZ;
