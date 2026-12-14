# Lát 27: nền thiết kế — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Thêm số phải hoàn gốc và số đã hoàn vào API hàng chờ hoàn tiền; chốt bộ thiết kế qua mẫu màn BA duyệt; áp bộ biến, font, khung trang và thành phần dùng chung vào web; Tổng quan, Công nợ, Nhật ký báo lỗi đúng thay vì hiện `0 ₫` hay "Chưa kiểm tra lần nào".

**Architecture:** Một PR. Backend chỉ thêm hai trường cuối record `QueueItem`. Web giữ Ant Design 6: bộ biến đặt ở `frontend/src/theme.ts` truyền vào `ConfigProvider`, font đóng gói qua gói `@fontsource`, thành phần dùng chung ở `frontend/src/components/ui/`. `DESIGN.md` ở gốc repo, là nguồn cho lát 28–30 (app chép tay các giá trị sang `ThemeData` ở lát 30).

**Tech Stack:** Spring Boot 4, JdbcClient, Testcontainers; React 19 + Ant Design 6 + TanStack Query + Vitest (jsdom); Flutter (chỉ chạy lại test).

**Spec:** [docs/superpowers/specs/2026-12-14-lat-27-nen-thiet-ke.md](../specs/2026-12-14-lat-27-nen-thiet-ke.md), cùng [đặc tả giai đoạn 2](../specs/2026-12-14-phien-ban-3-giai-doan-2-design.md) mục 3, 4, 5.1, 5.2.

## Global Constraints

- App 1.2.1 không hỏng: không đổi tên, xóa hay đổi nghĩa trường API nào. Trường mới thêm ở cuối record. `amount` vẫn là số còn phải hoàn; file CSV gửi ngân hàng không đổi.
- Không thay Ant Design, không thêm Tailwind hay thư viện giao diện. Chỉ thêm một gói font `@fontsource*`.
- Font có đủ dấu tiếng Việt, đóng gói cùng web, không tải từ CDN.
- Không đổi route, không đổi menu, không đổi luồng thao tác. Không làm chế độ tối.
- Tương phản chữ đạt WCAG AA; mọi thao tác dùng được bằng bàn phím.
- Test được sửa khi chữ hiển thị đổi có chủ ý, không xóa phép kiểm nào.
- Commit bằng `tisou47`, không dòng ghi công. Không merge, không triển khai, không chạy demo-reset trên VPS.

**Lệnh test:**
- Một IT: `cd backend && ./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
- Một file web: `cd frontend && npx vitest run <đường dẫn>`
- Toàn bộ: `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`

## Quyết định khi viết kế hoạch

1. **`DESIGN.md` ở gốc repo**, bộ biến ở `frontend/src/theme.ts` (một object `ThemeConfig` duy nhất). Không làm file nguồn chung web/app: lát 30 chép giá trị từ `DESIGN.md`, ít máy móc hơn một bước sinh code.
2. **Mẫu màn** là trang HTML tĩnh trong `docs/thiet-ke/mau/` (một file mỗi hướng), số liệu chép từ `GET /api/v1/dashboard/*` của backend chạy hồ sơ `demo` trên máy (launch `backend-demo`). Mẫu chỉ là tài liệu nên được tải font từ Google Fonts; sản phẩm thì không. Gửi BA ảnh chụp 1366px qua SendUserFile và một trang artifact mở được trong trình duyệt.
3. **Thành phần dùng chung** ở `frontend/src/components/ui/`: `PageHeader`, `StatCard`, `StatusTag`, `QueryState` (đang tải / trống / lỗi).
4. **Lỗi khi tải**: hiện `QueryState` trạng thái lỗi, câu "Không tải được …", nút "Thử lại" gọi `refetch()`. Không hiện số nào thay cho lỗi.

## Review Focus

1. **Một trong nhiều truy vấn Tổng quan lỗi, các truy vấn khác vẫn được:** chỉ thẻ lỗi báo lỗi, thẻ khác vẫn hiện số. Test ở Task 5.
2. **Bấm "Thử lại" sau khi máy chủ trở lại:** số hiện ra, thông báo lỗi biến mất. Test ở Task 5.
3. **Kế toán vừa hoàn một phần giao dịch:** `amount` vẫn là phần còn lại, `refundDue` là gốc, `refundedAmount` là đã hoàn; CSV không đổi. Test ở Task 1.
4. **Nhãn trạng thái màu cam/vàng trên nền trắng:** chữ vẫn đạt AA (4,5:1). Kiểm bằng số ở Task 3, ghi vào `DESIGN.md`.
5. **Laptop 1366px với menu nhân viên dài 17 mục:** khung không vỡ, menu cuộn được, nội dung không bị đẩy ra ngoài. Kiểm ở Task 7.

---

### Task 1: Dòng 64, phần API — số phải hoàn gốc và số đã hoàn

**Files:**
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/operations/RefundService.java:39-47, 80-95`
- Modify: `frontend/src/api/types.ts` (`RefundQueueItem`), `frontend/src/pages/PaymentsPage.test.tsx` (hàm `line` thêm hai trường)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/operations/RefundFixesIT.java`

**Interfaces:**
- Produces: `QueueItem(..., boolean exported, BigDecimal refundDue, BigDecimal refundedAmount)`; JSON thêm `refundDue`, `refundedAmount`. Web: `RefundQueueItem.refundDue: number`, `refundedAmount: number`. Lát 28 dùng cho chữ "còn lại".

- [ ] **Step 1: Viết test hỏng** trong `RefundFixesIT`:
  - `queue_partlyRefundedTransaction_showsDueAndRefunded`: `transaction(100_000)`, hoàn qua `POST /admin/payments/transactions/{id}/refund` (ngày `2026-12-01`), rồi `UPDATE ... SET refund_due = refund_due + 50000`. `GET /admin/refund-queue` (kế toán): `$[0].amount` = 50000, `$[0].refundDue` = 150000, `$[0].refundedAmount` = 100000.
  - `queue_refundRow_dueIsAmount`: `refund()` (500000). `$[0].refundDue` = 500000, `$[0].refundedAmount` = 0, `$[0].amount` = 500000.
- [ ] **Step 2: Chạy, thấy hỏng** (`refundDue` không có). Lệnh IT với `RefundFixesIT`.
- [ ] **Step 3: Sửa** — thêm `BigDecimal refundDue, BigDecimal refundedAmount` vào cuối `QueueItem` và `masked()`. Nhánh giao dịch thêm `t.refund_due, t.refunded_amount`; nhánh `refunds` thêm `f.amount, 0`. Đặt cột sao cho `q.*` vẫn khớp tên trường (`refund_due`, `refunded_amount`). `queueCsv` không đổi.
- [ ] **Step 4: Chạy `RefundFixesIT`, `RefundIT`, `RefundAccountIT`, `DemoScriptIT` — đạt.**
- [ ] **Step 5: Web** — thêm hai trường vào `RefundQueueItem` và vào `line()` trong `PaymentsPage.test.tsx`. `npm test` đạt.
- [ ] **Step 6: Commit** `feat(lat-27): hàng chờ hoàn tiền thêm số phải hoàn gốc và số đã hoàn (dòng 64)`

### Task 2: Mẫu màn Tổng quan — ĐIỂM DỪNG chờ BA

**Files:**
- Create: `docs/thiet-ke/mau/huong-a.html`, `huong-b.html`, (`huong-c.html` nếu có hướng thứ ba đáng xem), `docs/thiet-ke/mau/README.md` (một đoạn: mỗi hướng khác gì, số liệu lấy lúc nào)

- [ ] **Step 1:** Chạy skill `ui-ux-pro-max` (hoặc `impeccable` init/shape) với đầu vào: hệ quản lý KTX cho nhân viên, laptop 1366px, cam `#F37021` là màu nhấn, nền và chữ trung tính, tiếng Việt, không trông như trang của Trường ĐH FPT. Lấy ra: thang cam, màu trạng thái (thành công, cảnh báo, lỗi, thông tin), trung tính, 2–3 font có dấu tiếng Việt, thang chữ, khoảng cách, bo góc.
- [ ] **Step 2:** Chạy `backend-demo` (launch.json), đăng nhập quản lý, lấy số thật từ `/api/v1/dashboard/occupancy`, `/applications`, `/todo`, `/revenue`, `/debts` và `/admin/refund-queue` cho kỳ Fall2026. Ghi lại trong `README.md`.
- [ ] **Step 3:** Dựng 2–3 mẫu Tổng quan (khung trang nhân viên + các thẻ hiện có của `DashboardPage`), mỗi mẫu một hướng rõ khác nhau: ví dụ (A) nền sáng, thoáng, font Be Vietnam Pro; (B) nền xám nhạt, dày thông tin, thanh bên tối, font Inter; (C) tùy kết quả Step 1. Mỗi mẫu có một thẻ ở trạng thái lỗi và một khung đang tải để BA thấy ba trạng thái.
- [ ] **Step 4:** Chụp mỗi mẫu ở 1366px (và 375px nếu khung sinh viên khác), gửi BA bằng SendUserFile; đăng một artifact gộp các mẫu để mở trong trình duyệt.
- [ ] **Step 5: DỪNG.** Hỏi BA chọn hướng nào, góp ý gì. Không làm Task 3 khi chưa có câu trả lời.
- [ ] **Step 6: Commit** `docs(lat-27): mẫu màn Tổng quan các hướng thiết kế` (sau khi BA chọn, ghi hướng đã chọn vào `README.md`).

### Task 3: `DESIGN.md`, bộ biến, font, khung trang

**Files:**
- Create: `DESIGN.md`, `frontend/src/theme.ts`
- Modify: `frontend/package.json` (gói font đã chọn, ví dụ `@fontsource/be-vietnam-pro` hoặc `@fontsource-variable/inter`), `frontend/src/main.tsx` (import font), `frontend/src/index.css`, `frontend/src/App.tsx:41`, `frontend/src/layouts/StaffLayout.tsx`, `frontend/src/layouts/StudentLayout.tsx`

**Interfaces:**
- Produces: `export const theme: ThemeConfig` trong `theme.ts` (token: `colorPrimary` `#F37021`, `colorSuccess`, `colorWarning`, `colorError`, `colorInfo`, `fontFamily`, `fontSize`, `borderRadius`, màu nền/chữ; `components` cho `Layout`, `Menu`, `Card`, `Table` nếu cần). `DESIGN.md` mục: màu (kèm tỉ lệ tương phản), chữ, khoảng cách, bo góc, nhãn trạng thái, ba trạng thái, khung trang, quy tắc dùng cho lát 28–30 và giá trị cho Flutter.

- [ ] **Step 1:** Viết `DESIGN.md` theo hướng BA chọn và góp ý. Tính tỉ lệ tương phản cho mọi cặp chữ/nền và nhãn trạng thái; cặp nào dưới 4,5:1 thì đổi màu chữ (ví dụ cam đậm hơn cho chữ, giữ `#F37021` cho nền nút). Nút chính chữ trắng trên `#F37021` là ~3,0:1: nếu dưới AA thì `DESIGN.md` ghi màu chữ/nền nút dùng thật.
- [ ] **Step 2:** `npm i <gói font>`; import trong `main.tsx`; `theme.ts` theo `DESIGN.md`; `App.tsx` dùng `theme={theme}` thay `colorPrimary` lẻ.
- [ ] **Step 3:** `StaffLayout` và `StudentLayout` theo mẫu đã chọn. Giữ nguyên `NAV`, route, chữ menu, nút "Đổi mật khẩu", "Đăng xuất mọi máy", "Đăng xuất". Thanh bên nhân viên cuộn được khi màn thấp; ở 375px không cuộn ngang cả trang (đặc tả gđ2 mục 5.3).
- [ ] **Step 4:** `npm test && npm run lint && npm run build` đạt; `dist` có file font (`ls dist/assets/*.woff2`), không có URL `fonts.googleapis`.
- [ ] **Step 5: Commit** `feat(lat-27): DESIGN.md, bộ biến Ant Design, font, khung trang`

### Task 4: Thành phần dùng chung

**Files:**
- Create: `frontend/src/components/ui/PageHeader.tsx`, `StatCard.tsx`, `StatusTag.tsx`, `QueryState.tsx`, `QueryState.test.tsx`

**Interfaces:**
- `PageHeader({ title: string, extra?: ReactNode })` — tiêu đề trang (`h1` qua `Typography.Title level={3}`) và vùng nút bên phải.
- `StatCard({ title: string, query: UseQueryResult<T>, value: (data: T) => ReactNode, footer?: (data: T) => ReactNode, errorText?: string })` — thẻ số liệu tự xử lý ba trạng thái qua `QueryState`.
- `StatusTag({ tone: 'success' | 'warning' | 'error' | 'info' | 'neutral', children })` — màu lấy từ `theme.ts`, chữ đạt AA.
- `QueryState<T>({ query: UseQueryResult<T>, skeleton?: ReactNode, isEmpty?: (data: T) => boolean, empty?: string, errorText?: string, children: (data: T) => ReactNode })` — đang tải: `skeleton` hoặc `Skeleton active`; lỗi: `Alert type="error"` câu `errorText ?? 'Không tải được dữ liệu.'` và nút "Thử lại" gọi `query.refetch()`; trống: `Empty` với `empty`; còn lại gọi `children(data)`.

- [ ] **Step 1: Viết test hỏng** `QueryState.test.tsx` (mẫu render như `PaymentsPage.test.tsx`, dùng `useQuery` thật với `QueryClient({ defaultOptions: { queries: { retry: false } } })`):
  - `lỗi thì báo không tải được và có nút Thử lại; bấm thì tải lại`: `queryFn` lần 1 ném lỗi, lần 2 trả `5`. Thấy "Không tải được", không thấy `children`; bấm "Thử lại" → thấy `5`, `queryFn` gọi 2 lần.
  - `trống thì hiện câu vì sao trống`: `queryFn` trả `[]`, `isEmpty` = `d.length === 0`, `empty` = "Chưa có đơn nào" → thấy câu đó.
  - `đang tải thì hiện khung xám`: `queryFn` không bao giờ xong → có `.ant-skeleton`.
- [ ] **Step 2: Chạy, thấy hỏng** (chưa có file).
- [ ] **Step 3: Viết bốn thành phần** theo Interfaces.
- [ ] **Step 4: Chạy đạt.**
- [ ] **Step 5: Commit** `feat(lat-27): thành phần dùng chung tiêu đề trang, thẻ số liệu, nhãn trạng thái, ba trạng thái`

### Task 5: Dòng 56 — Tổng quan và Công nợ báo lỗi thay vì `0 ₫`

**Files:**
- Modify: `frontend/src/pages/DashboardPage.tsx`, `frontend/src/pages/DebtsPage.tsx`
- Test: `frontend/src/pages/DashboardPage.test.tsx`, `frontend/src/pages/DebtsPage.test.tsx` (mới, mẫu mock `api` + `useAuth` như `PaymentsPage.test.tsx`, `retry: false`)

**Interfaces:**
- Consumes: `PageHeader`, `StatCard`, `QueryState` (Task 4).

- [ ] **Step 1: Viết test hỏng.**
  - `DashboardPage.test.tsx` `tải tiền thu và công nợ lỗi thì báo lỗi, không hiện 0 ₫; thẻ khác vẫn có số`: vai trò `DORM_MANAGER`; `api` ném `ApiError` cho `/dashboard/revenue*` và `/dashboard/debts*`, trả số thật cho occupancy, todo, applications, refund-queue. Kỳ vọng: `document.body.textContent` không chứa `0 ₫`; có ít nhất 2 nút "Thử lại"; thẻ lấp đầy vẫn hiện số.
  - `bấm Thử lại khi máy chủ đã trở lại thì hiện số`: lần sau `/dashboard/debts*` trả `{ total: 1500000, ... }` → thấy `1.500.000 ₫`.
  - `DebtsPage.test.tsx` `tải công nợ lỗi thì báo lỗi, không hiện 0 ₫`: `/dashboard/debts*` ném lỗi → không có `0 ₫`, có "Thử lại"; không hiện bảng rỗng "Không có dữ liệu".
- [ ] **Step 2: Chạy, thấy hỏng** (đang hiện `0 ₫`). Ghi lại câu lỗi.
- [ ] **Step 3: Sửa** — bỏ mọi `?? 0` cho số tiền và số đếm; thẻ dùng `StatCard`, phần bảng/biểu đồ bọc `QueryState`. Tiêu đề trang dùng `PageHeader`. Giữ nguyên chữ các thẻ và nút trong kịch bản demo ("Xem tất cả", "Xuất CSV", "Mở", ô "Kỳ").
- [ ] **Step 4: Chạy đạt;** `npm test` toàn bộ đạt.
- [ ] **Step 5: Commit** `fix(lat-27): Tổng quan và Công nợ báo lỗi khi tải lỗi, không hiện 0 ₫ (dòng 56)`

### Task 6: Dòng 62 — Nhật ký phân biệt chưa kiểm và tải lỗi

**Files:**
- Modify: `frontend/src/pages/AuditLogPage.tsx:100-140` (`CheckBanner`), dùng `PageHeader` cho tiêu đề trang
- Test: `frontend/src/pages/AuditLogPage.test.tsx` (mới)

- [ ] **Step 1: Viết test hỏng.**
  - `API trả 204 thì ghi Chưa kiểm tra lần nào`: `/admin/audit-log/check` trả `undefined` → thấy "Chưa kiểm tra lần nào".
  - `API lỗi thì báo không tải được kết quả kiểm tra, có Thử lại`: ném `ApiError` 500 → không thấy "Chưa kiểm tra lần nào", thấy "Không tải được kết quả kiểm tra", có nút "Thử lại" và vẫn có nút "Kiểm tra toàn vẹn".
- [ ] **Step 2: Chạy, thấy test thứ hai hỏng.**
- [ ] **Step 3: Sửa** `CheckBanner`: dùng `isError` / `refetch` của `useQuery`; nhánh lỗi là `Alert type="error"` có "Thử lại" và nút "Kiểm tra toàn vẹn".
- [ ] **Step 4: Chạy đạt.**
- [ ] **Step 5: Commit** `fix(lat-27): nhật ký phân biệt chưa kiểm tra và không tải được (dòng 62)`

### Task 7: Mở lướt mọi màn, chụp màn

- [ ] **Step 1:** Chạy `backend-demo` + `frontend`. Ở 1366px mở lần lượt 17 màn nhân viên trong `NAV`, `/terms/:id` (mọi tab), `/students/:id`, `/change-password`, `/login`, và 6 màn sinh viên (đăng nhập tài khoản sinh viên mẫu). Mỗi màn: không vỡ khung, không mất chữ, không chữ chìm vào nền, `read_console_messages` không lỗi. Màn vỡ thì sửa ngay trong lát này (ghi tên màn và cách sửa vào mô tả PR); màn chỉ "chưa đẹp" thì ghi để lát 28/29.
- [ ] **Step 2:** Chụp ở 1366px và 375px: Tổng quan, Công nợ, Nhật ký, trang chủ sinh viên; thêm Tổng quan khi một API lỗi (tắt tạm bằng chặn request trong trình duyệt). Lưu ở `docs/thiet-ke/chup/lat-27/`.
- [ ] **Step 3: Commit** các sửa vỡ khung (nếu có) và ảnh chụp: `test(lat-27): ảnh chụp 1366px và 375px`.

### Task 8: Review bởi người mới

- [ ] **Step 1:** Gọi một subagent mới (không tham gia viết code), giao: diff `main...HEAD`, `DESIGN.md`, đặc tả lát 27, ảnh chụp Task 7; rà theo skill `web-design-guidelines` và `impeccable` (audit): tương phản WCAG AA, điều hướng bằng bàn phím (Tab qua menu, nút "Thử lại", dropdown tài khoản), đủ ba trạng thái ở ba màn, đúng Global Constraints.
- [ ] **Step 2:** Xử lý phát hiện theo `superpowers:receiving-code-review`; sửa lỗi thật, ghi lý do khi không sửa. Commit `fix(lat-27): sửa theo review`.

### Task 9: Bảng xếp loại, kịch bản demo, test đủ, PR

**Files:**
- Modify: `docs/nghiep-vu/xep-loai-ton-dong.md` (dòng 56, 62: cột cuối "Đã sửa ở lát 27"; dòng 64: "API đã sửa ở lát 27, màn để lát 28"; bảng tổng ở dòng 65 nếu cần), `docs/demo/kich-ban-demo.md:160` (bỏ hoặc sửa câu "Khi tải số liệu lỗi … hiện 0 ₫"; sửa nhãn nút nếu Task 3–6 đổi)

- [ ] **Step 1:** Sửa hai tài liệu.
- [ ] **Step 2:** `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`. Tất cả đạt, ghi số test.
- [ ] **Step 3: Commit** `docs(lat-27): bảng xếp loại và kịch bản demo`
- [ ] **Step 4:** Push, mở PR vào `main` (tiêu đề `Lát 27: nền thiết kế`), mô tả: việc đã làm, hướng BA chọn, ảnh chụp, số test, màn để lát 28/29. Không merge.
