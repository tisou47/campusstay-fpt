-- Phiếu sửa chữa (đặc tả 2026-12-22-bao-tri-design.md): sinh viên báo hư hỏng phòng, cán bộ sửa, sinh viên xác nhận.

CREATE TABLE maintenance_requests (
    id                  BIGSERIAL PRIMARY KEY,
    room_id             BIGINT        NOT NULL REFERENCES rooms (id),
    booking_id          BIGINT        NOT NULL REFERENCES bookings (id),
    reporter_student_id BIGINT        NOT NULL REFERENCES students (id),
    category            VARCHAR(12)   NOT NULL CHECK (category IN ('ELECTRICAL', 'PLUMBING', 'FURNITURE', 'OTHER')),
    urgency             VARCHAR(6)    NOT NULL CHECK (urgency IN ('NORMAL', 'URGENT')),
    description         VARCHAR(2000) NOT NULL,
    staff_may_enter     BOOLEAN       NOT NULL,
    status              VARCHAR(12)   NOT NULL DEFAULT 'OPEN'
                        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'CANCELLED')),
    assignee_id         BIGINT REFERENCES users (id),
    cancel_reason       TEXT,
    created_at          TIMESTAMPTZ   NOT NULL,
    resolved_at         TIMESTAMPTZ,
    confirm_by          TIMESTAMPTZ,
    closed_at           TIMESTAMPTZ
);
CREATE INDEX ix_maintenance_requests_status_room ON maintenance_requests (status, room_id);
CREATE INDEX ix_maintenance_requests_reporter ON maintenance_requests (reporter_student_id);

-- Một ảnh chỉ thuộc một phiếu.
CREATE TABLE maintenance_request_photos (
    request_id BIGINT NOT NULL REFERENCES maintenance_requests (id) ON DELETE CASCADE,
    file_id    UUID   NOT NULL UNIQUE REFERENCES uploaded_files (id),
    PRIMARY KEY (request_id, file_id)
);

CREATE TABLE maintenance_request_events (
    id         BIGSERIAL PRIMARY KEY,
    request_id BIGINT      NOT NULL REFERENCES maintenance_requests (id) ON DELETE CASCADE,
    at         TIMESTAMPTZ NOT NULL,
    actor_id   BIGINT REFERENCES users (id),
    kind       VARCHAR(12) NOT NULL CHECK (kind IN ('CREATED', 'TAKEN', 'ASSIGNED', 'NOTE', 'RESOLVED', 'CONFIRMED',
                                                    'REOPENED', 'CANCELLED', 'AUTO_CLOSED')),
    note       TEXT
);
CREATE INDEX ix_maintenance_request_events_request ON maintenance_request_events (request_id, id);

-- Ảnh phiếu sửa chữa chụp trong app, như biên bản nhận/trả phòng. 'MAINTENANCE' dài 11 ký tự.
ALTER TABLE capture_tokens ALTER COLUMN record_kind TYPE VARCHAR(12);
ALTER TABLE capture_tokens DROP CONSTRAINT capture_tokens_record_kind_check;
ALTER TABLE capture_tokens ADD CONSTRAINT capture_tokens_record_kind_check
    CHECK (record_kind IN ('CHECK_IN', 'CHECK_OUT', 'MAINTENANCE'));
