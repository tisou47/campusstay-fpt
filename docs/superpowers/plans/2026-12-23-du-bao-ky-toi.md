# Dự báo kỳ tới — kế hoạch triển khai

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Quản lý và kế toán xem dự báo số người ở, tỉ lệ lấp đầy, tiền phòng của kỳ gần nhất chưa bắt đầu, biết vì sao ra số đó và công thức từng sai bao nhiêu.

**Architecture:** Package mới `forecast`. `Forecaster` là hàm thuần (không Spring, không CSDL, không giờ hệ thống). `TermHistory` đọc lịch sử, `ForecastService` ghép lịch sử với số đơn đang có. Phần gọi Claude có lưu theo nội dung được tách khỏi `allocation` để hai module dùng chung.

**Tech Stack:** Spring Boot 4.2 / Java 21 / PostgreSQL / Flyway; React + Ant Design + TanStack Query. Không thêm thư viện. App Flutter không đổi.

**Spec:** `docs/superpowers/specs/2026-12-23-du-bao-ky-toi-design.md` (Leader duyệt 23/12/2026)

**Phân công:** phiên `campusstay-fpt-51` viết mã. Phiên điều phối duyệt từng việc, chạy lại toàn bộ test và thử tay.

## Global Constraints

- Nhánh viết mã `claude/du-bao-ky-toi-dev`, tách từ `claude/du-bao-ky-toi`. Commit bằng tisou47, không dòng ghi công, không push, không mở PR, không merge, không `git add` cả thư mục gốc.
- Mỗi test thấy đỏ đúng lý do trước khi viết mã. Thay đổi nhỏ nhất đủ đạt yêu cầu; không sửa mã không liên quan.
- Ngày theo `clock` và `ClockConfig.ZONE`. API cũ không đổi: app 1.3.0 đang dùng.
- Xem: `DORM_MANAGER`, `ACCOUNTANT`. Ghi kỳ cũ: `DORM_MANAGER`.
- Không gửi cho AI: tên, MSSV, email, id, số phòng.
- CSDL `campusstay_fpt` của người dùng không được đụng tới. Test dùng Testcontainers và `FakeClaude`, không gọi Claude thật.
- Chữ trên màn hình bằng tiếng Việt; trong tài liệu gọi "Leader".

## Quyết định thêm

1. **Người đã ở trong kỳ** = sinh viên có booking của kỳ với `check_in_date IS NOT NULL`, đếm một lần, tính vào loại phòng và giới tính của phòng ở booking mới nhất. Không lọc theo trạng thái: kỳ đã đóng thì mọi booking là `CHECKED_OUT`.
2. **Người gia hạn của kỳ** = người đã ở có đơn `RENEWAL` trạng thái `ALLOCATED` của kỳ đó. Kỳ không có đơn nào ở `room_applications` thì gia hạn là `null` (không rõ), và người mới cũng `null`.
3. **Kỳ liền trước** là mùa liền trước theo thứ tự SPRING, SUMMER, FALL. Thiếu kỳ liền trước thì tỉ lệ gia hạn của kỳ đó là `null`. Kỳ liền trước có 0 người cũng `null`, không chia cho 0.
4. **Quy tắc `Q`**: chuỗi gồm các kỳ có giá trị khác `null`. Có từ 3 giá trị **và** có giá trị của cùng mùa đúng năm trước thì lấy giá trị đó; còn lại lấy trung bình của tối đa 3 giá trị gần nhất; không có giá trị nào thì `null`. "Từ 3 kỳ" đếm số giá trị, không đếm số kỳ.
5. Không có tỉ lệ gia hạn lẫn số người mới (chỉ có một kỳ, không rõ gia hạn): dự báo tổng số người = `Q`(số người ở), coi như một nhóm, chia theo tỉ trọng người ở. Màn hình ghi cách này trong "Cách tính". Khi đó số đơn đã trả tiền của hai loại cộng chung, và đợt coi là hết khi cả hai đợt đã hết.
6. **Chia ô** (loại phòng × giới tính): gia hạn theo số người đang ở của từng ô; người mới theo tổng người mới của tối đa 3 kỳ gần nhất có số, thiếu thì theo người ở. Sau đó áp dụng "dùng số thật" cho từng ô.
7. **Đơn đã trả tiền** = `PAID_WAITING_ALLOCATION` hoặc `ALLOCATED` của kỳ dự báo. Đơn đang giữ chỗ chưa trả tiền không tính. Chưa hết đợt (kể cả trước giờ mở: dữ liệu demo có 44 đơn đã trả tiền trước giờ mở đợt đăng ký): lấy số lớn hơn theo từng ô. Sau giờ đóng đợt: đúng bằng số đơn. Mốc chưa đặt thì coi như chưa mở. `BEFORE` và `OPEN` chỉ khác nhau ở chữ trên màn hình.
8. **Làm tròn**: tính bằng số lẻ tới cuối, rồi làm tròn các ô theo phần dư lớn nhất để tổng các ô bằng tổng đã làm tròn. Bảng trên màn hình phải cộng lại đúng.
9. **Số giường** của kỳ dự báo và kỳ đang ở: như `QuotaService` (giường, phòng, tòa đang dùng; loại phòng đang dùng). Kỳ đã đóng: bản chụp trong `term_beds`; chưa có bản chụp thì số hiện tại, `bedsKnown = false`.
10. Chụp giường nằm trong giao dịch của `TermService.changeStatus` khi sang `CLOSED`. Loại phòng đã ngừng dùng mà kỳ đó có người ở thì vẫn phải có dòng.
11. **Tự chấm** một kỳ chỉ nhận danh sách kỳ trước nó, không nhận đơn đã trả tiền, dùng số giường của chính kỳ đó. Kỳ đang ở cũng được chấm. So bằng tỉ lệ lấp đầy, lệch tính theo điểm phần trăm.
12. Tỉ lệ lấp đầy tối đa 100. Tổng giường bằng 0 thì tỉ lệ là `null`.
13. **Trả chậm điện nước** của kỳ trong hệ thống tính trực tiếp từ hóa đơn `UTILITY` không bị hủy: mẫu là hóa đơn đã trả đủ hoặc đã quá hạn; tử là trả sau hạn hoặc quá hạn chưa trả đủ. Mẫu bằng 0 thì `null`.
14. Kỳ nhập tay trùng mùa và năm với một kỳ trong hệ thống bị từ chối (409). Sau này kỳ đó được tạo trong hệ thống thì số của hệ thống được dùng.

## Review Focus

1. Kỳ đã đóng, mọi người trả phòng: lịch sử phải giữ nguyên số người, không về 0.
2. Kỳ trước không có người, hoặc chưa rõ gia hạn: không được chia cho 0, không được coi "không rõ" là 0.
3. Đang trong đợt mà số đơn đã trả tiền lớn hơn dự báo: dự báo không được thấp hơn số đã trả tiền.
4. Tự chấm vô tình dùng số của chính kỳ đang chấm: sai lệch sẽ đẹp giả.
5. AI viết một con số không có trong bảng: cả nhận xét phải bị bỏ, không lưu.

---

### Việc 1: Lịch sử từng kỳ

**Files:** Create `db/migration/V39__forecast.sql`, `forecast/TermHistory.java`, `forecast/PastTermService.java`, `forecast/AdminPastTermController.java`; Modify `inventory/TermService.java`; Test `forecast/TermHistoryIT.java`, `forecast/PastTermIT.java`.

**Bảng**
```sql
CREATE TABLE term_beds (term_id BIGINT REFERENCES academic_terms (id) ON DELETE CASCADE, room_type_id BIGINT REFERENCES room_types (id),
    gender VARCHAR(10) CHECK (gender IN ('MALE','FEMALE')), beds INT NOT NULL CHECK (beds >= 0), PRIMARY KEY (term_id, room_type_id, gender));
CREATE TABLE past_terms (id BIGSERIAL PRIMARY KEY, season VARCHAR(10) NOT NULL CHECK (season IN ('SPRING','SUMMER','FALL')),
    year INT NOT NULL CHECK (year BETWEEN 2000 AND 2100), late_percent NUMERIC(4,1) CHECK (late_percent BETWEEN 0 AND 100),
    source VARCHAR(200) NOT NULL, updated_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_by BIGINT, UNIQUE (season, year));
CREATE TABLE past_term_rooms (past_term_id BIGINT REFERENCES past_terms (id) ON DELETE CASCADE, room_type_id BIGINT REFERENCES room_types (id),
    gender VARCHAR(10) CHECK (gender IN ('MALE','FEMALE')), beds INT NOT NULL CHECK (beds >= 0), residents INT NOT NULL CHECK (residents >= 0),
    renewals INT CHECK (renewals BETWEEN 0 AND residents), PRIMARY KEY (past_term_id, room_type_id, gender));
```

**Interfaces (Produces)**
- `record Cell(long roomTypeId, Gender gender)`; `record Figures(int beds, int residents, Integer renewals)`
- `record PastTerm(Season season, int year, boolean manual, String source, boolean bedsKnown, Double latePercent, Map<Cell, Figures> cells)`
- `TermHistory.before(LocalDate startDate): List<PastTerm>`, cũ trước mới sau; gồm kỳ `ACTIVE`, `CLOSED` có ngày bắt đầu trước `startDate`, và kỳ nhập tay chưa có trong hệ thống.
- `TermHistory.snapshotBeds(long termId)`, gọi từ `TermService.changeStatus`; chạy lại không đổi bản đã có.

**API** `/api/v1/admin/past-terms`
- `GET` → `[{id, season, year, name, latePercent, source, rooms: [{roomTypeId, roomTypeName, gender, beds, residents, renewals}]}]`, mới trước.
- `POST`, `PUT /{id}` nhận `{season, year, latePercent, source, rooms: [{roomTypeId, gender, beds, residents, renewals}]}`; `DELETE /{id}`. `source` bắt buộc, tối đa 200 ký tự. Mỗi lần ghi có một dòng nhật ký.
- 422 `PAST_TERM_NOT_OVER` (kỳ chưa kết thúc, xét theo năm và mùa so với hôm nay), `PAST_TERM_NUMBERS` (gia hạn lớn hơn người ở, người ở quá 2 lần số giường, ô lặp, không có ô nào có giường); 409 `PAST_TERM_EXISTS`. Câu báo bằng tiếng Việt, nói đúng ô sai.

- [ ] Test lịch sử: kỳ đã đóng với mọi booking `CHECKED_OUT` vẫn đủ người; `ASSIGNED`, `NO_SHOW`, `CANCELLED` không tính; đổi phòng sang loại khác đếm một lần ở loại cuối; kỳ không có đơn thì `renewals` null; thêm giường sau khi đóng kỳ không đổi `beds`; kỳ đóng trước khi có bản chụp có `bedsKnown = false`.
- [ ] Test trả chậm: trả đúng hạn, trả muộn, quá hạn chưa trả, chưa tới hạn (không tính), đã hủy (không tính).
- [ ] Test kỳ nhập tay: đủ quyền, đủ mã lỗi, trùng kỳ hệ thống, sửa, xóa, nhật ký; hai người cùng thêm một kỳ thì một người nhận 409, không phải 500.
- [ ] Viết mã, test xanh, commit.

### Việc 2: Công thức và API dự báo

**Files:** Create `forecast/Forecaster.java`, `forecast/ForecastService.java`, `forecast/ForecastController.java`; Test `forecast/ForecasterTest.java`, `forecast/ForecastIT.java`.

**Interfaces**
- `enum Phase { BEFORE, OPEN, CLOSED }`; `record Paid(Phase renewalPhase, Phase newPhase, Map<Cell,Integer> renewals, Map<Cell,Integer> fresh)`
- `Forecaster.forecast(Season season, int year, List<PastTerm> history, Map<Cell,Integer> beds, Paid paid): Result`
- `Result(List<CellResult> cells, int residents, int beds, Double rate, Double renewalRate, Integer renewals, Integer fresh, Double latePercent, Rule renewalRule, Rule freshRule)`; `Rule(kind SAME_SEASON|AVERAGE|TOTAL_ONLY, List<String> terms)`
- `CellResult(Cell cell, int beds, int residents, int shortBy, int paid)`: `residents` đã giới hạn theo giường, `shortBy` là phần vượt.
- `Forecaster.check(List<PastTerm> history): List<Check(String term, double predicted, double actual, double diff)>`

**`GET /api/v1/forecast`** →
```
{ term: {id, name, startDate} | null, termsUsed, confidence: "LOW"|"MEDIUM"|null,
  residents, beds, rate, rateLow, rateHigh, renewalRate, renewals, fresh, latePercent,
  roomFee, missingPrices: [tên loại], renewalPhase, newPhase, renewalRule, freshRule,
  rooms: [{roomTypeId, roomTypeName, gender, beds, residents, shortBy, paid, price}],
  history: [{name, manual, source, bedsKnown, beds, residents, renewals, rate, renewalRate, latePercent}],
  checks: [{term, predicted, actual, diff}], averageError }
```
- Chưa có kỳ tới: `term` null, vẫn trả `history` và `checks`. Có kỳ tới nhưng không có lịch sử: các số dự báo null, `confidence` null.
- `confidence` là `MEDIUM` khi dùng quy tắc cùng mùa cho cả gia hạn và người mới, còn lại `LOW`. `rateLow`, `rateHigh` = `rate` ∓ `averageError`, chặn trong 0–100, chỉ có khi từ 3 lần chấm.

- [ ] Test hàm thuần, số viết tay trong test: 1 kỳ (nhánh tổng); 2 kỳ (trung bình); 3 kỳ có và thiếu cùng mùa; 6 kỳ; gia hạn `null` xen giữa; kỳ trước 0 người; vượt giường; làm tròn cộng đúng tổng; ba pha của từng đợt, gồm số đơn lớn hơn và nhỏ hơn dự báo; `check` không đổi khi sửa số của kỳ sau kỳ đang chấm.
- [ ] Test API: chọn đúng kỳ gần nhất chưa bắt đầu trong `DRAFT`, `OPEN`; loại chưa có giá; đơn đang giữ chỗ không tính; nhân viên quầy và sinh viên nhận 403.
- [ ] Viết mã, test xanh, commit.

### Việc 3: AI viết nhận xét

**Files:** Create `ai/ClaudeAnswers.java`, `forecast/ForecastComment.java`; Modify `allocation/ExplanationClient.java`, `allocation/ExplanationService.java`; Test `forecast/ForecastCommentIT.java`, `forecast/ForecastCommentTest.java`.

- Tách phần dùng chung: gọi Claude có kiểu trả lời tùy ý, kiểm tra kết quả, lưu và tìm theo mã băm trong `ai_explanations`. **Mã băm của giải thích ghép phòng phải giữ nguyên** để các lời đã lưu còn dùng được. Test cũ của `allocation` phải xanh, không sửa.
- `POST /api/v1/forecast/comment` → `{comment: {tomTat, dangChuY: [], nenChuanBi: []} | null}`. Không giữ giao dịch khi chờ Claude. Không có dự báo thì 422 `NO_FORECAST`.
- Dữ liệu gửi đi là JSON với số **đã viết sẵn kiểu Việt Nam** (`1.250.000`, `45,2`), để số trong nhận xét so được từng chữ. Câu lệnh yêu cầu chép nguyên số, không tự tính thêm số mới, nói rõ khi tin cậy thấp, không nhắc tới từng sinh viên.
- Bỏ kết quả khi: có số (`\d+([.,]\d+)*`) không nằm trong tập số của dữ liệu gửi đi; câu tóm tắt trống hoặc quá 400 ký tự; quá 3 ý; ý quá 200 ký tự.

- [ ] Test: nội dung gửi đi không có tên, MSSV, email, id; số lạ thì `comment` null và không có dòng nào được lưu; gọi lại cùng số liệu không gọi Claude lần hai; đổi số liệu thì gọi lại; thiếu khóa trả null.
- [ ] Viết mã, test xanh, commit.

### Việc 4: Web

**Files:** Create `pages/ForecastPage.tsx`, `components/PastTermModal.tsx`, test của chúng; Modify `App.tsx`, `StaffLayout.tsx`, `api/types.ts`.

- Trang `/forecast`, mục **Dự báo kỳ tới** trong nhóm **Tiền**, sau **Công nợ**; bố cục theo mục 5.4 đặc tả. Dùng `PageHeader`, `StatCard`, `DataTable`, `QueryState` có sẵn; biểu đồ cột vẽ như phần doanh thu ở Tổng quan, cột dự báo khác kiểu và có chữ "Dự báo", không chỉ khác màu.
- **Cách tính** viết thành câu, có số thật: "30 người đang ở × 70,8% gia hạn (lấy theo Spring 2026) ≈ 21 người". Đang trong đợt thì nói đang dùng số đơn đã trả tiền ở đâu.
- Kỳ nhập tay có nhãn "Nhập tay" và nguồn; `bedsKnown = false` ghi "theo số giường hiện tại". Bảng theo loại phòng ghi "Ước lượng thô".
- Nhập kỳ cũ: bảng loại phòng × giới tính; để trống ô gia hạn nghĩa là không rõ. Kế toán chỉ xem.
- Nút **Nhận xét bằng AI** quay khi chờ; `comment` null hiện "Chưa có nhận xét của AI". `onSuccess` không trả về promise của `message.success`.
- [ ] Test: đủ số; chưa có kỳ tới; không có lịch sử; tin cậy thấp; thiếu giá; thiếu chỗ; AI trống; kế toán không thấy nút sửa; lỗi nhập hiện đúng câu.
- [ ] `npx vitest run`, `npx tsc -b`, `npm run build`; commit.

### Việc 5: Dữ liệu demo và tài liệu

- `R__demo_data.sql`: 5 kỳ nhập tay, nguồn `Giả lập`, chỉ thêm khi chưa có. Giường mỗi ô như dữ liệu demo. Tổng cả KTX:

| Kỳ | Người ở | Gia hạn | Trả chậm |
|---|---|---|---|
| Spring 2025 | 20 | không rõ | 10,0 |
| Summer 2025 | 12 | 9 | 8,3 |
| Fall 2025 | 24 | 8 | 12,5 |
| Spring 2026 | 26 | 17 | 7,7 |
| Summer 2026 | 16 | 12 | 6,3 |

- Tài liệu: nhóm quy tắc `BR-DB` trong `quy-tac.md`, bảng truy vết nếu đang có dòng cho module mới, README, một đoạn trong kịch bản demo (tùy chọn, không đổi thời lượng các bước cũ).
- [ ] Test `DemoSeedIT`: nạp lại không nhân đôi, không ghi đè số quản lý đã sửa; dự báo Spring 2027 ở mốc 03/11/2026 có đủ số, không thấp hơn số đơn đã trả tiền.
- [ ] Toàn bộ test máy chủ và web xanh; commit; báo kết quả.

### Việc 6: Nghiệm thu (phiên điều phối)

- [ ] Đọc hết diff, chạy lại toàn bộ test, cố tình phá các quy tắc trong Review Focus.
- [ ] Thử tay trên bản sao CSDL: nâng cấp lên V39, nhập kỳ cũ, tua qua từng đợt, đóng kỳ, 1366 px và 375 px.
