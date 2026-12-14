# Lát 20a: công cụ sinh hồ sơ và Report 3 — kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Một lệnh `npm run build` trong `docs/ho-so/build` sinh R3 (.docx) và R7 (.docx, mới có chương III) từ Markdown và PlantUML, giữ trang bìa, style, Record of Changes của mẫu v2; R3 viết đủ 9 mục bằng tiếng Anh, khớp code.

**Architecture:** Script Node (ESM, không framework). Mỗi report là một file Markdown có phần đầu (khóa `key: value`) và bảng Record of Changes. Script tiền xử lý Markdown (đánh số hình và bảng, tô vàng chỗ đánh dấu, gỡ ghi chú nguồn), gọi pandoc với mẫu v2 làm `--reference-doc`, rồi ghép phần đầu của file mẫu (bìa, mục lục, Record of Changes đã điền) vào trước thân bài pandoc sinh ra và nén lại với thời điểm cố định. R7 ghép ở mức Markdown (nối các chương rồi mới gọi pandoc), nên số hình, số bảng tự chạy xuyên suốt. Sơ đồ PlantUML render bằng jar ghim checksum, layout Smetana.

**Tech Stack:** Node 26 (`node:test`), `fflate` (đọc, ghi zip), pandoc (bản Windows ghim phiên bản), PlantUML jar từ Maven Central, Java 21.

**Spec:** `docs/superpowers/specs/2026-12-15-lat-20a-cong-cu-va-r3.md`, trong thiết kế `docs/superpowers/specs/2026-12-15-lat-20-ho-so-sep490-design.md`.

## Global Constraints

- Không sửa code sản phẩm (`backend/`, `frontend/`, `mobile/`, `deploy/`). Code làm khác `quy-tac.md` thì ghi vào `docs/nghiep-vu/xep-loai-ton-dong.md` (mục mới "7.8 Hồ sơ lát 20a") và PR.
- Nội dung report bằng tiếng Anh. Giữ nguyên mã BR của `quy-tac.md`; tên màn hình, enum, tên thực thể đúng như code. `CAN-NHOM-DIEN.md` và các README bằng tiếng Việt.
- Không bịa số. Mỗi con số trong report có ghi chú nguồn `<!-- src: <lệnh> → <kết quả> -->` ngay cạnh, ghi chú này không vào Word.
- Không commit `docs/SEP490_template/` (có phiếu chứa email, MSSV). Chỉ chép 7 report `_v2.docx`, 2 `_v2.xlsx`, `SEP490_Presentation_Template.pptx` vào `docs/ho-so/mau/`.
- Ảnh màn hình chỉ từ máy dev với dữ liệu demo, không từ VPS. Nếu phải chạy stack: Postgres ở cổng khác 5432 (kiểm 5433, 5434 trước), không đụng database `campusstay_fpt` của BA.
- Công cụ tải từ trang phát hành chính thức, ghim phiên bản và sha256 trong `docs/ho-so/build/tools.json`; cài vào `docs/ho-so/build/.tools/` (không commit).
- Build lại khi nguồn không đổi thì `git status` không đổi.
- Commit bằng `tisou47`, không dòng ghi công. PR vào `main`, không merge.

## Review Focus

1. **Chỗ đánh dấu nằm trong bảng, trong ô Given/When/Then, hoặc hai chỗ trên một dòng**: vẫn phải được đếm và tô vàng, không làm vỡ bảng. → test `markers in table cells are counted and styled` (Task 2).
2. **`[[TEAM]]` không có mã `Txx` hoặc mã không có trong `CAN-NHOM-DIEN.md`**: build dừng, in file và dòng. → test `team marker missing from list fails` (Task 2).
3. **Build hai lần liền**: từng byte của .docx giống nhau (pandoc không được chèn ngày giờ; zip không mang giờ máy). → test `two builds are byte-identical` (Task 3).
4. **Report chưa viết khi ghép R7**: bỏ qua, in cảnh báo, chương sau vẫn đúng số La Mã (III vẫn là III dù chưa có I, II). → test `r7 skips missing reports and keeps roman numerals` (Task 4).
5. **Ảnh PNG sơ đồ thay đổi dù nguồn không đổi** (PlantUML chèn metadata): không render lại khi băm nguồn không đổi. → test `diagram is not re-rendered when source hash is unchanged` (Task 5).

---

## Cấu trúc file

```
docs/ho-so/
  huong-dan-mon-hoc.md          Task 1 (đã làm trước khi lập kế hoạch: trang môn học, bỏ phần nghiên cứu)
  mau/                          7 docx, 2 xlsx, 1 pptx mẫu v2 (Task 1)
  r3-software-requirement-specification.md   Task 6–9
  r7-final-report.md            phần riêng của R7, khung tối thiểu (Task 4)
  CAN-NHOM-DIEN.md              Task 2 tạo, Task 6–9 thêm dòng
  xuat/                         .docx sinh ra, commit
  build/
    package.json                scripts: build, test, tools
    tools.json                  { pandoc: {version, url, sha256}, plantuml: {version, url, sha256} }
    README.md                   cách cài, cách chạy, quy ước Markdown
    tools.mjs                   tải và kiểm checksum công cụ
    build.mjs                   điểm vào: diagrams → từng report → R7 → in số đếm
    lib/markdown.mjs            tiền xử lý Markdown
    lib/docx.mjs                ghép phần đầu mẫu + thân pandoc, nén cố định
    lib/r7.mjs                  ghép R7
    lib/diagrams.mjs            render PlantUML có băm
    lib/lint.mjs                kiểm R3: đủ 85 BR, BR có trong ma trận, UI có FR
    test/*.test.mjs, test/fixtures/
docs/diagrams/
  README.md                     Task 5
  style.iuml                    font và màu chung
  r3-*.puml, r3-*.png           Task 6–9
  .render-hash.json             băm nguồn của từng ảnh đã render
```

Quy ước tên report trong script: `REPORTS = [{n:1, file:'r1-project-introduction.md', tpl:'SEP490_Report1_Project_Introduction_v2.docx', roman:'I'}, … {n:3, file:'r3-software-requirement-specification.md', …, roman:'III'}, {n:4, roman:'V'}, {n:5, roman:'VI'}, {n:6, roman:'VII'}]`. Tên file đầu ra: `xuat/SEP490_Report<n>_<Tên>.docx`, `xuat/SEP490_Report7_Final_Project_Report.docx`.

## Quy ước Markdown của một report

```markdown
---
report: 3
title: Software Requirement Specification
campus: <campus>
date: December 2026
---

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | [[TEAM: T09 Person in charge of R3]] | First version |

## 1. Introduction
...
```

- Thân bài bắt đầu ở `## 1. …` (Heading 2 của mẫu), mục con `### 4.1 …` (Heading 3). Không viết `#` trong report; heading 1 do script lấy từ mẫu (`II. Software Requirement Specification`) hoặc dựng cho R7 (`III. …`).
- Hình: `![Câu kết luận.](../../diagrams/r3-wf-01.png)` → script thêm "Figure n. ". Bảng: dòng `Table: chú thích` sau bảng → "Table n. ".
- Đánh dấu: `[[TEAM: Txx mô tả]]`, `[[PENDING lát N]]`. Ghi chú nguồn: `<!-- src: … -->`.

---

### Task 1: Mẫu v2, `.gitignore`, công cụ ghim phiên bản

**Files:**
- Create: `docs/ho-so/mau/*` (chép từ `D:/Projects/CampusStay FPT/docs/SEP490_template`, checkout chính; worktree không có thư mục này)
- Modify: `.gitignore` (thêm `docs/SEP490_template/`, `docs/ho-so/build/.tools/`)
- Create: `docs/ho-so/build/package.json`, `tools.json`, `tools.mjs`, `README.md`
- Commit cùng: `docs/ho-so/huong-dan-mon-hoc.md` (đã sinh)

**Interfaces:**
- Produces: `toolPaths(): {pandoc: string, plantumlJar: string}` trong `tools.mjs`; ném lỗi kèm câu "chạy npm run tools" khi thiếu, khi `pandoc --version` dòng đầu khác `pandoc <version>`, hoặc sha256 của jar khác `tools.json`.

- [ ] **Step 1:** Chép đúng 10 file mẫu; `git status` không hiện `docs/SEP490_template`.
- [ ] **Step 2:** Tra bản phát hành mới nhất: pandoc (`github.com/jgm/pandoc/releases`, gói `windows-x86_64.zip`), PlantUML (`repo1.maven.org/maven2/net/sourceforge/plantuml/plantuml/`). Ghi version, URL, sha256 (pandoc: checksum trên trang phát hành nếu có, kèm sha256 tự tính; PlantUML: kiểm `.sha1` của Maven rồi ghi sha256 tự tính) vào `tools.json`.
- [ ] **Step 3:** `tools.mjs`: `npm run tools` tải về `.tools/`, kiểm sha256, giải nén pandoc. Chạy, rồi `node -e "import('./tools.mjs').then(m=>console.log(m.toolPaths()))"` in hai đường dẫn.
- [ ] **Step 4:** `npm i fflate` (dependency duy nhất), `package-lock.json` commit.
- [ ] **Step 5:** Commit `chore(lat-20a): mẫu v2, trang môn học, công cụ sinh hồ sơ ghim phiên bản`.

### Task 2: Tiền xử lý Markdown và danh sách cho nhóm

**Files:**
- Create: `docs/ho-so/build/lib/markdown.mjs`, `test/markdown.test.mjs`, `docs/ho-so/CAN-NHOM-DIEN.md`

**Interfaces:**
- Produces:
  - `parseReport(text: string): {meta: Record<string,string>, changes: string[][], body: string}` — `meta` từ khối `---`, `changes` là các dòng bảng dưới `## Record of Changes` (không gồm tiêu đề), `body` phần còn lại.
  - `scanMarkers(text: string, file: string): {team: {id: string|null, text: string, file: string, line: number}[], pending: {slice: string, file: string, line: number}[]}`
  - `checkTeamList(team, listText: string): string[]` — trả danh sách lỗi: marker không có `Txx`, hoặc `Txx` không có dòng `| Txx |` trong `CAN-NHOM-DIEN.md`.
  - `toPandoc(body: string, counters: {fig: number, tab: number}): string` — gỡ `<!-- … -->`, bọc marker thành `[\[\[TEAM: …\]\]]{custom-style="Marker"}`, thêm "Figure n. " vào chú thích ảnh và "Table n. " vào dòng `Table:`; cập nhật `counters` (R7 truyền cùng một `counters` qua các chương).

- [ ] **Step 1: Test** (`node --test`):
  - `parseReport` của fixture trả `meta.report === '3'`, 1 dòng changes, body bắt đầu bằng `## 1.`.
  - `markers in table cells are counted and styled`: dòng `| FR-01 | x [[TEAM: T01 a]] y [[PENDING lát 32]] |` → `team.length 1`, `pending.length 1`, `toPandoc` chứa `custom-style="Marker"` hai lần và vẫn đúng 1 dòng bảng.
  - `team marker missing from list fails`: marker `T99` với list chỉ có `T01` → mảng lỗi có `T99`; marker không có mã → lỗi.
  - `toPandoc` với 2 ảnh, 1 bảng, counters bắt đầu `{fig:2,tab:0}` → "Figure 3. ", "Figure 4. ", "Table 1. ".
- [ ] **Step 2:** Chạy, thấy FAIL.
- [ ] **Step 3:** Viết `markdown.mjs`.
- [ ] **Step 4:** Chạy, PASS.
- [ ] **Step 5:** `CAN-NHOM-DIEN.md`: bảng `| Mã | Report | Mục | Cần gì | Ví dụ | Đã điền |`, các dòng biết trước của thiết kế mục 7: T01 R1§2 mảng phụ trách, T02 R1§10 ngày GVHD đồng ý, T03 R2§4 ai làm ai review, T04 R2§11 link biên bản họp, T05 R5§6 người UAT và phản hồi, T06 R7 VIII.4 đóng góp từng người, T07 R7 Acknowledgement. Dòng của R3 thêm ở Task 6–9.
- [ ] **Step 6:** Commit `feat(lat-20a): đọc Markdown hồ sơ, đếm chỗ đánh dấu`.

### Task 3: Ghép vào mẫu Word, sinh lại giống hệt

**Files:**
- Create: `docs/ho-so/build/lib/docx.mjs`, `build.mjs`, `test/build.test.mjs`, `test/fixtures/r3-mini.md`, `test/fixtures/CAN-NHOM-DIEN.md`

**Interfaces:**
- Consumes: `toolPaths()`, `parseReport`, `toPandoc`, `scanMarkers`, `checkTeamList`.
- Produces:
  - `makeReference(templatePath, outPath)`: chép mẫu, thêm style ký tự `Marker` (`<w:highlight w:val="yellow"/>`) vào `styles.xml`.
  - `renderDocx({templatePath, cutAfterHeading1: number, meta, changes, pandocMarkdown, outPath, resourcePath})`: chạy pandoc (`-f markdown -t docx --reference-doc <ref>`, env `SOURCE_DATE_EPOCH` cố định), lấy phần thân mẫu từ đầu tới hết đoạn Heading1 thứ `cutAfterHeading1` (R1–R6: 2, tức hết `II. …`; R7: 0 = trước Heading1 đầu tiên), thay `<Campus>, <Month> <Year>` bằng `meta.campus`, `meta.date`, điền bảng Record of Changes (nhân bản dòng mẫu thứ hai, bỏ dòng trống còn lại), chép ảnh và quan hệ (`rId`) mà phần bìa dùng sang gói pandoc với `rId` mới, đặt ngày trong `docProps/core.xml` = `meta.date` cố định, nén bằng `fflate.zipSync` với `mtime` cố định và thứ tự file sắp xếp.
  - `build({root, only?: string[]}): {outputs: string[], counts: {team, pending, perReport}}`; lỗi `checkTeamList` thì ném `BuildError` liệt kê file:dòng.
- `build.mjs` CLI: in bảng đếm `[[TEAM]]`, `[[PENDING]]` theo report và theo lát; mã thoát 1 khi có lỗi.

- [ ] **Step 1: Test:**
  - `two builds are byte-identical`: build fixture vào hai thư mục tạm → `Buffer.equals` cho mọi file .docx.
  - `team marker missing from list fails`: fixture có `T99` → `build` ném lỗi chứa `r3-mini.md:` và `T99`.
  - `cover and record of changes kept`: giải nén đầu ra, `document.xml` chứa `Record of Changes`, chứa ngày của dòng changes, không còn `&lt;Campus&gt;`, có `w:rStyle w:val="Marker"`; chứa đoạn có style `Heading2` với chữ `1. Introduction`; không còn chữ `<<Sample` hay đoạn chỉ dẫn màu xanh của mẫu.
- [ ] **Step 2:** FAIL. **Step 3:** viết. **Step 4:** PASS.
- [ ] **Step 5:** Mở bản fixture bằng Word (hoặc chuyển PDF bằng Word qua PowerShell COM, chỉ đọc) xem bìa, mục lục, Record of Changes, style tiêu đề so với mẫu; chụp ảnh lưu `docs/ho-so/build/test/anh/` để dùng trong PR (không commit ảnh fixture nếu nặng; ảnh PR lấy từ R3 thật ở Task 10).
- [ ] **Step 6:** Commit `feat(lat-20a): sinh Word từ mẫu v2, sinh lại giống hệt`.

### Task 4: Ghép R7

**Files:**
- Create: `docs/ho-so/build/lib/r7.mjs`, `test/r7.test.mjs`, `docs/ho-so/r7-final-report.md` (khung: `## Abstract`, `## Acknowledgement` chứa `[[TEAM: T07 …]]`, `## Definition and Acronyms`, `## VIII. Conclusion` với 5 mục con `[[PENDING lát 20e]]`, `## References`)

**Interfaces:**
- Produces: `assembleR7(root): {markdown: string, warnings: string[]}`. Thứ tự: phần đầu r7 (Abstract, Acknowledgement), Definition and Acronyms = bảng thuật ngữ lấy từ R3 mục 1 (bảng đầu tiên dưới `## 1. Introduction`, nhận diện qua cột `Term`), rồi từng chương `# <La Mã>. <title>` với thân report đã bỏ Record of Changes, giữ nguyên bậc heading (mẫu R7: chương Heading1, mục Heading2, mục con Heading3, trùng bậc với từng report nên "hạ cấp" của thiết kế 5.3 chỉ là thay Heading1 `II. …` của report bằng `# <La Mã>. …`), bỏ chương IV, rồi `# VIII. Conclusion`, `# References`. Report thiếu → `warnings` có "R1 chưa viết, bỏ qua".
- `build()` gọi `renderDocx` với mẫu R7, `cutAfterHeading1: 0`, `counters` chung.

- [ ] **Step 1: Test** `r7 skips missing reports and keeps roman numerals`: thư mục tạm chỉ có r3 và r7 → markdown chứa `# III. Software Requirement Specification`, không chứa `# I.`, `# IV.`; `warnings` có 5 dòng (R1, R2, R4, R5, R6); bảng thuật ngữ R3 xuất hiện dưới `Definition and Acronyms`; số hình nối tiếp (R3 có 2 hình → R7 có Figure 1, 2 trong chương III).
- [ ] **Step 2–4:** FAIL → viết → PASS.
- [ ] **Step 5:** Commit `feat(lat-20a): ghép R7 từ các report đã có`.

### Task 5: Sơ đồ PlantUML và `docs/diagrams/README.md`

**Files:**
- Create: `docs/ho-so/build/lib/diagrams.mjs`, `test/diagrams.test.mjs`, `docs/diagrams/README.md`, `docs/diagrams/style.iuml`

**Interfaces:**
- Produces: `renderDiagrams(dir): {rendered: string[], skipped: string[]}`. Mỗi `*.puml`: băm sha256 (nội dung + `style.iuml` + version PlantUML) so với `.render-hash.json`; khác hoặc thiếu png thì `java -jar plantuml.jar -tpng -charset UTF-8`, rồi lưu băm. Lỗi cú pháp PlantUML (mã thoát khác 0) → ném lỗi kèm tên file. `build()` gọi trước khi sinh report.

- [ ] **Step 1: Test** `diagram is not re-rendered when source hash is unchanged`: thư mục tạm, 1 file `@startuml\n!pragma layout smetana\nA -> B\n@enduml` → lần 1 `rendered` 1, lần 2 `skipped` 1 và mtime png không đổi; file sai cú pháp → ném lỗi có tên file.
- [ ] **Step 2–4:** FAIL → viết → PASS.
- [ ] **Step 5:** `README.md` (tiếng Việt): bảng 12 loại sơ đồ với report, số lượng (thiết kế mục 5.6); với mỗi loại chép "Ký pháp cần đúng", "Phải có", "Tránh", "Checklist riêng" từ `huong-dan-mon-hoc.md`; checklist chung DG_COMMON; cách render (`npm run build` hoặc `java -jar …`), quy ước tên file `r<report>-<loại>-<tên>.puml`, `!pragma layout smetana` ở mọi sơ đồ cần bố cục. `style.iuml`: font Arial, màu cam FPT `#F37021` cho viền nhấn, nền trắng.
- [ ] **Step 6:** Commit `feat(lat-20a): render PlantUML có băm, quy tắc sơ đồ`.

### Task 6: R3 mục 1–3 (giới thiệu, actor, business rules)

**Files:**
- Create: `docs/ho-so/r3-software-requirement-specification.md`
- Modify: `docs/ho-so/CAN-NHOM-DIEN.md`, `docs/nghiep-vu/xep-loai-ton-dong.md` (khi thấy lệch)

Nội dung (tiếng Anh, theo chỉ dẫn màu xanh của mẫu R3 và checklist R3 trong `huong-dan-mon-hoc.md`):

- **Mục 1:** mục đích; phạm vi một đoạn, dẫn "Report 1 section 5"; bảng `Term | Definition | On-screen term (Vietnamese)` chỉ thuật ngữ nghiệp vụ (term, renewal window, hold, bed, booking, application, allocation run, invoice, refund queue, overstay, credit score, utility run, inspection record, door code, damage charge, dispute…; cột tiếng Việt lấy chữ trên màn hình, `frontend/src`, `mobile/lib/labels.dart`); "Figure: Context diagram, see Report 1 section 3 `[[PENDING lát 20d]]`".
- **Mục 2:** actor theo `auth/Role` (STUDENT, DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN), quyền đọc từ `SecurityConfig` và `@PreAuthorize` của controller; hệ thống ngoài: dịch vụ email (SMTP; Mailpit ở bản dev), thông báo đẩy (`common/PushClient`, ghi rõ dịch vụ thật đọc từ code), cổng thanh toán SePay + VietQR (`payment/SepayAdapter`), hệ thống đào tạo nếu code có (nếu không: dữ liệu sinh viên nhập từ file, BR-TK-06), lưu ảnh (R2 nếu code dùng), dịch vụ AI Claude API `[[PENDING lát 32]]`; tác nhân thời gian `jobs/JobScheduler` (mỗi phút; `DailyJob`, `InstantJob`). Bảng `Actor | Type | Description | Goals | Frequency of use`; đoạn riêng stakeholder không phải actor (Ban quản lý KTX, phụ huynh nếu có trong tài liệu, GVHD) — chỉ ghi khi có nguồn.
- **Mục 3:** bảng `ID | Rule | Type | Source | Enforcement (hard/soft) | Exceptions` đủ 85 dòng, theo thứ tự `quy-tac.md`, mỗi BR một câu tiếng Anh, giữ con số; Type theo Wiegers (Fact, Constraint, Action enabler, Inference, Computation); Source dịch: "FPT: Dormitory Handbook", "BA decision 13/12/2026", "CampusStay: slice N spec". BR-TT-02, BR-HOAN-02, BR-HOAN-08 ghi `Withdrawn (slice 23)`. **Moved to UI:** BR-UT-04 (xem điểm trên web, app) — dòng giữ mã, Rule = "Moved to UI: see UI-xx in section 5"; kiểm thêm BR nào khác chỉ là yêu cầu giao diện, nếu có thì làm như vậy và ghi lý do trong PR.
- Mỗi BR: đối chiếu cột Code của `quy-tac.md` với code (grep tên hàm/hằng). Lệch → dòng mới trong `xep-loai-ton-dong.md` mục 7.8 (cột như các mục khác, Kết luận "Lỗi thật" hoặc "Tài liệu sai", Lát "GĐ3") và ghi lại cho PR.
- Ghi chú nguồn: `<!-- src: grep -c '^| BR-' docs/nghiep-vu/quy-tac.md → 85 -->`, tương tự số actor.

- [ ] **Step 1:** Viết mục 1–3. **Step 2:** `npm run build` không lỗi (lint của Task 9 chưa có). **Step 3:** Commit `docs(lat-20a): R3 mục 1–3`.

### Task 7: R3 mục 4.1–4.3 (workflow, use case, FR)

**Files:** Modify r3 md; Create `docs/diagrams/r3-wf-01-register-pay.puml`, `r3-wf-02-allocate.puml`, `r3-wf-03-stay.puml`, `r3-wf-04-utility-debt.puml`, `r3-usecase-student.puml`, `r3-usecase-staff.puml` (+ png).

Quyết định chốt (thiết kế mục 5.4):
- **WF lõi:** WF-01 Register for a dorm bed and pay (kịch bản demo bước 2–3; thiết kế ghi "and pay the deposit" nhưng BR-TT-03 đã bỏ cọc, nên tên là "Register for a dorm bed and pay the term fee" — ghi lý do trong PR), WF-02 Allocate rooms for a term (bước 5), WF-03 Check in, change room, check out and settle (bước 6, 7, 10), WF-04 Bill utilities and track debt (bước 9, 6b, 11). Mục 4.1 có một đoạn luồng tổng quát + mỗi WF 3–5 câu (trigger, kết quả, ngoại lệ chính) và một activity diagram có swimlane (actor + "CampusStay" + hệ thống ngoài khi có), mã BR ở mọi điểm rẽ, có nhánh ngoại lệ (hết hạn giữ chỗ BR-DK-05/BR-TT-07, nhóm quá cỡ BR-XP-01, khiếu nại BR-BT-04, chỉ số nhỏ hơn BR-DN-08…).
- **Use case:** ≥ 20 UC mức trung bình, tên động từ + tân ngữ, không tách CRUD. Danh sách khởi đầu (chỉnh theo code, giữ ≥ 20):
  Student: UC-01 Sign in with OTP, UC-02 Complete lifestyle survey, UC-03 Renew the current bed, UC-04 Register for a new bed, UC-05 Form a roommate group, UC-06 Pay an invoice by VietQR, UC-07 Cancel an unpaid application, UC-08 Submit a check-in inspection record, UC-09 Review the checkout statement and dispute, UC-10 Provide a refund bank account and track refunds, UC-11 View credit score and violations.
  Staff/Manager/Accountant/Admin: UC-12 Set up a term with dates and prices, UC-13 Import students, UC-14 Run room allocation (preview and commit), UC-15 Assign a bed manually, UC-16 Check a student in, UC-17 Transfer a student to another bed, UC-18 Check a student out and settle, UC-19 Handle a forced leave (reserved or dropped), UC-20 Decide a damage dispute, UC-21 Record and cancel a violation, UC-22 Enter utility meter readings, UC-23 Issue the term utility bill, UC-24 Match a bank transfer manually, UC-25 Mark a refund as paid (and bounced), UC-26 Write off a debt, UC-27 Manage staff accounts, UC-28 Change business settings, UC-29 Verify audit log integrity, UC-30 Complete room check and door-code task.
  Time actor: UC-31 Run scheduled jobs (dẫn sang 4.5).
  Bảng `ID | Use case | Actor | Description | Core workflow`; đặc tả đầy đủ (bảng Field/Content của mẫu) cho UC thuộc WF lõi; exception flow dẫn tới BR. Use case diagram tách hai hình (sinh viên; nhân viên) vì > 20 UC.
- **FR:** `FR-xx` mỗi FR một câu "The system shall …", cột `Actor | UC | BR | Priority (MoSCoW) | Acceptance criteria`; FR Must có Given/When/Then. Ma trận phân quyền `Function | STUDENT | DORM_STAFF | DORM_MANAGER | ACCOUNTANT | SUPER_ADMIN` lấy từ `SecurityConfig` và `@PreAuthorize`/`hasRole` của controller; ghi lệnh grep trong ghi chú nguồn.

- [ ] **Step 1:** Viết 4.1 + 4 sơ đồ, build, mở png kiểm swimlane và mã BR. **Step 2:** 4.2 + 2 sơ đồ. **Step 3:** 4.3 + ma trận. **Step 4:** Build sạch. **Step 5:** Commit `docs(lat-20a): R3 mục 4.1–4.3`.

### Task 8: R3 mục 4.4–4.6, 5 (vòng đời, tác vụ nền, AI, giao diện)

**Files:** Modify r3 md; Create `docs/diagrams/r3-state-*.puml`, `r3-screenflow-staff.puml`, `r3-screenflow-student-web.puml`, `r3-screenflow-app.puml`.

Quyết định chốt:
- **State machine có sơ đồ** (thực thể chính, tên trạng thái đúng enum/CHECK trong code): Term `TermStatus` (DRAFT, OPEN, ACTIVE, CLOSED); Application `ApplicationStatus` (PENDING_PAYMENT, PAID_WAITING_ALLOCATION, ALLOCATED, LATE_PAYMENT_HOLD, EXPIRED, CANCELLED); Booking (CHECK ở `V14`: ASSIGNED, CHECKED_IN, OVERSTAY, CHECKOUT_PENDING, CHECKOUT_REVIEW, CHECKED_OUT, TRANSFERRED, CANCELLED, NO_SHOW); Invoice `InvoiceStatus` (UNPAID, PARTIALLY_PAID, PAID, CANCELLED); Allocation run (`V7`: PREVIEW, COMMITTED, DISCARDED, STALE); Damage charge (`V13`: PENDING, DISPUTED, DECIDED, ISSUED, WAIVED); Utility run (`V21`: OPEN, PREVIEWED, ISSUED). Mỗi cái: bảng trạng thái và nghĩa, bảng `From | Event | Guard (BR) | To | Actor`, bảng chuyển bị cấm. Chuyển trạng thái đọc từ service (không đoán); thấy chuyển không có BR → ghi "no BR" và đưa vào xep-loai-ton-dong.
- **Chỉ bảng, không sơ đồ:** Room (ACTIVE, INACTIVE), Bed (ACTIVE, MAINTENANCE, STAFF_ONLY), Student academic status (ACTIVE, RESERVED, DROPPED), Staff task (OPEN, DONE), bản ghi `V5` HELD/SETTLED (đọc tên bảng trước), tài khoản nhân viên (khóa/mở).
- **4.5:** bảng `NS-xx | Function | Trigger | Input | Output | BR` cho mọi lớp `DailyJob`/`InstantJob` (grep `implements DailyJob\|implements InstantJob`; hiện có 9: AuditCheckJob, ExpireHoldsJob, TermStatusJob, NoShowJob, RolloverJob, DebtReminderJob, CheckInReportJob, OverstayJob, SettlementDueJob — đếm lại bằng lệnh), cộng `JobScheduler` mỗi 60 giây, webhook SePay, email, thông báo đẩy.
- **4.6:** "AI-01 Explain a room match" và bảng Field/Content để `[[PENDING lát 32]]`.
- **Mục 5:** mã UI-xx: web nhân viên theo route trong `frontend/src/App.tsx` (24 route trừ `*`), web sinh viên (6 route `/student…`), app (`mobile/lib/screens/*.dart`, 14 file, gộp camera vào màn biên bản nếu chỉ là phần của nó). Bảng `UI ID | Screen (tên trên màn hình) | Application | Actor | Linked FR`; mỗi UI ≥ 1 FR. Ba screen flow. Ảnh: dùng lại ảnh đã chụp trên máy dev với dữ liệu demo ở `docs/thiet-ke/chup/lat-28` (web nhân viên, 1366px), `lat-29` (web sinh viên, 1366px), `lat-30` (app) — README của các thư mục đó ghi chụp trên dữ liệu demo, database riêng. Chỉ nhúng ảnh của màn thuộc WF lõi (khoảng 12–16 ảnh, để file Word không quá nặng); màn khác ghi đường dẫn ảnh trong bảng. Màn thuộc WF lõi chưa có ảnh → chụp trên stack dev (Global Constraints), lưu `docs/thiet-ke/chup/lat-20a/` kèm README. Yêu cầu chung giao diện (Moved to UI BR) ghi ở cuối mục.

- [ ] **Step 1:** 4.4 + 7 sơ đồ. **Step 2:** 4.5, 4.6. **Step 3:** mục 5 + 3 screen flow + ảnh. **Step 4:** Build sạch. **Step 5:** Commit `docs(lat-20a): R3 mục 4.4–5`.

### Task 9: R3 mục 6–9 và lint

**Files:** Modify r3 md; Create `docs/ho-so/build/lib/lint.mjs`, `test/lint.test.mjs`.

- **Mục 6:** một dòng cho mỗi luồng dữ liệu với bên ngoài (là mũi tên của Context diagram lát 20d sẽ vẽ): email (OTP, mật khẩu tạm, nhắc nợ), thông báo đẩy, SePay webhook vào, VietQR (ảnh QR do client dựng hay server — đọc code), lưu ảnh, Claude API `[[PENDING lát 32]]`, nhập file sinh viên, xuất CSV hoàn tiền cho ngân hàng.
- **Mục 7:** 4–8 NFR, chỉ từ thứ đã đo hoặc đã cam kết: tải đăng ký (`docs/k6/BAO-CAO-DANG-KY.md`, `docs/k6/do-2026-12-11`), bảo mật (`docs/bao-mat/KET-QUA-KIEM-THU.md`), toàn vẹn nhật ký (BR-NK-02/03, test hiện có), giới hạn OTP (BR-TK-02), hết hạn phiên (BR-TK-03)… Mỗi NFR: đặc tính ISO/IEC 25010, chỉ số, ngưỡng, điều kiện đo, cách đo, nguồn. Ngưỡng chưa đo → không đặt; NFR đo ở lát 33 ghi `[[PENDING lát 33]]` cho kết quả, ngưỡng phải lấy từ cam kết đã có.
- **Mục 8:** `C-xx | Constraint | Source`: quy chế FPT (Cẩm nang), phiếu đề tài (cơ sở Tân Uyên, Android), app 1.2.1 đã phát hành chỉ được thêm trường API (thiết kế giai đoạn 1/2), dữ liệu cá nhân (email, MSSV) không đưa lên VPS demo… mỗi dòng có nguồn trong repo.
- **Mục 9:** bảng `BR | UC | FR | UI`, đủ 85 BR (Withdrawn ghi "—, withdrawn"), ô trống có câu giải thích.
- **Lint** `lintR3(markdown): string[]` (build gọi khi có r3): số dòng `| BR-` ở mục 3 = số mã trong `quy-tac.md` và cùng tập mã; mọi BR có ở mục 9; mọi FR Must có UC và có "Given"; mọi UI có ≥ 1 FR; mọi `FR-xx`/`UC-xx`/`UI-xx` được dẫn đều có định nghĩa. Test: thiếu một BR ở mục 9 → lỗi nêu mã; UI không FR → lỗi.

- [ ] **Step 1:** Test lint FAIL → viết → PASS. **Step 2:** Viết mục 6–9. **Step 3:** `npm run build` sạch, lint không lỗi. **Step 4:** Commit `docs(lat-20a): R3 mục 6–9, kiểm truy vết`.

### Task 10: Kiểm cuối, ảnh so sánh, PR

- [ ] **Step 1:** `cd docs/ho-so/build && npm test` → mọi test PASS. `npm run build` hai lần → `git status --porcelain` rỗng sau lần hai.
- [ ] **Step 2:** Mở `xuat/` R3 và R7 bằng Word (chỉ đọc), cập nhật mục lục trong bản xem; chụp bìa, Record of Changes, 2–3 trang R3 (bảng BR, một activity diagram, bảng FR) cạnh trang tương ứng của mẫu v2. Lưu ảnh ngoài repo (scratchpad) và đưa vào PR.
- [ ] **Step 3:** Đếm bằng lệnh, ghi vào PR: BR, UC, FR (và FR Must), UI, NFR, `[[TEAM]]`, `[[PENDING]]` (theo lát), sơ đồ.
- [ ] **Step 4:** Bảng checklist chung (CHECK_COMMON, DG_COMMON) và checklist R3 trong `huong-dan-mon-hoc.md`: mỗi dòng Đạt hoặc lý do.
- [ ] **Step 5:** Danh sách code làm khác quy tắc (các dòng mục 7.8 mới).
- [ ] **Step 6:** Push nhánh, mở PR vào `main` bằng `gh pr create` (tiếng Việt, không dòng ghi công). Không merge.
