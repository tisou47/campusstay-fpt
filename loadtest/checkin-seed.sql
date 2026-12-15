-- ============================================================================
-- Dữ liệu KIỂM THỬ TẢI ngày nhận phòng (lát 19): chỉ nạp vào database demo, không bao giờ vào database thật.
-- Dùng: psql -v students=700 -f loadtest/checkin-seed.sql. Nạp một lần; nạp lần hai sẽ lỗi trùng mã tòa. Dọn bằng cách
-- phục hồi bản sao lưu, vì nhật ký kiểm toán không xóa từng dòng được.
-- Mỗi sinh viên ảo LT00001.. có sẵn booking ASSIGNED, phòng 4 người. Mã cửa do checkin.js đặt qua API (cần khóa).
-- ============================================================================
\set ON_ERROR_STOP on
BEGIN;

INSERT INTO buildings (code, name, note) VALUES ('LTC', 'Tòa kiểm thử nhận phòng', 'Kiểm thử tải lát 19');
INSERT INTO room_types (code, name, capacity, has_air_conditioner, description)
VALUES ('LTC_R4', 'Phòng 4 người (kiểm thử nhận phòng)', 4, FALSE, 'Kiểm thử tải lát 19');
INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
SELECT b.id, rt.id, 1, (1000 + i)::text, 'MALE'
FROM buildings b, room_types rt, generate_series(1, (:students + 3) / 4) AS i
WHERE b.code = 'LTC' AND rt.code = 'LTC_R4';
INSERT INTO bed_spaces (room_id, label)
SELECT r.id, 'B' || n FROM rooms r JOIN buildings b ON b.id = r.building_id, generate_series(1, 4) AS n
WHERE b.code = 'LTC';

-- Hôm nay (giờ nghiệp vụ) là ngày đầu kỳ: được nhận phòng, chưa bị đánh dấu không đến.
INSERT INTO academic_terms (season, year, code, name, start_date, end_date, status)
SELECT 'FALL', 2100, 'LTCHECKIN', 'Kiểm thử nhận phòng', d, d + 120, 'ACTIVE'
FROM (SELECT ((now() + coalesce((SELECT offset_seconds FROM demo_clock WHERE id = 1), 0) * interval '1 second')
              AT TIME ZONE 'Asia/Ho_Chi_Minh')::date AS d) x;

INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status, imported_at)
SELECT 'LT' || lpad(i::text, 5, '0'), 'lt' || lpad(i::text, 5, '0') || '@loadtest.invalid', 'Sinh viên ảo ' || i,
       'MALE', 'K20', 'SE', 'ACTIVE', now()
FROM generate_series(1, :students) AS i;
INSERT INTO users (email, student_id, roles, enabled)
SELECT email, id, ARRAY['STUDENT'], TRUE FROM students WHERE email LIKE 'lt%@loadtest.invalid';
-- Nhân viên ảo để đặt mã cửa. Không có mật khẩu nên không đăng nhập được, chỉ dùng token do mint-tokens.py ký.
INSERT INTO users (email, roles, enabled) VALUES ('lt-staff@loadtest.invalid', ARRAY['DORM_STAFF'], TRUE);

INSERT INTO bookings (student_id, bed_space_id, term_id, status)
SELECT s.id, b.id, t.id, 'ASSIGNED'
FROM (SELECT id, row_number() OVER (ORDER BY student_code) AS n FROM students WHERE email LIKE 'lt%@loadtest.invalid') s
JOIN (SELECT bs.id, row_number() OVER (ORDER BY r.room_number, bs.label) AS n
      FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings bu ON bu.id = r.building_id
      WHERE bu.code = 'LTC') b USING (n)
CROSS JOIN (SELECT id FROM academic_terms WHERE code = 'LTCHECKIN') t;

COMMIT;

-- Cho k6: booking và phòng theo đúng thứ tự token (student_code).
SELECT json_agg(json_build_object('booking', bk.id, 'room', bs.room_id) ORDER BY s.student_code)
FROM bookings bk JOIN students s ON s.id = bk.student_id JOIN bed_spaces bs ON bs.id = bk.bed_space_id
WHERE s.email LIKE 'lt%@loadtest.invalid';
