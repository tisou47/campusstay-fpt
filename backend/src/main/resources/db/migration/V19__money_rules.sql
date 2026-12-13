-- Lát 23: lý do rời trước hạn quyết định tỷ lệ hoàn tiền phòng; lần gửi lại bảng kê có cột riêng (BA 14/12/2026).
ALTER TABLE checkout_reviews
    ADD COLUMN leave_reason VARCHAR(12),
    ADD COLUMN resent_at    TIMESTAMPTZ;

ALTER TABLE checkout_settlements
    ADD COLUMN leave_reason VARCHAR(12);

-- Nghĩa đã đổi (một tỷ lệ cho mọi lý do), nên bỏ giá trị đang đặt; ba khóa mới nhận mặc định lúc khởi động.
DELETE FROM system_settings WHERE key = 'REFUND_PERCENT_LEAVE';
-- BR-TT-03: KTX bỏ thu cọc.
DELETE FROM system_settings WHERE key = 'DEPOSIT_AMOUNT';
-- BR-BT-06: ngày nhắc nợ gần nhất cho sinh viên đã rời; nhắc lại sau 30 ngày.
ALTER TABLE students ADD COLUMN debt_reminded_on DATE;
-- Lỗi 60 (BR-HOAN-09): lúc khoản hoàn ra file chuyển tiền; số tài khoản khóa tới khi ghi "Đã hoàn".
ALTER TABLE refunds ADD COLUMN exported_at TIMESTAMPTZ;
