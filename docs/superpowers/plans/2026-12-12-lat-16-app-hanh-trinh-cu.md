# Lát 16 — App Flutter, hành trình cũ: Kế hoạch thực hiện

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sinh viên đi hết hành trình đăng nhập → khảo sát → giữ chỗ → trả tiền → xem phòng trên app Android, với `https://campusstay.bid`.

**Architecture:** `mobile/` là một app Flutter. `ApiClient` gọi HTTP và đổi mọi lỗi thành `ApiException` có câu tiếng Việt. `StudentStore` (một `ChangeNotifier`) giữ dữ liệu tải từ máy chủ và là nơi duy nhất tải lại hoặc hỏi lại mỗi 5 giây. Các màn chỉ đọc store và gọi lệnh của nó. Backend chỉ thêm thời hạn token cho app.

**Tech Stack:** Flutter 3.50.2 / Dart 3.14, `http` 1.7, `flutter_secure_storage` 11.2, `intl`, `flutter_localizations`, `gal` 3.0. Backend: Spring Boot 3 / Java 21.

**Spec:** [docs/superpowers/specs/2026-12-12-lat-16-app-hanh-trinh-cu.md](../specs/2026-12-12-lat-16-app-hanh-trinh-cu.md) (BA duyệt: 9.1 A, 9.2 A, 9.3 A, 9.4 B).

## Đã thử trước khi lập kế hoạch (2026-12-12)

App trống có đúng các thư viện trên build được trên máy dev: bản debug 167 MB (lần đầu 4 phút), bản release 42 MB. Bản release của mẫu dự án **không có quyền Internet**, và ký bằng khóa debug. Cả hai phải sửa ở Task 2 và Task 8.

## Global Constraints

- Câu chữ, nhãn và quy tắc ẩn hiện lấy từ web sinh viên (`frontend/src/pages/student/*`, `components/InvoiceDetail.tsx`, `api/types.ts`). Giao diện tiếng Việt, tên trong code tiếng Anh.
- Không thêm thư viện nào ngoài danh sách trên. Không sinh mã, không thư viện quản lý trạng thái.
- App không có nút giả lập chuyển khoản.
- Không tự gửi lại yêu cầu ghi. Không ghi token, mã OTP vào log.
- Không migration. Web không đổi.
- Commit bằng `tisou47`, không dòng attribution. Không commit khóa ký, `key.properties`, file APK.
- Lệnh trong `mobile/`: `flutter analyze`, `flutter test`. Backend (trong `backend/`): `./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false`.

## Quyết định khi lập kế hoạch (senior, BA kiểm tra)

1. **Một store cho cả app.** Trang chủ cần đơn, hóa đơn, phòng và khảo sát cùng lúc. Tách nhiều store thì phải đồng bộ giữa chúng.
2. **Hỏi lại mỗi 5 giây** khi có đơn chờ thanh toán, hoặc khi đang mở chi tiết một hóa đơn còn nợ (điện nước, bồi thường…). Web chỉ làm cho đơn đăng ký.
3. **Token đọc không được thì coi như chưa đăng nhập.** Kho khóa của Android có thể hỏng sau khi khôi phục máy; không được để app lỗi ngay lúc mở.
4. **Bản release thiếu khóa ký thì build phải dừng**, không âm thầm ký bằng khóa debug. Nếu không, bản cập nhật sau sẽ không cài đè được.
5. **App không tự xét hạn token** theo giờ điện thoại. Chỉ 401 từ máy chủ mới đưa về màn đăng nhập.
6. **APK không nằm trong image hay git.** Chép lên VPS vào `deploy/app/`, nginx đọc thư mục đó.
7. **Hủy bản 1.0 đã cài không làm được từ xa.** Bản vá phải tăng số build trong `pubspec.yaml` và người dùng tự tải lại.

## Cấu trúc `mobile/`

| File | Việc |
|---|---|
| `lib/main.dart` | Khởi động, theme `#F37021`, ngôn ngữ `vi`, chọn màn đăng nhập hay màn chính |
| `lib/api_client.dart` | HTTP, hạn 15 giây, `ApiException` |
| `lib/session.dart` | Token trong `flutter_secure_storage`, đăng nhập, đăng xuất |
| `lib/models.dart` | Đọc JSON thành lớp Dart |
| `lib/labels.dart` | Nhãn tiếng Việt của mọi trạng thái |
| `lib/format.dart` | Tiền, ngày giờ Việt Nam, đếm ngược |
| `lib/student_store.dart` | Dữ liệu, tải lại, hỏi lại mỗi 5 giây, lệnh ghi |
| `lib/next_step.dart` | Thẻ "Việc tiếp theo" |
| `lib/widgets.dart` | Thành phần dùng ở từ hai màn trở lên: thông báo lỗi có nút Thử lại, đếm ngược, dòng giờ demo, nhãn trạng thái |
| `lib/screens/…` | `login`, `home`, `profile`, `survey`, `registration`, `invoices`, `invoice_detail`, `room` |

---

## Task 1: Backend, token dài cho app

**Files:**
- Modify: `auth/AuthController.java`, `auth/OtpService.java`, `auth/JwtService.java`, `backend/src/main/resources/application.yml`
- Test: `auth/OtpIT.java`; sửa lời gọi constructor trong `auth/ReviewFixesTest.java`

**Interfaces:**
- `OtpVerifyRequest(studentCode, code, Boolean app)`; thiếu hoặc `null` là `false`.
- `OtpService.verify(String, String, boolean app)`.
- `JwtService(JwtEncoder, @Value("${app.jwt.ttl}") Duration, @Value("${app.jwt.app-ttl}") Duration)`, thêm `issueForApp(UserAccount)`.
- `application.yml`: `app.jwt.app-ttl: P30D`.

- [ ] **Step 1: Viết test trong `OtpIT`:**
  - `appLoginLastsThirtyDays`: gửi `"app":true` → `expiresAt` cách hiện tại 30 ngày (sai số 1 phút); gọi `/auth/me` được.
  - `webLoginStillEightHours`: không gửi `app`, và gửi `"app":false` → 8 giờ.
  - `lockedAccountRejectsAppToken`: lấy token dài, đặt `users.enabled = false` → `/me/profile` trả 401.
- [ ] **Step 2:** Chạy `OtpIT`, hai test đầu liên quan `app` đỏ.
- [ ] **Step 3:** Cài. **Step 4:** `OtpIT`, `AuthIT` và `ReviewFixesTest` xanh.
- [ ] **Step 5:** Commit `feat(auth): token 30 ngày cho app sinh viên`.

## Task 2: Khung app, gọi API, CI

**Files:**
- Create: `mobile/` bằng `flutter create --platforms=android --org bid.campusstay --project-name app mobile` (ra đúng mã `bid.campusstay.app`), `lib/api_client.dart`, `lib/format.dart`
- Modify: `mobile/android/app/src/main/AndroidManifest.xml`, `.github/workflows/ci.yml`
- Test: `mobile/test/api_client_test.dart`, `test/format_test.dart`

**Interfaces:**
- `class ApiException { int? status; String code; String message; }`; `code` là `NETWORK` khi không có phản hồi.
- `ApiClient(http.Client, {required String base, required String? Function() token, required void Function() onSessionLost})` với `get(path)`, `send(method, path, [body])`, trả JSON đã đọc hoặc `null` khi 204.
- `formatVnd(num)`, `formatVn(DateTime utc)` → `12/12/2026 05:31`, `formatDate(String isoDate)`, `formatCountdown(Duration)` → `2 ngày 03:04:05` hoặc `đã hết`.
- `ServerClock(DateTime serverNow)`: giữ giờ máy chủ và một `Stopwatch`, `now` = giờ máy chủ + thời gian đã trôi. Không đọc `DateTime.now()`, nên người dùng chỉnh giờ điện thoại cũng không ảnh hưởng.

Manifest của bản chính: thêm `INTERNET`, `WRITE_EXTERNAL_STORAGE` với `maxSdkVersion="29"`, `android:label="CampusStay"`, `android:allowBackup="false"`. Bản debug thêm `usesCleartextTraffic="true"`. Địa chỉ máy chủ: `String.fromEnvironment('API_BASE', defaultValue: 'https://campusstay.bid')`.

- [ ] **Step 1: Viết `api_client_test.dart`** với `MockClient`:
  - Mỗi dòng của bảng 5.3 đặc tả: `ApiError`, 401 đang dùng (gọi `onSessionLost`), 401 ở `/auth/otp/verify` (không gọi), 429 thân HTML, 502 thân HTML, 200 nhưng thân không phải JSON, `SocketException`, quá 15 giây.
  - Tiếng Việt có dấu đọc đúng khi `Content-Type` không ghi charset. Luôn giải mã `bodyBytes` bằng UTF-8.
  - `POST` gặp lỗi mạng chỉ gửi **một** lần.
- [ ] **Step 2: Viết `format_test.dart`**: tiền, đếm ngược (cùng ca với `countdown.test.ts`), `2026-12-11T22:31:38Z` → `12/12/2026 05:31` bất kể múi giờ máy.
- [ ] **Step 3:** Đỏ. **Step 4:** Cài, xanh.
- [ ] **Step 5: CI:** job `mobile` (ubuntu): checkout, Temurin 21, `subosito/flutter-action@v2` cố định `flutter-version: 3.50.2` và bật cache, rồi `flutter pub get`, `flutter analyze`, `flutter test`, `flutter build apk --debug`.
- [ ] **Step 6:** Commit `feat(mobile): khung app Flutter, lớp gọi API, CI`.

## Task 3: Phiên đăng nhập và màn đăng nhập

**Files:** Create `lib/session.dart`, `lib/screens/login.dart`, `lib/main.dart`; Test `test/login_test.dart`

**Interfaces:** `Session extends ChangeNotifier`: `load()`, `token`, `requestOtp(mssv)`, `verifyOtp(mssv, code)` (gửi `app: true`), `logout({String? notice})`. Kho lưu token truyền vào qua constructor để test thay được.

- [ ] **Step 1: Viết test:** MSSV trống không gửi; gửi mã xong sang bước nhập mã với câu thông báo của web; "Gửi lại" khóa 60 giây; mã phải đủ 6 số; sai mã ở lại màn và hiện câu của backend; đúng mã thì lưu token và vào màn chính; mở lại app có token thì vào thẳng; kho khóa ném lỗi khi đọc thì ra màn đăng nhập; 401 khi đang dùng thì về đăng nhập với "Phiên đăng nhập đã hết"; app vào nền rồi quay lại vẫn ở bước nhập mã.
- [ ] **Step 2:** Đỏ. **Step 3:** Cài, xanh.
- [ ] **Step 4:** Commit `feat(mobile): đăng nhập OTP`.

## Task 4: Dữ liệu, nhãn, store

**Files:** Create `lib/models.dart`, `lib/labels.dart`, `lib/student_store.dart`, `lib/next_step.dart`; Test `test/models_test.dart`, `test/labels_test.dart`, `test/student_store_test.dart`, `test/next_step_test.dart`, `test/fixtures/*.json`

**Interfaces:**
- Lớp theo đúng trường của `RegistrationView`, `ApplicationView`, `GroupView`, `InvoiceView`, `PaymentInfo`, `TransactionView`, `UtilityDetail`, `MyRoom`, `SurveyView`, `StudentView`, `ClockView`; chỉ khai trường app dùng. Trạng thái giữ dạng `String`, không đổi sang enum Dart, để giá trị lạ không làm hỏng việc đọc. Tiền và số đo đọc bằng `num`.
- `labels.dart`: bảng nhãn cho trạng thái đơn, loại đơn, trạng thái hóa đơn, kết quả giao dịch, trạng thái ở, giới tính, trạng thái học. `labelOf(map, value)` trả "Trạng thái khác, hãy cập nhật ứng dụng" khi không có. Hóa đơn hủy mà đã trả tiền là "Đã hủy — hoàn tiền".
- `StudentStore`: `refreshAll()`, `refreshPayment()` (đơn + hóa đơn), `hold(roomTypeId, group)`, `renew()`, `cancel(id)`, `joinGroup(id, …)`, `leaveGroup(id)`, `saveSurvey(answers)`, `watchInvoice(id)` / `unwatchInvoice()`, `busy`.
- `NextStep nextStep(StudentStore)` theo đúng thứ tự 6 trường hợp ở mục 4.2 đặc tả.

Fixture lấy từ **phản hồi thật** của backend chạy profile `demo` trên máy dev, không tự gõ.

- [ ] **Step 1: Viết `labels_test.dart`:** đọc `../backend/src/main/java/…/ApplicationStatus.java`, `ApplicationType.java`, `InvoiceStatus.java`, `TransactionResult.java`, `AcademicStatus.java`; với trạng thái ở thì đọc ràng buộc `bookings_status_check` mới nhất trong `db/migration`. Mọi mã phải có nhãn, và danh sách đọc được không rỗng.
- [ ] **Step 2: Viết `models_test.dart`:** đọc mọi fixture; trạng thái lạ không lỗi; `payment`, `group`, `renewal`, `term` là `null` không lỗi.
- [ ] **Step 3: Viết `student_store_test.dart`** bằng `testWidgets` (có sẵn thời gian giả, không cần thêm thư viện): có đơn chờ thanh toán thì hỏi lại mỗi 5 giây; hết chờ thì ngừng; app vào nền thì ngừng; quay lại thì tải ngay; `watchInvoice` với hóa đơn còn nợ cũng hỏi lại. Lệnh ghi lỗi mạng thì gọi `refreshAll()` và **không** gửi lại. Đang `busy` thì lệnh ghi thứ hai bị bỏ qua. Đăng xuất thì xóa dữ liệu và ngừng hỏi.
- [ ] **Step 4: Viết `next_step_test.dart`:** 6 trường hợp và thứ tự ưu tiên khi khớp nhiều trường hợp.
- [ ] **Step 5:** Đỏ. **Step 6:** Cài, xanh.
- [ ] **Step 7:** Commit `feat(mobile): dữ liệu, nhãn và cập nhật tự động`.

## Task 5: Khung 4 tab, Trang chủ, Hồ sơ, Khảo sát

**Files:** Create `lib/widgets.dart`, `lib/screens/home.dart`, `profile.dart`, `survey.dart`; Modify `lib/main.dart`; Test `test/home_test.dart`, `test/survey_test.dart`

- [ ] **Step 1: Viết test:** bấm "Việc tiếp theo" tới đúng tab; dòng "Giờ demo" chỉ hiện khi `demo` là `true`; tải lỗi thì có nút Thử lại; kéo xuống thì tải lại; khảo sát thiếu câu không gửi và chỉ ra câu thiếu; sửa khảo sát hiện sẵn câu trả lời cũ; câu mới có chữ "câu mới"; lưu xong tình trạng trên Trang chủ đổi theo; đăng xuất về màn đăng nhập.
- [ ] **Step 2:** Đỏ. **Step 3:** Cài, xanh.
- [ ] **Step 4:** Commit `feat(mobile): trang chủ, hồ sơ, khảo sát`.

## Task 6: Đăng ký

**Files:** Create `lib/screens/registration.dart`; Test `test/registration_test.dart`

Quy tắc ẩn hiện chép đúng `RegistrationPage.tsx`: không có kỳ mở; ngoài đợt; đợt gia hạn (giữ được giường, không giữ được, không thuộc diện); đợt đăng ký mới; đã có đơn.

- [ ] **Step 1: Viết test:** năm trường hợp trên; hết suất thì khóa nút; không đủ điều kiện thì khóa nút; giữ chỗ một mình, tạo nhóm, vào nhóm bằng mã (tự viết hoa, đủ 6 ký tự mới bấm được); lỗi `QUOTA_EXHAUSTED` hiện câu của backend và số suất tải lại; `ALREADY_APPLIED` thì hiện đơn đang có; hủy đơn phải xác nhận; rời nhóm; hết giờ giữ chỗ thì tự tải lại; đơn trả muộn hiện câu hoàn tiền.
- [ ] **Step 2:** Đỏ. **Step 3:** Cài, xanh.
- [ ] **Step 4:** Commit `feat(mobile): đăng ký phòng, gia hạn, nhóm`.

## Task 7: Hóa đơn, thanh toán, phòng

**Files:** Create `lib/screens/invoices.dart`, `invoice_detail.dart`, `room.dart`; Test `test/invoice_test.dart`, `test/room_test.dart`, `test/small_screen_test.dart`

Phần thanh toán là một widget dùng ở cả chi tiết hóa đơn và đơn đăng ký. Lưu QR: tải ảnh từ `payment.qrUrl` một lần bằng `http`, dùng chính các byte đó để hiện và để lưu bằng `Gal.putImageBytes`.

- [ ] **Step 1: Viết test hóa đơn:** còn nợ, trả một phần, trả đủ, hủy có hoàn tiền; sao chép số tài khoản, số tiền (chỉ chữ số), nội dung; lưu QR thành công và bị từ chối quyền; ảnh QR lỗi thì vẫn còn đủ thông tin chuyển khoản và nút lưu bị ẩn; trả xong thì tự thành "Đã thanh toán" và QR biến mất; hóa đơn điện nước hiện đủ số dùng, định mức, vượt, số đêm, phần của bạn; **không có nút giả lập** dù `simulateEnabled` là `true`.
- [ ] **Step 2: Viết test phòng:** `NONE`, `WAITING`, `ALLOCATED` với từng trạng thái ở, không có bạn cùng phòng, có lịch sử đổi phòng.
- [ ] **Step 3: Viết `small_screen_test.dart`:** mọi màn ở bề rộng 360 và cỡ chữ 1,3 không báo tràn.
- [ ] **Step 4:** Đỏ. **Step 5:** Cài, xanh.
- [ ] **Step 6:** Commit `feat(mobile): hóa đơn, mã QR, phòng của tôi`.

## Task 8: Bản phát hành và nơi tải

**Files:**
- Modify: `mobile/android/app/build.gradle.kts`, `docker-compose.prod.yml`, `deploy/nginx/default.conf`, `docs/TRIEN-KHAI.md`, `README.md`
- Create: `deploy/app/.gitignore` (bỏ qua mọi file trừ chính nó, để thư mục có sẵn sau `git pull`)

- **Gradle:** đọc `android/key.properties`. Có thì ký bản release bằng khóa đó. Không có mà build release thì dừng với câu "Thiếu android/key.properties, xem docs/TRIEN-KHAI.md".
- **Compose:** nginx thêm `./deploy/app:/usr/share/nginx/app:ro`.
- **nginx:** `location /app/` với `root /usr/share/nginx`, `try_files $uri =404`, kiểu `application/vnd.android.package-archive`, `Cache-Control: no-store` (Cloudflare giữ lại file `.apk` theo mặc định). `add_header` trong `location` làm mất các header chung, nên phải ghi lại chúng.
- **Tài liệu:** tạo khóa và cất bản sao, viết `key.properties`, tăng số build, build release, chép lên VPS, in mã QR, cài trên điện thoại, đổi email sinh viên mẫu để nhận OTP.

- [ ] **Step 1:** Build release khi chưa có `key.properties` → phải dừng đúng câu trên.
- [ ] **Step 2:** Thử bằng một khóa tạm trong thư mục tạm: build được, `apksigner verify --print-certs` ra đúng khóa tạm, manifest gộp có `INTERNET`. Xóa khóa tạm.
- [ ] **Step 3:** Chạy nginx của bản prod trên máy dev (`nginx -t` và `curl -I`): APK có đúng kiểu và đủ header; tên file không có thì 404 chứ không trả trang web; `/` và `/api/` không đổi.
- [ ] **Step 4:** Commit `feat(deploy): ký bản release và nơi tải APK`.

## Task 9: Chạy thật, review, PR

- [ ] **Step 1: Máy ảo + backend máy dev**, profile `demo`, OTP lấy ở Mailpit, `API_BASE=http://10.0.2.2:8080`. Dùng database riêng, không xóa dữ liệu dev của BA. Đi theo bước 2, 3, 5 của `docs/demo/kich-ban-demo.md` bằng app: sinh viên A gia hạn, sinh viên B giữ chỗ và tạo nhóm, một sinh viên khác vào nhóm, quản lý xếp phòng. Chuyển khoản giả lập bằng web (quản lý → **Thanh toán** → mở hóa đơn). Chụp màn hình từng bước.
- [ ] **Step 2:** Tắt mạng máy ảo đúng lúc bấm "Giữ chỗ", bật lại → database có đúng một đơn.
- [ ] **Step 3:** Thêm vào `docs/demo/kich-ban-demo.md` cách làm bước 2–3 bằng app.
- [ ] **Step 4:** Review cả nhánh một lần. Sửa lỗi Critical/Important, mỗi lỗi có test đỏ trước.
- [ ] **Step 5:** `./mvnw verify` một lần thường và một lần `-Dfailsafe.runOrder=reversealphabetical`; `npx vitest run`, `npm run build`; `flutter analyze`, `flutter test`.
- [ ] **Step 6:** Push, mở một PR vào `main`. Không merge, không deploy: hỏi BA.

## Sau khi merge (BA có mặt, hỏi từng việc)

1. BA tự tạo khóa ký, cất bản sao, viết `key.properties`.
2. Build release, deploy, chép APK lên VPS.
3. Sao lưu VPS, BA đổi email một sinh viên sang hộp thư thật, đi hết mục 1 đặc tả trên điện thoại thật. **Lát 16 chỉ tính là xong sau bước này.**

## Đối chiếu đặc tả

| Đặc tả | Task |
|---|---|
| 4.1 Đăng nhập, 5.4 token | 1, 3 |
| 4.2, 4.3 Trang chủ, khảo sát | 4, 5 |
| 4.4 Đăng ký | 6 |
| 4.5 Hóa đơn, 4.6 Phòng | 7 |
| 5.1 Giờ, 5.2 Gọi API, 5.3 Lỗi | 2, 4 |
| 6 CI, chữ ký, 9.3 nơi tải | 2, 8 |
| 7 Chạy tay | 9 và "Sau khi merge" |
