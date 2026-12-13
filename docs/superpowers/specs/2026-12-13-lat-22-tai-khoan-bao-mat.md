# Lát 22: tài khoản nhân viên, thu hồi phiên, kiểm thử bảo mật

Trạng thái: **BA duyệt 13/12/2026.** Mật khẩu: BA chọn A (13/12/2026).

Thuộc giai đoạn 1 của phiên bản 3 ([thiết kế](2026-12-13-phien-ban-3-giai-doan-1-design.md)). Mục tồn đọng lấy từ [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md): **T1, 61, 16, H6, T4**, cộng một lỗi mới tìm khi đọc code (mục 2). Quy tắc: BR-TK-01 tới 04 trong [danh mục](../../nghiep-vu/quy-tac.md).

## 1. Tiêu chí xong

1. Quản trị tạo được tài khoản cho từng nhân viên, gán vai trò, khóa, mở khóa, đặt lại mật khẩu trên web. Mỗi người tự đổi được mật khẩu của mình.
2. Khóa, mở khóa, đổi vai trò, đổi hoặc đặt lại mật khẩu, "đăng xuất mọi máy": **mọi token cũ của tài khoản đó hết hiệu lực ngay** ở yêu cầu kế tiếp.
3. Xin OTP bằng MSSV có thật và không có tốn thời gian như nhau.
4. nginx đếm giới hạn tần suất theo dải IPv6 /64.
5. Danh sách kiểm thử bảo mật ở đặc tả lát 19 mục 4 đã chạy trên `campusstay.bid`, có kết quả từng mục; lỗi nghiêm trọng đã sửa, có test.
6. App 1.2.1 đã cài vẫn chạy bình thường. Phiên app hiện có hết hạn một lần khi triển khai (mục 4.2); sinh viên đăng nhập lại bằng OTP.

## 2. Đang có gì, thiếu gì

- Tài khoản nằm ở bảng `users` (`UserAccount`): email, mật khẩu băm BCrypt, mảng vai trò, `enabled`. Năm vai trò ở `Role`.
- Chỉ có `BootstrapAdmin` tạo một tài khoản lúc khởi động từ `app.bootstrap-admin.*`. Không có API quản lý tài khoản.
- Token JWT ký HS256, có `sub` và `roles`. Phiên web 8 giờ, app 30 ngày. Mỗi yêu cầu kiểm `existsByIdAndEnabledTrue`, nên khóa có tác dụng ngay.
- **Lỗi mới (mã 81):** vai trò đọc từ token, không đọc lại từ database. Khi có màn Tài khoản, bớt vai trò của một người thì token cũ vẫn giữ quyền cũ tới 8 giờ, app tới 30 ngày. Thêm vào bảng xếp loại: Lỗi thật, BR-TK-01, lát 22.
- Đăng nhập nhân viên đã chạy băm giả khi email không có (`AuthService.dummyHash`). OTP thì chưa (lỗi 16).

## 3. Tài khoản nhân viên (T1)

### 3.1 Quy tắc

- Chỉ `SUPER_ADMIN` quản lý tài khoản. Tài khoản sinh viên không hiện ở màn này; sinh viên vẫn đi luồng nhập file và OTP.
- Tạo tài khoản: email, họ tên, một hoặc nhiều vai trò trong `DORM_STAFF`, `DORM_MANAGER`, `ACCOUNTANT`, `SUPER_ADMIN`. Email không trùng (đã chuẩn hóa chữ thường).
- **Không xóa**, chỉ khóa và mở khóa. Nhật ký kiểm toán và các bản ghi khác trỏ tới tài khoản.
- Luôn còn ít nhất một quản trị đang mở: không tự khóa mình, không bỏ vai trò `SUPER_ADMIN` của quản trị cuối cùng, không khóa quản trị cuối cùng.
- Mọi thao tác ghi qua `AuditService`: tạo, đổi vai trò, khóa, mở khóa, đặt lại mật khẩu, tự đổi mật khẩu, đăng xuất mọi máy. **Không ghi mật khẩu hay mã băm** vào nhật ký.

### 3.2 Mật khẩu **[BA chọn A]**

- **Tạo tài khoản và đặt lại** đều làm một việc: hệ thống sinh mật khẩu tạm ngẫu nhiên, gửi vào email của nhân viên ở nền (`BackgroundMail`), đặt cờ **phải đổi mật khẩu**. Quản trị không thấy mật khẩu tạm.
- Mật khẩu tạm sống 72 giờ. Quá hạn thì đăng nhập bị từ chối, quản trị đặt lại lần nữa.
- Đăng nhập bằng mật khẩu tạm thành công thì trả về token **chỉ dùng được cho API đổi mật khẩu** và `me`. Gọi API khác trả 403 `PASSWORD_CHANGE_REQUIRED`. Web chuyển thẳng sang màn đổi mật khẩu.
- Mật khẩu mới: tối thiểu 10 ký tự, không trùng mật khẩu tạm, không trùng email.
- Tự đổi mật khẩu phải nhập mật khẩu hiện tại.
- Email gửi mật khẩu tạm không có link đăng nhập kèm token; chỉ có địa chỉ `campusstay.bid`.
- **Rủi ro chấp nhận:** Gmail có thể đưa thư vào Spam. Thư ghi rõ người nhận nên kiểm Spam; quản trị đặt lại được nếu thư không tới.

### 3.3 Tài khoản demo

Mục đích: demo được "kế toán không làm được việc của quầy". `manager.tanuyen` giữ vai trò `SUPER_ADMIN`.

- **Máy dev:** dữ liệu mẫu profile `demo` thêm ba tài khoản quầy, quản lý, kế toán với email `@campusstay.test`, **không có mật khẩu**. Muốn dùng thì quản trị bấm "Đặt lại mật khẩu", thư tới Mailpit.
- **VPS:** site public nên không đưa mật khẩu nào vào repo. BA tự tạo ba tài khoản bằng màn Tài khoản, dùng email thật của mình, rồi lưu vào mốc demo. Việc tạo này cũng là cảnh demo của chính tính năng.

## 4. Thu hồi phiên (61, 81)

### 4.1 Cách làm

- Thêm cột `users.token_version` (số nguyên, mặc định 0) và claim `ver` vào token.
- Bộ lọc kiểm mỗi yêu cầu đổi từ `existsByIdAndEnabledTrue` sang **tài khoản mở và `token_version` bằng `ver`**. Vẫn một truy vấn theo khóa chính, không thêm kết nối.
- Tăng `token_version` khi: khóa, mở khóa, đổi vai trò, đặt lại mật khẩu, tự đổi mật khẩu, gọi "đăng xuất mọi máy".
- API mới `POST /api/v1/auth/logout-all` cho chính người gọi. Dùng được cho cả nhân viên và sinh viên. Nút trên app để giai đoạn 2.
- Tự đổi mật khẩu thành công trả về token mới, để người đang dùng không bị đẩy ra.

### 4.2 Token cũ khi triển khai

Token phát trước lát này không có `ver`. Coi thiếu `ver` là `ver = -1`, tức là **không hợp lệ**: mọi người đăng nhập lại một lần. Sinh viên trên app 1.2.1 thấy màn đăng nhập và nhận OTP như bình thường; app đã xử lý 401 bằng cách về màn đăng nhập (`mobile/lib/api_client.dart`, `onSessionLost`). Vẫn phải thử trên A12 trước khi triển khai. **[Senior]**

Lý do không cho token cũ chạy tiếp: token cũ chính là thứ lỗi 61 muốn thu hồi được.

## 5. OTP không lộ MSSV (16)

`OtpService.request`: khi MSSV không có hoặc tài khoản bị khóa, vẫn chạy một lần băm BCrypt với mã giả, như `AuthService` đang làm. Test đo thời gian không ổn định trên CI, nên test kiểm rằng **cả hai nhánh cùng gọi bộ băm đúng một lần** (bộ băm được bọc để đếm).

## 6. Giới hạn tần suất theo /64 (H6)

`deploy/nginx/default.conf`: thêm một `map` đổi địa chỉ IPv6 thành tiền tố /64 (4 nhóm đầu), IPv4 giữ nguyên. Ba `limit_req_zone` dùng khóa mới thay cho `$binary_remote_addr`. Kiểm bằng `nginx -t` và gọi thử từ hai địa chỉ cùng dải trên máy dev (Docker có IPv6), hoặc ghi rõ nếu máy dev không dựng được IPv6.

## 7. Kiểm thử bảo mật (T4)

Danh sách và nguyên tắc ở [đặc tả lát 19](2026-12-12-lat-19-k6-tai-lieu-demo.md) mục 4, giữ nguyên. Thêm hai nhóm cho phần mới của lát này:

| Nhóm | Mục |
|---|---|
| Tài khoản | Vai trò khác `SUPER_ADMIN` gọi API tài khoản bị 403; không khóa được quản trị cuối cùng; token dùng mật khẩu tạm chỉ gọi được đổi mật khẩu và `me` |
| Phiên | Sau khi khóa rồi mở, đổi vai trò, đổi mật khẩu, đăng xuất mọi máy: token cũ bị 401 |

- Viết thành script chạy lại được: `scripts/security/` (bash + curl), mỗi mục in `ĐẠT` hoặc `KHÔNG ĐẠT` và lý do. Không phá dữ liệu, không làm sập, không quét lỗ hổng tự động.
- Chạy trên máy dev trước, rồi trên `campusstay.bid` **sau khi lát này đã triển khai**, để kiểm cả phần mới.
- Trên VPS: sao lưu trước khi chạy, phục hồi sau khi chạy. Phép thử có ghi dữ liệu chỉ dùng tài khoản `LT…` riêng như lát 12. **Hỏi BA giờ chạy trước** (web có thể gián đoạn vài giây khi phục hồi).
- Kết quả ghi vào `docs/bao-mat/KET-QUA-KIEM-THU.md`: cách thử, mong đợi, kết quả thật, ngày chạy. Dùng lại cho Report 5.
- Lỗi nghiêm trọng (lộ dữ liệu, sai quyền, sai tiền) sửa trong lát này, có test. Lỗi nhẹ thêm vào bảng xếp loại với mã mới, gán lát 26.

## 8. Giao diện web (tối giản, giai đoạn 2 làm lại)

- Trang **Tài khoản** trong menu, chỉ hiện cho `SUPER_ADMIN`: bảng email, họ tên, vai trò, trạng thái, lần đăng nhập gần nhất; nút Tạo, Sửa vai trò, Khóa/Mở, Đặt lại mật khẩu. Theo kiểu Ant Design của `StudentsPage`.
- Trang **Đổi mật khẩu**: mở từ menu người dùng; tự mở khi đăng nhập bằng mật khẩu tạm.
- Mục "Đăng xuất mọi máy" trong menu người dùng.

## 9. API

Chỉ thêm, không đổi API cũ.

| Phương thức | Đường dẫn | Ai gọi |
|---|---|---|
| GET | `/api/v1/admin/accounts` | `SUPER_ADMIN` |
| POST | `/api/v1/admin/accounts` | `SUPER_ADMIN` |
| PATCH | `/api/v1/admin/accounts/{id}` (vai trò, họ tên) | `SUPER_ADMIN` |
| POST | `/api/v1/admin/accounts/{id}/lock`, `/unlock`, `/reset-password` | `SUPER_ADMIN` |
| POST | `/api/v1/auth/change-password` | Người đã đăng nhập |
| POST | `/api/v1/auth/logout-all` | Người đã đăng nhập |

`POST /api/v1/auth/login` trả thêm trường `passwordChangeRequired`. Tên trường và mã lỗi chi tiết do người làm quyết, theo kiểu `ApiError` hiện có.

## 10. Dữ liệu

Migration `V18`: thêm vào `users` các cột `full_name`, `token_version`, `password_change_required`, `temp_password_expires_at`, `last_login_at`. Không đổi cột cũ. `BootstrapAdmin` giữ nguyên cách tạo tài khoản đầu tiên.

## 11. Kiểm thử và chia PR

- Test tích hợp cho mọi quy tắc ở 3.1, 3.2, 4.1, 4.2 và lỗi 16; test web cho trang Tài khoản và Đổi mật khẩu.
- **PR 1:** T1, 61, 81, 16, H6 và script kiểm thử bảo mật chạy trên máy dev.
- **PR 2:** kết quả kiểm thử trên `campusstay.bid` và các bản sửa lỗi tìm được. Làm sau khi BA đồng ý triển khai PR 1 và chọn giờ chạy.

## 12. Không làm trong lát này

Quên mật khẩu tự phục vụ (BA không chọn C); xác thực hai lớp; chính sách hết hạn mật khẩu; đăng nhập bằng FeID; nút đăng xuất mọi máy trên app; danh sách phiên đang mở theo từng máy.

## 13. Quyết định senior tự đưa ra (BA kiểm)

1. Token cũ không có `ver` bị coi là hết hiệu lực khi triển khai: mọi người đăng nhập lại một lần (4.2).
2. Mật khẩu tạm sống 72 giờ; mật khẩu tối thiểu 10 ký tự.
3. Token dùng mật khẩu tạm chỉ gọi được đổi mật khẩu và `me`.
4. Không xóa tài khoản; luôn còn một quản trị đang mở.
5. Ba tài khoản demo theo vai trò: dev có sẵn trong seed nhưng không có mật khẩu; VPS do BA tự tạo, không mật khẩu nào nằm trong repo.
6. Kiểm thử bảo mật trên VPS chạy sau khi đã triển khai lát này, chia thành PR 2.
