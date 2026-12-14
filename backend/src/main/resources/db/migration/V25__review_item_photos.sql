-- Lát 26 dòng 67: ảnh nhân viên chụp cho từng món hỏng/mất khi duyệt trả phòng (mã món -> danh sách id ảnh),
-- giống inspection_records.item_photos.
ALTER TABLE checkout_reviews ADD COLUMN item_photos JSONB NOT NULL DEFAULT '{}';
