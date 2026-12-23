-- Bỏ vai trò kế toán: quản lý KTX nhận toàn bộ việc này. Tài khoản cũ thành quản lý (không trùng vai trò) và phải đăng
-- nhập lại, vì phiên cũ còn mang vai trò đã bỏ. Nhật ký cũ giữ nguyên chữ ACCOUNTANT: sửa là hỏng chuỗi băm.
DO $$
DECLARE
    u        users%ROWTYPE;
    v_id     BIGINT;
    v_at     TIMESTAMPTZ;
    v_prev   TEXT;
    v_roles  TEXT[];
    v_before JSONB;
    v_after  JSONB;
BEGIN
    FOR u IN SELECT * FROM users WHERE 'ACCOUNTANT' = ANY(roles) ORDER BY id FOR UPDATE LOOP
        SELECT array_agg(DISTINCT r ORDER BY r) INTO v_roles FROM unnest(array_replace(u.roles, 'ACCOUNTANT', 'DORM_MANAGER')) AS r;
        UPDATE users SET roles = v_roles, token_version = token_version + 1 WHERE id = u.id;

        v_id := nextval(pg_get_serial_sequence('audit_log', 'id'));
        v_at := clock_timestamp();
        v_prev := coalesce((SELECT hash::text FROM audit_log ORDER BY id DESC LIMIT 1), repeat('0', 64));
        v_before := jsonb_build_object('roles', to_jsonb(u.roles));
        v_after := jsonb_build_object('roles', to_jsonb(v_roles));
        INSERT INTO audit_log (id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state,
                               after_state, reason, prev_hash, hash)
        VALUES (v_id, v_at, NULL, NULL, 'ACCOUNT_UPDATE', 'ACCOUNT', u.id::text, v_before, v_after,
                'Bỏ vai trò kế toán', v_prev,
                audit_log_hash(v_id, v_at, NULL, NULL, 'ACCOUNT_UPDATE', 'ACCOUNT', u.id::text, v_before, v_after,
                               'Bỏ vai trò kế toán', v_prev));
    END LOOP;
END $$;
