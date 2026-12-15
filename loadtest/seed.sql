-- ============================================================================
-- Dữ liệu KIỂM THỬ TẢI (lát 12) — chỉ nạp vào database demo, không bao giờ vào database thật.
-- Dùng: psql -v students=3000 -v rooms=25 -f loadtest/seed.sql
--   students: số sinh viên ảo LT00001.. (i chẵn là nữ), rooms: số phòng 10 giường MỖI giới tính.
-- Chạy lại được: xóa đơn, hóa đơn, giao dịch của kỳ LOADTEST (đặt lại giữa các bậc tải), giữ nguyên
-- sinh viên và users.id nên token đã ký vẫn dùng được.
-- Kỳ, tòa, loại phòng riêng: QuotaService đếm giường theo (loại phòng, giới tính) chứ không theo kỳ,
-- nên dùng loại phòng demo sẽ cộng lẫn giường demo vào sức chứa.
-- ============================================================================
\set ON_ERROR_STOP on
BEGIN;

-- Đặt lại giữa các bậc.
DELETE FROM deposits WHERE invoice_id IN (SELECT i.id FROM invoices i JOIN academic_terms t ON t.id = i.term_id WHERE t.code = 'LOADTEST');
DELETE FROM payment_transactions WHERE gateway = 'SEPAY' AND gateway_tx_id LIKE 'LT-%';
DELETE FROM invoice_lines WHERE invoice_id IN (SELECT i.id FROM invoices i JOIN academic_terms t ON t.id = i.term_id WHERE t.code = 'LOADTEST');
DELETE FROM invoices WHERE term_id IN (SELECT id FROM academic_terms WHERE code = 'LOADTEST');
UPDATE room_applications SET group_id = NULL WHERE term_id IN (SELECT id FROM academic_terms WHERE code = 'LOADTEST');
DELETE FROM roommate_groups WHERE term_id IN (SELECT id FROM academic_terms WHERE code = 'LOADTEST');
DELETE FROM room_applications WHERE term_id IN (SELECT id FROM academic_terms WHERE code = 'LOADTEST');

INSERT INTO buildings (code, name, note) VALUES
    ('LT_M', 'Tòa kiểm thử tải (nam)', 'Kiểm thử tải lát 12, xóa khi đặt lại demo'),
    ('LT_F', 'Tòa kiểm thử tải (nữ)', 'Kiểm thử tải lát 12, xóa khi đặt lại demo')
ON CONFLICT (code) DO NOTHING;

INSERT INTO room_types (code, name, capacity, has_air_conditioner, description)
VALUES ('LT_R10', 'Phòng 10 người (kiểm thử tải)', 10, FALSE, 'Kiểm thử tải lát 12')
ON CONFLICT (code) DO NOTHING;

INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
SELECT b.id, rt.id, 1, (100 + i)::text, CASE b.code WHEN 'LT_M' THEN 'MALE' ELSE 'FEMALE' END
FROM buildings b
CROSS JOIN generate_series(1, :rooms) AS i
JOIN room_types rt ON rt.code = 'LT_R10'
WHERE b.code IN ('LT_M', 'LT_F')
ON CONFLICT (building_id, room_number) DO NOTHING;

INSERT INTO bed_spaces (room_id, label)
SELECT r.id, 'B' || n
FROM rooms r
JOIN buildings b ON b.id = r.building_id
CROSS JOIN generate_series(1, 10) AS n
WHERE b.code IN ('LT_M', 'LT_F')
ON CONFLICT (room_id, label) DO NOTHING;

-- Luôn ở pha đăng ký mới: cửa sổ rộng theo giờ nghiệp vụ, start_date xa để TermStatusJob không chuyển ACTIVE.
INSERT INTO academic_terms (season, year, code, name, start_date, end_date,
                            registration_open_at, registration_close_at, status)
VALUES ('SUMMER', 2099, 'LOADTEST', 'Kiểm thử tải', '2099-06-01', '2099-08-31',
        '2020-01-01 00:00+07', '2098-12-31 23:59+07', 'OPEN')
ON CONFLICT (season, year) DO UPDATE SET status = 'OPEN', registration_open_at = EXCLUDED.registration_open_at,
    registration_close_at = EXCLUDED.registration_close_at
WHERE academic_terms.code = 'LOADTEST';

INSERT INTO term_room_prices (term_id, room_type_id, price)
SELECT t.id, rt.id, 1000000 FROM academic_terms t, room_types rt
WHERE t.code = 'LOADTEST' AND rt.code = 'LT_R10'
ON CONFLICT (term_id, room_type_id) DO NOTHING;

INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status, imported_at)
SELECT 'LT' || lpad(i::text, 5, '0'), 'lt' || lpad(i::text, 5, '0') || '@loadtest.invalid',
       'Sinh viên ảo ' || i, CASE WHEN i % 2 = 0 THEN 'FEMALE' ELSE 'MALE' END, 'K20', 'SE', 'ACTIVE', now()
FROM generate_series(1, :students) AS i
ON CONFLICT (student_code) DO NOTHING;

INSERT INTO users (email, student_id, roles, enabled)
SELECT s.email, s.id, ARRAY['STUDENT'], TRUE
FROM students s
WHERE s.email LIKE 'lt%@loadtest.invalid' AND NOT EXISTS (SELECT 1 FROM users u WHERE u.student_id = s.id);

COMMIT;

-- Cho run.sh: mã kỳ và loại phòng (dạng "TERM_ID=..").
SELECT 'TERM_ID=' || id FROM academic_terms WHERE code = 'LOADTEST'
UNION ALL SELECT 'ROOM_TYPE_ID=' || id FROM room_types WHERE code = 'LT_R10';
