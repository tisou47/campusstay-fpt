-- Lát 24: điện nước theo kỳ (BA 14/12/2026). Chỉ số vẫn nhập theo tháng; tiền tính và phát hành một lần mỗi kỳ.

-- BR-DN-02: định mức cho cả phòng trong một kỳ. Hai cột theo giường mỗi tháng giữ lại làm lịch sử, code không đọc nữa.
ALTER TABLE room_types
    ADD COLUMN elec_quota_kwh_per_room_term NUMERIC(8, 2) NOT NULL DEFAULT 200 CHECK (elec_quota_kwh_per_room_term >= 0),
    ADD COLUMN water_quota_m3_per_room_term NUMERIC(8, 2) NOT NULL DEFAULT 12 CHECK (water_quota_m3_per_room_term >= 0);

-- Đợt tính điện nước của một kỳ: cộng các tháng thuộc kỳ. split_mode, đơn giá chụp lúc xem trước và phát hành.
CREATE TABLE utility_runs (
    id           BIGSERIAL PRIMARY KEY,
    term_id      BIGINT         NOT NULL UNIQUE REFERENCES academic_terms (id),
    status       VARCHAR(10)    NOT NULL CHECK (status IN ('OPEN', 'PREVIEWED', 'ISSUED')),
    split_mode   VARCHAR(10) CHECK (split_mode IN ('NIGHTS', 'EQUAL')),
    elec_price   NUMERIC(12, 0),
    water_price  NUMERIC(12, 0),
    preview_hash VARCHAR(64),
    previewed_at TIMESTAMPTZ,
    issued_at    TIMESTAMPTZ,
    issued_by    BIGINT,
    created_by   BIGINT,
    created_at   TIMESTAMPTZ    NOT NULL
);

-- Luồng xem trước, phát hành theo tháng bị xóa: tháng đang xem trước về "đang nhập", bỏ kết quả xem trước; chỉ số giữ.
DELETE FROM utility_shares sh USING utility_periods p WHERE p.id = sh.period_id AND p.status <> 'ISSUED';
DELETE FROM utility_room_results rr USING utility_periods p WHERE p.id = rr.period_id AND p.status <> 'ISSUED';
UPDATE utility_periods SET status = 'OPEN', preview_hash = NULL, previewed_at = NULL WHERE status = 'PREVIEWED';
ALTER TABLE utility_periods DROP CONSTRAINT utility_periods_status_check;
ALTER TABLE utility_periods ADD CONSTRAINT utility_periods_status_check CHECK (status IN ('OPEN', 'ISSUED'));

-- Kết quả và phần chia gắn với tháng (dòng cũ đã phát hành) hoặc với đợt tính của kỳ (mới), không cả hai.
ALTER TABLE utility_room_results DROP CONSTRAINT utility_room_results_pkey;
ALTER TABLE utility_room_results
    ADD COLUMN id BIGSERIAL PRIMARY KEY,
    ADD COLUMN run_id BIGINT REFERENCES utility_runs (id),
    ALTER COLUMN period_id DROP NOT NULL,
    ADD CONSTRAINT utility_room_results_owner CHECK ((period_id IS NULL) <> (run_id IS NULL));
CREATE UNIQUE INDEX ux_utility_room_results_period ON utility_room_results (period_id, room_id) WHERE period_id IS NOT NULL;
CREATE UNIQUE INDEX ux_utility_room_results_run ON utility_room_results (run_id, room_id) WHERE run_id IS NOT NULL;

ALTER TABLE utility_shares
    ADD COLUMN run_id BIGINT REFERENCES utility_runs (id),
    ALTER COLUMN period_id DROP NOT NULL,
    ADD CONSTRAINT utility_shares_owner CHECK ((period_id IS NULL) <> (run_id IS NULL));
CREATE INDEX ix_utility_shares_run_room ON utility_shares (run_id, room_id);

-- Mỗi sinh viên tối đa một hóa đơn điện nước mỗi đợt tính của kỳ. Hóa đơn theo tháng đã có giữ nguyên.
ALTER TABLE invoices ADD COLUMN utility_run_id BIGINT REFERENCES utility_runs (id);
CREATE UNIQUE INDEX ux_invoices_utility_run ON invoices (student_id, utility_run_id)
    WHERE kind = 'UTILITY' AND utility_run_id IS NOT NULL;

-- BR-DN-04: đơn giá FPT, chỉ khi giá đang là mặc định cũ. Giá quản lý đã tự sửa thì giữ.
UPDATE system_settings SET value = '2500', updated_at = now()
WHERE key = 'ELEC_PRICE_PER_KWH' AND value ~ '^[0-9]+(\.0+)?$' AND value::numeric = 3500;
UPDATE system_settings SET value = '10000', updated_at = now()
WHERE key = 'WATER_PRICE_PER_M3' AND value ~ '^[0-9]+(\.0+)?$' AND value::numeric = 15000;
