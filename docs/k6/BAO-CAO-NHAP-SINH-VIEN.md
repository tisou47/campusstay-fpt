# Báo cáo đo thời gian: nhập danh sách 5.000 sinh viên

- Ngày đo: 15/12/2026, 20:27–20:29 (giờ Việt Nam)
- Hệ thống: `https://campusstay.bid` (bản `main` `8d35b36`, profile `demo`)
- Công cụ: curl, gọi đúng API của màn Nhập danh sách. Chạy bằng `loadtest/run-import.sh`
- Đặc tả: [lát 33](../superpowers/specs/2026-12-15-lat-33-do-tai.md), yêu cầu NFR-07
- Số liệu gốc: [do-2026-12-15/nhap-sinh-vien/](do-2026-12-15/nhap-sinh-vien/)

## 1. Kết luận

1. **Đạt ngưỡng NFR-07.** Lượt chậm nhất, lưu thật 5.000 sinh viên mới từ file .xlsx, mất 5,24 giây trên máy chủ, so với ngưỡng 30 giây.
2. **Kết quả này có được sau khi sửa cách nhập.** Bản cũ mất 22,7 giây cho cùng lượt trên máy dev, bản mới mất 3,3 giây. Bản cũ chưa từng được đo trên VPS.
3. **Nhập lại cùng file không tạo hay sửa dòng nào.**

## 2. Cấu hình

VPS 2 vCPU, 4 GB RAM; backend giới hạn 1.536 MB; PostgreSQL 16: 768 MB. nginx chờ backend tối đa 60 giây, quá mức đó quản lý thấy báo lỗi dù dữ liệu có thể đã lưu. Máy đo là máy dev Windows 11 dùng mạng phát từ điện thoại (không phải mạng nhà như kế hoạch). Ngưỡng tính thời gian của máy chủ nên không bị ảnh hưởng.

## 3. Kịch bản

`loadtest/make-import.py` sinh hai file, mỗi file 5.000 sinh viên khác nhau: .xlsx (126 KB) và .csv (323 KB). Một tài khoản quản lý ảo nhập năm lượt liên tiếp.

**Ngưỡng** được BA duyệt và ghi vào Report 3 trước khi đo: mỗi lượt, kiểm tra thử hay lưu thật, ≤ 30 giây trên máy chủ.

## 4. Kết quả

Thời gian máy chủ là `$upstream_response_time` trong log nginx; thời gian máy đo gồm cả gửi file qua mạng.

| Lượt | Máy chủ | Máy đo | Báo cáo nhập | Kết quả |
|---|---:|---:|---|---|
| 1. Kiểm tra thử .xlsx | 2,34 giây | 3,14 giây | 5.000 mới | Đạt |
| 2. Lưu thật .xlsx | **5,24 giây** | 5,78 giây | 5.000 mới | Đạt |
| 3. Nhập lại đúng file đó | 1,07 giây | 1,63 giây | 5.000 không đổi | Đạt |
| 4a. Kiểm tra thử .csv | 0,19 giây | 0,95 giây | 5.000 mới | Đạt |
| 4b. Lưu thật .csv | 3,39 giây | 4,39 giây | 5.000 mới | Đạt |

Mẫu CPU cao nhất là 186% trên 200% (backend 154%, Postgres 32%). Trong vài giây nhập, việc này dùng gần hết máy chủ.

### So với trước khi sửa (máy dev, cùng script)

| Lượt | Trước | Sau |
|---|---:|---:|
| Lưu thật .xlsx | 22,71 giây | 3,27 giây |
| Nhập lại đúng file đó | 11,46 giây | 0,41 giây |
| Lưu thật .csv | 20,77 giây | 2,30 giây |

Trước đây mỗi dòng có câu truy vấn riêng và hai lần ghi xuống database; mỗi lần ghi lại dò mọi dòng đã nạp, nên thời gian tăng theo bình phương số dòng. Nay hệ thống tra tài khoản một lần cho cả file và ghi một lần ở cuối. Test `StudentImportIT.import200New_doesNotQueryPerRow` giữ điều này.

## 5. Hậu kiểm

`loadtest/import-verify.sql` chạy sau mỗi lượt, mọi dòng vi phạm bằng 0: đúng số sinh viên, đúng số tài khoản đăng nhập, không tài khoản thừa, không mã trùng. Dấu vân tay dữ liệu sau lượt 3 giống sau lượt 2. Demo được phục hồi từ bản sao lưu lấy ngay trước khi đo; số dòng của 7 bảng chính như trước.

## 6. Giới hạn của phép đo

- **Mỗi lượt đo một lần**, khi không có ai khác dùng hệ thống.
- **File không có dòng lỗi.** File có nhiều lỗi chưa được đo ở cỡ này.
- **Database demo nhỏ.** Lượt 4 chạy khi đã có 5.000 sinh viên của lượt 2.
- **5.000 dòng là giới hạn của hệ thống**, file lớn hơn bị từ chối.

## 7. Chạy lại

```bash
bash loadtest/run-import.sh            # khoảng 2 phút
```

Điều kiện và cách xử lý khi dừng giữa chừng: `docs/TRIEN-KHAI.md`, mục 7.
