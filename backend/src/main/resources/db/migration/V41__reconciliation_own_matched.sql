-- Số khoản khớp do chính người tải sao kê ghi tay (BR-TT-19): người khác nên đối soát lại.
ALTER TABLE bank_reconciliations ADD COLUMN own_matched INT NOT NULL DEFAULT 0;
