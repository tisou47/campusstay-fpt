-- Dự báo kỳ tới (spec 2026-12-23 du-bao-ky-toi §5.5). Chỉ thêm bảng.

-- Số giường của kỳ, chụp lúc kỳ sang CLOSED: thêm hay bớt giường sau đó không đổi lịch sử.
CREATE TABLE term_beds (
    term_id      BIGINT      NOT NULL REFERENCES academic_terms (id) ON DELETE CASCADE,
    room_type_id BIGINT      NOT NULL REFERENCES room_types (id),
    gender       VARCHAR(10) NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    beds         INT         NOT NULL CHECK (beds >= 0),
    PRIMARY KEY (term_id, room_type_id, gender)
);

-- Kỳ trước khi có hệ thống, quản lý nhập tay số tổng hợp. Kỳ đã có trong academic_terms thì không nhập ở đây.
CREATE TABLE past_terms (
    id           BIGSERIAL PRIMARY KEY,
    season       VARCHAR(10)  NOT NULL CHECK (season IN ('SPRING', 'SUMMER', 'FALL')),
    year         INT          NOT NULL CHECK (year BETWEEN 2000 AND 2100),
    late_percent NUMERIC(4, 1) CHECK (late_percent BETWEEN 0 AND 100),
    source       VARCHAR(200) NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by   BIGINT,
    UNIQUE (season, year)
);

-- renewals NULL = không rõ, khác 0.
CREATE TABLE past_term_rooms (
    past_term_id BIGINT      NOT NULL REFERENCES past_terms (id) ON DELETE CASCADE,
    room_type_id BIGINT      NOT NULL REFERENCES room_types (id),
    gender       VARCHAR(10) NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    beds         INT         NOT NULL CHECK (beds >= 0),
    residents    INT         NOT NULL CHECK (residents >= 0),
    renewals     INT CHECK (renewals BETWEEN 0 AND residents),
    PRIMARY KEY (past_term_id, room_type_id, gender)
);
