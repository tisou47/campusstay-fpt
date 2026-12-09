# Lát 0 — Khung dự án: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dựng khung repo chạy được end-to-end: nhân viên đăng nhập email/mật khẩu trên React, backend Spring Boot trả JWT, PostgreSQL + Flyway, lỗi trả đúng một định dạng, Swagger, CI chạy test.

**Architecture:** Modular monolith Spring Boot (package theo nghiệp vụ dưới `vn.edu.fpt.campusstay`), React SPA riêng trong `frontend/` gọi `/api/v1` qua Vite proxy. JWT ký HS256 bằng Spring Security OAuth2 Resource Server (Nimbus có sẵn) — không thêm thư viện JWT riêng.

**Tech Stack:** Java 21, Spring Boot (bản ổn định mới nhất Initializr cung cấp, Maven), Spring Web/Data JPA/Security/OAuth2 Resource Server/Validation, Flyway, PostgreSQL 16, springdoc-openapi, Testcontainers; React 18 + TypeScript + Vite, Ant Design, TanStack Query, React Router; GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md` (mục 7, 8 bảng `users`, 10.3, 11, 12 lát 0)

## Global Constraints

- Package gốc: `vn.edu.fpt.campusstay`; module con: `common`, `auth` (các module khác tạo ở lát sau).
- API dưới `/api/v1/...`, JSON, JWT Bearer.
- Lỗi luôn trả `{ "code": string, "message": string, "details": object|null }`; lỗi nghiệp vụ → 409/422, không bao giờ 500.
- Thời gian nghiệp vụ lấy từ bean `java.time.Clock` (zone `Asia/Ho_Chi_Minh`); JWT dùng giờ thật.
- Tiền `NUMERIC(12,0)` / `BigDecimal` (chưa có bảng tiền ở lát này).
- Bảng `users` theo spec: `(id, email UNIQUE, password_hash nullable, student_id nullable UNIQUE, roles text[], enabled)`.
- Vai trò: `STUDENT, DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN`.
- Frontend: Ant Design là thư viện UI duy nhất (không Tailwind).
- Docker Desktop phải đang chạy (Testcontainers + compose). Hiện daemon **chưa chạy** trên máy — bật trước Task 1.

## Review Focus

1. Đăng nhập sai mật khẩu và email không tồn tại → cùng 401 `INVALID_CREDENTIALS`, cùng message (không lộ email có tồn tại không). → test Task 3.
2. Token hết hạn / sai chữ ký / rác → 401 dạng `ApiError`, không 500. → test Task 3.
3. Tài khoản `enabled = false` không đăng nhập được dù đúng mật khẩu. → test Task 3.
4. Body JSON hỏng hoặc thiếu trường → 400 `VALIDATION_ERROR` dạng `ApiError`. → test Task 2.
5. Email đăng nhập không phân biệt hoa thường, có khoảng trắng thừa (`" Admin@FPT.edu.vn "`). → test Task 3.

---

### Task 1: Repo, docker-compose dev, backend khởi động được

**Files:**
- Create: `.gitignore`, `docker-compose.yml`, `.env.example`
- Create: `backend/` (sinh từ Spring Initializr), `backend/src/main/resources/application.yml`
- Create: `backend/src/main/resources/db/migration/V1__init.sql` (rỗng có comment — bảng thật ở Task 3)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/IntegrationTest.java`, `ApplicationStartsIT.java`

**Interfaces:**
- Produces: `abstract class IntegrationTest` — `@SpringBootTest(webEnvironment = RANDOM_PORT)`, `@Testcontainers`, một `PostgreSQLContainer("postgres:16-alpine")` static dùng chung, nối bằng `@ServiceConnection`; có sẵn `@Autowired TestRestTemplate rest` (hoặc `RestClient` tương đương bản Boot). Mọi test tích hợp sau kế thừa lớp này.

- [ ] **Step 1:** `git init`; `.gitignore` cho Java/Maven (`target/`), Node (`node_modules/`, `dist/`), IDE (`.idea/`, `.vscode/`), `.env`.
- [ ] **Step 2:** `docker-compose.yml` dev gồm `postgres` (16-alpine, DB `campusstay_fpt`, user/pass từ `.env`, healthcheck `pg_isready`, volume `pgdata`, cổng 5432) và `mailpit` (`axllent/mailpit`, cổng 1025 SMTP, 8025 web). `.env.example`: `DB_USER=campusstay`, `DB_PASSWORD=campusstay`, `JWT_SECRET=` (≥ 32 byte), `ADMIN_EMAIL`, `ADMIN_PASSWORD`.
- [ ] **Step 3:** Sinh backend từ start.spring.io: Maven, Java 21, group `vn.edu.fpt`, artifact `campusstay`, package `vn.edu.fpt.campusstay`, deps `web, data-jpa, security, oauth2-resource-server, validation, flyway, postgresql, testcontainers, actuator`. Thêm thủ công `org.springdoc:springdoc-openapi-starter-webmvc-ui` (bản tương thích với Boot đã sinh) và `flyway-database-postgresql` nếu Initializr chưa thêm.
- [ ] **Step 4:** `application.yml`: datasource từ env (mặc định localhost:5432/campusstay_fpt), `spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`, `spring.jackson.time-zone: Asia/Ho_Chi_Minh`, `app.jwt.secret: ${JWT_SECRET}`, `app.jwt.ttl: PT8H`, `app.bootstrap-admin.email/password` từ env.
- [ ] **Step 5: Test fail trước** — `ApplicationStartsIT extends IntegrationTest`: `GET /actuator/health` → 200, body chứa `"UP"`. (Mặc định Spring Security chặn mọi thứ → test fail 401; tạo `auth/SecurityConfig.java` tối thiểu: stateless, CSRF tắt, `permitAll` cho `/actuator/health`, còn lại `authenticated()`. Task 3 mở rộng lớp này.)
- [ ] **Step 6:** Chạy `cd backend; ./mvnw verify` → FAIL hoặc PASS ngay (khung có sẵn); sửa cấu hình tới khi PASS. Expected: `Tests run: 1, Failures: 0`.
- [ ] **Step 7:** `docker compose up -d` → `docker compose ps` thấy postgres `healthy`, mailpit `running`; `./mvnw spring-boot:run` khởi động không lỗi.
- [ ] **Step 8: Commit** `chore: khung repo, docker-compose dev, backend Spring Boot`

### Task 2: `common` — Clock và định dạng lỗi thống nhất

**Files:**
- Create: `backend/src/main/java/vn/edu/fpt/campusstay/common/ClockConfig.java`
- Create: `common/ApiError.java`, `common/BusinessException.java`, `common/GlobalExceptionHandler.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/common/ErrorFormatIT.java` (+ controller chỉ dùng cho test trong thư mục test)

**Interfaces:**
- Produces:
  - `@Bean Clock clock()` → `Clock.system(ZoneId.of("Asia/Ho_Chi_Minh"))` (lát 5 sẽ thay bằng clock tua được ở profile `demo`).
  - `record ApiError(String code, String message, Map<String, Object> details)`
  - `class BusinessException extends RuntimeException` — `BusinessException(HttpStatus status, String code, String message)`; getter `status()`, `code()`.
  - Handler ánh xạ: `BusinessException` → status/code của nó; `MethodArgumentNotValidException` → 400 `VALIDATION_ERROR`, `details` = map field → message; `HttpMessageNotReadableException` → 400 `VALIDATION_ERROR`; `NoResourceFoundException` → 404 `NOT_FOUND`; `AccessDeniedException` → 403 `FORBIDDEN`; mọi `Exception` khác → 500 `INTERNAL_ERROR` với message chung (không lộ stack trace), log lỗi.

- [ ] **Step 1: Viết test fail** — `ErrorFormatIT extends IntegrationTest`, thêm `@AutoConfigureMockMvc`, gọi bằng `MockMvc` với `@WithMockUser` (bỏ qua xác thực, không phụ thuộc Task 3). Endpoint là một `@RestController` test-only `/api/v1/test-errors/...` khai báo trong thư mục test:
  - `businessException_returns409WithCode`: endpoint ném `new BusinessException(CONFLICT, "QUOTA_FULL", "Hết suất")` → 409, `code == "QUOTA_FULL"`, `message == "Hết suất"`.
  - `invalidBody_returns400ValidationError`: POST `{"name": ""}` vào endpoint có `@Valid` `@NotBlank name` → 400, `code == "VALIDATION_ERROR"`, `details.name` có giá trị.
  - `malformedJson_returns400ValidationError`: POST `"{bad json"` → 400, `code == "VALIDATION_ERROR"`.
  - `unexpectedException_returns500WithoutStackTrace`: endpoint ném `IllegalStateException("secret")` → 500, `code == "INTERNAL_ERROR"`, body **không** chứa `"secret"`.
- [ ] **Step 2:** `./mvnw verify -Dit.test=ErrorFormatIT` → FAIL.
- [ ] **Step 3:** Cài các lớp trong Interfaces.
- [ ] **Step 4:** Chạy lại → PASS.
- [ ] **Step 5: Commit** `feat(common): Clock bean và định dạng lỗi ApiError`

### Task 3: `auth` — tài khoản nhân viên, đăng nhập JWT, phân quyền

**Files:**
- Modify: `backend/src/main/resources/db/migration/V1__init.sql` (tạo bảng `users`)
- Create: `auth/Role.java`, `auth/UserAccount.java` (entity), `auth/UserAccountRepository.java`
- Create: `auth/SecurityConfig.java`, `auth/JwtService.java`, `auth/AuthController.java`, `auth/AuthService.java`, `auth/BootstrapAdmin.java`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/AuthIT.java`

**Interfaces:**
- Consumes: `IntegrationTest`, `BusinessException`, `ApiError`.
- Produces:
  - `enum Role { STUDENT, DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN }`
  - Bảng: `users(id BIGSERIAL PK, email VARCHAR(255) NOT NULL, password_hash VARCHAR(100), student_id BIGINT UNIQUE, roles TEXT[] NOT NULL, enabled BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now())` + `CREATE UNIQUE INDEX uq_users_email ON users (lower(email))`. `student_id` chưa có FK (bảng `students` ở lát 2 sẽ thêm FK).
  - `POST /api/v1/auth/login` body `{ email, password }` → 200 `{ accessToken, expiresAt, user: { id, email, roles } }`; sai → 401 `INVALID_CREDENTIALS` "Email hoặc mật khẩu không đúng".
  - `GET /api/v1/auth/me` → 200 `{ id, email, roles }`.
  - JWT HS256: `sub` = user id, claim `roles` = mảng tên vai trò, `exp` = now + `app.jwt.ttl`. Converter đổi `roles` → authority `ROLE_<tên>` để dùng `@PreAuthorize("hasRole('DORM_MANAGER')")`.
  - Lỗi xác thực của resource server (token hỏng/hết hạn/thiếu) → 401 `UNAUTHORIZED` dạng `ApiError` (cấu hình `AuthenticationEntryPoint` + `AccessDeniedHandler` ghi `ApiError`).
  - `BootstrapAdmin` (`ApplicationRunner`): nếu bảng `users` rỗng và có `app.bootstrap-admin.email/password` → tạo user `SUPER_ADMIN, DORM_MANAGER, ACCOUNTANT, DORM_STAFF` (theo spec mục 5: tài khoản demo nhiều vai trò). Mật khẩu BCrypt.
  - Security: stateless, CSRF tắt; `permitAll` cho `/api/v1/auth/login`, `/actuator/health`, `/swagger-ui/**`, `/v3/api-docs/**`; còn lại cần đăng nhập. Bật `@EnableMethodSecurity`.

- [ ] **Step 1: Viết test fail** — `AuthIT` (tạo user trong `@BeforeEach` qua repository + `PasswordEncoder`):
  - `login_withValidCredentials_returnsToken`: đúng email/mật khẩu → 200, `accessToken` không rỗng, `user.roles` chứa `DORM_MANAGER`.
  - `login_emailIsCaseAndSpaceInsensitive`: đăng nhập `" Manager@FPT.edu.vn "` cho user `manager@fpt.edu.vn` → 200.
  - `login_wrongPassword_and_unknownEmail_sameResponse`: hai lần gọi đều 401, `code == "INVALID_CREDENTIALS"`, message giống hệt nhau.
  - `login_disabledUser_returns401`: user `enabled=false`, đúng mật khẩu → 401 `INVALID_CREDENTIALS`.
  - `me_withoutToken_returns401ApiError`: → 401, `code == "UNAUTHORIZED"`.
  - `me_withGarbageToken_returns401ApiError`: header `Bearer abc.def.ghi` → 401, `code == "UNAUTHORIZED"`.
  - `me_withExpiredToken_returns401ApiError`: token ký đúng khóa nhưng `exp` trong quá khứ (tạo bằng `JwtService` với TTL âm hoặc encoder trực tiếp) → 401.
  - `me_withValidToken_returnsUser`: → 200, `email == "manager@fpt.edu.vn"`.
  - `roleProtectedEndpoint_forbidsOtherRoles`: endpoint test-only `@PreAuthorize("hasRole('SUPER_ADMIN')")`; token chỉ có `DORM_STAFF` → 403 `FORBIDDEN`.
  - `bootstrapAdmin_createdWhenNoUsers`: chạy `BootstrapAdmin` trên bảng rỗng → có đúng 1 user với email cấu hình.
- [ ] **Step 2:** Chạy `./mvnw verify -Dit.test=AuthIT` → FAIL.
- [ ] **Step 3:** Cài migration và các lớp trong Interfaces. Chuẩn hóa email: `trim().toLowerCase(Locale.ROOT)` khi lưu và khi tìm.
- [ ] **Step 4:** Chạy lại → PASS; chạy cả `./mvnw verify` → toàn bộ PASS.
- [ ] **Step 5: Commit** `feat(auth): đăng nhập nhân viên bằng JWT, phân quyền theo vai trò`

### Task 4: Frontend — đăng nhập và khung giao diện theo vai trò

**Files:**
- Create: `frontend/` (Vite `react-ts`), `frontend/vite.config.ts` (proxy `/api` → `http://localhost:8080`)
- Create: `frontend/src/api/client.ts`, `src/auth/session.ts`, `src/auth/AuthContext.tsx`, `src/auth/RequireAuth.tsx`
- Create: `src/pages/LoginPage.tsx`, `src/layouts/StaffLayout.tsx`, `src/pages/HomePage.tsx`, `src/App.tsx`
- Test: `frontend/src/auth/session.test.ts` (Vitest)

**Interfaces:**
- Consumes: `POST /api/v1/auth/login`, `GET /api/v1/auth/me`, `ApiError`.
- Produces:
  - `session.ts`: `saveSession(token: string, expiresAt: string)`, `getToken(): string | null` (trả `null` nếu đã quá `expiresAt`), `clearSession()`. Lưu trong **`sessionStorage`** — mỗi tab trình duyệt một phiên riêng, để khi demo mở nhiều vai trò ở nhiều tab (spec mục 10.3 / kịch bản demo).
  - `client.ts`: `api<T>(path: string, init?: RequestInit): Promise<T>` — tự gắn `Authorization`; lỗi ném `ApiErrorResponse { status, code, message, details }`; gặp 401 thì `clearSession()` và chuyển về `/login`.
  - `AuthContext`: `{ user: { id, email, roles } | null, login(email, password), logout() }`; khi tải trang có token thì gọi `/me`.
  - Router: `/login` (công khai), `/` trong `RequireAuth` + `StaffLayout` (menu bên trái, hiện email + nút đăng xuất, menu lọc theo vai trò — lát 0 chỉ có mục "Tổng quan").

- [ ] **Step 1:** `npm create vite@latest frontend -- --template react-ts`; cài `antd`, `@tanstack/react-query`, `react-router-dom`, dev `vitest`, `jsdom`.
- [ ] **Step 2: Viết test fail** `session.test.ts`:
  - `getToken returns null when nothing saved`.
  - `getToken returns token before expiresAt` (lưu với `expiresAt` = now + 1h).
  - `getToken returns null and clears after expiresAt` (lưu với `expiresAt` = now − 1s → `null`, và `sessionStorage` không còn khóa).
- [ ] **Step 3:** `npx vitest run` → FAIL.
- [ ] **Step 4:** Cài `session.ts`, rồi `client.ts`, `AuthContext`, `RequireAuth`, các trang. Form đăng nhập Ant Design: hiển thị `message` từ `ApiError` khi sai; nút có trạng thái loading.
- [ ] **Step 5:** `npx vitest run` → PASS; `npm run build` → không lỗi TypeScript.
- [ ] **Step 6: Kiểm tra tay** (compose + backend đang chạy, `npm run dev`): mở `http://localhost:5173` → bị chuyển về `/login`; sai mật khẩu → thấy "Email hoặc mật khẩu không đúng"; đúng → vào trang tổng quan thấy email; F5 vẫn đăng nhập; mở tab mới → phải đăng nhập lại (sessionStorage); đăng xuất → về `/login`.
- [ ] **Step 7: Commit** `feat(frontend): trang đăng nhập và khung giao diện nhân viên`

### Task 5: Swagger, CI, README

**Files:**
- Modify: `backend/src/main/java/vn/edu/fpt/campusstay/auth/SecurityConfig.java` (nếu cần cho Swagger) ; Create: `common/OpenApiConfig.java` (khai báo security scheme bearer JWT)
- Create: `.github/workflows/ci.yml`, `README.md`
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/common/OpenApiIT.java`

**Interfaces:**
- Consumes: `IntegrationTest`.

- [ ] **Step 1: Viết test fail** `OpenApiIT.apiDocs_listsLoginEndpoint`: `GET /v3/api-docs` không token → 200, body chứa `"/api/v1/auth/login"` và `"bearerAuth"`.
- [ ] **Step 2:** Chạy → FAIL (chưa có scheme `bearerAuth`).
- [ ] **Step 3:** `OpenApiConfig` với `SecurityScheme` tên `bearerAuth` (HTTP bearer, JWT), title "CampusStay FPT API".
- [ ] **Step 4:** Chạy → PASS. Kiểm tra tay `http://localhost:8080/swagger-ui.html` mở được, nút Authorize nhận token.
- [ ] **Step 5:** `ci.yml`: trigger push/PR; job `backend` (ubuntu, Temurin 21, cache Maven, `./mvnw -B verify` trong `backend/` — Testcontainers chạy được trên runner GitHub); job `frontend` (Node 22 LTS, `npm ci`, `npx vitest run`, `npm run build` trong `frontend/`).
- [ ] **Step 6:** `README.md` (tiếng Việt): yêu cầu (JDK 21, Node, Docker Desktop), copy `.env.example` → `.env`, `docker compose up -d`, chạy backend, chạy frontend, Swagger, Mailpit `http://localhost:8025`, chạy test.
- [ ] **Step 7:** Chạy toàn bộ: `./mvnw verify` (backend) + `npx vitest run && npm run build` (frontend) → PASS.
- [ ] **Step 8: Commit** `chore: Swagger, CI GitHub Actions, README`

---

## Ngoài phạm vi lát 0 (để đúng lát)
- Đăng nhập sinh viên bằng OTP, bảng `students` → lát 2.
- Clock tua được (DemoClock) → lát 5.
- Dockerfile cho backend/frontend và compose chạy toàn bộ app → lát 9 (lát 0 chỉ compose cho postgres + mailpit khi dev).
