-- Lát 9: bảng điều khiển & hoàn thiện demo.

-- Dữ liệu demo đặt sẵn giờ nghiệp vụ tại một mốc cố định (có thể trước giờ thật), nên độ lệch được phép âm.
-- Tua giờ trong demo vẫn chỉ tiến (DemoClockService).
ALTER TABLE demo_clock DROP CONSTRAINT demo_clock_offset_seconds_check;

-- Tổng quan: tiền thu theo ngày nhận tiền, công nợ theo hóa đơn còn mở.
CREATE INDEX ix_payment_transactions_received ON payment_transactions (received_at) WHERE invoice_id IS NOT NULL;
CREATE INDEX ix_invoices_open ON invoices (student_id) WHERE status IN ('UNPAID', 'PARTIALLY_PAID');
