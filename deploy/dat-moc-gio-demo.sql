-- Lát 31 (T2): đưa giờ demo về một mốc mà không xóa dữ liệu. Dùng qua deploy/demo-mark.sh (script khởi động lại backend,
-- vì backend chỉ đọc giờ demo lúc khởi động). Mốc lấy từ biến phiên campusstay.moc ('YYYY-MM-DD HH:MM', giờ Việt Nam),
-- không có thì 2026-11-03 08:00 như dữ liệu mẫu mới nạp. Chạy nhiều lần vẫn đúng.
DO $$
DECLARE
    moc TIMESTAMPTZ := (coalesce(nullif(current_setting('campusstay.moc', true), ''), '2026-11-03 08:00') || '+07')::timestamptz;
BEGIN
    -- Đã bấm Tua thì dữ liệu đã đi tới ngày sau; kéo giờ lùi sẽ lệch với dữ liệu.
    IF EXISTS (SELECT 1 FROM demo_clock WHERE id = 1 AND updated_by IS NOT NULL) THEN
        RAISE EXCEPTION 'Giờ demo đã được tua, dữ liệu đã đi tới ngày sau. Không đặt mốc được: dùng demo-reset.';
    END IF;
    -- Cùng công thức với cuối R__demo_data.sql.
    UPDATE demo_clock SET offset_seconds = floor(extract(epoch FROM moc - now())) WHERE id = 1;
    -- Tác vụ theo ngày đã chạy cho các ngày sau mốc thì tới ngày đó chạy lại.
    UPDATE job_runs SET last_run_date = (moc AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
    WHERE last_run_date > (moc AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;
    RAISE NOTICE 'Giờ demo: %', to_char((now() + make_interval(secs => (SELECT offset_seconds FROM demo_clock WHERE id = 1)))
        AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI');
END $$;
