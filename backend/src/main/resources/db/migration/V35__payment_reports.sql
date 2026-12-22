-- Sinh viên báo đã chuyển khoản (docs/superpowers/specs/2026-12-23-bao-da-chuyen-khoan-design.md §5).

CREATE TABLE payment_reports (
    id             BIGSERIAL PRIMARY KEY,
    invoice_id     BIGINT         NOT NULL REFERENCES invoices (id),
    student_id     BIGINT         NOT NULL REFERENCES students (id),
    amount         NUMERIC(12, 0) NOT NULL CHECK (amount > 0),
    transferred_on DATE           NOT NULL,
    reference      VARCHAR(60),
    status         VARCHAR(8)     NOT NULL DEFAULT 'WAITING' CHECK (status IN ('WAITING', 'RECEIVED', 'REJECTED')),
    -- Hạn giữ chỗ trước khi báo; chỉ có khi lần báo này kéo dài hạn.
    previous_hold  TIMESTAMPTZ,
    reject_reason  VARCHAR(500),
    decided_by     BIGINT REFERENCES users (id),
    decided_at     TIMESTAMPTZ,
    created_at     TIMESTAMPTZ    NOT NULL,
    CHECK ((reject_reason IS NOT NULL) = (status = 'REJECTED'))
);
CREATE INDEX ix_payment_reports_invoice ON payment_reports (invoice_id);
CREATE UNIQUE INDEX ux_payment_reports_waiting ON payment_reports (invoice_id) WHERE status = 'WAITING';

-- Mã giao dịch của ngân hàng trong dữ liệu SePay: chống ghi một khoản hai lần, và gợi ý ghép.
CREATE INDEX ix_payment_transactions_reference ON payment_transactions (upper(replace(raw ->> 'referenceCode', ' ', '')));
