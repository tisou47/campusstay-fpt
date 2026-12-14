#!/usr/bin/env bash
# Phục hồi CampusStay từ một bản sao lưu: nạp bản dump vào database mới, chép lại ảnh, bật backend.
# Database đang có được đổi tên và giữ lại; nạp lỗi thì tự trả lại như cũ.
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
[[ "$ts" =~ ^[0-9]{8}-[0-9]{4}$ ]] || { echo "Dùng: deploy/restore.sh <bản dạng YYYYMMDD-HHMM> [--force]" >&2; exit 2; }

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
gzip -t "$uploads" || { echo "LỖI: file ảnh $uploads hỏng. Không thay đổi gì." >&2; exit 1; }

if [ "$force" != true ]; then
  echo "CẢNH BÁO: lệnh này THAY database và ảnh hiện tại bằng bản $ts (database cũ được giữ lại dưới tên khác)."
  read -r -p "Gõ 'khoiphuc' để tiếp tục: " answer
  [ "$answer" = "khoiphuc" ] || { echo "Đã hủy, không thay đổi gì."; exit 1; }
fi

SECONDS=0
old_db="campusstay_fpt_truoc_$(date +%Y%m%d%H%M%S)"
psql_admin() { compose exec -T postgres psql -U "$db_user" -d postgres -v ON_ERROR_STOP=1 -qc "$1"; }
rollback() {
  echo "LỖI: nạp bản $ts thất bại. Trả lại database cũ, dữ liệu không đổi." >&2
  psql_admin "DROP DATABASE IF EXISTS campusstay_fpt" || true
  if [ -n "$old_db" ]; then
    psql_admin "ALTER DATABASE $old_db RENAME TO campusstay_fpt" || echo "Không tự trả lại được: database cũ nằm ở $old_db." >&2
    compose start backend || true
  else
    echo "Không có database cũ để trả lại; backend đang dừng. Thử bản sao lưu khác." >&2
  fi
  exit 1
}

compose stop backend
if [ -n "$(compose exec -T postgres psql -U "$db_user" -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = 'campusstay_fpt'")" ]; then
  psql_admin "ALTER DATABASE campusstay_fpt RENAME TO $old_db"
else
  old_db=""  # database đã mất (ví dụ VPS mới): không có gì để giữ
fi
psql_admin "CREATE DATABASE campusstay_fpt" || rollback
compose exec -T postgres pg_restore -U "$db_user" -d campusstay_fpt --no-owner --exit-on-error --single-transaction < "$dump" || rollback
# T2: giờ demo đúng như lúc tạo bản (bản dump ghi sẵn giờ tạo). Máy thật không có độ lệch nên không đổi gì.
dump_at=$(compose exec -T -e TZ=UTC postgres pg_restore -l < "$dump" | sed -n 's/^;[[:space:]]*Archive created at //p' || true)
if [ -n "$dump_at" ]; then
  { echo "SET campusstay.dump_at = '$dump_at';"; cat deploy/giu-gio-demo.sql; } \
    | compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U "$db_user" -d campusstay_fpt || rollback
else
  echo "Không đọc được giờ tạo bản $ts: giờ demo giữ như trong bản (có thể đã trôi theo giờ thật)."
fi
compose run --rm --no-deps -T --entrypoint sh backend \
  -c 'find /data/uploads -mindepth 1 -delete && tar xzf - -C /data/uploads' < "$uploads"
compose start backend

echo "Số dòng sau phục hồi:"
for table in users students bookings invoices payment_transactions; do
  printf '  %-22s %s\n' "$table" "$(compose exec -T postgres psql -U "$db_user" -d campusstay_fpt -tAc "SELECT count(*) FROM $table")"
done
echo "Xong phục hồi bản $ts trong ${SECONDS}s. Kiểm tra đăng nhập trên web."
if [ -n "$old_db" ]; then
  echo "Database trước khi phục hồi được giữ ở $old_db. Kiểm tra xong thì xóa:"
  echo "  docker compose -f docker-compose.prod.yml exec postgres dropdb -U $db_user $old_db"
fi
