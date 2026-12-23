# Quay video demo dự phòng

`quay.mjs` chạy đủ 12 bước của `docs/demo/kich-ban-demo.md` bằng Playwright, quay màn hình 1366×768, chèn chú thích
chữ cho từng bước (không có tiếng), rồi xuất MP4 bằng ffmpeg (gói `ffmpeg-static`, không cần cài ffmpeg).
Video chỉ là phương án dự phòng: buổi bảo vệ vẫn chạy trực tiếp trên bản đã triển khai.

Script làm như kịch bản, với ba chỗ khác:

- Bước 2, 3 và 10 làm trên web của sinh viên, không quay app Android. Bước 10 theo cách (b): tua 3 ngày.
- Mã OTP đọc qua API của Mailpit, hiện thành khung "Mailpit" ở góc phải màn hình.
- Bước 5: máy quay không có `ANTHROPIC_API_KEY` nên màn ghi "Chưa có giải thích của AI". Muốn có lời AI thì thêm khóa vào
  `.env` và chạy backend với khóa đó trước khi quay.

## Cách quay lại

Cần Docker, JDK 21, Node 20 trở lên. Ở thư mục gốc repo (PowerShell):

1. Đặt lại dữ liệu demo: `.\scripts\demo-reset.ps1` (gõ `xoa`). Lệnh này xóa database của máy.
2. Chạy backend profile `demo` theo lệnh script in ra (mật khẩu quản lý `Admin@123`), rồi `cd frontend; npm run dev`.
3. Quay ngay sau khi đặt lại, vì giờ demo trôi theo giờ thật:

   ```powershell
   cd scripts/demo-video
   npm ci
   npx playwright install chromium
   node quay.mjs
   ```

Mất khoảng 17 phút. Kết quả nằm trong `docs/demo/video/` (đã gitignore):

- `campusstay-demo.mp4`: video.
- `muc-luc.txt`: thời điểm bắt đầu từng bước.
- `anh-trich/`: mỗi bước một ảnh, lấy ở cuối bước, để soát nhanh.
- `cong-no.csv`: file công nợ xuất ở bước 11.

Script dừng và lưu `loi.png` khi một bước không ra đúng chữ mong đợi (số tiền, tên phòng, giờ demo…). Đặt lại dữ liệu
rồi chạy lại từ đầu.

Biến môi trường, khi máy khác mặc định:

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `WEB` | `http://localhost:5173` | Tab quản lý |
| `WEB_SV` | `http://[::1]:5173` | Tab sinh viên (địa chỉ khác để giữ hai phiên đăng nhập) |
| `MAILPIT` | `http://localhost:8025` | Mailpit |
| `PG_CONTAINER` | `campusstayfpt-postgres-1` | Container Postgres để chạy hai file SQL của bước 12 |
| `MANAGER_PASSWORD` | `Admin@123` | Mật khẩu `manager.tanuyen@fpt.edu.vn` |
| `KICH_BAN` | (trống) | Đặt `bao-ve` để chạy 13 cảnh (8 luồng) của `docs/demo/kich-ban-bao-ve.md` |
| `PG_DB` | `campusstay_fpt` | Cơ sở dữ liệu mà backend đang dùng (`campusstay_baove` cho kịch bản bảo vệ) |
| `SPEED` | `1.4` | Hệ số nhịp dừng (video ~16 phút); `0.15` để chạy thử nhanh (~3 phút) |
| `OUT` | `docs/demo/video` | Thư mục kết quả |
| `HEADED` | (trống) | Đặt `1` để xem trình duyệt trong lúc quay |
