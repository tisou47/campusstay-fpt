-- Đối soát sao kê ngân hàng (đặc tả 2026-12-23 doi-soat-ngan-hang §4.4). Không lưu tệp; dòng khớp chỉ lưu số đếm.
CREATE TABLE bank_reconciliations (
    id          BIGSERIAL PRIMARY KEY,
    from_day    DATE         NOT NULL,
    to_day      DATE         NOT NULL CHECK (to_day >= from_day),
    file_name   VARCHAR(200) NOT NULL,
    first_day   DATE,                       -- ngày đầu và cuối thấy trong tệp; NULL khi tệp không có dòng tiền vào
    last_day    DATE,
    matched     INT          NOT NULL,
    outgoing    INT          NOT NULL,
    outside     INT          NOT NULL,
    created_by  BIGINT       NOT NULL REFERENCES users (id),
    created_at  TIMESTAMPTZ  NOT NULL
);

CREATE TABLE bank_reconciliation_items (
    id                BIGSERIAL PRIMARY KEY,
    reconciliation_id BIGINT      NOT NULL REFERENCES bank_reconciliations (id) ON DELETE CASCADE,
    kind              VARCHAR(15) NOT NULL CHECK (kind IN ('MISSING', 'NOT_IN_BANK', 'AMOUNT_DIFFERS')),
    status            VARCHAR(10) NOT NULL CHECK (status IN ('OPEN', 'RECORDED', 'CLOSED', 'REPLACED')),
    day               DATE        NOT NULL,  -- ngày trong khoảng đối soát: của sao kê, hoặc của giao dịch
    bank_day          DATE,
    bank_reference    VARCHAR(100),
    bank_amount       NUMERIC(12, 0),
    bank_content      TEXT,
    transaction_id    BIGINT REFERENCES payment_transactions (id),  -- của hệ thống; khoản ghi bù khi RECORDED
    note              VARCHAR(500),
    decided_by        BIGINT REFERENCES users (id),
    decided_at        TIMESTAMPTZ,
    CHECK ((kind = 'NOT_IN_BANK') = (bank_amount IS NULL)),
    CHECK (kind = 'MISSING' OR transaction_id IS NOT NULL),
    CHECK ((status = 'CLOSED') = (note IS NOT NULL)),
    CHECK (status NOT IN ('RECORDED', 'CLOSED') OR decided_by IS NOT NULL)
);
CREATE INDEX ix_bank_reconciliation_items_run ON bank_reconciliation_items (reconciliation_id);
CREATE INDEX ix_bank_reconciliation_items_open ON bank_reconciliation_items (day) WHERE status = 'OPEN';
