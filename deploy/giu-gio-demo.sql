-- Lát 31 (T2): sau khi phục hồi, giờ demo đúng như lúc tạo bản sao lưu. demo_clock chỉ lưu độ lệch so với giờ thật,
-- nên trừ đi thời gian đã trôi từ lúc tạo bản (biến phiên campusstay.dump_at, deploy/restore.sh đọc từ bản dump).
-- Máy thật không có độ lệch (0) thì giữ nguyên.
UPDATE demo_clock
SET offset_seconds = offset_seconds - floor(extract(epoch FROM now() - current_setting('campusstay.dump_at')::timestamptz))
WHERE id = 1 AND offset_seconds <> 0;
