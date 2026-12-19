# Công cụ sinh hồ sơ SEP490

Sinh các report Word trong `docs/ho-so/xuat/` từ Markdown (`docs/ho-so/r*.md`) và sơ đồ PlantUML (`docs/diagrams/`), dựa trên mẫu v2 trong `docs/ho-so/mau/`. Thiết kế: `docs/superpowers/specs/2026-12-15-lat-20-ho-so-sep490-design.md` mục 5.

## Cài một lần

Cần Node 20 trở lên và Java 21 (`java -version`). Trong thư mục này:

```powershell
npm ci
npm run tools
```

`npm run tools` tải hai công cụ vào `.tools/` (không commit) và kiểm sha256 ghi trong `tools.json`:

| Công cụ | Phiên bản | Nguồn |
|---|---|---|
| pandoc | 3.14 | Trang phát hành chính thức `github.com/jgm/pandoc/releases`, gói `pandoc-3.14-windows-x86_64.zip`. sha256 trùng với checksum trang phát hành công bố |
| PlantUML | 1.2026.10 | Maven Central `net.sourceforge.plantuml:plantuml`. sha1 trùng file `.sha1` của Maven; sha256 tự tính |

Máy không phải Windows: cài pandoc 3.14 theo cách của hệ điều hành rồi đặt biến `PANDOC_PATH`. Script từ chối chạy khi phiên bản pandoc khác 3.14 hoặc jar PlantUML sai checksum.

## Chạy

```powershell
npm run build
npm test
```

`npm run build`:

1. Render các sơ đồ `docs/diagrams/*.puml` đã đổi (so băm trong `docs/diagrams/.render-hash.json`), layout Smetana nên không cần Graphviz.
2. Sinh từng report có file Markdown, rồi ghép R7 từ các report đã có (report chưa viết thì bỏ qua và cảnh báo).
3. In số chỗ `[[TEAM: …]]` và `[[PENDING lát N]]` theo từng report.

Build lỗi khi:

- có `[[TEAM]]` không có mã `Txx`, hoặc mã không có dòng trong `docs/ho-so/CAN-NHOM-DIEN.md`;
- Markdown dẫn tới một ảnh không có (đường dẫn ảnh tính từ thư mục `docs/ho-so`);
- Report 3 không khớp truy vết (`lib/lint.mjs`): mục 3 phải có đúng các mã BR của `docs/nghiep-vu/quy-tac.md`, mục 9 có đủ các BR đó, FR Must có UC và câu Given/When/Then, màn hình (UI) nào cũng gắn ít nhất một FR, mã FR/UC/UI được nhắc tới đều có dòng định nghĩa.

 Chạy lại khi nguồn không đổi thì file sinh ra giống từng byte, `git status` không đổi.

## Quy ước Markdown

```markdown
---
report: 3
title: Software Requirement Specification
campus: Ho Chi Minh City
date: December 2026
---

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version |

## 1. Introduction
```

- `r7-final-report.md` có thêm năm khóa điền trang bìa, thiếu khóa nào script báo lỗi: `project`, `group`, `members` (`Họ tên|MSSV; …`), `supervisor`, `code`.
- Thân bài bắt đầu bằng `## 1. …` (Heading 2 của mẫu), mục con `### 4.1 …`. Không dùng `#`: tiêu đề chương lấy từ mẫu (`II. …`), R7 tự dựng (`III. …`).
- Hình: `![Tên ngắn | Câu kết luận.](../diagrams/r3-wf-01.png)`: script thêm "Figure n. ", hình canh giữa. Tên ngắn (khoảng 3–8 từ) in dưới hình thành dòng Caption và là thứ duy nhất vào List of Figures; câu kết luận in nghiêng ngay dưới, không vào mục lục. Không có dấu `|` thì cả câu là chú thích và vào mục lục (R1, R2, R4–R7 chưa đổi sang cách viết mới). List of Figures và List of Tables luôn bắt đầu trang mới. Bảng: dòng `Table: chú thích` ngay sau bảng trong Markdown; script thêm "Table n. " và in chú thích trên bảng. Số là trường SEQ của Word, nên sau mục lục có List of Figures và List of Tables (Word cập nhật khi mở file). R7 đánh số lại xuyên suốt.
- Chữ canh đều hai bên (kiểu Normal); chữ trong bảng và mục lục canh trái, vì canh đều trong cột hẹp làm giãn chữ (Leader chọn 19/12/2026).
- Bản nộp không in chỗ đánh dấu (BA 15/12). Chỗ chờ lát sau: bọc trong ghi chú `<!-- … [[PENDING lát N]] … -->` (cả mục, một dòng bảng hay cuối một ô), build vẫn đếm. `[[TEAM: Txx …]]` còn dùng được và hiện nền vàng, nhưng phần nhóm nay tự điền từ repo; xem `CAN-NHOM-DIEN.md`.
- Ghi chú nguồn cho con số: `<!-- src: <lệnh> → <kết quả> -->`. Ghi chú không vào Word.
- Record of Changes: ghi ngày bằng tay; script không tự chèn ngày sinh file.
