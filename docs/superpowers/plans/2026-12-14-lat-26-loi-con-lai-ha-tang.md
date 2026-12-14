# Lát 26: lỗi còn lại, hạ tầng, mốc cuối kỳ — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Xử lý 27 dòng gán lát 26 và dòng mới 83, mỗi dòng có test hoặc bước kiểm tra lại được; dữ liệu mẫu và hướng dẫn mở kỳ theo mốc cuối kỳ (lựa chọn A).

**Architecture:** Hai PR nối tiếp. PR 1 (Task 1–9) sửa nghiệp vụ ở backend và web, ba migration V23–V25. PR 2 (Task 10–14) sửa hạ tầng, CI, dữ liệu mẫu, kịch bản demo; chỉ bắt đầu khi BA đã merge PR 1. Mỗi dòng sửa đúng chỗ ghi ở cột "Hướng sửa" của bảng xếp loại, không thêm tính năng.

**Tech Stack:** Spring Boot 4, JdbcClient, Flyway, Testcontainers; React + Ant Design + Vitest; Flutter (chỉ chạy lại test); bash, nginx, Docker Compose.

**Spec:** [docs/superpowers/specs/2026-12-14-lat-26-loi-con-lai-ha-tang.md](../specs/2026-12-14-lat-26-loi-con-lai-ha-tang.md), cùng [bảng xếp loại](../../nghiep-vu/xep-loai-ton-dong.md) cột "Hướng sửa".

## Global Constraints

- App 1.2.1 không hỏng: không đổi tên, không xóa, không đổi nghĩa trường API nào app đọc. Trường mới chỉ thêm ở cuối record. Không đổi tên trạng thái (`LATE_PAYMENT_HOLD` giữ nguyên).
- Thông báo lỗi tiếng Việt, `BusinessException(status, code, message)`.
- Mọi thay đổi dữ liệu nghiệp vụ mới có một dòng nhật ký kiểm toán (`AuditService.record`).
- Không thêm thư viện, không thêm dịch vụ mới (H2 dùng SMTP sẵn có trong `.env`).
- Commit bằng `tisou47`, không dòng ghi công. Không merge, không triển khai, không đặt lại demo khi BA chưa đồng ý.

**Lệnh test:**
- Một IT: `cd backend && ./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
- Một test đơn vị: `cd backend && ./mvnw -q test -Dtest=<Lớp>`
- Toàn bộ: `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint && npm run build`; `cd mobile && flutter test`

## Quyết định khi viết kế hoạch (senior, BA kiểm)

1. **Dòng 65, đã kiểm trong code:** đơn `LATE_PAYMENT_HOLD` luôn đã được hoàn toàn bộ: khi trả sau hạn mà hết suất, `PaymentService` (dòng 277–282) hủy hóa đơn và đặt `refund_due` = toàn bộ số đã trả. Vì vậy "đơn đã hoàn toàn bộ" chính là mọi đơn `LATE_PAYMENT_HOLD`, và sửa bằng cách bỏ trạng thái này khỏi nhóm "đang hoạt động". Thông tin hoàn tiền không mất:
   - (1) Màn **tiến độ hoàn** (`/me/bookings/{id}/refund-progress`) đi theo từng lượt ở, mà đơn trả trễ chưa từng có lượt ở, nên khoản này chưa bao giờ hiện ở đó. Sinh viên thấy khoản hoàn ở **hóa đơn** của mình: `/me/invoices` trả cả hóa đơn đã hủy kèm giao dịch; web (`InvoiceDetail.tsx` cột "Cần hoàn … (đã hoàn)") và app 1.2.1 (`invoice_detail.dart` "Cần hoàn …") đều hiện, app còn tính khoản này vào cờ "đang chờ hoàn" (`student_store.dart:55`). Không cần thêm gì.
   - (2) Khi kế toán ghi "Đã hoàn" một giao dịch, `PaymentService.markRefunded` gọi `notifications.refunded` (thông báo trong app và đẩy lên điện thoại). Đúng.
   - Hệ quả theo quy tắc BA đã chốt: màn đăng ký hiện form đăng ký lại thay cho dòng "Kế toán sẽ hoàn lại tiền cho bạn".
2. **Dòng 4:** ô giá để trống gửi `price: null`; null là bỏ giá. Từ chối `409 PRICE_IN_USE` khi kỳ đó đã có đơn (`room_applications`, mọi trạng thái) dùng loại phòng đó.
3. **Dòng 35:** đơn đã trả tiền thuộc loại phòng ngừng dùng vào danh sách ngoại lệ với mã `ROOM_TYPE_INACTIVE`, không được xếp. Không tự đổi loại phòng.
4. **Dòng 39:** nhận phòng đơn gia hạn đúng giường khi đơn cũ còn "Đang ở" thì đơn cũ thành "Đã trả phòng" với ngày trả là hôm nay, không biên bản, không quyết toán (như `RolloverJob`).
5. **Dòng 67:** nhân viên gửi ảnh theo từng món (`itemPhotoIds`, mã món → danh sách ảnh). Món nhân viên đổi sang Hỏng/Mất khác biên bản sinh viên phải có ít nhất một ảnh của chính món đó. Lưu vào cột mới `checkout_reviews.item_photos` (V25), giống `inspection_records.item_photos`.
6. **Dòng 75:** đếm độ dài ghi chú theo ký tự nhìn thấy (`BreakIterator.getCharacterInstance`), cùng cách đếm của `maxLength` trên Flutter. Chỉ áp cho hai ô app giới hạn 500 (`ItemInput.note`, `StudentItemInput.note`). Cột là `TEXT` nên database không chặn.
7. **Dòng 82:** endpoint `POST /api/v1/admin/refunds/{id}/bounce`, body `{reason}` (10–500 ký tự sau khi `strip()`). Vai trò như "Đã hoàn": `ACCOUNTANT`, `DORM_MANAGER`. Chỉ áp cho dòng bảng `refunds` (khoản chuyển khoản thừa không có dấu "đã xuất").
8. **Dòng 36:** lệnh đặt giường bảo trì trong dữ liệu mẫu chỉ chạy với giường còn `ACTIVE` và chưa có ghi chú (giường nhân viên đã đổi hay đã ghi chú thì giữ nguyên). Không thêm theo dõi lịch sử giường.
9. **Dòng 83:** script ghi output qua `tee -p` vào `deploy/demo-reset.log`, bỏ qua tín hiệu `PIPE` và `HUP`, và có `trap EXIT` bật lại stack nếu đã `down` mà chưa `up`.
10. **Migration:** V23 (dòng 2), V24 (dòng 65), V25 (dòng 67). Tách ba file để V23 có thể dừng riêng khi có số phòng trùng.

## Review Focus

1. **App 1.2.1 gửi biên bản có ghi chú 500 ký tự kèm emoji ghép (👨‍👩‍👧):** máy chủ nhận. Test ở Task 8.
2. **Sinh viên có đơn trả trễ (`LATE_PAYMENT_HOLD`) rồi đăng ký lại, sau đó lại trả trễ đơn mới:** không vướng chỉ mục duy nhất, đơn mới vẫn xử lý đúng. Test ở Task 4.
3. **Kế toán bấm "Ngân hàng trả lại" lần hai, hoặc trên khoản đã ghi "Đã hoàn":** `409`, không đổi gì, không thêm nhật ký. Test ở Task 7.
4. **Nhập file Excel 5.000 dòng thật cộng 10.000 dòng trống đã định dạng:** nhận; 5.001 dòng thật thì báo vượt. Test ở Task 3.
5. **Hai người bấm "Chạy tác vụ" cùng lúc:** người sau nhận `409 JOB_RUNNING` ngay, không chờ. Test ở Task 9.

---

## PR 1: lỗi nghiệp vụ còn lại

### Task 1: Số phòng không phân biệt hoa thường, sắp theo số (dòng 2, 8)

**Files:**
- Create: `backend/src/main/resources/db/migration/V23__room_number_ci.sql`
- Modify: `inventory/RoomRepository.java` (`findExistingNumbers`, `existsByBuildingIdAndRoomNumberAndIdNot`), `common/GlobalExceptionHandler.java` (`CONSTRAINT_ERRORS`), và thêm `length(r.room_number), ` trước `r.room_number` trong ORDER BY ở: `allocation/AllocationService.java:244`, `operations/StayService.java:131, 588`, `payment/InvoiceService.java:180`, `utility/ReadingService.java:386`, `utility/UtilityLoader.java:151`, `utility/UtilityRunService.java:146`, `utility/UtilityService.java:137, 188`; `allocation/Allocator.java:132` thêm `.thenComparingInt(r -> r.roomNumber().length())` trước `.thenComparing(Room::roomNumber)`.
- Test: `inventory/RoomIT.java`, `inventory/RoomNumberMigrationIT.java` (mới, theo mẫu `operations/UtilityMigrationIT`), `allocation/AllocatorTest.java`, `operations/UtilityReadingIT.java`

**Interfaces:**
- V23: khối `DO $$` tìm nhóm `(building_id, lower(room_number))` có từ hai phòng; có thì `RAISE EXCEPTION` liệt kê từng cặp dạng `DOM_A: a101, A101`, kèm câu "Đổi tên một trong hai phòng rồi chạy lại". Sau đó `CREATE UNIQUE INDEX ux_rooms_building_number_ci ON rooms (building_id, lower(room_number))`. Giữ ràng buộc cũ.
- `CONSTRAINT_ERRORS` thêm `ux_rooms_building_number_ci` → `DUPLICATE_ROOM_NUMBER` như dòng cũ.
- `RoomRepository`: so sánh `lower(r.roomNumber)` với `lower` của tham số (JPQL), trả số phòng đang có.

- [ ] **Step 1: Test hỏng.** `RoomIT.createRoom_sameNumberOtherCase_returns409`: có `A101`, tạo `a101` cùng tòa → `409`, `code` = `DUPLICATE_ROOM_NUMBER`; tạo hàng loạt tiền tố `a` 101–102 → `409`; đổi tên phòng khác thành `a101` → `409`. `RoomNumberMigrationIT.duplicatePair_stopsMigrationAndNamesIt`: schema riêng tới V22, chèn `A101` và `a101` cùng tòa DOM_A, chạy V23 → lỗi có chứa `DOM_A` và `a101`, chỉ mục không được tạo; xóa một phòng, chạy lại → qua. `AllocatorTest.roomsOrderedByNumberValue`: ba phòng cùng tầng `101`, `1001`, `102`, một sinh viên mỗi phòng một giường → thứ tự xếp `101`, `102`, `1001`. `UtilityReadingIT.sheetListsRoomsByNumberValue`: danh sách phòng của bảng chỉ số ra `101`, `102`, `1001`.
- [ ] **Step 2: Chạy, thấy hỏng.**
- [ ] **Step 3: Viết V23, sửa repository, handler, các ORDER BY.**
- [ ] **Step 4: Kiểm tra không còn chỗ sót:** `grep -rn "r.room_number[,\"]" backend/src/main/java | grep -i "order by"` chỉ ra các dòng đã có `length(` đứng trước.
- [ ] **Step 5: Chạy các test trên, qua. Commit** `fix(lat-26): số phòng không trùng khi khác hoa thường, sắp theo số (dòng 2, 8)`.

### Task 2: Giá theo kỳ (dòng 4, 5)

**Files:**
- Modify: `inventory/TermController.java` (`PriceRequest`, `putPrices`), `inventory/TermPriceService.java` (`put`), `common/GlobalExceptionHandler.java`, `frontend/src/pages/TermDetailPage.tsx` (dòng 124–125)
- Test: `inventory/TermPriceIT.java`, `frontend/src/pages/TermDetailPage.test.tsx` (mới)

**Interfaces:**
- `PriceRequest(@NotNull Long roomTypeId, @DecimalMin("0") @Digits(integer = 12, fraction = 0) BigDecimal price)`: `price` được null.
- `putPrices(@PathVariable long id, @RequestBody List<@NotNull @Valid PriceRequest> request)`.
- `GlobalExceptionHandler` thêm `@ExceptionHandler(HandlerMethodValidationException.class)` → `400`, `VALIDATION_ERROR`, "Dữ liệu không hợp lệ".
- `put`: `price == null` → `DELETE FROM term_room_prices WHERE term_id = ? AND room_type_id = ?`; trước đó nếu có giá và `EXISTS room_applications (term_id, room_type_id)` thì `409 PRICE_IN_USE` "Đã có đơn đăng ký dùng giá của loại phòng {code} trong kỳ này nên không bỏ giá được". Nhật ký: `auditChange` sẵn có ghi giá cũ → null.
- Web: gửi mọi loại phòng mà bản nháp khác giá đang lưu, null cũng gửi.

- [ ] **Step 1: Test hỏng.** `TermPriceIT.clearPrice_removesIt`: đặt R4 = 1.500.000, gửi `[{"roomTypeId":R4,"price":null}]` → `200`, `$[0].price` null; có nhật ký `TERM_PRICE_UPDATE` với before `{R4: 1500000}`, after `{R4: null}`. `clearPrice_withApplication_returns409`: có một đơn R4 trong kỳ → `409 PRICE_IN_USE`, giá vẫn 1.500.000. `nullElement_returns400`: body `[null]` → `400 VALIDATION_ERROR`. Vitest: xóa trắng ô giá R4 rồi bấm Lưu → body PUT có `{roomTypeId: R4, price: null}`.
- [ ] **Step 2: Chạy, thấy hỏng. Step 3: Sửa. Step 4: Chạy, qua. Step 5: Commit** `fix(lat-26): bỏ được giá theo kỳ, danh sách giá có null trả 400 (dòng 4, 5)`.

### Task 3: Nhập sinh viên, tìm kiếm (dòng 10, 11, 14)

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/common/LikePattern.java`
- Modify: `student/StudentImportService.java` (`readXlsx`, `read`), `student/StudentService.java:63` (mẫu này đi vào `StudentRepository.search`, không sửa câu JPQL), `registration/RegistrationService.java:469`, `operations/StayService.java:124`, `payment/InvoiceService.java:257`, `payment/PaymentService.java:199`
- Test: `student/StudentImportIT.java`, `common/LikePatternTest.java` (mới), `student/StudentIT.java`, `registration/AdminApplicationIT.java`

**Interfaces:**
- `LikePattern.contains(String q): String` → `"%" + q.trim().toLowerCase(Locale.ROOT)` đã thoát `\`, `%`, `_` bằng `\` `+ "%"`. Mặc định PostgreSQL dùng `\` làm ký tự thoát của `LIKE`, nên câu SQL không đổi. Thay mọi chỗ `"%" + q.trim().toLowerCase(Locale.ROOT) + "%"` bằng hàm này.
- `readXlsx`: bỏ kiểm `getPhysicalNumberOfRows` (dòng 271–273). `dataLines` đã đếm sau khi bỏ dòng trống.
- `read` nhánh `.csv`: giải mã bằng `StandardCharsets.UTF_8.newDecoder()` báo lỗi khi gặp byte sai (`CodingErrorAction.REPORT`); lỗi → `422 INVALID_FILE` "File CSV không phải mã UTF-8. Trong Excel chọn Lưu thành → CSV UTF-8 (phân cách bằng dấu phẩy)". Dòng đầu chỉ có một ô và ô đó chứa `;` → `422 INVALID_FILE` "File CSV dùng dấu chấm phẩy (;) để ngăn cột. Hãy lưu lại bằng CSV UTF-8 (phân cách bằng dấu phẩy)".

- [ ] **Step 1: Test hỏng.** `LikePatternTest`: `contains("50%_a\\")` = `"%50\\%\\_a\\\\%"`; `contains(" AB ")` = `"%ab%"`. `StudentIT.search_percentIsLiteral`: sinh viên `SE180001`, `SE18_002`; tìm `_` → chỉ `SE18_002`; tìm `%` → rỗng. `AdminApplicationIT.search_underscoreIsLiteral`: cùng ý. `StudentImportIT.xlsxWithManyFormattedBlankRows_isAccepted`: tiêu đề + 2 dòng thật + 6.000 dòng trống đã định dạng (đặt style cho ô) → nhập 2. `xlsx5001RealRows_isRejected` → `422`, câu chứa "5001". `csvInWindows1258_namesEncoding`: tiêu đề và một dòng mã `windows-1258` có chữ "Họ tên" → `422`, câu chứa "UTF-8". `csvWithSemicolons_namesSeparator`: `MSSV;Họ tên;…` UTF-8 → `422`, câu chứa "dấu chấm phẩy".
- [ ] **Step 2–4: Chạy hỏng, sửa, chạy qua. Step 5: Commit** `fix(lat-26): nhập sinh viên đếm đúng dòng, báo rõ mã và dấu ngăn CSV; tìm kiếm không hiểu % _ là đại diện (dòng 10, 11, 14)`.

### Task 4: Đơn trả trễ đã hoàn toàn bộ thôi là đơn đang có (dòng 65)

**Files:**
- Create: `backend/src/main/resources/db/migration/V24__late_hold_not_active.sql`
- Modify: `registration/ApplicationStatus.java` (`ACTIVE`), `registration/RegistrationService.java:189, 230, 357`, `operations/StayService.java:406`, `docs/nghiep-vu/quy-tac.md` (BR-DK-02 ở bước cuối PR)
- Test: `registration/PaymentIT.java` (hoặc lớp đang có test trả trễ hết suất, tìm bằng `grep -rn LATE_PAYMENT_HOLD backend/src/test`)

**Interfaces:**
- V24: `DROP INDEX ux_applications_student_term; CREATE UNIQUE INDEX ux_applications_student_term ON room_applications (student_id, term_id) WHERE status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED');`
- Bỏ `'LATE_PAYMENT_HOLD'` khỏi bốn danh sách trạng thái trên và khỏi `ACTIVE`. Không đổi `QuotaService` (vốn không đếm trạng thái này).

- [ ] **Step 1: Test hỏng.** `lateHold_fullyRefunded_studentCanApplyAgain`: kỳ còn đợt, loại R4 nam còn 1 suất; sinh viên A tạo đơn, để quá hạn giữ chỗ; sinh viên B giữ suất cuối; A chuyển đủ 2.500.000 → đơn A `LATE_PAYMENT_HOLD`, hóa đơn `CANCELLED`, giao dịch `refundDue` = 2.500.000. `GET /me/registration` của A: `current` null. Hủy đơn B (suất trống lại), A tạo đơn mới → `201`. A để quá hạn rồi chuyển trễ đơn mới khi lại hết suất → đơn mới cũng `LATE_PAYMENT_HOLD`, không lỗi 409/500. `/me/invoices` của A vẫn có hóa đơn đã hủy với giao dịch `refundDue` 2.500.000.
- [ ] **Step 2–4: Chạy hỏng, sửa, chạy qua. Step 5: Commit** `fix(lat-26): đơn trả trễ đã hoàn toàn bộ không còn chặn đăng ký lại (dòng 65)`.

### Task 5: Xếp phòng, nhận phòng (dòng 35, 39)

**Files:**
- Modify: `allocation/AllocationLoader.java` (`roomTypes`, `RoomTypeRow`, `Cluster`, `load`), `allocation/AllocationService.java` (preview, dòng ~102), `allocation/Allocator.java` (hằng mã), `operations/StayService.java` (`checkIn`)
- Test: `allocation/AllocationIT.java`, `operations/CheckInIT.java` (hoặc `registration/RenewalIT.java` nếu đã có sẵn đơn gia hạn đúng giường)

**Interfaces:**
- `Allocator.ROOM_TYPE_INACTIVE = "ROOM_TYPE_INACTIVE"`.
- `RoomTypeRow(long id, String code, String name, boolean active)`; `roomTypes` bỏ `WHERE active`. `Cluster` thêm `boolean roomTypeActive` ở cuối. Cụm của loại ngừng dùng: không nạp phòng; chỉ giữ cụm nếu có đơn chờ xếp.
- Preview: cụm `!roomTypeActive` không gọi `Allocator.allocate`; mọi đơn thành `Unplaced(appId, studentId, ROOM_TYPE_INACTIVE, "Loại phòng " + code + " đã ngừng dùng: đổi loại phòng của đơn hoặc hủy đơn")`, `Report` với `toPlace` = số đơn, `placed` = 0.
- `checkIn`: sau khi đổi đơn mới sang `CHECKED_IN`, nếu đơn mới có `previous_booking_id` trỏ tới đơn cùng `bed_space_id` đang `CHECKED_IN` thì `UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = :today` cho đơn cũ, ghi nhật ký `ROLLOVER_EARLY` trên đơn cũ. Không biên bản, không quyết toán.

- [ ] **Step 1: Test hỏng.** `AllocationIT.paidApplicationOfInactiveRoomType_isException`: đơn R4 đã trả tiền, vô hiệu hóa R4, xem trước → cụm R4 có 1 ngoại lệ mã `ROOM_TYPE_INACTIVE`, câu chứa "R4", `placed` = 0. `CheckInIT.earlyCheckInOfSameBedRenewal_closesOldBooking`: đơn kỳ cũ `CHECKED_IN` giường X; đơn gia hạn đúng giường X `ASSIGNED` kỳ mới; hôm nay trong khoảng nhận sớm (trước ngày bắt đầu kỳ mới) → nhận phòng đơn mới `200`; đơn cũ `CHECKED_OUT`, `check_out_date` = hôm nay. Chạy `OverstayJob` và `RolloverJob` (tua qua ngày kết thúc kỳ cũ và ngày bắt đầu kỳ mới) → đơn cũ vẫn `CHECKED_OUT`, không có hóa đơn quá hạn nào của sinh viên này.
- [ ] **Step 2–4. Step 5: Commit** `fix(lat-26): đơn loại phòng ngừng dùng vào ngoại lệ; nhận sớm đúng giường thì trả đơn cũ (dòng 35, 39)`.

### Task 6: Biên bản, bồi thường (dòng 40, 42, 67)

**Files:**
- Create: `backend/src/main/resources/db/migration/V25__review_item_photos.sql`
- Modify: `operations/InspectionItemService.java` (`update`, `delete`), `operations/FileStorage.java` (`requirePhotos`), `selfservice/CheckoutReviewService.java` (`ReviewInput`, `reviewItems`, `preview`, `confirm`, `sendStatement`, record xem lại), `frontend/src/components/InspectionForm.tsx`, `frontend/src/components/RoomCheckDrawer.tsx`, `frontend/src/api/types.ts`
- Test: `operations/InspectionItemIT.java`, `operations/FileIT.java`, `selfservice/CheckoutReviewIT.java`, `frontend/src/components/RoomCheckDrawer.test.tsx` (mới)

**Interfaces:**
- `InspectionItemService`: tách `private boolean used(String code)` (câu `EXISTS` đang ở `delete`); `update` đổi mã khi `used(before.code())` → `409 CODE_IN_USE` "Mục này đã có trong biên bản nên không đổi mã được".
- `requirePhotos`: trước khi kiểm, `SELECT id FROM uploaded_files WHERE id::text = ANY(...) ORDER BY id FOR UPDATE` (mọi nơi gọi đều trong giao dịch). Giao dịch thứ hai chờ, rồi thấy ảnh đã thuộc biên bản kia → `422 INVALID_PHOTO`.
- V25: `ALTER TABLE checkout_reviews ADD COLUMN item_photos JSONB NOT NULL DEFAULT '{}';`
- `ReviewInput` thêm ở cuối `Map<String, List<UUID>> itemPhotoIds`. `reviewItems`: món nhân viên đổi sang Hỏng/Mất khác biên bản sinh viên mà `itemPhotoIds.get(code)` rỗng → `422 PHOTO_REQUIRED` (`code` của món). `requirePhotos` nhận ảnh chung cộng ảnh từng món. `sendStatement` lưu `item_photos`; dữ liệu xem lại thêm `itemPhotos` ở cuối.
- Web: `InspectionValue` thêm `itemPhotos: Record<string, UploadFile[]>`; `InspectionForm` có prop `itemPhotos?: boolean` hiện ô tải ảnh trên dòng có tình trạng khác Tốt; chỉ `RoomCheckDrawer` bật và gửi `itemPhotoIds`. `recordBody` không đổi, các form khác không đổi.

- [ ] **Step 1: Test hỏng.** `InspectionItemIT.changeCodeOfUsedItem_returns409`: mục `DEN` đã có trong một biên bản; đổi mã sang `DEN2` → `409 CODE_IN_USE`; đổi tên, giá giữ mã → `200`. `FileIT.sameDraftPhotosInTwoRecordsAtOnce_onlyOneWins`: hai luồng cùng tạo biên bản nhận phòng với cùng ảnh, chờ nhau ở một `CountDownLatch` → đúng một `200`, một `422 INVALID_PHOTO`. `CheckoutReviewIT.twoStaffAddedDamages_needPhotoEach`: sinh viên ghi mọi món Tốt; nhân viên ghi `DEN` Mất, `TU` Hỏng, chỉ gửi `itemPhotoIds = {DEN: [p1]}` → `422 PHOTO_REQUIRED`, `code` = `TU`; thêm `TU: [p2]` → `200`, xem lại có `itemPhotos.TU = [p2]`. Món sinh viên đã ghi Hỏng mà nhân viên giữ Hỏng → không đòi ảnh. Vitest: chọn Hỏng cho một món trong `RoomCheckDrawer` thì hiện ô tải ảnh của món đó, body gửi có `itemPhotoIds`.
- [ ] **Step 2–4. Step 5: Commit** `fix(lat-26): khóa mã mục đã dùng, khóa ảnh khi gắn biên bản, ảnh cho từng món hỏng (dòng 40, 42, 67)`.

### Task 7: Ngân hàng trả lại khoản hoàn đã xuất (dòng 82)

**Files:**
- Modify: `operations/RefundService.java` (`QueueItem`, `queue`, mới `bounce`), `operations/RefundController.java`, `selfservice/NotificationService.java`, `frontend/src/pages/PaymentsPage.tsx` (`RefundQueueTab`), `frontend/src/api/types.ts`
- Test: `operations/RefundIT.java` (hoặc `refund/RefundAccountIT.java` nơi đã có test khóa số tài khoản), `frontend/src/pages/PaymentsPage.test.tsx` (mới)

**Interfaces:**
- `QueueItem` thêm ở cuối `boolean exported` (`f.exported_at IS NOT NULL`; dòng `TRANSACTION` luôn false). `masked()` chép theo.
- `RefundController`: `@PostMapping("/refunds/{id}/bounce") @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')") RefundView bounce(@PathVariable long id, @Valid @RequestBody BounceRequest r)`, `BounceRequest(@NotBlank @Size(max = 500) String reason)`; service kiểm `reason.strip().length() >= 10`.
- `RefundService.bounce(long id, String reason): RefundView`: khóa dòng `FOR UPDATE`; không có → 404; `refunded_at` khác null hoặc `exported_at` null → `409 NOT_EXPORTED` "Khoản này không ở trạng thái đã xuất file mà chưa hoàn". Đặt `exported_at = NULL`; nhật ký `REFUND_BOUNCED`, đích `AuditTarget.refund(id)`, before `{exportedAt}`, after `{exportedAt: null}`, lý do = `reason`; `notifications.refundBounced(studentId, amount)`.
- `NotificationService.refundBounced(long studentId, BigDecimal amount)`: `inApp` tiêu đề "Chuyển tiền hoàn không thành công", nội dung "Ngân hàng trả lại khoản hoàn {vnd} ₫. Hãy kiểm tra và nhập lại số tài khoản nhận hoàn."
- Web: nút **Ngân hàng trả lại** trên dòng `exported`, chỉ kế toán và quản lý; hộp thoại bắt buộc lý do (10–500 ký tự).

- [ ] **Step 1: Test hỏng.** `bouncedRefund_unlocksAccount`: khoản hoàn 300.000 có số tài khoản; kế toán xuất CSV → sinh viên sửa số tài khoản bị chặn (mã lỗi khóa hiện có); kế toán `bounce` lý do "Sai số tài khoản người nhận" → `200`; dòng hàng đợi `exported` false; sinh viên sửa số tài khoản → `200`; có một nhật ký `REFUND_BOUNCED` với lý do đó; sinh viên có thông báo "Chuyển tiền hoàn không thành công" chứa "300.000". `bounceTwice_returns409`, `bounceRefunded_returns409`, `bounceShortReason_returns400`, `bounceAsStaff_returns403`. Vitest: dòng `exported` có nút, dòng khác không; gửi lý do ngắn bị chặn ở form.
- [ ] **Step 2–4. Step 5: Commit** `feat(lat-26): kế toán ghi ngân hàng trả lại khoản hoàn đã xuất, mở khóa số tài khoản (dòng 82)`.

### Task 8: Ghi chú đếm theo ký tự (dòng 75)

**Files:**
- Create: `common/MaxChars.java` (chú thích ràng buộc), `common/MaxCharsValidator.java`
- Modify: `operations/InspectionService.java:43, 55` (`@Size(max = 500)` → `@MaxChars(500)` trên `note`)
- Test: `common/MaxCharsValidatorTest.java` (mới), `selfservice/SelfCheckOutIT.java`

**Interfaces:**
- `@MaxChars(int value)`, thông báo "Tối đa {value} ký tự"; validator đếm số ranh giới của `BreakIterator.getCharacterInstance()`; null là hợp lệ.

- [ ] **Step 1: Test hỏng.** `MaxCharsValidatorTest`: 500 lần "👨‍👩‍👧" → hợp lệ; 501 lần "a" → không; null → hợp lệ; 499 "a" + "🇻🇳" → hợp lệ. `SelfCheckOutIT.noteOf500CharsWithEmoji_isAccepted`: sinh viên gửi biên bản trả phòng có món Hỏng, ghi chú 480 "a" + 20 "😀" (520 đơn vị UTF-16) → `200`.
- [ ] **Step 2–4. Step 5: Commit** `fix(lat-26): ghi chú biên bản đếm theo ký tự như app (dòng 75)`.

### Task 9: Chạy tác vụ không chờ (dòng 28)

**Files:**
- Modify: `jobs/DemoController.java` (`run`)
- Test: `operations/JobsIT.java` (hoặc `registration/JobConcurrencyIT.java`)

**Interfaces:**
- `run()`: `JobReport r = runner.tick(clock.instant(), false)`; `r.skipped()` → `409 JOB_RUNNING` "Tác vụ đang chạy, thử lại sau ít phút". Lệnh tua giờ (`advance`) giữ `wait = true`.

- [ ] **Step 1: Test hỏng.** `runWhileTickRunning_returns409Immediately`: giữ khóa tư vấn của `JobRunner` trên một kết nối riêng (`pg_advisory_lock` cùng khóa), gọi `POST /api/v1/demo/jobs/run` → `409 JOB_RUNNING` trong dưới 2 giây; nhả khóa, gọi lại → `200`.
- [ ] **Step 2–4. Step 5: Commit** `fix(lat-26): bấm chạy tác vụ khi đang chạy thì báo ngay (dòng 28)`.

### Cuối PR 1

- [ ] `docs/nghiep-vu/xep-loai-ton-dong.md`: 16 dòng của PR 1 ghi "Đã sửa ở lát 26" kèm tên test. `docs/nghiep-vu/quy-tac.md`: BR-DK-02 sang "Đang chạy"; BR-HOAN-09 thêm câu "Kế toán ghi **Ngân hàng trả lại** thì khoản về chờ chuyển và số tài khoản mở khóa", trỏ `RefundService.bounce`. `docs/TRIEN-KHAI.md`: ghi V23 có thể dừng khi có số phòng trùng hoa thường và cách xử lý.
- [ ] Chạy toàn bộ test backend, frontend (test, lint, build), app (`flutter test`); dán kết quả vào PR.
- [ ] Review toàn nhánh, sửa theo review, mở PR "Lát 26 PR 1: lỗi nghiệp vụ còn lại" vào `main`. Không merge.

---

## PR 2: hạ tầng, CI, dữ liệu mẫu (bắt đầu sau khi BA merge PR 1)

Cắt nhánh mới từ `main` đã có PR 1.

### Task 10: Mốc cuối kỳ và dữ liệu mẫu (mốc A, dòng 36, H11)

**Files:** `backend/src/main/resources/db/demo/R__demo_data.sql` (dòng 55 và lệnh đặt giường dòng 42–50), `backend/src/test/java/vn/edu/fpt/campusstay/DemoSeedIT.java`, `DemoScriptIT.java`, `docs/demo/kich-ban-demo.md`

- Fall2026 `end_date` `2026-12-31` → `2026-12-30`. Giữ đợt gia hạn 01/11–05/11 và đăng ký 05/11–20/12.
- Lệnh đặt giường bảo trì (dòng 42–50) thêm `AND bs.status = 'ACTIVE' AND bs.note IS NULL`.
- H11: `DemoSeedIT.clockPinnedAtSeedAnchor` so với `ANCHOR.minusSeconds(5)` thay cho `ANCHOR` (đồng hồ JVM và `now()` của database lệch dưới 1 giây).

**Số tính tay (sinh viên C, `MC170004`, bước 10):** Fall kết thúc 30/12, nên quá hạn từ 01/01 tới 18/01 là **18 ngày**. 18 × 21.000 × 1,5 = 18 × 31.500 = **567.000 ₫** (chẵn nghìn, không làm tròn). Số cũ: 17 × 31.500 = 535.500, làm tròn xuống 535.000.

- [ ] **Step 1: Sửa test trước.** `DemoScriptIT` dòng 290–294: chú thích "18 ngày (01/01–18/01)", `overstayAmount` và `overstayInvoiceAmount` = `567000`. `DemoSeedIT`: `$[0].endDate` = `2026-12-30`. Test mới `DemoSeedIT.reseed_keepsBedChangedByStaff`: đổi giường DOM_A-101 B1 sang `ACTIVE`, ghi chú "Đã sửa", chạy lại lệnh đặt giường → giữ `ACTIVE`.
- [ ] **Step 2: Chạy, thấy hỏng. Step 3: Sửa SQL. Step 4: Chạy `DemoSeedIT`, `DemoScriptIT`, qua.** Nếu số nào khác trong `DemoScriptIT` đổi theo (điện nước chia theo đêm, ngày quá hạn ở bước 11), dừng lại và báo BA trước khi sửa kịch bản, vì đặc tả nói chỉ phần tiền quá hạn đổi.
- [ ] **Step 5: Kịch bản demo.** Dòng sinh viên C: "Fall kết thúc 30/12 … từ 01/01 thành Quá hạn trả phòng". Bước 10: "**567.000 ₫** (18 ngày 01/01–18/01 × 21.000 × 1,5)". Thêm một dòng ở phần chuẩn bị: "Theo cẩm nang, đợt gia hạn đóng ngày 20 tháng cuối kỳ. Dữ liệu mẫu rút ngắn đợt gia hạn còn 01/11–05/11 để trình diễn gia hạn, đăng ký mới và xếp phòng liền nhau trong một buổi."
- [ ] **Step 6: Commit** `fix(lat-26): Fall2026 kết thúc 30/12, dữ liệu mẫu không đè giường đã đổi, test đồng hồ có dung sai (mốc A, dòng 36, H11)`.

### Task 11: Script đặt lại demo và sao lưu (dòng 83, H3, H2, H4)

**Files:** `deploy/demo-reset.sh`, `deploy/backup.sh`, `deploy/test/demo-reset-test.sh` (mới), `deploy/test/backup-test.sh` (mới)

- `demo-reset.sh`:
  - H3: đọc `SPRING_PROFILES_ACTIVE` từ `$ENV_FILE` (cùng hàm `env_val` như `backup.sh`); không chứa `demo` → "Từ chối: .env không bật profile demo, đây có thể là bản thật." và thoát 1, trước mọi lệnh `compose`.
  - 83: `trap '' PIPE HUP`; `exec > >(tee -p -a deploy/demo-reset.log) 2>&1`; biến `stopped=false`; sau `compose down -v` đặt `stopped=true`; `trap 'if [ "$stopped" = true ]; then compose up -d; fi' EXIT`; sau `compose up -d` đặt `stopped=false`.
- `backup.sh`:
  - H4: `trap 'rm -f "$BACKUP_DIR/$ts".*.part' EXIT`; `tar` thoát mã 1 (file đổi trong lúc nén) chấp nhận kèm cảnh báo, mã khác vẫn lỗi.
  - H2: `trap` lỗi (`ERR` hoặc mã thoát khác 0 trong `EXIT`) gửi email tới `ADMIN_EMAIL` bằng `curl --url smtp://$MAIL_HOST:$MAIL_PORT` (thêm `--ssl-reqd` khi `MAIL_STARTTLS=true`, `--user` khi `MAIL_SMTP_AUTH=true`), `--mail-from $MAIL_FROM`, tiêu đề "CampusStay: sao lưu lỗi {ts}", nội dung 30 dòng cuối của log. Gửi lỗi thì ghi ra stderr, không che mã thoát gốc.
- **Bước kiểm tra lại được** (`deploy/test/*.sh`, chạy được trên Git Bash và Linux): đặt một `docker` giả ở đầu `PATH` ghi lệnh nhận được vào file; `.env` giả.
  - `demo-reset-test.sh`: (a) `.env` không có `demo` → thoát 1, file lệnh rỗng. (b) `.env` có `SPRING_PROFILES_ACTIVE=demo`, chạy `demo-reset.sh --force | head -1` → file lệnh có `down -v` rồi `up -d`. (c) `docker` giả lỗi ở `up` lần đầu → script vẫn gọi `up -d` từ `trap` (file lệnh có hai lần `up`).
  - `backup-test.sh`: `docker` giả lỗi ở `pg_dump`; `curl` giả ghi tham số → không còn file `.part`, `curl` nhận `--mail-rcpt` = `ADMIN_EMAIL`, mã thoát khác 0.
- [ ] Viết hai script kiểm tra, chạy thấy hỏng; sửa; chạy qua. Commit `fix(lat-26): đặt lại demo chỉ chạy với profile demo, không dừng giữa chừng; sao lưu dọn file dở và báo email khi lỗi (dòng 83, H2, H3, H4)`.

### Task 12: nginx, Docker, CI (H1, H5, H7, H8, dòng 7)

**Files:** `docker-compose.prod.yml`, `frontend/Dockerfile`, `deploy/nginx/default.conf`, `.github/workflows/ci.yml`

- H1: mọi dịch vụ (`postgres`, `backend`, `nginx`, `cloudflared`) có `logging: {driver: json-file, options: {max-size: "10m", max-file: "5"}}` (một khối neo YAML `x-logging` dùng chung).
- H5: `FROM nginx:1.27-alpine` → `FROM nginx:stable-alpine`.
- H7: `location /` tách: `location ~* \.[a-z0-9]+$ { try_files $uri =404; }` cho file có đuôi; `location / { try_files $uri /index.html; }`; `location = /index.html { add_header Cache-Control "no-cache"; … }` (ghi lại các header chung như chú thích dòng 78).
- H8: `error_page 413 = @too_large; location @too_large { default_type application/json; return 413 '{"code":"FILE_TOO_LARGE","message":"File vượt quá 6 MB"}'; }` (cùng dạng `ApiError`).
- Dòng 7: thêm `- run: npm run lint` sau `npm ci`.
- **Bước kiểm tra lại được:** `docker compose -f docker-compose.prod.yml config` không lỗi và in `max-size` cho cả bốn dịch vụ; `docker run --rm -v "$PWD/deploy/nginx/default.conf:/etc/nginx/conf.d/default.conf:ro" nginx:stable-alpine nginx -t` báo `syntax is ok` (nếu conf cần upstream `backend`, thêm `--add-host backend:127.0.0.1`); chạy stack local (`docker-compose.local.yml`): `curl -i /assets/khong-co.js` → `404`; `curl -I /` có `Cache-Control: no-cache`; `curl -F file=@7mb.bin /api/v1/...` → `413` thân JSON có `FILE_TOO_LARGE`. Ghi kết quả vào PR.
- [ ] Sửa, chạy các bước trên, commit `fix(lat-26): xoay vòng log, nginx stable, 404 cho file tĩnh thiếu, 413 trả JSON, CI chạy lint (H1, H5, H7, H8, dòng 7)`.

### Task 13: Hướng dẫn triển khai (H10, mốc cuối kỳ)

**Files:** `docs/TRIEN-KHAI.md`

- H10 (dòng 297, 299): đổi mật khẩu database bằng `read -rs NEW_DB_PW` rồi `psql … -v pw="$NEW_DB_PW"` với `ALTER USER campusstay PASSWORD :'pw'`; khóa R2 bằng `read -rs` hai biến rồi `rclone config update r2 access_key_id "$K" secret_access_key "$S"`; `unset` sau khi dùng. Không còn bí mật nào gõ thẳng trên dòng lệnh.
- Hướng dẫn mở kỳ: kỳ kết thúc ngày 30 tháng cuối kỳ (Spring 30/4, Summer 30/8, Fall 30/12); đợt gia hạn của kỳ sau đóng ngày 20 tháng cuối kỳ hiện tại; sau ngày 20 nhân viên không nhận yêu cầu hủy đơn đã thanh toán.
- Mục đặt lại demo: script từ chối khi `.env` không bật profile `demo`, log ở `deploy/demo-reset.log`.
- **Bước kiểm tra lại được:** `grep -nE "PASSWORD '[^:]|access_key_id [^\"]" docs/TRIEN-KHAI.md` không ra dòng nào.
- [ ] Sửa, commit `docs(lat-26): đổi bí mật không để lại lịch sử lệnh, mốc mở kỳ (H10)`.

### Cuối PR 2

- [ ] `docs/nghiep-vu/xep-loai-ton-dong.md`: thêm dòng 83 vào mục 5 (hạ tầng, "Lỗi thật", lát 26), ghi "Đã sửa ở lát 26" cho 12 dòng PR 2 kèm test hay bước kiểm tra. `quy-tac.md`: BR-KY-02, BR-KY-03 sang "Đang chạy".
- [ ] Chạy toàn bộ test backend, frontend, app; chạy hai script `deploy/test`.
- [ ] Review toàn nhánh, sửa theo review, mở PR "Lát 26 PR 2: hạ tầng, dữ liệu mẫu" vào `main`. Không merge, không triển khai, không đặt lại demo khi BA chưa đồng ý.
