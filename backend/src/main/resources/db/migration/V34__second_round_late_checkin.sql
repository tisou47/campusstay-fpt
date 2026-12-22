-- Đăng ký đợt 2 và nhận phòng muộn (docs/superpowers/specs/2026-12-23-dang-ky-dot-2-design.md §6.1).

ALTER TABLE academic_terms
    ADD COLUMN round2_open_at    TIMESTAMPTZ,
    ADD COLUMN round2_close_at   TIMESTAMPTZ,
    ADD COLUMN round2_move_in_on DATE,
    ADD CONSTRAINT ck_academic_terms_round2 CHECK (num_nonnulls(round2_open_at, round2_close_at, round2_move_in_on) IN (0, 3));

-- Ngày vào ở chụp lúc đăng ký đợt 2; null là đợt 1, vào ở từ ngày bắt đầu kỳ.
ALTER TABLE room_applications ADD COLUMN move_in_on DATE;

-- Hạn nhận phòng riêng (xếp phòng trễ, hoặc đã duyệt nhận muộn); null là ngày vào ở + NO_SHOW_DAYS.
ALTER TABLE bookings ADD COLUMN hold_until DATE;

CREATE TABLE late_checkin_requests (
    id            BIGSERIAL PRIMARY KEY,
    student_id    BIGINT       NOT NULL REFERENCES students (id),
    term_id       BIGINT       NOT NULL REFERENCES academic_terms (id),
    reason        VARCHAR(500) NOT NULL,
    requested_on  DATE         NOT NULL,
    status        VARCHAR(8)   NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    approved_on   DATE,
    decision_note VARCHAR(500),
    created_by    BIGINT REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL,
    decided_by    BIGINT REFERENCES users (id),
    decided_at    TIMESTAMPTZ,
    UNIQUE (student_id, term_id),
    CHECK ((approved_on IS NOT NULL) = (status = 'APPROVED'))
);
CREATE INDEX ix_late_checkin_pending ON late_checkin_requests (term_id) WHERE status = 'PENDING';
