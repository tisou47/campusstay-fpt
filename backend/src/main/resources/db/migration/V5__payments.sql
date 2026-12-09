-- Lát 4: hóa đơn nhiều dòng, tiền cọc, giao dịch nhận tiền (VietQR + webhook).

-- code = 'CS' + 8 chữ số theo id, đồng thời là nội dung chuyển khoản.
-- amount, paid_amount: VND. paid_amount = tổng tiền đã nhận về hóa đơn (kể cả phần phải hoàn).
-- due_at, paid_at, created_at: giờ nghiệp vụ (Clock).
CREATE TABLE invoices (
    id             BIGSERIAL PRIMARY KEY,
    code           VARCHAR(12)    GENERATED ALWAYS AS ('CS' || lpad(id::text, 8, '0')) STORED UNIQUE,
    student_id     BIGINT         NOT NULL REFERENCES students (id),
    term_id        BIGINT         NOT NULL REFERENCES academic_terms (id),
    application_id BIGINT REFERENCES room_applications (id),
    kind           VARCHAR(12)    NOT NULL CHECK (kind IN ('REGISTRATION', 'UTILITY', 'DAMAGE', 'ROOM_DIFF')),
    amount         NUMERIC(12, 0) NOT NULL CHECK (amount >= 0),
    paid_amount    NUMERIC(12, 0) NOT NULL DEFAULT 0,
    status         VARCHAR(16)    NOT NULL CHECK (status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')),
    due_at         TIMESTAMPTZ,
    paid_at        TIMESTAMPTZ,
    created_at     TIMESTAMPTZ    NOT NULL
);
CREATE INDEX ix_invoices_student ON invoices (student_id);
CREATE INDEX ix_invoices_term_status ON invoices (term_id, status);
CREATE UNIQUE INDEX ux_invoices_application ON invoices (application_id) WHERE kind = 'REGISTRATION';

CREATE TABLE invoice_lines (
    id          BIGSERIAL PRIMARY KEY,
    invoice_id  BIGINT         NOT NULL REFERENCES invoices (id),
    line_type   VARCHAR(10)    NOT NULL CHECK (line_type IN ('ROOM_FEE', 'DEPOSIT')),
    description TEXT           NOT NULL,
    amount      NUMERIC(12, 0) NOT NULL CHECK (amount >= 0)
);
CREATE INDEX ix_invoice_lines_invoice ON invoice_lines (invoice_id);

-- invoice_id để trống được: cọc có sẵn từ trước khi có hệ thống (dữ liệu nhập / demo).
CREATE TABLE deposits (
    id         BIGSERIAL PRIMARY KEY,
    student_id BIGINT         NOT NULL REFERENCES students (id),
    invoice_id BIGINT REFERENCES invoices (id),
    amount     NUMERIC(12, 0) NOT NULL,
    status     VARCHAR(10)    NOT NULL CHECK (status IN ('HELD', 'SETTLED')),
    created_at TIMESTAMPTZ    NOT NULL,
    settled_at TIMESTAMPTZ
);
-- Mỗi sinh viên chỉ một khoản cọc đang giữ.
CREATE UNIQUE INDEX ux_deposits_held ON deposits (student_id) WHERE status = 'HELD';

-- Mỗi lần tiền vào (webhook, giả lập). UNIQUE (gateway, gateway_tx_id) chống xử lý trùng.
CREATE TABLE payment_transactions (
    id            BIGSERIAL PRIMARY KEY,
    gateway       VARCHAR(20)    NOT NULL,
    gateway_tx_id VARCHAR(100)   NOT NULL,
    amount        NUMERIC(12, 0) NOT NULL CHECK (amount > 0),
    content       TEXT           NOT NULL,
    received_at   TIMESTAMPTZ    NOT NULL,
    invoice_id    BIGINT REFERENCES invoices (id),
    result        VARCHAR(10)    NOT NULL CHECK (result IN ('MATCHED', 'UNDERPAID', 'OVERPAID', 'LATE', 'UNMATCHED')),
    note          TEXT,
    refund_due    NUMERIC(12, 0) NOT NULL DEFAULT 0,
    refunded_at   TIMESTAMPTZ,
    refund_note   TEXT,
    refunded_by   BIGINT,
    matched_by    BIGINT,
    matched_at    TIMESTAMPTZ,
    raw           JSONB,
    created_at    TIMESTAMPTZ    NOT NULL,
    UNIQUE (gateway, gateway_tx_id)
);
CREATE INDEX ix_payment_transactions_invoice ON payment_transactions (invoice_id);
CREATE INDEX ix_payment_transactions_refund ON payment_transactions (refund_due) WHERE refund_due > 0 AND refunded_at IS NULL;

-- Ghi chú hệ thống trên đơn, ví dụ "Giường cũ không còn dùng được lúc thanh toán".
ALTER TABLE room_applications ADD COLUMN note TEXT;
