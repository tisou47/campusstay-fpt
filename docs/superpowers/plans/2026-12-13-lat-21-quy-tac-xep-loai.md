# Lát 21: danh mục quy tắc nghiệp vụ và bảng xếp loại tồn đọng — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Có thước đo quy tắc (mã BR) và kết luận cho từng mục tồn đọng của phiên bản 2, để BA duyệt một lần và lập kế hoạch các lát 22–26.

**Architecture:** Chỉ có tài liệu, không đổi code. Hai file Markdown trong `docs/nghiep-vu/`. Mỗi kết luận dựa trên việc đọc lại code hoặc chạy thử, không chép lại mô tả PR. Một test tạm (không commit) được phép khi cần dựng lại lỗi.

**Tech Stack:** Markdown; đọc Java (Spring Boot), TypeScript (React), Dart (Flutter); chạy test bằng `./mvnw` khi cần dựng lỗi.

**Spec:** [docs/superpowers/specs/2026-12-13-phien-ban-3-giai-doan-1-design.md](../specs/2026-12-13-phien-ban-3-giai-doan-1-design.md), mục 4 và 5.1.

## Global Constraints

- Tài liệu tiếng Việt, văn phong như `docs/BAN-GIAO-V2.md`: câu ngắn, không thuật ngữ thừa. Tên trong code giữ tiếng Anh.
- Mã quy tắc dạng `BR-<NHÓM>-<số hai chữ số>`, ví dụ `BR-HOAN-03`.
- Nguồn của mỗi quy tắc là đúng một trong: `FPT` (cẩm nang, OCD, quy định tài chính; ghi rõ văn bản), `BA` (BA chốt, ghi ngày và tài liệu), `CampusStay` (mở rộng của đồ án).
- Không dùng hai cuộc trò chuyện Gemini làm nguồn.
- Quy tắc sẽ đổi ở giai đoạn 1 ghi **cả hai**: hiện tại và sau lát 23/24/25, theo spec mục 4.
- Commit bằng tài khoản `tisou47` (`git config user.name` phải ra `tisou47`). Không thêm dòng ghi công.

## Review Focus

1. **Lỗi ghi nguồn "PR" mà code đã khác.** Kết luận phải dựa trên code hiện tại. Nếu lỗi không còn, ghi "Đã hết", nêu commit hoặc đoạn code đã sửa.
2. **"Đúng quy tắc" mà quy tắc chính là chỗ sai.** Nếu quy tắc BR được trích thuộc nhóm sẽ đổi ở spec mục 4, kết luận phải là "Hết lý do" hoặc "Lỗi thật", không được là "Đúng quy tắc".
3. **Lỗi nằm trong code sắp xóa** (nhánh cọc, phát hành điện nước theo tháng): xếp "Hết lý do" và ghi lát sẽ xóa, không xếp sửa.
4. **Lỗi trông như giao diện nhưng gốc ở backend** (ví dụ #56, #62 hiện 0 ₫ khi tải lỗi: xem API trả gì). Chỉ xếp "Giao diện, giai đoạn 2" khi backend đúng.
5. **Bỏ sót mục.** Bảng phải có đủ 90 dòng: 79 mục ở biên bản mục 7, T1–T5, C1–C6.

---

### Task 1: Danh mục quy tắc nghiệp vụ

**Files:**
- Create: `docs/nghiep-vu/quy-tac.md`
- Đọc: `docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md`, `2026-12-10-campusstay-v2-design.md`, các đặc tả lát 1–19, spec giai đoạn 1 mục 3–4, `backend/src/main/java/vn/edu/fpt/campusstay/settings/SettingKey.java`, `.../registration/BookingStatuses.java`, `.../operations/MoneyPolicy.java`

**Interfaces:**
- Produces: mã `BR-…` mà Task 2 trích dẫn. Nhóm và tiền tố cố định:

| Tiền tố | Nhóm |
|---|---|
| `KY` | Kỳ học, mốc thời gian |
| `DK` | Đăng ký, gia hạn, nhóm bạn, giữ chỗ |
| `TT` | Thanh toán, hóa đơn, webhook |
| `XP` | Xếp phòng, đổi phòng |
| `NP` | Nhận phòng, trả phòng, biên bản, mã cửa, ở quá hạn |
| `BT` | Bồi thường, chia tiền đồ dùng chung, khiếu nại |
| `HOAN` | Hoàn tiền, số tài khoản nhận hoàn |
| `DN` | Điện nước |
| `UT` | Điểm uy tín |
| `TK` | Tài khoản, quyền, đăng nhập |
| `NK` | Nhật ký kiểm toán |

- [ ] **Step 1: Tạo nhánh**

```bash
git switch -c claude/lat-21-quy-tac-xep-loai
```

- [ ] **Step 2: Viết `quy-tac.md`**

Mở đầu: mục đích, cách đọc, bảng nguồn (spec giai đoạn 1 mục 3). Sau đó mỗi nhóm một mục `##`, mỗi quy tắc một dòng bảng:

| Cột | Nội dung |
|---|---|
| Mã | `BR-HOAN-01` |
| Quy tắc | Một hai câu, viết như quy định, không viết như code |
| Nguồn | `FPT: Cẩm nang KTX Hòa Lạc` · `BA 13/12/2026: spec gđ1 §4.3` · `CampusStay: đặc tả lát 7 §7.1` |
| Cấu hình | Mã trong `SettingKey`, hoặc `—` |
| Code | Lớp hoặc phương thức chính, ví dụ `MoneyPolicy.prorata` |
| Trạng thái | `Đang chạy` · `Đổi ở lát 23` · `Thêm ở lát 25` · `Bỏ ở lát 23` |

Bắt buộc có, kèm đúng giá trị ở spec mục 4:
- `BR-KY`: kỳ kết thúc ngày 30 tháng cuối kỳ; gia hạn và hủy đơn kỳ sau đóng ngày 20 (§4.4).
- `BR-TT`: không thu cọc, trạng thái `Đổi ở lát 23` (§4.1); quy tắc cọc hiện tại ghi `Bỏ ở lát 23`.
- `BR-HOAN`: bảng hoàn theo lý do ở §4.3, gồm "tự xin rời, kể cả bảo lưu, thôi học: 0%", "kỷ luật: 0%", "khách quan từ phía nhà trường: 100% số ngày chưa ở", "không đến nhận phòng: 0%".
- `BR-DN`: định mức 200 số điện và 12 khối nước mỗi phòng mỗi kỳ, không bù trừ, đơn giá 2.500 ₫ và 10.000 ₫, chia theo đêm ở (có chế độ chia đều), thu một lần sau khi kỳ kết thúc, người rời giữa kỳ cũng thu lúc đó (§4.2).
- `BR-UT`: các quy tắc ở §4.5, trạng thái `Thêm ở lát 25`.
- `BR-BT`: nhắc nợ hằng tháng bằng thông báo đẩy và email cho sinh viên đã rời mà còn nợ (§4.1).

- [ ] **Step 3: Kiểm đủ cấu hình**

Mỗi mục trong `SettingKey` phải xuất hiện ở cột Cấu hình của ít nhất một quy tắc.

Run:
```bash
for k in $(grep -oE "^\s+[A-Z_]+\(" backend/src/main/java/vn/edu/fpt/campusstay/settings/SettingKey.java | tr -d ' ('); do grep -q "$k" docs/nghiep-vu/quy-tac.md || echo "THIẾU $k"; done
```
Expected: không in dòng nào.

- [ ] **Step 4: Kiểm mã không trùng**

Run: `grep -oE "BR-[A-Z]+-[0-9]{2}" docs/nghiep-vu/quy-tac.md | sort | uniq -d`
Expected: không in dòng nào (mỗi mã được định nghĩa đúng một lần; nếu tài liệu tự trích mã trong phần giải thích thì kiểm riêng cột Mã).

- [ ] **Step 5: Commit**

```bash
git add docs/nghiep-vu/quy-tac.md docs/superpowers/specs/2026-12-13-phien-ban-3-giai-doan-1-design.md docs/superpowers/plans/2026-12-13-lat-21-quy-tac-xep-loai.md
git commit -m "docs(lat-21): danh mục quy tắc nghiệp vụ, kèm thiết kế giai đoạn 1 và kế hoạch lát 21"
```

### Task 2: Bảng xếp loại tồn đọng

**Files:**
- Create: `docs/nghiep-vu/xep-loai-ton-dong.md`
- Đọc: `docs/BAN-GIAO-V2.md` mục 4, 7, 8; code nơi từng lỗi xảy ra; mô tả PR qua `gh pr view <số>` khi lỗi ghi nguồn PR

**Interfaces:**
- Consumes: mã `BR-…` từ `docs/nghiep-vu/quy-tac.md` (Task 1).
- Produces: cột "Lát" (`22`…`26`, `GĐ2`, `GĐ3`, `—`) mà Task 3 gom lại.

- [ ] **Step 1: Dựng khung đủ 90 dòng**

Thứ tự: T1–T5; các lỗi theo đúng thứ tự và nhóm ở biên bản mục 7.1–7.7 (58 59 60 61 56 62 25 63 45 2 3 4 5 6 7 8 9 10 11 13 14 15 16 19 20 23 24 64 65 33 34 35 37 66 39 40 41 42 67 68 69 70 71 72 73 44 46 48 49 50 51 53 54 28 29 30 31 32 36 74 75 76 77 78 79 80 H1…H13); rồi C1–C6 là 6 gạch đầu dòng của mục 8, theo thứ tự. Cột như spec mục 5.1: Mã · Mô tả ngắn · Kết luận · Đã kiểm · Hướng xử lý · Lát.

- [ ] **Step 2: Kiểm đủ dòng**

Run: `grep -cE "^\| (T[1-5]|H[0-9]+|C[1-6]|[0-9]+) \|" docs/nghiep-vu/xep-loai-ton-dong.md`
Expected: `90`

- [ ] **Step 3: Xếp loại từng dòng**

Với mỗi dòng: đọc code liên quan (với lỗi nguồn "PR" thì bắt buộc), rồi điền một kết luận trong tập cố định:

| Kết luận | Khi nào | Cột Hướng xử lý phải có |
|---|---|---|
| `Lỗi thật` | Sai so với một quy tắc BR, hoặc gây lỗi 500, mất dữ liệu, sai tiền | Cách sửa một câu, mã BR bị vi phạm nếu có |
| `Đúng quy tắc` | Hành vi khớp một quy tắc `Đang chạy` | Mã BR |
| `Hết lý do` | Quy tắc mục 4 bỏ hoặc thay phần code chứa lỗi | Lát sẽ xóa hoặc thay |
| `Đã hết` | Code hiện tại không còn lỗi | Commit hoặc đoạn code đã sửa |
| `Giao diện` | Backend đúng, chỉ màn hình sai | Lát `GĐ2` |
| `Chấp nhận` | Giới hạn biết trước, sửa không đáng | Lý do một câu |
| `Cần BA` | Đúng hay sai tùy quy tắc chưa ai chốt | Câu hỏi cho BA, các lựa chọn |

Cột "Đã kiểm": `Code` (đã đọc lại), `Chạy` (đã dựng lại bằng test tạm hoặc gọi API ở máy dev), `PR` (chỉ dùng cho mục phụ thuộc thiết bị hoặc VPS, như 78, H9, C1, C2, C4; ghi lý do không kiểm được).

Gán lát theo spec mục 5: tài khoản, quyền, bảo mật → `22`; tiền, cọc, hoàn, nhắc nợ → `23`; điện nước → `24`; điểm uy tín → `25`; còn lại thuộc backend, nghiệp vụ, hạ tầng, script → `26`; giao diện → `GĐ2`; đo tải, mốc demo (T2, T5, H12) → `GĐ3`; `Đúng quy tắc`, `Đã hết`, `Chấp nhận` → `—`.

Không sửa code trong task này. Test tạm dùng để dựng lỗi thì xóa trước khi commit.

- [ ] **Step 4: Kiểm kết luận và trích dẫn**

Run:
```bash
f=docs/nghiep-vu/xep-loai-ton-dong.md
grep -E "^\| (T[1-5]|H[0-9]+|C[1-6]|[0-9]+) \|" $f | grep -vE "\| (Lỗi thật|Đúng quy tắc|Hết lý do|Đã hết|Giao diện|Chấp nhận|Cần BA) \|" 
for c in $(grep -oE "BR-[A-Z]+-[0-9]{2}" $f | sort -u); do grep -q "| $c |" docs/nghiep-vu/quy-tac.md || echo "KHÔNG CÓ $c"; done
grep -E "\| Đúng quy tắc \|" $f | grep -vE "BR-[A-Z]+-[0-9]{2}"
```
Expected: cả ba lệnh không in dòng nào.

Kiểm thêm bằng mắt điểm 2 và 3 của Review Focus: không dòng `Đúng quy tắc` nào trích quy tắc có trạng thái `Đổi ở…` hoặc `Bỏ ở…`.

- [ ] **Step 5: Commit**

```bash
git add docs/nghiep-vu/xep-loai-ton-dong.md
git commit -m "docs(lat-21): xếp loại 90 mục tồn đọng của phiên bản 2"
```

### Task 3: Tổng hợp cho BA và PR

**Files:**
- Modify: `docs/nghiep-vu/xep-loai-ton-dong.md` (thêm phần đầu)

**Interfaces:**
- Consumes: cột Kết luận và Lát của Task 2.

- [ ] **Step 1: Viết phần đầu bảng xếp loại**

Ba phần, đặt trước bảng:
1. **Đếm theo kết luận và theo lát**: hai bảng nhỏ, số phải cộng đủ 90.
2. **Câu hỏi cho BA**: mọi dòng `Cần BA`, mỗi câu kèm các lựa chọn và lựa chọn senior khuyên, quan trọng nhất trước.
3. **Việc của từng lát 22–26**: danh sách mã lỗi mỗi lát, để làm đầu vào cho đặc tả các lát đó.

- [ ] **Step 2: Kiểm số đếm**

Đếm lại bằng lệnh và so với bảng đếm vừa viết:
```bash
grep -E "^\| (T[1-5]|H[0-9]+|C[1-6]|[0-9]+) \|" docs/nghiep-vu/xep-loai-ton-dong.md | grep -oE "\| (Lỗi thật|Đúng quy tắc|Hết lý do|Đã hết|Giao diện|Chấp nhận|Cần BA) \|" | sort | uniq -c
```
Expected: khớp bảng đếm, tổng 90.

- [ ] **Step 3: Commit, đẩy nhánh, mở PR**

```bash
git add docs/nghiep-vu/xep-loai-ton-dong.md
git commit -m "docs(lat-21): tổng hợp theo lát và câu hỏi cho BA"
git push -u origin claude/lat-21-quy-tac-xep-loai
gh pr create --title "Lát 21: danh mục quy tắc nghiệp vụ và xếp loại tồn đọng" --body-file <tệp mô tả>
```

Mô tả PR: mục đích, hai file mới, bảng đếm, danh sách câu hỏi cho BA. Không merge; BA duyệt và merge.
