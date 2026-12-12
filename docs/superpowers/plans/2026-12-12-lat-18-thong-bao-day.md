# Kế hoạch lát 18: Thông báo đẩy (FCM)

Đặc tả: `docs/superpowers/specs/2026-12-12-lat-18-thong-bao-day.md` (BA duyệt, 7.1–7.5 đều chọn A).
Hai PR vào `main`. Test viết trước, thấy đỏ rồi mới làm. Không merge, không deploy: hỏi BA từng việc.

## Quyết định của senior

1. Khóa service account nằm trong biến `.env` `FIREBASE_KEY` (nội dung file JSON mã hóa base64), không gắn file vào container: container chạy bằng user 10001 nên không đọc được file quyền 600 của `deploy`, và `.env` đã là nơi giữ mọi bí mật khác.
2. Khóa trống hoặc hỏng: ghi log, tắt đẩy, **không** chặn backend khởi động. Khác với `DOOR_CODE_KEY`, thiếu thông báo đẩy không làm mất dữ liệu.
3. `NotificationService.notify` = chuông + đẩy + email. `inApp` = chuông + đẩy, dùng cho sự kiện đã có email riêng hoặc không cần email.
4. Hàng đợi đẩy là một luồng riêng, không chung với email: SMTP treo không giữ thông báo lại.
5. Chuông của kết quả xếp phòng ghi sau khi xếp phòng commit, cùng chỗ gửi email: một lỗi thông báo không được làm hỏng việc xếp phòng.

## PR 1: backend

- [x] V17 `device_tokens(token PK, student_id, updated_at)`.
- [x] `common/PushClient`: gọi FCM HTTP v1, trả `SENT` / `UNREGISTERED` / `FAILED`. Test bằng máy chủ HTTP giả: đúng đường dẫn, header, nội dung; 404 `UNREGISTERED`; 503, 400 và mất mạng là `FAILED`; khóa trống hoặc hỏng thì tắt.
- [x] `selfservice/DeviceService` + `PUT /me/devices`: đổi chủ token; xóa token khi `UNREGISTERED`; `FAILED` giữ nguyên.
- [x] `NotificationService.inApp`: rollback thì không có chuông, không đẩy.
- [x] Sự kiện mới: xếp phòng, nhắc nhận phòng, hóa đơn điện nước, nhận chuyển khoản (đủ / thiếu / sẽ hoàn), đã hoàn tiền (cả hai nguồn). Webhook trùng chỉ báo một lần. Không có mã tham chiếu, mã cửa trong nội dung.
- [x] 7.5: `GET /me/bookings/{id}/settlement` thêm `waivedItems` (mã các món được miễn).
- [x] `docker-compose.prod.yml`, `deploy/.env.example`, `docs/TRIEN-KHAI.md`: `FIREBASE_KEY`.

## PR 2: app 1.2.0+3 (sau khi PR 1 merge)

- [x] `google-services.json` (BA đã tải), plugin `com.google.gms.google-services`, `firebase_core`, `firebase_messaging`; build release được.
- [x] Kênh ưu tiên cao tạo trong `MainActivity`, khai báo làm kênh mặc định trong manifest.
- [x] Sau đăng nhập: xin quyền, gửi token; gửi lại khi mở app và khi token đổi. Lỗi thì bỏ qua, app vẫn chạy.
- [x] Đang mở: tải lại dữ liệu. Chạm thông báo (chạy nền hoặc đã tắt): mở danh sách thông báo.
- [x] Đăng xuất / hết phiên: hủy token; đang mất mạng thì thử lại ở màn đăng nhập.
- [x] 7.5: ghi "Được miễn" ở món thuộc `waivedItems`.

Google khuyên chuyển từ token sang Installation ID (FID). Giữ token: xóa rồi thì lần đăng nhập sau có token mới, còn FID có thể giữ nguyên giữa hai sinh viên dùng chung máy. Google vẫn hỗ trợ cả hai, chưa công bố ngày ngừng token.

## Sau khi merge cả hai (hỏi BA trước)

Sao lưu → BA đặt `FIREBASE_KEY` → deploy → phát hành 1.2.0 → thử trên A12: app đang mở, chạy nền, đã vuốt tắt; đổi tài khoản trên cùng máy → phục hồi mốc demo.
