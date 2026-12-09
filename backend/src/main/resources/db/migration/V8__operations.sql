-- Lát 7: check-in/out, biên bản tài sản kèm ảnh, đổi phòng, no-show, quyết toán cọc, khoản hoàn.

-- Danh mục tài sản kiểm tra khi nhận/trả phòng. damage_price: giá bồi thường mặc định khi hỏng/mất (VND).
CREATE TABLE inspection_items (
    id           BIGSERIAL PRIMARY KEY,
    code         VARCHAR(30)    NOT NULL UNIQUE,
    name         VARCHAR(100)   NOT NULL,
    sort_order   INT            NOT NULL DEFAULT 0,
    active       BOOLEAN        NOT NULL DEFAULT TRUE,
    damage_price NUMERIC(12, 0) NOT NULL DEFAULT 0 CHECK (damage_price >= 0),
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now()
);
-- Danh mục mẫu, giá bồi thường giả lập: quản lý sửa trên màn "Danh mục tài sản".
INSERT INTO inspection_items (code, name, sort_order, damage_price) VALUES
    ('BED', 'Giường', 1, 1500000),
    ('MATTRESS', 'Nệm', 2, 800000),
    ('WARDROBE', 'Tủ', 3, 1200000),
    ('DESK', 'Bàn', 4, 600000),
    ('CHAIR', 'Ghế', 5, 300000),
    ('FAN', 'Quạt', 6, 400000),
    ('AIR_CON', 'Điều hòa', 7, 8000000),
    ('KEY', 'Chìa khóa', 8, 100000),
    ('LAMP', 'Đèn', 9, 150000);

-- Ảnh tải lên: file nằm ở app.upload-dir với tên = id (UUID), không bao giờ dùng tên người dùng gửi.
CREATE TABLE uploaded_files (
    id           UUID        PRIMARY KEY,
    content_type VARCHAR(20) NOT NULL,
    size_bytes   BIGINT      NOT NULL,
    uploaded_by  BIGINT,
    created_at   TIMESTAMPTZ NOT NULL
);

-- items: [{code, name, condition OK|DAMAGED|MISSING, note?, damagePrice}] — tên và giá chép lúc lập biên bản.
-- photo_paths: id các ảnh trong uploaded_files.
CREATE TABLE inspection_records (
    id          BIGSERIAL PRIMARY KEY,
    booking_id  BIGINT      NOT NULL REFERENCES bookings (id),
    kind        VARCHAR(10) NOT NULL CHECK (kind IN ('CHECK_IN', 'CHECK_OUT')),
    items       JSONB       NOT NULL,
    photo_paths TEXT[]      NOT NULL DEFAULT '{}',
    note        TEXT,
    created_by  BIGINT,
    created_at  TIMESTAMPTZ NOT NULL,
    UNIQUE (booking_id, kind)
);

-- Khoản hoàn không gắn với giao dịch: tiền phòng, cọc, chênh lệch giá. refunded_at: kế toán ghi nhận đã chuyển.
CREATE TABLE refunds (
    id          BIGSERIAL PRIMARY KEY,
    student_id  BIGINT         NOT NULL REFERENCES students (id),
    booking_id  BIGINT         NOT NULL REFERENCES bookings (id),
    kind        VARCHAR(10)    NOT NULL CHECK (kind IN ('ROOM_FEE', 'DEPOSIT', 'ROOM_DIFF')),
    amount      NUMERIC(12, 0) NOT NULL CHECK (amount > 0),
    reason      TEXT           NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL,
    refunded_at TIMESTAMPTZ,
    refund_ref  VARCHAR(100),
    refund_note TEXT,
    refunded_by BIGINT
);
CREATE INDEX ix_refunds_pending ON refunds (created_at) WHERE refunded_at IS NULL;
CREATE INDEX ix_refunds_student ON refunds (student_id);

-- Hóa đơn hư hỏng / chênh lệch giá gắn với booking, không gắn với đơn đăng ký.
ALTER TABLE invoices ADD COLUMN booking_id BIGINT REFERENCES bookings (id);
ALTER TABLE invoice_lines DROP CONSTRAINT invoice_lines_line_type_check;
ALTER TABLE invoice_lines ADD CONSTRAINT invoice_lines_line_type_check
    CHECK (line_type IN ('ROOM_FEE', 'DEPOSIT', 'DAMAGE', 'ROOM_DIFF'));

CREATE TABLE checkout_settlements (
    id                    BIGSERIAL PRIMARY KEY,
    booking_id            BIGINT         NOT NULL UNIQUE REFERENCES bookings (id),
    deposit_id            BIGINT REFERENCES deposits (id),
    deposit_amount        NUMERIC(12, 0) NOT NULL,
    damage_amount         NUMERIC(12, 0) NOT NULL,
    unpaid_utility_amount NUMERIC(12, 0) NOT NULL DEFAULT 0,
    room_refund_amount    NUMERIC(12, 0) NOT NULL,
    refund_amount         NUMERIC(12, 0) NOT NULL,
    damage_invoice_id     BIGINT REFERENCES invoices (id),
    note                  TEXT,
    created_at            TIMESTAMPTZ    NOT NULL
);

-- Lý do đổi phòng (ghi trên booking mới).
ALTER TABLE bookings ADD COLUMN note TEXT;
