-- Nhân viên theo khu, lịch trực (spec 2026-12-23 nhan-vien-theo-khu §6, kế hoạch quyết định 1).

-- Ai phụ trách tòa nào. Tòa bị xóa thì bỏ luôn; tài khoản không bao giờ bị xóa, chỉ bị khóa.
CREATE TABLE staff_buildings (
    user_id     BIGINT NOT NULL REFERENCES users (id),
    building_id BIGINT NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, building_id)
);
CREATE INDEX ix_staff_buildings_building ON staff_buildings (building_id);

-- Một lịch tuần. Mẫu (is_template) có hiệu lực từ week_start tới khi có mẫu mới hơn; dòng không phải mẫu là tuần sửa riêng.
CREATE TABLE staff_schedules (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT  NOT NULL REFERENCES users (id),
    week_start  DATE    NOT NULL CHECK (EXTRACT(ISODOW FROM week_start) = 1),
    is_template BOOLEAN NOT NULL,
    UNIQUE (user_id, week_start, is_template)
);

-- Thứ 1 = Thứ Hai … 7 = Chủ nhật, giờ Việt Nam; giờ kết thúc nhỏ hơn giờ bắt đầu là ca qua nửa đêm.
CREATE TABLE staff_shifts (
    id          BIGSERIAL PRIMARY KEY,
    schedule_id BIGINT   NOT NULL REFERENCES staff_schedules (id) ON DELETE CASCADE,
    weekday     SMALLINT NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    starts_at   TIME     NOT NULL,
    ends_at     TIME     NOT NULL,
    CHECK (starts_at <> ends_at)
);
CREATE INDEX ix_staff_shifts_schedule ON staff_shifts (schedule_id);

-- Tự giao theo ca trực và trả về hàng chờ. 'AUTO_ASSIGNED' dài 13 ký tự.
ALTER TABLE maintenance_request_events ALTER COLUMN kind TYPE VARCHAR(20);
ALTER TABLE maintenance_request_events DROP CONSTRAINT maintenance_request_events_kind_check;
ALTER TABLE maintenance_request_events ADD CONSTRAINT maintenance_request_events_kind_check
    CHECK (kind IN ('CREATED', 'TAKEN', 'ASSIGNED', 'NOTE', 'RESOLVED', 'CONFIRMED', 'REOPENED', 'CANCELLED', 'AUTO_CLOSED',
                    'AUTO_ASSIGNED', 'RELEASED'));
