-- Hậu kiểm sau một bậc tải (lát 12, đặc tả §4.3). Chỉ xét kỳ LOADTEST và giao dịch LT-%.
-- Đạt khi mọi dòng vi phạm bằng 0. Dòng "info:" chỉ để ghi vào báo cáo.
\set ON_ERROR_STOP on
-- Hạn giữ suất tính theo GIỜ NGHIỆP VỤ như backend (BusinessClock = giờ thật + demo_clock.offset_seconds); trên demo
-- giờ này lùi hàng chục ngày so với now(), so với now() thì mọi đơn đang giữ suất bị coi là hết hạn.
WITH term AS (SELECT id FROM academic_terms WHERE code = 'LOADTEST'),
biz AS (SELECT now() + coalesce((SELECT offset_seconds FROM demo_clock WHERE id = 1), 0) * interval '1 second' AS now),
beds AS (
    SELECT r.room_type_id, r.gender, count(*) AS n FROM bed_spaces bs
    JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
    WHERE bs.status = 'ACTIVE' AND r.status = 'ACTIVE' AND b.active
    GROUP BY r.room_type_id, r.gender),
apps AS (SELECT a.* FROM room_applications a JOIN term ON term.id = a.term_id),
held AS (
    SELECT room_type_id, gender, count(*) AS n FROM apps
    WHERE (status = 'PENDING_PAYMENT' AND hold_expires_at > (SELECT now FROM biz)) OR status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')
    GROUP BY room_type_id, gender),
inv AS (SELECT i.* FROM invoices i JOIN term ON term.id = i.term_id),
tx AS (SELECT * FROM payment_transactions WHERE gateway = 'SEPAY' AND gateway_tx_id LIKE 'LT-%')
SELECT 'oversold' AS "check", count(*) AS violations
    FROM held LEFT JOIN beds USING (room_type_id, gender) WHERE held.n > coalesce(beds.n, 0)
UNION ALL SELECT 'negative_remaining', count(*)
    FROM held LEFT JOIN beds USING (room_type_id, gender) WHERE coalesce(beds.n, 0) - held.n < 0
UNION ALL SELECT 'multiple_active', count(*) FROM (
    SELECT student_id FROM apps WHERE status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED', 'LATE_PAYMENT_HOLD')
    GROUP BY student_id HAVING count(*) > 1) x
UNION ALL SELECT 'invoice_without_application', count(*)
    FROM inv WHERE kind = 'REGISTRATION' AND NOT EXISTS (SELECT 1 FROM apps WHERE apps.id = inv.application_id)
UNION ALL SELECT 'application_without_invoice', count(*)
    FROM apps WHERE NOT EXISTS (SELECT 1 FROM inv WHERE inv.application_id = apps.id)
UNION ALL SELECT 'tx_not_one_invoice', count(*)
    FROM tx WHERE invoice_id IS NULL OR result <> 'MATCHED'
UNION ALL SELECT 'invoice_double_paid', count(*) FROM (
    SELECT inv.id FROM inv LEFT JOIN tx ON tx.invoice_id = inv.id
    GROUP BY inv.id, inv.paid_amount, inv.amount
    HAVING inv.paid_amount <> coalesce(sum(tx.amount), 0) OR inv.paid_amount > inv.amount OR count(tx.id) > 1) x
UNION ALL SELECT 'paid_status_mismatch', count(*)
    FROM apps JOIN inv ON inv.application_id = apps.id
    WHERE (apps.status = 'PAID_WAITING_ALLOCATION') <> (inv.status = 'PAID')
UNION ALL SELECT 'info: holding', count(*) FROM apps WHERE status = 'PENDING_PAYMENT'
UNION ALL SELECT 'info: paid', count(*) FROM apps WHERE status = 'PAID_WAITING_ALLOCATION'
UNION ALL SELECT 'info: transactions', count(*) FROM tx
UNION ALL SELECT 'info: held ' || h.gender || ' / beds ' || coalesce(b.n, 0), h.n
    FROM held h JOIN room_types rt ON rt.id = h.room_type_id AND rt.code = 'LT_R10'
    LEFT JOIN beds b USING (room_type_id, gender)
UNION ALL SELECT 'info: beds', coalesce(sum(n), 0) FROM beds JOIN room_types rt ON rt.id = beds.room_type_id WHERE rt.code = 'LT_R10';
