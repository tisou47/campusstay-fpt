-- Lát 18: điện thoại nhận thông báo đẩy (FCM). Một máy chỉ thuộc sinh viên đăng nhập sau cùng, nên token là khóa chính.
CREATE TABLE device_tokens (
    token      VARCHAR(1000) PRIMARY KEY,
    student_id BIGINT      NOT NULL REFERENCES students (id) ON DELETE CASCADE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_device_tokens_student ON device_tokens (student_id);
