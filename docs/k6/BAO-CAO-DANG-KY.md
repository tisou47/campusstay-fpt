# Báo cáo kiểm thử tải: đợt mở đăng ký phòng

- Ngày đo: 11/12/2026, 04:00–04:02 (giờ Việt Nam)
- Hệ thống: `https://campusstay.bid` (bản `main` sau lát 11, profile `demo`)
- Công cụ: k6 v2.4.0. Script `loadtest/registration.js`, chạy bằng `loadtest/run.sh`
- Đặc tả: [lát 12](../superpowers/specs/2026-12-11-lat-12-k6-dang-ky.md)
- Số liệu gốc: [do-2026-12-11/](do-2026-12-11/) (log chạy, hậu kiểm, số máy chủ, đầu ra k6 từng bậc)

## 1. Kết luận

1. **Đúng.** Ở cả bốn bậc tải, kể cả 1.000 sinh viên bấm trong cùng 10 giây để tranh 500 suất, hệ thống bán đúng 500 suất: không vượt, không sinh viên nào có hai đơn, không phản hồi 5xx. Mọi khoản tiền gửi qua webhook đều gắn đúng một hóa đơn và không hóa đơn nào bị cộng tiền hai lần.
2. **Nhanh tới đâu.** Tới 600 sinh viên (khoảng 72 lượt tạo đơn mỗi giây ở đỉnh), bước tạo đơn có p95 là 286 ms tính từ máy người dùng. Ở 1.000 sinh viên (151 lượt tạo đơn/giây ở đỉnh), p95 tăng lên 2,3 giây. Mục tiêu đặt trước (p95 ≤ 1 giây ở 1.000 VU) **không đạt**. Hệ thống không lỗi mà chậm đi: yêu cầu phải xếp hàng ở phía máy chủ.
3. **Nút thắt** nằm ở máy chủ, không nằm ở mạng: số đo phía nginx gần bằng số đo phía k6. CPU chưa bão hòa (backend trung bình 0,5 nhân trên 2 nhân, đỉnh khoảng 1 nhân), và số kết nối Postgres đứng ở 16 suốt các bậc. Giải thích hợp lý nhất là yêu cầu xếp hàng chờ một trong 10 kết nối của pool HikariCP (mặc định), cộng với khóa theo nhóm suất: mọi đơn cùng (kỳ, loại phòng, giới tính) được xử lý lần lượt, và đây chính là cơ chế bảo đảm không bán vượt. Mục 7 nêu cách kiểm chứng và các bước đề xuất.

## 2. Cấu hình

| Thành phần | Cấu hình |
|---|---|
| Máy chủ | VPS Cloudzone, 2 vCPU, 4 GB RAM (3.916 MB dùng được), Ubuntu 24.04, swap 2 GB |
| Container | backend (Spring Boot 3, Java 21) giới hạn 1.536 MB, heap 50%; PostgreSQL 16 768 MB; nginx 128 MB; cloudflared 128 MB |
| Backend | Một bản. Pool kết nối HikariCP mặc định 10. Tomcat mặc định 200 luồng |
| Đường đi | máy đo → Cloudflare → Cloudflare Tunnel (HTTP/2) → nginx → backend → Postgres |
| Máy đo | Máy dev Windows 11, mạng gia đình. Tới Cloudflare: tải xuống khoảng 209 Mbit/s, tải lên khoảng 43 Mbit/s. Kết nối TLS tới campusstay.bid mất 86 ms, byte đầu tiên về sau 358 ms (đo lúc không tải) |

Lưu lượng của bậc lớn nhất chỉ khoảng 2,2 MB gửi đi và 9 MB nhận về trong 25 giây, rất xa giới hạn băng thông của máy đo.

## 3. Kịch bản

Dữ liệu (`loadtest/seed.sql`) được nạp vào database demo, tách hẳn khỏi dữ liệu mẫu:

- Một kỳ `LOADTEST` đang mở đăng ký mới.
- Loại phòng riêng `LT_R10` (10 giường mỗi phòng), 25 phòng nam và 25 phòng nữ, tổng 500 giường: 250 suất nam, 250 suất nữ.
- 3.000 sinh viên ảo, nửa nam nửa nữ, chưa có đơn.

Mỗi sinh viên ảo (VU) dùng một token riêng, và làm các bước sau:

1. `GET /api/v1/me/registration`: mở trang đăng ký. Mọi VU mở cùng lúc ngay khi bắt đầu.
2. Chờ tới "giờ mở" chung (15 giây sau khi bắt đầu), cộng thêm một khoảng ngẫu nhiên 0–10 giây.
3. `POST /api/v1/me/applications`: đăng ký loại phòng `LT_R10`. Kết quả hợp lệ chỉ có 201 (giữ được suất) hoặc 409 `QUOTA_EXHAUSTED` (hết suất).
4. Nếu được 201: `GET /api/v1/me/applications` và `GET /api/v1/me/invoices` để xem đơn và hóa đơn.
5. Một nửa số sinh viên giữ được suất trả tiền: gửi webhook SePay đúng định dạng thật (`Authorization: Apikey …`, nội dung `SEVQR <mã hóa đơn>`, đủ số tiền còn nợ).

Bậc tải là 100, 300, 600 và 1.000 VU; mỗi bậc là một lần đo riêng. Trước mỗi bậc, dữ liệu được đặt lại về trạng thái chưa ai đăng ký. Trước các bậc có một lượt khởi động 50 VU, không tính vào bảng, để JVM của backend (vừa khởi động lại khi đổi khóa webhook) đã được "làm nóng". Ở bậc 100 và 300, số sinh viên mỗi giới tính chưa vượt 250, nên ai cũng giữ được suất. Từ bậc 600 mới có tranh chấp: 300 nam tranh 250 suất nam, 300 nữ tranh 250 suất nữ.

Ngưỡng k6 bắt buộc (k6 thoát với mã lỗi nếu vi phạm):

- `http_req_failed` = 0. Chỉ tính 5xx và lỗi mạng, vì 409 hết suất là câu trả lời đúng.
- `create_valid` = 100%: mọi phản hồi của bước 3 là 201 hoặc 409 `QUOTA_EXHAUSTED`.
- `pay_valid` = 100%: mọi webhook trả tiền nhận 200.

Mục tiêu thời gian phản hồi được đặt **sau lần đo thử 100 VU** (bước tạo đơn lúc đó có p95 là 272 ms phía k6) và trước khi đo thật: ở 1.000 VU, bước tạo đơn có p95 ≤ 1.000 ms và p99 ≤ 2.000 ms, đo ở k6 (tức là gồm cả đường đi qua Cloudflare).

## 4. Kết quả

### 4.1 Phía người dùng (k6)

Thời gian theo dạng p50 / p95 / p99, đơn vị mili giây.

| VU | Yêu cầu | Yêu cầu/giây (TB) | 201 | 409 hết suất | Mã khác | 5xx + lỗi mạng | Trả tiền | Xem trang | **Tạo đơn** | Xem đơn, hóa đơn | Webhook |
|---:|---:|---:|---:|---:|---:|---:|---:|---|---|---|---|
| 100 | 450 | 17,7 | 100 | 0 | 0 | 0 | 50 | 679 / 938 / 946 | **143 / 175 / 397** | 131 / 146 / 290 | 134 / 149 / 156 |
| 300 | 1.356 | 53,1 | 300 | 0 | 0 | 0 | 156 | 1.104 / 1.739 / 1.861 | **144 / 204 / 229** | 127 / 149 / 169 | 132 / 156 / 172 |
| 600 | 2.447 | 97,4 | 500 | 100 | 0 | 0 | 247 | 1.126 / 2.474 / 2.750 | **153 / 286 / 351** | 131 / 179 / 231 | 137 / 187 / 221 |
| 1.000 | 3.251 | 128,4 | 500 | 500 | 0 | 0 | 251 | 2.193 / 3.490 / 3.792 | **810 / 2.339 / 2.895** | 763 / 2.203 / 2.866 | 636 / 1.562 / 1.881 |

"Yêu cầu/giây (TB)" là trung bình trên cả 25 giây chạy, gồm 15 giây chờ giờ mở. Tốc độ ở đỉnh nằm ở bảng 4.2.

### 4.2 Phía máy chủ (log nginx, `$request_time`)

| VU | Tạo đơn/giây (đỉnh) | Tạo đơn p50 / p95 / p99 (ms) | Mọi yêu cầu p50 / p95 / p99 (ms) | 5xx |
|---:|---:|---|---|---:|
| 100 | 17 | 23 / 51 / 282 | 18 / 726 / 818 | 0 |
| 300 | 37 | 26 / 81 / 110 | 18 / 1.214 / 1.500 | 0 |
| 600 | 72 | 35 / 160 / 199 | 28 / 1.564 / 2.255 | 0 |
| 1.000 | 151 | 689 / 2.216 / 2.775 | 893 / 2.812 / 3.376 | 0 |

Ở tải thấp, số của k6 lớn hơn số của nginx khoảng 120 ms. Đó là thời gian đi qua mạng và Cloudflare. Ở 1.000 VU hai số gần bằng nhau, nghĩa là thời gian tăng thêm nằm ở máy chủ.

### 4.3 Tài nguyên máy chủ (`docker stats`, khoảng 4 giây một mẫu)

CPU tính theo % của một nhân; máy có 2 nhân nên tối đa là 200%.

| VU | Backend CPU TB / đỉnh | Backend RAM | Postgres CPU TB / đỉnh | Postgres RAM | Kết nối Postgres (đỉnh) |
|---:|---|---:|---|---:|---:|
| 100 | 27% / 82% | 360 MB | 12% / 46% | 79 MB | 16 |
| 300 | 53% / 118% | 416 MB | 14% / 33% | 87 MB | 16 |
| 600 | 51% / 110% | 438 MB | 18% / 48% | 92 MB | 16 |
| 1.000 | 50% / 96% | 474 MB | 35% / 70% | 92 MB | 16 |

nginx dùng tối đa 7% CPU và cloudflared 9%. RAM của mọi container còn xa giới hạn.

### 4.4 Mục tiêu thời gian phản hồi

| Tiêu chí (1.000 VU, bước tạo đơn, đo ở k6) | Mục tiêu | Đo được | Kết quả |
|---|---|---|---|
| p95 | ≤ 1.000 ms | 2.339 ms | Không đạt |
| p99 | ≤ 2.000 ms | 2.895 ms | Không đạt |
| 5xx | 0 | 0 | Đạt |

Ở 600 VU (p95 286 ms, p99 351 ms) mục tiêu đạt với khoảng cách lớn.

## 5. Hậu kiểm

`loadtest/verify.sql` chạy sau mỗi bậc, chỉ xét kỳ `LOADTEST`. Bảng dưới là kết quả bậc 1.000 VU, chép nguyên văn. Các bậc khác cũng có mọi dòng vi phạm bằng 0 (xem [do-2026-12-11/](do-2026-12-11/)).

```
oversold|0
negative_remaining|0
multiple_active|0
invoice_without_application|0
application_without_invoice|0
tx_not_one_invoice|0
invoice_double_paid|0
paid_status_mismatch|0
info: holding|249
info: paid|251
info: transactions|251
info: beds|500
```

| Kiểm tra | Ý nghĩa |
|---|---|
| `oversold` | Số đơn đang giữ suất hoặc đã trả theo (loại phòng, giới tính) vượt số giường |
| `negative_remaining` | Suất còn lại âm |
| `multiple_active` | Một sinh viên có hơn một đơn còn hiệu lực trong kỳ |
| `invoice_without_application`, `application_without_invoice` | Hóa đơn không có đơn, hoặc đơn không có hóa đơn |
| `tx_not_one_invoice` | Giao dịch trả tiền không gắn với đúng một hóa đơn |
| `invoice_double_paid` | Số đã trả của hóa đơn khác tổng các giao dịch, vượt số phải trả, hoặc có hơn một giao dịch |
| `paid_status_mismatch` | Trạng thái đơn "đã trả, chờ xếp phòng" không khớp trạng thái hóa đơn "đã trả" |

Ở bậc 1.000: 249 + 251 = 500 đơn còn hiệu lực, đúng bằng 500 giường. 251 giao dịch khớp 251 đơn đã trả.

Truy vấn này đã được thử với dữ liệu sai cố ý (11 đơn cho 10 giường): `oversold` và `negative_remaining` đều báo 1.

## 6. Giới hạn của phép đo

- **Một máy đo, một IP.** Tải đến từ một máy qua mạng gia đình. Băng thông dùng rất ít so với khả năng (mục 2), nhưng kết quả chưa phản ánh hàng nghìn kết nối từ nhiều nhà mạng khác nhau. Cloudflare không chặn hay thách đố lần nào trong suốt các lần đo.
- **Không đo đăng nhập OTP.** Đây là chủ ý. Gmail chỉ gửi khoảng 500 thư/ngày, và nginx giới hạn xin/nhập OTP 5 lần/phút theo IP, nên sẽ chặn k6 đúng như chặn kẻ dò mã. Token của sinh viên ảo được ký ngay trên VPS bằng khóa của máy chủ (`loadtest/mint-tokens.py`), không qua API nào.
- **Bước xem trang khắc nghiệt hơn thực tế.** Mọi VU mở trang ở cùng một thời điểm, chứ không rải trong 10 giây như bước tạo đơn. Vì vậy thời gian xem trang (p95 3,5 giây ở 1.000 VU) là trường hợp xấu nhất.
- **Đo trên database demo**, cùng máy với site demo, vì VPS chỉ có một môi trường. Dữ liệu demo nhỏ (60 sinh viên mẫu). Database thật sau vài kỳ sẽ lớn hơn.
- **Mẫu tài nguyên thưa.** `docker stats` lấy mẫu khoảng 4 giây một lần, nên mỗi bậc có khoảng 6 mẫu. Con số đỉnh có thể bỏ sót những đỉnh ngắn.
- **Thứ tự các lần chạy.** Ngày 11/12 có ba lần chạy. Lần 1 là lần đo thử 100 VU, dùng để đặt mục tiêu. Lần 2 đo đủ bốn bậc và cũng đạt mọi kiểm tra đúng-sai, nhưng lúc đó script có lỗi để các vòng thu `docker stats` chạy chồng lên nhau trên VPS. Số đo tốc độ của lần 2 vì vậy bị nhiễu (p95 tạo đơn ở 600 VU là 1,3 giây) nên bị loại. Lỗi được sửa, và lần 3 là lần đo sạch dùng trong báo cáo này.

## 7. Đề xuất (chưa làm, vì lát này chỉ đo)

1. **Kiểm chứng nút thắt** trước khi sửa gì: bật số đo HikariCP (số luồng chờ kết nối, thời gian chờ) và đo lại bậc 1.000 VU. Nếu thời gian chờ kết nối chiếm phần lớn độ trễ, tăng pool từ 10 lên khoảng 20 rồi đo lại. Máy còn dư CPU, Postgres mới dùng 16 kết nối.
2. **PgBouncer chưa cần.** Theo thiết kế §9, PgBouncer chỉ thêm khi số đo cho thấy Postgres thiếu kết nối. Số đo cho thấy điều ngược lại: chỉ có một bản backend, dùng 16 kết nối.
3. Khóa theo nhóm suất là cố ý (nó bảo đảm không bán vượt) và không nên bỏ. Nếu cần nhanh hơn ở đúng nhóm suất đông nhất, có thể rút ngắn phần việc làm trong lúc giữ khóa: hiện mỗi đơn tính lại bảng suất của mọi loại phòng, trong khi chỉ cần một nhóm.
4. Với quy mô ký túc xá vài nghìn chỗ, nếu đợt đăng ký thật đông hơn 600 người trong 10 giây, có thể mở theo đợt (theo khóa hoặc theo ngành). Đây là quyết định nghiệp vụ, không phải kỹ thuật.

## 8. Chạy lại

Xem `docs/TRIEN-KHAI.md`, mục 7. Tóm tắt: trên máy đo đã cài k6, chạy

```bash
K6="/c/Program Files/k6/k6.exe" bash loadtest/run.sh            # 100 300 600 1000
```

Script tự sao lưu, đổi tạm khóa webhook, nạp dữ liệu, đo từng bậc, hậu kiểm, trả khóa thật, đặt lại demo và xóa token.
