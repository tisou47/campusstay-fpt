-- Lát 22: tài khoản nhân viên do quản trị cấp, thu hồi phiên bằng số phiên bản token.
ALTER TABLE users
    ADD COLUMN full_name                VARCHAR(100),
    ADD COLUMN token_version            INT         NOT NULL DEFAULT 0,
    ADD COLUMN password_change_required BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN temp_password_expires_at TIMESTAMPTZ,
    ADD COLUMN last_login_at            TIMESTAMPTZ;
