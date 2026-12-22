-- Ngày gia đình (đặc tả 2026-12-23-ngay-gia-dinh-design.md). Trạng thái ngày và khách tính lúc đọc, không lưu.

CREATE TABLE family_days (
    id                     BIGSERIAL PRIMARY KEY,
    title                  VARCHAR(120) NOT NULL,
    area                   VARCHAR(200) NOT NULL,
    note                   VARCHAR(2000),
    held_on                DATE         NOT NULL,
    registration_closes_at TIMESTAMPTZ  NOT NULL,
    max_guests             INT          NOT NULL CHECK (max_guests BETWEEN 1 AND 10),
    created_by             BIGINT       NOT NULL REFERENCES users (id),
    created_at             TIMESTAMPTZ  NOT NULL,
    cancelled_by           BIGINT REFERENCES users (id),
    cancelled_at           TIMESTAMPTZ,
    cancel_reason          VARCHAR(500),
    CHECK ((cancelled_at IS NULL) = (cancel_reason IS NULL))
);

CREATE TABLE family_day_buildings (
    family_day_id BIGINT NOT NULL REFERENCES family_days (id),
    building_id   BIGINT NOT NULL REFERENCES buildings (id),
    PRIMARY KEY (family_day_id, building_id)
);

CREATE TABLE family_day_slots (
    id            BIGSERIAL PRIMARY KEY,
    family_day_id BIGINT      NOT NULL REFERENCES family_days (id),
    starts_at     TIMESTAMPTZ NOT NULL,
    ends_at       TIMESTAMPTZ NOT NULL,
    capacity      INT         NOT NULL CHECK (capacity BETWEEN 1 AND 5000),
    CHECK (ends_at > starts_at)
);
CREATE INDEX ix_family_day_slots_day ON family_day_slots (family_day_id);

CREATE TABLE family_day_registrations (
    id            BIGSERIAL PRIMARY KEY,
    family_day_id BIGINT      NOT NULL REFERENCES family_days (id),
    slot_id       BIGINT      NOT NULL REFERENCES family_day_slots (id),
    student_id    BIGINT      NOT NULL REFERENCES students (id),
    created_at    TIMESTAMPTZ NOT NULL,
    cancelled_at  TIMESTAMPTZ,
    reminded_at   TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_family_day_registration_live ON family_day_registrations (family_day_id, student_id) WHERE cancelled_at IS NULL;
CREATE INDEX ix_family_day_registrations_slot ON family_day_registrations (slot_id);
CREATE INDEX ix_family_day_registrations_student ON family_day_registrations (student_id);

-- Tên, quan hệ, năm sinh thành null khi hết hạn giữ hoặc khi sinh viên được ẩn danh; dòng còn lại để đếm.
CREATE TABLE family_day_guests (
    id              BIGSERIAL PRIMARY KEY,
    registration_id BIGINT NOT NULL REFERENCES family_day_registrations (id),
    full_name       VARCHAR(100),
    relationship    VARCHAR(40),
    birth_year      INT,
    checked_in_at   TIMESTAMPTZ,
    checked_in_by   BIGINT REFERENCES users (id),
    checked_out_at  TIMESTAMPTZ,
    checked_out_by  BIGINT REFERENCES users (id),
    CHECK (checked_out_at IS NULL OR checked_in_at IS NOT NULL)
);
CREATE INDEX ix_family_day_guests_registration ON family_day_guests (registration_id);
