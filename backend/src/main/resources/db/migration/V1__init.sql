-- Tài khoản đăng nhập (nhân viên và sinh viên). FK student_id thêm ở lát 2 khi có bảng students.
CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100),
    student_id    BIGINT UNIQUE,
    roles         TEXT[]       NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
