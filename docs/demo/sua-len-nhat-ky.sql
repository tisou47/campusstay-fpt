-- Kịch bản bảo vệ, bước 12: đóng vai người có quyền quản trị database sửa lén một dòng nhật ký.
-- Sửa cột lý do của dòng "Tải ảnh lên" đầu tiên (lát 23 bỏ cọc nên demo không còn dòng "Đánh dấu đã hoàn tiền").
-- Khôi phục bằng khoi-phuc-nhat-ky.sql.
-- Test AuditDemoSqlIT chạy đúng file này.
BEGIN;
ALTER TABLE audit_log DISABLE TRIGGER USER;
UPDATE audit_log SET reason = 'Nội dung bị sửa lén' WHERE id = (SELECT min(id) FROM audit_log WHERE action = 'PHOTO_STORE');
ALTER TABLE audit_log ENABLE TRIGGER USER;
COMMIT;
