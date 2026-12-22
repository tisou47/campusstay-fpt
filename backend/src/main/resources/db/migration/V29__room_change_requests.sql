-- Đơn đổi phòng (đặc tả 2026-12-22-doi-phong-design.md): MOVE xin chuyển sang giường khác, SWAP hoán đổi giường với một bạn.

CREATE TABLE room_change_requests (
    id                     BIGSERIAL PRIMARY KEY,
    kind                   VARCHAR(4)   NOT NULL CHECK (kind IN ('MOVE', 'SWAP')),
    term_id                BIGINT       NOT NULL REFERENCES academic_terms (id),
    student_id             BIGINT       NOT NULL REFERENCES students (id),
    booking_id             BIGINT       NOT NULL REFERENCES bookings (id),
    bed_space_id           BIGINT       NOT NULL REFERENCES bed_spaces (id),
    partner_student_id     BIGINT REFERENCES students (id),
    partner_booking_id     BIGINT REFERENCES bookings (id),
    partner_bed_space_id   BIGINT REFERENCES bed_spaces (id),
    wanted_room_type_id    BIGINT REFERENCES room_types (id),
    reason                 VARCHAR(500) NOT NULL,
    status                 VARCHAR(10)  NOT NULL CHECK (status IN ('INVITED', 'PENDING', 'APPROVED', 'REJECTED', 'DECLINED',
                                                                   'EXPIRED', 'CANCELLED')),
    respond_by             TIMESTAMPTZ,
    decided_by             BIGINT REFERENCES users (id),
    decided_at             TIMESTAMPTZ,
    decision_note          VARCHAR(500),
    new_booking_id         BIGINT REFERENCES bookings (id),
    partner_new_booking_id BIGINT REFERENCES bookings (id),
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    CHECK (CASE kind
               WHEN 'SWAP' THEN partner_student_id IS NOT NULL AND partner_booking_id IS NOT NULL
                   AND partner_bed_space_id IS NOT NULL AND respond_by IS NOT NULL AND wanted_room_type_id IS NULL
               ELSE partner_student_id IS NULL AND partner_booking_id IS NULL AND partner_bed_space_id IS NULL
                   AND respond_by IS NULL AND status NOT IN ('INVITED', 'DECLINED', 'EXPIRED') END),
    CHECK (partner_student_id <> student_id)
);
-- Mỗi người chỉ gửi một đơn đang mở.
CREATE UNIQUE INDEX ux_room_change_open ON room_change_requests (student_id) WHERE status IN ('INVITED', 'PENDING');
CREATE INDEX ix_room_change_status ON room_change_requests (status, id);
CREATE INDEX ix_room_change_partner ON room_change_requests (partner_student_id);
