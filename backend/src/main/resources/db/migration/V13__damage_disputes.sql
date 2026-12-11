-- Lát 14a: bồi thường dùng chung và khiếu nại (đặc tả docs/superpowers/specs/2026-12-11-lat-14-boi-thuong-qua-han-hoan-coc.md).

-- Mỗi khoản bồi thường (cá nhân hoặc dùng chung) lập lúc nhân viên xác nhận kiểm tra trả phòng của booking_id (3.4).
CREATE TABLE damage_charges (
    id              BIGSERIAL PRIMARY KEY,
    booking_id      BIGINT        NOT NULL REFERENCES bookings (id),
    room_id         BIGINT        NOT NULL REFERENCES rooms (id),
    item_code       VARCHAR(50)   NOT NULL,
    item_name       VARCHAR(200)  NOT NULL,
    scope           VARCHAR(10)   NOT NULL CHECK (scope IN ('PERSONAL', 'SHARED')),
    total_amount    NUMERIC(12, 0) NOT NULL,
    status          VARCHAR(10)   NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'DISPUTED', 'DECIDED', 'ISSUED', 'WAIVED')),
    decision_reason TEXT,
    decided_by      BIGINT,
    decided_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_damage_charges_room_item ON damage_charges (room_id, item_code);
CREATE INDEX ix_damage_charges_booking ON damage_charges (booking_id);

-- Phần của từng người; invoice_id khi đã thành hóa đơn DAMAGE.
CREATE TABLE damage_charge_shares (
    id         BIGSERIAL PRIMARY KEY,
    charge_id  BIGINT         NOT NULL REFERENCES damage_charges (id),
    student_id BIGINT         NOT NULL REFERENCES students (id),
    booking_id BIGINT         NOT NULL REFERENCES bookings (id),
    amount     NUMERIC(12, 0) NOT NULL CHECK (amount >= 0),
    invoice_id BIGINT REFERENCES invoices (id),
    UNIQUE (charge_id, booking_id)
);

-- Khiếu nại: một dòng cho mỗi (đơn trả phòng, người khiếu nại), vì bạn cùng phòng cũng khiếu nại được (8.1 A).
CREATE TABLE settlement_disputes (
    id                BIGSERIAL PRIMARY KEY,
    review_booking_id BIGINT      NOT NULL REFERENCES bookings (id),
    booking_id        BIGINT      NOT NULL REFERENCES bookings (id),
    student_id        BIGINT      NOT NULL REFERENCES students (id),
    reason            TEXT        NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    decided_at        TIMESTAMPTZ,
    UNIQUE (review_booking_id, booking_id)
);

-- Giờ khiếu nại đầu tiên: SettlementDueJob bỏ qua đơn có cột này.
ALTER TABLE checkout_reviews ADD COLUMN disputed_at TIMESTAMPTZ;

ALTER TABLE staff_tasks DROP CONSTRAINT staff_tasks_type_check;
ALTER TABLE staff_tasks ADD CONSTRAINT staff_tasks_type_check CHECK (type IN ('ROOM_CHECK', 'DOOR_CODE', 'DISPUTE'));
CREATE UNIQUE INDEX ux_staff_tasks_dispute_open ON staff_tasks (booking_id) WHERE type = 'DISPUTE' AND status = 'OPEN';

-- Bảng kê gửi trước lát 14 không có dòng damage_charges: quyết toán chúng theo quy tắc v1 (giá cả mục).
-- Dòng cũ nhận TRUE, dòng mới FALSE.
ALTER TABLE checkout_reviews ADD COLUMN legacy_damage BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE checkout_reviews ALTER COLUMN legacy_damage SET DEFAULT FALSE;
