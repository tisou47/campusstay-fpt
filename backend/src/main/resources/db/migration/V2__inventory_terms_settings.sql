-- Lát 1: không gian (tòa, loại phòng, phòng, giường), kỳ học, giá theo kỳ, cấu hình hệ thống.

CREATE TABLE buildings (
    id         BIGSERIAL PRIMARY KEY,
    code       VARCHAR(30)  NOT NULL UNIQUE,
    name       VARCHAR(100) NOT NULL,
    note       TEXT,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by BIGINT
);

CREATE TABLE room_types (
    id                           BIGSERIAL PRIMARY KEY,
    code                         VARCHAR(30)  NOT NULL UNIQUE,
    name                         VARCHAR(100) NOT NULL,
    capacity                     INT          NOT NULL CHECK (capacity BETWEEN 1 AND 20),
    has_air_conditioner          BOOLEAN      NOT NULL DEFAULT FALSE,
    description                  TEXT,
    elec_quota_kwh_per_bed_month NUMERIC(8, 2) NOT NULL DEFAULT 0 CHECK (elec_quota_kwh_per_bed_month >= 0),
    water_quota_m3_per_bed_month NUMERIC(8, 2) NOT NULL DEFAULT 0 CHECK (water_quota_m3_per_bed_month >= 0),
    active                       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at                   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_by                   BIGINT
);

CREATE TABLE rooms (
    id           BIGSERIAL PRIMARY KEY,
    building_id  BIGINT      NOT NULL REFERENCES buildings (id),
    room_type_id BIGINT      NOT NULL REFERENCES room_types (id),
    floor        INT         NOT NULL CHECK (floor BETWEEN 0 AND 50),
    room_number  VARCHAR(20) NOT NULL,
    gender       VARCHAR(10) NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    status       VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    note         TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by   BIGINT,
    UNIQUE (building_id, room_number)
);
CREATE INDEX ix_rooms_room_type ON rooms (room_type_id);

-- Chỉ trạng thái vật lý; "có người ở" suy ra từ bookings (lát 3).
CREATE TABLE bed_spaces (
    id         BIGSERIAL PRIMARY KEY,
    room_id    BIGINT      NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    label      VARCHAR(10) NOT NULL,
    status     VARCHAR(12) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'MAINTENANCE', 'STAFF_ONLY')),
    note       TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by BIGINT,
    UNIQUE (room_id, label)
);

CREATE TABLE academic_terms (
    id                    BIGSERIAL PRIMARY KEY,
    season                VARCHAR(10) NOT NULL CHECK (season IN ('SPRING', 'SUMMER', 'FALL')),
    year                  INT         NOT NULL CHECK (year BETWEEN 2020 AND 2100),
    code                  VARCHAR(20) NOT NULL UNIQUE,
    name                  VARCHAR(50) NOT NULL,
    start_date            DATE        NOT NULL,
    end_date              DATE        NOT NULL,
    renewal_open_at       TIMESTAMPTZ,
    renewal_close_at      TIMESTAMPTZ,
    registration_open_at  TIMESTAMPTZ,
    registration_close_at TIMESTAMPTZ,
    status                VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'OPEN', 'ACTIVE', 'CLOSED')),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by            BIGINT,
    UNIQUE (season, year)
);

CREATE TABLE term_room_prices (
    term_id      BIGINT         NOT NULL REFERENCES academic_terms (id) ON DELETE CASCADE,
    room_type_id BIGINT         NOT NULL REFERENCES room_types (id),
    price        NUMERIC(12, 0) NOT NULL CHECK (price >= 0),
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_by   BIGINT,
    PRIMARY KEY (term_id, room_type_id)
);
CREATE INDEX ix_term_room_prices_room_type ON term_room_prices (room_type_id);

-- Khóa khai báo trong code (SettingKey); bảng chỉ giữ giá trị hiện hành.
CREATE TABLE system_settings (
    key         VARCHAR(50) PRIMARY KEY,
    value       TEXT        NOT NULL,
    value_type  VARCHAR(10) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by  BIGINT
);
