-- Hậu kiểm sau một bậc đo nhận phòng (lát 19, đặc tả §3). Dùng: psql -v expected=<số sinh viên đã chạy tới giờ>.
-- Đạt khi mọi dòng vi phạm bằng 0. Dòng "info:" chỉ để ghi vào báo cáo.
\set ON_ERROR_STOP on
WITH bk AS (SELECT b.* FROM bookings b JOIN academic_terms t ON t.id = b.term_id WHERE t.code = 'LTCHECKIN'),
rec AS (SELECT r.* FROM inspection_records r JOIN bk ON bk.id = r.booking_id WHERE r.kind = 'CHECK_IN'),
pho AS (SELECT rec.id AS record_id, rec.booking_id, p.path FROM rec, unnest(rec.photo_paths) AS p(path)),
tok AS (SELECT c.* FROM capture_tokens c JOIN bk ON bk.id = c.booking_id),
fil AS (SELECT f.*, tok.booking_id FROM uploaded_files f JOIN tok ON tok.id = f.capture_token_id),
usr AS (SELECT u.id FROM users u JOIN students s ON s.id = u.student_id WHERE s.email LIKE 'lt%@loadtest.invalid'),
chain AS (
    SELECT id, hash::text AS hash, prev_hash::text AS prev_hash,
           lag(hash::text, 1, repeat('0', 64)) OVER (ORDER BY id) AS expected_prev,
           audit_log_hash(id, occurred_at, actor_id, actor_roles, action, target_type, target_id,
                          before_state, after_state, reason, prev_hash) AS actual
    FROM audit_log)
SELECT 'checked_in_not_expected' AS "check", abs((SELECT count(*) FROM bk WHERE status = 'CHECKED_IN') - :expected) AS violations
UNION ALL SELECT 'records_not_expected', abs((SELECT count(*) FROM rec) - :expected)
UNION ALL SELECT 'bed_two_stays', count(*) FROM (
    SELECT bed_space_id FROM bookings WHERE status IN ('CHECKED_IN', 'OVERSTAY') GROUP BY bed_space_id HAVING count(*) > 1) x
UNION ALL SELECT 'student_two_records', count(*) FROM (
    SELECT bk.student_id FROM rec JOIN bk ON bk.id = rec.booking_id GROUP BY bk.student_id HAVING count(*) > 1) x
UNION ALL SELECT 'record_without_2_photos', count(*) FROM rec WHERE cardinality(photo_paths) <> 2
UNION ALL SELECT 'photo_on_two_records', count(*) FROM (SELECT path FROM pho GROUP BY path HAVING count(*) > 1) x
UNION ALL SELECT 'photo_of_other_booking', count(*)
    FROM pho LEFT JOIN fil ON fil.id::text = pho.path WHERE fil.booking_id IS DISTINCT FROM pho.booking_id
UNION ALL SELECT 'used_token_not_one_photo', count(*) FROM (
    SELECT tok.id FROM tok LEFT JOIN fil ON fil.capture_token_id = tok.id
    GROUP BY tok.id, tok.used_at HAVING count(fil.id) <> CASE WHEN tok.used_at IS NULL THEN 0 ELSE 1 END) x
UNION ALL SELECT 'photo_hash_not_in_audit', count(*) FROM fil WHERE (
    SELECT count(*) FROM audit_log a WHERE a.action = 'PHOTO_STORE' AND a.target_id = fil.id::text
        AND a.after_state->>'sha256' = fil.sha256) <> 1
UNION ALL SELECT 'door_code_views_not_expected', abs((
    SELECT count(*) FROM audit_log a JOIN usr ON usr.id = a.actor_id
    WHERE a.action = 'DOOR_CODE_VIEW' AND a.after_state->>'shown' = 'true') - :expected)
UNION ALL SELECT 'submits_not_in_audit', abs((
    SELECT count(*) FROM audit_log a JOIN usr ON usr.id = a.actor_id WHERE a.action = 'INSPECTION_SUBMIT') - :expected)
UNION ALL SELECT 'audit_content_broken', count(*) FROM chain WHERE hash IS DISTINCT FROM actual
UNION ALL SELECT 'audit_link_broken', count(*) FROM chain WHERE prev_hash IS DISTINCT FROM expected_prev
UNION ALL SELECT 'info: audit rows', count(*) FROM audit_log
UNION ALL SELECT 'info: photos', count(*) FROM fil;
