-- Lát 8: điện nước — kỳ chốt theo tháng, chỉ số công tơ từng phòng, kết quả chia, hóa đơn UTILITY.

-- month: ngày 1 của tháng. elec_price, water_price: đơn giá chụp lúc phát hành.
-- preview_hash: mã băm dữ liệu đầu vào lúc xem trước; phát hành so lại để biết dữ liệu đã đổi.
CREATE TABLE utility_periods (
    id           BIGSERIAL PRIMARY KEY,
    month        DATE           NOT NULL UNIQUE CHECK (extract(DAY FROM month) = 1),
    status       VARCHAR(10)    NOT NULL CHECK (status IN ('OPEN', 'PREVIEWED', 'ISSUED')),
    elec_price   NUMERIC(12, 0),
    water_price  NUMERIC(12, 0),
    preview_hash VARCHAR(64),
    previewed_at TIMESTAMPTZ,
    issued_at    TIMESTAMPTZ,
    issued_by    BIGINT,
    created_by   BIGINT,
    created_at   TIMESTAMPTZ    NOT NULL
);

-- Một công tơ điện và một công tơ nước mỗi phòng. prev chỉ khác curr tháng trước khi thay công tơ (meter_replaced).
CREATE TABLE meter_readings (
    id             BIGSERIAL PRIMARY KEY,
    period_id      BIGINT         NOT NULL REFERENCES utility_periods (id),
    room_id        BIGINT         NOT NULL REFERENCES rooms (id),
    elec_prev      NUMERIC(12, 2) NOT NULL CHECK (elec_prev >= 0),
    elec_curr      NUMERIC(12, 2) NOT NULL,
    water_prev     NUMERIC(12, 2) NOT NULL CHECK (water_prev >= 0),
    water_curr     NUMERIC(12, 2) NOT NULL,
    meter_replaced BOOLEAN        NOT NULL DEFAULT FALSE,
    note           TEXT,
    entered_by     BIGINT,
    entered_at     TIMESTAMPTZ    NOT NULL,
    UNIQUE (period_id, room_id),
    CHECK (elec_curr >= elec_prev AND water_curr >= water_prev)
);
CREATE INDEX ix_meter_readings_room ON meter_readings (room_id);

-- Kết quả xem trước theo phòng (thay mới mỗi lần xem trước). Đơn giá ở đây là đơn giá lúc xem trước.
CREATE TABLE utility_room_results (
    period_id    BIGINT         NOT NULL REFERENCES utility_periods (id),
    room_id      BIGINT         NOT NULL REFERENCES rooms (id),
    days         INT            NOT NULL,
    total_nights BIGINT         NOT NULL,
    elec_used    NUMERIC(12, 2) NOT NULL,
    water_used   NUMERIC(12, 2) NOT NULL,
    elec_quota   NUMERIC(12, 2) NOT NULL,
    water_quota  NUMERIC(12, 2) NOT NULL,
    elec_excess  NUMERIC(12, 2) NOT NULL,
    water_excess NUMERIC(12, 2) NOT NULL,
    elec_price   NUMERIC(12, 0) NOT NULL,
    water_price  NUMERIC(12, 0) NOT NULL,
    elec_amount  NUMERIC(12, 0) NOT NULL,
    water_amount NUMERIC(12, 0) NOT NULL,
    total        NUMERIC(12, 0) NOT NULL,
    PRIMARY KEY (period_id, room_id)
);

-- Phần của từng booking trong phòng. invoice_id điền khi phát hành.
CREATE TABLE utility_shares (
    id         BIGSERIAL PRIMARY KEY,
    period_id  BIGINT         NOT NULL REFERENCES utility_periods (id),
    room_id    BIGINT         NOT NULL REFERENCES rooms (id),
    booking_id BIGINT         NOT NULL REFERENCES bookings (id),
    student_id BIGINT         NOT NULL REFERENCES students (id),
    nights     BIGINT         NOT NULL,
    amount     NUMERIC(12, 0) NOT NULL CHECK (amount >= 0),
    invoice_id BIGINT REFERENCES invoices (id)
);
CREATE INDEX ix_utility_shares_period_room ON utility_shares (period_id, room_id);
CREATE INDEX ix_utility_shares_invoice ON utility_shares (invoice_id);

-- Mỗi sinh viên một hóa đơn điện nước mỗi tháng. note: ghi chú hệ thống, ví dụ "Trừ vào cọc khi trả phòng".
ALTER TABLE invoices ADD COLUMN utility_period_id BIGINT REFERENCES utility_periods (id);
ALTER TABLE invoices ADD COLUMN note TEXT;
CREATE UNIQUE INDEX ux_invoices_utility ON invoices (student_id, utility_period_id) WHERE kind = 'UTILITY';
ALTER TABLE invoice_lines DROP CONSTRAINT invoice_lines_line_type_check;
ALTER TABLE invoice_lines ADD CONSTRAINT invoice_lines_line_type_check
    CHECK (line_type IN ('ROOM_FEE', 'DEPOSIT', 'DAMAGE', 'ROOM_DIFF', 'UTILITY'));
