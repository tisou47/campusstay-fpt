# Lát 10 — VPS & làm cứng: Đặc tả

- Ngày: 2026-12-10
- Thiết kế tổng thể: [2026-12-10-campusstay-v2-design.md](2026-12-10-campusstay-v2-design.md), mục 9 và mục 10 (lát 10)
- Lát trước: v1 1.0.0 (lát 0–9)
- Trạng thái: BA đã duyệt (2026-12-10), bàn giao để code

## 1. Mục đích

Đưa v1 lên Internet tại `https://campusstay.bid` để dùng cho buổi bảo vệ, đồng thời đóng các lỗ hổng ở mục 5 biên bản v1.

**Xong khi:**
- Mở `https://campusstay.bid` từ điện thoại ở mạng ngoài thì đăng nhập OTP được. Thư OTP đến từ `noreply.campusstay@gmail.com`.
- Nhận một giao dịch SePay thật (chuyển khoản nhỏ, ví dụ 2.000đ) qua webhook thì hóa đơn chuyển sang "đã thanh toán".
- Quét cổng VPS từ ngoài chỉ thấy cổng 22 mở.
- Gửi quá 5 yêu cầu OTP/phút từ cùng một IP thì bị chặn (HTTP 429). Log nginx ghi đúng IP thật của người dùng, không phải IP của Cloudflare.
- Sao lưu tự chạy mỗi đêm, có một bản nằm trên R2. Đã diễn tập phục hồi một lần, ghi lại thời gian vào tài liệu.
- Có tài liệu triển khai `docs/TRIEN-KHAI.md`: người khác làm theo dựng lại được từ VPS trắng.

## 2. Phạm vi

**Có:** Dockerfile backend + frontend; `docker-compose.prod.yml`; nginx; Cloudflare Tunnel; SMTP Gmail; giới hạn OTP theo IP; làm cứng SSH/tường lửa; sao lưu + phục hồi; tài liệu triển khai; webhook SePay.

**Không:**
- Môi trường thật thứ hai. Không CI/CD tự triển khai: triển khai bằng một lệnh chạy tay.
- Sửa lỗi nghiệp vụ v1 (lát 11). Giám sát Prometheus (phần cộng).
- Đổi webhook SePay sang HMAC (biên bản v1 mục 5 gợi ý). Api_Key qua HTTPS là đủ cho bảo vệ; ghi vào hướng phát triển.

## 3. Quyết định đã chốt

| # | Quyết định | Ai |
|---|---|---|
| 3.1 | **Một VPS dùng cho demo** tới khi bảo vệ xong, bật profile `demo` (cần tua giờ và dữ liệu mẫu). Khi triển khai thật cho Tân Uyên thì dựng môi trường riêng, tắt `demo`. Câu hỏi 2 mục 12 thiết kế tổng thể đã đóng. | BA (đã thuê 1 VPS) |
| 3.2 | **Tên miền `campusstay.bid`** nhóm tự mua tại Cloudflare. Câu hỏi 3 mục 12 đã đóng. | BA |
| 3.3 | **Cloudflare Tunnel** thay cho Let's Encrypt/Certbot. VPS không mở 80/443; `cloudflared` kết nối ra ngoài tới Cloudflare. | Senior, BA duyệt |
| 3.4 | **R2 chỉ làm nơi chứa bản sao lưu ngoài VPS**, không làm kho ảnh chính (ảnh vẫn qua server để kiểm tra băm, thiết kế mục 7). | Senior, BA duyệt |
| 3.5 | **Build image ngay trên VPS** (`docker compose build`), bỏ qua test vì CI đã chạy. VPS có 4GB RAM; vẫn thêm 2GB swap phòng lúc build Maven. Đẩy image qua GHCR là việc sau, khi có môi trường thứ hai. | Senior |
| 3.6 | **Không bật Bot Fight Mode** của Cloudflare (sẽ chặn webhook SePay). Không cần quy tắc cache: Cloudflare mặc định không cache phản hồi API. | Senior |

## 4. Kiến trúc triển khai

```
Người dùng ──HTTPS──► Cloudflare (campusstay.bid) ◄──tunnel ra ngoài── cloudflared
                                                                          │ mạng docker nội bộ
                                                       nginx:80 ──┬── /        → file tĩnh React (dist)
                                                                  └── /api/    → backend:8080
                                                                                   │
                                                                        postgres:5432 · /data/uploads
```

- Không container nào map cổng ra máy chủ. Postgres và backend chỉ nằm trong mạng docker.
- Tường lửa UFW: chỉ cho vào cổng 22.
- SePay gọi `https://campusstay.bid/api/v1/payments/webhook/sepay`, header `Authorization: Apikey <SEPAY_WEBHOOK_KEY>`.

## 5. Chi tiết

### 5.1 Image
- `backend/Dockerfile`: build nhiều tầng — Maven (Java 21) đóng gói jar, rồi chạy trên JRE 21 bằng user không phải root. Giới hạn heap `-XX:MaxRAMPercentage=50` và đặt `mem_limit` cho container.
- `frontend/Dockerfile`: Node build `dist`, rồi nginx phục vụ. File cấu hình nginx nằm trong `deploy/nginx.conf`.

### 5.2 `docker-compose.prod.yml`
Dịch vụ `postgres`, `backend`, `nginx`, `cloudflared`. Tất cả `restart: unless-stopped`. Volume `pgdata` và `uploads`. Biến bí mật đọc từ `/opt/campusstay/.env` (quyền 600, không vào git). Có `deploy/.env.example` liệt kê đủ biến, giá trị để trống.

### 5.3 nginx
- `real_ip_header CF-Connecting-IP;` + `set_real_ip_from` **chỉ** mạng docker. Nếu không, mọi yêu cầu trông như cùng một IP và giới hạn OTP chặn nhầm mọi người.
- Giới hạn: `POST /api/v1/auth/otp/request` và `/otp/verify` 5 yêu cầu/phút/IP; `/api/v1/auth/login` 10/phút/IP. Vượt thì 429.
- `client_max_body_size 6m` (khớp giới hạn multipart của Spring).
- Header bảo mật cơ bản: `X-Content-Type-Options`, `Referrer-Policy`, `X-Frame-Options DENY`.
- Swagger (`/swagger-ui`, `/v3/api-docs`) chặn ở nginx trên VPS.

### 5.4 Backend: cấu hình SMTP
Thêm vào `application.yml`, giá trị mặc định giữ nguyên để máy dev vẫn dùng Mailpit:
`MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH` (mặc định `false`), `MAIL_STARTTLS` (mặc định `false`).
Trên VPS: `smtp.gmail.com:587`, auth + STARTTLS bật, `MAIL_FROM=noreply.campusstay@gmail.com`. Có test xác nhận cấu hình mặc định không đổi.

### 5.5 Biến bí mật trên VPS
`JWT_SECRET` (sinh ngẫu nhiên 64 byte), `DB_PASSWORD`, `SEPAY_WEBHOOK_KEY`, `ADMIN_PASSWORD`: tạo bằng `openssl rand` ngay trên VPS. `MAIL_PASSWORD` (App Password Gmail) và `TUNNEL_TOKEN`: **BA tự dán vào `.env` trên VPS**, không gửi qua chat, không vào git.

### 5.6 Làm cứng VPS
- Tạo user `deploy` (sudo, nhóm docker), đăng nhập bằng khóa SSH. Tắt đăng nhập bằng mật khẩu và đăng nhập root.
- UFW: mặc định chặn vào, chỉ cho 22. Fail2ban cho sshd. Cập nhật bảo mật tự động (`unattended-upgrades`).
- Swap 2GB. Múi giờ `Asia/Ho_Chi_Minh`.

### 5.7 Sao lưu & phục hồi
- `deploy/backup.sh` chạy cron 02:00: `pg_dump -Fc` + nén thư mục uploads, giữ 7 bản trên VPS, đẩy lên bucket R2 `campusstay-backup` bằng `rclone`. R2 giữ 30 ngày (lifecycle rule).
- `deploy/restore.sh <bản>`: phục hồi vào database mới, kiểm tra số dòng một vài bảng chính.
- Diễn tập một lần: xóa database demo → phục hồi → đăng nhập được, ghi thời gian vào `TRIEN-KHAI.md`.

### 5.8 Đặt lại demo trên VPS
`deploy/demo-reset.sh`: như `scripts/demo-reset.sh` nhưng cho compose prod (xóa volume database, giữ nguyên `.env`). Hỏi xác nhận.

### 5.9 Tài liệu `docs/TRIEN-KHAI.md`
Từ VPS trắng tới chạy được; cập nhật phiên bản mới; sao lưu/phục hồi; xoay vòng khóa bí mật; xử lý sự cố thường gặp (tunnel đứt, hết RAM, Gmail từ chối thư).

## 6. Rủi ro đã biết

- **Profile `demo` trên Internet:** tài khoản mẫu có mật khẩu đã biết (dữ liệu `R__demo_data.sql`). Các API tua giờ và giả lập thanh toán chỉ quản lý/admin gọi được, nhưng ai biết mật khẩu mẫu là vào được. Giảm rủi ro: đổi mật khẩu tài khoản quản lý/admin mẫu sau mỗi lần đặt lại demo; tắt `demo` khi triển khai thật.
- **4GB RAM:** đủ cho Spring Boot + Postgres + nginx; build trên VPS ước lượng 3–5 phút.
- **Gmail:** khoảng 500 thư/ngày. Thư có thể vào mục spam lần đầu.
- **Một VPS, không dự phòng:** VPS hỏng trước buổi bảo vệ thì phục hồi từ R2 sang VPS mới theo tài liệu.

## 7. Việc BA cần làm (tôi sẽ báo đúng lúc)

1. Thêm khóa SSH công khai của máy dev vào VPS (tôi gửi lệnh, bạn chạy trong console Cloudzone hoặc qua SSH root).
2. Tạo Tunnel trong Cloudflare Zero Trust, trỏ `campusstay.bid` → `http://nginx:80`, dán token vào `.env` trên VPS.
3. Dán App Password Gmail vào `.env` trên VPS.
4. Tạo R2 API token (chỉ quyền ghi bucket `campusstay-backup`), dán vào cấu hình rclone trên VPS.
5. Tạo webhook trên SePay với URL ở mục 4, kiểu Api_Key, khóa lấy từ `.env`.
6. Chuyển khoản thử 2.000đ để nghiệm thu.
