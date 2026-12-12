# Lát 18: Thông báo đẩy cho sinh viên (FCM)

Trạng thái: **BA đã duyệt 12/12/2026, mục 7 chọn A cả năm câu.**

Nguồn: PDF "Tích hợp Firebase CampusStay" (BA trao đổi với Gemini, 65 trang). Lát k6, tài liệu, demo v2 dời thành **lát 19**.
Lát này thay quyết định cũ "không dùng FCM" trong thiết kế v2 (mục 6.1 và 13).

## 1. Mục tiêu và tiêu chí xong

Sinh viên biết việc mới ngay trên màn hình khóa, không phải tự mở app.

1. App đã đóng, điện thoại khóa màn hình: có sự kiện ở mục 3 thì A12 hiện thông báo. Chạm vào thì mở app, thấy danh sách thông báo.
2. Mọi thông báo đẩy đều có trong chuông. Đẩy hỏng hoặc chưa cấu hình Firebase thì chuông và email vẫn như cũ, nghiệp vụ không lỗi, không chậm.
3. Đăng xuất rồi đăng nhập người khác trên cùng máy: người sau không nhận thông báo của người trước.
4. Nội dung đẩy không bao giờ có mã cửa, số tài khoản hay mã tham chiếu.
5. Máy dev và CI chạy được khi không có khóa Firebase.

## 2. Đang có gì

- Bảng `notifications`, chuông trong app và `NotificationService.notify` (ghi chuông + gửi email sau khi giao dịch commit). 9 chỗ đang gọi.
- Ba sự kiện **chỉ có email, không có trong chuông**: kết quả xếp phòng, nhắc nhận phòng, hóa đơn điện nước.
- Hai sự kiện **không báo gì**: đã nhận tiền, kế toán đã hoàn tiền.

## 3. Sự kiện được đẩy

| Sự kiện | Hiện có | Sau lát 18 |
|---|---|---|
| Đổi mã cửa, bảng kê sẵn sàng / cập nhật, đã quyết toán, bồi thường đồ dùng chung, kết quả khiếu nại, đổi cách chia, ở quá hạn | Chuông + email | Thêm đẩy |
| Kết quả xếp phòng, nhắc nhận phòng, hóa đơn điện nước | Email | Thêm chuông + đẩy, email giữ nguyên |
| Nhận được chuyển khoản (câu 7.1) | Không có | Chuông + đẩy, không email |
| Kế toán đã hoàn tiền | Không có | Chuông + đẩy, không email |

## 4. Cách làm

**Backend**
- Migration V17: `device_tokens(token` khóa chính, `student_id`, `updated_at)`. Một sinh viên có nhiều máy; một máy chỉ thuộc người đăng nhập sau cùng.
- `PUT /me/devices` (chỉ vai trò sinh viên): lưu token, đổi chủ nếu token đã thuộc người khác.
- `NotificationService` đẩy sau khi commit, trên luồng nền riêng, nên không giữ khóa và không làm chậm webhook.
- Google trả `UNREGISTERED` thì xóa token đó. Lỗi khác chỉ ghi log, **không** xóa token và không ghi token ra log.
- Gọi thẳng API HTTP v1 của FCM bằng `RestClient` + `google-auth-library`, không kéo cả `firebase-admin` (kèm Firestore, Storage) vào VPS 4 GB.
- Khóa nằm trong `.env` trên VPS (`FIREBASE_KEY`, nội dung file JSON mã hóa base64), không vào git. Trống thì không đẩy.

**App** (phát hành 1.2.0+3)
- Thêm `firebase_core`, `firebase_messaging`. Đã build thử với mã hiện tại: được.
- Sau đăng nhập: xin quyền thông báo (Android 13 trở lên mới hỏi), gửi token. Gửi lại mỗi lần mở app và khi token đổi, nên đặt lại hay phục hồi demo xong chỉ cần mở app.
- Từ chối quyền: app chạy bình thường, chuông vẫn có.
- Kênh "Thông báo CampusStay" mức ưu tiên cao, tạo bằng vài dòng Kotlin trong `MainActivity`.
- App đang mở: tải lại dữ liệu, số trên chuông đổi ngay (câu 7.3).
- Đăng xuất hoặc hết phiên: hủy token trên máy. Mất mạng lúc đó thì thử lại khi app mở ở màn đăng nhập.

## 5. Việc của BA (khi tới PR 2 và lúc deploy)

1. Tạo dự án Firebase miễn phí, tắt Google Analytics; thêm app Android, package `bid.campusstay.app`. **Không cần khai báo SHA-1 / SHA-256.**
2. Tải `google-services.json`, đặt vào `mobile/android/app/`. File này chỉ định danh app, không phải khóa bí mật, được đưa vào git để CI build được.
3. Tạo khóa service account và tự chép lên VPS. **Đây là khóa bí mật: không gửi qua chat, không vào git.** Lúc đó sẽ có lệnh sẵn.

## 6. Kiểm thử và chia PR

- **PR 1, backend:** mỗi sự kiện ở mục 3 sinh đúng một dòng chuông; giao dịch rollback thì không đẩy; webhook gửi trùng chỉ báo một lần; `UNREGISTERED` xóa token, lỗi khác thì không; token đổi chủ; nhân viên không gọi được API; nội dung đổi mã cửa không chứa mã.
- **PR 2, app:** test gửi token sau đăng nhập, từ chối quyền, hủy token khi đăng xuất, chạm thông báo mở danh sách, đang mở thì tải lại.
- **Sau deploy:** thử trên A12 + VPS với app đang mở, chạy nền, và đã vuốt tắt; đổi tài khoản trên cùng máy. Sao lưu trước, phục hồi mốc demo sau.

## 7. Câu hỏi cho BA (đã trả lời: A cả năm)

**7.1. Báo gì khi nhận chuyển khoản?**
- **A (khuyên chọn):** báo cả ba trường hợp: đã đủ, còn thiếu bao nhiêu, hoặc trả trễ và sẽ được hoàn. Hai trường hợp sau là lúc sinh viên cần biết nhất.
- B: chỉ báo khi đã đủ.

**7.2. Có làm bảng hàng đợi gửi lại (outbox) như PDF không?**
- **A (khuyên chọn):** không. Nội dung đã lưu trong bảng `notifications`; gửi bằng hàng đợi trong bộ nhớ như email hiện nay. Điểm yếu: backend khởi động lại đúng lúc đang gửi thì mất thông báo đẩy đó, nhưng chuông vẫn còn.
- B: có. Chắc hơn, và là ý để trình bày với hội đồng; thêm cột trạng thái, tác vụ gửi lại và test, khoảng nửa ngày.

**7.3. App đang mở thì có hiện banner không?**
- **A (khuyên chọn):** không, chỉ đổi số trên chuông và tải lại màn hình. Khi demo, khóa màn hình là thấy banner.
- B: có. Thêm thư viện `flutter_local_notifications`.

**7.4. Chạm vào thông báo thì mở gì?**
- **A (khuyên chọn):** mở danh sách thông báo.
- B: mở đúng màn hình liên quan (hóa đơn, bảng kê…). Phải lưu thêm loại và mã đối tượng cho từng thông báo.

**7.5. Món được miễn bồi thường vẫn nằm trong danh sách "Đồ bị tính là hỏng hoặc mất". Sửa luôn vì đằng nào cũng phát hành app?**
- **A (khuyên chọn):** có, ghi rõ "Được miễn" ở món đó.
- B: để sang 2.1.

## 8. Không làm trong lát này (chuyển sang 2.1 nếu BA muốn)

Trong PDF, về thông báo:
- Thông báo trên trình duyệt cho nhân viên. Đang có màn "Việc cần làm"; làm thêm cần service worker, token theo nhân viên và xin quyền trình duyệt.
- Nhắc hạn hóa đơn trước 24 giờ. Nhắc nhận phòng đã có sẵn, trước hạn 3 ngày.
- iPhone: chưa có app iOS.

Trong PDF, không phải thông báo: sổ cái kép, ảnh tải thẳng lên R2, hàng đợi ảnh ngoại tuyến, PgBouncer và tải 4.000 người, tự động deploy.

Đã có trong v2, không làm lại: API chuông, tua giờ demo, đối chiếu ảnh, hoàn cọc, nhật ký chuỗi băm, sao lưu R2.
