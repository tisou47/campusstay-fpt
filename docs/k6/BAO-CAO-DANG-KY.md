# Báo cáo kiểm thử tải: đợt mở đăng ký phòng

- Ngày đo: 11/12/2026, 04:12–04:15 (giờ Việt Nam)
- Hệ thống: `https://campusstay.bid` (bản `main` sau lát 11, profile `demo`)
- Công cụ: k6 v2.4.0. Script `loadtest/registration.js`, chạy bằng `loadtest/run.sh`
- Đặc tả: [lát 12](../superpowers/specs/2026-12-11-lat-12-k6-dang-ky.md)
- Số liệu gốc: [do-2026-12-11/](do-2026-12-11/). Thư mục này có log chạy, hậu kiểm, số máy chủ và đầu ra k6 của từng bậc; bảng tổng hợp CPU theo từng mẫu ở `tong-hop.txt`.

## 1. Kết luận

1. **Đúng.** Kể cả khi 1.000 sinh viên bấm trong cùng 10 giây để tranh 500 suất, hệ thống bán đúng 250 suất nam và 250 suất nữ: không vượt, không sinh viên nào có hai đơn, không có phản hồi 5xx nào. Mọi khoản tiền gửi qua webhook đều gắn đúng một hóa đơn, và không hóa đơn nào bị cộng tiền hai lần.
2. **Nhanh tới đâu.** Tới 600 sinh viên (72 lượt tạo đơn mỗi giây ở đỉnh), bước tạo đơn có p95 là 329 ms, tính từ máy người dùng. Ở 1.000 sinh viên (161 lượt tạo đơn/giây ở đỉnh), p95 là 1,66 giây và p99 là 2,16 giây. Mục tiêu đặt trước (p95 ≤ 1 giây, p99 ≤ 2 giây ở 1.000 VU) **không đạt**, nhưng cũng không xa. Hệ thống chậm đi chứ không lỗi.
3. **Nút thắt là CPU của máy chủ 2 nhân**, không phải mạng. Số đo phía nginx gần bằng số đo phía k6. Trong đợt bấm của bậc 1.000, tổng CPU các container chạm khoảng 200% trên 200%: backend khoảng 1,2 nhân, Postgres 0,7 nhân, phần còn lại là cloudflared và nginx. Khi CPU đã bão hòa, yêu cầu phải xếp hàng và thời gian phản hồi tăng.

## 2. Cấu hình

| Thành phần | Cấu hình |
|---|---|
| Máy chủ | VPS Cloudzone, 2 vCPU, 4 GB RAM (3.916 MB dùng được), Ubuntu 24.04, swap 2 GB |
| Container | backend (Spring Boot 3, Java 21) giới hạn 1.536 MB, heap 50%; PostgreSQL 16: 768 MB; nginx: 128 MB; cloudflared: 128 MB. Tất cả dùng chung 2 nhân. |
| Backend | Một bản. Pool kết nối HikariCP mặc định 10. Tomcat mặc định 200 luồng. |
| Đường đi | máy đo → Cloudflare → Cloudflare Tunnel (HTTP/2) → nginx → backend → Postgres |
| Máy đo | Máy dev Windows 11, mạng gia đình. Tới Cloudflare: tải xuống khoảng 209 Mbit/s, tải lên khoảng 43 Mbit/s. Kết nối TLS tới campusstay.bid mất 86 ms, byte đầu tiên về sau 358 ms (đo khi không có tải). |

Bậc lớn nhất chỉ gửi đi khoảng 2,2 MB và nhận về khoảng 9 MB trong 25 giây, rất xa giới hạn băng thông của máy đo.

## 3. Kịch bản

Dữ liệu được nạp vào database demo bằng `loadtest/seed.sql`, tách hẳn khỏi dữ liệu mẫu:

- một kỳ `LOADTEST` đang mở đăng ký mới;
- một loại phòng riêng `LT_R10` (10 giường mỗi phòng), 25 phòng nam và 25 phòng nữ, tổng 500 giường: 250 suất nam, 250 suất nữ;
- 3.000 sinh viên ảo, nửa nam nửa nữ, chưa ai có đơn.

Mỗi sinh viên ảo (VU) dùng một token riêng và làm các bước sau:

1. `GET /api/v1/me/registration`: mở trang đăng ký. Mọi VU mở cùng lúc ngay khi bắt đầu.
2. Chờ tới "giờ mở" chung, tức 15 giây sau khi bắt đầu, cộng thêm một khoảng ngẫu nhiên từ 0 đến 10 giây.
3. `POST /api/v1/me/applications`: đăng ký loại phòng `LT_R10`. Kết quả hợp lệ chỉ có hai loại: 201 (giữ được suất) hoặc 409 `QUOTA_EXHAUSTED` (hết suất).
4. Nếu được 201: gọi `GET /api/v1/me/applications` và `GET /api/v1/me/invoices` để xem đơn và hóa đơn.
5. Một nửa số sinh viên giữ được suất sẽ trả tiền: gửi webhook SePay theo đúng định dạng thật (`Authorization: Apikey …`, nội dung `SEVQR <mã hóa đơn>`, đủ số tiền còn nợ).

Có bốn bậc tải: 100, 300, 600 và 1.000 VU, mỗi bậc là một lần đo riêng. Trước mỗi bậc, dữ liệu được đặt lại về trạng thái chưa ai đăng ký. Trước bậc đầu có một lượt khởi động 50 VU, không tính vào bảng, để JVM của backend kịp "làm nóng" (backend vừa khởi động lại khi đổi khóa webhook).

Ở bậc 100 và 300, số sinh viên mỗi giới tính chưa vượt 250, nên ai cũng giữ được suất. Từ bậc 600 mới có tranh chấp: 300 nam tranh 250 suất nam, 300 nữ tranh 250 suất nữ.

Ngưỡng k6 là bắt buộc: nếu vi phạm, k6 thoát với mã lỗi và `run.sh` dừng.

- `http_req_failed` = 0. Chỉ tính 5xx và lỗi mạng, vì 409 hết suất là một câu trả lời đúng.
- `create_valid` = 100%: mọi phản hồi của bước 3 là 201 hoặc 409 `QUOTA_EXHAUSTED`.
- `pay_valid` = 100%: mọi webhook trả tiền đều nhận 200.

Mục tiêu thời gian phản hồi được đặt **sau lần đo thử 100 VU** và trước khi đo thật. Ở lần đo thử, bước tạo đơn có p95 là 272 ms phía k6. Mục tiêu: ở 1.000 VU, bước tạo đơn có p95 ≤ 1.000 ms và p99 ≤ 2.000 ms, đo ở k6, tức là gồm cả đường đi qua Cloudflare.

## 4. Kết quả

### 4.1 Phía người dùng (k6)

Thời gian ghi theo dạng p50 / p95 / p99, đơn vị mili giây.

| VU | Yêu cầu | Yêu cầu/giây (TB) | 201 | 409 hết suất | Mã khác | 5xx + lỗi mạng | Trả tiền | Xem trang | **Tạo đơn** | Xem đơn, hóa đơn | Webhook |
|---:|---:|---:|---:|---:|---:|---:|---:|---|---|---|---|
| 100 | 442 | 17,6 | 100 | 0 | 0 | 0 | 42 | 857 / 1.133 / 1.149 | **139 / 193 / 331** | 122 / 172 / 344 | 127 / 154 / 173 |
| 300 | 1.341 | 52,7 | 300 | 0 | 0 | 0 | 141 | 1.169 / 1.846 / 1.932 | **135 / 225 / 298** | 118 / 141 / 178 | 123 / 153 / 194 |
| 600 | 2.451 | 97,6 | 500 | 100 | 0 | 0 | 251 | 1.460 / 2.737 / 3.014 | **149 / 329 / 394** | 123 / 204 / 247 | 130 / 181 / 214 |
| 1.000 | 3.261 | 129,7 | 500 | 500 | 0 | 0 | 261 | 1.717 / 3.177 / 3.413 | **494 / 1.658 / 2.163** | 541 / 1.633 / 2.187 | 378 / 1.122 / 1.362 |

Cột "Yêu cầu/giây (TB)" là trung bình trên cả 25 giây chạy, kể cả 15 giây chờ giờ mở. Tốc độ ở đỉnh xem ở bảng 4.2.

### 4.2 Phía máy chủ (log nginx, `$request_time`)

| VU | Tạo đơn/giây (đỉnh) | Tạo đơn p50 / p95 / p99 (ms) | Mọi yêu cầu p50 / p95 / p99 (ms) | 5xx |
|---:|---:|---|---|---:|
| 100 | 18 | 24 / 76 / 203 | 19 / 888 / 978 | 0 |
| 300 | 36 | 25 / 116 / 174 | 18 / 1.346 / 1.677 | 0 |
| 600 | 72 | 42 / 220 / 280 | 39 / 1.871 / 2.479 | 0 |
| 1.000 | 161 | 384 / 1.542 / 2.053 | 589 / 2.414 / 3.083 | 0 |

Ở tải thấp, số của k6 lớn hơn số của nginx khoảng 110 ms. Đó là thời gian đi qua mạng và Cloudflare. Ở 1.000 VU, hai số gần bằng nhau, nghĩa là phần thời gian tăng thêm nằm ở máy chủ.

### 4.3 Tài nguyên máy chủ (`docker stats`, khoảng 4,5 giây một mẫu)

CPU tính theo % của một nhân; máy có 2 nhân nên tối đa là 200%. Bảng dưới ghi mẫu có tổng CPU cao nhất trong đợt bấm của mỗi bậc. Mọi mẫu nằm trong `tong-hop.txt`.

| VU | Tổng CPU | Backend | Postgres | cloudflared | nginx | RAM backend | Kết nối Postgres |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 104% | 79% | 18% | 4% | 2% | 368 MB | 16 |
| 300 | 160% | 112% | 35% | 10% | 4% | 411 MB | 16 |
| 600 | 198% | 108% | 68% | 16% | 6% | 433 MB | 16 |
| 1.000 | 215%* | 122% | 74% | 13% | 6% | 476 MB | 16 |

\* Tổng vượt 200% một chút vì mỗi container được `docker stats` đo trong một khoảng thời gian hơi khác nhau. Cách đọc đúng: máy đã dùng hết 2 nhân.

- RAM của mọi container còn xa giới hạn.
- Số kết nối Postgres đứng yên ở 16 suốt các bậc: 10 kết nối của pool HikariCP, cộng các tiến trình nền của Postgres và phiên `psql` thu số liệu. Pool đã mở đủ 10 kết nối ngay từ lúc chưa có tải. Vì vậy con số này không cho biết yêu cầu có phải chờ kết nối hay không.

### 4.4 Mục tiêu thời gian phản hồi

| Tiêu chí (1.000 VU, bước tạo đơn, đo ở k6) | Mục tiêu | Đo được | Kết quả |
|---|---|---|---|
| p95 | ≤ 1.000 ms | 1.658 ms | Không đạt |
| p99 | ≤ 2.000 ms | 2.163 ms | Không đạt |
| 5xx | 0 | 0 | Đạt |

Ở 600 VU (p95 329 ms, p99 394 ms), mục tiêu đạt với khoảng cách lớn.

## 5. Hậu kiểm

`loadtest/verify.sql` chạy sau mỗi bậc và chỉ xét kỳ `LOADTEST`. Hạn giữ suất được so theo giờ nghiệp vụ, giống backend. Trên site demo, giờ này đang lùi khoảng 38 ngày so với giờ thật (mục 6).

Dưới đây là kết quả bậc 1.000 VU, chép nguyên văn. Các bậc khác cũng có mọi dòng vi phạm bằng 0 (xem [do-2026-12-11/](do-2026-12-11/)).

```
oversold|0
negative_remaining|0
multiple_active|0
invoice_without_application|0
application_without_invoice|0
tx_not_one_invoice|0
invoice_double_paid|0
paid_status_mismatch|0
info: holding|239
info: paid|261
info: transactions|261
info: held FEMALE / beds 250|250
info: held MALE / beds 250|250
info: beds|500
```

| Kiểm tra | Ý nghĩa |
|---|---|
| `oversold` | Theo từng (loại phòng, giới tính), số đơn đang giữ suất hoặc đã trả vượt số giường |
| `negative_remaining` | Suất còn lại âm |
| `multiple_active` | Một sinh viên có hơn một đơn còn hiệu lực trong kỳ |
| `invoice_without_application`, `application_without_invoice` | Hóa đơn không có đơn, hoặc đơn không có hóa đơn |
| `tx_not_one_invoice` | Giao dịch trả tiền không gắn với đúng một hóa đơn |
| `invoice_double_paid` | Số đã trả của hóa đơn khác tổng các giao dịch, vượt số phải trả, hoặc có hơn một giao dịch |
| `paid_status_mismatch` | Đơn ở trạng thái "đã trả, chờ xếp phòng" nhưng hóa đơn chưa ở trạng thái "đã trả", hoặc ngược lại |

Ở bậc 600 và 1.000, mỗi giới tính có đúng 250 đơn đang giữ suất trên 250 giường: suất được bán hết và không vượt. 261 giao dịch khớp với 261 đơn đã trả.

Truy vấn hậu kiểm đã được thử với dữ liệu sai cố ý (11 đơn cho 10 giường, giờ nghiệp vụ lùi 38 ngày như trên VPS). Cả `oversold` và `negative_remaining` đều báo 1.

## 6. Giới hạn của phép đo

- **Một máy đo, một IP.** Tải đến từ một máy, qua mạng gia đình. Băng thông chỉ dùng một phần nhỏ (mục 2), nhưng phép đo chưa phản ánh hàng nghìn kết nối đến từ nhiều nhà mạng khác nhau. Trong suốt các lần đo, Cloudflare không chặn hay thách đố lần nào.
- **Không đo đăng nhập OTP.** Đây là chủ ý, vì hai lý do:
  - Gmail chỉ gửi được khoảng 500 thư/ngày.
  - nginx giới hạn việc xin và nhập OTP ở 5 lần/phút cho mỗi IP, nên sẽ chặn k6 giống như chặn kẻ dò mã.

  Token của sinh viên ảo được ký ngay trên VPS bằng khóa của máy chủ (`loadtest/mint-tokens.py`), không qua API nào.
- **Bước xem trang khắc nghiệt hơn thực tế.** Mọi VU mở trang ở cùng một thời điểm, chứ không rải ra trong 10 giây như bước tạo đơn. Thời gian xem trang (p95 3,2 giây ở 1.000 VU) vì vậy là trường hợp xấu nhất.
- **Đo trên database demo**, cùng máy với site demo, vì VPS chỉ có một môi trường. Dữ liệu demo nhỏ (60 sinh viên mẫu). Database thật sau vài kỳ sẽ lớn hơn.
- **Mẫu tài nguyên thưa.** `docker stats` lấy khoảng 4,5 giây một mẫu, nên mỗi bậc chỉ có khoảng 6 mẫu. Đợt bấm kéo dài khoảng 10 giây và rơi vào 1–2 mẫu.
- **Các lần chạy trong ngày 11/12.** Có bốn lần chạy; báo cáo này dùng lần 4.
  1. Lần 1: đo thử 100 VU để đặt mục tiêu.
  2. Lần 2: script có lỗi khiến các vòng thu `docker stats` chạy chồng lên nhau trên VPS và làm nhiễu số đo tốc độ, nên kết quả bị loại.
  3. Lần 3: số sạch, nhưng khi review mới phát hiện `verify.sql` so hạn giữ suất với giờ thật. Trên demo, giờ nghiệp vụ lùi khoảng 38 ngày, nên mọi đơn đang giữ suất bị coi là đã hết hạn, và kiểm tra bán vượt khi đó chỉ đếm các đơn đã trả. Lần 3 chỉ chứng minh được tổng số đơn còn hiệu lực bằng 500, chưa chứng minh từng giới tính.
  4. Lần 4: chạy sau khi đã sửa và thử lại hậu kiểm.

  Cả bốn lần đều không có 5xx, và mọi ngưỡng k6 đều đạt. Số tốc độ của lần 3 và lần 4 gần nhau; ví dụ p95 tạo đơn ở 1.000 VU là 2,3 giây ở lần 3 và 1,7 giây ở lần 4. Mức dao động này cho thấy p95 ở bậc cao nhất chỉ nên đọc theo cỡ độ lớn ("khoảng 2 giây"), chưa phải một con số chính xác.

## 7. Đề xuất (chưa làm, vì lát này chỉ đo)

1. **CPU là giới hạn trực tiếp.** Nâng VPS lên 4 vCPU là cách rẻ và chắc nhất nếu cần nhanh hơn ở mức 1.000 người bấm trong 10 giây. Nên đo lại sau khi nâng.
2. **Giảm việc phải làm trong lúc giữ khóa suất.** Khóa theo nhóm suất (kỳ, loại phòng, giới tính) là cố ý: nó bảo đảm không bán vượt, và không nên bỏ. Nhưng hiện tại, trong lúc giữ khóa, mỗi đơn lại tính lại bảng suất của mọi loại phòng, trong khi chỉ cần một nhóm. Rút gọn truy vấn này sẽ bớt cả CPU lẫn thời gian chờ khóa.
3. **Trang đăng ký** là yêu cầu nặng nhất khi nhiều người mở cùng lúc. Có thể cache phần thông tin kỳ và loại phòng trong vài giây.
4. **Không tăng pool kết nối, không thêm PgBouncer** khi chưa có số đo cho thấy yêu cầu phải chờ kết nối. Trên máy đã bão hòa CPU, thêm kết nối chỉ làm tăng tranh chấp. Nếu cần kiểm chứng, bật số đo HikariCP (số luồng chờ, thời gian chờ) ở lần đo sau.
5. Nếu đợt đăng ký thật đông hơn khoảng 600 người trong 10 giây, có thể mở theo đợt (theo khóa học hoặc theo ngành). Đây là quyết định nghiệp vụ, không phải kỹ thuật.

## 8. Chạy lại

Xem `docs/TRIEN-KHAI.md`, mục 7. Tóm tắt: trên máy đo đã cài k6, chạy

```bash
K6="/c/Program Files/k6/k6.exe" bash loadtest/run.sh            # 100 300 600 1000
```

Script tự làm các bước: sao lưu, đổi tạm khóa webhook, nạp dữ liệu, đo từng bậc, hậu kiểm, trả khóa thật, đặt lại demo và xóa token.
