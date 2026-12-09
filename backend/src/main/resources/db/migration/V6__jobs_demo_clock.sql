-- Lát 5: đồng hồ demo, tiến độ tác vụ, thời điểm đơn hết hạn.

-- Độ lệch đồng hồ nghiệp vụ (chỉ profile demo đọc/ghi). Một dòng duy nhất, chỉ tăng.
CREATE TABLE demo_clock (
    id             INT         PRIMARY KEY CHECK (id = 1),
    offset_seconds BIGINT      NOT NULL DEFAULT 0 CHECK (offset_seconds >= 0),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by     BIGINT
);
INSERT INTO demo_clock (id) VALUES (1);

-- Tác vụ theo ngày "đã chạy tới ngày nào" (giờ nghiệp vụ, Asia/Ho_Chi_Minh).
CREATE TABLE job_runs (
    job_name      VARCHAR(50) PRIMARY KEY,
    last_run_date DATE,
    last_run_at   TIMESTAMPTZ,
    last_result   JSONB
);

-- Giờ nghiệp vụ (Clock) lúc đơn chuyển sang EXPIRED.
ALTER TABLE room_applications ADD COLUMN expired_at TIMESTAMPTZ;
