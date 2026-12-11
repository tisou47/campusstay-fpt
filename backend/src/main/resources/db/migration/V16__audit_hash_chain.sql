-- Lát 15: nhật ký kiểm toán chống sửa (đặc tả mục 3). Chuỗi băm, chặn sửa/xóa, kết quả kiểm tra.

ALTER TABLE audit_log ADD COLUMN prev_hash CHAR(64), ADD COLUMN hash CHAR(64);

-- Nơi duy nhất tính băm: ghi, kiểm tra và đưa dòng cũ vào chuỗi đều gọi hàm này.
-- Thời điểm đổi ra micro giây vì chữ của timestamptz phụ thuộc múi giờ của phiên kết nối.
-- Không ép sang bigint: dòng bị sửa thành 'infinity' sẽ làm cả lần kiểm tra lỗi, nên không báo được gì.
CREATE FUNCTION audit_log_hash(p_id BIGINT, p_at TIMESTAMPTZ, p_actor BIGINT, p_roles TEXT, p_action TEXT, p_type TEXT,
                               p_target TEXT, p_before JSONB, p_after JSONB, p_reason TEXT, p_prev TEXT)
    RETURNS TEXT LANGUAGE sql STABLE AS $$
    SELECT encode(sha256(convert_to(
        jsonb_build_array(p_id, extract(epoch FROM p_at) * 1000000, p_actor, p_roles, p_action, p_type, p_target,
                          p_before, p_after, p_reason)::text || p_prev, 'UTF8')), 'hex')
$$;

-- Dòng có trước V16: vào chuỗi theo thứ tự id; chỉ được bảo vệ kể từ lúc chạy V16.
DO $$
DECLARE
    r    audit_log%ROWTYPE;
    prev TEXT := repeat('0', 64);
    h    TEXT;
BEGIN
    FOR r IN SELECT * FROM audit_log ORDER BY id LOOP
        h := audit_log_hash(r.id, r.occurred_at, r.actor_id, r.actor_roles, r.action, r.target_type, r.target_id,
                            r.before_state, r.after_state, r.reason, prev);
        UPDATE audit_log SET prev_hash = prev, hash = h WHERE id = r.id;
        prev := h;
    END LOOP;
END $$;

ALTER TABLE audit_log ALTER COLUMN prev_hash SET NOT NULL, ALTER COLUMN hash SET NOT NULL, ADD UNIQUE (hash);

CREATE FUNCTION audit_log_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Nhật ký kiểm toán chỉ được thêm, không được sửa hoặc xóa';
END $$;

CREATE TRIGGER audit_log_no_change BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION audit_log_append_only();
-- TRUNCATE không kích hoạt trigger theo dòng.
CREATE TRIGGER audit_log_no_truncate BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION audit_log_append_only();

-- Kết quả kiểm tra toàn vẹn (đặc tả 5.2). Lần đạt gần nhất là mốc để phát hiện việc xóa các dòng cuối.
CREATE TABLE audit_checks (
    id              BIGSERIAL PRIMARY KEY,
    checked_at      TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    checked_by      BIGINT,
    row_count       BIGINT      NOT NULL,
    last_id         BIGINT,
    last_hash       CHAR(64),
    photo_count     BIGINT      NOT NULL,
    old_photo_count BIGINT      NOT NULL,
    passed          BOOLEAN     NOT NULL,
    broken_id       BIGINT,
    error_kind      VARCHAR(10) CHECK (error_kind IN ('CONTENT', 'LINK', 'TAIL', 'PHOTO')),
    bad_photos      JSONB       NOT NULL DEFAULT '[]'
);
