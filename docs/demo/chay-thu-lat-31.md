# Chạy thử kịch bản demo (lát 31)

Chạy ngày 15/12/2026 trên máy dev, hệ thống riêng: Postgres container `cs-lat31-pg` (cổng 5434), Mailpit riêng
(1026/8026), backend profile `demo` (8080), web dev (5173). Không đụng database của BA.

Quản lý dùng một tab trình duyệt, sinh viên dùng tab thứ hai ở địa chỉ khác (`[::1]:5173`) để không phải đăng xuất
quản lý. Mỗi sinh viên xin OTP đúng một lần: A ở bước 2, D ở bước 2b, B ở bước 3. C làm bước 10 theo cách (b), không
đăng nhập. Tổng cộng 3 mã, không chạm giới hạn 5 mã mỗi giờ.

"Thời gian thật" là lúc mình bấm qua công cụ, chưa tính lời nói. Cột phút trong kịch bản đã cộng thêm lời nói.
Toàn bộ 12 bước bấm hết khoảng 16 phút (01:05 → 01:21).

| Bước | Số thật trên màn | Thời gian thật | Kết quả |
|---|---|---|---|
| 1 | Fall2026 15,0%, 30/200, 14 giường bảo trì. Spring2027 tiền thu 84.300.000 ₫, "Chỉ tính kỳ đang chọn". Biểu đồ "của cả KTX (mọi kỳ)". Kỳ học có tab Giá | ~1,5 phút | Đạt |
| 2 | Đợt gia hạn đóng 05/11 17:00. HĐ CS00000045 2.500.000 ₫. Sau khi trả: "Đã thanh toán / Bạn giữ giường DOM_A-101 / B2" | ~1 phút | Đạt |
| 2b | IA190002 điểm 100 → 90, "Đủ điểm đăng ký (tối thiểu 50)", "Đang tính". IA170012 45/100, 2 vi phạm (−25, −30), dải đỏ đúng câu, nút Gia hạn mờ | ~1 phút | Đạt. Kịch bản thêm: ô ngày mở lịch, chọn ngày trên lịch |
| 3 | Tua tới 06/11 08:03, báo cáo "Không có thay đổi nào". "Đợt đăng ký mới", có QR, giữ chỗ hết hạn 07/11, HĐ 2.000.000 ₫. Sau khi trả: "Đã thanh toán, chờ xếp phòng" | ~2 phút | Đạt |
| 4 | Chỉ nói | — | — |
| 5 | Lần 1 "34 sẽ xếp · 7 ngoại lệ" (nhóm GRP7MX 7 người). Bấm DOM_A-102 mở ngăn "điểm TB 46.5" có bảng điểm từng cặp. Bỏ bản này, bật tách nhóm, lần 2 "41 sẽ xếp · 0 ngoại lệ". Xác nhận → "Đã xác nhận: tạo 41 booking, đã gửi email cho sinh viên" | ~1,5 phút | Đạt. Kịch bản thêm: đóng ngăn chi tiết trước khi bấm Bỏ bản này; chỗ cho phần AI (lát 32) |
| 9 | Tua tới 01/12, mở tháng 11/2026, tải CSV: "Đã ghi 8/8 phòng"; dòng tiến độ "Đã nhập 4/4 phòng có người ở" theo từng tòa | ~1 phút | Đạt. Sửa câu kịch bản cho đúng chữ trên màn |
| 6 | Tua tới 04/01/2027. Báo cáo có thêm "OVERSTAY: 29 đơn quá hạn trả phòng", Fall2026 đóng, Spring2027 bắt đầu, 1 sinh viên ở lại đúng giường. SE200035 DOM_A-303/B4 → Check-in → **Tất cả Tốt** → 1 ảnh → "Đã nhận phòng" | ~1 phút | Đạt. Sửa chữ nút "Tất cả OK" → "Tất cả Tốt"; thêm dòng OVERSTAY |
| 6b | Việc hôm nay "Điện nước kỳ Fall2026 chưa phát hành" → Mở. CSV tháng 12 "Đã ghi 8/8 phòng". Xem trước: 12.382.000 ₫, 8 phòng vượt, 30 hóa đơn. DOM_A-101: GD200003 (sv003) 38/270 đêm, 92.044 ₫. Phát hành → Đồng ý → "Đã phát hành 30 hóa đơn"; Mailpit có 30 email "Hóa đơn điện nước kỳ Fall2026" | ~2 phút | Đạt. Kịch bản ghi MSSV GD200003 thay "sv003" |
| 7 | Lọc "Đang ở" còn 2 dòng. SE200035 → Đổi phòng → DOM_A-202 / B1 → "Chênh lệch giá: Thu thêm 500.000 ₫ (hóa đơn hạn 7 ngày)" → "Đã chuyển sang DOM_A-202 / B1" | ~1 phút | Đạt. Gõ "4 người" ra lẫn phòng 8 người "đang có 4 người": kịch bản đổi sang gõ `A-202` |
| 8 | Tua 15 ngày tới 19/01: "Kỳ Spring2027: 44 booking không đến nhận phòng, giường được trả lại" | ~0,5 phút | Đạt |
| 10 | MC170004 → Check-out, dải vàng bắt buộc ảnh và lý do. Đèn trần = Mất. Bảng kê: bồi thường 75.000 ₫, ở quá hạn 18 ngày 567.000 ₫, "Điện nước tính sau khi kết thúc kỳ", hoàn 0. Cách (b): tua 3 ngày → "1 lượt trả phòng được tự quyết toán". Database: DAMAGE 75.000, OVERSTAY 567.000, UTILITY 691.500 chưa trả | ~2 phút | Đạt (cách b). Cách (a) bằng app để diễn tập VPS |
| 11 | Spring2027: 2 đang ở, tiền thu 88.800.000 ₫. SE200035 500.000 ₫ quá hạn 11 ngày, 31 hóa đơn quá hạn, điện nước quá hạn 8 ngày (cách b). CSV công nợ: có BOM UTF-8, tiếng Việt đúng, 31 sinh viên | ~0,5 phút | Đạt |
| 12 | "Đạt: 37 dòng, 2 ảnh" → chạy `sua-len-nhat-ky.sql` (UPDATE 1) → "Không đạt: nội dung bị sửa ở dòng 31", dòng 31 là "Tải ảnh lên" của ảnh nhận phòng bước 6; Tổng quan có "Nhật ký kiểm toán bị sửa" → chạy `khoi-phuc-nhat-ky.sql` → "Đạt" lại | ~1 phút | Đạt |

## Lệnh đưa giờ demo về mốc

Chạy trên cùng hệ thống, sau khi kịch bản đã chạy xong:

| Tình huống | Kết quả |
|---|---|
| Đã có người bấm Tua (sau bước 12) | Từ chối: "Giờ demo đã được tua, dữ liệu đã đi tới ngày sau. Không đặt mốc được: dùng demo-reset." Không đổi gì |
| Database mới nạp, giả lệch 2 ngày rồi bật backend (tác vụ đã chạy tới 05/11) | Lệnh in "Giờ demo: 03/11/2026 07:59". Bật lại backend, thanh giờ ghi 03/11/2026 08:01. Số đơn, booking, hóa đơn, ngày chạy tác vụ giống hệt lúc mới nạp. Tổng quan Fall2026 15,0% như bước 1 |

Sau review, lệnh thêm hai điều kiện từ chối (giờ demo quá 2 ngày sau mốc; mốc nằm sau giờ demo) và dừng backend trong lúc đổi
giờ. Lần thử trên đây (lệch đúng 2 ngày) vẫn nằm trong giới hạn; các điều kiện mới có test trong `DemoMarkSqlIT`.

## Lỗi hệ thống

Không tìm thấy lỗi nghiệp vụ. Một lỗi hiển thị nhỏ không sửa ở lát này: ở Quầy KTX, nhãn trạng thái dài
("Quá hạn trả phòng", "Chờ sinh viên xác nhận") đè lên cột "Bắt đầu kỳ".

## Việc để diễn tập trên VPS

Phần cần điện thoại thật không chạy được ở đây: bước 2 và 3 bằng app 1.3.0, "thông báo trong app" ở bước 2b, bước 10
cách (a), tự nhận phòng và khiếu nại bằng app, OTP qua email thật. Danh sách ở `dien-tap-vps.md`.
