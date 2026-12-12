-- Tài khoản nhận tiền của bản demo: TÀI KHOẢN THẬT (VietinBank, đã liên kết SePay), chuyển khoản theo mã QR là chuyển tiền thật.
-- Tách khỏi R__demo_data.sql để thêm vào database đang có mà không chạy lại toàn bộ dữ liệu mẫu.
-- Chỉ thay giá trị mặc định; giá trị nhân viên đã sửa trong màn Cấu hình thì giữ nguyên.
INSERT INTO system_settings (key, value, value_type) VALUES
    ('BANK_BIN', '970415', 'TEXT'),
    ('BANK_ACCOUNT_NO', '106878677708', 'TEXT'),
    ('BANK_ACCOUNT_NAME', 'LE THANH MINH TRUNG', 'TEXT')
ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_at = now()
WHERE system_settings.updated_by IS NULL;
