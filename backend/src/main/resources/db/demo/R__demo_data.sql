-- ============================================================================
-- SỐ LIỆU GIẢ LẬP — chỉ dùng cho dev/demo (profile "demo"), KHÔNG phải số liệu thật
-- của KTX Tân Uyên. Số liệu thật được nhập qua giao diện quản lý.
-- Migration "repeatable": chạy sau mọi migration có số, chạy lại khi file đổi.
-- Mọi lệnh đều idempotent (chạy lại không nhân đôi dữ liệu).
-- ============================================================================

INSERT INTO buildings (code, name, note) VALUES
    ('DOM_A', 'Tòa A', 'Giả lập: tòa nam'),
    ('DOM_B', 'Tòa B', 'Giả lập: tòa nữ')
ON CONFLICT (code) DO NOTHING;

INSERT INTO room_types (code, name, capacity, has_air_conditioner, description,
                        elec_quota_kwh_per_bed_month, water_quota_m3_per_bed_month) VALUES
    ('R4_AC', 'Phòng 4 người có điều hòa', 4, TRUE, 'Giả lập: phòng 4 giường, điều hòa, nhà vệ sinh riêng', 50, 4),
    ('R6_AC', 'Phòng 6 người có điều hòa', 6, TRUE, 'Giả lập: phòng 6 giường, điều hòa', 40, 4),
    ('R8_FAN', 'Phòng 8 người quạt', 8, FALSE, 'Giả lập: phòng 8 giường, quạt trần', 20, 3)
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

-- Vài giường bảo trì / dành cho cán bộ.
UPDATE bed_spaces bs SET status = s.status, note = s.note
FROM (VALUES ('DOM_A', '101', 'B1', 'MAINTENANCE', 'Giả lập: gãy thanh giường'),
             ('DOM_A', '204', 'B3', 'MAINTENANCE', 'Giả lập: thay nệm'),
             ('DOM_A', '306', 'B8', 'STAFF_ONLY', 'Giả lập: dành cho cán bộ trực tầng'),
             ('DOM_B', '203', 'B2', 'MAINTENANCE', 'Giả lập: hỏng tủ'),
             ('DOM_B', '105', 'B8', 'STAFF_ONLY', 'Giả lập: dành cho cán bộ trực tầng')) AS s(building, room, label, status, note)
JOIN buildings b ON b.code = s.building
JOIN rooms r ON r.building_id = b.id AND r.room_number = s.room
WHERE bs.room_id = r.id AND bs.label = s.label;

-- Kỳ: Fall2026 đã đóng, Spring2027 đang nháp (đủ mốc ngày và đủ giá, có thể mở ngay).
INSERT INTO academic_terms (season, year, code, name, start_date, end_date, renewal_open_at, renewal_close_at,
                            registration_open_at, registration_close_at, status) VALUES
    ('FALL', 2026, 'FALL_2026', 'Fall2026', '2026-09-07', '2026-12-31',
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
