-- Quyết định chấm dứt ở giữa kỳ (đặc tả 2026-12-22-cham-dut-giua-ky-design.md): sinh viên phải rời trước hết ngày leave_by.
-- Trạng thái không lưu mà tính từ lượt ở; hủy thì giữ dòng lại làm lịch sử.

CREATE TABLE terminations (
    id            BIGSERIAL PRIMARY KEY,
    booking_id    BIGINT       NOT NULL REFERENCES bookings (id),
    reason        VARCHAR(20)  NOT NULL CHECK (reason IN ('DISCIPLINE', 'SCHOOL')),
    note          VARCHAR(500) NOT NULL,
    leave_by      DATE         NOT NULL,
    created_by    BIGINT       NOT NULL REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL,
    cancelled_by  BIGINT REFERENCES users (id),
    cancelled_at  TIMESTAMPTZ,
    cancel_reason VARCHAR(500)
);
-- Mỗi lượt ở có tối đa một quyết định chưa hủy.
CREATE UNIQUE INDEX ux_terminations_booking ON terminations (booking_id) WHERE cancelled_at IS NULL;
