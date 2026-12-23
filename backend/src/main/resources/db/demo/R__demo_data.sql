-- ============================================================================
-- SỐ LIỆU GIẢ LẬP — chỉ dùng cho dev/demo (profile "demo"), KHÔNG phải số liệu thật
-- của KTX Tân Uyên. Số liệu thật được nhập qua giao diện quản lý.
-- Migration "repeatable": chạy sau mọi migration có số, chạy lại khi file đổi.
-- Mọi lệnh đều idempotent (chạy lại không nhân đôi dữ liệu).
-- Không gieo sẵn mã cửa phòng: mã được mã hóa bằng DOOR_CODE_KEY của từng máy, nhân viên nhập qua màn Phòng → "Mã cửa".
-- ============================================================================

INSERT INTO buildings (code, name, note) VALUES
    ('DOM_A', 'Tòa A', 'Dành cho sinh viên nam'),
    ('DOM_B', 'Tòa B', 'Dành cho sinh viên nữ')
ON CONFLICT (code) DO NOTHING;

INSERT INTO room_types (code, name, capacity, has_air_conditioner, description,
                        elec_quota_kwh_per_bed_month, water_quota_m3_per_bed_month) VALUES
    ('R4_AC', 'Phòng 4 người có điều hòa', 4, TRUE, 'Phòng 4 giường, điều hòa, nhà vệ sinh riêng', 50, 4),
    ('R6_AC', 'Phòng 6 người có điều hòa', 6, TRUE, 'Phòng 6 giường, điều hòa', 40, 4),
    ('R8_FAN', 'Phòng 8 người quạt', 8, FALSE, 'Phòng 8 giường, quạt trần', 20, 3)
ON CONFLICT (code) DO NOTHING;

-- Mỗi tòa: tầng 1–3, mỗi tầng 6 phòng (x01–x06): 2 phòng R4_AC, 2 phòng R6_AC, 2 phòng R8_FAN.
INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
SELECT b.id, rt.id, f, (f * 100 + i)::text, CASE b.code WHEN 'DOM_A' THEN 'MALE' ELSE 'FEMALE' END
FROM buildings b
CROSS JOIN generate_series(1, 3) AS f
CROSS JOIN generate_series(1, 6) AS i
JOIN room_types rt ON rt.code = CASE WHEN i <= 2 THEN 'R4_AC' WHEN i <= 4 THEN 'R6_AC' ELSE 'R8_FAN' END
WHERE b.code IN ('DOM_A', 'DOM_B')
ON CONFLICT (building_id, room_number) DO NOTHING;

-- Giường B1..Bn theo sức chứa loại phòng.
INSERT INTO bed_spaces (room_id, label)
SELECT r.id, 'B' || n
FROM rooms r
JOIN room_types rt ON rt.id = r.room_type_id
JOIN buildings b ON b.id = r.building_id
CROSS JOIN LATERAL generate_series(1, rt.capacity) AS n
WHERE b.code IN ('DOM_A', 'DOM_B')
ON CONFLICT (room_id, label) DO NOTHING;

-- Tài sản phòng — GIẢ LẬP: phòng quạt có quạt, không có điều hòa. Chỉ lập một lần: món nhân viên đã bỏ, đã sửa hoặc đã tắt
-- trong danh mục thì nạp lại không đưa trở về.
UPDATE inspection_items SET active = TRUE, scope = 'SHARED', category = 'Thiết bị'
WHERE code = 'FAN' AND NOT EXISTS (SELECT 1 FROM room_assets a WHERE a.item_id = inspection_items.id);

-- Biên bản demo chỉ 6 món mỗi giường cho nhanh; các món khác vẫn nằm trong danh mục ở trạng thái tắt. Chỉ tắt khi chưa có sổ tài sản nào.
UPDATE inspection_items SET active = FALSE
WHERE code NOT IN ('BED', 'DESK', 'WARDROBE', 'AIR_CON', 'FAN', 'CURTAIN', 'CEILING_LIGHT') AND NOT EXISTS (SELECT 1 FROM room_assets);

INSERT INTO room_type_items (room_type_id, item_id)
SELECT t.id, i.id FROM room_types t CROSS JOIN inspection_items i
WHERE t.code IN ('R4_AC', 'R6_AC', 'R8_FAN') AND i.active
  AND (i.code <> 'AIR_CON' OR t.has_air_conditioner) AND (i.code <> 'FAN' OR NOT t.has_air_conditioner)
  AND (i.code = 'FAN' OR NOT EXISTS (SELECT 1 FROM room_type_items x WHERE x.room_type_id = t.id))
  AND NOT EXISTS (SELECT 1 FROM room_assets a JOIN rooms r ON r.id = a.room_id WHERE r.room_type_id = t.id AND a.item_id = i.id)
ON CONFLICT DO NOTHING;

WITH added AS (
    INSERT INTO room_assets (room_id, bed_space_id, item_id, created_at)
    SELECT r.id, bs.id, i.id, TIMESTAMPTZ '2026-09-01 08:00+07'
    FROM rooms r JOIN buildings b ON b.id = r.building_id AND b.code IN ('DOM_A', 'DOM_B')
    JOIN room_type_items ti ON ti.room_type_id = r.room_type_id JOIN inspection_items i ON i.id = ti.item_id AND i.active
    LEFT JOIN bed_spaces bs ON bs.room_id = r.id AND i.scope = 'PERSONAL'
    WHERE (i.scope = 'SHARED' OR bs.id IS NOT NULL)
      AND NOT EXISTS (SELECT 1 FROM room_assets a
                      WHERE a.room_id = r.id AND a.item_id = i.id AND a.bed_space_id IS NOT DISTINCT FROM bs.id)
    ORDER BY r.id, bs.id NULLS LAST, i.sort_order
    RETURNING id, created_at)
INSERT INTO room_asset_events (asset_id, at, kind, to_condition, source, note)
SELECT id, created_at, 'ADDED', 'OK', 'MANUAL', 'Lập sổ ban đầu' FROM added;

-- Vài giường bảo trì / dành cho cán bộ.
UPDATE bed_spaces bs SET status = s.status, note = s.note
FROM (VALUES ('DOM_A', '101', 'B1', 'MAINTENANCE', 'Gãy thanh giường'),
             ('DOM_A', '204', 'B3', 'MAINTENANCE', 'Thay nệm'),
             ('DOM_A', '306', 'B8', 'STAFF_ONLY', 'Dành cho cán bộ trực tầng'),
             ('DOM_B', '203', 'B2', 'MAINTENANCE', 'Hỏng tủ'),
             ('DOM_B', '105', 'B8', 'STAFF_ONLY', 'Dành cho cán bộ trực tầng')) AS s(building, room, label, status, note)
JOIN buildings b ON b.code = s.building
JOIN rooms r ON r.building_id = b.id AND r.room_number = s.room
WHERE bs.room_id = r.id AND bs.label = s.label
  AND bs.status = 'ACTIVE' AND bs.note IS NULL; -- lát 26 dòng 36: a bed staff changed or noted stays as they left it

-- Kỳ: Fall2026 đã đóng, Spring2027 đang nháp (đủ mốc ngày và đủ giá, có thể mở ngay).
INSERT INTO academic_terms (season, year, code, name, start_date, end_date, renewal_open_at, renewal_close_at,
                            registration_open_at, registration_close_at, status) VALUES
    ('FALL', 2026, 'FALL_2026', 'Fall2026', '2026-09-07', '2026-12-30',
     '2026-07-01 08:00+07', '2026-07-15 17:00+07', '2026-07-20 08:00+07', '2026-08-20 17:00+07', 'CLOSED'),
    ('SPRING', 2027, 'SPRING_2027', 'Spring2027', '2027-01-04', '2027-04-30',
     '2026-11-01 08:00+07', '2026-11-15 17:00+07', '2026-11-16 08:00+07', '2026-12-20 17:00+07', 'DRAFT')
ON CONFLICT (season, year) DO NOTHING;

INSERT INTO term_room_prices (term_id, room_type_id, price)
SELECT t.id, rt.id, p.price
FROM (VALUES ('R4_AC', 2500000), ('R6_AC', 2000000), ('R8_FAN', 1200000)) AS p(code, price)
JOIN room_types rt ON rt.code = p.code
CROSS JOIN academic_terms t
WHERE t.code IN ('FALL_2026', 'SPRING_2027')
ON CONFLICT (term_id, room_type_id) DO NOTHING;

-- 190 sinh viên GIẢ LẬP (không phải người thật): sv001..sv190@sv.campusstay.test (.test không gửi ra ngoài được, Mailpit nhận).
-- Số i: ngành = SE/AI/IA/GD/MC xoay vòng, khóa K19–K22, i chẵn là nữ. Họ tên không ai trùng ai (DemoSeedIT kiểm).
-- sv001..sv030 và sv101..sv190 đang ở Fall2026; sv061..sv100 đăng ký mới Spring2027 khi giờ demo qua 05/11; sv058, sv059 bảo lưu;
-- sv060 thôi học (bị khóa). Bốn vai của kịch bản: sv001 An, sv012 Bích, sv017 Cường, sv036 Dung (chưa làm khảo sát).
INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status, lifestyle,
                      lifestyle_updated_at, imported_at)
SELECT major || (19 + i % 4) || lpad(i::text, 4, '0'), 'sv' || lpad(i::text, 3, '0') || '@sv.campusstay.test',
       CASE i WHEN 1 THEN 'Nguyễn Hoàng An' WHEN 12 THEN 'Trần Ngọc Bích' WHEN 17 THEN 'Lê Quốc Cường' WHEN 36 THEN 'Phạm Thùy Dung'
       ELSE (ARRAY['Nguyễn', 'Trần', 'Lê', 'Phạm', 'Nguyễn', 'Hoàng', 'Huỳnh', 'Phan', 'Vũ', 'Võ', 'Đặng', 'Bùi', 'Đỗ'])[i * 7 % 13 + 1]
            || ' ' || CASE WHEN i % 2 = 0
            THEN (ARRAY['Thị', 'Ngọc', 'Thu', 'Khánh', 'Thanh', 'Phương', 'Minh', 'Bảo'])[(n + n / 25) % 8 + 1] || ' ' ||
                 (ARRAY['Anh', 'Châu', 'Chi', 'Diệp', 'Giang', 'Hà', 'Hân', 'Hiền', 'Hoa', 'Hương', 'Lan', 'Linh', 'Ly', 'Mai', 'My',
                        'Nga', 'Ngân', 'Nhi', 'Nhung', 'Oanh', 'Quỳnh', 'Tâm', 'Trang', 'Vy', 'Yến'])[n % 25 + 1]
            ELSE (ARRAY['Văn', 'Minh', 'Quốc', 'Đức', 'Hữu', 'Gia', 'Thành', 'Tuấn'])[(n + n / 25) % 8 + 1] || ' ' ||
                 (ARRAY['Bảo', 'Bình', 'Duy', 'Dũng', 'Đạt', 'Hải', 'Hiếu', 'Hoàng', 'Huy', 'Khang', 'Khoa', 'Kiên', 'Lâm', 'Long',
                        'Nam', 'Nhật', 'Phong', 'Phúc', 'Quân', 'Sơn', 'Thắng', 'Trung', 'Tùng', 'Việt', 'Vinh'])[n % 25 + 1] END
       END,
       CASE WHEN i % 2 = 0 THEN 'FEMALE' ELSE 'MALE' END, 'K' || (19 + i % 4), major,
       CASE WHEN i = 60 THEN 'DROPPED' WHEN i IN (58, 59) THEN 'RESERVED' ELSE 'ACTIVE' END,
       CASE WHEN surveyed THEN (SELECT jsonb_object_agg(k, 1 + ('x' || substr(md5(k || i), 1, 6))::bit(24)::int % 5)
            FROM unnest(ARRAY['SLEEP_TIME', 'WAKE_TIME', 'CLEANLINESS', 'NOISE', 'GUESTS', 'STUDY_IN_ROOM']) AS k) END,
       CASE WHEN surveyed THEN TIMESTAMPTZ '2026-08-22 08:00+07' + i * INTERVAL '5 hours 17 minutes' END,
       TIMESTAMPTZ '2026-07-15 09:00+07'
FROM (SELECT i, (i - 1) / 2 AS n, (ARRAY['SE', 'AI', 'IA', 'GD', 'MC'])[i % 5 + 1] AS major,
             i % 4 <> 3 AND i <> 36 AS surveyed FROM generate_series(1, 190) AS i) g
ON CONFLICT (student_code) DO NOTHING;

-- Tài khoản đăng nhập (OTP, không mật khẩu) cho từng sinh viên giả lập.
INSERT INTO users (email, student_id, roles, enabled)
SELECT s.email, s.id, ARRAY['STUDENT'], s.academic_status <> 'DROPPED'
FROM students s
WHERE s.email LIKE '%@sv.campusstay.test'
  AND NOT EXISTS (SELECT 1 FROM users u WHERE u.student_id = s.id)
ON CONFLICT DO NOTHING;

-- Lát 22: tài khoản nhân viên theo vai trò, để demo phân quyền; hai quản lý vì không ai tự đóng khoản mình ghi tay. KHÔNG có mật khẩu
-- (site public, không mật khẩu nào nằm trong repo): quản trị bấm "Đặt lại mật khẩu", thư tới Mailpit trên máy dev.
INSERT INTO users (email, roles, full_name, enabled)
SELECT v.email, v.roles, v.full_name, TRUE
FROM (VALUES ('quay@campusstay.test', ARRAY['DORM_STAFF'], 'Nguyễn Thị Hồng'),
             ('quanly@campusstay.test', ARRAY['DORM_MANAGER'], 'Trần Quốc Việt'),
             ('quanly2@campusstay.test', ARRAY['DORM_MANAGER'], 'Lê Thị Minh Nguyệt'),
             ('quay2@campusstay.test', ARRAY['DORM_STAFF'], 'Phạm Văn Chiến')) AS v (email, roles, full_name)
WHERE NOT EXISTS (SELECT 1 FROM users u WHERE lower(u.email) = v.email);

-- Nhân viên theo khu (đặc tả nhan-vien-theo-khu): quầy trực ca sáng 06:00–14:00 ở tòa A, quầy 2 ca chiều 14:00–22:00
-- ở tòa B, cả bảy ngày, mẫu từ 05/01/2026. Chỉ gieo cho người chưa từng có lịch: nạp lại không ghi đè tòa, ca đã sửa.
INSERT INTO staff_buildings (user_id, building_id)
SELECT u.id, b.id
FROM (VALUES ('quay@campusstay.test', 'DOM_A'), ('quay2@campusstay.test', 'DOM_B')) AS v (email, building)
JOIN users u ON lower(u.email) = v.email JOIN buildings b ON b.code = v.building
WHERE NOT EXISTS (SELECT 1 FROM staff_schedules s WHERE s.user_id = u.id)
ON CONFLICT DO NOTHING;

WITH seeded AS (
    INSERT INTO staff_schedules (user_id, week_start, is_template)
    SELECT u.id, DATE '2026-01-05', TRUE FROM users u
    WHERE lower(u.email) IN ('quay@campusstay.test', 'quay2@campusstay.test')
      AND NOT EXISTS (SELECT 1 FROM staff_schedules s WHERE s.user_id = u.id)
    RETURNING id, user_id)
INSERT INTO staff_shifts (schedule_id, weekday, starts_at, ends_at)
SELECT seeded.id, d,
       CASE lower(u.email) WHEN 'quay@campusstay.test' THEN TIME '06:00' ELSE TIME '14:00' END,
       CASE lower(u.email) WHEN 'quay@campusstay.test' THEN TIME '14:00' ELSE TIME '22:00' END
FROM seeded JOIN users u ON u.id = seeded.user_id CROSS JOIN generate_series(1, 7) d;

-- Lát 3, lát 9 — GIẢ LẬP: lịch demo cố định. Giờ nghiệp vụ của dữ liệu mới nạp là 03/11/2026 08:00 (cuối file):
-- Fall2026 đang diễn ra; Spring2027 đang mở GIA HẠN (01/11 08:00 → 05/11 17:00), đăng ký mới từ 05/11 18:00 tới
-- 20/12 17:00, bắt đầu 04/01/2027. Không cần sửa mốc ngày: tua giờ bằng thanh "Giờ demo".
-- Chỉ đặt lại khi giờ demo chưa từng được tua (chạy lại file này sau khi đã demo không kéo kỳ học lùi lại).
UPDATE academic_terms SET status = 'ACTIVE'
WHERE code = 'FALL_2026' AND status IN ('DRAFT', 'OPEN', 'CLOSED')
  AND NOT EXISTS (SELECT 1 FROM demo_clock WHERE updated_by IS NOT NULL);
UPDATE academic_terms
SET status                = 'OPEN',
    renewal_open_at       = TIMESTAMPTZ '2026-11-01 08:00+07',
    renewal_close_at      = TIMESTAMPTZ '2026-11-05 17:00+07',
    registration_open_at  = TIMESTAMPTZ '2026-11-05 18:00+07',
    registration_close_at = TIMESTAMPTZ '2026-12-20 17:00+07',
    -- Đợt 2 (GIẢ LẬP): lấp giường còn trống sau khi kỳ bắt đầu.
    round2_open_at        = TIMESTAMPTZ '2027-01-06 08:00+07',
    round2_close_at       = TIMESTAMPTZ '2027-01-20 17:00+07',
    round2_move_in_on     = DATE '2027-01-25'
WHERE code = 'SPRING_2027' AND NOT EXISTS (SELECT 1 FROM demo_clock WHERE updated_by IS NOT NULL);

-- Để nhóm 7 người không vừa phòng nào, khóa (bảo trì) giường B7, B8 của các phòng R8_FAN nam.
UPDATE bed_spaces bs SET status = 'MAINTENANCE', note = 'Chờ thay khung giường tầng'
FROM rooms r JOIN buildings b ON b.id = r.building_id JOIN room_types rt ON rt.id = r.room_type_id
WHERE bs.room_id = r.id AND b.code = 'DOM_A' AND rt.code = 'R8_FAN' AND bs.label IN ('B7', 'B8') AND bs.status = 'ACTIVE'
  AND NOT EXISTS (SELECT 1 FROM bookings x WHERE x.bed_space_id = bs.id AND x.status IN ('ASSIGNED', 'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'));

-- Đơn, hóa đơn (đã trả) và giao dịch nhận tiền của một kỳ, cho đơn mẫu đã trả tiền mà chưa có hóa đơn.
CREATE OR REPLACE FUNCTION demo_paid_invoices() RETURNS void LANGUAGE sql AS $$
    INSERT INTO invoices (student_id, term_id, application_id, kind, amount, paid_amount, status, due_at, paid_at, created_at)
    SELECT a.student_id, a.term_id, a.id, 'REGISTRATION', pr.price, pr.price, 'PAID', a.hold_expires_at, a.paid_at, a.created_at
    FROM room_applications a JOIN students s ON s.id = a.student_id AND s.email LIKE 'sv%@sv.campusstay.test'
    JOIN term_room_prices pr ON pr.term_id = a.term_id AND pr.room_type_id = a.room_type_id
    WHERE a.paid_at IS NOT NULL AND NOT EXISTS (SELECT 1 FROM invoices i WHERE i.application_id = a.id)
    ORDER BY a.paid_at, a.id;
    INSERT INTO invoice_lines (invoice_id, line_type, description, amount)
    SELECT i.id, 'ROOM_FEE', 'Tiền phòng kỳ ' || t.name, i.amount
    FROM invoices i JOIN students s ON s.id = i.student_id AND s.email LIKE 'sv%@sv.campusstay.test' JOIN academic_terms t ON t.id = i.term_id
    WHERE i.kind = 'REGISTRATION' AND NOT EXISTS (SELECT 1 FROM invoice_lines x WHERE x.invoice_id = i.id);
    INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, invoice_id, result, created_at)
    SELECT 'SEPAY', 'FT' || to_char(i.paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYDDDHH24MI') || lpad(i.id::text, 5, '0'), i.paid_amount, i.code,
           i.paid_at, i.id, 'MATCHED', i.paid_at
    FROM invoices i JOIN students s ON s.id = i.student_id AND s.email LIKE 'sv%@sv.campusstay.test'
    WHERE i.kind = 'REGISTRATION' AND i.status = 'PAID' AND i.paid_amount > 0
      AND NOT EXISTS (SELECT 1 FROM payment_transactions p WHERE p.invoice_id = i.id)
    ORDER BY i.paid_at
    ON CONFLICT (gateway, gateway_tx_id) DO NOTHING;
$$;

-- 120 sinh viên giả lập (60 nam, 60 nữ) đang ở Fall2026: xếp lần lượt vào các giường ACTIVE đúng giới tính. Đã đăng ký và trả tiền
-- trong đợt 20/07–20/08.
CREATE TEMP TABLE demo_stay ON COMMIT DROP AS
SELECT s.id AS student_id, s.gender, substring(s.email, 3, 3)::int AS i, b.id AS bed_id, b.room_type_id, t.id AS term_id
FROM (SELECT id, gender, email, row_number() OVER (PARTITION BY gender ORDER BY email) AS n
      FROM students
      WHERE email LIKE 'sv%@sv.campusstay.test'
        AND (substring(email, 3, 3)::int BETWEEN 1 AND 30 OR substring(email, 3, 3)::int BETWEEN 101 AND 190)) s
JOIN (SELECT bs.id, r.gender, r.room_type_id, row_number() OVER (PARTITION BY r.gender ORDER BY bu.code, r.floor, r.room_number, bs.label) AS n
      FROM bed_spaces bs
      JOIN rooms r ON r.id = bs.room_id
      JOIN buildings bu ON bu.id = r.building_id
      WHERE bs.status = 'ACTIVE' AND bu.code IN ('DOM_A', 'DOM_B')) b ON b.gender = s.gender AND b.n = s.n
CROSS JOIN academic_terms t
WHERE t.code = 'FALL_2026'
  AND NOT EXISTS (SELECT 1 FROM bookings x WHERE x.term_id = t.id);

INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, status, hold_expires_at, paid_at, created_at, updated_at)
SELECT student_id, term_id, room_type_id, gender, 'NEW', 'ALLOCATED', at + INTERVAL '24 hours', at + (5 + i % 50) * INTERVAL '1 minute', at, at
FROM (SELECT d.*, TIMESTAMPTZ '2026-07-20 08:00+07' + i % 30 * INTERVAL '1 day' + (i * 7 % 13) * INTERVAL '1 hour' + (i * 11 % 60) * INTERVAL '1 minute' AS at
      FROM demo_stay d) x
ORDER BY at;

INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, check_in_date, status, created_at)
SELECT a.id, d.student_id, d.bed_id, d.term_id, DATE '2026-09-07', 'CHECKED_IN', TIMESTAMPTZ '2026-08-25 09:00+07'
FROM demo_stay d JOIN room_applications a ON a.student_id = d.student_id AND a.term_id = d.term_id
ORDER BY d.i;
DO $$ BEGIN PERFORM demo_paid_invoices(); END $$;

-- 96 người đang ở đã gia hạn và trả tiền trong hai ngày đầu của đợt. Chưa gia hạn: vai kịch bản (sv001, sv017), điểm thấp (sv012),
-- người có đơn đổi phòng đang mở, và khoảng một phần bảy còn lại (không ở tiếp).
CREATE TEMP TABLE demo_renew ON COMMIT DROP AS
SELECT b.id AS old_id, b.student_id, b.bed_space_id, r.room_type_id, s.gender, t.id AS term_id,
       TIMESTAMPTZ '2026-11-01 08:10+07' + i % 2 * INTERVAL '1 day' + (i * 5 % 13) * INTERVAL '1 hour' + (i * 7 % 50) * INTERVAL '1 minute' AS at,
       (5 + i * 3 % 40) * INTERVAL '1 minute' AS took
FROM bookings b JOIN students s ON s.id = b.student_id AND s.email LIKE 'sv%@sv.campusstay.test'
CROSS JOIN LATERAL (SELECT substring(s.email, 3, 3)::int AS i) n
JOIN academic_terms f ON f.id = b.term_id AND f.code = 'FALL_2026' JOIN academic_terms t ON t.code = 'SPRING_2027'
JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
WHERE b.status = 'CHECKED_IN' AND i NOT IN (1, 12, 17, 15, 18, 20, 27, 30) AND i % 7 <> 3
  AND NOT EXISTS (SELECT 1 FROM demo_clock WHERE updated_by IS NOT NULL)
  AND NOT EXISTS (SELECT 1 FROM room_applications a WHERE a.term_id = t.id AND a.student_id = b.student_id);

INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, renewal_bed_space_id, renewal_from_booking_id, status,
                               hold_expires_at, paid_at, created_at, updated_at)
SELECT student_id, term_id, room_type_id, gender, 'RENEWAL', bed_space_id, old_id, 'ALLOCATED', at + INTERVAL '24 hours', at + took, at, at + took
FROM demo_renew ORDER BY at;

INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status, previous_booking_id, created_at)
SELECT a.id, d.student_id, d.bed_space_id, d.term_id, 'ASSIGNED', d.old_id, d.at + d.took
FROM demo_renew d JOIN room_applications a ON a.student_id = d.student_id AND a.term_id = d.term_id
ORDER BY d.at;
DO $$ BEGIN PERFORM demo_paid_invoices(); END $$;

-- Lát 7 — GIẢ LẬP: biên bản nhận phòng cho mọi lượt đang ở Fall2026 (không ảnh). Sinh viên có số chia 25 dư 5
-- nhận phòng khi bàn học đã hỏng sẵn, để demo "hư hỏng có từ trước không tính cho sinh viên".
INSERT INTO inspection_records (booking_id, kind, items, note, created_at)
SELECT b.id, 'CHECK_IN',
       (SELECT jsonb_agg(jsonb_build_object('code', i.code, 'name', i.name, 'damagePrice', i.damage_price,
                   'condition', CASE WHEN i.code = 'DESK' AND substring(s.email, 3, 3)::int % 25 = 5 THEN 'DAMAGED' ELSE 'OK' END)
                   ORDER BY i.sort_order)
        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id JOIN bed_spaces bs ON bs.id = b.bed_space_id
        WHERE a.removed_at IS NULL AND (a.bed_space_id = bs.id OR a.room_id = bs.room_id AND a.bed_space_id IS NULL)),
       'Biên bản nhận phòng đầu kỳ', TIMESTAMPTZ '2026-09-07 09:00+07'
FROM bookings b JOIN students s ON s.id = b.student_id JOIN academic_terms t ON t.id = b.term_id
WHERE t.code = 'FALL_2026' AND b.status = 'CHECKED_IN' AND s.email LIKE '%@sv.campusstay.test'
ON CONFLICT (booking_id, kind) DO NOTHING;

-- Bàn hỏng sẵn trong biên bản mẫu cũng hỏng trong sổ. Món đã có lần đổi tình trạng thì thôi: nhân viên đã sửa trên màn hình.
WITH broken AS (
    UPDATE room_assets a SET condition = 'DAMAGED'
    FROM inspection_records n JOIN bookings b ON b.id = n.booking_id
    WHERE n.note = 'Biên bản nhận phòng đầu kỳ' AND a.bed_space_id = b.bed_space_id AND a.removed_at IS NULL
      AND a.item_id = (SELECT id FROM inspection_items WHERE code = 'DESK')
      AND n.items @> '[{"code": "DESK", "condition": "DAMAGED"}]'
      AND NOT EXISTS (SELECT 1 FROM room_asset_events e WHERE e.asset_id = a.id AND e.kind = 'CONDITION')
    RETURNING a.id, n.id AS record_id, n.created_at)
INSERT INTO room_asset_events (asset_id, at, kind, from_condition, to_condition, source, source_id)
SELECT id, created_at, 'CONDITION', 'OK', 'DAMAGED', 'INSPECTION', record_id FROM broken;

-- Lát 8 — GIẢ LẬP: sv003 đổi phòng giữa tháng 10 (DOM_A-101 → DOM_A-206 ngày 15/10/2026), để demo cách đếm đêm:
-- phòng cũ 14 đêm, phòng mới 17 đêm. Chỉ chạy khi sv003 còn ở giường cũ và chưa đổi lần nào.
CREATE TEMP TABLE demo_move ON COMMIT DROP AS
SELECT b.id AS old_id, b.student_id, b.term_id, b.application_id, nb.id AS new_bed
FROM bookings b JOIN students s ON s.id = b.student_id
JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
JOIN buildings bu ON bu.id = r.building_id AND bu.code = 'DOM_A'
JOIN academic_terms t ON t.id = b.term_id AND t.code = 'FALL_2026'
JOIN rooms r2 ON r2.building_id = bu.id AND r2.room_number = '206'
JOIN bed_spaces nb ON nb.room_id = r2.id AND nb.label = 'B5' AND nb.status = 'ACTIVE'
WHERE s.email = 'sv003@sv.campusstay.test' AND b.status = 'CHECKED_IN' AND r.room_number = '101'
  AND NOT EXISTS (SELECT 1 FROM bookings x WHERE x.bed_space_id = nb.id AND x.term_id = t.id
                                            AND x.status IN ('ASSIGNED', 'CHECKED_IN', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'));

UPDATE bookings SET status = 'TRANSFERRED', check_out_date = DATE '2026-10-15'
WHERE id IN (SELECT old_id FROM demo_move);

INSERT INTO bookings (application_id, student_id, bed_space_id, term_id, status, check_in_date, previous_booking_id, note)
SELECT application_id, student_id, new_bed, term_id, 'CHECKED_IN', DATE '2026-10-15', old_id,
       'Xin chuyển sang phòng rẻ hơn'
FROM demo_move;

INSERT INTO inspection_records (booking_id, kind, items, note, created_at)
SELECT b.id, 'CHECK_IN',
       (SELECT jsonb_agg(jsonb_build_object('code', i.code, 'name', i.name, 'damagePrice', i.damage_price,
                   'condition', a.condition) ORDER BY i.sort_order)
        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id JOIN bed_spaces bs ON bs.id = b.bed_space_id
        WHERE a.removed_at IS NULL AND (a.bed_space_id = bs.id OR a.room_id = bs.room_id AND a.bed_space_id IS NULL)),
       'Biên bản nhận phòng khi đổi phòng', TIMESTAMPTZ '2026-10-15 09:00+07'
FROM bookings b JOIN demo_move m ON m.old_id = b.previous_booking_id
ON CONFLICT (booking_id, kind) DO NOTHING;

-- Lát 24 — GIẢ LẬP: chỉ số điện nước một tháng của mọi phòng có người ở. Định mức cả kỳ là 200 số điện và 12 khối nước mỗi phòng:
-- khoảng 3/4 số phòng không vượt; DOM_B-102 (phòng của sv012) vượt nhiều nhất.
CREATE OR REPLACE FUNCTION demo_readings(p_month DATE) RETURNS void LANGUAGE sql AS $$
    INSERT INTO utility_periods (month, status, created_at)
    VALUES (p_month, 'OPEN', (p_month + INTERVAL '1 month 8 hours') AT TIME ZONE 'Asia/Ho_Chi_Minh') ON CONFLICT (month) DO NOTHING;
    INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, entered_by, entered_at)
    SELECT up.id, r.id, p.elec, p.elec + CASE WHEN worst THEN 118 WHEN over THEN 62 + k % 25 ELSE 30 + k % 15 END,
           p.water, p.water + CASE WHEN worst THEN 5.2 WHEN over THEN 3.4 + k % 9 * 0.1 ELSE 2.1 + k % 8 * 0.1 END,
           (SELECT id FROM users WHERE email = 'quay@campusstay.test'), (p_month + INTERVAL '1 month 9 hours') AT TIME ZONE 'Asia/Ho_Chi_Minh'
    FROM utility_periods up CROSS JOIN rooms r JOIN buildings bu ON bu.id = r.building_id AND bu.code IN ('DOM_A', 'DOM_B')
    CROSS JOIN LATERAL (SELECT r.room_number::int + CASE bu.code WHEN 'DOM_B' THEN 7 ELSE 0 END AS k) kx
    CROSS JOIN LATERAL (SELECT bu.code = 'DOM_B' AND r.room_number = '102' AS worst, k % 4 = 0 AS over) o
    CROSS JOIN LATERAL (SELECT coalesce(max(m.elec_curr), 1000 + k * 3) AS elec, coalesce(max(m.water_curr), 60 + k % 40) AS water
                        FROM meter_readings m WHERE m.room_id = r.id) p
    WHERE up.month = p_month AND up.status = 'OPEN'
      AND EXISTS (SELECT 1 FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id
                  WHERE bs.room_id = r.id AND b.check_in_date < p_month + INTERVAL '1 month' AND coalesce(b.check_out_date, DATE '9999-01-01') > p_month)
    ON CONFLICT (period_id, room_id) DO NOTHING;
$$;
DO $$ BEGIN PERFORM demo_readings(DATE '2026-09-01'); END $$;
DO $$ BEGIN PERFORM demo_readings(DATE '2026-10-01'); END $$;

-- Đối soát ngân hàng — GIẢ LẬP: một khoản chưa khớp hóa đơn, ghi 1.200.000 ₫; tệp docs/demo/sao-ke-gia-lap.csv ghi 1.500.000 ₫.
INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, note, raw, created_at)
VALUES ('SEPAY', 'FT26306000002', 1200000, 'chuyen tien ktx', TIMESTAMPTZ '2026-11-02 14:40+07', 'UNMATCHED',
        'Nội dung không có mã hóa đơn', '{"referenceCode": "FT26306000002"}', TIMESTAMPTZ '2026-11-02 14:40+07')
ON CONFLICT (gateway, gateway_tx_id) DO NOTHING;

-- Lát 25 — GIẢ LẬP: sv012 có hai vi phạm, điểm uy tín 45, dưới mức 50: dùng ở bước 2b để thấy màn đăng ký báo không
-- gia hạn được. Chỉ chèn khi sv012 chưa có vi phạm nào.
INSERT INTO credit_violations (student_id, occurred_on, content, points, recorded_by, recorded_at)
SELECT s.id, v.occurred_on, v.content, v.points, u.id, v.recorded_at
FROM students s
JOIN users u ON u.email = 'quanly@campusstay.test'
CROSS JOIN (VALUES (DATE '2026-09-25', 'Đá thủng thùng rác và làm bong sơn tường hành lang tầng 1', 30, TIMESTAMPTZ '2026-09-25 20:00+07'),
                   (DATE '2026-10-20', 'Để điều hòa và đèn bật cả ngày khi phòng không có người, đã nhắc hai lần', 25,
                    TIMESTAMPTZ '2026-10-20 23:30+07')) AS v (occurred_on, content, points, recorded_at)
WHERE s.email = 'sv012@sv.campusstay.test'
  AND NOT EXISTS (SELECT 1 FROM credit_violations c WHERE c.student_id = s.id);

-- Sửa chữa — GIẢ LẬP: bốn phiếu ở bốn trạng thái, của sinh viên đang ở Fall2026, cán bộ quầy giữ phiếu đã nhận.
-- Phiếu "Chờ xác nhận" hết hạn 05/11 16:00: tua giờ demo qua mốc đó thì hệ thống tự đóng. Chỉ chèn phiếu chưa có.
INSERT INTO maintenance_requests (room_id, booking_id, reporter_student_id, category, urgency, description, staff_may_enter,
                                  status, assignee_id, created_at, resolved_at, confirm_by, closed_at)
SELECT bs.room_id, b.id, s.id, v.category, v.urgency, v.description, v.may_enter, v.status,
       CASE WHEN v.status <> 'OPEN' THEN u.id END, v.created_at, v.resolved_at, v.confirm_by, v.closed_at
FROM (VALUES ('sv005@sv.campusstay.test', 'PLUMBING', 'URGENT', 'Vòi sen trong phòng tắm rò nước liên tục', TRUE,
              'OPEN', TIMESTAMPTZ '2026-11-02 21:15+07', NULL::timestamptz, NULL::timestamptz, NULL::timestamptz),
             ('sv007@sv.campusstay.test', 'ELECTRICAL', 'NORMAL', 'Đèn trần chập chờn, lúc sáng lúc tắt', FALSE,
              'IN_PROGRESS', TIMESTAMPTZ '2026-11-01 19:40+07', NULL, NULL, NULL),
             ('sv009@sv.campusstay.test', 'FURNITURE', 'NORMAL', 'Bản lề cửa tủ quần áo bị gãy', TRUE,
              'RESOLVED', TIMESTAMPTZ '2026-10-30 20:00+07', TIMESTAMPTZ '2026-11-02 16:00+07', TIMESTAMPTZ '2026-11-05 16:00+07', NULL),
             ('sv011@sv.campusstay.test', 'OTHER', 'NORMAL', 'Ổ khóa cửa ra vào bị kẹt', TRUE,
              'CLOSED', TIMESTAMPTZ '2026-10-20 18:00+07', TIMESTAMPTZ '2026-10-21 10:00+07', TIMESTAMPTZ '2026-10-24 10:00+07',
              TIMESTAMPTZ '2026-10-21 20:00+07'))
     AS v (email, category, urgency, description, may_enter, status, created_at, resolved_at, confirm_by, closed_at)
JOIN students s ON s.email = v.email
JOIN bookings b ON b.student_id = s.id AND b.status = 'CHECKED_IN'
JOIN academic_terms t ON t.id = b.term_id AND t.code = 'FALL_2026'
JOIN bed_spaces bs ON bs.id = b.bed_space_id
JOIN users u ON u.email = 'quay@campusstay.test'
WHERE NOT EXISTS (SELECT 1 FROM maintenance_requests m WHERE m.reporter_student_id = s.id AND m.description = v.description);

-- Phiếu đèn trần của sv007 gắn đúng món trong sổ, sổ ghi hỏng: bấm "Đã sửa xong" thì món về Tốt.
WITH light AS (
    UPDATE maintenance_requests m SET asset_id = a.id
    FROM room_assets a JOIN inspection_items i ON i.id = a.item_id AND i.code = 'CEILING_LIGHT'
    WHERE m.description = 'Đèn trần chập chờn, lúc sáng lúc tắt' AND m.status = 'IN_PROGRESS' AND m.asset_id IS NULL
      AND a.room_id = m.room_id AND a.removed_at IS NULL
      AND NOT EXISTS (SELECT 1 FROM room_asset_events e WHERE e.asset_id = a.id AND e.kind = 'CONDITION')
    RETURNING a.id, m.created_at),
broken AS (UPDATE room_assets a SET condition = 'DAMAGED' FROM light WHERE a.id = light.id)
INSERT INTO room_asset_events (asset_id, at, kind, from_condition, to_condition, source, note)
SELECT id, created_at + INTERVAL '12 hours', 'CONDITION', 'OK', 'DAMAGED', 'MANUAL', 'Ghi hỏng khi nhận phiếu' FROM light;

-- Nhật ký của các phiếu mẫu vừa chèn (phiếu thật luôn có dòng "CREATED" nên không bị chèn thêm).
INSERT INTO maintenance_request_events (request_id, at, actor_id, kind, note)
SELECT m.id, x.at, x.actor_id, x.kind, x.note
FROM maintenance_requests m
JOIN students s ON s.id = m.reporter_student_id
JOIN users su ON su.student_id = s.id
JOIN users st ON st.email = 'quay@campusstay.test'
CROSS JOIN LATERAL (VALUES (1, 'CREATED', m.created_at, su.id, NULL::text),
                           (2, 'TAKEN', m.created_at + INTERVAL '12 hours', st.id, NULL),
                           (3, 'RESOLVED', m.resolved_at, st.id, 'Đã sửa xong'),
                           (4, 'CONFIRMED', m.closed_at, su.id, NULL)) AS x (ord, kind, at, actor_id, note)
WHERE s.email LIKE '%@sv.campusstay.test' AND m.check_run_id IS NULL AND m.created_at < TIMESTAMPTZ '2026-11-03 08:00+07'
  AND NOT EXISTS (SELECT 1 FROM maintenance_request_events e WHERE e.request_id = m.id)
  AND (x.kind = 'CREATED' OR x.kind = 'TAKEN' AND m.status <> 'OPEN'
       OR x.kind = 'RESOLVED' AND m.resolved_at IS NOT NULL OR x.kind = 'CONFIRMED' AND m.closed_at IS NOT NULL)
ORDER BY m.id, x.ord;

-- Đổi phòng — GIẢ LẬP: sv018 xin sang phòng 4 máy lạnh, sv015 mời sv027 hoán đổi (hạn trả lời 05/11 20:00), sv020 và
-- sv030 đã đồng ý hoán đổi, chờ quản lý duyệt. Chỉ chèn khi sinh viên còn ở Fall2026 và chưa có đơn nào.
INSERT INTO room_change_requests (kind, term_id, student_id, booking_id, bed_space_id, partner_student_id, partner_booking_id,
                                  partner_bed_space_id, wanted_room_type_id, reason, status, respond_by, created_at, updated_at)
SELECT v.kind, b.term_id, s.id, b.id, b.bed_space_id, ps.id, pb.id, pb.bed_space_id, rt.id, v.reason, v.status, v.respond_by,
       v.created_at, v.created_at
FROM (VALUES ('MOVE', 'sv018@sv.campusstay.test', NULL, 'R4_AC', 'Phòng hiện tại nóng, em muốn sang phòng có máy lạnh',
              'PENDING', NULL::timestamptz, TIMESTAMPTZ '2026-11-02 20:30+07'),
             ('SWAP', 'sv015@sv.campusstay.test', 'sv027@sv.campusstay.test', NULL, 'Muốn ở gần bạn cùng nhóm đồ án',
              'INVITED', TIMESTAMPTZ '2026-11-05 20:00+07', TIMESTAMPTZ '2026-11-02 20:00+07'),
             ('SWAP', 'sv020@sv.campusstay.test', 'sv030@sv.campusstay.test', NULL, 'Hai bạn muốn ở cùng bạn cùng lớp',
              'PENDING', TIMESTAMPTZ '2026-11-04 19:00+07', TIMESTAMPTZ '2026-11-01 19:00+07'))
     AS v (kind, email, partner_email, wanted, reason, status, respond_by, created_at)
JOIN students s ON s.email = v.email
JOIN academic_terms t ON t.code = 'FALL_2026'
JOIN bookings b ON b.student_id = s.id AND b.term_id = t.id AND b.status = 'CHECKED_IN'
LEFT JOIN students ps ON ps.email = v.partner_email
LEFT JOIN bookings pb ON pb.student_id = ps.id AND pb.term_id = t.id AND pb.status = 'CHECKED_IN'
LEFT JOIN room_types rt ON rt.code = v.wanted
WHERE (v.kind = 'MOVE' OR pb.id IS NOT NULL)
  AND NOT EXISTS (SELECT 1 FROM room_change_requests c
                  WHERE c.student_id IN (s.id, ps.id) OR c.partner_student_id IN (s.id, ps.id));

-- Bảng tin — GIẢ LẬP: ba tin của quản lý, chỉ chèn khi bảng tin còn trống. Tin thứ ba cho tòa A.
INSERT INTO announcements (category, audience, title, body, pinned, expires_on, created_by, created_at)
SELECT v.category, v.audience, v.title, v.body, v.pinned, v.expires_on, u.id, v.created_at
FROM (VALUES (1, 'REGISTRATION', 'ALL', 'Mở đăng ký ở ký túc xá kỳ Spring 2027',
              E'Sinh viên đang ở được gia hạn đến 17:00 ngày 05/11/2026. Sinh viên khác đăng ký từ 18:00 cùng ngày.\nVào mục Đăng ký phòng để làm đơn.',
              TRUE, NULL::date, TIMESTAMPTZ '2026-11-01 09:00+07'),
             (2, 'RULES', 'RESIDENTS', 'Nhắc giờ đóng cổng ký túc xá',
              'Cổng ký túc xá đóng lúc 23:00 hằng ngày. Bạn về muộn vui lòng báo trước cho quầy trực.',
              FALSE, NULL, TIMESTAMPTZ '2026-11-02 08:00+07'),
             (3, 'OPERATIONS', 'BUILDINGS', 'Tạm ngừng cấp nước tòa A',
              'Tòa A ngừng cấp nước từ 08:00 đến 11:00 ngày 07/11/2026 để vệ sinh bể chứa.',
              FALSE, DATE '2026-11-07', TIMESTAMPTZ '2026-11-02 15:00+07'))
     AS v (ord, category, audience, title, body, pinned, expires_on, created_at)
JOIN users u ON u.email = 'quanly@campusstay.test'
WHERE NOT EXISTS (SELECT 1 FROM announcements)
ORDER BY v.ord;

INSERT INTO announcement_buildings (announcement_id, building_id)
SELECT a.id, b.id FROM announcements a JOIN buildings b ON b.code = 'DOM_A'
WHERE a.audience = 'BUILDINGS' AND a.title = 'Tạm ngừng cấp nước tòa A'
  AND NOT EXISTS (SELECT 1 FROM announcement_buildings x WHERE x.announcement_id = a.id);

-- Buộc rời — GIẢ LẬP: sv024 có quyết định kỷ luật, còn hạn rời tới hết 10/11. Chỉ chèn khi chưa có quyết định nào.
INSERT INTO terminations (booking_id, reason, note, leave_by, created_by, created_at)
SELECT b.id, 'DISCIPLINE', 'Vi phạm nội quy ký túc xá nhiều lần, đã được nhắc nhở bằng văn bản.', DATE '2026-11-10', u.id,
       TIMESTAMPTZ '2026-11-02 16:00+07'
FROM students s
JOIN academic_terms t ON t.code = 'FALL_2026'
JOIN bookings b ON b.student_id = s.id AND b.term_id = t.id AND b.status = 'CHECKED_IN'
JOIN users u ON u.email = 'quanly@campusstay.test'
WHERE s.email = 'sv024@sv.campusstay.test' AND NOT EXISTS (SELECT 1 FROM terminations);

-- Kiểm tra phòng — GIẢ LẬP: tòa A đang có một đợt mở từ 02/11, đã kiểm 3 phòng, một phòng không vào được, một rèm hỏng kèm
-- phiếu sửa chữa; tòa B có lịch mở ngày 04/11. Chỉ chèn khi chưa có lịch nào, nên nạp lại không đè lên việc đã làm.
WITH fresh AS (
    INSERT INTO check_schedules (name, building_id, scope, repeat, first_on, next_on, days, created_by, created_at)
    SELECT v.name, b.id, v.scope, v.repeat, v.first_on, v.next_on, v.days, u.id, TIMESTAMPTZ '2026-10-30 09:00+07'
    FROM (VALUES ('Kiểm tra hằng tháng tòa A', 'DOM_A', 'ALL', 'MONTHLY', DATE '2026-11-02', DATE '2026-12-02', 5),
                 ('Kiểm tra hằng tuần tòa B', 'DOM_B', 'OCCUPIED', 'WEEKLY', DATE '2026-11-04', DATE '2026-11-04', 3))
         AS v (name, building, scope, repeat, first_on, next_on, days)
    JOIN buildings b ON b.code = v.building
    JOIN users u ON u.email = 'quanly@campusstay.test'
    WHERE NOT EXISTS (SELECT 1 FROM check_schedules)
    RETURNING id, building_id, first_on
),
run AS (
    INSERT INTO check_runs (schedule_id, starts_on, due_on, created_at)
    SELECT f.id, f.first_on, f.first_on + 4, TIMESTAMPTZ '2026-11-02 00:05+07'
    FROM fresh f JOIN buildings b ON b.id = f.building_id WHERE b.code = 'DOM_A'
    RETURNING id, schedule_id
)
INSERT INTO check_run_rooms (run_id, room_id)
SELECT run.id, r.id FROM run JOIN fresh f ON f.id = run.schedule_id JOIN rooms r ON r.building_id = f.building_id;

-- Bốn phòng đầu không có món nào hỏng sẵn: ba phòng đã kiểm, phòng thứ tư không vào được.
WITH picked AS (
    SELECT x.id, x.run_id, x.room_id, row_number() OVER (ORDER BY r.room_number) AS n
    FROM check_run_rooms x
    JOIN rooms r ON r.id = x.room_id
    JOIN check_runs cr ON cr.id = x.run_id
    JOIN check_schedules s ON s.id = cr.schedule_id
    WHERE s.name = 'Kiểm tra hằng tháng tòa A' AND cr.starts_on = DATE '2026-11-02' AND cr.follow_up_of IS NULL
      AND NOT EXISTS (SELECT 1 FROM check_run_rooms y WHERE y.run_id = x.run_id AND y.status <> 'PENDING')
      AND NOT EXISTS (SELECT 1 FROM room_assets a WHERE a.room_id = x.room_id AND a.removed_at IS NULL AND a.condition <> 'OK')
),
curtain AS (
    SELECT p.run_id, p.room_id, a.id AS asset_id, i.name
    FROM picked p JOIN room_assets a ON a.room_id = p.room_id AND a.removed_at IS NULL
    JOIN inspection_items i ON i.id = a.item_id AND i.code = 'CURTAIN'
    WHERE p.n = 2
),
ticket AS (
    INSERT INTO maintenance_requests (room_id, category, urgency, description, staff_may_enter, created_at, asset_id, check_run_id)
    SELECT room_id, 'FURNITURE', 'NORMAL', 'KP-' || lpad(run_id::text, greatest(6, length(run_id::text)), '0') || ' · ' || name || ': Rèm tuột móc, rách mép',
           FALSE, TIMESTAMPTZ '2026-11-02 14:20+07', asset_id, run_id
    FROM curtain RETURNING id, asset_id, created_at
),
opened AS (
    INSERT INTO maintenance_request_events (request_id, at, actor_id, kind)
    SELECT t.id, t.created_at, u.id, 'CREATED' FROM ticket t JOIN users u ON u.email = 'quay@campusstay.test'
),
broken AS (UPDATE room_assets a SET condition = 'DAMAGED' FROM ticket t WHERE a.id = t.asset_id),
told AS (
    INSERT INTO room_asset_events (asset_id, at, actor_id, kind, from_condition, to_condition, source, source_id, note)
    SELECT c.asset_id, TIMESTAMPTZ '2026-11-02 14:20+07', u.id, 'CONDITION', 'OK', 'DAMAGED', 'CHECK', c.run_id, 'Rèm tuột móc, rách mép'
    FROM curtain c JOIN users u ON u.email = 'quay@campusstay.test'
)
UPDATE check_run_rooms x
SET status = CASE WHEN p.n = 4 THEN 'UNREACHABLE' ELSE 'DONE' END,
    checked_at = TIMESTAMPTZ '2026-11-02 14:00+07' + p.n * INTERVAL '10 minutes',
    checked_by = (SELECT id FROM users WHERE email = 'quay@campusstay.test'),
    items = CASE WHEN p.n = 4 THEN '[]'::jsonb ELSE (
        SELECT jsonb_agg(jsonb_build_object(
                   'assetId', a.id, 'assetCode', 'TS-' || lpad(a.id::text, greatest(6, length(a.id::text)), '0'), 'itemName', i.name, 'bedLabel', bs.label,
                   'before', 'OK', 'condition', CASE WHEN t.id IS NULL THEN 'OK' ELSE 'DAMAGED' END,
                   'note', CASE WHEN t.id IS NOT NULL THEN 'Rèm tuột móc, rách mép' END,
                   'requestId', t.id, 'requestCode', 'SC-' || lpad(t.id::text, greatest(6, length(t.id::text)), '0'))
                   ORDER BY bs.label NULLS LAST, a.id)
        FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
        LEFT JOIN bed_spaces bs ON bs.id = a.bed_space_id LEFT JOIN ticket t ON t.asset_id = a.id
        WHERE a.room_id = p.room_id AND a.removed_at IS NULL) END
FROM picked p WHERE p.id = x.id AND p.n <= 4;

-- Dự báo kỳ tới — GIẢ LẬP: 5 kỳ trước khi có hệ thống, quản lý "nhập tay" (nguồn ghi Nhập tay), cùng Fall2026 là 6 kỳ.
-- Số giường mỗi ô như dữ liệu demo: 6 phòng mỗi loại cho mỗi giới. Chỉ thêm kỳ chưa có; ô của kỳ đã có không bị ghi đè.
WITH past_plan (season, year, late_percent, room_type, gender, residents, renewals) AS (VALUES
    ('SPRING', 2025, 10.0, 'R4_AC', 'MALE', 20, NULL::int), ('SPRING', 2025, 10.0, 'R6_AC', 'MALE', 20, NULL),
    ('SPRING', 2025, 10.0, 'R8_FAN', 'MALE', 8, NULL), ('SPRING', 2025, 10.0, 'R4_AC', 'FEMALE', 20, NULL),
    ('SPRING', 2025, 10.0, 'R6_AC', 'FEMALE', 20, NULL), ('SPRING', 2025, 10.0, 'R8_FAN', 'FEMALE', 8, NULL),
    ('SUMMER', 2025, 8.3, 'R4_AC', 'MALE', 12, 9), ('SUMMER', 2025, 8.3, 'R6_AC', 'MALE', 10, 7),
    ('SUMMER', 2025, 8.3, 'R8_FAN', 'MALE', 4, 3), ('SUMMER', 2025, 8.3, 'R4_AC', 'FEMALE', 12, 9),
    ('SUMMER', 2025, 8.3, 'R6_AC', 'FEMALE', 10, 7), ('SUMMER', 2025, 8.3, 'R8_FAN', 'FEMALE', 4, 3),
    ('FALL', 2025, 12.5, 'R4_AC', 'MALE', 21, 7), ('FALL', 2025, 12.5, 'R6_AC', 'MALE', 23, 7),
    ('FALL', 2025, 12.5, 'R8_FAN', 'MALE', 10, 3), ('FALL', 2025, 12.5, 'R4_AC', 'FEMALE', 21, 8),
    ('FALL', 2025, 12.5, 'R6_AC', 'FEMALE', 23, 7), ('FALL', 2025, 12.5, 'R8_FAN', 'FEMALE', 10, 3),
    ('SPRING', 2026, 7.7, 'R4_AC', 'MALE', 22, 16), ('SPRING', 2026, 7.7, 'R6_AC', 'MALE', 24, 17),
    ('SPRING', 2026, 7.7, 'R8_FAN', 'MALE', 11, 7), ('SPRING', 2026, 7.7, 'R4_AC', 'FEMALE', 22, 17),
    ('SPRING', 2026, 7.7, 'R6_AC', 'FEMALE', 24, 18), ('SPRING', 2026, 7.7, 'R8_FAN', 'FEMALE', 11, 7),
    ('SUMMER', 2026, 6.3, 'R4_AC', 'MALE', 14, 11), ('SUMMER', 2026, 6.3, 'R6_AC', 'MALE', 12, 9),
    ('SUMMER', 2026, 6.3, 'R8_FAN', 'MALE', 4, 3), ('SUMMER', 2026, 6.3, 'R4_AC', 'FEMALE', 14, 11),
    ('SUMMER', 2026, 6.3, 'R6_AC', 'FEMALE', 12, 10), ('SUMMER', 2026, 6.3, 'R8_FAN', 'FEMALE', 4, 3)),
added AS (
    INSERT INTO past_terms (season, year, late_percent, source)
    SELECT DISTINCT p.season, p.year, p.late_percent, 'Nhập tay' FROM past_plan p
    WHERE NOT EXISTS (SELECT 1 FROM academic_terms t WHERE t.season = p.season AND t.year = p.year)
    ON CONFLICT (season, year) DO NOTHING
    RETURNING id, season, year)
INSERT INTO past_term_rooms (past_term_id, room_type_id, gender, beds, residents, renewals)
SELECT a.id, rt.id, p.gender, rt.capacity * 6, p.residents, p.renewals
FROM added a JOIN past_plan p ON p.season = a.season AND p.year = a.year JOIN room_types rt ON rt.code = p.room_type;

-- Việc xảy ra khi giờ demo đi tới — GIẢ LẬP: sinh viên khác đăng ký trong tối 05/11, trả phòng ngày 30/12, nhận phòng ngày 04/01. Chạy ngay trong lệnh Tua,
-- trước các tác vụ, nên người đã trả phòng không thành quá hạn. Lỗi ở đây chỉ cảnh báo, không chặn Tua.
-- shortcut: chỉ chạy khi có người bấm Tua, không chạy khi giờ demo tự trôi qua mốc.
-- Biên bản của một lượt ở, ghi đúng tình trạng trong sổ tài sản.
CREATE OR REPLACE FUNCTION demo_record(p_booking BIGINT, p_kind TEXT, p_note TEXT, p_at TIMESTAMPTZ) RETURNS void LANGUAGE sql AS $$
    INSERT INTO inspection_records (booking_id, kind, items, note, created_at)
    SELECT b.id, p_kind,
           (SELECT jsonb_agg(jsonb_build_object('code', i.code, 'name', i.name, 'damagePrice', i.damage_price, 'condition', a.condition) ORDER BY i.sort_order)
            FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
            WHERE a.removed_at IS NULL AND (a.bed_space_id = bs.id OR a.room_id = bs.room_id AND a.bed_space_id IS NULL)), p_note, p_at
    FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id WHERE b.id = p_booking
    ON CONFLICT (booking_id, kind) DO NOTHING;
$$;
CREATE OR REPLACE FUNCTION demo_events() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    moment TIMESTAMPTZ := now() + NEW.offset_seconds * INTERVAL '1 second';
    done BIGINT;
BEGIN
    IF moment >= TIMESTAMPTZ '2026-11-06 00:00+07' AND NOT EXISTS (
            SELECT 1 FROM room_applications a JOIN students s ON s.id = a.student_id WHERE s.email = 'sv061@sv.campusstay.test') THEN
        -- 40 sinh viên mới đã trả đủ, đang chờ xếp phòng. Nhóm: GRP7MX (7 nam, R8_FAN — cố ý quá lớn), GRP3MX (3 nam, R4_AC),
        -- GRP4FX (4 nữ, R6_AC), GRP2FX (2 nữ, R4_AC). Còn lại là sinh viên lẻ ở cả ba loại phòng.
        CREATE TEMP TABLE demo_plan ON COMMIT DROP AS
        SELECT s.id AS student_id, s.gender, i, t.id AS term_id, rt.id AS room_type_id, x.grp,
               TIMESTAMPTZ '2026-11-05 18:00+07' + (i - 60) * INTERVAL '7 minutes' AS created
        FROM generate_series(61, 100) AS i
        JOIN students s ON s.email = 'sv' || lpad(i::text, 3, '0') || '@sv.campusstay.test'
        CROSS JOIN LATERAL (SELECT
            CASE WHEN i % 2 = 1 THEN CASE WHEN i <= 73 THEN 'R8_FAN' WHEN i <= 87 THEN 'R4_AC' WHEN i <= 93 THEN 'R6_AC' ELSE 'R8_FAN' END
                 ELSE CASE WHEN i <= 68 THEN 'R6_AC' WHEN i <= 84 THEN 'R4_AC' WHEN i <= 92 THEN 'R6_AC' ELSE 'R8_FAN' END END AS room_type,
            CASE WHEN i % 2 = 1 AND i <= 73 THEN 'GRP7MX' WHEN i % 2 = 1 AND i <= 79 THEN 'GRP3MX'
                 WHEN i % 2 = 0 AND i <= 68 THEN 'GRP4FX' WHEN i % 2 = 0 AND i <= 72 THEN 'GRP2FX' END AS grp) x
        JOIN room_types rt ON rt.code = x.room_type JOIN academic_terms t ON t.code = 'SPRING_2027';

        INSERT INTO roommate_groups (code, term_id, room_type_id, gender, leader_student_id)
        SELECT DISTINCT ON (grp) grp, term_id, room_type_id, gender, student_id FROM demo_plan WHERE grp IS NOT NULL ORDER BY grp, i
        ON CONFLICT (code) DO NOTHING;
        INSERT INTO room_applications (student_id, term_id, room_type_id, gender, type, group_id, group_joined_at, status,
                                       hold_expires_at, paid_at, created_at, updated_at)
        SELECT p.student_id, p.term_id, p.room_type_id, p.gender, 'NEW', g.id, CASE WHEN g.id IS NOT NULL THEN p.created END,
               'PAID_WAITING_ALLOCATION', p.created + INTERVAL '24 hours', p.created + INTERVAL '25 minutes', p.created, p.created + INTERVAL '25 minutes'
        FROM demo_plan p LEFT JOIN roommate_groups g ON g.code = p.grp ORDER BY p.i;
        DROP TABLE demo_plan;
        PERFORM demo_paid_invoices();
    END IF;

    IF moment >= TIMESTAMPTZ '2026-12-31 00:00+07' AND NOT EXISTS (SELECT 1 FROM meter_readings m JOIN utility_periods p ON p.id = m.period_id
                                                                    WHERE p.month = DATE '2026-12-01') THEN
        PERFORM demo_readings(DATE '2026-11-01');
        PERFORM demo_readings(DATE '2026-12-01');
        -- Người không gia hạn đã trả phòng ngày cuối kỳ; chỉ còn sv012 (kịch bản) quá hạn.
        WITH gone AS (
            UPDATE bookings b SET status = 'CHECKED_OUT', check_out_date = DATE '2026-12-30'
            FROM students s, academic_terms t
            WHERE s.id = b.student_id AND t.id = b.term_id AND t.code = 'FALL_2026' AND b.status = 'CHECKED_IN'
              AND s.email LIKE 'sv%@sv.campusstay.test'
              AND s.email <> 'sv012@sv.campusstay.test'
              AND NOT EXISTS (SELECT 1 FROM bookings n WHERE n.previous_booking_id = b.id AND n.status IN ('ASSIGNED', 'CHECKED_IN'))
            RETURNING b.id)
        SELECT count(demo_record(id, 'CHECK_OUT', 'Trả phòng cuối kỳ', TIMESTAMPTZ '2026-12-30 08:00+07' + id % 9 * INTERVAL '1 hour')) INTO done FROM gone;
    END IF;

    IF moment >= TIMESTAMPTZ '2027-01-05 00:00+07' THEN
        -- Sinh viên mới đã được xếp giường đến nhận phòng; hai người cuối danh sách không đến (vắng mặt).
        WITH came AS (
            UPDATE bookings b SET status = 'CHECKED_IN', check_in_date = DATE '2027-01-04'
            FROM students s, academic_terms t
            WHERE s.id = b.student_id AND t.id = b.term_id AND t.code = 'SPRING_2027' AND b.status = 'ASSIGNED'
              AND s.email BETWEEN 'sv061@sv.campusstay.test' AND 'sv098@sv.campusstay.test'
              AND NOT EXISTS (SELECT 1 FROM bookings o WHERE o.bed_space_id = b.bed_space_id AND o.id <> b.id
                              AND o.status IN ('CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'))
            RETURNING b.id)
        SELECT count(demo_record(id, 'CHECK_IN', 'Nhận phòng đầu kỳ', TIMESTAMPTZ '2027-01-04 08:00+07' + id % 9 * INTERVAL '1 hour')) INTO done FROM came;
    END IF;
    RETURN NEW;
EXCEPTION WHEN OTHERS THEN
    RAISE WARNING 'demo_events: %', SQLERRM;
    RETURN NEW;
END $$;
CREATE OR REPLACE TRIGGER demo_events AFTER UPDATE OF offset_seconds ON demo_clock
    FOR EACH ROW WHEN (NEW.updated_by IS NOT NULL AND NEW.offset_seconds > OLD.offset_seconds) EXECUTE FUNCTION demo_events();

-- Lát 9 — GIẢ LẬP: đặt giờ nghiệp vụ của dữ liệu mới nạp về 03/11/2026 08:00 (giờ Việt Nam), bất kể hôm nay là ngày
-- nào, để kịch bản demo luôn chạy được mà không sửa mốc ngày. Chỉ khi giờ demo chưa từng được tua (updated_by trống).
UPDATE demo_clock SET offset_seconds = floor(extract(epoch FROM TIMESTAMPTZ '2026-11-03 08:00+07' - now()))
WHERE id = 1 AND updated_by IS NULL;
