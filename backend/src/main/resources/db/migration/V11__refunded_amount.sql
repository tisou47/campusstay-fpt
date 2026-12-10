-- Lát 11 (lỗi 26): một giao dịch có thể được hoàn nhiều lần (hoàn phần trả thừa, sau đó đơn bị hủy thì hoàn nốt).
-- refunded_amount: tổng đã hoàn, cộng dồn. Còn phải hoàn = refund_due - refunded_amount.
-- refunded_at: ngày của lần hoàn gần nhất.
ALTER TABLE payment_transactions ADD COLUMN refunded_amount NUMERIC(12, 0) NOT NULL DEFAULT 0;
UPDATE payment_transactions SET refunded_amount = refund_due WHERE refunded_at IS NOT NULL;

DROP INDEX ix_payment_transactions_refund;
CREATE INDEX ix_payment_transactions_refund ON payment_transactions (id) WHERE refund_due > refunded_amount;
