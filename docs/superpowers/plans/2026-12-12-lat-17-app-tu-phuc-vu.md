# Lát 17 — App Flutter, tự phục vụ: Kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên tự nhận phòng, xem mã cửa, lập biên bản có ảnh, trả phòng, trả lời bảng kê và theo dõi tiền hoàn trên app Android.

**Architecture:** Backend thêm hai API chỉ đọc (`/me/stays`, `/me/inspection-items`) và mở rộng bảng kê của sinh viên. App giữ một `StudentStore`. Ảnh đi qua một đường duy nhất: camera → in dấu và băm trong isolate nền → tải lên kèm mã chụp. Màn biên bản dùng chung cho nhận và trả phòng.

**Tech Stack:** Flutter 3.50.2 / Dart 3.14, thêm `camera` 0.12.2, `image` 4.13.1, `crypto` 3.0.8. Backend: Spring Boot 4 / Java 21, JdbcClient, Testcontainers.

**Spec:** [docs/superpowers/specs/2026-12-12-lat-17-app-tu-phuc-vu.md](../specs/2026-12-12-lat-17-app-tu-phuc-vu.md) (BA duyệt: 9.1 **B**, 9.2 A, 9.3 A, 9.4 A).

**Hai PR:** PR 1 = Task 1–8 (nhánh `claude/lat-17a-nhan-tra-phong`). PR 2 = Task 9–13 (nhánh `claude/lat-17b-bang-ke-hoan-tien`, tách từ `main` sau khi PR 1 merge). Chỉ phát hành app sau PR 2.

## Đã thử trước khi lập kế hoạch (2026-12-12)

Trên bản sao của `mobile/`, thêm `camera`, `image`, `crypto`:
- Build **lỗi** lúc gộp manifest: `WRITE_EXTERNAL_STORAGE` của app ghi `maxSdkVersion=29`, của gói camera ghi 28. Thêm `tools:replace="android:maxSdkVersion"` thì build debug được.
- `tools:node="remove"` gỡ được `RECORD_AUDIO`. Manifest gộp còn có `READ_EXTERNAL_STORAGE`, không cần dùng, gỡ luôn.
- `minSdk` vẫn là 24. Không phải đổi.
- In dấu ảnh 1920×1080 bằng `arial24` mất 0,18 giây trên máy dev. Trên A12: 1,5–2,8 giây, xem Task 3.

## Global Constraints

- Giao diện tiếng Việt, tên trong code tiếng Anh. Nhãn trạng thái lấy từ `lib/labels.dart`.
- Không thêm thư viện nào ngoài ba gói trên. Không `image_picker`, không `permission_handler`.
- **Không có đường nào chọn ảnh từ thư viện, và không ghi ảnh biên bản vào thư viện.**
- Không tự gửi lại yêu cầu ghi. Không ghi token, mã cửa, số tài khoản, mã chụp vào log.
- Mã cửa không lưu vào store, kho máy hay bản nháp.
- Giờ trong app lấy từ `ServerClock`, không `DateTime.now()`.
- Không migration. Web (`frontend/`) không đổi. `/me/room` không đổi.
- Commit bằng `tisou47`, không dòng attribution. Không commit khóa ký, `key.properties`, APK.
- Lệnh trong `mobile/`: `flutter analyze`, `flutter test`. Backend (trong `backend/`): `./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`.

## Quyết định khi lập kế hoạch (senior, BA kiểm tra)

1. **Một bản nháp trên máy**, lưu trong `flutter_secure_storage` (đã có sẵn), ghi kèm mã đơn và loại biên bản. Mở biên bản khác thì nháp cũ bị thay khi sửa mục đầu tiên. Đăng xuất hoặc hết phiên thì xóa.
2. **Máy chủ trả sẵn "được nhận phòng chưa"** (`checkInAllowed`) kèm ngày, để app không chép lại quy tắc.
3. **Bạn cùng phòng vẫn lấy từ `/me/room`**, tức kỳ mới nhất. Người đang ở Fall mà đã có giường Spring thấy bạn cùng phòng của Spring, có ghi tên kỳ. Giống web hiện nay.
4. **Nút xem mã cửa chỉ ở đơn "Đang ở" mới nhất**, vì API trả mã của phòng đó.
5. **Màn camera nằm sau một hàm truyền vào được**, để test widget thay bằng ảnh mẫu. Bản thân màn camera kiểm tra bằng tay trên A12.

## Cấu trúc

| File | Việc |
|---|---|
| `backend/.../selfservice/MyStaysService.java`, `MyStaysController.java` (mới) | `/me/stays`, `/me/inspection-items` |
| `mobile/lib/photo_stamp.dart` (mới) | In dấu, nén, băm. Hàm thuần, chạy được trong isolate |
| `mobile/lib/record_draft.dart` (mới) | Bản nháp biên bản: đọc, ghi, xóa, kiểm tra đủ để nộp |
| `mobile/lib/screens/camera.dart` (mới) | Chụp, xem lại, tải lên |
| `mobile/lib/screens/record.dart` (mới) | Lập và xem biên bản |
| `mobile/lib/screens/notifications.dart` (mới) | Danh sách thông báo |
| `mobile/lib/screens/settlement.dart`, `refund_account.dart`, `lib/banks.dart` (mới, PR 2) | Bảng kê, khiếu nại, tiến độ, số tài khoản |
| `mobile/lib/{api_client,models,labels,student_store,next_step,session,widgets}.dart`, `screens/{room,home,profile}.dart`, `main.dart` | Mở rộng |

---

# PR 1 — Nhận phòng, mã cửa, biên bản, trả phòng, thông báo

## Task 1: Backend, đơn ở và danh mục cho sinh viên

**Files:**
- Create: `selfservice/MyStaysService.java`, `selfservice/MyStaysController.java`
- Test: `selfservice/MyStaysIT.java` (kế thừa `DamageTestBase`, để dùng được phần bồi thường dùng chung)

**Interfaces:**
- `GET /api/v1/me/stays` → `List<StayView>`, kỳ mới nhất trước, rồi `id` giảm dần:
  `StayView(long bookingId, long termId, String termName, LocalDate startDate, LocalDate endDate, String room, String bedLabel, String status, LocalDate checkInDate, LocalDate checkOutDate, LocalDate checkInFrom, boolean checkInAllowed, boolean rollsOver, boolean renewedSameBed, Instant reportDueAt, Instant reviewDueAt, Instant disputedAt, List<SharedDamage> sharedDamages)`
- `SharedDamage(String itemName, BigDecimal total, BigDecimal amount, Instant dueAt, boolean disputed)`
- `GET /api/v1/me/inspection-items` → `Catalog(int minOverviewPhotos, int maxPhotos, List<CatalogItem> items)`, `CatalogItem(code, name, category, scope, damagePrice)`.

Cách tính:
- `checkInFrom` = ngày bắt đầu kỳ − `CHECKIN_EARLY_DAYS`. `checkInAllowed` = `ASSIGNED`, kỳ `OPEN`/`ACTIVE`, hôm nay (giờ nghiệp vụ) ≥ `checkInFrom`, và không `rollsOver`.
- `rollsOver`: đơn `ASSIGNED` có `previous_booking_id` là đơn `CHECKED_IN` cùng giường (cùng điều kiện với `StayService.NOT_ROLLING_OVER`).
- `renewedSameBed`: chiều ngược lại, đơn đang ở đã có đơn `ASSIGNED` kỳ sau cùng giường.
- `reportDueAt`: `checkin_report_due_at`, chỉ khi đơn `CHECKED_IN` và chưa có biên bản `CHECK_IN`.
- `reviewDueAt`, `disputedAt`: chỉ khi `CHECKOUT_REVIEW`.
- `sharedDamages`: phần của đơn này > 0 trong đơn trả phòng **của người khác** đang `CHECKOUT_REVIEW`, khoản `PENDING`/`DISPUTED`. `dueAt` là hạn của đơn trả phòng đó. `disputed` = chính sinh viên này đã khiếu nại.

- [x] **Step 1: Viết `MyStaysIT`:**
  - `twoTerms_bothListed`: đang ở Fall, có giường khác ở Spring → thấy cả hai.
  - `checkedOut_stillListed`, `transferred_listed`.
  - `beforeWindow_notAllowedWithDate`, `windowOpen_allowed`, `rollover_notAllowed` (và đơn cũ có `renewedSameBed`).
  - `reportDue_untilSubmitted`; đơn do nhân viên nhận phòng hộ có `reportDueAt` trống.
  - `reviewDueAndDispute`; `roommateSeesOwnShareOnly`, người trả phòng không thấy phần của mình trong `sharedDamages`; khiếu nại rồi thì `disputed` đúng.
  - `otherStudent_seesNothingOfMine`; nhân viên gọi → 403.
  - `catalog_activeItemsAndLimits`: mục đã tắt không có, đổi `MIN_OVERVIEW_PHOTOS` thì thấy ngay.
- [x] **Step 2:** Chạy, đỏ. **Step 3:** Cài. **Step 4:** Xanh.
- [x] **Step 5:** Commit `feat(selfservice): API đơn ở và danh mục tài sản cho sinh viên`.

## Task 2: Backend, biên bản sinh viên tối đa 25 ảnh

**Files:** Modify `operations/FileStorage.java` (`requirePhotos`, `requireCapturedPhotos`); Test `selfservice/SelfCheckInIT.java`, `operations/CheckInIT.java`

**Interfaces:** `FileStorage.MAX_STUDENT_PHOTOS = 25`; `requirePhotos(ids)` vẫn 10, gọi sang bản có tham số `max`; `requireCapturedPhotos` dùng 25. `Catalog.maxPhotos` lấy hằng này.

- [x] **Step 1: Test:** `allSeventeenItemsDamaged_accepted` (17 ảnh mục + 2 toàn cảnh); `twentySixPhotos_rejected` (`TOO_MANY_PHOTOS`). Test 11 ảnh của nhân viên trong `CheckInIT` giữ nguyên và phải xanh.
- [x] **Step 2:** Đỏ → cài → xanh. Chạy thêm `SelfCheckOutIT`, `CapturePhotoIT`, `CheckoutReviewIT`.
- [x] **Step 3:** Commit `fix(selfservice): biên bản của sinh viên nhận tới 25 ảnh`.

## Task 3: App, in dấu ảnh và quyền camera

**Files:**
- Create: `mobile/lib/photo_stamp.dart`; Test: `mobile/test/photo_stamp_test.dart`, `mobile/test/rotated.jpg` (ảnh nhỏ có EXIF xoay 90°, tạo bằng gói `image`)
- Modify: `mobile/pubspec.yaml`, `mobile/android/app/src/main/AndroidManifest.xml`

**Interfaces:**
```dart
typedef StampJob = ({Uint8List jpeg, List<String> lines});
typedef StampedPhoto = ({Uint8List bytes, String sha256});
StampedPhoto stampPhoto(StampJob job); // gọi qua compute()
List<String> stampLines({required String studentCode, required String room, required String? itemCode,
    required DateTime now, required String kind, required String token});
```
- Các bước trong `stampPhoto`: giải mã → `bakeOrientation` → thu cạnh dài về 1.920 nếu lớn hơn → dải đen + chữ trắng `arial24` ở cạnh dưới → xóa EXIF → JPEG 85 → SHA-256 của đúng các byte đó, hex chữ thường.
- `stampLines` bỏ dấu tiếng Việt ở tên phòng. Ảnh toàn cảnh ghi `TOAN CANH`. Loại ghi `NHAN PHONG` / `TRA PHONG`.

Manifest: thêm `xmlns:tools`, `CAMERA`, `<uses-feature android:name="android.hardware.camera.any" android:required="false"/>`, `tools:replace` cho `WRITE_EXTERNAL_STORAGE`, `tools:node="remove"` cho `RECORD_AUDIO` và `READ_EXTERNAL_STORAGE`. Sau đó chạy lại "Lưu mã QR vào máy" trên A12 (máy chạy Android 10, vẫn cần quyền ghi ảnh).

- [x] **Step 1: Viết test:** dải dưới cùng đen và có điểm trắng, phần trên giữ nguyên; `rotated.jpg` ra đúng chiều; ảnh 4.000 điểm thu về 1.920, ảnh nhỏ không bị phóng; không còn EXIF; `sha256` khớp băm tính lại từ `bytes`, và hàm băm khớp giá trị chuẩn của `"abc"`; dòng dài nhất (mã mục 30 ký tự, mã chụp 32 ký tự) không tràn ảnh rộng 1.080.
- [x] **Step 2:** Đỏ → cài → xanh. `flutter build apk --debug` được.
- [x] **Step 3: Đo trên A12 ngay, đừng đợi tới cuối:** một màn thử tạm (không commit) chụp 5 ảnh ở `ResolutionPreset.veryHigh`, ghi thời gian từ lúc bấm tới lúc có ảnh đã in dấu. Mục tiêu dưới 3 giây. Quá thì hạ xuống `high` (1280×720) và đo lại. Ghi số đo vào kế hoạch này.

  **Đã đo 2026-12-12 trên A12 (SM-A125F, Android 10), bản profile arm64, mỗi dòng 5 ảnh.** Từ lúc bấm tới lúc ảnh đã in dấu và giải mã xong để hiện:

  | Mức | Chụp | In dấu + băm | Tổng | Ảnh ra |
  |---|---|---|---|---|
  | `veryHigh` 1080×1920 | 343–496 ms | 1.451–1.529 ms | **1.914–2.105 ms** | 178 KB |
  | `high` 720×1280 | 310–331 ms | 713–754 ms | 1.086–1.165 ms | 84 KB |

  Lúc đo máy nằm úp nên ảnh tối, ít chi tiết. Đo thêm riêng bước in dấu với ảnh tổng hợp nhiều chi tiết 1080×1920 (3 lần mỗi loại): file gốc 1,5 MB mất 2.164–2.223 ms; file gốc 2,8 MB (nhiễu nặng, khó gặp thật) mất 2.727–2.760 ms. Cộng khoảng 0,4 giây chụp thì ảnh thường dưới 3 giây, trường hợp xấu nhất khoảng 3,1 giây. **Giữ `veryHigh`.**

  **Khác kế hoạch:** (1) Gói camera viết bằng Kotlin, build lỗi "Could not close incremental caches" khi kho pub ở ổ C còn dự án ở ổ D; thêm `kotlin.incremental=false` vào `gradle.properties`. (2) Gói camera khai báo camera là bắt buộc; phải thêm `tools:replace="android:required"`. (3) Không gọi `bakeOrientation` riêng vì `decodeJpg` đã xoay ảnh (có test). (4) Dòng quá dài so với ảnh thì tự xuống dòng giữa các phần.
- [x] **Step 4:** Commit `feat(mobile): in dấu và băm ảnh, quyền camera`.

## Task 4: App, dữ liệu và lệnh

**Files:** Modify `lib/api_client.dart`, `lib/models.dart`, `lib/labels.dart`, `lib/student_store.dart`, `lib/session.dart`; Create `lib/record_draft.dart`; Test `api_client_test`, `models_test`, `labels_test`, `student_store_test`, `record_draft_test`, `login_test`; `test/support.dart` (kho giả hiện chỉ giữ **một** giá trị, phải đổi thành map); fixture mới lấy từ JSON thật của backend.

**Interfaces:**
- `ApiClient.upload(String path, {required Uint8List file, required Map<String,String> fields})` (multipart, hạn 60 giây) và `ApiClient.bytes(String path)` để xem ảnh. Cùng cách báo lỗi với `send`: tách phần xử lý phản hồi ra dùng chung.
- Model: `MyStay`, `SharedDamage`, `Catalog`, `CatalogItem`, `InspectionRecord`, `AppNotification`. Tên `Stay` đã dùng cho lịch sử đổi phòng, giữ nguyên.
- `StudentStore`: thêm `stays`, `notifications` vào `refreshAll`. Lệnh: `checkIn(id)`, `submitCheckIn(id, draft)`, `checkOut(id, draft)`, `markRead(id)`. Gọi riêng, không tải lại cả store: `doorCode()`, `catalog()`, `records(id)`, `captureToken(id, kind)`, `uploadPhoto(...)`, `photo(id)`.
- `RecordDraft(bookingId, kind, Map<String, ItemDraft> items, List<String> overview)`; `ItemDraft(condition, note, photoIds)`; `List<String> missing(Catalog)` trả các câu "còn thiếu…"; `toJson()` đúng thân yêu cầu của backend.

- [x] **Step 1: Test:**
  - `upload`: gửi đúng ba phần `file`, `token`, `sha256`, có token đăng nhập; 422 ra đúng câu; mất mạng ra `NETWORK` và chỉ gửi một lần; 401 thì mất phiên.
  - `missing`: thiếu mục, thiếu ghi chú (kể cả chỉ có khoảng trắng), thiếu ảnh mục hỏng, thiếu ảnh toàn cảnh, quá `maxPhotos`; đủ thì rỗng.
  - Nháp: lưu rồi đọc lại bằng nhau; sai đơn hoặc sai loại thì coi như không có; JSON hỏng thì bỏ qua; `logout` xóa cả token và nháp.
  - Danh mục đổi sau khi lưu nháp: mục không còn thì bỏ, mục mới là "chưa chọn".
  - `labels_test` đọc thêm enum `Condition` từ file Java.
- [x] **Step 2:** Đỏ → cài → xanh.
- [x] **Step 3:** Commit `feat(mobile): dữ liệu đơn ở, tải ảnh, bản nháp biên bản`.

## Task 5: App, tab Phòng, nhận phòng, mã cửa

**Files:** Modify `lib/screens/room.dart`, `lib/next_step.dart`, `lib/screens/home.dart`; Test `room_test`, `next_step_test`, `home_test`, `small_screen_test`

**Interfaces:** `nextStep(registration, invoices, room, stays)`.

- Thẻ theo bảng 4.2 của đặc tả. Đơn đang ở đứng trước. Đơn `CHECKED_OUT`, `TRANSFERRED` vào "Các lần ở trước"; `CANCELLED`, `NO_SHOW` không hiện.
- Không có đơn nào thì giữ ba trạng thái của lát 16 (chưa có phòng, đang chờ).
- Ở PR 1, `CHECKOUT_REVIEW` chỉ hiện nhãn và hạn. Nút trả lời thêm ở Task 10.
- "Việc tiếp theo": PR 1 thêm các dòng 3, 4, 6 của mục 4.1. Dòng 2 và 9 ở PR 2.
- Mã cửa: widget riêng, gọi `doorCode()` khi bấm, tự ẩn sau 30 giây, khi rời màn và khi app xuống nền.

- [x] **Step 1: Test:** tám dòng của bảng 4.2; hai đơn hai kỳ; nút Nhận phòng hỏi lại, thành công, `BED_STILL_OCCUPIED`, `TOO_EARLY`, mất mạng thì tải lại trước khi cho bấm tiếp; mã cửa không gọi API khi chưa bấm, ẩn sau 30 giây, phòng chưa có mã, 403 `DOOR_CODE_HIDDEN`; hai đơn đang ở chỉ một nút xem mã; "Việc tiếp theo" đúng thứ tự.
- [x] **Step 2:** Đỏ → cài → xanh. **Step 3:** Commit `feat(mobile): nhận phòng và mã cửa`.

## Task 6: App, chụp ảnh và biên bản

**Files:** Create `lib/screens/camera.dart`, `lib/screens/record.dart`; Test `record_test.dart`, thêm ca vào `small_screen_test.dart`

**Interfaces:** `typedef TakePhoto = Future<String?> Function(BuildContext context, {required MyStay stay, required String kind, String? itemCode});` trả mã ảnh đã tải lên, hoặc `null` khi người dùng bỏ. `RecordScreen` nhận hàm này, mặc định là màn camera thật.

Camera:
- Camera sau, `enableAudio: false`, nút đèn flash. App xuống nền thì giải phóng camera, quay lại thì mở lại. Hộp xin quyền cũng làm app "mất tiêu điểm": không được tạo vòng xin quyền lặp.
- Xin mã chụp lúc bấm chụp nếu chưa có hoặc còn dưới 30 giây. Chụp lại dùng tiếp mã còn hạn.
- Xem lại → "Dùng ảnh này" / "Chụp lại". Tải lỗi mạng thì giữ ảnh và có "Thử lại"; `CAPTURE_TOKEN_INVALID`, `PHOTO_HASH_MISMATCH` thì mời chụp lại.
- Xóa file tạm của gói `camera` sau khi đọc byte.

Biên bản: nhóm, "Tất cả Tốt" (chỉ điền mục chưa chọn, không ghi đè mục đã đánh hỏng), ghi chú, ảnh nhỏ tải qua `photo(id)`, dòng còn thiếu, hỏi lại trước khi nộp. Mỗi thay đổi lưu nháp. Nộp xong hoặc `RECORD_ALREADY_SUBMITTED` thì xóa nháp và chuyển sang chế độ xem.

- [x] **Step 1: Test widget** với `TakePhoto` giả: chưa đủ thì nút Nộp khóa và ghi còn thiếu gì; "Tất cả Tốt" không ghi đè; mục hỏng cần ghi chú và ảnh; bỏ chụp thì không thêm ảnh; nộp gửi đúng JSON; đóng rồi mở lại còn nguyên nháp; biên bản tự chốt giữa lúc làm; chế độ xem có nhãn "Tự chốt"; rộng 360, cỡ chữ 1,3 không tràn.
- [x] **Step 2:** Đỏ → cài → xanh.
- [x] **Step 3: Bằng tay trên A12** (backend máy dev): từ chối quyền rồi cho lại; khóa màn hình lúc đang mở camera; mở app khác rồi quay lại; tắt mạng lúc tải ảnh; để quá 5 phút rồi mới bấm dùng ảnh; xoay ngang máy. Kiểm tra thư viện ảnh **không** có ảnh nào mới.
- [x] **Step 4:** Commit `feat(mobile): biên bản có ảnh chụp trong app`.

## Task 7: App, trả phòng và thông báo

**Files:** Modify `lib/screens/room.dart`, `lib/screens/record.dart`, `lib/main.dart`; Create `lib/screens/notifications.dart`; Test `checkout_test.dart`, `notifications_test.dart`

- Trả phòng theo mục 4.6: màn giải thích hậu quả, cảnh báo khi `renewedSameBed`, cảnh báo khi còn `reportDueAt` (kèm nút đi nộp biên bản nhận trước), rồi `RecordScreen` loại `CHECK_OUT` có cột "lúc nhận". Đơn chuyển kỳ tự động không có biên bản nhận của chính nó: để trống, không báo lỗi.
- Chuông: số chưa đọc, danh sách, bấm vào đánh dấu đã đọc.

- [x] **Step 1: Test:** ba loại cảnh báo; bỏ giữa chừng thì không gửi gì; trả phòng xong thì thẻ là "Chờ kiểm tra" và không còn nút mã cửa; ở quá hạn vẫn trả được; mất mạng lúc gửi thì tải lại, không gửi lần hai; chuông đếm đúng, đánh dấu đọc lỗi thì không mất thông báo.
- [x] **Step 2:** Đỏ → cài → xanh. **Step 3:** Commit `feat(mobile): trả phòng và thông báo`.

## Task 8: Chạy thật, review, PR 1

- [x] Toàn bộ test backend, `flutter analyze`, `flutter test`, build APK debug.
- [x] Máy dev, profile `demo`, app trên A12 (phần trả phòng chạy trên máy ảo, xem kết quả bên dưới): nhận phòng → mã cửa → biên bản có một mục hỏng → trả phòng → nhân viên thấy ảnh ở màn kiểm tra phòng trên web. Thử thêm: giường còn người cũ; tua 25 giờ để biên bản tự chốt; ở quá hạn.
- [x] Kiểm tra trong database: `uploaded_files.sha256` khớp, `captured_at` có giá trị; "Kiểm tra toàn vẹn" đạt.
- [x] Review độc lập (tập trung: đường ảnh, bản nháp, lộ dữ liệu người khác). Sửa xong mở PR. **BA merge.**

**Kết quả 2026-12-12**

- Backend 641/641 (63 unit, 578 IT). App: `flutter analyze` sạch, 227 test xanh, APK debug build được.
- **Máy ảo Android 17** (camera giả lập), backend máy dev profile `demo`, đã đạt: nhận phòng → xem mã cửa → biên bản có "Giường: Hỏng" → trả phòng → nhân viên thấy ảnh ở màn kiểm tra phòng trên web. Từ chối quyền rồi cho lại; chuyển app; khóa máy; mất mạng lúc tải ảnh rồi thử lại; mã chụp hết hạn (tua 1 giờ); chụp ngang; đóng app vẫn còn nháp; giường còn người cũ; tua 25 giờ lúc đang chụp thì chuyển sang biên bản "Tự chốt"; trả phòng khi quá hạn; thông báo. Thư viện ảnh không có ảnh mới, không còn file ảnh tạm.
- Database: băm của file trên đĩa khớp `sha256`, `captured_at` có giá trị; "Kiểm tra toàn vẹn" đạt (46 dòng, 8 ảnh).
- **A12 (Android 10)**, bản debug mã ứng dụng riêng, cùng backend, đã đạt: nhận phòng, mã cửa; từ chối quyền rồi cho lại; chụp có đèn và không đèn; mất mạng lúc tải ảnh rồi thử lại; chuyển app (camera được nhả rồi mở lại); tắt màn hình thì camera được nhả; mã chụp hết hạn (tua 1 giờ); chụp ngang, ảnh lưu đúng chiều; nộp biên bản. Thư viện vẫn 883 ảnh, không còn file ảnh tạm. "Lưu mã QR vào máy" chạy được. "Kiểm tra toàn vẹn" chạy lại đạt với 12 ảnh.
- Xoay máy lúc camera đang mở: plugin chỉ đọc lại hướng khi cảm biến báo máy chuyển động. Xoay bằng cài đặt lúc máy nằm yên thì khung ngắm sai chiều; trên máy ảo, thêm một rung nhẹ là khung ngắm tự đúng. Ảnh lưu luôn đúng chiều, nên không sửa.
- Review độc lập: không có lỗi nghiêm trọng. Đã sửa 5 lỗi kèm test: bấm nộp lại trước khi tải xong trạng thái; "Chụp lại" dùng mã chụp có thể đã dùng; camera kẹt khi chưa có hồ sơ; camera cũ đóng muộn làm tắt camera mới; biểu mẫu còn mở khi đơn đã đổi trạng thái. Chạy thử sửa thêm: thông báo lỗi ép nhỏ ảnh, bàn phím bật lại sau khi chụp.

**Lệch kế hoạch**

- `kotlin.incremental=false`: build plugin camera lỗi khi pub cache ở C: và dự án ở D:.
- Hàm chụp ảnh `takePhoto` là biến thay được trong test, không phải tham số của màn. Màn camera có thêm test bằng camera giả (`camera_test.dart`, dev dependency `camera_platform_interface`).
- Nhận phòng xong ở lại tab Phòng (thẻ đổi trạng thái, có nút mã cửa), không mở màn riêng.
- Màn hậu quả khi trả phòng là file riêng `check_out.dart`. "Mời nhập số tài khoản" để PR 2 vì màn đó là Task 11.

**Để lại**

- Ghi chú 500 ký tự: app đếm ký tự nhìn thấy, máy chủ đếm UTF-16, nên ghi chú rất dài có emoji bị báo "Dữ liệu không hợp lệ".
- Javadoc của `requirePhotos` còn ghi "at most 10".
- `disputedAt` có giá trị cả khi chỉ bạn cùng phòng khiếu nại: cần để ý ở Task 10.

**Chưa kiểm tra:** trên A12: camera mở lại sau khi mở khóa máy, khung ngắm khi cầm tay xoay ngang, trả phòng (cả ba đã đạt trên máy ảo); biên bản có trên 10 ảnh trên web.

---

# PR 2 — Bảng kê, khiếu nại, tiền hoàn, phát hành

## Task 9: Backend, sinh viên xem kết quả kiểm tra

**Files:** Modify `selfservice/CheckoutReviewService.java` (`StudentSettlement`, `forStudent`), `operations/FileStorage.java` (`load`); Test `selfservice/CheckoutReviewIT.java`, `operations` test của quyền đọc file

**Interfaces:** `StudentSettlement` thêm cuối: `List<InspectionService.Item> items, List<String> photoIds`. `load` cho sinh viên đọc thêm ảnh trong `checkout_reviews.photo_paths` của đơn **của chính họ**.

- [x] **Step 1: Test:** người trả phòng thấy mục nhân viên thêm và tải được ảnh; bạn cùng phòng và sinh viên khác nhận 404 cho ảnh đó; nhân viên trả phòng hộ (ảnh nằm ở biên bản, `photoIds` rỗng) vẫn xem được qua biên bản; trước khi kiểm tra vẫn 409.
- [x] **Step 2:** Đỏ → cài → xanh, chạy thêm `RefundProgressIT`, `SelfServiceFlowIT`. **Step 3:** Commit `feat(selfservice): người trả phòng xem được mục và ảnh nhân viên xác nhận`.

**Thêm so với kế hoạch:** `StayView` có thêm `disputed` (chính sinh viên này đã khiếu nại). `disputedAt` có giá trị khi bất kỳ ai khiếu nại, đúng lúc máy chủ khóa "Đồng ý"; app cần cả hai để không nói sai là người trả phòng đã khiếu nại.

## Task 10: App, bảng kê, đồng ý, khiếu nại

**Files:** Create `lib/screens/settlement.dart`; Modify `lib/models.dart`, `lib/student_store.dart`, `lib/screens/room.dart`, `lib/next_step.dart`; Test `settlement_test.dart`, `next_step_test`, `room_test`

- Model `Settlement`, `StudentSettlement`. Trường quá hạn có thể `null` ở bảng kê cũ, đọc là 0.
- Lệnh `accept(id)`, `dispute(id, reason)`.
- Bảng kê và thẻ "Bồi thường đồ dùng chung" theo mục 4.7. "Việc tiếp theo" thêm dòng 2: bảng kê chưa khiếu nại, hoặc `sharedDamages` chưa khiếu nại; lấy hạn sớm nhất.

- [x] **Step 1: Test:** bảng kê đủ dòng, có hoàn tiền, có phần thành hóa đơn, bảng kê cũ thiếu trường; đồng ý có hỏi lại; `DISPUTE_OPEN`; khiếu nại 19 và 20 ký tự (tính sau khi cắt khoảng trắng); `DISPUTE_CLOSED`, `DISPUTE_ALREADY_OPEN`; đã khiếu nại thì ẩn hai nút; bạn cùng phòng khiếu nại qua **đơn của mình**; hết hạn trong lúc đang mở màn; ảnh nhân viên hiện được.
- [x] **Step 2:** Đỏ → cài → xanh. **Step 3:** Commit `feat(mobile): bảng kê trả phòng và khiếu nại`.

**Cách làm:** thẻ "Chờ xác nhận" ở tab Phòng có nút "Xem bảng kê" mở màn riêng; hai nút trả lời nằm ở màn đó. Dòng 2 của "Việc tiếp theo" hiện khi sinh viên **còn khiếu nại được** (chưa tự khiếu nại và chưa quá hạn), kể cả khi bạn cùng phòng đã khiếu nại. Khi chỉ bạn cùng phòng khiếu nại: ghi "Bạn cùng phòng đang khiếu nại", ẩn "Đồng ý" (máy chủ từ chối), giữ "Khiếu nại". Bạn cùng phòng đã trả phòng xong mà còn khoản chờ thì vẫn thấy thẻ bồi thường.

## Task 11: App, số tài khoản và tiến độ hoàn

**Files:** Create `lib/banks.dart`, `lib/screens/refund_account.dart`; Modify `lib/screens/settlement.dart`, `lib/screens/profile.dart`, `lib/student_store.dart`, `lib/next_step.dart`; Test `refund_test.dart`

- `banks.dart`: danh sách cố định `(bin, shortName, name)` của các ngân hàng `transferSupported` tại `https://api.vietqr.io/v2/banks`, ghi ngày lấy. Mã BIN lạ từ máy chủ thì hiện mã.
- Store tải thêm `/me/refund-account` (204 là chưa có) và `/me/refunds`.
- "Việc tiếp theo" dòng 9: còn khoản hoàn chưa chuyển và chưa có số tài khoản.
- Tiến độ 5 bước theo mục 4.8. Bước có `at` trống là chưa tới.

- [x] **Step 1: Test:** tìm ngân hàng không dấu ("viet" ra VietinBank); số tài khoản 5, 6, 20, 21 chữ số và có chữ; `REFUND_ACCOUNT_LOCKED`; sửa tài khoản đã có; tiến độ ở từng bước, lúc đang khiếu nại, thiếu số tài khoản; danh sách BIN không trùng và đều 6 số.
- [x] **Step 2:** Đỏ → cài → xanh. **Step 3:** Commit `feat(mobile): số tài khoản nhận hoàn và tiến độ`.

**Lệch kế hoạch:** danh sách có 49 ngân hàng, không phải 50: ViCasso dùng chung mã BIN 971022 với BaoKim nên bỏ ra (lấy ngày 12/12/2026). Dòng 9 tính cả tiền chuyển khoản thừa chưa hoàn, vì kế toán cũng chuyển vào số tài khoản này. Không có tiền hoàn thì bước 5 ghi "Không có tiền hoàn cần chuyển" và không đòi số tài khoản. Trả phòng xong mà chưa có số tài khoản thì màn biên bản mời nhập (phần PR 1 để lại).

## Task 12: Tài liệu và số phiên bản

**Files:** `mobile/pubspec.yaml` (`1.1.0+2`), `docs/TRIEN-KHAI.md`, `docs/demo/kich-ban-demo.md`

- `TRIEN-KHAI.md`: phát bản app mới, quyền camera, nhập mã cửa trước khi dùng.
- Kịch bản demo bước 10: web sinh viên không có nút "Đồng ý". Sửa thành đồng ý trên app bằng `MC170004`, hoặc tua 72 giờ. **Tua 72 giờ làm đổi số ngày ở bước 11**, nên phải chạy lại để lấy số đúng trước khi ghi. Không làm lại cả kịch bản: đó là việc của lát 18.

- [x] Sửa, đi thử bước 10–11 trên máy dev. Commit `docs: app tự phục vụ và bước 10 của kịch bản demo`.

**Đã đi thử cả hai cách ở bước 10** (từ dữ liệu mẫu qua bước 1–9): số tiền giống nhau; cách tua 72 giờ chỉ đổi ngày hoàn mặc định (22/01/2027) và SE200035 quá hạn 11 ngày thay vì 8. Hai số cũ ở bước 11 sai từ trước, đã sửa: cọc đã hoàn 500.000 (không phải 267.750), 10 hóa đơn quá hạn (không phải 9). Bản xem trước của nhân viên ghi hư hỏng chưa chia cho bạn cùng phòng (300.000 thay vì 75.000): lỗi có sẵn, không sửa ở PR này, kịch bản có ghi chú.

## Task 13: Chạy thật, review, PR 2

- [x] Toàn bộ test backend và app, build APK debug.
- [x] Máy dev: cả vòng ở mục 1 của đặc tả. Thêm: khiếu nại của người trả phòng, khiếu nại của bạn cùng phòng, quản lý quyết định trên web, kế toán đánh dấu đã chuyển → tiến độ đủ 5 bước.
- [x] Review độc lập, sửa, mở PR. **BA merge.**

**Kết quả:** backend 63 unit test và 581 test tích hợp, app 269 test, `flutter analyze` sạch, build APK debug được. Đã đi cả vòng trên máy ảo với backend và web thật: sinh viên trả phòng bằng camera, nhân viên ghi thêm đồ mất kèm ảnh, bạn cùng phòng rồi người trả phòng khiếu nại, quản lý giảm tiền, kế toán đánh dấu đã chuyển, tiến độ đủ 5 bước. Chưa thử trên A12.

**Review độc lập:** không có lỗi nghiêm trọng, 1 lỗi quan trọng đã sửa kèm test: bảng kê đổi mà tải lại chưa xong hoặc lỗi thì ẩn nút trả lời, để sinh viên không đồng ý theo số cũ. Sửa thêm nhãn bước 3 sau quyết toán thành "Có khiếu nại", vì giờ của bước này là lúc gửi khiếu nại.

**Để lại:**
- Bảng kê đổi đúng lúc sinh viên đang mở màn mà app chưa tải lại: "Đồng ý" vẫn chốt theo số mới. Muốn chặn hẳn thì API phải nhận phiên bản bảng kê.
- Nhân viên sửa tay tiền bồi thường: sinh viên không thấy lý do (API không trả). Món được miễn hoặc đã tính cho người trước vẫn nằm trong "Đồ bị tính là hỏng hoặc mất".
- Đơn trả phòng từ trước lát 13 không có bảng kê: màn tiến độ vẫn mời nhập số tài khoản dù có thể không còn tiền hoàn.
- Tiền hoàn do đổi phòng hoặc không đến nhận phòng chưa có màn tiến độ.
- Có sẵn từ trước, ở web: bản xem trước khi trả phòng tại quầy chưa chia tiền đồ dùng chung; màn quyết định khiếu nại không hiện ảnh nhân viên chụp lúc kiểm tra.

## Sau khi merge PR 2 (hỏi BA từng việc)

1. Sao lưu rồi deploy VPS (`TRIEN-KHAI.md`). Mốc demo riêng trước khi thử.
2. Build release đã ký trên máy dev, kiểm tra chữ ký trùng bản 1.0.0, chép lên `deploy/app/`. Cài đè lên bản cũ trên A12 và vẫn còn đăng nhập.
3. BA nhập mã cửa cho phòng thử. Đi cả vòng ở mục 1 với VPS, rồi phục hồi mốc demo.

## Đối chiếu đặc tả

| Đặc tả | Task |
|---|---|
| 4.1 Việc tiếp theo | 5 (dòng 3, 4, 6), 10 (dòng 2), 11 (dòng 9) |
| 4.2 Tab Phòng | 1, 5, 10 |
| 4.3 Nhận phòng, mã cửa | 5 |
| 4.4 Biên bản | 4, 6 |
| 4.5 Chụp ảnh | 3, 6 |
| 4.6 Trả phòng | 7 |
| 4.7 Bảng kê, khiếu nại | 9, 10 |
| 4.8 Số tài khoản, tiến độ | 11 |
| 4.9 Thông báo | 7 |
| 5 Quy tắc chung | 4, 5, 6 |
| 6.1 Backend | 1, 2, 9 |
| 6.2 App, phát hành | 3, 12, sau khi merge |
| 7 Chạy tay | 3, 6, 8, 13, sau khi merge |
