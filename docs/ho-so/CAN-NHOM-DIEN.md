# Những chỗ nhóm cần điền vào hồ sơ SEP490

Danh sách này dành cho BA. Trong các file `docs/ho-so/r*.md`, chỗ nhóm phải tự điền được đánh dấu `[[TEAM: Txx …]]` và hiện nền vàng trong Word. Mỗi mã `Txx` có đúng một dòng ở bảng dưới. Script sinh hồ sơ báo lỗi nếu trong report có mã chưa có ở đây.

Cách điền: sửa thẳng chỗ đánh dấu trong file Markdown (thay cả `[[TEAM: …]]` bằng nội dung thật), rồi ghi ngày vào cột "Đã điền". Viết bằng tiếng Anh như phần còn lại của report.

**BA 15/12/2026:** vì gấp, phần của nhóm được điền từ code và tài liệu dự án; ô cần tên người ghi "Lê Thành Minh Trung"; thứ không suy ra được từ repo thì bỏ khỏi report. Cột "Đã điền" ghi cách đã xử lý.

Chỗ đánh dấu `[[PENDING lát N]]` không nằm ở đây: đó là phần chờ lát N làm xong, không phải việc của nhóm.

Lát 20e (16/12/2026) bỏ các dòng đã xong. Ba dòng còn lại không chặn việc nộp: report đã ghi thật là chưa có thông tin, nhóm có thì bổ sung. Phần việc từng thành viên (Report 1 mục 2, Report 2 mục 4, Report 7 VIII.4): BA chọn không gửi ngày 15/12/2026, nên report ghi repo không tách được từng người.

| Mã | Report | Mục | Cần gì | Ví dụ | Đã điền |
|---|---|---|---|---|---|
| T02 | R1 | 10. Changes from Approved Register | Ngày GVHD đồng ý từng thay đổi so với phiếu đăng ký | "Supervisor approved on 20/10/2026 in the weekly meeting" | |
| T04 | R2 | 11. Project Records | Link biên bản họp, nếu có | Link Google Drive hoặc issue | |
| T08 | R1–R7 | Trang bìa | Tên cơ sở in trên bìa. Script đang để "Ho Chi Minh City" (khóa `campus:` đầu mỗi file `r*.md`); sửa khóa đó nếu bìa phải ghi khác | "FPT University Ho Chi Minh City" | |
