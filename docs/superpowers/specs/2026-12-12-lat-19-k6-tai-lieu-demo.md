# Lát 19: k6 nhận phòng, kiểm thử bảo mật, tài liệu, demo v2

Trạng thái: **BA duyệt 12/12/2026.** 8.1 A, **8.2 C**, 8.3 A, 8.4 A, 8.5 A. Biểu tượng app: BA đã gửi thiết kế.

Cùng ngày BA gửi phiếu đề tài và trang hướng dẫn SEP490. Bộ phải nộp lớn hơn mục 5 rất nhiều, nên tách thành **lát 20** (mục 10).

**13/12/2026: BA chốt phiên bản 2 sau PR 1 và PR 2.** PR 3–5, phần đo trên VPS và lát 20 chuyển sang phiên bản 3, xem [biên bản phiên bản 2](../../BAN-GIAO-V2.md).

Lát cuối của v2. Không thêm tính năng cho người dùng; kết quả là bằng chứng và tài liệu để bảo vệ đồ án.

## 1. Tiêu chí xong

1. Có báo cáo đo tải ngày nhận phòng trên VPS thật, kèm truy vấn hậu kiểm không có vi phạm.
2. Danh sách kiểm thử bảo mật đã chạy trên `campusstay.bid`, ghi kết quả từng mục.
3. Nhân viên quầy, quản lý, kế toán mỗi người có một hướng dẫn làm được việc của mình, không cần hỏi nhóm.
4. Kịch bản demo v2 đi được trên VPS và A12. Đặt lại demo bằng một lệnh, **giờ demo luôn về đúng mốc**.

## 2. Đang có gì, thiếu gì

- **k6:** có kịch bản đăng ký (lát 12) kèm script chạy, ký token, hậu kiểm. Dùng lại khung này.
- **Kịch bản demo:** viết cho laptop và Mailpit, 12 bước, khoảng 17 phút. Chưa có tự phục vụ trên app, khiếu nại, thông báo đẩy.
- **Xử lý sự cố:** đã có ở `TRIEN-KHAI.md` mục 6, chỉ bổ sung.
- **Chưa có:** hướng dẫn cho nhân viên, danh sách kiểm thử bảo mật.
- **Vấn đề về giờ demo:** bản sao lưu lưu *độ lệch* so với giờ thật, không lưu giờ cố định. Phục hồi sau 3 ngày thì giờ demo cũng trôi 3 ngày. Mốc hiện tại là 04/11/2026 và đợt gia hạn đóng 17:00 05/11, nên **chỉ hơn một ngày nữa, phục hồi mốc này sẽ không gia hạn được nữa**.
- **OTP trên VPS:** chỉ 1 trong 100 sinh viên mẫu có email thật. Sinh viên khác chưa đăng nhập app được.

## 3. k6: ngày nhận phòng

Mỗi sinh viên ảo làm như trên app:

1. Mở phòng của tôi → **Nhận phòng** → xem mã cửa.
2. Xin mã chụp và tải lên ảnh toàn cảnh, đủ 2 ảnh như cấu hình hiện tại. Ảnh mẫu cạnh dài 1920 px như ảnh app gửi.
3. Gửi biên bản nhận phòng.

Bậc tải: 50, 100, 200, 300 sinh viên, bấm rải trong 3 phút. Dữ liệu `LT…` riêng như lát 12.

**Chỗ đáng đo:** xem mã cửa và gửi biên bản đều ghi nhật ký kiểm toán. Chuỗi băm buộc mọi lần ghi xếp thành một hàng, nên đây là nơi có thể nghẽn mà kịch bản đăng ký chưa chạm tới.

**Hậu kiểm, mọi dòng phải bằng 0:**
- giường có hai người đang ở
- sinh viên có hai biên bản nhận phòng
- biên bản thiếu ảnh, ảnh dùng ở hai biên bản, ảnh sai mã băm
- chuỗi nhật ký đứt (chạy **Kiểm tra toàn vẹn**)

Mục tiêu thời gian phản hồi đặt sau lần đo thử 50 sinh viên, trước khi đo thật, như lát 12. Không đạt thì ghi đúng như vậy, không sửa mục tiêu.

Khác lát 12: đo xong thì **phục hồi bản sao lưu** lấy ở đầu lần đo, không đặt lại về dữ liệu mẫu, để không mất mốc demo.

**Giới hạn:** máy đo dùng mạng gia đình, tải lên khoảng 43 Mbit/s. Bậc 300 gửi khoảng 300 MB ảnh, riêng truyền đi đã mất gần 1 phút, nên phải rải 3 phút. Báo cáo tách thời gian máy chủ xử lý khỏi thời gian truyền ảnh.

## 4. Kiểm thử bảo mật

Chạy trên `campusstay.bid`, mỗi mục ghi: cách thử, kết quả mong đợi, kết quả thật. Script chạy lại được, không phá dữ liệu, không thử tấn công làm sập.

| Nhóm | Mục |
|---|---|
| Đăng nhập | Token hết hạn, sai chữ ký, `alg: none` bị từ chối; OTP sai 5 lần thì khóa mã; giới hạn theo IP trả 429; IP giả trong header không qua được giới hạn |
| Phân quyền | Gọi mọi API quản trị bằng token sinh viên và không token; nhân viên quầy không xem được tiền; kế toán không sửa được phòng |
| Dữ liệu người khác | Sinh viên A không xem được đơn, hóa đơn, biên bản, ảnh, bảng kê, mã cửa của sinh viên B |
| Đầu vào | Tải lên file giả ảnh, quá 5 MB, sai mã băm; chuỗi SQL và script trong ô tìm kiếm, lý do khiếu nại; ô công thức trong CSV |
| Webhook | Không khóa, sai khóa thì 401; gửi trùng chỉ tính một lần |
| Hạ tầng | Chỉ mở cổng 22; không vào thẳng được web qua IP; header bảo mật; Swagger đóng; không lộ phiên bản hay vết lỗi; bản sao lưu không tải được từ web |
| Nhật ký | Sửa lén một dòng thì bị phát hiện (cảnh demo bước 12) |

Lỗi nghiêm trọng (lộ dữ liệu, sai quyền, sai tiền) sửa ngay trong lát này, có test. Lỗi nhẹ ghi vào hạn chế đã biết.

## 5. Tài liệu

- `docs/huong-dan/nhan-vien-quay.md`, `quan-ly.md`, `ke-toan.md`: theo việc cần làm ("Sinh viên tới nhận phòng", "Ghi đã hoàn tiền"), có ảnh chụp màn hình, mỗi file 2–4 trang.
- `TRIEN-KHAI.md`: thêm đo tải nhận phòng, mốc demo, sự cố thông báo đẩy.
- `docs/BAN-GIAO-V2.md`: phạm vi đã làm, hạn chế đã biết (gồm **chỉ có Android, chưa có iPhone**), danh sách v2.1. Cùng dạng với `BAN-GIAO-V1.md`.
- README cập nhật.

v2.1 đã ghi: thông báo đẩy trên web cho nhân viên, nhắc hạn hóa đơn, iPhone.

## 6. Demo v2

- **Một lệnh đặt lại mốc** `deploy/demo-mark.sh`: lưu mốc kèm giờ demo lúc lưu; phục hồi thì tính lại độ lệch để giờ demo **về đúng giờ đó, dù đã qua bao nhiêu ngày**. Dùng lại `backup.sh` và `restore.sh`, khoảng 5 giây.
- Kịch bản v2 trên VPS và app, thêm: nhận phòng và chụp biên bản, xem mã cửa, trả phòng, khiếu nại, hoàn tiền, thông báo đẩy trên màn hình khóa.
- `DemoScriptIT` chạy theo kịch bản mới, nên test xanh là kịch bản còn đi được.
- Email thật của sinh viên demo và mã cửa do BA nhập trên web một lần rồi lưu vào mốc. Không có trong git.

Phần này làm **cuối cùng**, vì BA chưa chốt kịch bản. Ba phần trên không phụ thuộc vào nó.

## 7. Chia PR

1. **PR 1:** k6 nhận phòng, kèm sửa lỗi treo hết kết nối tìm được khi đo thử (mục 11). Đo trên VPS sau khi BA đồng ý giờ đo (web gián đoạn vài giây và chậm khoảng 10 phút).
2. **PR 2:** app 1.2.1: biểu tượng mới, xóa thông báo còn trong khay khi đăng xuất.
3. **PR 3:** kiểm thử bảo mật, kèm sửa lỗi nếu có.
4. **PR 4:** hướng dẫn ba vai trò, bàn giao v2. Nội dung này dùng lại cho Report 6.
5. **PR 5:** mốc demo và kịch bản v2, **chờ BA chốt kịch bản** (8.2 C). Hội đồng yêu cầu mỗi workflow lõi có một kịch bản chính và một kịch bản ngoại lệ, nên chốt cùng lúc với các workflow lõi ở lát 20.

## 8. Câu hỏi cho BA

**8.1. Buổi bảo vệ demo chạy ở đâu?**
- **A (khuyên chọn):** VPS, A12 chiếu lên màn hình; laptop chạy bản cục bộ để dự phòng khi mất mạng. Có tên miền, QR và thông báo đẩy thật. Bản dự phòng không có thông báo đẩy.
- B: chỉ laptop như v1. Không phụ thuộc mạng, nhưng mất phần thông báo đẩy và app nối VPS.

**8.2. Kịch bản demo dài bao nhiêu và đi theo hướng nào?**
- **A (khuyên chọn):** khoảng 15 phút, theo **một sinh viên từ đầu đến cuối** trên A12 (gia hạn, trả tiền, nhận phòng, trả phòng, khiếu nại, nhận hoàn cọc), quản lý và kế toán xử lý trên web. Cần **3 phòng có mã cửa** (DOM_A-101, DOM_B-102 và một phòng để đổi) và **2 sinh viên có email thật**. Xếp phòng và điện nước chỉ lướt qua.
- B: giữ 12 bước v1 rồi cộng thêm phần app, khoảng 25 phút. Đủ tính năng nhưng dễ quá giờ.
- C: để sau. PR 1–3 vẫn làm, PR 4 chờ.

**8.3. Đo tải tới bao nhiêu sinh viên nhận phòng cùng lúc?**
- **A (khuyên chọn):** tới 300 trong 3 phút. Ngày nhận phòng thật rải cả ngày nên đã dư nhiều lần, và mạng gia đình còn tải kịp ảnh.
- B: tới 1.000 như đợt đăng ký. Lúc đó đường truyền của máy đo sẽ nghẽn trước máy chủ, số liệu khó bảo vệ.

**8.4. Xóa thông báo còn trong khay khi đăng xuất?** (BA không muốn bản 1.2.1 riêng)
- **A (khuyên chọn):** làm trong lát này, phát hành chung một lần với biểu tượng app khi BA thiết kế xong. Vài dòng mã.
- B: không làm, ghi vào hạn chế đã biết.

**8.5. Hướng dẫn cho nhân viên ở dạng nào?**
- **A (khuyên chọn):** file Markdown trong repo, có ảnh. Dễ sửa khi giao diện đổi, BA tự xuất Word/PDF khi cần nộp.
- B: thêm bản Word để nộp kèm quyển đồ án.

## 9. Không làm trong lát này

Redis, nhiều bản backend, Prometheus/Grafana; quét lỗ hổng tự động; nhập số liệu thật của KTX; dịch tài liệu sang tiếng Anh.

## 10. Lát 20: bộ hồ sơ SEP490 (đặc tả riêng)

Nguồn: trang *Tài liệu môn học* trên `ongoing.f-caps.net` (cần đăng nhập) và phiếu đề tài `Phieu_FA26SE260`. Phiếu chỉ dùng mục 1, 2, 3 phần Context, theo lời BA. Không làm Research Component Report.

| Phải nộp | Dạng | Đang có để dựng | Còn thiếu |
|---|---|---|---|
| R1 Project Introduction | Word | Phiếu đề tài, đặc tả v1, v2 | Mục 10: mọi thay đổi so với phiếu, **lý do và ngày GVHD đồng ý** |
| R2 Project Management Plan | Word | 20 lát có đặc tả, kế hoạch, PR; CI | Phân công từng người, ước lượng, rủi ro, **chính sách dùng AI**, biên bản họp |
| R3 SRS | Word | Quy tắc nghiệp vụ rải trong đặc tả các lát | Mã BR, UC, FR, NFR, UI; ma trận phân quyền; use case, activity, state machine, screen flow |
| R4 Software Design | Word | Mã nguồn, 17 migration, OpenAPI | Component, deployment, ERD 2 mức, class, 3–5 sequence; 2–5 ADR |
| R5 Test Documentation | Word | 67 test đơn vị, 595 test tích hợp, 277 test app, 2 báo cáo k6 | Gắn mã TC với BR và FR; defect; NFR; UAT |
| Workbook Test Cases, Unit Test | Excel | Như trên | Điền theo mẫu; mỗi tính năng bắt buộc 7 test |
| R6 User Guides | Word | `TRIEN-KHAI.md`, hướng dẫn ở PR 4 | Thử dựng lại trên máy sạch |
| R7 Final Report | Word | R1–R6 | Tổng hợp, đối chiếu mục tiêu, khai báo AI, đóng góp từng người |
| Slide bảo vệ | PowerPoint | Ảnh app và web | 24 slide theo danh mục |

13 loại sơ đồ trừ sơ đồ nghiên cứu, vẽ bằng PlantUML hoặc Mermaid, nguồn ở `docs/diagrams`.

**Ba việc chỉ nhóm làm được, cần sớm:**
1. **Đóng góp từng người lấy từ lịch sử commit.** Hiện toàn bộ commit đứng tên một tài khoản, trong khi phiếu có 4 thành viên. Hội đồng 1.1 yêu cầu mỗi người mở repo, chỉ ra và giải thích phần mình làm. Không sửa lại lịch sử commit; ghi đúng thực tế.
2. **Khai báo dùng AI** ở R2 mục 8 và R7 mục VIII.3 là bắt buộc, mỗi dòng có người kiểm chứng. Phải khai đúng mức đã dùng.
3. **Bản ghi thật:** biên bản họp, ngày GVHD đồng ý thay đổi, người tham gia UAT. Không viết thay.

## 11. Lỗi tìm được khi đo thử trên máy dev

`GET /me/room` đọc phòng rồi chạy tiếp hai truy vấn khi chưa đọc xong truy vấn đầu, ngoài transaction, nên mỗi lượt giữ **hai** kết nối database. Pool có 10 kết nối. Khi 10 lượt cùng giữ kết nối đầu và chờ kết nối thứ hai, cả backend đứng 30 giây rồi trả 500 cho mọi người, kể cả yêu cầu không liên quan. App gọi API này mỗi lần mở và sau mỗi lần ghi.

Đo 30 sinh viên cùng lúc: trước khi sửa chỉ 3 người nhận phòng xong, sau khi sửa đủ 30 người, cả hành trình dưới 1,2 giây. Sửa bằng một transaction chỉ đọc; test `AllocationRaceIT.myRoom_needsOnlyOneConnection` giữ lại. Đã rà các truy vấn lồng khác, không còn chỗ nào.
