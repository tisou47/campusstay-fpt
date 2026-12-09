-- Lát 2: hồ sơ sinh viên, mã OTP đăng nhập, câu hỏi khảo sát thói quen.

CREATE TABLE students (
    id                   BIGSERIAL PRIMARY KEY,
    student_code         VARCHAR(20)  NOT NULL UNIQUE,
    email                VARCHAR(255) NOT NULL,
    full_name            VARCHAR(100) NOT NULL,
    gender               VARCHAR(10)  NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    cohort               VARCHAR(10)  NOT NULL,
    major                VARCHAR(10)  NOT NULL,
    academic_status      VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (academic_status IN ('ACTIVE', 'RESERVED', 'DROPPED')),
    -- Câu trả lời khảo sát {"MÃ_CÂU": 1..5}; null = chưa làm.
    lifestyle            JSONB,
    lifestyle_updated_at TIMESTAMPTZ,
    imported_at          TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by           BIGINT
);
CREATE INDEX ix_students_cohort_major ON students (cohort, major);

ALTER TABLE users ADD CONSTRAINT fk_users_student FOREIGN KEY (student_id) REFERENCES students (id);

-- Chỉ lưu hash của mã. Giờ thật (không phải giờ nghiệp vụ).
CREATE TABLE otp_codes (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code_hash  VARCHAR(100) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    attempts   INT         NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_otp_codes_user_created ON otp_codes (user_id, created_at);

CREATE TABLE survey_questions (
    id         BIGSERIAL PRIMARY KEY,
    code       VARCHAR(30)  NOT NULL UNIQUE,
    text       VARCHAR(255) NOT NULL,
    low_label  VARCHAR(100) NOT NULL,
    high_label VARCHAR(100) NOT NULL,
    weight     INT          NOT NULL DEFAULT 1 CHECK (weight BETWEEN 1 AND 5),
    sort_order INT          NOT NULL DEFAULT 0,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by BIGINT
);

-- 6 câu mặc định (BA duyệt dùng tạm); quản lý sửa/xóa trên giao diện.
INSERT INTO survey_questions (code, text, low_label, high_label, weight, sort_order) VALUES
    ('SLEEP_TIME', 'Bạn thường đi ngủ lúc nào?', 'Trước 22h', 'Sau 1h sáng', 1, 10),
    ('WAKE_TIME', 'Bạn thường thức dậy lúc nào?', 'Trước 6h', 'Sau 9h', 1, 20),
    ('CLEANLINESS', 'Mức độ gọn gàng của bạn?', 'Rất bừa bộn', 'Rất ngăn nắp', 1, 30),
    ('NOISE', 'Bạn chịu được tiếng ồn trong phòng tới đâu?', 'Cần yên tĩnh tuyệt đối', 'Không để ý', 1, 40),
    ('GUESTS', 'Bạn có hay mời bạn bè tới phòng?', 'Không bao giờ', 'Rất thường xuyên', 1, 50),
    ('STUDY_IN_ROOM', 'Bạn học bài ở phòng nhiều không?', 'Hầu như không', 'Gần như mỗi tối', 1, 60);
