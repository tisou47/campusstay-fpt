# Những chỗ nhóm cần điền vào hồ sơ SEP490

Danh sách này dành cho BA. Trong các file `docs/ho-so/r*.md`, chỗ nhóm phải tự điền được đánh dấu `[[TEAM: Txx …]]` và hiện nền vàng trong Word. Mỗi mã `Txx` có đúng một dòng ở bảng dưới. Script sinh hồ sơ báo lỗi nếu trong report có mã chưa có ở đây.

Cách điền: sửa thẳng chỗ đánh dấu trong file Markdown (thay cả `[[TEAM: …]]` bằng nội dung thật), rồi ghi ngày vào cột "Đã điền". Viết bằng tiếng Anh như phần còn lại của report.

**BA 15/12/2026:** vì gấp, phần của nhóm được điền từ code và tài liệu dự án; ô cần tên người ghi "Lê Thành Minh Trung"; thứ không suy ra được từ repo thì bỏ khỏi report. Cột "Đã điền" ghi cách đã xử lý.

Chỗ đánh dấu `[[PENDING lát N]]` không nằm ở đây: đó là phần chờ lát N làm xong, không phải việc của nhóm.

| Mã | Report | Mục | Cần gì | Ví dụ | Đã điền |
|---|---|---|---|---|---|
| T01 | R1 | 2. Project Team | Mảng phụ trách chính của từng thành viên | "Nguyễn Văn A: backend allocation and payment" | |
| T02 | R1 | 10. Changes from Approved Register | Ngày GVHD đồng ý từng thay đổi so với phiếu đăng ký | "Supervisor approved on 20/10/2026 in the weekly meeting" | |
| T03 | R2 | 4. Team & Responsibilities | Ai làm, ai review từng phần | "Report 3: written by A, reviewed by B" | |
| T04 | R2 | 11. Project Records | Link biên bản họp, nếu có | Link Google Drive hoặc issue | |
| T05 | R5 | 6. Validation Results | Người tham gia UAT và phản hồi của họ | "2 dorm staff members at Tân Uyên, 20/12/2026: …" | 15/12/2026: không có người dùng thật (BA duyệt, đặc tả lát 20c §2 mục 2). R5 mục 6 ghi kết quả 8 kịch bản demo do agent AI chạy qua trình duyệt ngày 15/12/2026, nêu hạn chế; không ghi người tham gia, không trích phản hồi |
| T06 | R7 | VIII.4 Individual Contribution | Đóng góp từng người (repo chỉ có một tài khoản commit, nên nhóm tự khai) | "A: 30% — allocation, payment, R4" | 15/12: ghi "Lê Thành Minh Trung"; lát 20e xem lại |
| T07 | R7 | Acknowledgement | Lời cảm ơn | Cảm ơn GVHD, Ban quản lý KTX | 15/12: viết chung, cảm ơn GVHD |
| T08 | R1–R7 | Trang bìa | Tên cơ sở in trên bìa. Script đang để "Ho Chi Minh City" (khóa `campus:` đầu mỗi file `r*.md`); sửa khóa đó nếu bìa phải ghi khác | "FPT University Ho Chi Minh City" | |
| T09 | R3 | Record of Changes | Người phụ trách lần nộp Report 3 | "Nguyễn Văn A" | 15/12: "Lê Thành Minh Trung" |
