# Lát 31: kịch bản demo — kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kịch bản demo khớp từng con số với hệ thống hiện tại, có lệnh đưa giờ demo về mốc mà không xóa dữ liệu, phục hồi bản sao lưu giữ đúng giờ demo, và có danh sách diễn tập trên VPS.

**Architecture:** Mốc giờ là một file SQL (`deploy/dat-moc-gio-demo.sql`) đọc mốc từ biến phiên `campusstay.moc`; script VPS `deploy/demo-mark.sh` đặt biến, đưa file vào psql rồi khởi động lại backend (backend chỉ đọc độ lệch lúc khởi động). Phục hồi: `restore.sh` lấy giờ tạo bản dump từ `pg_restore -l` rồi chạy `deploy/giu-gio-demo.sql` để trừ đi thời gian đã trôi. Cả hai file SQL được test tích hợp chạy nguyên văn, như `AuditDemoSqlIT` đang làm với SQL của bước 12.

**Tech Stack:** Spring Boot + Testcontainers (IT), bash + docker compose (VPS), PostgreSQL 16, React (chạy thử trên trình duyệt).

**Spec:** `docs/superpowers/specs/2026-12-15-lat-31-kich-ban-demo.md` (đọc kèm `docs/superpowers/specs/2026-12-15-phien-ban-3-giai-doan-3-design.md` mục 3).

## Global Constraints

- Không đụng database `campusstay_fpt` của BA trên máy (Postgres Windows ở 5432, và compose gốc cũng dùng 5432). Chạy thử bằng container riêng ở cổng khác.
- Không chạy `demo-reset`, `demo-mark.sh` hay `restore.sh` trên VPS. Không triển khai, không merge.
- Không đổi hay xóa trường API mà app 1.2.1 và 1.3.0 đọc; chỉ được thêm.
- Không đổi dữ liệu mẫu, trừ khi kịch bản không thể khớp nếu không đổi; khi đó ghi lý do trong PR.
- Không thêm tính năng để demo đẹp hơn. Bước 5 không đổi số (34 / 7 ngoại lệ, rồi 41 / 0).
- Mốc mặc định: `2026-11-03 08:00` giờ Việt Nam (+07).
- OTP: tối đa 5 mã mỗi giờ mỗi sinh viên. Mỗi sinh viên chỉ xin mã một lần trong lần chạy thử (xem Task 3).
- Tổng thời gian kịch bản ≤ 20 phút.
- Commit bằng tisou47. Tài liệu viết tiếng Việt, lời thường.

## Review Focus

1. **Chạy lệnh mốc sau khi đã tua giờ** (đã có người bấm Tua, `demo_clock.updated_by` khác null): dữ liệu đã đi tới ngày sau, kéo giờ lùi sẽ lệch. Lệnh phải từ chối và chỉ sang `demo-reset`. → test `refusesAfterAdvance` (Task 1).
2. **Giờ đã trôi qua đêm, tác vụ theo ngày đã chạy cho ngày sau** (`job_runs.last_run_date` > ngày mốc): sau khi đưa về mốc, tới ngày đó tác vụ phải chạy lại, không bị bỏ. → test `driftTwoDays_backToMark_sameAsFresh` (Task 1).
3. **Phục hồi bản sao lưu của máy thật (độ lệch 0)**: không được tạo độ lệch. → test `restore_realServer_offsetStaysZero` (Task 2).
4. **Chạy lệnh mốc hai lần liền**: lần hai không đổi gì thêm. → nằm trong `driftTwoDays_backToMark_sameAsFresh` (Task 1).
5. **Mốc gõ sai định dạng**: script từ chối trước khi đụng database. → `deploy/test/demo-mark-test.sh` (Task 1).

---

### Task 1: Lệnh mốc giờ demo (T2, 32)

**Files:**
- Create: `deploy/dat-moc-gio-demo.sql`
- Create: `deploy/demo-mark.sh`
- Create: `deploy/test/demo-mark-test.sh` (docker giả, như `deploy/test/demo-reset-test.sh`)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/jobs/DemoMarkSqlIT.java`

**Interfaces:**
- Produces: file SQL chạy được bằng một `Statement.execute` sau `SET campusstay.moc = '<YYYY-MM-DD HH:MM>'`; không có biến thì dùng `2026-11-03 08:00`. Lỗi từ chối là `RAISE EXCEPTION` có chữ `demo-reset`.
- Consumes: `DemoClockService.load(BusinessClock)` (đã có) để mô phỏng việc backend khởi động lại.

- [ ] **Step 1: Viết test hỏng** `DemoMarkSqlIT`, context riêng `@ActiveProfiles("demo")` + `@TestPropertySource(properties = "app.test.context=demo-mark")` như `DemoScriptIT`, chạy file bằng `dataSource` như `AuditDemoSqlIT.runFile` (đường dẫn `../deploy/dat-moc-gio-demo.sql`). Ba test:
  - `driftTwoDays_backToMark_sameAsFresh`: chụp trạng thái lúc mới nạp (`snapshot()` = số đơn theo trạng thái, số booking theo trạng thái, `job_runs.last_run_date`, số hóa đơn). Trôi giờ: `UPDATE demo_clock SET offset_seconds = offset_seconds + 2*86400` (giữ `updated_by` null), `clockService.load(clock)`, `runner.tick(..., true)`. Chạy file SQL hai lần, `load`, `tick`. Kiểm: giờ nghiệp vụ trong khoảng `2026-11-03T08:00+07` ± 60 giây; `snapshot()` bằng lúc mới nạp; `last_run_date` của mọi tác vụ theo ngày ≤ `2026-11-03`.
  - `customMark`: `SET campusstay.moc = '2026-11-04 09:30'` rồi file; giờ ≈ `2026-11-04T09:30+07`.
  - `refusesAfterAdvance`: gọi API tua 1 giờ bằng tài khoản quản lý (như `DemoScriptIT.advanceDays`), rồi chạy file → ném lỗi có chữ `demo-reset`; `offset_seconds` không đổi.
- [ ] **Step 2: Chạy** `./mvnw -Dit.test=DemoMarkSqlIT verify` (hoặc cách chạy IT riêng mà repo dùng) → hỏng vì thiếu file.
- [ ] **Step 3: Viết `deploy/dat-moc-gio-demo.sql`** trong một `DO` block: đọc `coalesce(nullif(current_setting('campusstay.moc', true), ''), '2026-11-03 08:00')`, ghép `+07`; nếu `demo_clock.updated_by IS NOT NULL` thì `RAISE EXCEPTION` "Giờ demo đã được tua, dữ liệu đã đi tới ngày sau. Dùng demo-reset."; nếu không thì đặt `offset_seconds = floor(extract(epoch FROM moc - now()))` (cùng công thức với cuối `R__demo_data.sql`) và `UPDATE job_runs SET last_run_date = LEAST(last_run_date, moc::date)`.
- [ ] **Step 4: Chạy lại** → đạt. Nếu `snapshot()` lệch vì một tác vụ đã làm việc không quay lại được trong 2 ngày trôi (ví dụ hủy giữ chỗ hết hạn), tìm tác vụ đó và thêm điều kiện từ chối vào SQL cho đúng trường hợp đó, kèm test; không sửa tác vụ.
- [ ] **Step 5: Viết `deploy/demo-mark.sh [--moc "YYYY-MM-DD HH:MM"]`**: cùng kiểm profile demo như `demo-reset.sh` (H3), kiểm định dạng mốc bằng regex `^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}$`, rồi `{ echo "SET campusstay.moc = '$moc';"; cat deploy/dat-moc-gio-demo.sql; } | compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$db_user" -d campusstay_fpt`, rồi `compose restart backend`, in "Giờ demo đã về <mốc>. Chờ khoảng 30 giây rồi kiểm thanh giờ demo." Không hỏi xác nhận (không xóa dữ liệu).
- [ ] **Step 6: Viết `deploy/test/demo-mark-test.sh`** với docker giả: (a) `.env` không phải demo → thoát 1, không gọi docker; (b) mốc sai định dạng → thoát 2, không gọi docker; (c) chạy đúng → lệnh psql nhận được dòng `SET campusstay.moc = '2026-11-03 08:00';` và có `restart backend`. Chạy bằng Git Bash → đạt cả ba.
- [ ] **Step 7: Commit** `feat(lat-31): lệnh đưa giờ demo về mốc (T2)`.

### Task 2: Phục hồi giữ đúng giờ demo (T2, 32)

**Files:**
- Create: `deploy/giu-gio-demo.sql`
- Modify: `deploy/restore.sh` (sau `pg_restore`, trước `compose start backend`)
- Test: thêm vào `DemoMarkSqlIT`

**Interfaces:**
- Produces: file SQL đọc biến phiên `campusstay.dump_at` (timestamptz). Đặt `offset_seconds = offset_seconds - floor(extract(epoch FROM now() - dump_at))` chỉ khi `offset_seconds <> 0`.

- [ ] **Step 1: Test hỏng** trong `DemoMarkSqlIT`:
  - `restore_keepsDemoTime`: ghi lại giờ nghiệp vụ T, `SET campusstay.dump_at = '<now() - 1 ngày>'`, chạy `../deploy/giu-gio-demo.sql`, `load` → giờ nghiệp vụ ≈ T − 1 ngày (± 60 giây), tức là đúng giờ demo lúc tạo bản dump.
  - `restore_realServer_offsetStaysZero`: đặt `offset_seconds = 0`, chạy file → vẫn 0.
- [ ] **Step 2: Chạy** → hỏng.
- [ ] **Step 3: Viết file SQL** (một câu `UPDATE ... WHERE id = 1 AND offset_seconds <> 0`). Chạy → đạt.
- [ ] **Step 4: Sửa `restore.sh`**: `dump_at=$(compose exec -T -e TZ=UTC postgres pg_restore -l < "$dump" | sed -n 's/^;[[:space:]]*Archive created at //p')`; không đọc được thì báo "không đọc được giờ tạo bản, giờ demo giữ như trong bản" và bỏ qua; đọc được thì `{ echo "SET campusstay.dump_at = '$dump_at';"; cat deploy/giu-gio-demo.sql; } | compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$db_user" -d campusstay_fpt || rollback`.
- [ ] **Step 5: Kiểm tay trên container riêng** (Task 3 dựng): `pg_dump -Fc`, chờ 2 phút, `pg_restore -l` với `TZ=UTC` in ra dòng `Archive created at …` mà Postgres nhận được làm `timestamptz`; chạy đoạn lệnh của Step 4 lên database tạm → giờ demo lùi đúng 2 phút. Ghi kết quả vào bảng chạy thử.
- [ ] **Step 6: Commit** `fix(lat-31): phục hồi bản sao lưu giữ đúng giờ demo (T2)`.

### Task 3: Chạy thử toàn bộ kịch bản trên máy

**Files:**
- Create: `docs/demo/chay-thu-lat-31.md` (bảng kết quả: bước, số thật, thời gian thật, đạt / đã sửa gì)

- [ ] **Step 1: Dựng hệ thống riêng**: `docker run -d --name cs-lat31-pg -p 5433:5432 -e POSTGRES_DB=campusstay_fpt -e POSTGRES_USER=campusstay -e POSTGRES_PASSWORD=campusstay postgres:16-alpine` và `docker run -d --name cs-lat31-mail -p 1026:1025 -p 8026:8025 axllent/mailpit`. Backend profile `demo` trỏ vào 5433 và SMTP 1026 (ghi đè `spring.datasource.url`, `spring.mail.port` bằng tham số dòng lệnh, cùng tài khoản quản lý như `scripts/demo-reset.ps1` in ra). Cổng backend 8080 và frontend 5173 nếu trống; nếu bận thì đổi và chỉnh proxy bằng biến môi trường, không sửa file cấu hình trong repo. Kiểm thanh giờ demo ghi 03/11/2026 08:0x.
- [ ] **Step 2: Kế hoạch OTP**: quản lý dùng trình duyệt trong app; sinh viên dùng trình duyệt thứ hai (Playwright) để không phải đăng xuất quản lý. Mỗi sinh viên xin mã đúng một lần: A (bước 2), D (bước 2b), B (bước 3). C làm bước 10 theo cách (b), không cần đăng nhập. Đổi sinh viên trong trình duyệt thứ hai bằng đăng xuất rồi đăng nhập người tiếp theo; không quay lại người cũ.
- [ ] **Step 3: Đi từng bước 1 → 12 đúng như kịch bản**, bấm đúng chỗ kịch bản ghi, đo thời gian từng bước, ghi số thật vào `chay-thu-lat-31.md`. Đánh dấu "diễn tập VPS" cho phần làm bằng app (bước 2, 3 bằng app; bước 10 cách a). Bước 12 chạy hai file SQL vào container `cs-lat31-pg`.
- [ ] **Step 4: Với mỗi chỗ lệch**: tìm nguyên nhân trước (đọc code, dữ liệu mẫu). Kịch bản viết sai → ghi để sửa ở Task 4. Hệ thống sai → Task 3a.
- [ ] **Step 5: Chạy thử lệnh mốc trên hệ thống này**: dừng backend, chỉnh `offset_seconds` thêm 1 ngày (mô phỏng đặt lại hôm trước), chạy `dat-moc-gio-demo.sql` bằng psql trong container, bật backend → thanh giờ demo về 03/11 08:0x. Ghi vào bảng.
- [ ] **Step 6: Commit** bảng kết quả.

### Task 3a (chỉ khi có): Lỗi hệ thống tìm thấy khi chạy thử

Mỗi lỗi: test hỏng tái hiện → sửa gốc → test đạt → thêm một dòng vào `docs/nghiep-vu/xep-loai-ton-dong.md` (số mới tiếp sau mục 83, theo đúng các cột của bảng và cập nhật câu đếm ở đầu file) → commit riêng `fix(lat-31): …`. Không đổi tên/xóa trường API.

### Task 4: Sửa kịch bản và tài liệu

**Files:**
- Modify: `docs/demo/kich-ban-demo.md`
- Create: `docs/demo/dien-tap-vps.md`
- Modify: `docs/TRIEN-KHAI.md` (mục 3 và 4)
- Modify: `docs/nghiep-vu/xep-loai-ton-dong.md` (dòng T2, 32: đã xử lý ở lát 31; C1: chờ diễn tập)

- [ ] **Step 1: Sửa mọi chỗ lệch** từ Task 3 trong bảng các bước, giữ nguyên định dạng bảng.
- [ ] **Step 2: Bước 5**: thêm vào cột "Bấm gì" sau "bấm vào một phòng xem điểm hợp nhau" một chỗ ghi rõ: "**[Phần AI, lát 32 điền]**: chỗ bấm Giải thích và câu khán giả cần thấy". Không đổi số.
- [ ] **Step 3: Mục Chuẩn bị**: thêm cách dùng `deploy/demo-mark.sh` khi đặt lại từ hôm trước; nêu tài khoản theo vai trò, app 1.3.0. **Dự phòng**, **Câu hỏi phản biện**, **Hạn chế đã biết**: rà theo phiên bản 3 (điểm uy tín, điện nước theo kỳ, không thu cọc, tài khoản theo vai trò, app 1.3.0); bỏ dòng hạn chế "Đặt lại demo nên làm ngay trước buổi demo" và thay bằng cách dùng lệnh mốc; thêm câu hỏi "Đặt lại demo từ hôm trước thì giờ có trôi?" → test `DemoMarkSqlIT`.
- [ ] **Step 4: Tổng thời gian** theo số đo thật ở Task 3, ≤ 20 phút; sửa tiêu đề "~18,5 phút" cho khớp.
- [ ] **Step 5: `dien-tap-vps.md`** (dòng C1): danh sách việc, mỗi việc ghi ai làm (người điều phối / BA), chuẩn bị gì, đạt khi nào: cài app 1.3.0 trên điện thoại thật; bước 2 và 3 bằng app; tự nhận phòng bằng app; khiếu nại bằng app; OTP qua email thật hoặc cách lấy mã trên VPS (đọc theo `TRIEN-KHAI.md`, ghi đúng lệnh có trong đó); chạy `demo-mark.sh` trước buổi diễn tập; ghi kết quả vào dòng C1.
- [ ] **Step 6: `TRIEN-KHAI.md`**: mục 4 thêm `deploy/demo-mark.sh [--moc "…"]` (khi nào dùng, khi nào phải dùng `demo-reset` thay); mục 3 thêm một câu: phục hồi giữ đúng giờ demo lúc sao lưu.
- [ ] **Step 7: Commit** `docs(lat-31): kịch bản demo khớp hệ thống, danh sách diễn tập VPS`.

### Task 5: Kiểm và mở PR

- [ ] **Step 1: Review** bằng một subagent mới chưa tham gia viết: đọc `kich-ban-demo.md` và `dien-tap-vps.md` trong vai người trình bày lần đầu; tìm bước mơ hồ, thiếu chỗ bấm, thiếu điều kiện trước. Thêm review code Task 1–2. Sửa những điểm đúng, ghi những điểm không sửa kèm lý do.
- [ ] **Step 2: Chạy đủ test**: `backend: ./mvnw verify`; `frontend: npm test`, `npm run lint`, `npm run build`; `app: flutter test`; `deploy/test/*.sh`. Tất cả đạt.
- [ ] **Step 3: Dọn** container `cs-lat31-pg`, `cs-lat31-mail` và tiến trình đã bật.
- [ ] **Step 4: Mở PR vào `main`**, thân PR có bảng chạy thử (hoặc liên kết tới `chay-thu-lat-31.md`), lỗi đã sửa, việc còn lại cho diễn tập VPS. Không merge.
