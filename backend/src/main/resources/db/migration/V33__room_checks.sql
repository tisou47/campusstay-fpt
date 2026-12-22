-- Kiểm tra phòng định kỳ (đặc tả 2026-12-23-kiem-tra-phong-design.md): lịch → đợt → kết quả từng phòng.

-- next_on: ngày mở đợt kế tiếp; trống khi đã xong hoặc còn chờ kỳ sau. notified_on: ngày mở đã báo cho sinh viên.
CREATE TABLE check_schedules (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    building_id BIGINT       NOT NULL REFERENCES buildings (id),
    scope       VARCHAR(8)   NOT NULL CHECK (scope IN ('ALL', 'OCCUPIED', 'EMPTY')),
    repeat      VARCHAR(8)   NOT NULL CHECK (repeat IN ('ONCE', 'WEEKLY', 'MONTHLY', 'TERMLY')),
    first_on    DATE         NOT NULL,
    next_on     DATE,
    days        INT          NOT NULL CHECK (days BETWEEN 1 AND 30),
    status      VARCHAR(6)   NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'PAUSED', 'DONE')),
    notified_on DATE,
    created_by  BIGINT REFERENCES users (id),
    created_at  TIMESTAMPTZ  NOT NULL
);

CREATE TABLE check_runs (
    id           BIGSERIAL PRIMARY KEY,
    schedule_id  BIGINT      NOT NULL REFERENCES check_schedules (id),
    starts_on    DATE        NOT NULL,
    due_on       DATE        NOT NULL,
    status       VARCHAR(9)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'SUBMITTED')),
    follow_up_of BIGINT UNIQUE REFERENCES check_runs (id),
    created_at   TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    submitted_by BIGINT REFERENCES users (id)
);
-- Một lịch không có hai đợt cùng mở; đợt kiểm bù không tính.
CREATE UNIQUE INDEX ux_check_runs_open ON check_runs (schedule_id) WHERE status = 'OPEN' AND follow_up_of IS NULL;

-- items: chụp lại từng món lúc kiểm (tên, giường, tình trạng trước và sau, ghi chú, phiếu).
CREATE TABLE check_run_rooms (
    id         BIGSERIAL PRIMARY KEY,
    run_id     BIGINT      NOT NULL REFERENCES check_runs (id),
    room_id    BIGINT      NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    status     VARCHAR(11) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DONE', 'UNREACHABLE')),
    items      JSONB       NOT NULL DEFAULT '[]',
    note       VARCHAR(500),
    checked_at TIMESTAMPTZ,
    checked_by BIGINT REFERENCES users (id),
    UNIQUE (run_id, room_id)
);
CREATE INDEX ix_check_run_rooms_room ON check_run_rooms (room_id);

CREATE TABLE check_run_photos (
    run_room_id BIGINT NOT NULL REFERENCES check_run_rooms (id) ON DELETE CASCADE,
    file_id     UUID   NOT NULL UNIQUE REFERENCES uploaded_files (id),
    PRIMARY KEY (run_room_id, file_id)
);

-- Phiếu do đợt kiểm mở: không có người báo, không có lượt ở.
ALTER TABLE maintenance_requests ALTER COLUMN booking_id DROP NOT NULL;
ALTER TABLE maintenance_requests ALTER COLUMN reporter_student_id DROP NOT NULL;
ALTER TABLE maintenance_requests ADD CONSTRAINT ck_maintenance_requests_reporter
    CHECK ((booking_id IS NULL) = (reporter_student_id IS NULL));
ALTER TABLE maintenance_requests ADD COLUMN check_run_id BIGINT REFERENCES check_runs (id);

ALTER TABLE room_asset_events DROP CONSTRAINT room_asset_events_source_check;
ALTER TABLE room_asset_events ADD CONSTRAINT room_asset_events_source_check
    CHECK (source IN ('MANUAL', 'INSPECTION', 'MAINTENANCE', 'CHECK'));
