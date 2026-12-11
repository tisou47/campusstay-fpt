-- Lát 13: tự phục vụ (đặc tả docs/superpowers/specs/2026-12-11-lat-13-tu-phuc-vu.md).

-- Phần 1: trạng thái đơn mới, cả hai vẫn giữ giường (đặc tả 6.1).
ALTER TABLE bookings ALTER COLUMN status TYPE VARCHAR(20);
ALTER TABLE bookings DROP CONSTRAINT bookings_status_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_status_check CHECK (status IN
    ('ASSIGNED', 'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW', 'CHECKED_OUT', 'TRANSFERRED', 'CANCELLED', 'NO_SHOW'));
DROP INDEX ux_bookings_bed_term;
CREATE UNIQUE INDEX ux_bookings_bed_term ON bookings (bed_space_id, term_id)
    WHERE status IN ('ASSIGNED', 'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW');
ALTER TABLE bookings ADD COLUMN checkin_report_due_at TIMESTAMPTZ;
ALTER TABLE bookings ADD COLUMN review_due_at TIMESTAMPTZ;

-- Phần 2: danh mục tài sản theo phạm vi và nhóm (đặc tả 8.2, BA 9.1). Mục v1 không xóa vì biên bản cũ còn dùng mã.
ALTER TABLE inspection_items ADD COLUMN scope VARCHAR(10) NOT NULL DEFAULT 'PERSONAL'
    CHECK (scope IN ('PERSONAL', 'SHARED'));
ALTER TABLE inspection_items ADD COLUMN category VARCHAR(50) NOT NULL DEFAULT 'Khác';
UPDATE inspection_items SET active = FALSE WHERE code IN ('MATTRESS', 'CHAIR', 'FAN', 'KEY', 'LAMP');
UPDATE inspection_items SET name = 'Giường', category = 'Nội thất', scope = 'PERSONAL', sort_order = 1 WHERE code = 'BED';
UPDATE inspection_items SET name = 'Bàn học', category = 'Nội thất', scope = 'PERSONAL', sort_order = 2 WHERE code = 'DESK';
UPDATE inspection_items SET name = 'Tủ', category = 'Nội thất', scope = 'PERSONAL', sort_order = 3 WHERE code = 'WARDROBE';
UPDATE inspection_items SET name = 'Điều hòa', category = 'Thiết bị', scope = 'SHARED', sort_order = 5 WHERE code = 'AIR_CON';
INSERT INTO inspection_items (code, name, category, scope, sort_order, damage_price) VALUES
    ('WARDROBE_KEY', 'Chìa khóa tủ', 'Nội thất', 'PERSONAL', 4, 100000),
    ('CURTAIN', 'Rèm', 'Thiết bị', 'SHARED', 6, 500000),
    ('WATER_HEATER', 'Bình nóng lạnh', 'Thiết bị', 'SHARED', 7, 2500000),
    ('CEILING_LIGHT', 'Đèn trần', 'Chiếu sáng', 'SHARED', 8, 300000),
    ('WALL_LIGHT', 'Đèn tường', 'Chiếu sáng', 'SHARED', 9, 250000),
    ('FAUCET', 'Vòi nước', 'Phòng tắm', 'SHARED', 10, 300000),
    ('SHOWER', 'Vòi sen', 'Phòng tắm', 'SHARED', 11, 500000),
    ('TOILET', 'Bồn cầu', 'Phòng tắm', 'SHARED', 12, 2000000),
    ('SINK', 'Lavabo', 'Phòng tắm', 'SHARED', 13, 1000000),
    ('WALLS', 'Tường và trần', 'Hoàn thiện', 'SHARED', 14, 500000),
    ('FLOOR', 'Sàn', 'Hoàn thiện', 'SHARED', 15, 500000),
    ('DOOR', 'Cửa ra vào và khóa số', 'Hoàn thiện', 'SHARED', 16, 3000000),
    ('WINDOW', 'Cửa sổ và kính', 'Hoàn thiện', 'SHARED', 17, 800000)
ON CONFLICT (code) DO NOTHING;

-- Phần 3: nhật ký kiểm toán bản đầu (đặc tả 3.4). Giờ thật của database, không theo giờ nghiệp vụ.
-- Cột prev_hash/hash và trigger chặn sửa/xóa là việc của lát 15.
CREATE TABLE audit_log (
    id           BIGSERIAL PRIMARY KEY,
    occurred_at  TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    actor_id     BIGINT,
    actor_roles  VARCHAR(200),
    action       VARCHAR(40) NOT NULL,
    target_type  VARCHAR(20) NOT NULL,
    target_id    VARCHAR(50) NOT NULL,
    before_state JSONB,
    after_state  JSONB,
    reason       TEXT
);
CREATE INDEX ix_audit_log_target ON audit_log (target_type, target_id);

-- Phần 4: thông báo trong app (đặc tả 3.5); mỗi thông báo cũng được gửi email.
CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    student_id BIGINT       NOT NULL REFERENCES students (id),
    title      VARCHAR(200) NOT NULL,
    body       TEXT         NOT NULL,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_notifications_student ON notifications (student_id, created_at DESC);

-- Phần 5: việc của nhân viên (đặc tả 7). Lát 14 thêm loại OVERSTAY_CONTACT vào CHECK.
CREATE TABLE staff_tasks (
    id                   BIGSERIAL PRIMARY KEY,
    type                 VARCHAR(20) NOT NULL CHECK (type IN ('ROOM_CHECK', 'DOOR_CODE')),
    room_id              BIGINT      NOT NULL REFERENCES rooms (id),
    booking_id           BIGINT REFERENCES bookings (id),
    due_at               TIMESTAMPTZ NOT NULL,
    status               VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'DONE')),
    inspected_at         TIMESTAMPTZ,
    door_code_changed_at TIMESTAMPTZ,
    done_at              TIMESTAMPTZ,
    done_by              BIGINT,
    created_at           TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX ux_staff_tasks_door_code_open ON staff_tasks (room_id) WHERE type = 'DOOR_CODE' AND status = 'OPEN';
CREATE INDEX ix_staff_tasks_status_due ON staff_tasks (status, due_at);

-- Phần 6: mã cửa phòng, mã hóa AES-GCM bằng DOOR_CODE_KEY (đặc tả 3.1). Không gieo sẵn trong dữ liệu mẫu vì cần khóa.
ALTER TABLE rooms ADD COLUMN door_code_enc TEXT;
ALTER TABLE rooms ADD COLUMN door_code_updated_at TIMESTAMPTZ;
ALTER TABLE rooms ADD COLUMN door_code_updated_by BIGINT;

-- Phần 7: mã chụp dùng một lần, ảnh có băm SHA-256 do server tính lại (đặc tả 4).
CREATE TABLE capture_tokens (
    id          BIGSERIAL PRIMARY KEY,
    token       CHAR(32)    NOT NULL UNIQUE,
    student_id  BIGINT      NOT NULL REFERENCES students (id),
    booking_id  BIGINT      NOT NULL REFERENCES bookings (id),
    record_kind VARCHAR(10) NOT NULL CHECK (record_kind IN ('CHECK_IN', 'CHECK_OUT')),
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL
);
ALTER TABLE uploaded_files ADD COLUMN sha256 CHAR(64);
ALTER TABLE uploaded_files ADD COLUMN captured_at TIMESTAMPTZ;
ALTER TABLE uploaded_files ADD COLUMN capture_token_id BIGINT REFERENCES capture_tokens (id);

-- Phần 8: biên bản do ai lập (đặc tả 5.2, 5.3) và ảnh gắn theo mục {mã mục: [id ảnh]}.
ALTER TABLE inspection_records ADD COLUMN submitted_by_role VARCHAR(10) NOT NULL DEFAULT 'STAFF'
    CHECK (submitted_by_role IN ('STUDENT', 'STAFF', 'AUTO'));
ALTER TABLE inspection_records ADD COLUMN auto_accepted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE inspection_records ADD COLUMN item_photos JSONB NOT NULL DEFAULT '{}';

-- Phần 9: kết quả nhân viên kiểm tra trả phòng và bảng kê dự kiến (đặc tả 6.3); bảng quyết toán thật ghi ở
-- final_statement khi sinh viên đồng ý hoặc hết hạn (6.4). Hạn đồng ý ở bookings.review_due_at.
CREATE TABLE checkout_reviews (
    booking_id      BIGINT PRIMARY KEY REFERENCES bookings (id),
    items           JSONB         NOT NULL,
    photo_paths     TEXT[]        NOT NULL DEFAULT '{}',
    damage_amount   NUMERIC(12, 0),
    damage_reason   TEXT,
    note            TEXT,
    statement       JSONB         NOT NULL,
    final_statement JSONB,
    reviewed_by     BIGINT,
    reviewed_at     TIMESTAMPTZ   NOT NULL
);
