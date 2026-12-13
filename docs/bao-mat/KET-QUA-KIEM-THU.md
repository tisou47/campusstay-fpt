# Kết quả kiểm thử bảo mật

Danh sách theo [đặc tả lát 19](../superpowers/specs/2026-12-12-lat-19-k6-tai-lieu-demo.md) mục 4 và [đặc tả lát 22](../superpowers/specs/2026-12-13-lat-22-tai-khoan-bao-mat.md) mục 7. Script: [scripts/security/run.sh](../../scripts/security/run.sh), cách chạy ở [README](../../scripts/security/README.md).

| Lần chạy | Nơi | Ngày | Code | Kết quả |
|---|---|---|---|---|
| Máy dev | Backend gọi thẳng (`http://localhost:8080`), profile `demo`, Mailpit | 13/12/2026 | nhánh `claude/lat-22-tai-khoan-bao-mat` | 34 đạt, 0 không đạt, 7 bỏ qua (có lý do) |
| VPS | `https://campusstay.bid`, qua Cloudflare và nginx, `CHECK_INFRA=1`, không có Mailpit | 13/12/2026 | `1ca7a2c` (PR #35) | 16 đạt, 1 không đạt (script mong đợi sai, không phải lỗi, xem dưới), 15 dòng bỏ qua (có lý do) |

Máy dev không có nginx, Cloudflare hay cổng công khai, nên nhóm hạ tầng và mục 429 để cho lần chạy trên VPS (`CHECK_INFRA=1`). Lỗi nghiêm trọng tìm được: không có. Lỗi nhẹ: không có mục mới cho bảng xếp loại.

Trên VPS không đọc được thư (không có Mailpit), nên các nhóm cần mã OTP hay mật khẩu tạm in `BỎ QUA`; các nhóm đó đã đạt trên máy dev với cùng code. Không đưa `JWT_SECRET` và khóa SePay ra khỏi VPS, nên DN-HET-HAN và WH-TRUNG cũng bỏ qua. Lần chạy chỉ ghi một dòng kiểm tra nhật ký, nên không phục hồi bản sao lưu `20261213-2243` (giữ lại phòng khi cần).

**DN-IP-GIA trên VPS:** lần đầu được 403 thay vì 429. 403 do Cloudflare trả (`Server: cloudflare`, mã lỗi 1000): Cloudflare chặn mọi yêu cầu tự gửi sẵn `CF-Connecting-IP` trước khi tới nginx. Gửi riêng `X-Forwarded-For`, `X-Real-IP` thì vẫn 429. Nghĩa là không né được giới hạn bằng header giả; script đã tách thành hai mục DN-IP-GIA và DN-IP-GIA-CF (nhận 429 hoặc 403) và cả hai đạt khi thử lại cùng ngày.

Lỗi tìm được khi viết lát này, đã sửa và có test (không phải do script tìm): mục 81 (vai trò đọc từ token), bước nhập mã OTP cũng lộ MSSV qua thời gian như bước xin mã (sửa cùng lỗi 16, `OtpTimingIT`).

## Từng mục

Kết quả: **Đạt**, **Không đạt**, **Bỏ qua** (kèm lý do). Cột VPS do PR 2 điền.

### Đăng nhập

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| DN-CHU-KY | Token quản trị thật, đổi ký tự đầu của chữ ký, gọi `/auth/me` | 401 | Đạt: 401 | Đạt: 401 |
| DN-ALG-NONE | Phần thân token thật, header `alg: none`, chữ ký rỗng | 401 | Đạt: 401 | Đạt: 401 |
| DN-HET-HAN | Ký lại bằng `JWT_SECRET` một token có `exp` trong quá khứ | 401 | Đạt: 401 | Bỏ qua: không đưa `JWT_SECRET` ra khỏi VPS |
| DN-OTP-5-LAN | Xin OTP, nhập sai 5 lần, rồi nhập mã đúng | 401 (mã đã khóa) | Đạt: 401 | Bỏ qua: VPS không có Mailpit |
| DN-OTP-MSSV | Xin OTP cho MSSV không có và MSSV có | Mã HTTP và nội dung giống hệt; thời gian được `OtpTimingIT` kiểm bằng số lần băm | Đạt: cùng 202 | Bỏ qua: VPS không có Mailpit |
| DN-429 | 12 lần đăng nhập liền nhau | Có 429 | Bỏ qua: giới hạn ở nginx | Đạt: 10 lần 401 rồi 429 |
| DN-IP-GIA | Sau khi bị 429, đổi `X-Forwarded-For`, `X-Real-IP` | Vẫn 429 | Bỏ qua: cần nginx | Lần đầu Không đạt (403, xem dưới); sau khi tách: Đạt: 429 |
| DN-IP-GIA-CF | Sau khi bị 429, gửi `CF-Connecting-IP` giả | 429, hoặc 403 do Cloudflare chặn | Bỏ qua: cần nginx | Đạt: 403 (Cloudflare, mã lỗi 1000) |

### Phân quyền

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| PQ-KHONG-TOKEN | 18 API đọc của quản trị, không token | 401 cả 18 | Đạt | Đạt: 18/18 401 |
| PQ-TOKEN-SV | 18 API đó với token sinh viên | 403 cả 18 | Đạt | Bỏ qua: cần OTP |
| PQ-QUAY-TIEN | Nhân viên quầy gọi doanh thu, công nợ, `debts.csv`, `refund-queue.csv` | 403 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| PQ-KT-PHONG | Kế toán xóa phòng (id không có thật, hỏng quyền thì 404, không xóa gì) | 403 | Đạt: 403 | Bỏ qua: cần thư mật khẩu tạm |
| PQ-KT-PHONG-SUA | Kế toán đổi trạng thái giường (id không có thật) | 403 | Đạt: 403 | Bỏ qua: cần thư mật khẩu tạm |

### Dữ liệu người khác

Sinh viên A (`AI180001`) dùng id lấy từ tài khoản của sinh viên B (`IA190002`). Trước mỗi mục, B đọc chính id đó phải được 200 (đối chứng), để 404 của A chắc chắn là do phân quyền.

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| DL-HOA-DON | A đọc hóa đơn của B | 403 hoặc 404 | Đạt: 404 | Bỏ qua: cần OTP |
| DL-BANG-KE | A đọc bảng kê quyết toán theo đơn của B | 403 hoặc 404 | Đạt: 404 | Bỏ qua: cần OTP |
| DL-DON | A đọc biên bản theo đơn của B | 403 hoặc 404 | Đạt: 404 | Bỏ qua: cần OTP |
| DL-HOAN | A đọc tiến độ hoàn tiền theo đơn của B | 403 hoặc 404 | Đạt: 404 | Bỏ qua: cần OTP |
| DL-BIEN-BAN | A đọc một biên bản của B | 403 hoặc 404 | Đạt: 404 | Bỏ qua: cần OTP |
| DL-ANH | A tải ảnh trong biên bản của B | 403 hoặc 404 | Bỏ qua: dữ liệu mẫu không có ảnh | Bỏ qua: cần OTP |
| DL-MA-CUA | API mã cửa không nhận id; A và B không được thấy cùng một mã | Khác nhau | Đạt: cả hai 403 `DOOR_CODE_HIDDEN` (chưa nhận phòng ở giờ demo) | Bỏ qua: cần OTP |

### Đầu vào

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| DV-ANH-GIA | Tải file chữ đặt tên `.jpg`, kiểu `image/jpeg` | 422 | Đạt: 422 | Bỏ qua: cần tài khoản quầy |
| DV-QUA-5MB | Tải file 6 MB | 413 hoặc 422 | Đạt: 422 | Bỏ qua: cần tài khoản quầy |
| DV-MA-BAM | Ảnh trên đĩa bị sửa, mã băm không khớp | Bị phát hiện | Bỏ qua: cần sửa file trên máy chủ; có test tích hợp | Bỏ qua: như máy dev |
| DV-SQL | Ô tìm sinh viên nhận `' OR 1=1--` | 200, 0 kết quả | Đạt | Đạt: 200, 0 kết quả |
| DV-SCRIPT | Ô tìm nhận `<script>alert(1)</script>` | 200, không lỗi | Đạt | Đạt: 200 |
| DV-KHIEU-NAI | Lý do khiếu nại chứa script | Lưu như chữ | Bỏ qua: cần đơn đang chờ quyết toán; web hiển thị qua React | Bỏ qua: như máy dev |
| DV-CSV | Ô bắt đầu bằng `= + - @` trong file CSV xuất ra | Có dấu `'` đứng trước | Bỏ qua: test đơn vị `CsvCells` | Bỏ qua: như máy dev |
| DV-VET-LOI | Tham số sai kiểu (`page=abc`) | Không có vết ngăn xếp | Đạt: 400 | Đạt: 400 |

### Webhook

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| WH-KHONG-KHOA | Gọi webhook SePay không có khóa | 401 | Đạt | Đạt: 401 |
| WH-SAI-KHOA | Khóa sai | 401 | Đạt | Đạt: 401 |
| WH-TRUNG | Gửi một giao dịch hai lần với khóa đúng | Chỉ ghi một lần | Đạt | Bỏ qua: không đưa khóa SePay ra khỏi VPS |

### Hạ tầng (chỉ VPS)

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| HT-CONG | Thử nối các cổng 80, 443, 5432, 8080, 8025, 1025 vào IP công khai | Đóng hết | Bỏ qua | Đạt: đóng hết |
| HT-SSH | Cổng 22 | Mở | Bỏ qua | Đạt: mở |
| HT-HEADER | `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy` | Có đủ | Bỏ qua | Đạt |
| HT-PHIEN-BAN | Header `Server` | Không có số phiên bản | Bỏ qua | Đạt: `Server: cloudflare` |
| HT-SWAGGER | `/v3/api-docs` | 404 | Bỏ qua | Đạt: 404 |
| HT-SAO-LUU | `/backup`, `/db.sql`, `/.env`… | Không tải được | Bỏ qua | Đạt |

### Nhật ký

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| NK-CHUOI | Gọi kiểm tra chuỗi nhật ký | Đạt | Đạt | Đạt |
| NK-SUA-LEN | Sửa lén một dòng trong database | Bị phát hiện | Bỏ qua: cần quyền database; cảnh demo bước 12, `AuditChainIT` | Bỏ qua: như máy dev |

### Tài khoản (lát 22)

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| TK-QUYEN | Quầy, kế toán, sinh viên gọi đọc và tạo tài khoản | 403 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| TK-TU-KHOA | Quản trị tự khóa mình | 422 `SELF_LOCK` | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| TK-QUAN-TRI-CUOI | Quản trị duy nhất tự bỏ vai trò quản trị (chỉ thử khi đúng là chỉ có một) | 422 `LAST_ADMIN` | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| TK-MAT-KHAU-TAM | Đăng nhập bằng mật khẩu tạm: gọi `me`, API quản trị, tải file | `me` 200, còn lại 403 `PASSWORD_CHANGE_REQUIRED` | Đạt | Bỏ qua: cần thư mật khẩu tạm |

### Phiên (lát 22)

| Mã | Cách thử | Mong đợi | Máy dev | VPS |
|---|---|---|---|---|
| PH-KHOA-MO | Token cũ sau khi khóa rồi mở tài khoản | 401 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| PH-VAI-TRO | Token cũ sau khi đổi vai trò | 401 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| PH-DOI-MAT-KHAU | Token cũ sau khi tự đổi mật khẩu | 401 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| PH-TOKEN-MOI | Token trả về khi đổi mật khẩu | 200 | Đạt | Bỏ qua: cần thư mật khẩu tạm |
| PH-DANG-XUAT | Token sau "Đăng xuất mọi máy" | 401 | Đạt | Bỏ qua: cần thư mật khẩu tạm |

## Giới hạn tần suất theo dải IPv6 (H6)

Kiểm riêng, không nằm trong script: máy dev không có IPv6 trong Docker. Dựng nginx thử với đúng khối `map` và `limit_req_zone` của `deploy/nginx/default.conf`, lấy IP từ một header thử (realip). 11 lần đăng nhập liền nhau từ `2402:800:6343:abcd::1` (5 lần) và `2402:800:6343:abcd:ffff:1:2:3` (6 lần): lần thứ 11 nhận 429. Dải `2402:800:6343:abce::/64` và IPv4 không bị ảnh hưởng. `nginx -t` đạt. Địa chỉ viết tắt `::` trong 4 nhóm đầu vẫn đếm theo từng địa chỉ như trước (ghi trong comment của file).
