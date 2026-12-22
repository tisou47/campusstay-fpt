-- Bảng tin (đặc tả 2026-12-22-bang-tin-design.md): mỗi tin lưu một lần, ai thấy tin nào xét lúc đọc.

CREATE TABLE announcements (
    id         BIGSERIAL PRIMARY KEY,
    category   VARCHAR(12)   NOT NULL CHECK (category IN ('REGISTRATION', 'FINANCE', 'RULES', 'OPERATIONS')),
    audience   VARCHAR(10)   NOT NULL CHECK (audience IN ('ALL', 'RESIDENTS', 'BUILDINGS')),
    title      VARCHAR(200)  NOT NULL,
    body       VARCHAR(4000) NOT NULL,
    pinned     BOOLEAN       NOT NULL DEFAULT FALSE,
    -- Ngày cuối cùng còn hiện, theo giờ Việt Nam; null = tới khi gỡ.
    expires_on DATE,
    created_by BIGINT        NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ   NOT NULL,
    removed_by BIGINT REFERENCES users (id),
    removed_at TIMESTAMPTZ
);

-- Chỉ có dòng khi audience = 'BUILDINGS'.
CREATE TABLE announcement_buildings (
    announcement_id BIGINT NOT NULL REFERENCES announcements (id),
    building_id     BIGINT NOT NULL REFERENCES buildings (id),
    PRIMARY KEY (announcement_id, building_id)
);

CREATE TABLE announcement_reads (
    announcement_id BIGINT      NOT NULL REFERENCES announcements (id),
    student_id      BIGINT      NOT NULL REFERENCES students (id) ON DELETE CASCADE,
    read_at         TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (announcement_id, student_id)
);
CREATE INDEX ix_announcement_reads_student ON announcement_reads (student_id);
