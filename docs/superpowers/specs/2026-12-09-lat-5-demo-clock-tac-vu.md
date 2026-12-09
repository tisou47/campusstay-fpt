# Lát 5 — Đồng hồ demo & tác vụ theo ngày: Đặc tả

- Ngày: 2026-12-09
- Thiết kế tổng thể: [2026-12-09-campusstay-fpt-design.md](2026-12-09-campusstay-fpt-design.md), mục 10.3 và mục 12 (lát 5)
- Lát trước: [lát 3](2026-12-09-lat-3-dang-ky-phong.md), [lát 4](2026-12-09-lat-4-thanh-toan-vietqr.md) (đã merge)
- Trạng thái: BA đã duyệt (2026-12-09), bàn giao để code

## 1. Mục đích

Hai việc:

1. **Tác vụ tự chạy.** Đơn quá hạn giữ chỗ tự chuyển sang `EXPIRED`, hóa đơn của đơn đó tự hủy và suất được trả lại. Kỳ học tự chuyển `OPEN → ACTIVE → CLOSED` theo ngày.
2. **Tua thời gian khi demo.** Chỉ có ở profile `demo`. Buổi bảo vệ đi được trọn một kỳ trong 15 phút mà không phải chờ thật 24 giờ hay vài tháng.

**Xong khi** chạy được kịch bản sau trên giao diện, với profile demo:
- Sinh viên giữ chỗ nhưng không trả tiền.
- Quản lý bấm **"+1 ngày"**. Thanh công cụ báo: "1 đơn hết hạn, 1 hóa đơn bị hủy". Bảng suất tăng lại 1.
- Quản lý bấm **"+30 ngày"** qua ngày bắt đầu kỳ. Kỳ tự chuyển sang `ACTIVE`.
- Sau khi tua, nhân viên và sinh viên vẫn đăng nhập bình thường.

Ngoài ra, mọi quy tắc ở mục 7 phải có test.

## 2. Phạm vi

**Có:**
- Đồng hồ nghiệp vụ tua được. Độ lệch lưu trong DB nên khởi động lại không mất.
- Bộ chạy tác vụ: bám theo từng ngày, không bỏ sót ngày nào, chạy lại cũng không gây tác dụng kép.
- Tác vụ hết hạn giữ chỗ và tác vụ chuyển trạng thái kỳ.
- Thanh công cụ tua thời gian.
- Rà toàn bộ chỗ nào trong code đang lấy giờ thật thay vì đồng hồ nghiệp vụ.
- Sửa 2 lỗi nhỏ còn để lại từ lát 3 (xem mục 6).

**Không:**
- Tác vụ no-show: cần check-in, nên làm ở lát 7.
- Nhắc thanh toán qua email.
- Lùi thời gian.

## 3. Đồng hồ nghiệp vụ

- **Bean `Clock`** trở thành `BusinessClock`. Đây là một `Clock` có độ lệch (`offset`) đọc lúc chạy. Bean vẫn là `Clock`, nên code các lát trước **không phải sửa**.
  - Profile thường: độ lệch luôn bằng 0. Tua thời gian bị khóa.
  - Profile `demo`: độ lệch lưu ở bảng `demo_clock (id = 1, offset_seconds BIGINT, updated_at, updated_by)`. Lúc khởi động, đồng hồ đọc độ lệch từ bảng này. Khi tua, đồng hồ cập nhật bảng và giá trị trong bộ nhớ trong cùng một thao tác.
- **Chỉ tua tới.** Không cho lùi, vì lùi sẽ làm các tác vụ đã chạy và dữ liệu đã sinh thành vô nghĩa.
  - Muốn diễn lại demo từ đầu thì dựng lại DB: `docker compose down -v` rồi chạy lại. README ghi cách này.
  - **[Đề xuất]** Không có nút "về giờ thật".
- **Vẫn dùng giờ thật** (thiết kế tổng thể mục 10.3): hạn JWT, hạn OTP, giới hạn tần suất. Lý do: tua thời gian không được làm người dùng bị đăng xuất, cũng không được làm mã OTP đang dùng hết hạn.
- **Rà soát chỗ lấy giờ thật.** Mọi giờ nghiệp vụ phải lấy từ `Clock`. Đã tìm thấy các chỗ cần sửa:
  - `now()` trong SQL ở `RegistrationService`, `GroupService`, `InvoiceService` (cột `settled_at`) và `TermPriceService`;
  - `Instant.now()` ở `SepayAdapter`.

  Cột `updated_at` chỉ để kỹ thuật thì vẫn được giữ `now()`. Nhưng mọi cột mang **ý nghĩa nghiệp vụ** phải lấy từ `Clock`: `settled_at`, `paid_at`, `expired_at`, và các trường tương tự.
  - Thêm một test canh gác. Test quét mã nguồn `src/main` và báo lỗi khi thấy `Instant.now()`, `LocalDate.now()`, `LocalDateTime.now()`, `OffsetDateTime.now()` hoặc `ZonedDateTime.now()` không truyền `clock`.
  - Chỉ bỏ qua các file trong danh sách cho phép (`JwtService`, OTP, rate-limit), mỗi file có ghi lý do.

## 4. Bộ chạy tác vụ (`jobs/`)

**Lịch chạy:**
- `@Scheduled` mỗi 60 giây gọi `JobRunner.tick()`.
- Thao tác tua thời gian cũng gọi `tick()` **ngay sau khi tua**, chạy đồng bộ, rồi trả báo cáo về.

**Chống chạy chồng:**
- `tick()` lấy `pg_try_advisory_lock` với khóa riêng cho bộ chạy. Nếu khóa đang bị giữ thì bỏ qua lượt đó.
- Riêng khi tua thời gian thì **chờ** lấy được khóa, để báo cáo luôn đầy đủ.

**Hai loại tác vụ:**

| Loại | Chạy | Ví dụ |
|---|---|---|
| Tác vụ theo thời điểm | mỗi `tick`, so với `clock.instant()` | hết hạn giữ chỗ |
| Tác vụ theo ngày | **từng ngày một**, từ ngày sau "đã chạy tới" đến hôm nay theo `clock`, ngày nào cũng một transaction riêng | chuyển trạng thái kỳ |

**Ghi nhớ tiến độ:**
- Bảng `job_runs (job_name PK, last_run_date DATE, last_run_at, last_result JSONB)`.
- Tác vụ chưa có dòng nào thì bắt đầu từ **hôm nay**. Không chạy bù quá khứ.
- Một ngày xong thì `last_run_date` được cập nhật **trong cùng transaction** với việc của ngày đó. Nếu lỗi giữa chừng, ngày đó sẽ được chạy lại trọn vẹn ở lượt sau.

**Không gây tác dụng kép:**
- Mỗi tác vụ chỉ đổi những bản ghi đang ở trạng thái nguồn. Ví dụ: chỉ đổi đơn đang `PENDING_PAYMENT` đã quá hạn.
- Vì vậy chạy lại cùng một ngày không đổi gì thêm.

**Tua nhiều ngày:**
- Ví dụ tua +30 ngày. Tác vụ theo ngày chạy lần lượt 30 lần, theo đúng thứ tự ngày.
- Tác vụ hết hạn giữ chỗ chạy 1 lần với thời điểm mới. Mọi đơn đã quá hạn đều hết hạn cùng lúc, kết quả vẫn đúng.

**Báo cáo của mỗi `tick`:** `{ from, to, items: [{ job, date?, summary: "3 đơn hết hạn" }] }`. Ghi vào log, và trả về cho thao tác tua thời gian.

## 5. Các tác vụ

### 5.1 Hết hạn giữ chỗ (theo thời điểm)

Áp dụng cho mọi đơn `PENDING_PAYMENT` có `hold_expires_at ≤ now`. Mỗi đơn xử lý trong transaction riêng. Một đơn lỗi thì ghi log và bỏ qua, không làm hỏng cả lượt.

Với mỗi đơn:
- Đơn chuyển sang `EXPIRED` và ghi `expired_at`. Điều kiện cập nhật chặn trạng thái: `WHERE status = 'PENDING_PAYMENT'`.
- Hóa đơn của đơn:
  - đang `UNPAID` thì chuyển sang `CANCELLED`;
  - đang `PARTIALLY_PAID` thì chuyển sang `CANCELLED`, và **các khoản đã trả vào "Cần hoàn"**. Lát 4 đã có logic này ở luồng đăng ký lại. Lát này **tái dùng**, không viết lại.
- Sinh viên rời nhóm. Logic này dùng chung với lát 3.

**Chạy song song với webhook:** tác vụ và webhook có thể đụng cùng một hóa đơn cùng lúc.
- Tác vụ khóa hóa đơn bằng `SELECT … FOR UPDATE`, **theo đúng thứ tự khóa của lát 4**, để không gây deadlock.
- Nếu tiền về ngay trước khi tác vụ chạy, hóa đơn đã `PAID` và đơn đã đổi trạng thái, nên tác vụ không làm gì.
- Nếu tiền về ngay sau, luồng trả trễ của lát 4 xử lý.

### 5.2 Chuyển trạng thái kỳ (theo ngày, với ngày `d`)

- `OPEN → ACTIVE` khi `d ≥ start_date`.
- `ACTIVE → CLOSED` khi `d > end_date`.
- `DRAFT → OPEN` **không tự động**. Quản lý tự bấm, như lát 1.
  - **[Đề xuất]** Lý do: mở kỳ có điều kiện (phải đủ giá), và là quyết định có chủ ý của quản lý.
  - Nếu tới `renewal_open_at` mà kỳ vẫn `DRAFT`, báo cáo ghi một **cảnh báo**: "Kỳ Spring2027 đã tới ngày mở gia hạn nhưng chưa mở".
- Khi kỳ chuyển sang `ACTIVE` mà còn đơn `PAID_WAITING_ALLOCATION`, báo cáo ghi cảnh báo: "còn N đơn đã trả tiền chưa được xếp phòng". Xếp phòng làm ở lát 6.
- Khi kỳ chuyển sang `CLOSED`, booking giữ nguyên trạng thái. Check-out làm ở lát 7.
- Trạng thái chỉ đi tới, đúng quy tắc của lát 1.
  - Tua +200 ngày từ lúc kỳ còn `OPEN`: ngày đi qua `start_date` thì kỳ thành `ACTIVE`, ngày đi qua `end_date` thì kỳ thành `CLOSED`, đúng thứ tự.
  - Dùng chung hàm chuyển trạng thái với API của lát 1, nhưng bỏ qua kiểm tra quyền.

## 6. Thanh công cụ tua thời gian & sửa lỗi nhỏ lát 3

### 6.1 API (chỉ có ở profile `demo`)

Ở profile khác, các endpoint này không tồn tại (404).

| Method | Đường dẫn | Ai gọi | Ghi chú |
|---|---|---|---|
| GET | `/api/v1/clock` | mọi người đã đăng nhập, **ở mọi profile** | `{ now, zone, demo: bool, offsetSeconds }` |
| POST | `/api/v1/demo/clock/advance` | `DORM_MANAGER`, `SUPER_ADMIN` | Body `{ hours?, days? }`, cả hai ≥ 0 và tổng > 0. Tối đa 400 ngày mỗi lần. Trả báo cáo `tick`. |
| POST | `/api/v1/demo/jobs/run` | `DORM_MANAGER`, `SUPER_ADMIN` | Chạy `tick` ngay mà không tua, để demo khi không muốn chờ 60 giây |

### 6.2 Giao diện

**Nhân viên:**
- Ở đầu trang, chỉ khi `demo = true`, có thanh màu cam ghi "Giờ demo: 09/12/2026 14:30 (lệch +3 ngày)".
- Thanh có các nút **+1 giờ**, **+1 ngày**, **+7 ngày**, **Tùy chọn…** và **Chạy tác vụ**.
- Sau mỗi lần bấm, hiện hộp thông báo tóm tắt báo cáo, rồi **làm mới toàn bộ dữ liệu đang hiển thị** (invalidate toàn bộ cache TanStack Query).

**Sinh viên:**
- Hiện cùng thanh đó nhưng chỉ đọc, không có nút.
- Mỗi lần hỏi lại trạng thái đơn hoặc hóa đơn, trang cũng lấy giờ mới, nên đồng hồ đếm ngược tự đúng sau khi tua.

**Đồng hồ đếm ngược ở giao diện:** đã dùng giờ máy chủ từ lát 3. Hai yêu cầu thêm:
- giờ máy chủ đó phải lấy từ `Clock`;
- khi đếm về 0, trang **tự tải lại** đơn. Đây là lỗi nhỏ còn để lại từ lát 3.

### 6.3 Sửa lỗi nhỏ còn lại từ lát 3
- Khi trưởng nhóm rời nhóm, quyền trưởng nhóm có thể bị chuyển cho một thành viên đã quá hạn giữ chỗ. Sửa thành: chỉ chuyển cho thành viên có đơn **đang hoạt động và còn hạn**. Không còn ai như vậy thì xóa nhóm.
- Đơn đã quá hạn nhưng chưa được đổi trạng thái hiện vẫn hủy được qua API. Sửa thành: trả 409 `HOLD_EXPIRED` và để tác vụ chuyển đơn sang `EXPIRED`.

## 7. Test bắt buộc

1. **Hết hạn giữ chỗ:**
   - Tua 25 giờ, chạy `tick`. Đơn thành `EXPIRED`, hóa đơn `UNPAID` thành `CANCELLED`, suất tăng lại đúng 1, sinh viên rời nhóm.
   - Quyền trưởng nhóm chuyển cho thành viên còn hạn, **không** chuyển cho thành viên đã quá hạn.
2. **Đơn đã trả một phần rồi hết hạn:** hóa đơn `CANCELLED`, `refund_due` bằng số đã trả.
3. **Tiền về sau khi tác vụ đã chạy:** đi đúng luồng trả trễ của lát 4. Còn suất thì khôi phục đơn, hết suất thì `LATE_PAYMENT_HOLD`.
4. **Chạy song song:**
   - Tác vụ hết hạn và webhook trả đủ tiền cùng chạm một đơn cùng lúc, bằng transaction song song thật. Kết thúc phải ở một trạng thái nhất quán: hoặc `PAID`, hoặc `EXPIRED` + `LATE`. Không deadlock, không 500, không ra cả hai trạng thái.
   - Hai `tick` cùng lúc: chỉ một lượt chạy, không có hiệu ứng kép.
5. **Tác vụ theo ngày:** tua +10 ngày qua `start_date`.
   - Kỳ thành `ACTIVE`, và đúng vào ngày `start_date`. Kiểm tra qua báo cáo.
   - `last_run_date` bằng hôm nay.
   - Một bộ đếm trong test xác nhận mỗi ngày chạy đúng 1 lần.
6. **Tua dài:** từ `OPEN`, tua +200 ngày. Kỳ đi qua `ACTIVE` rồi tới `CLOSED`, đúng thứ tự.
7. **Không gây tác dụng kép:** chạy `tick` hai lần liền thì lần thứ hai không đổi dữ liệu.
8. **Lỗi giữa chừng:** tác vụ theo ngày ném lỗi ở ngày thứ 3. `last_run_date` dừng ở ngày thứ 2. Lượt sau chạy lại từ ngày thứ 3.
9. **Độ lệch đồng hồ được lưu:** tua +5 ngày, rồi tạo một `BusinessClock` mới đọc từ DB (giả lập khởi động lại). Đồng hồ mới vẫn lệch +5 ngày.
10. **Kiểm tra đầu vào khi tua:**
    - tua số âm hoặc tổng bằng 0 thì 422; quá 400 ngày thì 422;
    - không ở profile demo thì 404;
    - `DORM_STAFF` tua thì 403.
11. **Giờ thật vẫn được giữ:**
    - Tua +30 ngày. Token cấp trước đó vẫn dùng được, vì hạn token tính theo giờ thật.
    - Mã OTP vừa xin vẫn đăng nhập được sau khi tua.
12. **Test canh gác:** không có lời gọi `*.now()` thiếu `clock` trong `src/main`, trừ danh sách cho phép.
13. **Hủy đơn đã quá hạn:** gọi hủy đơn đã quá hạn nhưng chưa đổi trạng thái thì 409 `HOLD_EXPIRED`.

## 8. Quyết định senior (BA kiểm tra)

1. Chỉ cho tua tới. Muốn diễn lại demo thì dựng lại DB.
2. Kỳ không tự mở. Kỳ tự chuyển sang "đang diễn ra" và tự đóng theo ngày.
3. Hạn đăng nhập, OTP và giới hạn tần suất dùng giờ thật. Mọi việc nghiệp vụ dùng giờ demo.
4. Tác vụ chạy mỗi phút. Khi tua thì tác vụ chạy ngay để có báo cáo.
5. Tua thời gian chỉ dành cho `DORM_MANAGER` và `SUPER_ADMIN`.
