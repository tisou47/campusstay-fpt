# Lát 28: web nhân viên — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Áp bộ thiết kế lát 27 lên mọi màn nhân viên, bảng vừa khổ 1366px, trang không cuộn ngang ở 375px, xử lý 10 dòng tồn đọng (64 phần màn, 3, 6, 13, 15, 41, 71, 72, 51, C5); dòng 31 chuyển sang lát 29 (Quyết định 10).

**Architecture:** Hai PR nối tiếp. PR 1 (Task 1–10): menu chia nhóm, một bảng dùng chung `DataTable`, các màn demo dùng nhiều (Tổng quan, Sinh viên, Quầy KTX, Việc cần làm, Thanh toán, Tài khoản). PR 2 (Task 11–18) cắt nhánh mới từ `origin/main` **sau khi BA merge PR 1**, làm các màn còn lại. Chỉ sửa web; không đổi backend, route, quyền, quy tắc nghiệp vụ.

**Tech Stack:** React 19, Ant Design 6, TanStack Query, Vitest (jsdom); trình duyệt có sẵn (`mcp__Claude_Browser__*`) cho ảnh chụp và kiểm tràn ngang.

**Spec:** [docs/superpowers/specs/2026-12-14-lat-28-web-nhan-vien.md](../specs/2026-12-14-lat-28-web-nhan-vien.md); [đặc tả giai đoạn 2](../specs/2026-12-14-phien-ban-3-giai-doan-2-design.md) mục 3, 5.1, 5.2, 5.3; [`DESIGN.md`](../../../DESIGN.md) (đã chốt, không chốt lại).

## Global Constraints

- Không đổi route, quyền, quy tắc nghiệp vụ. Tên mục menu giữ nguyên (kể cả "Nhật ký kiểm toán").
- Không đổi hay xóa trường API app Android 1.2.1 đang đọc. Lát này không cần API mới.
- Không thay Ant Design, không thêm thư viện giao diện. Không làm chế độ tối.
- Mọi màn nhân viên dùng `PageHeader`, `StatCard` (nếu có số), `StatusTag`, `QueryState` của `frontend/src/components/ui/`. Màu, chữ, khoảng cách theo `DESIGN.md`; không đặt mã màu lẻ ngoài `theme.ts`/`index.css`.
- 1366px: không bảng nào cuộn ngang (trừ sơ đồ tầng). 375px: trang không cuộn ngang; bảng được cuộn trong khung.
- Tương phản WCAG AA, mọi thao tác dùng được bằng bàn phím.
- Mỗi dòng tồn đọng: viết test trước, chạy thấy hỏng, rồi mới sửa. Test cũ được sửa khi chữ đổi có chủ ý, không xóa phép kiểm.
- Kịch bản demo sửa trong cùng PR khi đổi tên nút, nhãn, vị trí; thứ tự các bước giữ nguyên.
- Quy trình skill (gđ2 mục 5.1): bố cục trang dùng `frontend-design`; `lucian-uxui` chỉ khi Ant Design không có; review dùng `web-design-guidelines` + `impeccable` (audit, polish) do subagent mới làm.
- Commit bằng `tisou47`, không dòng ghi công. Không merge, không triển khai, không demo-reset trên VPS.
- **Database:** không chạy backend vào `campusstay_fpt` của BA. Tạo database riêng `campusstay_lat28` (`createdb -U campusstay campusstay_lat28`) và thêm tạm cấu hình `backend-demo-lat28` vào `.claude/launch.json` (giống `backend-demo`, thêm `--spring.datasource.url=jdbc:postgresql://localhost:5432/campusstay_lat28` vào `spring-boot.run.arguments`). Không commit cấu hình tạm.

**Lệnh test:**
- Một file web: `cd frontend && npx vitest run <đường dẫn>`
- Toàn bộ trước PR: `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`

**Mẫu test web:** như `pages/PaymentsPage.test.tsx` — `// @vitest-environment jsdom`, `vi.mock('../api/client')` (giữ phần thật, thay `api`), `vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))`, stub `matchMedia` và `ResizeObserver`, `QueryClient({ defaultOptions: { queries: { retry: false } } })`, bọc `<App>` của antd và `MemoryRouter` khi màn dùng router.

## Quyết định khi viết kế hoạch

1. **Menu:** dùng nhóm của Ant Design (`type: 'group'`), luôn mở, không gập: người demo không phải bấm thêm. Nhóm: *(không tiêu đề)* Tổng quan · **Vận hành** Quầy KTX, Việc cần làm, Sinh viên · **Phòng và kỳ** Tòa nhà, Loại phòng, Phòng, Kỳ học · **Tiền** Thanh toán, Công nợ, Chỉ số điện nước, Chốt điện nước · **Hệ thống** Câu hỏi khảo sát, Danh mục tài sản, Cấu hình, Nhật ký kiểm toán, Tài khoản. Nhóm không còn mục nào sau khi lọc quyền thì bỏ cả tiêu đề.
2. **Bảng chung `DataTable`:** bọc `Table` của antd. Từ `md` (≥ 768px) không đặt `scroll.x`, để cột `ellipsis` cắt chữ bằng "…" (antd tự gắn `title` để rê chuột xem đủ). Dưới `md` đặt `scroll={{ x: 'max-content' }}` để bảng cuộn trong khung. Cột ít quan trọng chuyển vào trang chi tiết hoặc gộp cột; không dùng dòng mở rộng trừ khi không còn chỗ nào khác. Ghi vào `DESIGN.md` mục 6 một dòng.
3. **Dòng 71:** không đổi luồng việc. Quản lý mở bồi thường được từ **Quầy KTX → Tra cứu**, ở dòng booking "Chờ sinh viên xác nhận" (`CHECKOUT_REVIEW`): nút "Bồi thường" mở `DamageDrawer`. Việc đã đóng vẫn có nút ở bộ lọc "Đã xong" như cũ.
4. **Dòng 72:** ở Việc cần làm, việc `DISPUTE` với người không phải quản lý: cột Tiến độ hiện `StatusTag tone="warning"` "Chờ quản lý".
5. **Dòng 64:** cột "Số tiền" ở tab Cần hoàn đổi tên "Còn phải hoàn", hiện `amount`; khi `refundedAmount > 0` thêm dòng phụ "Đã hoàn X / Y" (Y = `refundDue`).
6. **Dòng 51:** thẻ số liệu giữ tên "Tiền thu kỳ …", chân thẻ ghi "Chỉ tính kỳ đang chọn, đã trừ khoản đã hoàn."; thẻ biểu đồ đổi tên "Dòng tiền 6 tháng gần nhất của cả KTX (mọi kỳ)".
7. **Dòng 13:** `StudentFormModal` thêm `onDeleted?: () => void`; trang chi tiết truyền hàm điều hướng về `/students` và bỏ truy vấn `['student', id]` khỏi cache.
8. **Kiểm tràn ngang tự động:** một đoạn JS `docs/thiet-ke/kiem-tran-ngang.js`, dán vào trình duyệt khi đã đăng nhập. Nó mở từng route trong một `iframe` cùng nguồn ở rộng 1366 và 375, chờ tải xong, rồi báo: ở 1366 mọi `.ant-table-content`, `.ant-table-body` có `scrollWidth > clientWidth + 1` (bỏ qua phần tử nằm trong `[data-allow-scroll-x]`, đặt cho sơ đồ tầng); ở 375 `documentElement.scrollWidth > 376`. Lát 29 dùng lại được.
9. **Lỗi nhỏ lát 27 sửa luôn (đặc tả mục 6):** Esc đóng ngăn menu thì trả focus về nút menu; tôn trọng `prefers-reduced-motion`; tên kỳ trên thẻ tiền thu khi đang tải lấy từ danh sách kỳ.
10. **Dòng 31 chuyển sang lát 29** (người điều phối chốt 14/12/2026). Dòng này có từ lát 5: các cột `updated_at` dùng giờ thật của database, nên chỉ màn nào hiện giá trị đó mới mắc lỗi. Mình đã kiểm ba chỗ màn nhân viên có hiện thời điểm: mã cửa (`DoorCodeService`), khảo sát ở chi tiết sinh viên (`SurveyService`) và "Nhập từ file lúc" (`StudentImportService`). Cả ba đều ghi bằng `clock.instant()`, tức giờ nghiệp vụ, nên không màn nhân viên nào mắc. Chỗ duy nhất còn hiện giờ thật là trang chủ sinh viên (`StudentHomePage.tsx:32`), thuộc lát 29. Không thêm dòng "sửa lần cuối" vào màn Cấu hình, vì như vậy là thêm tính năng.

## Review Focus

1. **Vai trò thấy ít mục menu** (kế toán không có Việc cần làm; nhân viên quầy không có Công nợ, Nhật ký, Tài khoản): không còn tiêu đề nhóm rỗng. Test ở Task 1.
2. **Họ tên, email rất dài ở 1366px:** cắt bằng "…", rê chuột thấy đủ, bảng không cuộn. Test ở Task 4 (ô có lớp ellipsis và `title`), kiểm trình duyệt ở Task 8.
3. **Xóa sinh viên từ chi tiết:** không chớp "Không tải được" vì truy vấn người vừa xóa trả 404. Test ở Task 4.
4. **Hoàn một phần và chưa hoàn:** `refundedAmount = 0` không có dòng "Đã hoàn"; hoàn một phần thấy cả hai số. Test ở Task 6.
5. **375px với menu nhóm trong ngăn kéo:** ngăn kéo cuộn được, trang không cuộn ngang. Kiểm tự động ở Task 8.

---

## PR 1: khung, menu, các màn demo dùng nhiều

Nhánh: `claude/lat-28-web-nhan-vien-a2fb45` (đang đứng).

### Task 1: Menu chia nhóm, Esc trả focus, giảm chuyển động

**Files:**
- Modify: `frontend/src/layouts/StaffLayout.tsx`, `frontend/src/index.css`
- Test: `frontend/src/layouts/StaffLayout.test.tsx`

**Interfaces:**
- Produces: `NAV` thành mảng nhóm `{ label: string | null; items: NavItem[] }[]`; `NavItem` giữ `key`, `label`, `roles`. Hàm chọn mục đang chọn (`selected`) duyệt mọi `items` như cũ.

- [ ] **Step 1: Viết test hỏng** (thêm vào `StaffLayout.test.tsx`; mock `useAuth` đổi được vai trò qua biến `roles`):
  - `menu chia năm nhóm, đúng thứ tự, giữ tên mục`: vai trò `SUPER_ADMIN` + `DORM_MANAGER`; `.ant-menu-item-group-title` có chữ `['Vận hành', 'Phòng và kỳ', 'Tiền', 'Hệ thống']`; các `li.ant-menu-item` theo thứ tự ở Quyết định 1, đủ 17 mục.
  - `nhóm không còn mục nào thì không hiện tiêu đề`: vai trò `ACCOUNTANT`; không có mục "Việc cần làm", "Tài khoản"; nhóm "Vận hành" vẫn có (Quầy KTX, Sinh viên). Thêm trường hợp tự tạo: mọi mục của một nhóm bị lọc → không có tiêu đề nhóm đó (kiểm bằng hàm lọc xuất ra, ví dụ `visibleGroups(roles)`).
  - `màn hẹp: Esc đóng menu thì focus về nút menu`: `narrow = true`, mở ngăn kéo, gửi `keydown` `Escape` vào ngăn kéo, chờ `document.activeElement === menuButton()`.
- [ ] **Step 2: Chạy, thấy hỏng** — `npx vitest run src/layouts/StaffLayout.test.tsx`.
- [ ] **Step 3: Sửa.** `NAV` theo nhóm; `export function visibleGroups(roles: Role[])` trả nhóm đã lọc, bỏ nhóm rỗng; `Menu.items` dùng `{ type: 'group', label, children }` (nhóm đầu không tiêu đề thì đưa thẳng mục). Ngăn kéo: `afterOpenChange={(o) => !o && buttonRef.current?.focus()}`. `index.css`: khối `@media (prefers-reduced-motion: reduce)` đặt `animation-duration`, `transition-duration` về `0.01ms !important` cho `*, *::before, *::after`. Tiêu đề nhóm: chữ phụ `#5B636E`, 12–13px, đậm 600 (đạt AA theo `DESIGN.md` 2).
- [ ] **Step 4: Chạy đạt** cả file.
- [ ] **Step 5: Commit** `feat(lat-28): menu nhân viên chia nhóm, Esc trả focus về nút menu, tôn trọng giảm chuyển động`

### Task 2: Bảng dùng chung `DataTable`

**Files:**
- Create: `frontend/src/components/ui/DataTable.tsx`, `frontend/src/components/ui/DataTable.test.tsx`
- Modify: `DESIGN.md` mục 6 (thêm một dòng `DataTable`)

**Interfaces:**
- Produces: `export function DataTable<T extends object>(props: TableProps<T>): JSX.Element` — truyền mọi prop xuống `Table`; mặc định `size="middle"`; dùng `Grid.useBreakpoint()`: `md` → không có `scroll.x`; dưới `md` → `scroll={{ x: 'max-content', ...props.scroll }}`. Prop `scroll` người gọi truyền vẫn thắng.

- [ ] **Step 1: Viết test hỏng** `DataTable.test.tsx`; `matchMedia` stub theo câu truy vấn: `(q) => ({ matches: wide && q.includes('min-width'), ... })`.
  - `màn rộng: bảng không cuộn ngang, cột ellipsis cắt chữ`: `wide = true`, một cột `{ dataIndex: 'name', ellipsis: true }`, dữ liệu tên 80 ký tự. Không có `.ant-table-scroll-horizontal`; ô có lớp `ant-table-cell-ellipsis` và `title` bằng tên đầy đủ.
  - `màn hẹp: bảng cuộn trong khung`: `wide = false` → có `.ant-table-scroll-horizontal`.
- [ ] **Step 2: Chạy, thấy hỏng** (chưa có file).
- [ ] **Step 3: Viết `DataTable`** và dòng `DESIGN.md` 6: "`DataTable` | mọi bảng: từ 768px vừa khung, chữ dài cắt '…' có chú thích khi rê chuột; dưới 768px cuộn trong khung".
- [ ] **Step 4: Chạy đạt.**
- [ ] **Step 5: Commit** `feat(lat-28): bảng dùng chung vừa khổ 1366px, cuộn trong khung ở màn hẹp`

### Task 3: Tổng quan — dòng 51, bảng lấp đầy vừa khung

**Files:**
- Modify: `frontend/src/pages/DashboardPage.tsx`
- Test: `frontend/src/pages/DashboardPage.test.tsx`

**Interfaces:**
- Consumes: `DataTable` (Task 2).

- [ ] **Step 1: Viết test hỏng** (theo mẫu test sẵn có trong file, vai trò `DORM_MANAGER`):
  - `biểu đồ và thẻ tiền thu ghi rõ phạm vi (dòng 51)`: có chữ "Dòng tiền 6 tháng gần nhất của cả KTX (mọi kỳ)" và "Chỉ tính kỳ đang chọn".
  - `thẻ tiền thu khi đang tải vẫn ghi tên kỳ`: `/dashboard/revenue*` không bao giờ xong, `/admin/terms` trả `[{ id: 1, name: 'Fall2026', ... }]`, occupancy trả kỳ id 1 → tiêu đề thẻ là "Tiền thu kỳ Fall2026".
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Sửa** theo Quyết định 6 và 9. `OccupancyTable` dùng `DataTable`, bỏ `div overflowX` và `minWidth: 560`; cột "Lấp đầy" hẹp lại (khoảng 120px, `Progress size="small"`) để bảng vừa thẻ `lg={14}` ở 1366px. Bảng nợ ở `TopDebtors` dùng `DataTable`, bỏ `scroll` riêng. Giữ chữ "Xem tất cả", "Xuất CSV", "Mở", ô "Kỳ".
- [ ] **Step 4: Chạy đạt** cả file.
- [ ] **Step 5: Commit** `fix(lat-28): Tổng quan ghi rõ phạm vi biểu đồ và thẻ tiền thu, bảng lấp đầy vừa khung (dòng 51)`

### Task 4: Sinh viên — dòng 15, 13, điểm uy tín cân với phần còn lại

**Files:**
- Modify: `frontend/src/pages/StudentsPage.tsx`, `frontend/src/pages/StudentDetailPage.tsx`, `frontend/src/components/CreditCard.tsx`
- Test: `frontend/src/pages/StudentsPage.test.tsx` (mới), `frontend/src/pages/StudentDetailPage.test.tsx` (mới); `frontend/src/components/CreditCard.test.tsx` phải vẫn đạt

**Interfaces:**
- Consumes: `DataTable`, `PageHeader`, `QueryState`, `StatusTag`.
- Produces: `StudentFormModal({ student, onClose, onDeleted?: () => void })`.

- [ ] **Step 1: Viết test hỏng.**
  - `StudentsPage.test.tsx` `bảng sinh viên gọn: đúng cột, họ tên và email cắt bằng dấu ba chấm (dòng 15)`: `wide` như Task 2, vai trò `DORM_MANAGER`, một sinh viên họ tên 60 ký tự. Tiêu đề cột đúng `['MSSV', 'Họ tên', 'Email', 'Giới tính', 'Khóa · Ngành', 'Trạng thái', 'Khảo sát', '']`; ô họ tên và email có lớp `ant-table-cell-ellipsis`; ô khóa ngành là `K18 · SE`.
  - `StudentDetailPage.test.tsx` `xóa từ trang chi tiết thì về danh sách (dòng 13)`: `MemoryRouter initialEntries={['/students/5']}` với `Routes`: `/students/:id` → `StudentDetailPage`, `/students` → `<p id="list">danh sách</p>`. Bấm "Sửa" → "Xóa" → nút xác nhận của `Popconfirm`. Kỳ vọng: `api` được gọi `('/admin/students/5', { method: 'DELETE' })`; thấy `#list`; không có "Không tải được".
- [ ] **Step 2: Chạy, thấy hỏng** cả hai.
- [ ] **Step 3: Sửa.**
  - Danh sách: `PageHeader title="Sinh viên"` với hai nút cũ; bộ lọc giữ nguyên; `DataTable` với cột như test (họ tên, email `ellipsis`; giới tính `width` đủ một dòng; gộp khóa và ngành); trạng thái và khảo sát dùng `StatusTag` (Đang học → `success`, Bảo lưu → `warning`, Thôi học → `error`; Đã làm → `success`, Chưa → `neutral`). Hàng bấm được bằng bàn phím: MSSV là `Link` tới `/students/:id`.
  - Chi tiết: `PageHeader` (tiêu đề "MSSV — Họ tên", nút "Danh sách", "Sửa"); thân bọc `QueryState`. Bố cục dùng skill `frontend-design`: thông tin và điểm uy tín cùng hàng ở `lg` (ví dụ `Col lg={14}` / `lg={10}`), khảo sát bên dưới. `StudentFormModal` nhận `onDeleted`, gọi sau khi xóa thành công; trang chi tiết truyền `() => { qc.removeQueries({ queryKey: ['student', id] }); navigate('/students') }`.
  - `CreditCard`: điểm hiện như `StatCard` (26px, chữ số đều), nhãn `StatusTag` "Đủ điều kiện đăng ký" (`success`) hoặc "Dưới mức tối thiểu N" (`error`); bảng vi phạm dùng `DataTable`, cột nội dung `ellipsis`; "Đã hủy" là `StatusTag neutral`; tải và lỗi qua `QueryState`. Giữ nguyên nút "Ghi vi phạm", "Ghi", "Hủy vi phạm" và chữ "100 / 100" mà kịch bản demo bước 2b dùng.
- [ ] **Step 4: Chạy đạt** `StudentsPage.test.tsx`, `StudentDetailPage.test.tsx`, `CreditCard.test.tsx`.
- [ ] **Step 5: Commit** `fix(lat-28): bảng sinh viên gọn, xóa từ chi tiết về danh sách, khung điểm uy tín theo thiết kế (dòng 15, 13)`

### Task 5: Quầy KTX và Việc cần làm — dòng 71, 72

**Files:**
- Modify: `frontend/src/pages/FrontDeskPage.tsx`, `frontend/src/pages/TasksPage.tsx`
- Test: `frontend/src/pages/FrontDeskPage.test.tsx` (mới), `frontend/src/pages/TasksPage.test.tsx` (mới)

**Interfaces:**
- Consumes: `DataTable`, `PageHeader`, `StatusTag`, `QueryState`; `DamageDrawer({ bookingId, onClose })` có sẵn.

- [ ] **Step 1: Viết test hỏng.**
  - `TasksPage.test.tsx` `nhân viên quầy thấy việc khiếu nại ghi Chờ quản lý (dòng 72)`: vai trò `DORM_STAFF`, `/admin/tasks*` trả một `StaffTask` `type: 'DISPUTE'` → có "Chờ quản lý". Cùng dữ liệu với vai trò `DORM_MANAGER` → không có.
  - `FrontDeskPage.test.tsx` `quản lý mở được bồi thường từ quầy khi chờ sinh viên xác nhận (dòng 71)`: vai trò `DORM_MANAGER`, gõ `SE20` vào ô tìm và bấm "Tìm"; `/admin/front-desk*` trả một `Booking` `status: 'CHECKOUT_REVIEW'`. Có nút "Bồi thường"; bấm → `api` được gọi với `/admin/bookings/<id>/dispute`. Vai trò `DORM_STAFF` → không có nút.
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Sửa.**
  - Việc cần làm: `PageHeader`; `DataTable`; tiến độ dùng `StatusTag` (Đã kiểm tra / Đã đổi mã `success`, chưa → `neutral`); `DISPUTE` + không phải quản lý → `StatusTag tone="warning"` "Chờ quản lý"; hạn quá hạn giữ chữ "(quá hạn)" màu lỗi. Hàng bấm được bằng bàn phím: cột Loại là nút `type="link"` gọi `open(t)` (giữ `onRow` cho chuột).
  - Quầy KTX: `PageHeader title="Quầy KTX"` thay `Typography.Title`; ba bảng dùng `DataTable` (gộp "Phòng / giường" và "Loại phòng" nếu cần cho vừa 1366px); trạng thái booking dùng `StatusTag` qua một bảng ánh xạ `BOOKING_STATUS` → tone (đang ở `success`, quá hạn `error`, chờ… `warning`, đã xếp `info`, còn lại `neutral`) đặt trong `frontend/src/lib/tasks.ts` cạnh `bookingStatusLabel` là `bookingStatusTone(status): Tone`. `useActions` thêm nút "Bồi thường" cho quản lý khi `b.status === 'CHECKOUT_REVIEW'`, mở `DamageDrawer`. Giữ "Tìm", "Check-in", "Check-out" và tên ba tab.
- [ ] **Step 4: Chạy đạt** hai file mới và `StayModals.test.tsx`, `DamageDrawer.test.tsx`.
- [ ] **Step 5: Commit** `fix(lat-28): việc khiếu nại ghi Chờ quản lý, mở bồi thường từ quầy sau khi đổi mã cửa (dòng 72, 71)`

### Task 6: Thanh toán — dòng 64

**Files:**
- Modify: `frontend/src/pages/PaymentsPage.tsx`
- Test: `frontend/src/pages/PaymentsPage.test.tsx`

- [ ] **Step 1: Viết test hỏng** `hàng chờ hoàn ghi còn lại và số đã hoàn (dòng 64)`: hàng đợi trả `line(1, false)` (chưa hoàn) và một dòng `source: 'TRANSACTION', amount: 50000, refundDue: 150000, refundedAmount: 100000`. Có tiêu đề cột "Còn phải hoàn"; dòng 2 có "50.000 ₫" và "Đã hoàn 100.000 ₫ / 150.000 ₫"; dòng 1 không có chữ "Đã hoàn 0".
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Sửa** theo Quyết định 5. Cả trang: `PageHeader title="Thanh toán"`; mọi bảng dùng `DataTable`, bỏ `scroll` riêng; cột lý do, tài khoản nhận `ellipsis`; "Thiếu số tài khoản" và trạng thái hóa đơn dùng `StatusTag`. Giữ tên tab "Cần hoàn", nút "Đã hoàn", "Ngân hàng trả lại", "Xuất CSV".
- [ ] **Step 4: Chạy đạt** cả file.
- [ ] **Step 5: Commit** `fix(lat-28): hàng chờ hoàn tiền ghi còn phải hoàn và số đã hoàn (dòng 64)`

### Task 7: Tài khoản

**Files:**
- Modify: `frontend/src/pages/AccountsPage.tsx`

- [ ] **Step 1:** `PageHeader title="Tài khoản"` với nút "Tạo tài khoản"; `DataTable`; vai trò, "Đang mở"/"Đã khóa", "Phải đổi mật khẩu" dùng `StatusTag`; lần đăng nhập cuối dùng `formatZoned` như cũ; hành động gom vào một cột, nút có chữ rõ. Bố cục theo `frontend-design`, khớp với Thanh toán và Sinh viên. Không đổi chữ nút và hộp thoại.
- [ ] **Step 2:** `npm test && npm run lint && npm run build` đạt.
- [ ] **Step 3: Commit** `feat(lat-28): màn tài khoản theo bộ thiết kế`

### Task 8: Kiểm tràn ngang tự động, ảnh chụp

**Files:**
- Create: `docs/thiet-ke/kiem-tran-ngang.js`, `docs/thiet-ke/chup/lat-28/*.png`, `docs/thiet-ke/chup/lat-28/README.md` (bảng kết quả kiểm)

- [ ] **Step 1:** Viết `kiem-tran-ngang.js` theo Quyết định 8. Đầu vào: mảng route; đầu ra: `console.table` và giá trị trả về `{ route, width, tables: number, pageOverflow: boolean }[]`. Thêm `data-allow-scroll-x` cho khung sơ đồ tầng trong `FloorPlanView.tsx`.
- [ ] **Step 2:** Tạo database `campusstay_lat28`, chạy `backend-demo-lat28` và `frontend` (Global Constraints). Đăng nhập quản lý; chạy script với 17 route trong `NAV`, `/students/<id>`, `/terms/<id>`, `/change-password`. Đăng nhập tài khoản quản trị để kiểm `/accounts`.
- [ ] **Step 3:** Màn của PR 1 phải đạt cả hai khổ; màn lỗi thì sửa rồi chạy lại. Màn của PR 2 chưa đạt thì ghi vào `README.md` là việc của PR 2.
- [ ] **Step 4:** Chụp ở 1366px và 375px: khung + menu (rộng và ngăn kéo mở), Tổng quan, Sinh viên, chi tiết sinh viên, Quầy KTX, Việc cần làm, Thanh toán (tab Cần hoàn), Tài khoản. `read_console_messages` không lỗi. Lưu `docs/thiet-ke/chup/lat-28/<man>-1366.png`, `<man>-375.png`.
- [ ] **Step 5: Commit** `test(lat-28): kiểm tràn ngang tự động và ảnh chụp PR 1`

### Task 9: Review bởi người mới

- [ ] **Step 1:** Gọi một subagent mới, không tham gia viết code. Giao: diff `origin/main...HEAD`, `DESIGN.md`, đặc tả lát 28, kế hoạch này, ảnh chụp và `README.md` của Task 8. Yêu cầu rà theo skill `web-design-guidelines` và `impeccable` (audit, polish): tương phản AA, bàn phím (Tab qua menu nhóm, hàng bảng, ngăn kéo, nút "Bồi thường"), ba trạng thái ở mọi màn đã làm, tràn ngang, đúng Global Constraints, test của mỗi dòng tồn đọng có thật sự hỏng trước khi sửa.
- [ ] **Step 2:** Xử lý theo `superpowers:receiving-code-review`: sửa lỗi thật, ghi lý do khi không sửa. Commit `fix(lat-28): sửa theo review PR 1`.

### Task 10: Tài liệu, test đủ, mở PR 1

**Files:**
- Modify: `docs/nghiep-vu/xep-loai-ton-dong.md` (dòng 64, 51, 13, 15, 71, 72: cột cuối "Đã sửa ở lát 28"; 64 giữ ghi chú API ở lát 27; dòng 31 ghi "Chuyển lát 29: không màn nhân viên nào hiện giờ thật, chỉ còn trang chủ sinh viên", theo Quyết định 10), `docs/demo/kich-ban-demo.md`

- [ ] **Step 1:** Kịch bản demo: bước 1 "Lướt menu **Phòng và kỳ** → **Tòa nhà**, **Loại phòng**, **Kỳ học** …"; bước 2b "Menu **Vận hành → Sinh viên**"; bước 12 "Menu **Hệ thống → Nhật ký kiểm toán**"; sửa chữ ở cột "Khán giả cần thấy" nếu màn đổi (ví dụ thẻ điểm uy tín). Thứ tự bước giữ nguyên.
- [ ] **Step 2:** Chạy đủ: backend `./mvnw -q verify`, web `npm test && npm run lint && npm run build`, app `flutter test`. Ghi số test.
- [ ] **Step 3: Commit** `docs(lat-28): bảng xếp loại và kịch bản demo theo PR 1`
- [ ] **Step 4:** Push, mở PR vào `main`, tiêu đề `Lát 28 (PR 1): khung, menu và các màn demo`. Mô tả: việc đã làm, dòng tồn đọng và test của từng dòng, kết quả kiểm tràn ngang, ảnh chụp, số test, phần để PR 2. Không merge. Báo lại session điều phối.

---

## PR 2: các màn còn lại

**Bắt đầu chỉ khi BA đã merge PR 1.** `git fetch origin && git switch -c claude/lat-28-pr2-man-con-lai origin/main`. Mọi màn dùng `PageHeader`, `DataTable`, `StatusTag`, `QueryState` như PR 1.

### Task 11: Tòa nhà, Loại phòng, Phòng — dòng 3

**Files:**
- Modify: `frontend/src/pages/BuildingsPage.tsx`, `RoomTypesPage.tsx`, `RoomsPage.tsx`, `RoomFormModal.tsx`, `BulkRoomsModal.tsx`, `FloorPlanView.tsx`
- Test: `frontend/src/pages/RoomFormModal.test.tsx` (mới)

- [ ] **Step 1: Viết test hỏng** `Thêm phòng sau khi sửa phòng thì form trống (dòng 3)`: render `RoomFormModal` với `room` là phòng `{ id: 7, roomNumber: '101', floor: 3, note: 'cũ' }`, đóng (`room = null`), mở lại với `room = {}` (thêm mới). Ô số phòng rỗng, ô ghi chú rỗng, tầng = 1.
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Sửa** `RoomFormModal.tsx:25`: `form.resetFields()` trước `setFieldsValue` (hoặc `destroyOnHidden` như `StudentFormModal`). Ba màn theo bộ thiết kế; sơ đồ tầng giữ `data-allow-scroll-x`.
- [ ] **Step 4: Chạy đạt.**
- [ ] **Step 5: Commit** `fix(lat-28): Thêm phòng sau khi sửa ra form trống; Tòa nhà, Loại phòng, Phòng theo thiết kế (dòng 3)`

### Task 12: Kỳ học, chi tiết kỳ và các tab, điện nước

**Files:**
- Modify: `frontend/src/pages/TermsPage.tsx`, `TermDetailPage.tsx`, `TermFormModal.tsx`, `ApplicationsTab.tsx`, `AllocationTab.tsx`, `OccupancyTab.tsx`, `QuotaTab.tsx`, `UtilityReadingsPage.tsx`, `UtilityPeriodsPage.tsx`

- [ ] **Step 1:** Áp thành phần dùng chung. Giữ mọi chữ nút kịch bản demo dùng: "Xem trước", "Bỏ bản này", "Cho phép tách nhóm quá lớn", "Xác nhận xếp phòng", "Đổi phòng", "Mở tháng", "Tải file CSV", "Mở đợt tính", "Phát hành", tên các tab và thẻ "Tháng nhập chỉ số", "Điện nước theo kỳ".
- [ ] **Step 2:** `TermDetailPage.test.tsx`, `UtilityPeriodsPage.test.tsx` đạt (sửa chữ có chủ ý nếu cần, không xóa phép kiểm).
- [ ] **Step 3: Commit** `feat(lat-28): Kỳ học và điện nước theo thiết kế`

### Task 13: Cấu hình — dòng 6

**Files:**
- Modify: `frontend/src/pages/SettingsPage.tsx`
- Test: `frontend/src/pages/SettingsPage.test.tsx` (mới)

- [ ] **Step 1: Viết test hỏng.**
  - `lỗi cấu hình hiện nhãn, không hiện tên khóa gốc (dòng 6)`: `/admin/settings` trả một setting `HOLD_HOURS`; `PUT` ném `new ApiErrorResponse(...)` với `details: { HOLD_HOURS: '<câu lỗi>' }` (đọc đúng dạng trong `SettingsService.update`). Bấm "Lưu cấu hình". Trang không chứa `HOLD_HOURS`; câu lỗi nằm trong `.ant-form-item` có nhãn `SETTING_LABELS.HOLD_HOURS`.
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Sửa.** `onError` của `save`: lỗi có `details` thì `form.setFields` từng khóa thành lỗi của ô, thông báo chỉ còn tiêu đề; khóa lạ không có ô thì dùng `SETTING_LABELS[k] ?? k`. Bố cục theo thiết kế.
- [ ] **Step 4: Chạy đạt.**
- [ ] **Step 5: Commit** `fix(lat-28): lỗi cấu hình hiện nhãn, không hiện tên khóa gốc (dòng 6)`

### Task 14: Câu hỏi khảo sát, Danh mục tài sản, Nhật ký, Công nợ, Đổi mật khẩu, Đăng nhập

**Files:**
- Modify: `frontend/src/pages/SurveyQuestionsPage.tsx`, `InspectionItemsPage.tsx`, `AuditLogPage.tsx`, `DebtsPage.tsx`, `ChangePasswordPage.tsx`, `LoginPage.tsx`

- [ ] **Step 1:** Áp thành phần dùng chung; Nhật ký và Công nợ chỉ đổi bảng sang `DataTable` và chỗ còn lệch thiết kế (ba trạng thái lát 27 giữ nguyên). Đăng nhập: logo CampusStay, thẻ giữa trang, không dùng hình ảnh của Trường. Giữ chữ "Kiểm tra toàn vẹn", "Xem dòng …", "Xuất CSV", "Gửi mã".
- [ ] **Step 2:** `AuditLogPage.test.tsx`, `DebtsPage.test.tsx`, `ChangePasswordPage.test.tsx` đạt.
- [ ] **Step 3: Commit** `feat(lat-28): khảo sát, tài sản, nhật ký, công nợ, đổi mật khẩu, đăng nhập theo thiết kế`

### Task 15: Ảnh biên bản — dòng 41, C5 (phần ảnh)

**Files:**
- Modify: `frontend/src/components/PhotoThumbs.tsx`
- Test: `frontend/src/components/PhotoThumbs.test.tsx` (mới)

- [ ] **Step 1: Viết test hỏng.**
  - `đóng trước khi ảnh tải xong vẫn thu hồi URL (dòng 41)`: mock `blobUrl` — ảnh 1 trả ngay `blob:1`, ảnh 2 trả một promise giữ tay. Render `ids=['a','b']`, unmount, rồi resolve ảnh 2 `blob:2`. `URL.revokeObjectURL` được gọi với cả `blob:1` và `blob:2`.
  - `biên bản 13 ảnh hiện đủ 13 ảnh (C5)`: 13 id → 13 `img`, `alt` từ "Ảnh 1" tới "Ảnh 13".
- [ ] **Step 2: Chạy, thấy test dòng 41 hỏng.** Test C5 nếu đạt ngay thì giữ làm chốt, ghi trong mô tả PR.
- [ ] **Step 3: Sửa.** Mỗi ảnh một `then` riêng: còn sống thì lưu vào `made` và cập nhật state, đã đóng thì thu hồi ngay. Ảnh lỗi bỏ qua, ảnh khác vẫn hiện. Lưới ảnh xuống dòng ở 375px, không tràn trang.
- [ ] **Step 4: Chạy đạt.** Mở trên trình duyệt một biên bản trả phòng có trên 10 ảnh (biên bản nhân viên: 10 ảnh chung + ảnh theo mục) trong `DamageDrawer` và `RoomCheckDrawer` ở 1366px và 375px; xem trước chuyển ảnh được hết.
- [ ] **Step 5: Commit** `fix(lat-28): ảnh biên bản thu hồi URL kể cả khi chưa tải xong, xem được trên 10 ảnh (dòng 41, C5)`

### Task 16: Kiểm tràn ngang và ảnh chụp PR 2

- [ ] **Step 1:** Như Task 8 Step 2–4, với **mọi** màn nhân viên; mọi màn đạt cả hai khổ. Chụp các màn của PR 2 vào `docs/thiet-ke/chup/lat-28/`, cập nhật `README.md`.
- [ ] **Step 2: Commit** `test(lat-28): kiểm tràn ngang mọi màn và ảnh chụp PR 2`

### Task 17: Review bởi người mới

- [ ] Như Task 9, với diff của PR 2. Commit `fix(lat-28): sửa theo review PR 2`.

### Task 18: Tài liệu, test đủ, mở PR 2

- [ ] **Step 1:** Bảng xếp loại: dòng 3, 6, 41, C5 "Đã sửa ở lát 28". Kịch bản demo: sửa chữ nếu màn PR 2 đổi.
- [ ] **Step 2:** Chạy đủ test ba phần, ghi số.
- [ ] **Step 3: Commit** `docs(lat-28): bảng xếp loại và kịch bản demo theo PR 2`
- [ ] **Step 4:** Push, mở PR vào `main`, tiêu đề `Lát 28 (PR 2): các màn nhân viên còn lại`. Không merge. Báo lại.
