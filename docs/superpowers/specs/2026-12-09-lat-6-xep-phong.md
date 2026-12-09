# Lát 6 — Xếp phòng: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), các mục 6.6, 9.1 và 12 (lát 6)
- Lát trước: [lát 2](2026-12-09-lat-2-sinh-vien-otp.md) (khảo sát), [lát 3](2026-12-09-lat-3-dang-ky-phong.md) (đơn, nhóm), [lát 4](2026-12-09-lat-4-thanh-toan-vietqr.md) (đã trả tiền), [lát 5](2026-12-09-lat-5-demo-clock-tac-vu.md). Tất cả đã merge.
- Trạng thái: BA đã duyệt (2026-12-09), bàn giao để code

## 1. Mục đích

Sau khi sinh viên trả tiền, quản lý xếp mỗi người vào **một giường cụ thể**. Quy trình gồm ba bước:

1. **Xem trước.** Hệ thống chạy thuật toán trong bộ nhớ và chưa ghi gì vào dữ liệu thật. Kết quả kèm báo cáo và giải thích lý do ghép từng người.
2. **Xác nhận.** Quản lý xác nhận, hệ thống tạo booking. Nếu dữ liệu đã thay đổi kể từ lúc xem trước thì hệ thống từ chối và yêu cầu chạy lại.
3. **Thông báo.** Sinh viên thấy phòng, giường và bạn cùng phòng của mình, đồng thời nhận email.

Đây là phần "trí tuệ" của đồ án. Kết quả xếp phải **giải thích được**: vì sao A ở cùng B, điểm tương thích là bao nhiêu, từ những yếu tố nào.

**Xong khi** đi được trọn luồng sau trên giao diện (profile demo):
- Quản lý bấm "Xem trước xếp phòng", thấy báo cáo (tỷ lệ lấp đầy, điểm trung bình, ngoại lệ) và mở xem được từng phòng.
- Quản lý xác nhận. Sinh viên đăng nhập thấy "Phòng của tôi" kèm bạn cùng phòng, và có email trong Mailpit.
- Một ngoại lệ (nhóm quá lớn so với mọi phòng còn chỗ) được quản lý xếp tay hoặc chạy lại với tùy chọn tách nhóm.

Ngoài ra, mọi quy tắc ở mục 9 đều phải có test.

## 2. Phạm vi

**Có:**
- Thuật toán xếp phòng dạng **hàm thuần** (không cần DB), có test đơn vị.
- Lưu bản xem trước và báo cáo.
- Xác nhận an toàn, có kiểm tra dữ liệu đã đổi.
- Xếp tay cho ngoại lệ.
- Email báo kết quả.
- Trang "Phòng của tôi" cho sinh viên.

**Không:**
- Sửa tay trong bản xem trước. Muốn chỉnh sau khi xác nhận thì dùng đổi phòng ở lát 7 (theo thiết kế tổng thể mục 9.1).
- Check-in (lát 7).
- AI/ML. Điểm tương thích là công thức tường minh.

## 3. Đầu vào của một lần xếp

Mỗi lần xếp chạy cho **một kỳ**. Có thể lọc thêm theo loại phòng và/hoặc giới tính. Kỳ phải đang `OPEN` hoặc `ACTIVE`.

**Đợt gia hạn phải đã đóng (BA chốt trên PR #6).** Nếu giờ hệ thống còn trước `renewal_close_at` của kỳ thì tạo bản xem trước
và xác nhận đều bị từ chối: 422 `RENEWAL_WINDOW_OPEN`, "Chưa thể xếp phòng: đợt gia hạn chưa đóng (đóng lúc …)". Lúc xác nhận
điều kiện này được kiểm tra lại sau khi khóa bản. Xếp tay (`/admin/applications/{id}/assign`) vẫn được phép: đó là thao tác có
chủ đích của quản lý trên một giường trống cụ thể. Kỳ không đặt `renewal_close_at` thì không bị chặn.

Dữ liệu được chia thành **cụm** theo (loại phòng × giới tính). Mỗi cụm xếp độc lập.

- **Sinh viên cần xếp:**
  - các đơn `PAID_WAITING_ALLOCATION` của kỳ, gồm đơn `NEW` và đơn `RENEWAL` có giường cũ hỏng lúc thanh toán (lát 4);
  - giới tính lấy theo đơn (lát 3);
  - lấy kèm `paid_at`, khóa, ngành, câu trả lời khảo sát và nhóm.
- **Giường trống:** mỗi giường phải thỏa đủ các điều kiện sau:
  - giường `ACTIVE`, nằm trong phòng `ACTIVE` thuộc tòa đang hoạt động;
  - phòng đúng loại và đúng giới tính của cụm;
  - không có booking `ASSIGNED`/`CHECKED_IN` trong kỳ;
  - không bị một đơn gia hạn đang hoạt động giữ (`PENDING_PAYMENT` còn hạn, `PAID_WAITING_ALLOCATION` có `renewal_bed_space_id`, `ALLOCATED`).
- **Người đã ở trong phòng:** sinh viên có booking `ASSIGNED`/`CHECKED_IN` trong kỳ ở các phòng đó, gồm người gia hạn và người được xếp ở lần trước. Họ dùng để tính điểm khi lấp phòng.
- **Nhóm:** chỉ gồm các thành viên đã trả tiền và đang chờ xếp. Thành viên chưa trả, hết hạn hoặc đã hủy thì không tính (thiết kế tổng thể mục 6.6). Nhóm chỉ còn 1 người đã trả thì xếp người đó như **sinh viên lẻ**.

## 4. Thuật toán (thiết kế tổng thể mục 9.1, chi tiết hóa)

Thuật toán là hàm thuần `Allocator.allocate(ClusterInput, Options) → ClusterResult`. **Cùng đầu vào phải luôn cho cùng kết quả:** mọi trường hợp hòa đều phá theo `paid_at` rồi theo `student_id`. Thứ tự phòng là tòa → tầng → số phòng; thứ tự giường là theo nhãn.

**Điểm tương thích `S(u,v)` (0–100):** dùng đúng công thức ở thiết kế tổng thể mục 9.1 (lifestyle có trọng số theo câu hỏi, trọng số `MATCH_WEIGHT_*` lấy từ Cấu hình). Điểm của một sinh viên với một phòng là **trung bình** `S` với những người đang ở trong phòng đó.

**Bước 1 — Nhóm.**
- Xếp nhóm từ lớn đến nhỏ. Hai nhóm cùng cỡ thì nhóm có thành viên trả tiền sớm nhất được xếp trước.
- Mỗi nhóm cỡ N được đặt vào phòng có số giường trống ≥ N và **dư ít nhất** (best-fit). Nếu dư bằng nhau thì ưu tiên phòng trống hoàn toàn, sau đó theo thứ tự phòng.
- Nếu không có phòng nào đủ chỗ:
  - mặc định → ngoại lệ `GROUP_TOO_LARGE`, **không tách nhóm**;
  - nếu quản lý bật tùy chọn `splitOversizedGroups` → tách nhóm thành các phần lớn nhất vừa phòng (best-fit lặp lại), đánh dấu "nhóm bị tách" trong báo cáo.

**Bước 2 — Lấp phòng đang có người.** Duyệt các phòng còn chỗ và đã có ít nhất một người (người ở sẵn hoặc nhóm vừa xếp), theo thứ tự phòng. Với mỗi giường trống, chọn sinh viên lẻ có điểm trung bình với phòng **cao nhất**.

**Bước 3 — Phòng trống.**
- Duyệt các phòng trống hoàn toàn theo thứ tự phòng.
- **Hạt giống** của phòng là sinh viên lẻ **trả tiền sớm nhất** còn lại.
- Lấp K−1 chỗ còn lại lần lượt bằng người có điểm trung bình cao nhất với những người đã có trong phòng.
- Lấp đầy một phòng rồi mới sang phòng tiếp theo, để giảm số phòng lẻ người.

**Bước 4 — Hết giường.** Sinh viên còn lại → ngoại lệ `NO_BED`. Bình thường không xảy ra, vì quy tắc suất ở lát 3 bảo đảm đủ giường. Chỉ xảy ra khi giường bị khóa sau lúc trả tiền.

**Hiệu năng:** O(N²) mỗi cụm. Phải chạy dưới 2 giây với 2.000 sinh viên trong một cụm.

## 5. Bản xem trước & xác nhận

**Bảng `allocation_batches`:**
- Cột: `id, term_id, room_type_id null, gender null, options JSONB, status PREVIEW|COMMITTED|DISCARDED|STALE, snapshot_hash, result JSONB, created_by, created_at, committed_by, committed_at`.
- `result` chứa với mỗi cụm:
  - danh sách xếp `{applicationId, studentId, bedSpaceId, roomId, score, reasons}`;
  - danh sách ngoại lệ `{applicationId, code, message}`;
  - báo cáo.

**Ảnh chụp dữ liệu (`snapshot_hash`):**
- Là hash SHA-256 của đầu vào đã sắp xếp: id, trạng thái và `updated_at` của các đơn; id các giường trống; id các booking đang có trong cụm; trọng số `MATCH_WEIGHT_*`; câu hỏi khảo sát đang active kèm trọng số.
- Câu trả lời khảo sát **không** tính vào hash. Sinh viên sửa khảo sát sau khi xem trước không làm bản xem trước mất hiệu lực, và kết quả vẫn hợp lệ.

**Mỗi kỳ chỉ có một bản xem trước còn hiệu lực:** tạo bản mới thì các bản `PREVIEW` cũ cùng kỳ chuyển sang `DISCARDED`.

**Xác nhận** (`POST /admin/allocation-batches/{id}/commit`) chạy trong **một transaction**:
1. Lấy advisory lock suất (lát 3) cho mọi cụm trong bản, theo thứ tự tăng dần của khóa để tránh deadlock.
2. Tính lại `snapshot_hash`. Nếu khác → đổi bản sang `STALE` và trả 409 `STALE_PREVIEW`: "Dữ liệu đã thay đổi kể từ lúc xem trước, hãy chạy lại".
3. Tạo booking `ASSIGNED` cho từng dòng xếp và chuyển đơn sang `ALLOCATED`.
4. Đổi bản sang `COMMITTED`.

Nếu vi phạm ràng buộc unique của booking (chốt chặn cuối) → rollback toàn bộ và trả 409 `STALE_PREVIEW`.

**Sau khi commit thành công:**
- Gửi email "Kết quả xếp phòng" cho từng sinh viên: tòa, phòng, giường và họ tên các bạn cùng phòng.
- Việc gửi chạy **sau commit**. Lỗi gửi mail chỉ ghi log, không rollback.
- Ngoại lệ vẫn ở trạng thái `PAID_WAITING_ALLOCATION`.

**Xếp tay** (`POST /admin/applications/{id}/assign { bedSpaceId }`):
- Dành cho đơn `PAID_WAITING_ALLOCATION`. Giường phải trống và đúng cụm (loại phòng, giới tính).
- Lấy cùng khóa suất, tạo booking và chuyển đơn sang `ALLOCATED`.
- Mọi bản `PREVIEW` của kỳ chuyển sang `STALE`.
- Gửi cùng email như khi commit.

## 6. Báo cáo & giải thích

**Báo cáo mỗi cụm:**

| Chỉ số | Định nghĩa |
|---|---|
| Giường trống trước khi xếp | số giường trống ban đầu |
| Sinh viên cần xếp | |
| Đã xếp | |
| Tỷ lệ lấp đầy | (giường đã có người sau xếp) / (tổng giường hoạt động của cụm) |
| Điểm tương thích trung bình | trung bình `S` của mọi **cặp** trong mỗi phòng có ≥ 2 người sau xếp |
| Phòng còn lẻ chỗ | số phòng còn giường trống nhưng không trống hoàn toàn |
| Nhóm giữ nguyên / bị tách / ngoại lệ | |
| Ngoại lệ | danh sách kèm mã và lý do |

**Giải thích từng sinh viên** (`reasons`):
- Lý do được xếp: "xếp theo nhóm ABC123", "lấp phòng đang có người, điểm 82 với phòng", hoặc "hạt giống phòng trống (trả tiền sớm nhất)".
- Điểm với từng bạn cùng phòng, tách thành phần lifestyle, cùng khóa và cùng ngành.
- Giao diện hiện phần giải thích này khi quản lý mở chi tiết một phòng trong bản xem trước.

## 7. API & giao diện

### 7.1 API

| Method | Đường dẫn | Ai gọi |
|---|---|---|
| POST | `/admin/terms/{id}/allocation-batches` `{ roomTypeId?, gender?, splitOversizedGroups? }` → tạo bản xem trước | `DORM_MANAGER` |
| GET | `/admin/terms/{id}/allocation-batches` · `/admin/allocation-batches/{id}` | nhân viên |
| POST | `/admin/allocation-batches/{id}/commit` · `/discard` | `DORM_MANAGER` |
| POST | `/admin/applications/{id}/assign` `{ bedSpaceId }` | `DORM_MANAGER` |
| GET | `/admin/applications/{id}/assignable-beds` | `DORM_MANAGER` |
| GET | `/me/room?termId=` | STUDENT |

`/me/room` trả về tòa, phòng, giường và bạn cùng phòng (họ tên, MSSV, khóa, ngành). **Không** trả câu trả lời khảo sát hay điểm tương thích.

### 7.2 Giao diện

**Nhân viên — tab "Xếp phòng" trong chi tiết kỳ:**
- Thanh trên cùng: bộ lọc loại phòng và giới tính, công tắc "Cho phép tách nhóm quá lớn", nút **Xem trước**.
- **Thẻ tổng hợp mỗi cụm:** tỷ lệ lấp đầy, điểm trung bình, số đã xếp/cần xếp, số ngoại lệ.
- **Danh sách phòng của bản xem trước:**
  - Phòng nào có người mới được tô nổi, kèm điểm trung bình của phòng.
  - Bấm vào phòng để mở ngăn bên: mỗi người hiện lý do được xếp, và có bảng điểm từng cặp.
- **Bảng ngoại lệ:** có nút **Xếp tay**, mở hộp chọn giường trống đúng cụm.
- Nút **Xác nhận xếp phòng**, kèm hộp xác nhận ghi số booking sẽ tạo. Nếu bị lỗi `STALE_PREVIEW` thì hiện thông báo và nút "Chạy lại".
- **Lịch sử các bản:** trạng thái, người tạo, thời gian.

**Sinh viên — trang "Phòng của tôi":**
- Tòa, phòng, giường.
- Thẻ các bạn cùng phòng.
- Đơn đang `PAID_WAITING_ALLOCATION` thì hiện "Đang chờ xếp phòng".

## 8. Dữ liệu mẫu (profile `demo`)

Thêm vào kỳ `SPRING_2027` khoảng 40 đơn `PAID_WAITING_ALLOCATION`:
- chia nam và nữ, nhiều loại phòng;
- có 3 nhóm (cỡ 2, 3 và 4);
- có 1 nhóm cỡ 7 để tạo ngoại lệ, vì loại phòng lớn nhất trong demo có 8 giường nên phải khóa bớt giường cho phù hợp;
- khoảng 2/3 sinh viên đã làm khảo sát;
- mỗi đơn có hóa đơn `PAID` và cọc `HELD` tương ứng.

Ghi chú rõ: **dữ liệu giả lập**.

## 9. Test bắt buộc

**Test đơn vị — thuật toán thuần, không DB:**
1. **Điểm tương thích:**
   - trả lời giống hệt → lifestyle = 100; trái ngược hoàn toàn (1 với 5 mọi câu) → 0; một người chưa làm khảo sát → 50;
   - trọng số câu và `MATCH_WEIGHT_*` được áp đúng (kiểm tra bằng ví dụ tính tay);
   - câu bị vô hiệu hóa bị bỏ qua.
2. **Giữ nhóm:** không nhóm nào bị tách khi tùy chọn tắt. Nhóm không vừa phòng nào → `GROUP_TOO_LARGE`. Khi bật tùy chọn → nhóm được tách thành các phần vừa phòng.
3. **Best-fit:** nhóm 3 người, có phòng trống 4 chỗ và phòng 6 giường còn trống 3 → nhóm vào phòng còn 3.
4. **Không vượt sức chứa, đúng cụm:** chạy với dữ liệu ngẫu nhiên có seed cố định, 1.000 lần. Không phòng nào vượt số giường, không ai bị xếp sai loại phòng hay sai giới tính, không ai bị xếp hai lần.
5. **Lấp phòng đang có người:** chọn đúng người có điểm trung bình cao nhất.
6. **Phòng trống:** hạt giống là người trả tiền sớm nhất.
7. **Ổn định:** chạy 2 lần cùng đầu vào → cùng kết quả. Hoán vị thứ tự đầu vào → cùng kết quả.
8. **Hiệu năng:** 2.000 sinh viên, 500 phòng 4 giường → dưới 2 giây.

**Test tích hợp — PostgreSQL thật:**

9. **Xem trước không ghi dữ liệu nghiệp vụ:** không tạo booking, không đổi đơn. Chỉ ghi `allocation_batches`.
10. **Xác nhận:** tạo booking `ASSIGNED`, đơn thành `ALLOCATED`, bản thành `COMMITTED`. Email gửi đủ cho mỗi sinh viên (dùng mail giả).
11. **Bản xem trước cũ:** sau xem trước, có thêm một đơn được trả tiền, hoặc một giường chuyển sang bảo trì → xác nhận trả 409 `STALE_PREVIEW`, không tạo booking nào, bản thành `STALE`. Riêng sinh viên sửa khảo sát thì **không** làm bản cũ.
12. **Xác nhận song song:** hai lần xác nhận cùng một bản cùng lúc → chỉ một lần thành công, không tạo booking trùng, không lỗi 500.
13. **Tạo bản mới:** các bản `PREVIEW` cũ thành `DISCARDED`. Xác nhận một bản `DISCARDED` → 409.
14. **Đầu vào đúng:**
    - giường đang bị đơn gia hạn giữ và giường đã có booking không được đưa vào xếp;
    - người đã ở sẵn được tính khi lấp phòng;
    - thành viên nhóm chưa trả tiền không được xếp;
    - đơn gia hạn có giường cũ hỏng được xếp như sinh viên lẻ.
15. **Xếp tay:**
    - đúng cụm → tạo booking và các bản xem trước thành `STALE`;
    - giường sai giới tính hoặc đã có người → 422 / 409.
16. **Phân quyền:**
    - `DORM_STAFF` tạo bản xem trước → 403;
    - sinh viên chỉ thấy phòng của mình;
    - `/me/room` không trả câu trả lời khảo sát.
17. **Kỳ sai trạng thái:** kỳ `DRAFT` hoặc `CLOSED` → 422 `TERM_NOT_ALLOCATABLE`.

## 10. Quyết định senior (BA kiểm tra)

1. Không sửa tay trong bản xem trước. Ngoại lệ được xếp tay từng người. Chỉnh sửa sau khi xác nhận dùng đổi phòng ở lát 7.
2. Mặc định không tách nhóm. Quản lý có thể bật tùy chọn tách cho một lần chạy.
3. Xác nhận xếp phòng đồng thời là công bố cho sinh viên, có kèm email. Không có bước "công bố" riêng.
4. Sinh viên sửa khảo sát sau khi xem trước không làm bản xem trước mất hiệu lực. Khảo sát không bị khóa.
5. Bạn cùng phòng thấy họ tên, MSSV, khóa và ngành của nhau. Không thấy câu trả lời khảo sát hay điểm.
6. Đơn gia hạn có giường cũ hỏng được xếp như sinh viên lẻ, không ưu tiên riêng.
7. Phòng trống được lấp đầy theo thứ tự tòa, tầng, số phòng, để dồn người vào ít phòng hơn.
