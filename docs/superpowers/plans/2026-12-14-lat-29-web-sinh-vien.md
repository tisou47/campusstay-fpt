# Lát 29: web sinh viên — kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 6 màn sinh viên theo `DESIGN.md`, đủ ba trạng thái, dùng tốt ở 375px; xử lý dòng 19, 20, 31.

**Architecture:** Giữ Ant Design, route, API. Chỉ sửa web (`frontend/src`), trừ một test backend cho dòng 31. Dùng lại `PageHeader`, `QueryState`, `StatusTag`, `toneFor`, `DataTable` của lát 27–28. Thêm một khung điều hướng dưới cho điện thoại và một hàm thuần `nextStep` cho trang chủ.

**Tech Stack:** React 19, Ant Design 6, TanStack Query, Vitest (jsdom); Spring Boot IT cho dòng 31.

**Spec:** `docs/superpowers/specs/2026-12-14-lat-29-web-sinh-vien.md` (đọc kèm `DESIGN.md`, đặc tả giai đoạn 2 mục 5.1–5.2).

## Global Constraints

- Không đổi route, quyền, quy tắc nghiệp vụ; không đổi hay xóa trường API mà app 1.2.1 đọc.
- `CreditCard` dùng chung với chi tiết sinh viên của nhân viên: câu chữ và bảng phía nhân viên giữ nguyên từng chữ (test `CreditCard.test.tsx` hiện có phải còn đạt nguyên văn).
- Giữ nguyên tên nút và thứ tự bước mà kịch bản demo dùng: menu "Trang chủ", "Đăng ký phòng"; nút "Gia hạn", "Giữ chỗ", "Hủy đơn", "Làm khảo sát", "Giả lập đã chuyển khoản", "Đăng ký loại phòng khác"; câu "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX."
- Ở 375px: không màn nào cuộn ngang cả trang; nút, ô nhập, nút chọn cao ≥ 44px. Ở 1366px nội dung rộng tối đa 720px (đã có).
- Ba trạng thái theo `DESIGN.md` mục 7, qua `QueryState`. Lỗi không bao giờ thành "chưa có", `0` hay khung xám mãi.
- Màu chỉ qua `StatusTag`/`toneFor` và `colors` trong `theme.ts`; không thêm mã màu mới.
- Commit đứng tên tisou47. Test viết trước, thấy hỏng rồi mới sửa.

## Review Focus

1. **Truy vấn lỗi ở màn đăng ký** — hiện `if (isLoading || !reg) return <Card loading />` nên lỗi mạng thành khung xám mãi. Mong đợi: báo không tải được và có "Thử lại". Test ở Task 4.
2. **Truy vấn phụ lỗi bị nuốt** — `Records`, `Refunds` ở Phòng của tôi và khảo sát ở trang chủ trả `null` khi lỗi. Mong đợi: khung lỗi riêng phần đó. Test ở Task 3, Task 5.
3. **Sinh viên chưa có kỳ mở / chưa có hóa đơn / chưa có phòng** — trống phải có câu nói vì sao. Test ở Task 4, Task 5.
4. **Nhân viên xem thẻ điểm uy tín** — đổi chữ phía sinh viên mà rò sang phía nhân viên. Test ở Task 2 khẳng định cả hai phía.
5. **Ảnh biên bản tải lỗi** — hiện bị bỏ qua im lặng, sinh viên tưởng không có ảnh. Mong đợi: ô thay thế "Không tải được ảnh". Test ở Task 5.

---

### Task 1: Khung sinh viên trên điện thoại

**Quyết định (đặc tả mục 5):** dưới 768px dùng **thanh điều hướng dưới** cố định 6 mục (biểu tượng + chữ ngắn), vì với tới bằng ngón cái và luôn thấy mục đang chọn; menu "…" của lát 27 giấu 5/6 mục. Từ 768px giữ menu ngang của lát 27. Thanh trên ở điện thoại còn logo và nút "Đăng xuất".

**Files:**
- Modify: `frontend/src/layouts/StudentLayout.tsx`, `frontend/src/index.css`
- Create: `frontend/src/layouts/StudentLayout.test.tsx`

**Interfaces:** Produces lớp `cs-student` trên `Layout` gốc (Task 2–5 không cần gì khác).

- [ ] **Step 1: Viết test hỏng** `StudentLayout.test.tsx` (theo khuôn `StaffLayout.test.tsx`: stub `matchMedia` rộng/hẹp, `MemoryRouter` ở `/student/invoices`):
  - `test('điện thoại: thanh dưới có đủ 6 mục, mục đang mở có aria-current')` — `nav[aria-label="Menu chính"]` chứa đúng các nhãn `['Trang chủ','Đăng ký phòng','Phòng của tôi','Hóa đơn','Hồ sơ','Khảo sát']`; phần tử chứa "Hóa đơn" có `aria-current="page"`; không có `.ant-menu-horizontal`.
  - `test('màn rộng: menu ngang, không có thanh dưới')` — có `.ant-menu-horizontal`, không có `.cs-bottom-nav`.
  - `test('bấm một mục thì chuyển trang')` — bấm "Khảo sát" ở thanh dưới → `Outlet` con cho `/student/survey` hiện.
- [ ] **Step 2:** `cd frontend; npx vitest run src/layouts/StudentLayout.test.tsx` → FAIL (chưa có thanh dưới).
- [ ] **Step 3: Sửa `StudentLayout`:** `Grid.useBreakpoint().md` chọn menu ngang hay `<nav aria-label="Menu chính" className="cs-bottom-nav">` gồm 6 nút (`<button>` có biểu tượng `@ant-design/icons` + nhãn, `aria-current="page"` khi `pathname === key`). Nhãn trên thanh dưới giữ đúng chữ của `NAV`. Nút "Đăng xuất" bỏ `size="small"`. CSS: thanh dưới cao 60px, `position: fixed; bottom: 0`, `padding-bottom: env(safe-area-inset-bottom)`, nền trắng, viền trên `#E6E8EB`; mục đang chọn chữ `primary` đậm 600 và vạch `brand` 3px ở mép trên; nhãn 12px chỉ ở thanh này nếu 13px không vừa 6 mục trong 375px (đo ở Task 7, ghi lại trong `DESIGN.md` mục 5 nếu dùng 12px). Nội dung `padding-bottom` thêm 60px khi có thanh dưới. Trong `@media (max-width: 767px)` với `.cs-student`: `.ant-btn`, `.ant-input`, `.ant-input-affix-wrapper`, `.ant-radio-button-wrapper`, `.ant-select-selector` có `min-height: 44px` (và căn giữa chữ).
- [ ] **Step 4:** chạy lại test → PASS; `npx vitest run src/layouts` → PASS.
- [ ] **Step 5: Commit** `feat(lat-29): khung sinh viên có thanh điều hướng dưới trên điện thoại`.

### Task 2: Thẻ điểm uy tín theo người xem

**Files:** Modify `frontend/src/components/CreditCard.tsx`; Test `frontend/src/components/CreditCard.test.tsx`.

**Interfaces:** `CreditCard({ path, studentId })` không đổi chữ ký. Người xem là sinh viên khi `studentId === undefined` (chỉ trang chủ sinh viên gọi như vậy).

- [ ] **Step 1: Viết test hỏng** trong `CreditCard.test.tsx`:
  - `test('sinh viên đủ điểm: câu nói với bạn')` — `path="/me/credit"`, điểm 90, tối thiểu 50 → có `"Bạn đủ điểm đăng ký ở KTX (tối thiểu 50)"`, không có `"Đủ điểm đăng ký (tối thiểu 50)"` đứng riêng; không có `table`; vi phạm hiện dạng danh sách: mỗi mục có ngày `02/11/2026`, nội dung, `"−10 điểm"`, nhãn "Đang tính"/"Đã hủy".
  - `test('sinh viên dưới mức: nói rõ chưa đăng ký được')` — điểm 45 → `"Điểm của bạn dưới mức tối thiểu 50 nên chưa đăng ký được KTX"`.
  - `test('nhân viên xem: câu chữ và bảng giữ nguyên')` — `studentId={7}` → vẫn `"Đủ điểm đăng ký (tối thiểu 50)"`, vẫn có `table` với cột "Người ghi".
- [ ] **Step 2:** `npx vitest run src/components/CreditCard.test.tsx` → 2 test sinh viên FAIL, test nhân viên PASS.
- [ ] **Step 3: Sửa:** `const forStudent = studentId === undefined`. Nhãn theo `forStudent`. Khi `forStudent` vẽ vi phạm bằng `List` (dòng 1: nội dung; dòng 2: ngày · `−N điểm` · nhãn; vi phạm đã hủy thêm câu "Đã hủy lúc … : lý do"; không hiện "Người ghi"). Phía nhân viên giữ nguyên `DataTable`. Trống phía sinh viên: "Bạn chưa có vi phạm nào."
- [ ] **Step 4:** chạy lại → PASS (cả test cũ).
- [ ] **Step 5: Commit** `feat(lat-29): thẻ điểm uy tín nói với sinh viên, phía nhân viên giữ nguyên`.

### Task 3: Trang chủ — việc tiếp theo và khảo sát

**Files:**
- Create: `frontend/src/pages/student/nextStep.ts`, `frontend/src/pages/student/nextStep.test.ts`, `frontend/src/pages/student/StudentHomePage.test.tsx`
- Modify: `frontend/src/pages/student/StudentHomePage.tsx`

**Interfaces:** Produces `nextStep(reg: Registration, invoices: Invoice[], surveyDone: boolean): { title: string; to: string; action: string } | null`.

Thứ tự ưu tiên (bản rút gọn của `mobile/lib/next_step.dart`, chỉ những việc web làm được):
1. `reg.current?.status === 'PENDING_PAYMENT'` → `Thanh toán trước {fmtDateTime(holdExpiresAt)}`, `/student/registration`, nút "Thanh toán".
2. Có hóa đơn `UNPAID`/`PARTIALLY_PAID` → `Bạn còn {n} hóa đơn chưa trả`, `/student/invoices`, "Xem hóa đơn".
3. `reg.current?.status === 'PAID_WAITING_ALLOCATION'` → `Đang chờ xếp phòng`, `/student/room`, "Xem".
4. Đợt đang mở (`RENEWAL` có `renewal`, hoặc `REGISTRATION`), `reg.eligible`, chưa có `current` → `Gia hạn trước …` / `Đăng ký phòng trước {phaseClosesAt}`, `/student/registration`, "Đăng ký phòng".
5. `!surveyDone` → `Làm khảo sát thói quen sinh hoạt`, `/student/survey`, "Làm khảo sát".
6. còn lại → `null` (màn hiện "Hiện bạn không có việc gì cần làm.").

- [ ] **Step 1: Viết test hỏng** `nextStep.test.ts`: một test cho mỗi nhánh 1–6 và `test('chờ thanh toán đứng trước hóa đơn nợ')`.
- [ ] **Step 2:** `npx vitest run src/pages/student/nextStep.test.ts` → FAIL (chưa có module).
- [ ] **Step 3: Viết `nextStep`.**
- [ ] **Step 4:** → PASS.
- [ ] **Step 5: Viết test hỏng** `StudentHomePage.test.tsx` (mock `api` như `RegistrationPage.test.tsx`):
  - `test('khảo sát tải lỗi: báo lỗi và có Thử lại, không báo "chưa làm khảo sát"')`.
  - `test('hồ sơ tải lỗi: không hiện "Xin chào, " trống tên')`.
  - `test('việc tiếp theo hiện tiêu đề và nút dẫn tới màn')` — đơn chờ thanh toán → thấy "Thanh toán trước", bấm "Thanh toán" → route `/student/registration`.
- [ ] **Step 6:** → FAIL.
- [ ] **Step 7: Sửa `StudentHomePage`:** `PageHeader` "Xin chào, {tên}" + MSSV (bọc `QueryState`); thẻ "Việc tiếp theo" (QueryState cho `/me/registration` và `/me/invoices`, dùng cùng `queryKey` `['me','registration']`, `['me','invoices']` với các màn khác); `CreditCard`; thẻ khảo sát bọc `QueryState` (giữ ba câu Alert hiện có và nút "Làm khảo sát" / "Xem / sửa khảo sát"). Nút chính `block` trên điện thoại.
- [ ] **Step 8:** → PASS. **Commit** `feat(lat-29): trang chủ sinh viên có việc tiếp theo và đủ ba trạng thái`.

### Task 4: Đăng ký — bố cục, ba trạng thái, dòng 19, dòng 20

**Files:** Modify `frontend/src/pages/student/RegistrationPage.tsx`, `frontend/src/pages/ApplicationsTab.tsx`; Test `frontend/src/pages/student/RegistrationPage.test.tsx`, Create `frontend/src/pages/ApplicationsTab.test.tsx`.

**Interfaces:** Consumes `QueryState`, `PageHeader`, `StatusTag`, `toneFor`.

- [ ] **Step 1: Viết test hỏng** trong `RegistrationPage.test.tsx`:
  - `test('dòng 19: gia hạn không được, loại cũ không có giá kỳ mới: ẩn nút, ghi ngày mở đăng ký mới')` — `renewal.eligible=false`, `roomTypes` không chứa `renewal.roomTypeId` → không có nút "Đăng ký loại phòng khác"; có `"Đăng ký mới mở lúc"` kèm `fmtDateTime(registrationOpenAt)`.
  - `test('dòng 19: loại cũ còn giá thì vẫn có nút và bấm ra đúng loại đó')`.
  - `test('dòng 20: đóng hộp giữ chỗ rồi mở lại thì về "Không theo nhóm", ô mã trống')` — phase `REGISTRATION`, 1 loại phòng; "Giữ chỗ" → chọn "Vào nhóm bằng mã", gõ `ABC123` → "Hủy" (nút hủy của Modal) → "Giữ chỗ" lại → radio "Không theo nhóm" được chọn, không có ô "Mã 6 ký tự".
  - `test('tải lỗi: báo không tải được và có Thử lại')` — `api` reject cho `/me/registration`.
  - `test('chưa có kỳ mở: câu vì sao trống')` — `term: null` → "Hiện chưa có kỳ nào mở đăng ký ký túc xá."
- [ ] **Step 2: Viết test hỏng** `ApplicationsTab.test.tsx`: `test('dòng 20: ngăn chi tiết theo dữ liệu mới sau khi danh sách tải lại')` — mở ngăn đơn #1 "Chờ thanh toán"; đổi mock trả #1 "Đã hủy" kèm `cancelReason`; `invalidateQueries(['terms', 2])` → ngăn hiện "Đã hủy" và lý do hủy.
- [ ] **Step 3:** chạy hai file → các test mới FAIL (test cũ PASS).
- [ ] **Step 4: Sửa:**
  - Bọc trang bằng `QueryState` (`errorText="Không tải được thông tin đăng ký."`, trống khi `!reg.term`).
  - Dòng 19: `const canOtherType = reg.roomTypes.some((t) => t.id === renewal.roomTypeId)`; `RenewalCard` nhận `canOtherType`; khi `false` thì không có `action`, `description` = `Loại phòng cũ chưa mở ở kỳ này. Đăng ký mới mở lúc {fmtDateTime(reg.term.registrationOpenAt)}.`
  - Dòng 20 (hộp): một hàm `close()` trong `HoldModal` đặt `mode='none'`, `code=''` rồi `onClose()`, dùng cho cả `onCancel` và `onSuccess`.
  - Dòng 20 (ngăn): `ApplicationsTab` giữ `openId: number | null`, ngăn đọc `data?.items.find((a) => a.id === openId)`; nếu đơn không còn trong trang thì giữ bản cuối đã thấy.
  - Bố cục: `PageHeader` "Đăng ký phòng kỳ {term}" + dòng đợt/đếm ngược; các Alert gom thành một khối "điều kiện" ngay dưới; thẻ loại phòng: giá 20px đậm, nhãn bằng `StatusTag` (`Còn N suất` success, `Hết suất` error, giường/điều hòa neutral); đơn hiện tại: nhãn trạng thái bằng `StatusTag tone={toneFor(...)}`; nhóm: ô mã và hai nút xuống dòng trọn chiều rộng trên điện thoại. Không đổi chữ trên nút.
- [ ] **Step 5:** chạy lại → PASS; `npx vitest run src/pages` → PASS.
- [ ] **Step 6: Commit** `fix(lat-29): đăng ký ẩn nút loại khác khi loại cũ chưa có giá (dòng 19), hộp giữ chỗ và ngăn chi tiết làm mới (dòng 20), ba trạng thái`.

### Task 5: Phòng của tôi, Hóa đơn, Hồ sơ, Khảo sát; ảnh tải lỗi

**Quyết định (đặc tả mục 5):** trên mọi khổ, hóa đơn là danh sách thẻ (không bảng); "Lịch sử đổi phòng" và "Khoản được hoàn" ở Phòng của tôi đổi từ `Table` sang `List` (ít cột, đọc dọc tốt hơn trên 375px, vẫn ổn ở 720px). Bảng giao dịch trong `InvoiceDetail` dùng chung với nhân viên: giữ nguyên, nó cuộn trong khung.

**Files:** Modify `frontend/src/pages/student/{MyRoomPage,InvoicesPage,StudentProfilePage,SurveyPage}.tsx`, `frontend/src/components/PhotoThumbs.tsx`; Create `frontend/src/pages/student/StudentPages.test.tsx`; Test `frontend/src/components/PhotoThumbs.test.tsx`.

- [ ] **Step 1: Viết test hỏng** `StudentPages.test.tsx` (mock `api`):
  - Hóa đơn: `test('mỗi hóa đơn hiện số tiền còn phải trả và hạn trả ở dòng đầu')` — hóa đơn `UNPAID` `remaining=2500000`, `dueAt` → tiêu đề thẻ có `2.500.000 ₫` trong phần tử `.cs-amount` và `"Hạn"` + ngày; `test('tải lỗi: Thử lại')`; `test('trống: "Bạn chưa có hóa đơn nào."')`.
  - Phòng của tôi: `test('biên bản tải lỗi: báo lỗi riêng phần biên bản')`; `test('chưa có phòng: câu vì sao trống')`; `test('tải lỗi: Thử lại')`.
  - Hồ sơ: `test('tải lỗi: Thử lại')`.
  - Khảo sát: `test('tải lỗi: Thử lại, không hiện nút Lưu')`; `test('chưa có câu hỏi: câu vì sao trống')`.
- [ ] **Step 2: Viết test hỏng** `PhotoThumbs.test.tsx`: `test('ảnh tải lỗi hiện ô "Không tải được ảnh"')` — `blobUrl` reject cho ảnh 2 → có đúng 1 `img` và 1 phần tử chữ "Không tải được ảnh".
- [ ] **Step 3:** chạy → FAIL.
- [ ] **Step 4: Sửa:**
  - Mỗi màn: `PageHeader` + `QueryState` cho truy vấn chính (`errorText` nêu rõ phần nào), truy vấn phụ (`Records`, `Refunds`) bọc `QueryState` riêng (trống thì ẩn phần đó như cũ).
  - Hóa đơn: thẻ mỗi hóa đơn, dòng đầu là số còn phải trả (26px, `tabular-nums`, lớp `cs-amount`; hóa đơn đã trả hiện số tiền hóa đơn) và "Hạn {fmtDateTime(dueAt)}" (chữ lỗi khi quá hạn theo `reg`/server `now` không có ở đây → so với `Date.now()` là sai giờ demo, nên **không** tô quá hạn, chỉ hiện ngày); dòng hai: mã, kỳ, `InvoiceStatusTag`; nút "Xem chi tiết" mở `InvoiceDetail showTransactions` (Collapse như cũ).
  - Nhãn `Tag color=` ở các màn này đổi sang `StatusTag tone={toneFor(...)}`.
  - Khảo sát: nút 1–5 chia đều chiều rộng (`Radio.Group` `block`), cao ≥ 44px.
  - `PhotoThumbs`: ghi `failed[i]`; ảnh lỗi vẽ ô 88×88 nền `colors.neutralBg`, chữ "Không tải được ảnh" 12px. Dùng chung với nhân viên — chỉ thêm ô, không đổi gì khác.
- [ ] **Step 5:** chạy → PASS; `npx vitest run` → PASS.
- [ ] **Step 6: Commit** `feat(lat-29): phòng, hóa đơn, hồ sơ, khảo sát theo thiết kế; ảnh tải lỗi có ô thay thế`.

### Task 6: Dòng 31 — kiểm giờ trên web sinh viên

Đã đọc trước khi viết kế hoạch: `lifestyle_updated_at` được ghi bằng `clock.instant()` của `BusinessClock` (`SurveyService.java:141`), tức là **giờ nghiệp vụ**, không phải `updated_at` giờ thật. Các mốc khác sinh viên thấy cũng ghi bằng `BusinessClock`: biên bản `created_at` (`InspectionService.java:116`), hủy vi phạm `cancelled_at` (`CreditService.java:131`). Thời gian giao dịch (`received_at`) là giờ ngân hàng báo, không phải `updated_at`.

**Files:** Test `backend/src/test/java/vn/edu/fpt/campusstay/student/SurveyIT.java`.

- [ ] **Step 1: Viết test** `surveyUpdatedAt_followsBusinessClock`: đặt `BusinessClock.setOffset(Duration.ofDays(30))`, PUT khảo sát, GET → `updatedAt` cách `Instant.now().plus(30 ngày)` dưới 1 phút; trả offset về 0 trong `finally`. Test này **đạt ngay** (không có lỗi để sửa); nó chốt hành vi để dòng 31 không quay lại.
- [ ] **Step 2:** `cd backend; ./mvnw -q -Dit.test=SurveyIT verify` (hoặc lệnh chạy một IT đang dùng trong repo) → PASS.
- [ ] **Step 3:** Rà mọi `fmtDateTime(` trong `frontend/src/pages/student` và các thành phần mà màn sinh viên dùng (`InvoiceDetail`, `CreditCard`, `PhotoThumbs`), ghi từng chỗ và nguồn giờ vào bảng xếp loại dòng 31.
- [ ] **Step 4: Commit** `test(lat-29): khảo sát ghi giờ nghiệp vụ (dòng 31)`.

### Task 7: Kiểm bằng trình duyệt và chụp màn

**Chuẩn bị (không đụng `campusstay_fpt` của BA):**
- `docker run -d --name campusstay-lat29-pg -e POSTGRES_DB=campusstay -e POSTGRES_USER=campusstay -e POSTGRES_PASSWORD=campusstay -p 5433:5432 postgres:16` (lấy tên DB/user/mật khẩu và bản Postgres đúng như `docker-compose.yml`).
- Backend hồ sơ `demo` trỏ `--spring.datasource.url=jdbc:postgresql://localhost:5433/...`, cổng khác 8080 nếu 8080 đang bận; web `npm run dev` trỏ proxy tới cổng đó. Thêm cấu hình vào `.claude/launch.json` chỉ nếu cần, không đổi cấu hình cũ.

**Đăng nhập OTP (5 mã/giờ mỗi tài khoản):** phiên lưu ở `sessionStorage`. Mỗi sinh viên cần chụp chỉ đăng nhập **một lần**: sau khi vào, đọc token trong `sessionStorage` bằng `javascript_tool` và lưu ở scratchpad; đổi người bằng cách ghi lại token rồi tải lại trang. Ba người đủ phủ các trạng thái: `AI180001` (gia hạn được, có phòng), `IA170012` (điểm thấp, 2 vi phạm), `SE200035` (đợt đăng ký mới, giữ chỗ, hóa đơn). Tổng 3 mã OTP.

- [ ] **Step 1:** Mỗi người: chạy `docs/thiet-ke/kiem-tran-ngang.js` (không sửa) với `['/student','/student/registration','/student/room','/student/invoices','/student/profile','/student/survey']`. Mong đợi: mọi màn đạt cả 1366 và 375.
- [ ] **Step 2:** Đo vùng chạm ở 375px bằng một đoạn JS dán console: mọi `button, input, .ant-radio-button-wrapper, .ant-select-selector, a` đang hiện có `getBoundingClientRect().height >= 44` (bỏ qua liên kết nằm trong đoạn văn). Mong đợi: danh sách vi phạm rỗng.
- [ ] **Step 3:** Chụp cả trang 6 màn ở 1366 và 375 vào `docs/thiet-ke/chup/lat-29/{trang-chu,dang-ky,phong,hoa-don,ho-so,khao-sat}-{1366,375}.png`, thêm `dang-ky-giu-cho-375.png` (hộp giữ chỗ) và `trang-chu-loi-375.png` (trạng thái lỗi, tắt backend tạm). Viết `docs/thiet-ke/chup/lat-29/README.md` theo khuôn lát 28: cách chụp, kết quả kiểm tràn ngang, kết quả đo 44px.
- [ ] **Step 4: Commit** `test(lat-29): kiểm tràn ngang, vùng chạm và ảnh chụp 6 màn sinh viên`.

### Task 8: Review bởi người mới, tài liệu, chạy đủ test, PR

- [ ] **Step 1:** Gọi một subagent mới (không viết code ở lát này) rà nhánh theo `web-design-guidelines`, `impeccable audit`, `impeccable adapt`: vùng chạm, đọc được trên điện thoại, tương phản, và các ràng buộc ở Global Constraints. Sửa phát hiện đúng (test trước nếu là hành vi), ghi lý do cho phát hiện không sửa.
- [ ] **Step 2:** Bảng xếp loại `docs/nghiep-vu/xep-loai-ton-dong.md`: dòng 19, 20 → đã sửa ở lát 29 kèm tên test; dòng 31 → không còn màn web nào hiện `updated_at` giờ thật, kèm danh sách chỗ đã kiểm (Task 6) và "app xem tiếp ở lát 30". Cập nhật số đếm đầu file nếu đổi.
- [ ] **Step 3:** Kịch bản demo `docs/demo/kich-ban-demo.md`: bước 2b đổi câu trên trang chủ sinh viên `IA170012` sang chữ mới ("Điểm của bạn dưới mức tối thiểu 50…"); nếu vị trí menu trên điện thoại khác thì ghi chú. Các tên nút giữ nguyên nên các bước khác không đổi.
- [ ] **Step 4:** Chạy đủ: `cd backend; ./mvnw verify` · `cd frontend; npm test; npm run lint; npm run build` · `cd mobile; flutter test`. Mong đợi: tất cả đạt.
- [ ] **Step 5:** Commit tài liệu, push nhánh, mở PR vào `main` (không merge), báo lại link.
