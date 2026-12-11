-- Kịch bản bảo vệ, bước 12: trả lại đúng giá trị cũ sau khi chạy sua-len-nhat-ky.sql.
-- Cột lý do của "Đánh dấu đã hoàn tiền" luôn trống, nên giá trị cũ là NULL. Chạy lại nhiều lần vẫn đúng.
BEGIN;
ALTER TABLE audit_log DISABLE TRIGGER USER;
UPDATE audit_log SET reason = NULL WHERE id = (SELECT min(id) FROM audit_log WHERE action = 'REFUND_MARKED');
ALTER TABLE audit_log ENABLE TRIGGER USER;
COMMIT;
