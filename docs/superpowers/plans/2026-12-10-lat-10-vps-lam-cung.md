# Lát 10 — VPS & làm cứng Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** v1 1.0.0 chạy tại `https://campusstay.bid` qua Cloudflare Tunnel, SMTP Gmail, giới hạn OTP theo IP, VPS làm cứng, sao lưu lên R2 đã diễn tập phục hồi, có `docs/TRIEN-KHAI.md`.

**Architecture:** Repo clone tại `/opt/campusstay` trên VPS; `.env` (quyền 600, đã có trong `.gitignore`) nằm cạnh `docker-compose.prod.yml` nên compose tự đọc. Bốn dịch vụ trên một mạng docker cố định `172.30.0.0/24`, không `ports:`. Image `nginx` build từ `frontend/Dockerfile` (dist + nginx), `deploy/nginx.conf` mount chỉ đọc vào container nên sửa cấu hình không cần build lại. Script sao lưu chạy trên máy chủ bằng cron của user `deploy`, gọi `docker compose exec`.

**Tech Stack:** Docker Compose, nginx (alpine), `cloudflare/cloudflared`, `postgres:16-alpine`, `eclipse-temurin:21`, Node 22, rclone, UFW, Fail2ban. Không thêm phụ thuộc Maven/npm.

**Spec:** `docs/superpowers/specs/2026-12-10-lat-10-vps-lam-cung.md`. Đọc kèm thiết kế v2 `2026-12-10-campusstay-v2-design.md` mục 7, 9, 10 và `docs/BAN-GIAO-V1.md` mục 5.

## Global Constraints

- Không container nào map cổng ra máy chủ (file prod không có `ports:`). UFW chỉ cho vào 22.
- `restart: unless-stopped` cho cả 4 dịch vụ; volume `pgdata`, `uploads`.
- nginx: `real_ip_header CF-Connecting-IP`, `set_real_ip_from` **chỉ** `172.30.0.0/24`; OTP request/verify 5/phút/IP, login 10/phút/IP, vượt → 429; `client_max_body_size 6m`; `X-Content-Type-Options nosniff`, `Referrer-Policy`, `X-Frame-Options DENY`; `/swagger-ui`, `/v3/api-docs` bị chặn.
- Backend chạy user không phải root, `-XX:MaxRAMPercentage=50`, có `mem_limit`.
- SMTP: `MAIL_USERNAME` (mặc định rỗng), `MAIL_PASSWORD` (rỗng), `MAIL_SMTP_AUTH` (`false`), `MAIL_STARTTLS` (`false`); máy dev vẫn dùng Mailpit `localhost:1025`.
- Bí mật: `JWT_SECRET` (64 byte), `DB_PASSWORD`, `SEPAY_WEBHOOK_KEY`, `ADMIN_PASSWORD` sinh bằng `openssl rand` trên VPS. `MAIL_PASSWORD`, `TUNNEL_TOKEN`, khóa R2: **BA tự dán trên VPS**, không qua chat, không vào git.
- Sao lưu 02:00, giữ 7 bản trên VPS, bucket R2 `campusstay-backup` giữ 30 ngày.
- Hỏi BA trước mọi thao tác tốn tiền hoặc khó đảo ngược trên VPS/Cloudflare/SePay. Commit chỉ bằng `tisou47`, không dòng attribution.
- Tài liệu và thông báo của script bằng tiếng Việt.

## Quyết định (đặc tả không nói; ghi vào PR)

1. **Repo đặt tại `/opt/campusstay`**, `.env` ở `/opt/campusstay/.env` (đúng đường dẫn đặc tả 5.2) → `docker compose -f docker-compose.prod.yml up -d --build` không cần `--env-file`.
2. **Mạng docker cố định `172.30.0.0/24`** để `set_real_ip_from` ghi đúng một dải. Chỉ `cloudflared` gọi tới nginx, nên tin cả dải là đủ.
3. **Giới hạn OTP tách hai vùng** (`otp_request`, `otp_verify`), mỗi vùng `rate=5r/m burst=4 nodelay`: 5 yêu cầu liền nhau qua, yêu cầu thứ 6 trong cùng phút nhận 429. Login `rate=10r/m burst=9 nodelay`. Tách vùng để người đang nhập mã không bị tính chung với lần xin mã.
4. **Swagger:** nginx chỉ chuyển `/api/` vào backend nên swagger vốn không tới được; vẫn thêm `location` trả 404 tường minh cho hai đường dẫn để kiểm thử được.
5. **`demo-reset.sh` xóa cả volume `uploads`** (giống `scripts/demo-reset.sh` dùng `down -v`): dữ liệu mẫu không có ảnh, để ảnh cũ lại sẽ mồ côi. `.env` là file trên máy chủ, không bị đụng.
6. **Khôi phục vào chính tên database `campusstay_fpt`** (dừng backend → xóa → tạo mới → `pg_restore` → giải nén ảnh → bật backend → in số dòng). "Database mới" = database tạo lại trống trước khi nạp.
7. **Tài khoản demo trên Internet:** dữ liệu mẫu không tạo tài khoản nhân viên nào; tài khoản nhân viên duy nhất là bootstrap admin với `ADMIN_PASSWORD` ngẫu nhiên. Rủi ro 6 của đặc tả vì vậy gói gọn ở việc giữ `ADMIN_PASSWORD` bí mật; `demo-reset.sh` in nhắc cách đọc mật khẩu này trên VPS (không in ra màn hình chung).
8. **Nghiệm thu OTP Gmail:** sinh viên mẫu dùng email `@demo.campusstay.local` nên Gmail không gửi được tới họ. Để nghiệm thu, BA dùng một sinh viên có email thật (sửa email một sinh viên mẫu trên màn quản lý sinh viên, hoặc nhập mới). Không đổi dữ liệu mẫu.
9. **Healthcheck:** chỉ Postgres có healthcheck (backend `depends_on: service_healthy`). Image JRE không có curl; không thêm công cụ chỉ để kiểm tra sức khỏe.
10. **Lifecycle 30 ngày của R2** đặt trên giao diện Cloudflare (MCP không có công cụ lifecycle). BA làm theo hướng dẫn trong `TRIEN-KHAI.md`.

## Review Focus

1. Yêu cầu tới nginx **không** qua Cloudflare (ví dụ từ máy chủ) mang header `CF-Connecting-IP` giả → trên VPS không có đường vào nào ngoài tunnel; kiểm tra cục bộ: IP ngoài dải `172.30.0.0/24` không được tin (Task 3, bước kiểm thử realip).
2. Sao lưu khi rclone chưa cấu hình hoặc R2 lỗi → bản cục bộ vẫn được giữ, script thoát mã khác 0 để cron gửi lỗi vào log (Task 4).
3. Sao lưu lúc backend đang ghi ảnh → `pg_dump` nhất quán theo giao dịch; ảnh nén sau dump nên có thể thừa ảnh, không thiếu (chấp nhận, ghi trong tài liệu).
4. `restore.sh` gọi với tên bản không tồn tại cục bộ → tải từ R2; không có ở đâu → báo lỗi, **không** xóa database (Task 4, kiểm tra trước khi xóa).
5. VPS khởi động lại → mọi dịch vụ tự lên, tunnel tự nối lại (`restart: unless-stopped`, docker bật cùng hệ thống) — kiểm tra một lần trên VPS (Task 6).

---

### Task 1: Cấu hình SMTP trong `application.yml`

**Files:**
- Modify: `backend/src/main/resources/application.yml` (khối `spring.mail`)
- Test: `backend/src/test/java/vn/edu/fpt/campusstay/auth/MailConfigIT.java`

**Interfaces:**
- Produces: biến môi trường `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` (cùng `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM` đã có) cho Task 3.

- [ ] **Step 1: Viết test hỏng** `MailConfigIT extends IntegrationTest`, autowire `org.springframework.boot.mail.autoconfigure.MailProperties`:

```java
@Test
void defaultsStillPointAtMailpit() {
    assertThat(mail.getHost()).isEqualTo("localhost");
    assertThat(mail.getPort()).isEqualTo(1025);
    assertThat(mail.getUsername()).isNullOrEmpty();
    assertThat(mail.getPassword()).isNullOrEmpty();
    assertThat(mail.getProperties())
            .containsEntry("mail.smtp.auth", "false")
            .containsEntry("mail.smtp.starttls.enable", "false");
}
```

- [ ] **Step 2:** `cd backend; ./mvnw -B verify -Dit.test=MailConfigIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false` → FAIL (thiếu `mail.smtp.auth`).
- [ ] **Step 3:** Thêm vào `spring.mail`: `username: ${MAIL_USERNAME:}`, `password: ${MAIL_PASSWORD:}`, `properties.mail.smtp.auth: ${MAIL_SMTP_AUTH:false}`, `properties.mail.smtp.starttls.enable: ${MAIL_STARTTLS:false}`.
- [ ] **Step 4:** Chạy lại → PASS; rồi `./mvnw -B verify` toàn bộ → xanh (OTP IT vẫn qua).
- [ ] **Step 5:** Commit `feat(mail): cấu hình SMTP qua biến môi trường, mặc định giữ Mailpit`.

### Task 2: Dockerfile backend và frontend

**Files:**
- Create: `backend/Dockerfile`, `backend/.dockerignore` (`target/`, `data/`)
- Create: `frontend/Dockerfile`, `frontend/.dockerignore` (`node_modules/`, `dist/`)

**Interfaces:**
- Produces: image backend nghe `8080`, ghi ảnh vào `/data/uploads` (thư mục thuộc user `app`); image frontend = nginx phục vụ `/usr/share/nginx/html`, đọc cấu hình từ `/etc/nginx/conf.d/default.conf` (Task 3 mount đè).

- [ ] **Step 1: `backend/Dockerfile`** hai tầng: `eclipse-temurin:21-jdk` chạy `./mvnw -B -DskipTests package` (cache `~/.m2` bằng `--mount=type=cache`); tầng chạy `eclipse-temurin:21-jre`, tạo user `app` (uid 10001), `mkdir /data/uploads && chown app`, `USER app`, `ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50"`, `ENTRYPOINT ["java","-jar","/app/app.jar"]`. Lưu ý dòng cuối `mvnw` có thể là CRLF trên máy Windows: chạy qua `sh ./mvnw` hoặc `sed -i 's/\r$//'` trong build.
- [ ] **Step 2: `frontend/Dockerfile`** hai tầng: `node:22-alpine` `npm ci && npm run build`; `nginx:1.27-alpine` copy `dist` vào `/usr/share/nginx/html`.
- [ ] **Step 3: Kiểm tra build:** `docker build -t cs-backend backend` và `docker build -t cs-frontend frontend` → cả hai thành công; `docker run --rm cs-backend id -u` in `10001`.
- [ ] **Step 4:** Commit `build: Dockerfile cho backend và frontend`.

### Task 3: `docker-compose.prod.yml`, nginx, `.env.example`

**Files:**
- Create: `docker-compose.prod.yml`, `deploy/nginx.conf`, `deploy/.env.example`, `deploy/docker-compose.local.yml`

**Interfaces:**
- Consumes: image Task 2; biến Task 1.
- Produces: tên dịch vụ `postgres`, `backend`, `nginx`, `cloudflared`; volume `pgdata`, `uploads` (tên project compose `campusstay` → volume `campusstay_pgdata`, `campusstay_uploads`); DB `campusstay_fpt`, user `${DB_USER}`. Task 4 dùng các tên này.

- [ ] **Step 1: `deploy/.env.example`**, giá trị để trống trừ hằng số không bí mật: `COMPOSE_PROJECT_NAME=campusstay`, `DB_USER=campusstay`, `DB_PASSWORD=`, `JWT_SECRET=`, `SEPAY_WEBHOOK_KEY=`, `ADMIN_EMAIL=`, `ADMIN_PASSWORD=`, `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, `MAIL_USERNAME=noreply.campusstay@gmail.com`, `MAIL_PASSWORD=`, `MAIL_SMTP_AUTH=true`, `MAIL_STARTTLS=true`, `MAIL_FROM=noreply.campusstay@gmail.com`, `SPRING_PROFILES_ACTIVE=demo`, `TUNNEL_TOKEN=`, `R2_REMOTE=r2:campusstay-backup`. Mỗi dòng có chú thích một câu cách sinh/lấy giá trị.
- [ ] **Step 2: `docker-compose.prod.yml`:** network `default` với `ipam.config.subnet: 172.30.0.0/24`; `postgres` (healthcheck `pg_isready`, `mem_limit: 768m`); `backend` (build `./backend`, `env_file: .env`, `DATABASE_URL=jdbc:postgresql://postgres:5432/campusstay_fpt`, `UPLOAD_DIR=/data/uploads`, volume `uploads:/data/uploads`, `mem_limit: 1536m`, `depends_on postgres: service_healthy`); `nginx` (build `./frontend`, volume `./deploy/nginx.conf:/etc/nginx/conf.d/default.conf:ro`, `mem_limit: 128m`); `cloudflared` (image ghim phiên bản cụ thể, `command: tunnel --no-autoupdate run`, `environment: TUNNEL_TOKEN`). Không có `ports:`.
- [ ] **Step 3: `deploy/nginx.conf`** theo Global Constraints: ba `limit_req_zone $binary_remote_addr` (`otp_request`, `otp_verify` 5r/m; `login` 10r/m), `limit_req_status 429`, ba `location =` khớp đúng đường dẫn POST, `location /api/ { proxy_pass http://backend:8080; }` với `proxy_set_header X-Forwarded-Proto https`, `location ~ ^/(swagger-ui|v3/api-docs) { return 404; }`, `location / { try_files $uri /index.html; }`, `log_format` có `$remote_addr`.
- [ ] **Step 4: `deploy/docker-compose.local.yml`** chỉ để thử trên máy dev: thêm `ports: ["8088:80"]` cho nginx, `MAIL_HOST=host.docker.internal`, đặt `cloudflared` vào `profiles: [tunnel]` để không chạy.
- [ ] **Step 5: Thử cục bộ** (`.env` tạm trong scratchpad, `--env-file`): `docker compose -f docker-compose.prod.yml -f deploy/docker-compose.local.yml up -d --build`, rồi kiểm và ghi kết quả:
  - `curl -s localhost:8088/` trả HTML React; `curl -s localhost:8088/dang-nhap` (đường dẫn SPA) cũng trả HTML.
  - 6 lần `POST /api/v1/auth/otp/request` liền nhau kèm `CF-Connecting-IP: 203.0.113.7` → 5 lần đầu ≠429, lần 6 = 429; đổi sang `203.0.113.8` → lại ≠429.
  - `docker compose logs nginx` ghi `203.0.113.7`, không phải `172.30.0.1`.
  - 11 lần `POST /api/v1/auth/login` → lần 11 = 429.
  - `curl localhost:8088/swagger-ui/index.html` và `/v3/api-docs` → 404.
  - Tải lên tệp 7MB vào `/api/...` → 413.
  - `docker compose -f docker-compose.prod.yml config | grep -c published` → `0` (file prod không mở cổng).
  - Đăng nhập OTP qua `localhost:8088` với Mailpit nhận thư.
- [ ] **Step 6:** Commit `feat(deploy): compose prod, nginx giới hạn OTP theo IP, .env mẫu`.

### Task 4: Sao lưu, phục hồi, đặt lại demo

**Files:**
- Create: `deploy/backup.sh`, `deploy/restore.sh`, `deploy/demo-reset.sh` (bash, `set -euo pipefail`, `cd "$(dirname "$0")/.."`, dùng `docker compose -f docker-compose.prod.yml`)

**Interfaces:**
- Consumes: tên dịch vụ/volume/DB Task 3; biến `R2_REMOTE`, `DB_USER` từ `.env` (script `source .env`).
- Produces: bản sao lưu `backups/<TS>.db.dump` + `backups/<TS>.uploads.tar.gz` với `TS=$(date +%Y%m%d-%H%M)`; `BACKUP_DIR` mặc định `/opt/campusstay/backups`.

- [ ] **Step 1: `backup.sh`:** `pg_dump -Fc` qua `exec -T postgres` → file tạm rồi `mv` (không để lại file dở); `exec -T backend tar czf - -C /data/uploads .`; xóa bản cũ, giữ 7 cặp mới nhất; nếu `R2_REMOTE` rỗng thì báo và thoát 1 sau khi đã lưu cục bộ, ngược lại `rclone copy` hai file lên R2. In thời gian chạy.
- [ ] **Step 2: `restore.sh <TS>`:** nếu thiếu file cục bộ thì `rclone copy` từ R2; vẫn thiếu → lỗi, thoát trước khi đụng database. Hỏi xác nhận gõ `khoiphuc` (có `--force`). Dừng `backend` → `dropdb`/`createdb` → `pg_restore --no-owner` → xóa và giải nén lại ảnh vào volume `uploads` (dùng `docker compose run --rm --no-deps --entrypoint sh backend`) → bật `backend` → in số dòng `user_accounts`, `students`, `bookings`, `invoices` và tổng thời gian.
- [ ] **Step 3: `demo-reset.sh`:** như `scripts/demo-reset.sh`: hỏi gõ `xoa` (có `--force`), `down -v`, `up -d`, in nhắc: đăng nhập nhân viên bằng `ADMIN_EMAIL`, mật khẩu đọc bằng `grep ADMIN_PASSWORD /opt/campusstay/.env`.
- [ ] **Step 4: Diễn tập cục bộ** trên stack Task 3 (`R2_REMOTE` rỗng, `BACKUP_DIR` trong scratchpad): ghi số dòng → `backup.sh` (thoát 1 vì không có R2, file vẫn có) → `restore.sh <TS> --force` → số dòng khớp, đăng nhập được. `restore.sh 19990101-0000 --force` → báo lỗi, database còn nguyên. `shellcheck` cả ba script nếu có sẵn (`docker run --rm -v ...:/mnt koalaman/shellcheck`).
- [ ] **Step 5:** Commit `feat(deploy): script sao lưu lên R2, phục hồi, đặt lại demo`.

### Task 5: `docs/TRIEN-KHAI.md`

**Files:**
- Create: `docs/TRIEN-KHAI.md`; Modify: `README.md` (một dòng trỏ tới tài liệu)

- [ ] **Step 1:** Viết các mục theo đặc tả 5.9: (1) VPS trắng → chạy được: user `deploy`, SSH khóa, UFW, Fail2ban, `unattended-upgrades`, swap 2GB, múi giờ, Docker, clone vào `/opt/campusstay`, tạo `.env` (lệnh `openssl rand` cho từng biến), Tunnel (Zero Trust → Tunnels → public hostname `campusstay.bid` → `http://nginx:80`), rclone R2 + lifecycle 30 ngày, cron 02:00, webhook SePay; (2) cập nhật phiên bản (`git pull && docker compose ... up -d --build`); (3) sao lưu/phục hồi + bảng thời gian diễn tập (điền ở Task 6); (4) xoay vòng khóa bí mật (JWT → mọi phiên đăng xuất; SePay → sửa cả trên SePay; App Password; token Tunnel; R2); (5) sự cố: tunnel đứt, hết RAM, Gmail từ chối thư. Mọi lệnh copy-chạy được.
- [ ] **Step 2:** Commit `docs: hướng dẫn triển khai VPS`.

### Task 6: Trên VPS cùng BA (mục 5.6–5.8, mục 7 đặc tả)

Mỗi bước tốn tiền hoặc khó đảo ngược: hỏi BA trước. Không nhận bí mật qua chat.

- [ ] **Step 1:** Sinh khóa `ssh-keygen -t ed25519 -f ~/.ssh/campusstay_vps` trên máy dev; gửi BA lệnh thêm khóa công khai cho root (console Cloudzone). Kiểm: `ssh -i ... root@103.178.233.76 true`.
- [ ] **Step 2:** Làm cứng theo `TRIEN-KHAI.md` mục 1. Trước khi tắt đăng nhập mật khẩu/root, kiểm `ssh deploy@...` bằng khóa ở phiên thứ hai. Kiểm: `sudo ufw status`, `sudo fail2ban-client status sshd`, `swapon --show`, `timedatectl`.
- [ ] **Step 3:** Cài Docker, clone, tạo `.env` (sinh bí mật trên VPS). Hỏi BA: tạo bucket R2 `campusstay-backup` qua Cloudflare MCP. BA dán `MAIL_PASSWORD`, `TUNNEL_TOKEN`, cấu hình rclone. `docker compose -f docker-compose.prod.yml up -d --build`.
- [ ] **Step 4 — bằng chứng nghiệm thu (ghi vào PR):**
  - `https://campusstay.bid` mở từ điện thoại 4G, đăng nhập OTP bằng sinh viên email thật (Quyết định 8); thư từ `noreply.campusstay@gmail.com`.
  - `nmap -Pn -p- 103.178.233.76` từ máy dev → chỉ `22/tcp open`.
  - 6 yêu cầu OTP liền nhau từ máy dev qua `https://campusstay.bid` → lần 6 = 429; `docker compose logs nginx` ghi IP công cộng của máy dev (so với `curl ifconfig.me`).
  - `backup.sh` chạy tay → `rclone ls $R2_REMOTE` thấy bản; `crontab -l` có dòng 02:00; sáng hôm sau kiểm bản tự chạy.
  - Diễn tập: `restore.sh <TS>` → đăng nhập được; ghi thời gian vào `TRIEN-KHAI.md`.
  - BA tạo webhook SePay (URL mục 4 đặc tả, Api_Key = `SEPAY_WEBHOOK_KEY`); BA chuyển 2.000đ theo nội dung hóa đơn giữ chỗ → hóa đơn "đã thanh toán"; xác nhận qua SePay MCP (`list_webhook_logs`).
  - `sudo reboot` → mọi container `Up`, site mở lại được.
- [ ] **Step 5:** Commit cập nhật `TRIEN-KHAI.md` (thời gian diễn tập, sửa chỗ thực tế khác tài liệu).

### Task 7: PR

- [ ] `./mvnw -B verify` và `npm test` xanh; push nhánh; mở PR vào `main` với bằng chứng Task 6 và danh sách Quyết định.
