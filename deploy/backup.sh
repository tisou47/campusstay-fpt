#!/usr/bin/env bash
# Sao lưu CampusStay trên VPS: database (pg_dump -Fc) + thư mục ảnh, giữ 7 bản cục bộ, đẩy lên R2 bằng rclone.
# Dùng: deploy/backup.sh   (cron 02:00, xem docs/TRIEN-KHAI.md)
# Biến tùy chọn: BACKUP_DIR (mặc định /opt/campusstay/backups), ENV_FILE (mặc định .env), COMPOSE_PROJECT_NAME.
set -euo pipefail
umask 077  # bản sao lưu chứa toàn bộ dữ liệu: chỉ chủ file đọc được
cd "$(dirname "$0")/.."

ENV_FILE=${ENV_FILE:-.env}
BACKUP_DIR=${BACKUP_DIR:-/opt/campusstay/backups}
env_val() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
compose() { docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml "$@"; }

db_user=$(env_val DB_USER)
r2_remote=$(env_val R2_REMOTE)
ts=$(date +%Y%m%d-%H%M)
mkdir -p "$BACKUP_DIR"

# H2: lỗi thì email 30 dòng cuối cho ADMIN_EMAIL qua SMTP trong .env. Gửi lỗi chỉ ghi stderr, giữ mã thoát gốc.
run_log="$BACKUP_DIR/.last-run.log"
exec > >(tee "$run_log") 2>&1
mail_failure() {
  local to host port from cfg auth=() subject
  to=$(env_val ADMIN_EMAIL); host=$(env_val MAIL_HOST); port=$(env_val MAIL_PORT); from=$(env_val MAIL_FROM)
  if [ -z "$to" ] || [ -z "$host" ] || [ -z "$from" ]; then
    echo "Không gửi được email báo lỗi: thiếu ADMIN_EMAIL, MAIL_HOST hoặc MAIL_FROM trong $ENV_FILE" >&2; return 0
  fi
  sleep 1 # tee ghi log không đồng bộ: chờ các dòng lỗi cuối vào file
  cfg=$(mktemp)
  if [ "$(env_val MAIL_SMTP_AUTH)" = true ]; then
    printf 'user = "%s:%s"\n' "$(env_val MAIL_USERNAME)" "$(env_val MAIL_PASSWORD)" > "$cfg" # mật khẩu không lên dòng lệnh
    auth=(--config "$cfg")
  fi
  [ "$(env_val MAIL_STARTTLS)" = true ] && auth+=(--ssl-reqd)
  subject="=?UTF-8?B?$(printf 'CampusStay: sao lưu lỗi %s' "$ts" | base64 | tr -d '\n')?="
  { printf 'Date: %s\r\nFrom: %s\r\nTo: %s\r\nSubject: %s\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n' "$(date -R)" "$from" "$to" "$subject"
    tail -n 30 "$run_log"; } \
    | curl --silent --show-error --max-time 60 --url "smtp://$host:${port:-25}" "${auth[@]}" --mail-from "$from" --mail-rcpt "$to" --upload-file - \
    || echo "Không gửi được email báo lỗi sao lưu" >&2
  rm -f "$cfg"
}
on_exit() {
  local code=$?
  rm -f "$BACKUP_DIR/$ts".*.part # H4: không để lại bản dở dang
  if [ "$code" != 0 ]; then
    echo "Sao lưu lỗi (mã $code)." >&2
    mail_failure
  fi
  exit "$code"
}
trap on_exit EXIT

# Ghi ra file tạm rồi đổi tên: bản dở dang (lỗi giữa chừng) không bao giờ mang tên một bản hợp lệ.
compose exec -T postgres pg_dump -Fc -U "$db_user" campusstay_fpt > "$BACKUP_DIR/$ts.db.dump.part"
mv "$BACKUP_DIR/$ts.db.dump.part" "$BACKUP_DIR/$ts.db.dump"
rc=0
compose exec -T backend tar czf - -C /data/uploads . > "$BACKUP_DIR/$ts.uploads.tar.gz.part" || rc=$?
# tar thoát 1 khi có file đổi trong lúc nén (ảnh mới tải lên): bản vẫn dùng được. Nhưng docker compose exec tự lỗi
# (backend không chạy) cũng thoát 1, nên chỉ chấp nhận khi file nén đọc được. Mã khác là lỗi thật.
if [ "$rc" = 1 ] && [ -s "$BACKUP_DIR/$ts.uploads.tar.gz.part" ] && gzip -t "$BACKUP_DIR/$ts.uploads.tar.gz.part" 2>/dev/null; then
  echo "CẢNH BÁO: có ảnh thay đổi trong lúc nén, bản ảnh có thể thiếu ảnh mới nhất." >&2
elif [ "$rc" != 0 ]; then
  exit "$rc"
fi
mv "$BACKUP_DIR/$ts.uploads.tar.gz.part" "$BACKUP_DIR/$ts.uploads.tar.gz"

# Giữ 7 bản mới nhất mỗi loại.
for kind in db.dump uploads.tar.gz; do
  ls -1t "$BACKUP_DIR"/*."$kind" | tail -n +8 | xargs -r rm --
done
echo "Đã lưu cục bộ: $BACKUP_DIR/$ts.{db.dump,uploads.tar.gz} ($(du -ch "$BACKUP_DIR/$ts".* | tail -1 | cut -f1))"

if [ -z "$r2_remote" ]; then
  echo "LỖI: R2_REMOTE trống trong $ENV_FILE, bản sao lưu chỉ nằm trên VPS." >&2
  exit 1
fi
rclone copy "$BACKUP_DIR/$ts.db.dump" "$r2_remote"
rclone copy "$BACKUP_DIR/$ts.uploads.tar.gz" "$r2_remote"
echo "Đã đẩy lên $r2_remote. Bản: $ts. Thời gian: ${SECONDS}s"
