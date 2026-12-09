-- Lát 3: đơn đăng ký (gia hạn / mới), nhóm bạn cùng phòng, booking.

CREATE TABLE roommate_groups (
    id                BIGSERIAL PRIMARY KEY,
    code              VARCHAR(6)  NOT NULL UNIQUE,
    term_id           BIGINT      NOT NULL REFERENCES academic_terms (id),
    room_type_id      BIGINT      NOT NULL REFERENCES room_types (id),
    gender            VARCHAR(10) NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    leader_student_id BIGINT      NOT NULL REFERENCES students (id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Booking cần ngay từ lát này: gia hạn đọc booking kỳ trước, tính suất đếm booking.
-- application_id để trống được (booking nhập tay / dữ liệu cũ).
CREATE TABLE bookings (
    id                  BIGSERIAL PRIMARY KEY,
    application_id      BIGINT,
    student_id          BIGINT      NOT NULL REFERENCES students (id),
    bed_space_id        BIGINT      NOT NULL REFERENCES bed_spaces (id),
    term_id             BIGINT      NOT NULL REFERENCES academic_terms (id),
    check_in_date       DATE,
    check_out_date      DATE,
    status              VARCHAR(12) NOT NULL CHECK (status IN
        ('ASSIGNED', 'CHECKED_IN', 'CHECKED_OUT', 'TRANSFERRED', 'CANCELLED', 'NO_SHOW')),
    previous_booking_id BIGINT REFERENCES bookings (id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- Chốt chặn cuối: một giường một người mỗi kỳ.
CREATE UNIQUE INDEX ux_bookings_bed_term ON bookings (bed_space_id, term_id) WHERE status IN ('ASSIGNED', 'CHECKED_IN');
CREATE INDEX ix_bookings_term_student ON bookings (term_id, student_id);
CREATE INDEX ix_bookings_student ON bookings (student_id);

-- gender: chụp từ sinh viên lúc tạo đơn; suất đếm theo cột này.
-- created_at, hold_expires_at, paid_at, cancelled_at: giờ nghiệp vụ (Clock).
CREATE TABLE room_applications (
    id                      BIGSERIAL PRIMARY KEY,
    student_id              BIGINT      NOT NULL REFERENCES students (id),
    term_id                 BIGINT      NOT NULL REFERENCES academic_terms (id),
    room_type_id            BIGINT      NOT NULL REFERENCES room_types (id),
    gender                  VARCHAR(10) NOT NULL CHECK (gender IN ('MALE', 'FEMALE')),
    type                    VARCHAR(10) NOT NULL CHECK (type IN ('RENEWAL', 'NEW')),
    renewal_bed_space_id    BIGINT REFERENCES bed_spaces (id),
    renewal_from_booking_id BIGINT REFERENCES bookings (id),
    group_id                BIGINT REFERENCES roommate_groups (id),
    group_joined_at         TIMESTAMPTZ,
    status                  VARCHAR(30) NOT NULL CHECK (status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION',
        'ALLOCATED', 'LATE_PAYMENT_HOLD', 'EXPIRED', 'CANCELLED')),
    hold_expires_at         TIMESTAMPTZ NOT NULL,
    paid_at                 TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    cancelled_by            BIGINT,
    cancel_reason           TEXT,
    created_at              TIMESTAMPTZ NOT NULL,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((type = 'RENEWAL') = (renewal_bed_space_id IS NOT NULL))
);
CREATE UNIQUE INDEX ux_applications_student_term ON room_applications (student_id, term_id)
    WHERE status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED', 'LATE_PAYMENT_HOLD');
CREATE UNIQUE INDEX ux_applications_renewal_bed ON room_applications (renewal_bed_space_id, term_id)
    WHERE status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED');
CREATE INDEX ix_applications_quota ON room_applications (term_id, room_type_id, gender, status);
CREATE INDEX ix_applications_group ON room_applications (group_id);
CREATE INDEX ix_applications_student ON room_applications (student_id);

ALTER TABLE bookings ADD CONSTRAINT fk_bookings_application FOREIGN KEY (application_id) REFERENCES room_applications (id);

-- Lần nhập mã nhóm không tồn tại (chống dò mã), giờ thật như OTP. Không có khóa ngoại: dòng được ghi
-- trong transaction riêng khi transaction chính đang khóa dòng sinh viên.
CREATE TABLE group_code_failures (
    id         BIGSERIAL PRIMARY KEY,
    student_id BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_group_code_failures_student ON group_code_failures (student_id, created_at);
