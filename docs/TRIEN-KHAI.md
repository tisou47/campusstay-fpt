# Triển khai CampusStay lên VPS

Tài liệu này dựng CampusStay từ một VPS Ubuntu 24.04 trắng tới `https://campusstay.bid`, rồi hướng dẫn cập nhật, sao lưu/phục hồi, xoay vòng khóa và xử lý sự cố. Đặc tả: [lát 10](superpowers/specs/2026-12-10-lat-10-vps-lam-cung.md).

```
Người dùng ──HTTPS──► Cloudflare (campusstay.bid) ◄── tunnel ra ngoài ── cloudflared
                                                         │ mạng docker 172.30.0.0/24
                                       nginx:80 ──┬── /      → file tĩnh React
                                                  └── /api/  → backend:8080 ── postgres:5432, volume uploads
```

- Không container nào mở cổng ra máy chủ. Tường lửa chỉ cho vào cổng 22 (SSH).
- Mã nguồn ở `/opt/campusstay`, bí mật ở `/opt/campusstay/.env` (quyền 600, không vào git), bản sao lưu ở `/opt/campusstay/backups` và bucket R2 `campusstay-backup`.
- Mọi lệnh `docker compose` dưới đây chạy trong `/opt/campusstay`, dạng `docker compose -f docker-compose.prod.yml ...`. Đặt bí danh cho gọn: `alias dc='docker compose -f /opt/campusstay/docker-compose.prod.yml'` (thêm vào `~/.bashrc` của `deploy`).

**Không bao giờ** gửi mật khẩu, App Password, token Tunnel hay khóa R2 qua chat/email. Dán thẳng vào `.env` hoặc `rclone config` trên VPS.

## 1. Từ VPS trắng tới chạy được

### 1.1 Truy cập bằng khóa SSH

Trên máy quản trị (một lần):

```bash
ssh-keygen -t ed25519 -f ~/.ssh/campusstay_vps -C campusstay-admin
cat ~/.ssh/campusstay_vps.pub
```

Trên VPS, đăng nhập root (console nhà cung cấp hoặc SSH mật khẩu lần cuối), dán khóa công khai:

```bash
mkdir -p ~/.ssh && chmod 700 ~/.ssh
echo 'ssh-ed25519 AAAA... campusstay-admin' >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys
```

Kiểm tra từ máy quản trị: `ssh -i ~/.ssh/campusstay_vps root@<IP> true`.

### 1.2 Làm cứng (chạy bằng root)

```bash
# Cập nhật, múi giờ, công cụ
apt-get update && apt-get -y upgrade
timedatectl set-timezone Asia/Ho_Chi_Minh
apt-get install -y ufw fail2ban unattended-upgrades git

# User deploy (sudo), dùng chung khóa SSH của root
adduser --disabled-password --gecos "" deploy
usermod -aG sudo deploy
echo 'deploy ALL=(ALL) NOPASSWD:ALL' > /etc/sudoers.d/deploy && chmod 440 /etc/sudoers.d/deploy
install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
install -m 600 -o deploy -g deploy ~/.ssh/authorized_keys /home/deploy/.ssh/authorized_keys
```

**Trước khi tắt mật khẩu/root**, mở cửa sổ thứ hai và kiểm `ssh -i ~/.ssh/campusstay_vps deploy@<IP> sudo true`. Được rồi mới chạy:

```bash
# Tên 00-... để đứng trước 50-cloud-init.conf (sshd lấy giá trị gặp đầu tiên).
cat > /etc/ssh/sshd_config.d/00-campusstay.conf <<'EOF'
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
EOF
sshd -t && systemctl restart ssh

# Tường lửa: chặn mọi cổng vào trừ 22
ufw default deny incoming
ufw default allow outgoing
ufw allow 22/tcp
ufw --force enable

# Fail2ban cho sshd (Ubuntu 24.04 đọc log qua journald)
cat > /etc/fail2ban/jail.local <<'EOF'
[sshd]
enabled = true
backend = systemd
EOF
systemctl enable --now fail2ban && systemctl restart fail2ban

# Cập nhật bảo mật tự động
dpkg-reconfigure -f noninteractive -plow unattended-upgrades

# Swap 2GB (phòng lúc build Maven). Ubuntu thường đã có /swap.img 2GB: xem `swapon --show`, có rồi thì bỏ qua.
if ! swapon --show | grep -q .; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
```

Kiểm tra: `ufw status` (chỉ 22), `fail2ban-client status sshd`, `swapon --show`, `timedatectl | grep zone`, và `ssh root@<IP>` phải bị từ chối.

> Docker có thể vượt qua UFW với các cổng được `ports:` mở. File `docker-compose.prod.yml` cố ý không mở cổng nào; đừng thêm `ports:` vào đó.

### 1.3 Docker

Từ đây đăng nhập bằng `deploy`.

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker deploy   # đăng xuất rồi vào lại để có hiệu lực
docker compose version
```

### 1.4 Mã nguồn

Repo GitHub là private: tạo deploy key chỉ đọc trên VPS.

```bash
ssh-keygen -t ed25519 -f ~/.ssh/github_deploy -N "" -C campusstay-vps
cat ~/.ssh/github_deploy.pub
```

Thêm khóa này ở GitHub → repo `tisou47/campusstay-fpt` → Settings → Deploy keys → Add (không tick "Allow write access"). Rồi:

```bash
cat >> ~/.ssh/config <<'EOF'
Host github.com
  IdentityFile ~/.ssh/github_deploy
EOF
sudo install -d -o deploy -g deploy /opt/campusstay
git clone git@github.com:tisou47/campusstay-fpt.git /opt/campusstay
```

### 1.5 File bí mật `.env`

```bash
cd /opt/campusstay
cp deploy/.env.example .env && chmod 600 .env
# Sinh các giá trị ngẫu nhiên ngay trên VPS:
sed -i "s|^DB_PASSWORD=.*|DB_PASSWORD=$(openssl rand -hex 24)|" .env
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')|" .env
sed -i "s|^DOOR_CODE_KEY=.*|DOOR_CODE_KEY=$(openssl rand -base64 32)|" .env
sed -i "s|^SEPAY_WEBHOOK_KEY=.*|SEPAY_WEBHOOK_KEY=$(openssl rand -hex 32)|" .env
sed -i "s|^ADMIN_PASSWORD=.*|ADMIN_PASSWORD=$(openssl rand -base64 18)|" .env
sed -i "s|^ADMIN_EMAIL=.*|ADMIN_EMAIL=manager.tanuyen@fpt.edu.vn|" .env
nano .env   # tự dán MAIL_PASSWORD (App Password Gmail) và TUNNEL_TOKEN (mục 1.6)
```

`ADMIN_PASSWORD` là mật khẩu đăng nhập nhân viên: xem bằng `grep ADMIN_PASSWORD .env`. Chỉ có tác dụng khi database chưa có tài khoản nhân viên nào (lần chạy đầu, hoặc sau đặt lại demo).

### 1.6 Cloudflare Tunnel

Cloudflare → Zero Trust → Networks → Tunnels → Create a tunnel → Cloudflared → đặt tên `campusstay`. Ở bước cài connector, chỉ sao chép **token** (chuỗi dài sau `--token`), dán vào `TUNNEL_TOKEN=` trong `.env`. Không chạy lệnh cài trên VPS: `cloudflared` đã chạy trong docker.

Tab Public Hostname: hostname `campusstay.bid` (để trống subdomain), Service `HTTP` → `nginx:80`.

Ở Cloudflare → `campusstay.bid` → Security: **không** bật Bot Fight Mode (chặn webhook SePay).

### 1.7 Chạy

```bash
cd /opt/campusstay
docker compose -f docker-compose.prod.yml up -d --build   # lần đầu 3–5 phút
docker compose -f docker-compose.prod.yml ps
docker compose -f docker-compose.prod.yml logs -f backend   # chờ "Started CampusstayApplication"
```

Mở `https://campusstay.bid`. Docker tự bật lại mọi container khi VPS khởi động lại.

### 1.8 Sao lưu lên R2

1. Cloudflare → R2 → tạo bucket `campusstay-backup` (nếu chưa có). Bucket → Settings → Object lifecycle rules → thêm quy tắc xóa object sau **30 ngày**.
2. R2 → Manage API tokens → Create API token: quyền **Object Read & Write**, chỉ áp cho bucket `campusstay-backup`. Ghi lại Access Key ID, Secret Access Key và endpoint `https://<account-id>.r2.cloudflarestorage.com`.
3. Cài rclone bản chính thức (bản 1.60 trong apt của Ubuntu 24.04 bị R2 trả lỗi 501 khi tải lên):

   ```bash
   cd /tmp && V=$(curl -fsSL https://downloads.rclone.org/version.txt | awk '{print $2}')
   curl -fsSL https://downloads.rclone.org/$V/SHA256SUMS -o rclone.sums
   curl -fsSLO https://downloads.rclone.org/$V/rclone-$V-linux-amd64.deb
   grep "rclone-$V-linux-amd64.deb" rclone.sums | sha256sum -c - && sudo dpkg -i rclone-$V-linux-amd64.deb
   ```

   Rồi tự gõ (giá trị không qua chat). `read -rs` nhận khóa không hiện ra màn hình và không vào lịch sử lệnh:

   ```bash
   read -rs -p "Access key ID: " K; echo; read -rs -p "Secret access key: " S; echo
   rclone config create r2 s3 provider Cloudflare env_auth false \
     access_key_id "$K" secret_access_key "$S" \
     endpoint https://<account-id>.r2.cloudflarestorage.com no_check_bucket true
   unset K S
   chmod 600 ~/.config/rclone/rclone.conf
   ```

4. Chạy thử và đặt lịch 02:00 hằng đêm:

   ```bash
   /opt/campusstay/deploy/backup.sh && rclone ls r2:campusstay-backup
   (crontab -l 2>/dev/null; echo '0 2 * * * /opt/campusstay/deploy/backup.sh >> /opt/campusstay/backups/backup.log 2>&1') | crontab -
   ```

### 1.9 Webhook SePay

SePay → Tích hợp WebHooks → Thêm:
- URL: `https://campusstay.bid/api/v1/payments/webhook/sepay`
- Kiểu chứng thực: **API Key**, khóa = giá trị `SEPAY_WEBHOOK_KEY` trong `.env` (`grep SEPAY_WEBHOOK_KEY .env`).
- Sự kiện: tiền vào, tài khoản VietinBank đã liên kết.

**Tài khoản VietinBank cá nhân:** SePay chỉ nhận giao dịch có nội dung **bắt đầu bằng `SEVQR`** ([docs.sepay.vn/ket-noi-vietinbank.html](https://docs.sepay.vn/ket-noi-vietinbank.html)). Chuyển khoản khác vẫn vào tài khoản nhưng SePay không thấy, nên không có webhook. Vì vậy nội dung chuyển khoản và mã QR của hệ thống luôn là `SEVQR <mã hóa đơn>`, ví dụ `SEVQR CS00000045`. Sinh viên tự gõ tay thì phải giữ đúng thứ tự này.

Ở my.sepay.vn → Cấu hình chung → Cấu trúc mã thanh toán, có thể thêm mẫu tiền tố `CS`, hậu tố 8 chữ số để SePay hiển thị mã trong lịch sử giao dịch (không bắt buộc: backend tự tìm mã trong nội dung).

Thử: quét QR của một hóa đơn và chuyển đúng số tiền → hóa đơn chuyển "đã thanh toán". Lịch sử gọi webhook xem trên SePay.

## 2. Cập nhật phiên bản mới

```bash
cd /opt/campusstay
deploy/backup.sh                       # sao lưu trước khi cập nhật
git fetch origin && git checkout <commit trên main>   # VPS đang ở detached HEAD nên git pull sẽ báo lỗi
docker compose -f docker-compose.prod.yml build       # web cũ vẫn chạy trong lúc dựng
docker compose -f docker-compose.prod.yml up -d
docker compose -f docker-compose.prod.yml logs -f backend
```

**Trước khi cập nhật lên bản có lát 14b:** tiền quá hạn tính lùi về ngày hết ân hạn của kỳ, kể cả với đơn cũ nhân viên quên trả phòng hộ. Liệt kê các đơn đó và trả phòng hộ trên bản cũ trước, nếu không sinh viên đã rời đi sẽ bị tính nhiều tháng quá hạn:

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt -c "SELECT b.id, s.student_code, t.code, t.end_date FROM bookings b JOIN students s ON s.id = b.student_id JOIN academic_terms t ON t.id = b.term_id WHERE b.status = 'CHECKED_IN' AND t.end_date < current_date ORDER BY t.end_date"
```

Migration Flyway tự chạy khi backend khởi động. Lát 14a thêm V13 (bồi thường dùng chung, khiếu nại), không có khóa cấu hình mới; bảng kê trả phòng gửi trước khi cập nhật vẫn quyết toán theo cách tính cũ. Lát 14b thêm V14 (trạng thái quá hạn trả phòng, hóa đơn `OVERSTAY`, bảng `refund_accounts` số tài khoản nhận hoàn) và hai khóa cấu hình, sửa trong màn Cấu hình: `OVERSTAY_GRACE_HOURS` (mặc định 24, số giờ ân hạn sau ngày kết thúc kỳ trước khi đơn thành quá hạn) và `OVERSTAY_RATE` (mặc định 1,5, hệ số nhân đơn giá ngày khi tính tiền quá hạn). Sau khi deploy, lần chạy tác vụ đầu tiên chuyển ngay mọi sinh viên kỳ đã kết thúc quá ân hạn mà chưa trả phòng sang quá hạn và gửi nhắc. Bảng kê gửi trước khi cập nhật không có tiền quá hạn và vẫn quyết toán với tiền quá hạn 0 (V15). Đổi `deploy/nginx/default.conf` thì sau `git pull` kiểm tra rồi nạp lại: `docker compose -f docker-compose.prod.yml exec nginx nginx -t && docker compose -f docker-compose.prod.yml exec nginx nginx -s reload`. Container thấy ngay file mới vì `deploy/nginx/` được gắn nguyên thư mục (gắn từng file thì giữ bản cũ sau `git pull`). nginx tự tra lại địa chỉ backend mỗi 10 giây, nên cập nhật riêng backend không cần khởi động lại nginx.

Lát 15 thêm V16 (nhật ký kiểm toán chống sửa: chuỗi băm, trigger chặn sửa/xóa, bảng `audit_checks`), không có khóa cấu hình mới. Các dòng nhật ký đang có giữ nguyên nội dung và được đưa vào chuỗi. **Sao lưu trước khi cập nhật**, rồi sau khi deploy:

1. Vào **Nhật ký kiểm toán** (quản lý hoặc quản trị), bấm **Kiểm tra toàn vẹn** một lần để có mốc đầu tiên. Từ đó hệ thống tự kiểm tra mỗi ngày nghiệp vụ.
2. Ảnh tải lên trước lát này hiện là "ảnh cũ chưa được nhật ký phủ". Đó không phải lỗi.

Giới hạn cần biết:

- Dòng nhật ký có trước V16 chỉ được bảo vệ kể từ lúc chạy V16.
- Các dòng cuối bị xóa trước khi có lần kiểm tra nào thì không phát hiện được; khoảng hở tối đa là một ngày.
- Người có quyền quản trị database tắt được trigger, tính lại cả chuỗi và sửa bảng `audit_checks`.

Không xóa dữ liệu thử trong `audit_log` bằng tay: lần kiểm tra sau sẽ báo lỗi, và chỉ hết khi phục hồi đúng dữ liệu cũ.

Lát 23 thêm V19 (lý do rời, cột `resent_at` của bảng kê, `students.debt_reminded_on`, `refunds.exported_at`) và V20 (bỏ cọc). **Sao lưu trước khi cập nhật**: V20 đổi tiền thật và không có lệnh lùi.

- V20 chuyển mọi cọc đang giữ thành khoản **Cần hoàn** loại cọc, nguyên số, gắn đơn ở mới nhất của sinh viên (không có đơn thì để trống). Hóa đơn chưa trả đủ còn dòng cọc thì bỏ dòng đó; số đã chuyển đủ tiền phòng thì hóa đơn thành đã thanh toán, phần thừa vào Cần hoàn của giao dịch mới nhất. Đơn đăng ký của hóa đơn đó được tác vụ hết hạn giữ chỗ xử lý ở lượt chạy kế tiếp như một lần trả đủ (gia hạn thì giữ giường cũ, quá hạn giữ chỗ thì khôi phục nếu còn suất). Mỗi thay đổi có một dòng nhật ký kiểm toán. Thời điểm ghi theo giờ nghiệp vụ (trên máy demo có cộng đồng hồ demo). Sau khi deploy, vào **Cần hoàn** kiểm tra danh sách, rồi bấm **Kiểm tra toàn vẹn** ở Nhật ký kiểm toán.
- Khóa `DEPOSIT_AMOUNT` và `REFUND_PERCENT_LEAVE` bị xóa. Ba khóa hoàn theo lý do nhận mặc định lúc khởi động: `REFUND_PERCENT_VOLUNTARY` 0%, `REFUND_PERCENT_DISCIPLINE` 0%, `REFUND_PERCENT_SCHOOL` 100%. Kiểm lại trên màn **Cấu hình**.
- Bảng kê trả phòng gửi trước khi cập nhật chưa có lý do rời: khi quyết toán được tính theo lý do "tự xin rời" (`REFUND_PERCENT_VOLUNTARY`). Muốn tính theo lý do khác thì nhân viên gửi lại bảng kê và chọn lý do.
- Tác vụ ngày mới `DEBT_REMINDER` bắt đầu từ ngày deploy (không chạy bù): sinh viên đã rời còn hóa đơn quá hạn nhận nhắc nợ ngay lần chạy đầu, rồi 30 ngày một lần.

Lát 24 thêm V21 (đợt tính điện nước theo kỳ). **Sao lưu trước khi cập nhật**: V21 đổi định mức, đơn giá và bảng kết quả điện nước, không có lệnh lùi.

- Định mức thành **theo phòng mỗi kỳ**: mọi loại phòng nhận 200 số điện và 12 khối nước. Kiểm lại ở **Loại phòng**.
- Đơn giá đổi sang 2.500 ₫ một số điện và 10.000 ₫ một khối nước **chỉ khi đang là mặc định cũ** (3.500 và 15.000); đã chỉnh tay thì giữ. Kiểm ở **Cấu hình**. Có thêm khóa `UTILITY_SPLIT_MODE` (mặc định `NIGHTS`: chia theo đêm ở; `EQUAL`: chia đều).
- Tháng đang "Đã xem trước" về "Đang nhập", kết quả xem trước bị xóa; chỉ số giữ nguyên.
- Hóa đơn điện nước theo tháng đã phát hành giữ nguyên, và **không bị trừ** khỏi đợt tính của kỳ. Máy nào đã phát hành điện nước theo tháng của kỳ đang chạy (ví dụ VPS từng chạy thử demo) thì nên đặt lại demo; **hỏi BA trước khi đặt lại**.
- Sau khi cập nhật: khi tháng cuối của kỳ kết thúc, Việc hôm nay nhắc "Điện nước kỳ … chưa phát hành"; quản lý KTX mở đợt tính ở **Chốt điện nước → Điện nước theo kỳ**.

Lát 25 thêm V22 (bảng `credit_violations` cho điểm uy tín). V22 chỉ thêm bảng, không đổi dữ liệu cũ.

- Màn **Cấu hình**, nhóm Đăng ký, có hai khóa mới: `CREDIT_START` = 100 (điểm ban đầu) và `CREDIT_MIN_TO_REGISTER` = 50 (dưới mức này thì không tạo được đơn gia hạn hay đơn mới). Mọi sinh viên bắt đầu ở 100.
- Máy chạy profile `demo`: dữ liệu mẫu tự chạy lại khi cập nhật và thêm 2 vi phạm cho sinh viên điểm thấp (điểm 45) nếu bạn này chưa có vi phạm nào. Bạn này là `IA190012` từ bộ dữ liệu 24/12/2026, trước đó là `IA170012`. Lên bộ 24/12/2026 thì **phải** đặt lại, nếu không dữ liệu cũ và mới bị trộn: xem [dua-len-production.md](demo/dua-len-production.md). Các bước demo khác chỉ đúng số trên dữ liệu vừa đặt lại; **hỏi BA trước khi đặt lại**.

Lát 26 (PR 1) thêm V23, V24, V25, V26. Không có khóa cấu hình mới.

- **V23** cấm hai phòng cùng tòa có số chỉ khác hoa thường (`a101` và `A101`). Nếu dữ liệu đang có cặp như vậy, V23 dừng, backend không khởi động, log ghi "Số phòng trùng khi bỏ qua hoa thường: …" kèm mã tòa và các số phòng. Cách xử lý: đổi tên một trong hai phòng bằng SQL (`UPDATE rooms SET room_number = '…' WHERE id = …`), rồi khởi động lại backend. PostgreSQL hoàn tác toàn bộ V23 khi lỗi nên không cần sửa gì thêm. Kiểm trước khi cập nhật: `SELECT building_id, lower(room_number), count(*) FROM rooms GROUP BY 1, 2 HAVING count(*) > 1;` phải không ra dòng nào.
- **V24** đổi chỉ mục duy nhất của đơn: đơn trả trễ (`LATE_PAYMENT_HOLD`) không còn chặn sinh viên đăng ký lại trong kỳ.
- **V25** thêm cột ảnh cho từng món hỏng trong biên bản kiểm phòng (`checkout_reviews.item_photos`). Biên bản cũ có giá trị rỗng, vẫn quyết toán như trước.
- **V26** thêm cột `refunds.bounced_at`: khoản quản lý KTX ghi "Ngân hàng trả lại" không vào file CSV lần sau cho đến khi sinh viên lưu lại số tài khoản. Chỉ thêm cột, không đổi dữ liệu cũ.
- **V42** bỏ vai trò kế toán: tài khoản kế toán cũ thành quản lý KTX, bị đăng xuất một lần, có dòng nhật ký. Nhật ký cũ giữ nguyên.

### Mốc ngày khi tạo kỳ mới

Theo cẩm nang KTX (BR-KY-02, BR-KY-03):

- Kỳ kết thúc ngày 30 của tháng cuối kỳ: Spring 30/4, Summer 30/8, Fall 30/12.
- Đợt gia hạn của kỳ sau đóng ngày 20 của tháng cuối kỳ hiện tại.
- Sau ngày 20 đó, nhân viên không nhận yêu cầu hủy đơn đã thanh toán.

Dữ liệu mẫu demo rút ngắn đợt gia hạn (01/11–05/11) để trình diễn liền một buổi; bản thật dùng mốc trên.

## 3. Sao lưu và phục hồi

- `deploy/backup.sh`: `pg_dump -Fc` + nén thư mục ảnh thành `backups/<bản>.db.dump` và `backups/<bản>.uploads.tar.gz` (bản = `YYYYMMDD-HHMM`), giữ 7 bản trên VPS, đẩy lên `R2_REMOTE`. Lỗi (kể cả R2) thì thoát mã khác 0, ghi vào `backups/backup.log`, xóa file dở dang và gửi email 30 dòng log cuối tới `ADMIN_EMAIL` qua SMTP trong `.env`. Ảnh thay đổi trong lúc nén chỉ là cảnh báo, bản vẫn dùng được.
- Ảnh được nén sau khi dump database, nên bản sao lưu có thể thừa ảnh vừa tải lên, không thiếu ảnh mà database nhắc tới.
- `deploy/restore.sh <bản>`: thiếu file trên VPS thì tải từ R2; kiểm file ảnh không hỏng; hỏi xác nhận (gõ `khoiphuc`); dừng backend, **đổi tên database hiện tại thành `campusstay_fpt_truoc_<giờ>`** (giữ lại, không xóa), nạp bản dump vào database mới trong một giao dịch, chép lại ảnh, bật backend, in số dòng các bảng chính. Nạp lỗi (bản dump hỏng) thì tự trả database cũ về và bật lại backend. Không tìm thấy bản thì báo lỗi và không đụng gì. Kiểm tra xong thì xóa database cũ theo lệnh script in ra.
- Bản demo: phục hồi giữ đúng giờ demo như lúc tạo bản sao lưu (script đọc giờ tạo bản và trừ đi thời gian đã trôi). Máy thật không có độ lệch giờ nên không đổi gì. Không đọc được giờ tạo bản thì script báo và để giờ demo như trong bản (đã trôi theo giờ thật).

```bash
ls /opt/campusstay/backups          # bản trên VPS
rclone ls r2:campusstay-backup      # bản trên R2
deploy/restore.sh 20261211-0200
```

**Phục hồi sang VPS mới** (VPS cũ hỏng): làm mục 1.1–1.8 trên VPS mới (cùng token Tunnel, cùng `.env` nếu còn, nếu không thì tạo mới và cập nhật khóa SePay), `docker compose ... up -d --build`, rồi `deploy/restore.sh <bản mới nhất trên R2>`.

**Sau mỗi lần phục hồi:** vào **Nhật ký kiểm toán**, bấm **Kiểm tra toàn vẹn**. Không đạt nghĩa là bản sao lưu đã hỏng hoặc bị sửa từ trước, hoặc thiếu file ảnh.

### Diễn tập phục hồi

| Ngày | Nơi | Cách | Thời gian phục hồi | Kết quả |
|---|---|---|---|---|
| 2026-12-10 | Máy dev (stack prod, docker) | `dropdb` → `restore.sh` | 8 giây | Số dòng khớp, ảnh về đủ, đăng nhập được |
| 2026-12-11 | VPS Cloudzone (demo) | Xóa bản cục bộ, `dropdb` → `restore.sh 20261211-0120` (tải từ R2) | 5 giây phục hồi; 20 giây từ lúc xóa database tới đăng nhập được qua `https://campusstay.bid` | Số dòng khớp (101 users / 35 bookings / 44 invoices), đăng nhập nhân viên 200 |

## 4. Đặt lại demo

```bash
deploy/demo-reset.sh    # gõ 'xoa' để xác nhận
```

Script **từ chối** chạy khi `.env` không bật profile `demo` (`SPRING_PROFILES_ACTIVE`), để không xóa nhầm bản thật. Mọi output ghi thêm vào `deploy/demo-reset.log`. Script chạy hết dù output bị cắt (ví dụ `| head`) hay SSH rớt; nếu lỗi sau khi đã dừng stack thì tự bật lại. **Hỏi BA trước khi đặt lại demo.**

Xóa volume database và ảnh, khởi động lại; profile `demo` nạp lại dữ liệu mẫu (giờ demo 03/11/2026 08:00). `.env` giữ nguyên, tài khoản nhân viên được tạo lại từ `ADMIN_EMAIL`/`ADMIN_PASSWORD`. Tài khoản nhận tiền tự về tài khoản VietinBank đã liên kết SePay (`db/demo/R__demo_bank.sql`), không cần nhập lại. Đây là tài khoản thật: quét mã QR rồi xác nhận là chuyển tiền thật.

Các **lời giải thích của AI** đã bấm sẵn được giữ lại: script xuất chúng ra `deploy/ai-explanations.sql` trước khi xóa, rồi nạp lại khi backend đã chạy (chờ tối đa khoảng 2 phút). Phần này hỏng thì chỉ có dòng "CẢNH BÁO", việc đặt lại vẫn xong. Lần đặt lại đầu tiên sau khi nâng cấp lên lát 32 luôn có cảnh báo "không xuất được", vì bảng chưa có. Gặp cảnh báo "chưa nạp lại được" thì chờ backend chạy rồi nạp tay:

```bash
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt < deploy/ai-explanations.sql
```

**Đưa giờ demo về mốc mà không xóa dữ liệu** (đặt lại từ hôm trước, giờ demo đã trôi theo giờ thật):

```bash
deploy/demo-mark.sh                            # về 03/11/2026 08:00
deploy/demo-mark.sh --moc "2026-11-04 08:00"   # mốc khác, giờ Việt Nam, chỉ được lùi
```

Dùng khi chưa ai bấm Tua sau lần đặt lại và giờ demo chưa quá 2 ngày sau mốc. Script cũng chỉ chạy với profile `demo`:
dừng backend (để tác vụ chạy mỗi phút không chạy xen), đổi độ lệch giờ, lùi ngày chạy tác vụ về ngày mốc, rồi bật lại
backend (chờ khoảng 30 giây). Script từ chối, phải dùng `demo-reset.sh`, khi: đã có người bấm Tua; giờ demo đã quá 2 ngày
sau mốc (tác vụ tự chạy theo giờ demo, quá xa thì có thể đã đổi dữ liệu); hoặc mốc nằm sau giờ demo (muốn tới ngày sau
thì bấm Tua trên web). Lỗi giữa chừng thì backend vẫn được bật lại với giờ cũ.

## 5. Xoay vòng khóa bí mật

Sửa `.env` rồi `docker compose -f docker-compose.prod.yml up -d` (compose tạo lại container có biến đổi).

| Khóa | Cách đổi | Ảnh hưởng |
|---|---|---|
| `JWT_SECRET` | `openssl rand -base64 64 \| tr -d '\n'` | Mọi người bị đăng xuất |
| `DOOR_CODE_KEY` | `openssl rand -base64 32` | Mọi mã cửa đã lưu không đọc được nữa: nhân viên nhập lại mã từng phòng (màn Phòng → "Mã cửa"); sinh viên thấy "Liên hệ nhân viên" tới khi nhập lại |
| `FIREBASE_KEY` | Tạo khóa mới và đặt lên VPS như mục 8.4, rồi xóa khóa cũ trong Google Cloud Console → IAM → Service Accounts → Keys | Không; trong lúc khóa sai, chuông và email vẫn chạy |
| `ANTHROPIC_API_KEY` | Tạo khóa mới và dán vào `.env` như mục 9, rồi xóa khóa cũ ở trang API keys của Claude Console | Không; trong lúc khóa sai, màn xếp phòng chỉ báo "Chưa có giải thích của AI", xếp phòng vẫn chạy |
| `SEPAY_WEBHOOK_KEY` | `openssl rand -hex 32`, rồi dán khóa mới vào webhook SePay **ngay sau đó** | Webhook giữa hai bước bị 401; SePay gửi lại được từ lịch sử |
| `MAIL_PASSWORD` | Google Account → Security → App passwords: tạo mới, xóa cái cũ | Không |
| `TUNNEL_TOKEN` | Zero Trust → Tunnels → `campusstay` → Refresh token | Site gián đoạn vài giây |
| `DB_PASSWORD` | Đổi trong Postgres trước (lệnh dưới bảng), rồi sửa `.env` | Backend khởi động lại |
| `ADMIN_PASSWORD` | Chỉ dùng lúc tạo tài khoản đầu tiên; đổi sau đó ở trang **Đổi mật khẩu** (`/change-password`) của web nhân viên | Không |
| Khóa R2 | Tạo token mới, cập nhật rclone (lệnh dưới bảng), xóa token cũ | Không |

Hai lệnh trên nhận bí mật bằng `read -rs`: không hiện ra màn hình, không vào lịch sử lệnh. Trong vài giây lệnh chạy, bí mật vẫn có trong danh sách tiến trình của VPS (`ps`), nên chỉ chạy khi không có ai khác đăng nhập máy.

```bash
# DB_PASSWORD
read -rs -p "Mật khẩu database mới: " NEW_DB_PW; echo
docker compose -f docker-compose.prod.yml exec -T postgres psql -U campusstay -d campusstay_fpt -v pw="$NEW_DB_PW" <<'SQL'
ALTER USER campusstay PASSWORD :'pw';
SQL
unset NEW_DB_PW

# Khóa R2
read -rs -p "Access key ID: " K; echo; read -rs -p "Secret access key: " S; echo
rclone config update r2 access_key_id "$K" secret_access_key "$S"
unset K S
```

## 6. Sự cố thường gặp

**Backend không khởi động, log có "DOOR_CODE_KEY phải là 32 byte mã hóa base64".**
`.env` thiếu `DOOR_CODE_KEY` hoặc giá trị không phải 32 byte base64. Sinh bằng `openssl rand -base64 32`, dán vào `.env`, rồi `docker compose -f docker-compose.prod.yml up -d`. Nếu đây là khóa **mới** thay cho khóa cũ đã mất, nhân viên phải nhập lại mã cửa mọi phòng (mục 5).

**Site báo lỗi 1033 / 502 của Cloudflare (tunnel đứt).**
`docker compose -f docker-compose.prod.yml logs --tail 50 cloudflared`. Token sai/hết hạn → lấy token mới (mục 5). Container nginx chết → `ps`, `logs nginx`. Mạng VPS ra ngoài bị chặn → `curl -I https://cloudflare.com`. Thường chỉ cần `docker compose ... restart cloudflared`.

**Hết RAM (backend bị kill, `docker compose ps` thấy Restarting).**
`free -h`, `docker stats --no-stream`, `dmesg | grep -i oom`. Giới hạn: backend 1536 MB (heap 50%), postgres 768 MB, nginx và cloudflared mỗi cái 128 MB. Build trên VPS tốn RAM nhất: nếu build bị kill, kiểm swap (`swapon --show`), hoặc `docker compose ... stop backend` rồi build lại.

**Gmail từ chối thư (OTP không đến).**
`docker compose ... logs backend | grep -i mail`.
- `535 Username and Password not accepted`: App Password sai/bị thu hồi, hoặc tài khoản chưa bật xác minh 2 bước → tạo App Password mới.
- `550`/giới hạn: Gmail gửi tối đa khoảng 500 thư/ngày; chờ 24 giờ.
- Thư vào Spam: lần đầu thường bị; đánh dấu "Không phải spam".
- `MAIL_FROM` phải trùng `MAIL_USERNAME`, nếu không Gmail tự đổi người gửi.
- Sinh viên dữ liệu mẫu có email `@sv.campusstay.test`, thư gửi tới họ không đến được: muốn thử OTP thì đổi email một sinh viên sang hộp thư thật.

**Bị 429 khi đăng nhập.**
Giới hạn theo IP ở `deploy/nginx/default.conf`: xin mã OTP và nhập mã mỗi loại 5 lần/phút, đăng nhập mật khẩu 10 lần/phút. Chờ một phút. Nếu mọi người cùng bị chặn: log nginx (`logs nginx`) phải ghi IP thật của người dùng; nếu chỉ thấy IP `172.30.0.x` thì `real_ip_header` không còn hoạt động.

**Ổ đĩa đầy.**
`df -h`, `docker system df`. Dọn image cũ sau khi cập nhật: `docker image prune -f`. Bản sao lưu cục bộ chỉ giữ 7.

## 7. Đo tải (k6)

Kết quả: [đợt đăng ký](k6/BAO-CAO-DANG-KY.md), [ngày nhận phòng](k6/BAO-CAO-NHAN-PHONG.md), [nhập 5.000 sinh viên](k6/BAO-CAO-NHAP-SINH-VIEN.md). Đo **từ máy đo** (máy dev), không chạy trên VPS. Cả ba script đều sao lưu ở đầu và **phục hồi bản đó** ở cuối, rồi so số dòng trước và sau. Ai thao tác trên demo trong lúc đo sẽ mất phần đó, nên không đo khi đang có người dùng. **Không sửa `.env` trên VPS trong lúc đo**: script trả lại bản chép lúc bắt đầu. Cần còn ít nhất 3 GB trên đĩa VPS. Script từ chối chạy khi demo còn dữ liệu của lần đo hỏng trước: phục hồi bản sao lưu của lần đó rồi chạy lại. Giờ demo sau khi đo trở về lúc sao lưu.

Chuẩn bị trên máy đo (một lần): cài k6 (`winget install GrafanaLabs.k6`), có Git Bash, `openssl`, và khóa SSH `~/.ssh/campusstay_vps` vào user `deploy`. Trước mỗi lần đo, kiểm máy đo **không dùng mạng phát từ điện thoại** (địa chỉ `172.20.10.x` là điểm phát iPhone); nên dùng mạng dây.

### Đo tải đợt đăng ký

```bash
K6="/c/Program Files/k6/k6.exe" bash loadtest/run.sh             # bậc 100 300 600 1000
K6="/c/Program Files/k6/k6.exe" bash loadtest/run.sh 100         # chỉ một bậc (đo thử)
```

`run.sh` lần lượt:
1. `deploy/backup.sh` trên VPS.
2. Chép `.env` thành `.env.before-loadtest`, thay `SEPAY_WEBHOOK_KEY` bằng khóa ngẫu nhiên, khởi động lại backend. Khóa thật không rời VPS. Giao dịch SePay thật đến trong lúc đo bị 401 và SePay tự gửi lại sau.
3. Với lượt khởi động 50 VU và từng bậc: nạp lại `loadtest/seed.sql` (kỳ `LOADTEST`, 500 giường, 3.000 sinh viên `LT…@loadtest.invalid`); ký token trên VPS bằng `loadtest/mint-tokens.py` qua stdin của ssh, token đi thẳng về `loadtest/out/tokens.json` trên máy đo; chạy k6; chạy `loadtest/verify.sql`; trích thời gian xử lý từ log nginx (định dạng `timed` trong `deploy/nginx/default.conf`).
4. Xong: trả `.env` gốc, phục hồi bản sao lưu ở bước 1 (`deploy/restore.sh`), xóa file token.

Kết quả nằm ở `loadtest/out/<thời điểm>/` (không commit).

Yêu cầu không mở được kết nối tới Cloudflare thì chỉ được đếm, quá 1% yêu cầu hỏng mới dừng. Mọi lỗi khác, kể cả kết nối bị ngắt giữa chừng, dừng ngay.

**Nếu dừng giữa chừng** (hậu kiểm có vi phạm, có 5xx, k6 không đạt ngưỡng): script vẫn trả khóa thật nhưng **giữ dữ liệu kiểm thử** để điều tra và in ra lệnh phục hồi. Điều tra xong thì chạy lệnh đó: `deploy/restore.sh <bản>`.

**Nếu máy đo mất kết nối giữa chừng** (script không kịp dọn): trên VPS phải trả khóa thật bằng tay.

```bash
cd /opt/campusstay
[ ! -e .env.before-loadtest ] || mv .env.before-loadtest .env
docker compose --env-file .env -f docker-compose.prod.yml up -d backend
pkill -u "$(id -u)" -f '[d]ocker stats --no-stream --format'   # vòng thu số liệu còn sót
deploy/restore.sh <bản>   # tên bản nằm trong loadtest/out/…/backup.log trên máy đo
```

Khi còn `.env.before-loadtest`, `run.sh` từ chối chạy để không ghi đè bản gốc. Mỗi lần chạy tạo một bản sao lưu, mà `backup.sh` chỉ giữ 7 bản cục bộ (R2 vẫn giữ đủ).

### Đo tải ngày nhận phòng

```bash
K6="/c/Program Files/k6/k6.exe" bash loadtest/run-checkin.sh             # bậc 50 100 200 300, khoảng 20 phút
K6="/c/Program Files/k6/k6.exe" bash loadtest/run-checkin.sh 50          # chỉ một bậc (đo thử), khoảng 5 phút
```

Mỗi sinh viên ảo gọi đúng các API app gọi: nhận phòng, xem mã cửa, gửi 2 ảnh, nộp biên bản. Khác lần đo đăng ký:
- Không đổi khóa nào trong `.env`.
- Bộ mặc định ghi khoảng 700 MB ảnh lên VPS, mất đi khi phục hồi. Kiểm tra `df -h /` trước.

**Nếu dừng giữa chừng**, dữ liệu kiểm thử được giữ lại để điều tra và script in ra lệnh phục hồi. Nếu máy đo mất kết nối, xem tên bản trong `loadtest/out/checkin-…/backup.log`, rồi trên VPS chạy `deploy/restore.sh <bản>` và lệnh `pkill` ở trên.

### Đo nhập 5.000 sinh viên

```bash
bash loadtest/run-import.sh             # năm lượt nhập, khoảng 2 phút
```

Gọi đúng API của màn Nhập danh sách bằng token của một quản lý ảo, file sinh tự động, email dạng `nhap…@loadtest.invalid`. Lượt quá 30 giây được ghi "Không đạt" và đo tiếp. **Nếu dừng vì 504**, backend có thể vẫn đang lưu: chờ nó xong rồi mới chạy lệnh phục hồi mà script in ra.

Kiểm chính các script (không đụng VPS): `bash loadtest/test/script-test.sh`.

## 8. Phát hành app Android

App ở thư mục `mobile/`, mã ứng dụng `bid.campusstay.app` (không bao giờ đổi). Build trên máy dev, chép file cài lên VPS, người dùng tải tại `https://campusstay.bid/app/campusstay.apk`. File cài và khóa ký không nằm trong git, image hay CI.

### 8.1 Khóa ký (một lần)

Người giữ khóa tự chạy và tự đặt mật khẩu (`keytool` nằm trong thư mục `bin` của JDK):

```powershell
keytool -genkeypair -v -keystore $HOME\campusstay-release.jks -alias campusstay -keyalg RSA -keysize 2048 -validity 10000
```

**Cất ngay một bản sao** của file `.jks` và mật khẩu ở nơi khác máy này. Mất khóa thì không phát hành được bản cập nhật: mọi người phải gỡ app ra cài lại. Lộ khóa thì người khác làm được bản giả cài đè lên app thật. Không gửi khóa hay mật khẩu qua chat/email.

Tạo `mobile/android/key.properties` (git đã bỏ qua file này). Đường dẫn dùng dấu `/`, kể cả trên Windows:

```properties
storeFile=C:/Users/<tên>/campusstay-release.jks
storePassword=<mật khẩu>
keyAlias=campusstay
keyPassword=<mật khẩu>
```

Thiếu file này thì lệnh build release dừng với câu "Thiếu android/key.properties". Cố ý như vậy: bản lỡ ký bằng khóa khác sẽ không cập nhật được nữa.

### 8.2 Build và đưa lên VPS

1. Tăng số sau dấu `+` ở dòng `version:` trong `mobile/pubspec.yaml` (ví dụ `1.1.1+3`) rồi commit. Android không cài đè bản có số bằng hoặc nhỏ hơn bản đang có.
2. Build. Không truyền `API_BASE`: mặc định là `https://campusstay.bid`.

   ```bash
   cd mobile
   flutter build apk --release
   ```
3. Kiểm chữ ký. Dòng SHA-256 phải giống lần phát hành trước (`apksigner` ở `<Android SDK>/build-tools/<bản>/`):

   ```bash
   apksigner verify --print-certs build/app/outputs/flutter-apk/app-release.apk
   ```
4. Chép lên VPS. Chép sang tên tạm rồi mới đổi tên, để không ai tải phải file đang chép dở:

   ```bash
   scp -i ~/.ssh/campusstay_vps build/app/outputs/flutter-apk/app-release.apk deploy@<IP>:/opt/campusstay/deploy/app/campusstay.apk.new
   ssh -i ~/.ssh/campusstay_vps deploy@<IP> 'cd /opt/campusstay/deploy/app && mv campusstay.apk.new campusstay.apk'
   ```
5. Kiểm: `curl -I https://campusstay.bid/app/campusstay.apk` phải ra `200`, `Content-Type: application/vnd.android.package-archive`, `Cache-Control: no-store`, và không có `cf-cache-status: HIT`.

Lần đầu có mục này, VPS phải `git pull` và `docker compose -f docker-compose.prod.yml up -d --build` trước (mục 2), để backend cấp phiên 30 ngày cho app và nginx có thư mục `deploy/app`.

App không tự cập nhật và không gỡ được từ xa: có bản mới thì báo người dùng tải lại từ cùng đường dẫn.

**Riêng bản 1.1.0+2** (sinh viên tự nhận phòng, trả phòng, xem bảng kê và theo dõi tiền hoàn):

1. Deploy backend trước (mục 2), rồi mới đưa file cài lên. App mới gọi API mà backend cũ chưa có.
2. **Nhập mã cửa cho mọi phòng đang dùng** trước khi báo sinh viên: web → **Phòng** → dòng của phòng → **Mã cửa**. Phòng chưa có mã thì sinh viên nhận phòng xong không xem được mã, phải hỏi ban quản lý.
3. Cài đè lên bản cũ, không gỡ: vẫn giữ đăng nhập. Bản 1.0.0 vẫn chạy được với backend mới, chỉ thiếu phần tự phục vụ.

**Riêng bản 1.3.0+5** (giao diện mới, điểm uy tín, bỏ tiền cọc):

1. Thử xong [danh sách thử trên máy thật](demo/thu-app-1.3.0.md) rồi mới đưa file cài lên.
2. Deploy backend phiên bản 3 trước. Backend cũ chưa có `/api/v1/me/credit`, app sẽ báo "Không tải được điểm uy tín."
3. Giữ lại file 1.2.1 ở `~/apk-cu` trên VPS. Android không cho cài đè bản cũ hơn: muốn quay lại 1.2.1 thì phải gỡ app trước.

### 8.3 Cài trên điện thoại

- In mã QR của địa chỉ `https://campusstay.bid/app/campusstay.apk` (Chrome trên máy tính có sẵn mục "Tạo mã QR"; quét thử trước khi in).
- Quét, tải về, mở file. Android cảnh báo vì file không đến từ Google Play: cho phép trình duyệt "Cài ứng dụng không rõ nguồn gốc" rồi cài. Cần Android 7.0 trở lên.
- Từ bản 1.1.0, lần đầu chụp ảnh biên bản app xin quyền **máy ảnh**: chọn cho phép. Lỡ từ chối thì mở Cài đặt của điện thoại → Ứng dụng → CampusStay → Quyền → Máy ảnh. App không dùng ảnh có sẵn trong máy, không ghi âm. Điện thoại không có máy ảnh thì ra quầy làm thủ tục.
- Sinh viên dữ liệu mẫu có email giả nên không nhận được mã. Muốn thử thì vào **Sinh viên** → mở một sinh viên → sửa email thành hộp thư thật.
- Mất điện thoại: phiên của app sống 30 ngày. Quản lý đổi trạng thái học tập của sinh viên sang "Thôi học" thì tài khoản khóa và phiên đó bị từ chối ngay. Giới hạn: mở khóa lại trong vòng 30 ngày thì phiên trên máy bị mất cũng dùng lại được, vì hệ thống chưa thu hồi được từng phiên.

### 8.4 Thông báo đẩy (Firebase)

App nhận thông báo đẩy qua Firebase Cloud Messaging, miễn phí. Không cấu hình thì chuông trong app và email vẫn chạy.

1. Firebase Console → tạo dự án (tắt Google Analytics) → thêm app Android, package `bid.campusstay.app`. Không cần SHA-1. Tải `google-services.json` vào `mobile/android/app/`: file này định danh app, không bí mật, nằm trong git.
2. **Project settings → Service accounts → Generate new private key.** File tải về là **khóa bí mật**: ai có nó thì gửi được thông báo tới mọi sinh viên. Không gửi qua chat, không chép vào thư mục mã nguồn.
3. Đưa thẳng vào `.env` trên VPS, từ PowerShell trên máy có file khóa. Lệnh không in khóa ra màn hình và chạy lại được khi đổi khóa:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("<đường dẫn file khóa .json>")) | ssh -i $env:USERPROFILE\.ssh\campusstay_vps deploy@<IP> 'cd /opt/campusstay && k=$(tr -cd ''A-Za-z0-9+/='') && test ${#k} -gt 1000 && sed -i /^FIREBASE_KEY=/d .env && printf ''\nFIREBASE_KEY=%s\n'' $k >> .env && chmod 600 .env && echo xong'
   ```
4. `docker compose -f docker-compose.prod.yml up -d`, rồi xem log backend. Có dòng `FIREBASE_KEY is empty` là chưa đặt; `FIREBASE_KEY is not a service account file` là dán sai.
5. Xóa file khóa trên máy, hoặc cất vào trình quản lý mật khẩu.

Không nhận được thông báo thì xem theo thứ tự: quyền thông báo của app trong Cài đặt điện thoại → log backend có `FCM refused` hay `Could not push` → mở lại app một lần để máy đăng ký lại (cần sau mỗi lần đặt lại hoặc phục hồi database).

## 9. AI giải thích ghép phòng

Ở màn xếp phòng, quản lý bấm **Giải thích bằng AI** để biết vì sao những người trong một phòng hợp nhau. Backend hỏi Claude của Anthropic. Dữ liệu gửi đi chỉ có câu hỏi khảo sát, câu trả lời và điểm của "Bạn 1", "Bạn 2"…, không có tên, MSSV, email, khóa, ngành hay số phòng. Không cấu hình khóa thì phần này tắt, xếp phòng vẫn chạy như cũ.

Trang **Dự báo kỳ tới** dùng chung khóa và model này cho nút **Nhận xét bằng AI**. Dữ liệu gửi đi chỉ có số tổng hợp theo kỳ và theo loại phòng. Log ghi `AI comment` thay cho `AI explanation`; bảng mã lỗi ở cuối mục dùng cho cả hai.

Việc của BA, làm một lần:

1. Mở [Claude Console](https://platform.claude.com/), tạo tài khoản và nạp tiền ở phần thanh toán. Mỗi phòng tốn khoảng 0,02 USD với model mặc định `claude-opus-5-5` (đo ngày 19/12/2026).
2. Đặt hạn mức chi tiêu tháng ở trang [Spend limits](https://platform.claude.com/spending/spend-limits): **Set limit** (hoặc **Adjust limit**) cạnh **Monthly spend limit**. Chạm hạn mức thì Claude từ chối, màn chỉ báo chưa có giải thích.
3. Tạo khóa ở trang [API keys](https://platform.claude.com/keys/api-keys): **Create key**. Nếu chọn ngày hết hạn thì chọn sau buổi bảo vệ, vì không sửa lại được. Console chỉ hiện khóa **một lần**. Không gửi khóa qua chat hay email.
4. Trên VPS, mở `.env` và tự dán khóa vào dòng `ANTHROPIC_API_KEY=` (chưa có dòng này thì thêm vào cuối file):

   ```bash
   cd /opt/campusstay
   nano .env          # Ctrl+O, Enter để lưu; Ctrl+X để thoát
   docker compose -f docker-compose.prod.yml up -d
   docker compose -f docker-compose.prod.yml logs backend | grep -i "AI explanation"
   ```

   Có dòng `ANTHROPIC_API_KEY is empty` là chưa đặt khóa. Không có dòng nào là khóa đã được đọc. Backend chỉ đọc `.env` lúc khởi động, nên sửa `.env` xong phải chạy lại lệnh `up -d` ở trên.
5. Đăng nhập bằng quản lý, mở một phòng trong bản xem trước, bấm **Giải thích bằng AI**. Xem lại log: mỗi lần gọi có một dòng ghi model, số token và thời gian, không ghi khóa hay nội dung.

Không có giải thích thì xem dòng `No AI explanation` trong log:

| Log ghi | Nghĩa |
|---|---|
| `HTTP 401` | Khóa sai, hết hạn hoặc đã xóa |
| `HTTP 400` | Thường là hết tiền, chạm hạn mức tự đặt, hoặc `AI_MODEL` không đúng |
| `HTTP 429` | Gọi quá nhanh hoặc chạm hạn mức của tài khoản |
| `AnthropicIoException` | Quá 20 giây hoặc mất mạng: bấm **Thử lại** |
| `unusable answer`, `stopped with` | Claude trả lời không dùng được: bấm **Thử lại** |

**Đổi model:** đặt `AI_MODEL` trong `.env`, rồi `up -d`. Để trống là `claude-opus-5-5`. Khi đo AI-01 trên 10 phòng ngày 19/12/2026, chỉ Opus 5.5 đạt 10/10 lời không nói ngược câu trả lời khảo sát; `claude-sonnet-5-5` được 8/10, `claude-haiku-5-5` được 4–8/10, nên không dùng hai model này cho buổi bảo vệ. Đổi model thì các lời đã lưu không dùng lại, phải bấm sẵn lại từ đầu.
