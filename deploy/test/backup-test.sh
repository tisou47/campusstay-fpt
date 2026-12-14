#!/usr/bin/env bash
# Kiểm deploy/backup.sh với docker và curl giả: pg_dump lỗi thì dọn file dở và gửi email. Chạy: deploy/test/backup-test.sh
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/bin" "$tmp/backups"
cat > "$tmp/bin/docker" <<'FAKE'
#!/usr/bin/env bash
case " $* " in *" pg_dump "*) echo "pg_dump: kết nối thất bại" >&2; echo "dở dang"; exit 1 ;; esac
exit 0
FAKE
cat > "$tmp/bin/curl" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$CURL_ARGS"; cat > "$CURL_BODY"
FAKE
chmod +x "$tmp/bin/docker" "$tmp/bin/curl"
cat > "$tmp/env" <<'ENV'
DB_USER=campusstay
ADMIN_EMAIL=admin@example.test
MAIL_HOST=smtp.example.test
MAIL_PORT=587
MAIL_FROM=noreply@example.test
MAIL_SMTP_AUTH=true
MAIL_STARTTLS=true
MAIL_USERNAME=u
MAIL_PASSWORD=p
R2_REMOTE=r2:x
ENV
export PATH="$tmp/bin:$PATH" CURL_ARGS="$tmp/curl-args" CURL_BODY="$tmp/curl-body"
fails=0
check() { if eval "$2"; then echo "ĐẠT: $1"; else echo "HỎNG: $1"; fails=$((fails + 1)); fi; }

ENV_FILE="$tmp/env" BACKUP_DIR="$tmp/backups" "$here/../backup.sh" > "$tmp/out" 2>&1; code=$?
check "pg_dump lỗi thì thoát khác 0" '[ "$code" != 0 ]'
check "không còn file .part" '[ -z "$(ls "$tmp/backups"/*.part 2>/dev/null)" ]'
check "gửi email tới ADMIN_EMAIL" 'grep -q -- "--mail-rcpt admin@example.test" "$CURL_ARGS"'
check "dùng STARTTLS" 'grep -q -- "--ssl-reqd" "$CURL_ARGS"'
check "mật khẩu SMTP không nằm trên dòng lệnh" '! grep -q "u:p" "$CURL_ARGS"'
check "nội dung có dòng lỗi" 'grep -q "pg_dump: kết nối thất bại" "$CURL_BODY"'

[ "$fails" = 0 ] && echo "Tất cả đạt." || { echo "$fails mục hỏng."; exit 1; }
