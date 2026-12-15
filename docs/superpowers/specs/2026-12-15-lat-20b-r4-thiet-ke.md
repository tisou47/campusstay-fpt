# Lát 20b: Report 4 (Software Design Document)

| | |
|---|---|
| Ngày | 15/12/2026 |
| Trạng thái | BA duyệt 15/12/2026 |
| Thiết kế | [Lát 20: bộ hồ sơ SEP490](2026-12-15-lat-20-ho-so-sep490-design.md). Nền: lát 20a (PR #51): công cụ sinh file, R3, `docs/ho-so/huong-dan-mon-hoc.md` |
| Chạy song song | Lát 20d. Hai lát không sửa chung file nguồn, kể cả `CAN-NHOM-DIEN.md` (không thêm mã `Txx` mới). File do `npm run build` sinh ra thì cả hai lát đều đổi: `xuat/SEP490_Report7_Final_Project_Report.docx` và `docs/diagrams/.render-hash.json`. PR merge sau phải cập nhật từ `main`, chạy lại build và commit bản mới, không sửa tay file sinh ra |

## 1. Làm gì

Viết `docs/ho-so/r4-software-design-document.md` đủ các mục của mẫu v2 bằng tiếng Anh. Theo đúng checklist R4 và quy tắc sơ đồ trong `huong-dan-mon-hoc.md`. Dùng công cụ build của lát 20a, không viết công cụ mới.

### Mục 1. Kiến trúc

- **1.1 Component diagram:**
  - các khối chạy riêng thật: web, app Android, backend, PostgreSQL, nginx, cloudflared;
  - hệ thống ngoài: email, FCM, SePay/VietQR, R2 sao lưu, Claude API;
  - mỗi khối ghi trách nhiệm, công nghệ, giao thức, đồng bộ hay bất đồng bộ;
  - khớp bảng External Interfaces ở R3 mục 6.
- **1.2 Deployment diagram:** khớp `docker-compose.prod.yml` và VPS thật, có cổng và giao thức. Có môi trường dev nếu khác production.
- **1.3 ADR:**
  - từ 2 đến 5 ADR, mỗi ADR lấy từ quyết định có thật trong các đặc tả;
  - ví dụ: một backend nguyên khối; JdbcClient và Flyway thay cho ORM; đồng hồ nghiệp vụ và demo clock; khóa chống bán vượt suất; app chỉ thêm trường API.
- **1.4 Technology stack:** phiên bản lấy từ `pom.xml`, `package.json`, `pubspec.yaml`.
- **1.5 Cấu trúc package:** sinh từ mã nguồn, ghi công cụ và ngày sinh.

### Mục 2. Dữ liệu

- **2.1 ERD mức khái niệm:** không có kiểu dữ liệu, không có khóa, không có bảng trung gian.
- **2.2 ERD mức logic:**
  - lấy từ 26 migration;
  - có PK, FK, UNIQUE, CHECK;
  - cột trạng thái khớp state machine của R3.
- **2.3 Schema vật lý:**
  - sinh từ database dựng bằng migration, dùng `pg_dump --schema-only` trên database riêng ở máy dev;
  - giải thích chỗ khác với ERD logic.

### Mục 3. Thiết kế chi tiết

- **3.1 Class diagram miền lõi:**
  - tên khớp code;
  - ghi chú BR nằm ở class nào.
- **3.2 Sequence diagram, 3–5 tương tác rủi ro nhất,** message là tên hàm hoặc API thật, có nhánh `alt` cho BR và lỗi. Đề xuất:
  - giữ giường đồng thời;
  - xác nhận thanh toán qua webhook;
  - chạy xếp phòng và áp kết quả;
  - check-out và quyết toán;
  - kiểm tra toàn vẹn nhật ký.
- **3.3 Thuật toán xếp phòng:**
  - pseudocode đánh số dòng;
  - flowchart khớp số dòng;
  - độ phức tạp;
  - cách xử lý khi đầu vào xấu.
- **3.4 Bảng endpoint:**
  - mỗi endpoint có FR và quyền;
  - kèm link tới OpenAPI sinh tự động.
- **3.5 UI Design:**
  - mã UI-xx khớp R3;
  - nêu nền thiết kế (`DESIGN.md`, `theme.ts`);
  - trạng thái empty, loading, error.
- **3.6 Thành phần AI:** chờ lát 32; bọc trong ghi chú như mục 2, không in ra.

### Mục 4. Ma trận truy vết thiết kế

Mở rộng ma trận R3 mục 9 thêm cột Class/Service và Entity. Ô trống phải giải thích.

### Sơ đồ

Mọi sơ đồ phải đọc được khi in ra khổ A4, chữ khoảng 8pt trở lên. Sơ đồ lớn thì tách phần như lát 20a đã làm.

## 2. Ràng buộc

- **Định dạng (BA 15/12, công cụ tự làm):** chữ canh đều hai bên, cả chữ trong bảng; hình canh giữa, chú thích hình nằm dưới hình, chú thích bảng nằm trên bảng; sau mục lục có List of Figures và List of Tables. Không tự định dạng thêm trong Markdown.
- **Chỗ đánh dấu (BA 15/12):** Word không được còn `[[PENDING …]]` hay `[[TEAM: …]]`.
  - Phần chờ lát sau thì bỏ khỏi bản in: bọc cả mục hoặc dòng bảng trong ghi chú `<!-- … [[PENDING lát N]] … -->`, giữ chỗ đánh dấu bên trong để lát sau tìm lại.
  - Phần của nhóm: tự điền từ code và tài liệu dự án. Ô cần tên người (người phụ trách, người làm, người review) ghi "Lê Thành Minh Trung". Thứ không suy ra được từ repo (ngày GVHD đồng ý, biên bản họp, người tham gia UAT) thì bỏ, không bịa. Không thêm dòng `Txx` mới.
- Mọi tên class, hàm, bảng, cột, endpoint phải có trong code. Mọi con số phải có lệnh đếm ghi ở ghi chú nguồn.
- Không sửa code sản phẩm. Thấy code khác R3 thì ghi vào bảng tồn đọng và báo trong PR.
- Database riêng cho `pg_dump` chạy trên cổng trống. Port 5432 là Postgres của máy, không dùng. Không động vào database `campusstay_fpt`.
- Commit bằng tài khoản `tisou47`. Mở PR vào `main`, không tự merge.

## 3. Xong khi

- `npm run build` sinh ra R4 và R7 (R7 có chương III và V; thêm I, II, VII nếu lát 20d đã merge).
- Trong Word không còn chữ `[[`.
- Test của công cụ đạt. Build hai lần không đổi file nào.
- PR có:
  - ảnh vài trang R4;
  - bảng checklist chung, checklist R4 và checklist sơ đồ, mỗi dòng ghi Đạt hoặc lý do;
  - số đếm của các bảng, endpoint, class, ADR;
  - những chỗ code khác R3, nếu có.
