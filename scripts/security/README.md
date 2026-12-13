# Kiểm thử bảo mật

`run.sh` chạy danh sách ở [đặc tả lát 19](../../docs/superpowers/specs/2026-12-12-lat-19-k6-tai-lieu-demo.md) mục 4 và hai nhóm của [đặc tả lát 22](../../docs/superpowers/specs/2026-12-13-lat-22-tai-khoan-bao-mat.md) mục 7. Kết quả ghi ở [docs/bao-mat/KET-QUA-KIEM-THU.md](../../docs/bao-mat/KET-QUA-KIEM-THU.md).

Mỗi mục in một dòng `ĐẠT`, `KHÔNG ĐẠT` hoặc `BỎ QUA`, kèm mã mục và lý do. Có `KHÔNG ĐẠT` thì mã thoát là 1.

## Nguyên tắc

- Không phá dữ liệu. Phép thử quyền ghi dùng id không có thật (`999999999`): nếu phân quyền hỏng thì trả 404, không xóa gì.
- Phép thử có ghi dữ liệu chỉ tạo tài khoản nhân viên `lt-…@campusstay.test` và khóa lại khi xong (tài khoản không xóa được). Sinh viên thử dùng MSSV `LT…` riêng.
- Không làm sập, không quét lỗ hổng tự động. Phép thử 429 chỉ gửi 12 yêu cầu đăng nhập.

## Cần có

`bash`, `curl`, `openssl`. Không cần `jq`.

## Biến môi trường

| Biến | Bắt buộc | Ý nghĩa |
|---|---|---|
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Có | Tài khoản `SUPER_ADMIN` |
| `STUDENT_A`, `STUDENT_B` | Không | Hai MSSV khác phòng, B nên đã có đơn, hóa đơn, biên bản có ảnh. Thiếu thì bỏ qua nhóm "Dữ liệu người khác" |
| `OTP_SOURCE` | Không | `mailpit` (mặc định): đọc mã OTP và mật khẩu tạm ở Mailpit. Giá trị khác: bỏ qua các nhóm cần đọc thư |
| `MAILPIT` | Không | Địa chỉ Mailpit, mặc định `http://localhost:8025` |
| `JWT_SECRET` | Không | Có thì thử token hết hạn mà chữ ký đúng |
| `SEPAY_KEY` | Không | Có thì thử webhook gửi trùng |
| `CHECK_INFRA`, `HOST_IP` | Không | `CHECK_INFRA=1` chạy nhóm hạ tầng và giới hạn tần suất (cần nginx, chỉ có trên VPS); `HOST_IP` là IP công khai của VPS |

## Chạy trên máy dev

```bash
docker compose up -d postgres mailpit
cd backend && ./mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" \
  "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=$ADMIN_EMAIL --app.bootstrap-admin.password=$ADMIN_PASSWORD"
# cửa sổ khác:
ADMIN_EMAIL=… ADMIN_PASSWORD=… STUDENT_A=SE180001 STUDENT_B=SE180002 scripts/security/run.sh http://localhost:8080
```

Máy dev gọi thẳng backend, không qua nginx, nên nhóm hạ tầng và mục 429 in `BỎ QUA`.

Script chờ 61 giây giữa hai lần xin OTP cho cùng sinh viên (giới hạn gửi lại 60 giây).

## Trên VPS

Hỏi BA giờ chạy, sao lưu trước. Quản trị tự nhập mật khẩu; VPS không có Mailpit nên đặt `OTP_SOURCE=none`, `CHECK_INFRA=1`, `HOST_IP=<IP VPS>`. Nếu script chỉ đọc (không tạo tài khoản) thì không cần phục hồi sau. Lần chạy 13/12/2026: xem kết quả.
