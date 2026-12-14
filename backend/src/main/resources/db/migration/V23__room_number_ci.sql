-- Lát 26 dòng 2: số phòng trong một tòa không được trùng khi chỉ khác chữ hoa, chữ thường.
-- Có cặp trùng thì dừng và liệt kê để người vận hành đổi tên trước, không tự sửa dữ liệu.
DO $$
DECLARE
    pairs text;
BEGIN
    SELECT string_agg(b.code || ': ' || g.numbers, '; ' ORDER BY b.code, g.numbers)
    INTO pairs
    FROM (SELECT building_id, string_agg(room_number, ', ' ORDER BY room_number) AS numbers
          FROM rooms
          GROUP BY building_id, lower(room_number)
          HAVING count(*) > 1) g
    JOIN buildings b ON b.id = g.building_id;
    IF pairs IS NOT NULL THEN
        RAISE EXCEPTION 'Số phòng trùng khi bỏ qua hoa thường: %. Đổi tên một trong hai phòng rồi chạy lại', pairs;
    END IF;
END $$;

CREATE UNIQUE INDEX ux_rooms_building_number_ci ON rooms (building_id, lower(room_number));
