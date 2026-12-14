# Lát 26: các lỗi nghiệp vụ còn lại, hạ tầng, mốc cuối kỳ

**Trạng thái:** BA duyệt 14/12/2026, chọn A ở mục 7.

**Nguồn:** [đặc tả giai đoạn 1](2026-12-13-phien-ban-3-giai-doan-1-design.md) mục 4.4 và mục 5; [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) 27 dòng gán lát 26; [quy tắc](../../nghiep-vu/quy-tac.md) BR-KY-02, BR-KY-03, BR-HOAN-09.

## 1. Xong khi

- 27 dòng gán lát 26 đã xử lý, mỗi dòng có test hoặc có bước kiểm tra ghi lại được (với dòng hạ tầng không viết test được). Bảng xếp loại ghi "Đã sửa ở lát 26".
- Dữ liệu mẫu và hướng dẫn mở kỳ theo mốc cuối kỳ ở mục 4 dưới đây. BR-KY-02, BR-KY-03 chuyển sang "Đang chạy".
- Sau lát này, giai đoạn 1 không còn dòng tồn đọng nào loại "Lỗi thật" chưa xử lý.
- App 1.2.1 vẫn chạy: không đổi hay xóa trường API nào app đang đọc.

## 2. Ngoài phạm vi

- Các dòng xếp cho giai đoạn 2 (giao diện) và các dòng "Chấp nhận".
- Viết lại kịch bản demo ngoài phần mốc ngày ở mục 4.
- Sửa app Android.

## 3. Các việc, chia hai PR nối tiếp trong một session

Cách sửa từng dòng đã ghi ở cột "Hướng sửa" của bảng xếp loại; đặc tả này không chép lại, chỉ ghi chỗ cần quyết thêm.

**PR 1, nghiệp vụ (backend và web):**

| Nhóm | Dòng |
|---|---|
| Phòng, kỳ, giá | 2, 4, 5, 8 |
| Nhập sinh viên, tìm kiếm | 10, 11, 14 |
| Đăng ký, xếp phòng, nhận phòng | 65, 35, 39 |
| Biên bản, bồi thường | 40, 42, 67 |
| Hoàn tiền | 82 |
| Ghi chú, tác vụ demo | 75, 28 |

**PR 2, hạ tầng, CI, dữ liệu mẫu:** H1, H2, H3, H4, H5, H7, H8, H10, H11, 7, 36, mốc cuối kỳ (mục 4), và dòng mới 83 (mục 5).

PR 2 bắt đầu sau khi BA merge PR 1, vì dữ liệu mẫu đổi ở PR 2 kéo theo các số trong kịch bản demo.

### Chỗ cần quyết thêm (senior, BA kiểm ở mục 6)

- **Dòng 2 (số phòng trùng khi khác hoa thường):** migration kiểm dữ liệu cũ trước khi thêm chỉ mục. Có cặp trùng thì migration dừng, và báo rõ tòa và số phòng để nhân viên đổi tên rồi chạy lại. Dữ liệu demo không có cặp trùng.
- **Dòng 82 (bỏ dấu "đã xuất" khi ngân hàng trả lại tiền):**
  - Kế toán bấm **"Ngân hàng trả lại"** trên một khoản hoàn đã xuất file mà chưa ghi "Đã hoàn". Bắt buộc ghi lý do.
  - Khoản hoàn quay về chờ chuyển. Số tài khoản mở khóa để sinh viên sửa, và sinh viên được nhắc nhập lại.
  - Mỗi lần bấm có một dòng nhật ký kiểm toán.
- **Dòng 28 (bấm "Chạy tác vụ" dồn nhiều lần):** đang có lượt chạy thì báo ngay "Tác vụ đang chạy, thử lại sau ít phút", không chờ.
- **Dòng H2 (sao lưu lỗi):** `backup.sh` gửi email tới `ADMIN_EMAIL` bằng cấu hình SMTP đã có trong `.env`. Không thêm dịch vụ mới.

## 4. Mốc cuối kỳ trong dữ liệu mẫu (BR-KY-02, 03)

Theo cẩm nang: kỳ kết thúc ngày 30 tháng cuối kỳ; đợt gia hạn và hạn hủy đơn kỳ sau đóng ngày 20 tháng cuối kỳ.

Dữ liệu mẫu hiện có:

| | Hiện tại | Theo cẩm nang |
|---|---|---|
| Fall2026 kết thúc | 31/12 | 30/12 |
| Spring2027: gia hạn | 01/11 – 05/11 | đóng 20/12 |
| Spring2027: đăng ký mới | 05/11 – 20/12 | sau khi gia hạn đóng |
| Hạn hủy đơn Spring2027 | Không có mốc ngày: sinh viên tự hủy được đơn chưa thanh toán lúc nào cũng được (BR-DK-06) | 20/12 |

**Vướng:** kịch bản demo trình diễn lần lượt gia hạn, đăng ký mới, xếp phòng, trong một buổi, bắt đầu từ 03/11. Nếu gia hạn đóng ngày 20/12 thì đăng ký mới phải mở sau 20/12. Khi đó các bước 2 tới 8 của demo phải dời sang cuối tháng 12, và phần lớn số liệu trong kịch bản phải tính lại, ngay trước buổi bảo vệ.

Câu hỏi cho BA ở mục 7.

## 5. Dòng mới 83: `demo-reset.sh` dừng giữa chừng làm sập site

Phát hiện khi triển khai lát 25 (14/12/2026). Script bị ngắt sau khi đã dừng `cloudflared` nhưng trước khi xóa dữ liệu, nên `campusstay.bid` không truy cập được khoảng 5 phút. Nguyên nhân: lệnh gọi script nối output vào một lệnh đóng sớm. Sửa: script không dừng khi output bị đóng, và luôn bật lại stack nếu đã dừng nó. Xếp "Lỗi thật", hạ tầng, làm cùng H3.

## 6. Quyết định senior (BA kiểm tra)

1. **Chia hai PR nối tiếp trong một session**, nghiệp vụ trước, hạ tầng và dữ liệu mẫu sau, như lát 14 và lát 23.
2. **Dòng 2:** migration dừng và báo cặp trùng, không tự đổi tên phòng.
3. **Dòng 82:** "Ngân hàng trả lại" đưa khoản hoàn về chờ chuyển và mở khóa số tài khoản. Không tạo khoản hoàn mới.
4. **Dòng 28:** báo "đang chạy" ngay, không xếp hàng chờ.
5. **Dòng H2:** email khi sao lưu lỗi, dùng SMTP sẵn có.
6. **Thêm dòng 83** vào bảng xếp loại, làm cùng H3.

## 7. Câu hỏi cho BA

**Dữ liệu mẫu theo mốc cuối kỳ tới đâu?**

- **A (BA chọn 14/12/2026):** đổi Fall2026 kết thúc 30/12. Giữ đợt gia hạn demo 01/11 – 05/11 để buổi demo vẫn trình diễn được gia hạn, đăng ký, xếp phòng liền nhau. Hướng dẫn mở kỳ ghi mốc thật (gia hạn đóng ngày 20 tháng cuối kỳ). Hạn hủy đơn không thêm vào code (đặc tả giai đoạn 1 §4.4: "Không đổi code"); hướng dẫn ghi rằng sau 20/12 nhân viên không nhận yêu cầu hủy đơn đã thanh toán. Kịch bản demo có một dòng giải thích rằng đợt gia hạn được rút ngắn cho buổi trình diễn. Số trong demo chỉ đổi phần tiền quá hạn: sinh viên C quá hạn từ 01/01 thay vì 02/01, tức 18 ngày thay vì 17.
- **B:** làm đủ: gia hạn Spring2027 đóng 20/12, đăng ký mới mở sau đó. Dữ liệu mẫu khớp cẩm nang hoàn toàn, nhưng phải dời các bước 2 tới 8 của demo sang cuối tháng 12 và tính lại phần lớn số liệu.
