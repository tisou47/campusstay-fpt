# Lát 20: bộ hồ sơ SEP490

| | |
|---|---|
| Ngày | 15/12/2026 |
| Trạng thái | BA duyệt 15/12/2026 |
| Thuộc | [Giai đoạn 3](2026-12-15-phien-ban-3-giai-doan-3-design.md). BA đổi thứ tự ngày 15/12: làm hồ sơ trước, lát 32 (AI) và lát 33 (đo tải) sau |
| Nguồn yêu cầu | Trang *Tài liệu môn học* `ongoing.f-caps.net/#/guide/sep490` (đọc ngày 15/12), mẫu v2 trong `docs/SEP490_template` |

## 1. Mục đích

Nộp đủ bộ hồ sơ SEP490 theo bộ mẫu mới của trang môn học (ISO/IEC 29110):

- 7 report Word;
- 2 workbook Excel (Test Cases, Unit Test);
- slide bảo vệ.

Hồ sơ phải khớp sản phẩm đang chạy. Hội đồng đối chiếu hồ sơ với repo, CI và demo. Mọi con số phải lấy được từ repo, CI hoặc kết quả đo.

## 2. BA đã chốt (15/12)

1. **Ngôn ngữ:** toàn bộ tiếng Anh, như mẫu và bài mẫu PRMS. Tên màn hình, tên thực thể và mã trong code giữ đúng như code.
2. **Không làm phần nghiên cứu:** không có Research Component Report, không có chương IV của R7, không có nhóm slide Research.
3. **Cách A:**
   - Nội dung viết bằng Markdown trong repo.
   - Sơ đồ là mã nguồn PlantUML.
   - Script sinh file Word từ mẫu v2.
   - R7 ghép tự động từ R1–R6.
4. **Phần chỉ nhóm biết:** để chỗ đánh dấu và gom vào một file danh sách cho BA. BA tự điền sau khi các lát xong.
5. **Phiếu `Phieu_FA26SE260.docx` đã cũ.** Chỉ lấy thông tin cơ bản:
   - GVHD Thân Thị Ngọc Vân;
   - 4 thành viên và vai trò;
   - tên đề tài;
   - bối cảnh cơ sở Tân Uyên.

   Phần chức năng trong phiếu không dùng. Khác biệt so với phiếu ghi ở R1 mục 10.
6. **Khai báo dùng AI** (R2 mục 8, R7 mục VIII.3): người điều phối điền theo ước tính khi xong lát 32. Ghi rõ "ước tính, nhóm xác nhận".

## 3. Không làm

- Không bịa biên bản họp, ngày GVHD đồng ý, người tham gia UAT hay đóng góp từng người.
- Không sửa lịch sử commit. Toàn bộ 456 commit hiện đứng tên `tisou47`.
- Không đổi code sản phẩm để hồ sơ "đẹp". Hồ sơ phát hiện code làm khác quy tắc thì ghi vào bảng tồn đọng, không sửa trong lát 20.
- Không chép nội dung chuẩn ISO; chỉ dẫn tên và mục.

## 4. Các cách đã cân nhắc

| Cách | Được | Mất | Kết luận |
|---|---|---|---|
| **A. Markdown và script** | Xem khác biệt qua PR. Mã định danh nhất quán. R7 tự ghép. Sinh lại được sau lát 32, 33 | Phải viết script, cần pandoc và PlantUML; bảng phức tạp có thể lệch mẫu, phải kiểm bằng mắt | **BA chọn** |
| B. Sửa thẳng file Word mẫu | Giữ đúng định dạng | Không xem được khác biệt; R7 chép tay; sửa hai nơi; rủi ro lệch mã cao | Loại |

## 5. Cách làm

### 5.1 Thư mục

```
docs/ho-so/
  mau/                 mẫu v2 (.docx, .xlsx, .pptx) cần cho script; chép từ SEP490_template
  r1-project-introduction.md … r6-user-guides.md
  r7-final-report.md   chỉ phần riêng của R7: Abstract, Acknowledgement, chương VIII, References
  du-lieu/             dữ liệu cho workbook (danh sách test case, kết quả lần chạy)
  CAN-NHOM-DIEN.md     danh sách cho BA, tiếng Việt
  xuat/                file Word, Excel đã sinh; commit để BA mở được không cần công cụ
  build/               script sinh file
docs/diagrams/         nguồn .puml và ảnh .png đã render
```

- `docs/SEP490_template` để nguyên, không commit:
  - trong đó có phiếu, chứa email và mã sinh viên;
  - mẫu cần cho script đã chép vào `docs/ho-so/mau`.
- Người điều phối thêm `docs/SEP490_template/` vào `.gitignore` khi BA duyệt đặc tả.

### 5.0 Yêu cầu của trang môn học nằm trong repo

Việc đầu tiên của lát 20a: lưu nội dung trang môn học vào `docs/ho-so/huong-dan-mon-hoc.md`, bỏ phần nghiên cứu. Gồm:

- mục tiêu và checklist từng report;
- 14 điểm nhất quán của R7;
- quy tắc ký pháp và checklist từng sơ đồ;
- quy tắc kiểm thử và đếm test case;
- danh mục slide.

Cách đọc trang:

- BA đã đăng nhập sẵn trong trình duyệt của app.
- Nội dung nằm trong iframe blob. `fetch(iframe.src)`, lấy biến `DATA` (REPORTS, DG, DGD, FAQ, CHECK_COMMON, DG_COMMON) và các mục trong `<template id="tpl">`.

Từ đó về sau, mọi lát chỉ đọc file này, không cần mở trang.

### 5.2 Sinh file Word

- Một lệnh `npm run build` trong `docs/ho-so/build` sinh lại toàn bộ `xuat/`.
- Chạy lại lệnh mà nguồn không đổi thì nội dung không đổi.
- **Phải giữ từ mẫu v2:**
  - trang bìa;
  - header, footer;
  - style chữ và tiêu đề;
  - bảng Record of Changes đầu mỗi report;
  - tiêu đề mục đúng như mẫu.
- **Cách giữ là việc của người làm:** pandoc `--reference-doc` cộng ghép phần bìa, hoặc chèn vào file mẫu. Bản sinh ra phải được so với mẫu bằng mắt và có ảnh chụp trong PR.
- **Công cụ:**
  - **Pandoc:** ghim phiên bản.
  - **PlantUML:** jar tải từ Maven Central, ghim phiên bản và checksum; chạy bằng Java 21 có sẵn; dùng layout Smetana để không cần Graphviz.
  - Ghi cách cài vào `docs/ho-so/build/README.md`.
- **Dòng phải điền:**
  - Markdown ghi `[[TEAM: mô tả]]`.
  - Trong Word, chỗ đó hiện nền vàng.
  - Script liệt kê mọi chỗ này và so với `CAN-NHOM-DIEN.md`. Có chỗ chưa ghi trong danh sách thì build lỗi.
- **Record of Changes:** các dòng viết trong nguồn Markdown, kèm ngày. Script không tự chèn ngày sinh file.
- **Sinh lại giống hệt:** script đặt thời điểm cố định cho các file bên trong .docx, .xlsx. Kiểm bằng cách build lại rồi xem `git status` không có thay đổi.
- **Hình và bảng:**
  - đánh số tự động, chú thích dưới hình là một câu kết luận;
  - R7 đánh số lại xuyên suốt.

### 5.3 R7 ghép tự động

Script ghép R7 như sau:

- Lấy bản cuối R1–R6 theo thứ tự I, II, III, V, VI, VII. Không có chương IV.
- Bỏ Record of Changes từng report.
- Hạ cấp tiêu đề cho đúng mẫu R7.
- Thêm phần riêng ở `r7-final-report.md`.
- Hợp nhất Definitions & Acronyms từ R3 mục 1.
- **Đánh số chương:** giữ số La Mã như mẫu R7. Không có chương IV, nhảy từ III sang V; chương VIII giữ số VIII.

### 5.4 Mã định danh

- R3 đặt mã; các report khác chỉ dẫn lại.
- Mã đã phát hành không đổi nghĩa. Bỏ thì giữ dòng, ghi "Withdrawn".
- **BR:**
  - Tiếp tục mã `BR-<NHÓM>-<số>` trong [`quy-tac.md`](../../nghiep-vu/quy-tac.md): 85 quy tắc, 11 nhóm.
  - Không đánh số lại, để test và code đang dẫn mã vẫn đúng.
  - Quy tắc trạng thái "Đã bỏ" ghi Withdrawn.
  - R3 dịch sang tiếng Anh. Mỗi BR một câu, có nguồn và loại.
- **Mã khác** theo mẫu: `PB-xx`, `OBJ-xx`, `WF-xx`, `UC-xx`, `FR-xx`, `NFR-xx`, `UI-xx`, `ADR-xx`, `TC-…`.
- **Workflow lõi (đề xuất, lát 20a chốt):** lấy theo kịch bản demo, để demo, R6 và test cùng một trục:
  - WF-01 Register for a dorm bed and pay the deposit (bước 2–3);
  - WF-02 Allocate rooms for a term (bước 5);
  - WF-03 Check in, change room, check out and settle (bước 6, 7, 10);
  - WF-04 Bill utilities and track debt (bước 9, 6b, 11).

  Nhật ký kiểm toán (bước 12) là NFR bảo mật, không phải workflow.

### 5.5 Nguồn số liệu

| Report | Lấy từ |
|---|---|
| R1 | Phiếu (phần cơ bản), đặc tả v1, v2, giai đoạn 1–3, `BAN-GIAO-V1.md`, `BAN-GIAO-V2.md` |
| R2 | Lịch sử git, PR, CI GitHub Actions, các đặc tả và kế hoạch trong `docs/superpowers` |
| R3 | `quy-tac.md`, đặc tả các lát, code (enum trạng thái, phân quyền trong `SecurityConfig` và controller), màn hình web và app |
| R4 | Code, 26 migration Flyway, OpenAPI sinh từ backend, `docker-compose.prod.yml`, `DESIGN.md` |
| R5 | Bộ test (backend, web, app), CI, `docs/k6`, `docs/bao-mat/KET-QUA-KIEM-THU.md`, `docs/demo` |
| R6 | `TRIEN-KHAI.md`, `deploy/`, kịch bản demo |

Số test, số endpoint, số bảng phải đếm bằng lệnh. Lệnh đếm ghi cạnh con số, ở ghi chú nguồn trong Markdown, không đưa vào Word.

### 5.6 Sơ đồ (12 loại, không có sơ đồ nghiên cứu)

| Sơ đồ | Report | Số lượng |
|---|---|---|
| Context | R1 mục 3 | 1 |
| Gantt | R2 mục 3 | 1, theo các lát và mốc thật trong git |
| Use case | R3 mục 4.2 | tách theo actor khi quá 15–20 UC |
| Activity có swimlane | R3 mục 4.1 | 1 cho mỗi WF |
| State machine | R3 mục 4.4 | mỗi thực thể chính có cột trạng thái: booking, invoice, term, room/bed… lát 20a chốt danh sách |
| Screen flow | R3 mục 5 | web nhân viên, web sinh viên, app |
| Component | R4 mục 1.1 | 1 |
| Deployment | R4 mục 1.2 | 1, khớp VPS thật |
| ERD khái niệm và logic | R4 mục 2.1–2.2 | 2 |
| Class | R4 mục 3.1 | miền lõi |
| Sequence | R4 mục 3.2 | 3–5 tương tác rủi ro nhất, có nhánh lỗi |
| Flowchart thuật toán | R4 mục 3.3 | thuật toán xếp phòng |

**Ảnh màn hình** (R3 mục 5, R4 mục 3.5, R6, slide):

- chụp trên bản chạy ở máy dev, nạp dữ liệu demo (`demo-reset`);
- không chụp trên VPS, vì dữ liệu trên VPS có thể đã đổi sang email thật.

Mỗi sơ đồ phải theo quy tắc ký pháp và danh sách tự kiểm của trang môn học. Lát làm sơ đồ chép các quy tắc này vào `docs/diagrams/README.md`.

### 5.7 Tự kiểm trước khi mở PR

Mỗi PR có bảng: từng dòng checklist chung và checklist của report (lấy từ trang môn học), kèm Đạt hoặc lý do chưa đạt. Có thêm ảnh chụp vài trang Word đã sinh.

## 6. Chia lát

| Lát | Nội dung | Phụ thuộc | Chạy song song |
|---|---|---|---|
| **20a** | Công cụ sinh file (5.1–5.3), `CAN-NHOM-DIEN.md`, R3 trọn vẹn, sơ đồ của R3 | — | — |
| **20b** | R4, sơ đồ của R4 | 20a | với 20d |
| **20d** | R1, R2, R6; Context diagram, Gantt | 20a | với 20b |
| **20c** | R5, hai workbook (xem 6.1) | 20a, 20b | — |
| **20e** | R7, slide bảo vệ, khai báo AI. Slide dựng từ mẫu .pptx một lần, không nằm trong script build, rồi lưu vào `xuat/` | 20c, lát 32, lát 33 | — |

- **Chỗ để trống chờ lát sau:**
  - R3 mục 4.6 và R4 mục 3.6 (phần AI) ghi `[[PENDING lát 32]]`.
  - R5 mục 5 (kết quả NFR đo tải) ghi `[[PENDING lát 33]]`.
  - Script đếm loại này riêng với `[[TEAM: …]]`.
- **Đặc tả từng lát** viết ngắn, dẫn về file này, và BA duyệt trước khi mở session.

### 6.1 Workbook Test Cases

- **Nguồn test:** test tự động đang có (backend, web, app) được gắn mã TC và mục cam kết (Covers).
- **Test thủ công:** chỉ viết thêm cho system test qua giao diện, khi mục cam kết thiếu test và không có test tự động tương ứng.
- **Kết quả:**
  - test tự động lấy từ **một lần chạy CI ghim theo ID**, trên commit có tag của bản nộp;
  - test thủ công ghi theo vòng, có ngày và người chạy. Người chạy là `[[TEAM]]` nếu nhóm chạy.
- **Mã TC ghi cạnh tên test trong code**, để truy được hai chiều.
- **Số test cam kết:** tính theo công thức của trang môn học: tính năng bắt buộc × 7 + workflow + chuyển trạng thái + NFR. Bản cam kết Review 2 đã nộp ngày 09/11 đã cũ, không dùng (BA chốt 15/12).

## 7. Danh sách cho nhóm điền (khởi đầu)

Lát 20a tạo `CAN-NHOM-DIEN.md`. Mỗi lát thêm dòng mới. Mỗi dòng ghi report, mục, cần gì, ví dụ.

Đã biết trước:

- **R1:**
  - mục 2: mảng phụ trách chính của từng người;
  - mục 10: ngày GVHD đồng ý từng thay đổi so với phiếu.
- **R2:**
  - mục 4: ai làm, ai review từng phần;
  - mục 11: link biên bản họp, nếu có.
- **R5 mục 6:** người tham gia UAT và phản hồi.
- **R7:**
  - VIII.4 đóng góp từng người: repo chỉ có một tài khoản commit, nên nhóm tự khai;
  - Acknowledgement.

## 8. Xong khi

- `xuat/` có đủ R1–R7 (.docx), 2 workbook (.xlsx) và slide (.pptx).
- Lệnh build chạy sạch trên máy dev, không còn `[[PENDING …]]`.
- Chỉ còn `[[TEAM: …]]`, và mọi chỗ đều có trong `CAN-NHOM-DIEN.md`.
- Checklist của trang môn học, gồm 14 điểm nhất quán của R7, đều đạt hoặc có lý do.
