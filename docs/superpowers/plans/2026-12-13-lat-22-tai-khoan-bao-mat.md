# Lát 22 (PR 1): tài khoản nhân viên, thu hồi phiên, OTP, giới hạn IPv6, script bảo mật — Kế hoạch

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mỗi nhân viên có tài khoản riêng do quản trị cấp; mọi token cũ bị thu hồi được; OTP không lộ MSSV; nginx đếm theo dải IPv6; có script kiểm thử bảo mật chạy được trên máy dev.

**Architecture:** Thêm cột vào `users` (V18) và claim `ver`/`pcr` vào JWT. Bộ lọc JWT kiểm `ver` mỗi yêu cầu bằng một truy vấn khóa chính. Quản lý tài khoản là một service và controller mới trong gói `auth`. Web thêm hai trang. PR 2 (chạy trên VPS) có kế hoạch riêng sau khi PR 1 đã triển khai.

**Tech Stack:** Spring Boot 4, Spring Security resource server (Nimbus HS256), JdbcClient/JPA, Flyway, Testcontainers; React + Ant Design + Vitest; nginx; bash + curl.

**Spec:** [docs/superpowers/specs/2026-12-13-lat-22-tai-khoan-bao-mat.md](../specs/2026-12-13-lat-22-tai-khoan-bao-mat.md)

## Global Constraints

- Chỉ thêm API, không đổi hay xóa trường của API cũ (app 1.2.1 không tự cập nhật).
- Mỗi yêu cầu một kết nối database; kiểm token vẫn là **một** truy vấn theo khóa chính.
- Ghi nhật ký qua `AuditService.record(...)` (cần transaction đang mở); **không** ghi mật khẩu, mật khẩu tạm hay mã băm vào nhật ký, log hay email gửi người khác.
- Email gửi ở nền qua `BackgroundMail`; mẫu theo `StayMailer`, `from` = `${app.otp.mail-from}`.
- Lỗi dạng `ApiError {code, message, details}` qua `BusinessException`; thông báo tiếng Việt.
- Giá trị cố định: mật khẩu tạm sống `PT72H` (`app.accounts.temp-password-ttl`); mật khẩu mới tối thiểu 10 ký tự, khác mật khẩu tạm, khác email; mật khẩu tạm 12 ký tự ngẫu nhiên (`SecureRandom`, bỏ ký tự dễ nhầm `0O1lI`).
- Vai trò nhân viên gán được: `DORM_STAFF`, `DORM_MANAGER`, `ACCOUNTANT`, `SUPER_ADMIN`. Không bao giờ gán `STUDENT` qua API này.
- Commit bằng `tisou47`, không thêm dòng ghi công.

**Lệnh test:**
- Một IT: `cd backend && ./mvnw -q verify -Dit.test=<Lớp> -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`
- Toàn bộ backend: `cd backend && ./mvnw -q verify`
- Web: `cd frontend && npm test && npm run lint`

## Review Focus

1. **Token cũ không có `ver` sau khi triển khai** (phiên app 30 ngày đang có thật): phải bị 401 chứ không được lọt qua như `ver = 0`. Test ở Task 1.
2. **Token mật khẩu tạm gọi API ngoài nhóm cho phép** (ví dụ `/api/v1/admin/students`, `/api/v1/files/...`): phải 403 `PASSWORD_CHANGE_REQUIRED`, không được dùng như token thường. Test ở Task 2.
3. **Hai quản trị cùng khóa nhau hoặc cùng bỏ vai trò quản trị của nhau một lúc**, khiến không còn quản trị nào: phải luôn còn ít nhất một. Test đồng thời ở Task 3.
4. **Đổi email trùng hoa thường** (`A@fpt.edu.vn` với `a@fpt.edu.vn`): bị từ chối là trùng. Test ở Task 3.
5. **Sinh viên dùng API tài khoản** hoặc quản trị gọi khóa một `id` của tài khoản sinh viên: 403 với sinh viên, 404 với id sinh viên. Test ở Task 3.

---

### Task 1: Số phiên bản token (61, 81, spec 4)

**Files:**
- Create: `backend/src/main/resources/db/migration/V18__staff_accounts.sql`
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/auth/UserAccount.java`, `UserAccountRepository.java`, `JwtService.java`, `SecurityConfig.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/TokenVersionIT.java`

**Interfaces:**
- Produces:
  - Cột `users`: `full_name VARCHAR(100) NULL`, `token_version INT NOT NULL DEFAULT 0`, `password_change_required BOOLEAN NOT NULL DEFAULT FALSE`, `temp_password_expires_at TIMESTAMPTZ NULL`, `last_login_at TIMESTAMPTZ NULL`.
  - `UserAccount`: getter/setter cho các cột trên; `void bumpTokenVersion()`.
  - `UserAccountRepository.existsByIdAndEnabledTrueAndTokenVersion(Long id, int tokenVersion)`.
  - JWT có claim `ver` (int) = `user.getTokenVersion()` lúc phát.

- [ ] **Step 1: Viết test hỏng**

```java
class TokenVersionIT extends IntegrationTest {
    @Test void tokenWithoutVer_isRejected()            // ký tay một JWT hợp lệ thiếu claim ver bằng JwtEncoder → GET /api/v1/auth/me trả 401
    @Test void bumpingVersion_rejectsOldToken()        // phát token, user.bumpTokenVersion() + save → token cũ 401, token mới phát sau đó 200
    @Test void lockThenUnlock_doesNotRevivePhoneToken() // phát issueForApp, khóa (bump + enabled=false), mở (bump + enabled=true) → token app cũ 401
    @Test void freshToken_carriesCurrentVersion()      // set token_version = 3, phát token → decode thấy ver == 3, /auth/me 200
}
```

- [ ] **Step 2: Chạy, thấy hỏng**

Run: lệnh một IT với `TokenVersionIT`. Expected: FAIL (cột/claim chưa có).

- [ ] **Step 3: Cài đặt**

Migration thêm 5 cột. `JwtService.issue` thêm `.claim("ver", user.getTokenVersion())`. `SecurityConfig.enabledUsersOnly`: đọc `jwt.getClaim("ver")`; thiếu thì từ chối (`DisabledException`); có thì gọi `existsByIdAndEnabledTrueAndTokenVersion`.

- [ ] **Step 4: Chạy test, rồi toàn bộ backend**

Expected: `TokenVersionIT` PASS; `./mvnw -q verify` xanh (helper `bearer()` của `IntegrationTest` vẫn chạy vì token phát qua `JwtService`).

- [ ] **Step 5: Commit** — `feat(auth): số phiên bản token, thu hồi mọi phiên cũ (lát 22, lỗi 61, 81)`

### Task 2: Mật khẩu tạm, đổi mật khẩu, đăng xuất mọi máy (spec 3.2, 4.1)

**Files:**
- Modify: `auth/AuthService.java`, `auth/AuthController.java`, `auth/SecurityConfig.java`, `backend/src/main/resources/application.yml` (`app.accounts.temp-password-ttl: PT72H`)
- Create: `auth/Passwords.java` (sinh mật khẩu tạm, kiểm mật khẩu mới)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/PasswordChangeIT.java`

**Interfaces:**
- Consumes: Task 1 (`token_version`, `password_change_required`, `temp_password_expires_at`, `last_login_at`, `bumpTokenVersion()`).
- Produces:
  - `Passwords.temporary(): String` (12 ký tự) và `Passwords.checkNew(String newPassword, String email, String currentHash, PasswordEncoder enc)` ném `BusinessException(422, "WEAK_PASSWORD", …)`.
  - JWT claim `pcr: true` khi `password_change_required`. Token như vậy chỉ được nhận quyền `PASSWORD_CHANGE`, không có `ROLE_*`.
  - `LoginResult` và `UserView` thêm `boolean passwordChangeRequired` (chỉ thêm trường).
  - `POST /api/v1/auth/change-password` body `{currentPassword, newPassword}` → 200 `LoginResult` (token mới).
  - `POST /api/v1/auth/logout-all` → 204, tăng `token_version`.

- [ ] **Step 1: Viết test hỏng**

```java
class PasswordChangeIT extends IntegrationTest {
    @Test void tempPasswordLogin_returnsRestrictedToken()   // login → passwordChangeRequired true; GET /api/v1/auth/me 200; GET /api/v1/admin/students 403 code PASSWORD_CHANGE_REQUIRED
    @Test void expiredTempPassword_isRefused()               // temp_password_expires_at = now-1s → login 401 code TEMP_PASSWORD_EXPIRED
    @Test void changePassword_clearsFlag_andRevokesOldTokens() // đổi thành "Matkhau@2026" → 200, token mới gọi /admin/students theo vai trò 200; token cũ 401; cờ = false; temp_password_expires_at = null
    @Test void changePassword_rejectsWeak()                  // "short" → 422 WEAK_PASSWORD; = email → 422; = mật khẩu tạm → 422
    @Test void changePassword_needsCurrentPassword()         // sai currentPassword → 401 INVALID_CREDENTIALS, token_version không đổi
    @Test void logoutAll_revokesEveryToken()                 // hai token web + một token app của cùng tài khoản → logout-all 204 → cả ba 401
    @Test void login_setsLastLoginAt()
    @Test void changePassword_isAudited_withoutSecrets()     // audit_log có PASSWORD_CHANGE; before/after không chứa chuỗi mật khẩu hay "$2a$"
}
```

- [ ] **Step 2: Chạy, thấy hỏng.** Expected: FAIL.

- [ ] **Step 3: Cài đặt**

`AuthService.login`: kiểm mật khẩu như cũ (giữ `dummyHash`); nếu `password_change_required` và `temp_password_expires_at` đã qua (giờ thật, như `JwtService`) → 401 `TEMP_PASSWORD_EXPIRED` "Mật khẩu tạm đã hết hạn. Nhờ quản trị đặt lại."; cập nhật `last_login_at`. Việc ghi này làm `login` không còn `readOnly`. `SecurityConfig`: bộ chuyển đổi JWT cấp `PASSWORD_CHANGE` thay cho vai trò khi `pcr` là true; `/api/v1/auth/me`, `/change-password`, `/logout-all` chỉ cần `authenticated()`; mọi đường khác từ chối quyền `PASSWORD_CHANGE`; `accessDeniedHandler` trả `PASSWORD_CHANGE_REQUIRED` "Bạn cần đổi mật khẩu trước khi tiếp tục" khi người gọi có quyền `PASSWORD_CHANGE`. Đổi mật khẩu và logout-all ghi audit `PASSWORD_CHANGE`, `LOGOUT_ALL` với `AuditTarget.account(id)` (thêm vào `AuditTarget`), before/after chỉ chứa `{"tokenVersion": n}`.

- [ ] **Step 4: Chạy test** — Expected: PASS; `AuthIT`, `OtpIT` vẫn PASS.

- [ ] **Step 5: Commit** — `feat(auth): mật khẩu tạm, đổi mật khẩu, đăng xuất mọi máy (lát 22)`

### Task 3: API quản lý tài khoản nhân viên (T1, spec 3.1)

**Files:**
- Create: `auth/AccountService.java`, `auth/AccountController.java`, `auth/AccountMailer.java`
- Modify: `auth/UserAccountRepository.java`, `audit/AuditTarget.java` (nếu Task 2 chưa thêm `account`), `frontend/src/lib/auditLabels.ts`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/AccountAdminIT.java`

**Interfaces:**
- Consumes: `Passwords.temporary()`, `bumpTokenVersion()`, cột Task 1.
- Produces (mọi đường dưới `@PreAuthorize("hasRole('SUPER_ADMIN')")`, chỉ tài khoản `student_id IS NULL`; id của tài khoản sinh viên → 404 `ACCOUNT_NOT_FOUND`):
  - `GET /api/v1/admin/accounts` → `List<AccountView>`; `AccountView(long id, String email, String fullName, Set<Role> roles, boolean enabled, boolean passwordChangeRequired, Instant lastLoginAt)`.
  - `POST /api/v1/admin/accounts` body `{email, fullName, roles}` → 201 `AccountView`; email trùng → 409 `EMAIL_TAKEN`; vai trò rỗng hoặc có `STUDENT` → 422 `INVALID_ROLES`.
  - `PATCH /api/v1/admin/accounts/{id}` body `{fullName?, roles?}` → `AccountView`; đổi vai trò thì bump.
  - `POST /api/v1/admin/accounts/{id}/lock`, `/unlock`, `/reset-password` → `AccountView`; đều bump.
  - Audit action: `ACCOUNT_CREATE`, `ACCOUNT_UPDATE`, `ACCOUNT_LOCK`, `ACCOUNT_UNLOCK`, `ACCOUNT_RESET_PASSWORD`; nhãn tiếng Việt trong `AUDIT_ACTION_LABELS`: "Tạo tài khoản", "Sửa tài khoản", "Khóa tài khoản", "Mở khóa tài khoản", "Đặt lại mật khẩu", cùng `PASSWORD_CHANGE` "Đổi mật khẩu", `LOGOUT_ALL` "Đăng xuất mọi máy".

- [ ] **Step 1: Viết test hỏng**

```java
class AccountAdminIT extends IntegrationTest {
    @Test void create_mailsTempPassword_andForcesChange()   // 201; mail tới email mới, chứa mật khẩu tạm và "campusstay.bid", không chứa "token"; login bằng mật khẩu đó → passwordChangeRequired true
    @Test void create_rejectsDuplicateEmailIgnoringCase()   // "A.B@fpt.edu.vn" rồi "a.b@FPT.edu.vn" → 409 EMAIL_TAKEN
    @Test void create_rejectsStudentRoleOrNone()            // [] và [STUDENT] → 422 INVALID_ROLES
    @Test void onlySuperAdmin()                             // DORM_MANAGER, ACCOUNTANT, STUDENT gọi GET → 403; không token → 401
    @Test void studentAccountId_isNotFound()                // lock id của tài khoản sinh viên → 404 ACCOUNT_NOT_FOUND
    @Test void lock_revokesTokens_unlock_doesNotReviveThem()
    @Test void roleChange_takesEffectImmediately()          // bỏ ACCOUNTANT khỏi một người → token cũ 401; token mới không gọi được API kế toán
    @Test void resetPassword_mailsNewTemp_andRevokes()
    @Test void cannotLockSelf_orLastAdmin_orDropLastAdminRole() // 422 LAST_ADMIN / SELF_LOCK
    @Test void twoAdminsLockingEachOther_concurrently_leavesOne() // hai luồng, mỗi quản trị khóa người kia → đúng một thành công
    @Test void everyAction_isAudited_withoutSecrets()
    @Test void list_excludesStudents()
}
```

- [ ] **Step 2: Chạy, thấy hỏng.** Expected: FAIL.

- [ ] **Step 3: Cài đặt**

Kiểm "luôn còn một quản trị" trong cùng transaction với `SELECT … FROM users WHERE student_id IS NULL AND enabled AND 'SUPER_ADMIN' = ANY(roles) FOR UPDATE`, khóa các dòng quản trị trước khi đổi, để hai yêu cầu đồng thời xếp hàng. Mật khẩu tạm: lưu băm BCrypt vào `password_hash`, `password_change_required = true`, `temp_password_expires_at = now + ttl`. `AccountMailer.sendTemporaryPassword(String email, String fullName, String tempPassword)`: tiêu đề "Tài khoản CampusStay của bạn", nội dung nêu email đăng nhập, mật khẩu tạm, hạn 72 giờ, địa chỉ `https://campusstay.bid`, lời nhắc kiểm thư mục Spam. Thêm nhãn audit vào `auditLabels.ts` (test `auditLabels.test.ts` đọc nguồn Java và sẽ đòi).

- [ ] **Step 4: Chạy test** — Expected: `AccountAdminIT` PASS; `cd frontend && npm test` PASS.

- [ ] **Step 5: Commit** — `feat(auth): quản trị tạo, khóa, đặt lại mật khẩu tài khoản nhân viên (lát 22, T1)`

### Task 4: OTP không lộ MSSV (16)

**Files:**
- Modify: `auth/OtpService.java:76-97`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/OtpTimingIT.java`

**Interfaces:** không đổi API.

- [ ] **Step 1: Viết test hỏng**

```java
class OtpTimingIT extends IntegrationTest {
    @MockitoSpyBean PasswordEncoder encoder;
    @Test void unknownStudentCode_hashesOnce()   // request("XX999999") → verify(encoder, times(1)).encode(any())
    @Test void lockedAccount_hashesOnce()
    @Test void knownStudent_hashesOnce()         // giữ hành vi cũ: đúng một lần
}
```

- [ ] **Step 2: Chạy, thấy hỏng.** Expected: hai test đầu FAIL (0 lần).

- [ ] **Step 3: Cài đặt** — nhánh `userId.isEmpty()` gọi `encoder.encode` một mã giả trước khi `return`. Nhánh bị giới hạn tần suất giữ nguyên (đều là tài khoản có thật, không lộ gì).

- [ ] **Step 4: Chạy test** — Expected: PASS; `OtpIT` PASS.

- [ ] **Step 5: Commit** — `fix(auth): OTP băm cả khi MSSV không có, không lộ MSSV qua thời gian (lỗi 16)`

### Task 5: Giới hạn tần suất theo /64 (H6)

**Files:**
- Modify: `deploy/nginx/default.conf:4-6`

- [ ] **Step 1: Thêm `map`**

```nginx
# IPv6: gộp theo /64 (4 nhóm đầu), IPv4 giữ nguyên, để đổi địa chỉ trong cùng dải không né được giới hạn.
map $remote_addr $limit_key {
    "~^(?<p>[0-9a-fA-F]{1,4}:[0-9a-fA-F]{0,4}:[0-9a-fA-F]{0,4}:[0-9a-fA-F]{0,4}):" $p;
    default $remote_addr;
}
```
Ba `limit_req_zone` đổi `$binary_remote_addr` thành `$limit_key`. Regex phải chạy đúng với địa chỉ rút gọn `::` ngay trong 4 nhóm đầu (ví dụ `2001:db8::1`): nếu không khớp được thì rơi về `default`, tức là đếm theo từng địa chỉ như cũ, không hỏng; ghi rõ giới hạn này trong comment.

- [ ] **Step 2: Kiểm cú pháp**

Run: `docker run --rm -v "$PWD/deploy/nginx:/etc/nginx/conf.d:ro" nginx:1.27-alpine nginx -t`
Expected: `syntax is ok` và `test is successful`.

- [ ] **Step 3: Kiểm hành vi** — dựng nginx dev có IPv6, gửi 11 yêu cầu login từ hai địa chỉ cùng /64 → yêu cầu thứ 11 nhận 429. Nếu Docker máy dev không bật IPv6, ghi rõ "chưa kiểm hành vi, chỉ kiểm cú pháp" trong mô tả PR.

- [ ] **Step 4: Commit** — `fix(deploy): giới hạn tần suất gộp IPv6 theo dải /64 (H6)`

### Task 6: Web: trang Tài khoản, Đổi mật khẩu, Đăng xuất mọi máy (spec 8)

**Files:**
- Create: `frontend/src/pages/AccountsPage.tsx`, `frontend/src/pages/ChangePasswordPage.tsx`, `frontend/src/pages/ChangePasswordPage.test.tsx`
- Modify: `frontend/src/App.tsx`, `frontend/src/layouts/StaffLayout.tsx`, `frontend/src/auth/AuthContext.tsx`, `frontend/src/auth/RequireAuth.tsx`, `frontend/src/api/types.ts`

**Interfaces:**
- Consumes: API Task 2–3; `User.passwordChangeRequired` từ `/auth/login` và `/auth/me`.
- Produces: route `/accounts` (menu "Tài khoản", `roles: ['SUPER_ADMIN']`), route `/change-password`; `AuthContext` thêm `changePassword(current, next)` và `logoutAll()`.

- [ ] **Step 1: Viết test hỏng** (`ChangePasswordPage.test.tsx`, theo kiểu `StayModals.test.tsx`)

```ts
it('chặn mật khẩu dưới 10 ký tự trước khi gửi')
it('chặn khi hai ô mật khẩu mới không khớp')
it('gửi current/new và về trang chủ khi thành công')
it('hiện thông báo của máy chủ khi WEAK_PASSWORD')
```
Thêm vào test của `RequireAuth` (tạo `RequireAuth.test.tsx` nếu chưa có): `it('đưa người phải đổi mật khẩu sang /change-password')`.

- [ ] **Step 2: Chạy, thấy hỏng** — `cd frontend && npm test`. Expected: FAIL.

- [ ] **Step 3: Cài đặt**

`AccountsPage`: bảng theo kiểu `StudentsPage` (email, họ tên, vai trò dạng Tag tiếng Việt, trạng thái, lần đăng nhập gần nhất), nút Tạo (modal email, họ tên, chọn vai trò), Sửa vai trò, Khóa/Mở (có xác nhận), Đặt lại mật khẩu (có xác nhận, báo "Đã gửi mật khẩu tạm tới email"). `RequireAuth`: `user.passwordChangeRequired` và đường hiện tại khác `/change-password` → chuyển tới `/change-password`. Menu người dùng ở `StaffLayout` thêm "Đổi mật khẩu" và "Đăng xuất mọi máy" (xác nhận, rồi về `/login`).

- [ ] **Step 4: Chạy test và lint** — `cd frontend && npm test && npm run lint`. Expected: PASS, không cảnh báo mới.

- [ ] **Step 5: Commit** — `feat(web): trang Tài khoản, Đổi mật khẩu, Đăng xuất mọi máy (lát 22)`

### Task 7: Dữ liệu demo và bảng xếp loại

**Files:**
- Modify: `backend/src/main/resources/db/demo/R__demo_data.sql`, `docs/nghiep-vu/xep-loai-ton-dong.md`, `docs/nghiep-vu/quy-tac.md`

- [ ] **Step 1: Seed** — thêm ba tài khoản `quay@campusstay.test` (`DORM_STAFF`), `quanly@campusstay.test` (`DORM_MANAGER`), `ketoan@campusstay.test` (`ACCOUNTANT`), `password_hash` NULL, họ tên tiếng Việt, theo kiểu `INSERT … WHERE NOT EXISTS` đang có ở dòng 121.

- [ ] **Step 2: Kiểm** — `./mvnw -q verify -Dit.test=DemoSeedIT,DemoScriptIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false`. Expected: PASS.

- [ ] **Step 3: Tài liệu** — bảng xếp loại thêm dòng `81` (Vai trò đọc từ token, bớt vai trò không có tác dụng tới khi token hết hạn · Lỗi thật · Code · BR-TK-01, sửa bằng số phiên bản token · 22), cập nhật bảng đếm (Lỗi thật 46, tổng 91) và lệnh kiểm trong đầu file nếu có ghi 90. `BR-TK-04` trạng thái `Đang chạy`, bỏ câu "Hiện tại"; `BR-TK-03` thêm "Khóa, mở khóa, đổi vai trò, đổi mật khẩu, đăng xuất mọi máy làm mọi token cũ hết hiệu lực."

- [ ] **Step 4: Commit** — `docs(lat-22): tài khoản demo, lỗi 81, cập nhật BR-TK`

### Task 8: Script kiểm thử bảo mật, chạy trên máy dev (T4, spec 7)

**Files:**
- Create: `scripts/security/run.sh`, `scripts/security/README.md`, `docs/bao-mat/KET-QUA-KIEM-THU.md`

**Interfaces:**
- `run.sh <base-url>`; biến môi trường `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `STUDENT_A`, `STUDENT_B` (MSSV `LT…`), `OTP_SOURCE` (`mailpit` ở dev). Mỗi mục in một dòng `ĐẠT|KHÔNG ĐẠT <mã mục> <lý do>`; mã thoát 1 nếu có KHÔNG ĐẠT.

- [ ] **Step 1: Viết script** theo bảng ở đặc tả lát 19 mục 4 cộng hai nhóm của spec lát 22 mục 7. Mỗi nhóm một hàm bash. Chỉ dùng `curl` và `jq`. Mục cần quyền máy chủ (chỉ mở cổng 22, vào thẳng bằng IP) chỉ chạy khi đặt `CHECK_INFRA=1`, vì máy dev không có các điều kiện đó.

- [ ] **Step 2: Chạy trên máy dev** — dựng stack `docker-compose.yml` profile demo, chạy `scripts/security/run.sh http://localhost`. Expected: mọi mục không phải hạ tầng in `ĐẠT`. Mục `KHÔNG ĐẠT`: lỗi nghiêm trọng thì sửa ngay, có test, commit riêng; lỗi nhẹ thì thêm vào bảng xếp loại với mã mới, gán lát 26.

- [ ] **Step 3: Ghi kết quả** — `docs/bao-mat/KET-QUA-KIEM-THU.md`: bảng mục · cách thử · mong đợi · kết quả máy dev (ngày) · kết quả VPS (để trống, PR 2 điền).

- [ ] **Step 4: Toàn bộ test** — `cd backend && ./mvnw -q verify`; `cd frontend && npm test && npm run lint`. Expected: xanh.

- [ ] **Step 5: Commit, đẩy, mở PR** — `test(security): script kiểm thử bảo mật, kết quả trên máy dev (lát 22, T4)`. Mô tả PR: phạm vi PR 1, việc cần BA làm sau khi triển khai (tạo ba tài khoản demo thật, mọi người đăng nhập lại một lần, thử A12 tự về màn đăng nhập), và hạng mục để PR 2. Không merge.
