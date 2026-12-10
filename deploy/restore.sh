#!/usr/bin/env bash
# Phục hồi CampusStay từ một bản sao lưu: tạo lại database trống, nạp bản dump, chép lại ảnh, bật backend.
# Dùng: deploy/restore.sh <bản, ví dụ 20261211-0200> [--force]
# Thiếu file cục bộ thì tải từ R2. Biến tùy chọn như deploy/backup.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

ts=""; force=false
for arg in "$@"; do
  case "$arg" in
    --force|-f) force=true ;;
    -*) echo "Tham số không hợp lệ: $arg" >&2; exit 2 ;;
    *) ts=$arg ;;
  esac
done
[ -n "$ts" ] || { echo "Dùng: deploy/restore.sh <bản> [--force]" >&2; exit 2; }

ENV_FILE=${ENV_FILE:-.env}
BACKUP_DIR=${BACKUP_DIR:-/opt/campusstay/backups}
env_val() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
compose() { docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml "$@"; }
db_user=$(env_val DB_USER)
r2_remote=$(env_val R2_REMOTE)
dump="$BACKUP_DIR/$ts.db.dump"
uploads="$BACKUP_DIR/$ts.uploads.tar.gz"

# Kiểm đủ file TRƯỚC khi đụng database.
if [ ! -f "$dump" ] || [ ! -f "$uploads" ]; then
  if [ -n "$r2_remote" ]; then
    echo "Không có bản $ts trên VPS, tải từ $r2_remote..."
    mkdir -p "$BACKUP_DIR"
    rclone copy "$r2_remote" "$BACKUP_DIR" --include "$ts.*" || true
  fi
  [ -f "$dump" ] && [ -f "$uploads" ] || { echo "LỖI: không tìm thấy bản $ts (cần $ts.db.dump và $ts.uploads.tar.gz). Không thay đổi gì." >&2; exit 1; }
fi

if [ "$force" != true ]; then
  echo "CẢNH BÁO: lệnh này THAY TOÀN BỘ database và ảnh hiện tại bằng bản $ts."
  read -r -p "Gõ 'khoiphuc' để tiếp tục: " answer
  [ "$answer" = "khoiphuc" ] || { echo "Đã hủy, không thay đổi gì."; exit 1; }
fi

SECONDS=0
compose stop backend
compose exec -T postgres dropdb -U "$db_user" --if-exists campusstay_fpt
compose exec -T postgres createdb -U "$db_user" campusstay_fpt
compose exec -T postgres pg_restore -U "$db_user" -d campusstay_fpt --no-owner < "$dump"
compose run --rm --no-deps -T --entrypoint sh backend \
  -c 'find /data/uploads -mindepth 1 -delete && tar xzf - -C /data/uploads' < "$uploads"
compose start backend

echo "Số dòng sau phục hồi:"
for table in users students bookings invoices payment_transactions; do
  printf '  %-22s %s\n' "$table" "$(compose exec -T postgres psql -U "$db_user" -d campusstay_fpt -tAc "SELECT count(*) FROM $table")"
done
echo "Xong phục hồi bản $ts trong ${SECONDS}s. Kiểm tra đăng nhập trên web."
