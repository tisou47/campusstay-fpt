-- Lát 14b: ở quá hạn và hoàn cọc (đặc tả docs/superpowers/specs/2026-12-11-lat-14-boi-thuong-qua-han-hoan-coc.md mục 5–6).

-- Phần 1: đơn quá hạn trả phòng vẫn giữ giường (đặc tả 5.1).
ALTER TABLE bookings DROP CONSTRAINT bookings_status_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_status_check CHECK (status IN
    ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW', 'CHECKED_OUT', 'TRANSFERRED', 'CANCELLED',
     'NO_SHOW'));
DROP INDEX ux_bookings_bed_term;
CREATE UNIQUE INDEX ux_bookings_bed_term ON bookings (bed_space_id, term_id)
    WHERE status IN ('ASSIGNED', 'CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW');
-- Ngày (giờ Việt Nam) đã nhắc gần nhất: tối đa một lần mỗi ngày.
ALTER TABLE bookings ADD COLUMN overstay_reminded_on DATE;

ALTER TABLE staff_tasks DROP CONSTRAINT staff_tasks_type_check;
ALTER TABLE staff_tasks ADD CONSTRAINT staff_tasks_type_check
    CHECK (type IN ('ROOM_CHECK', 'DOOR_CODE', 'DISPUTE', 'OVERSTAY_CONTACT'));
CREATE UNIQUE INDEX ux_staff_tasks_overstay_open ON staff_tasks (booking_id) WHERE type = 'OVERSTAY_CONTACT' AND status = 'OPEN';

-- Phần 2: tiền quá hạn có loại hóa đơn riêng (đặc tả 5.3).
ALTER TABLE invoices DROP CONSTRAINT invoices_kind_check;
ALTER TABLE invoices ADD CONSTRAINT invoices_kind_check
    CHECK (kind IN ('REGISTRATION', 'UTILITY', 'DAMAGE', 'ROOM_DIFF', 'OVERSTAY'));

-- Tiền quá hạn quản lý quyết định khi khiếu nại (quyết định 11 của kế hoạch): NULL = tính theo công thức.
ALTER TABLE checkout_reviews ADD COLUMN overstay_override NUMERIC(12, 0) CHECK (overstay_override >= 0);
ALTER TABLE checkout_reviews ADD COLUMN overstay_reason TEXT;
ALTER TABLE invoice_lines DROP CONSTRAINT invoice_lines_line_type_check;
ALTER TABLE invoice_lines ADD CONSTRAINT invoice_lines_line_type_check
    CHECK (line_type IN ('ROOM_FEE', 'DEPOSIT', 'DAMAGE', 'ROOM_DIFF', 'UTILITY', 'OVERSTAY'));

-- Slice 14 spec 6.1: where the accountant sends a student's refunds.
CREATE TABLE refund_accounts (
    student_id  BIGINT       PRIMARY KEY REFERENCES students (id),
    bank_bin    CHAR(6)      NOT NULL,
    account_no  VARCHAR(20)  NOT NULL,
    holder_name VARCHAR(100) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL
);
