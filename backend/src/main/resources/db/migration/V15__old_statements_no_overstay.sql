-- Bảng kê gửi trước lát 14b không có tiền quá hạn: quyết toán với 0, không tính thêm khoản sinh viên chưa từng thấy.
UPDATE checkout_reviews SET overstay_override = 0 WHERE overstay_override IS NULL AND statement -> 'overstayAmount' IS NULL;
