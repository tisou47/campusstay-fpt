# Báo cáo kiểm thử tải: ngày nhận phòng

- Ngày đo: 15/12/2026, 20:12–20:27 (giờ Việt Nam); đo thử một bậc lúc 20:07
- Hệ thống: `https://campusstay.bid` (bản `main` `8d35b36`, profile `demo`)
- Công cụ: k6 v2.4.0. Script `loadtest/checkin.js`, chạy bằng `loadtest/run-checkin.sh`
- Đặc tả: [lát 33](../superpowers/specs/2026-12-15-lat-33-do-tai.md), yêu cầu NFR-08
- Số liệu gốc: [do-2026-12-15/nhan-phong/](do-2026-12-15/nhan-phong/) và lượt đo thử [nhan-phong-thu/](do-2026-12-15/nhan-phong-thu/)

## 1. Kết luận

1. **Đạt ngưỡng NFR-08.** Với 300 sinh viên nhận phòng trong 3 phút, máy chủ xử lý cả ba bước dưới 40 ms ở p95, so với ngưỡng 1.000 ms. Cả 300 người nhận phòng xong, không có lỗi 5xx nào.
2. **Dữ liệu đúng.** Không giường nào có hai người, không biên bản nào thiếu ảnh hay lẫn ảnh của người khác. Cả 1.403 ảnh trên đĩa khớp mã băm trong database.
3. **Máy chủ còn dư nhiều.** Ở bậc 300, mẫu CPU cao nhất là 81% trên 200%. Phần sinh viên phải chờ nằm ở đường mạng, nhất là lúc gửi ảnh.

## 2. Cấu hình

| Thành phần | Cấu hình |
|---|---|
| Máy chủ | VPS 2 vCPU, 4 GB RAM; backend giới hạn 1.536 MB, PostgreSQL 16: 768 MB, nginx và cloudflared: 128 MB mỗi container |
| Đường đi | máy đo → Cloudflare → Cloudflare Tunnel (HTTP/2) → nginx → backend → Postgres |
| Máy đo | Máy dev Windows 11, Wi-Fi nối vào **mạng phát từ điện thoại** |

Kế hoạch là đo từ mạng nhà. Chỉ sau khi đo mới phát hiện máy đang dùng mạng điện thoại. Ngưỡng NFR-08 tính thời gian xử lý của máy chủ nên kết luận không đổi, nhưng thời gian phía người dùng ở mục 4.2 chịu ảnh hưởng của mạng này.

## 3. Kịch bản

`loadtest/checkin-seed.sql` nạp vào database demo một tòa, một kỳ và sinh viên ảo riêng, đã có phòng và chờ nhận. Mỗi sinh viên ảo làm đúng các bước app gọi:

1. Mở app: 11 yêu cầu đọc.
2. Bấm nhận phòng.
3. Xem mã cửa.
4. Gửi 2 ảnh, mỗi ảnh 500 KB.
5. Nộp biên bản nhận phòng.

Sau mỗi lần ghi, app tải lại dữ liệu như thật. Trong một bậc, sinh viên bắt đầu rải đều ngẫu nhiên trong 180 giây. Có bốn bậc: 50, 100, 200 và 300 người, mỗi bậc dùng sinh viên mới. Trước đó có một lượt làm nóng 50 người trong 30 giây, không tính vào bảng.

**Ngưỡng** được BA duyệt và ghi vào Report 3 trước khi đo: ở bậc 300, nhận phòng, xem mã cửa và nộp biên bản đều có p95 ≤ 1.000 ms phía máy chủ; không có 5xx; cả 300 người nhận phòng xong.

## 4. Kết quả

### 4.1 Phía máy chủ (log nginx, `$upstream_response_time`)

Thời gian ghi theo dạng p50 / p95 / p99, đơn vị mili giây. Đây là phần của backend, không gồm thời gian gửi ảnh.

| Sinh viên | Xong | 5xx | **Nhận phòng** | **Xem mã cửa** | Lưu ảnh | **Nộp biên bản** | Mọi lượt đọc |
|---:|---:|---:|---|---|---|---|---|
| 50 | 50 | 0 | 13 / 23 / 27 | 12 / 18 / 29 | 25 / 34 / 43 | 18 / 30 / 34 | 9 / 21 / 27 |
| 100 | 100 | 0 | 11 / 17 / 22 | 9 / 19 / 29 | 24 / 34 / 39 | 17 / 25 / 28 | 9 / 20 / 27 |
| 200 | 200 | 0 | 11 / 31 / 47 | 10 / 25 / 40 | 22 / 36 / 58 | 17 / 34 / 48 | 10 / 30 / 65 |
| 300 | 300 | 0 | 11 / **28** / 50 | 9 / **23** / 35 | 22 / 43 / 62 | 17 / **37** / 52 | 10 / 28 / 45 |

| Tiêu chí ở bậc 300 | Ngưỡng | Đo được | Kết quả |
|---|---|---|---|
| Nhận phòng, p95 | ≤ 1.000 ms | 28 ms | Đạt |
| Xem mã cửa, p95 | ≤ 1.000 ms | 23 ms | Đạt |
| Nộp biên bản, p95 | ≤ 1.000 ms | 37 ms | Đạt |
| Lỗi 5xx | 0 | 0 | Đạt |
| Nhận phòng xong | 300 | 300 | Đạt |

### 4.2 Phía người dùng (k6, qua mạng điện thoại)

| Sinh viên | Yêu cầu | Lỗi | Nhận phòng | Xem mã cửa | Gửi một ảnh | Nộp biên bản | Cả hành trình |
|---:|---:|---:|---|---|---|---|---|
| 50 | 2.062 | 0 | 185 / 328 / 493 | 185 / 346 / 528 | 1.266 / 2.672 / 3.567 | 188 / 385 / 594 | 5.170 / 9.289 / 9.393 |
| 100 | 4.125 | 0 | 226 / 595 / 743 | 238 / 627 / 981 | 2.135 / 7.451 / 13.176 | 231 / 637 / 1.160 | 8.954 / 18.343 / 31.980 |
| 200 | 8.250 | 0 | 331 / 683 / 906 | 299 / 678 / 918 | 3.035 / 13.274 / 21.020 | 318 / 642 / 815 | 13.218 / 28.990 / 44.763 |
| 300 | 12.375 | 0 | 386 / 633 / 717 | 385 / 629 / 707 | 5.500 / 16.882 / 30.127 | 380 / 626 / 715 | 17.359 / 39.265 / 54.744 |

Gửi ảnh chậm vì mọi sinh viên ảo chia nhau một đường tải lên: bậc 300 gửi khoảng 300 MB. Backend chỉ mất 43 ms (p95) để lưu một ảnh. Ngoài thực tế mỗi người dùng mạng của mình, nên số này là trường hợp xấu.

### 4.3 Tài nguyên máy chủ (`docker stats`)

Mẫu có tổng CPU cao nhất của mỗi bậc; tối đa 200% vì máy có 2 nhân.

| Sinh viên | Tổng CPU | Backend | Postgres | cloudflared | nginx | RAM backend cao nhất | Kết nối Postgres |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 50 | 49% | 36% | 6% | 4% | 2% | 426 MB | 16 |
| 100 | 65% | 57% | 3% | 3% | 1% | 451 MB | 16 |
| 200 | 74% | 35% | 15% | 17% | 7% | 477 MB | 16 |
| 300 | 81% | 50% | 11% | 13% | 6% | 494 MB | 16 |

## 5. Hậu kiểm

`loadtest/checkin-verify.sql` chạy sau mỗi bậc; mọi dòng vi phạm đều bằng 0. Các điều đã kiểm:

- đúng số người được nhận phòng và đúng số biên bản;
- không giường nào có hai người, không sinh viên nào có hai biên bản;
- mỗi biên bản có đủ 2 ảnh, không ảnh nào dùng cho hai biên bản hay của đơn khác;
- mỗi lần nộp, mỗi lần xem mã cửa và mã băm của mỗi ảnh đều có trong nhật ký, và chuỗi băm của nhật ký không đứt.

Cuối buổi, script băm lại từng ảnh trên đĩa: 1.403 ảnh, 0 ảnh thiếu hay sai. Demo được phục hồi từ bản sao lưu lấy ngay trước khi đo; số dòng của 7 bảng chính như trước.

## 6. Giới hạn của phép đo

- **Một máy đo, một địa chỉ IP, mạng điện thoại.** Không phản ánh hàng trăm điện thoại từ nhiều nhà mạng.
- **Không đo quầy nhận phòng của nhân viên.** Quầy chỉ có vài người thao tác cùng lúc.
- **Không đo đăng nhập OTP.** Token của sinh viên ảo được ký ngay trên VPS.
- **Database demo nhỏ** (100 sinh viên mẫu). Database sau nhiều kỳ sẽ lớn hơn.
- **Mỗi bậc đo một lần.** Lượt đo thử bậc 50 cho số cùng cỡ: p95 nhận phòng 25 ms, so với 23 ms.

## 7. Chạy lại

```bash
K6="/c/Program Files/k6/k6.exe" bash loadtest/run-checkin.sh            # 50 100 200 300, khoảng 20 phút
```

Điều kiện và cách xử lý khi dừng giữa chừng: `docs/TRIEN-KHAI.md`, mục 7. Bộ mặc định gửi khoảng 700 MB ảnh, nên kiểm máy đo không dùng mạng điện thoại.
