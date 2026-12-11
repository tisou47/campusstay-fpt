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
