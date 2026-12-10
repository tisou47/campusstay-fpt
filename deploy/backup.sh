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

# Ghi ra file tạm rồi đổi tên: bản dở dang (lỗi giữa chừng) không bao giờ mang tên một bản hợp lệ.
compose exec -T postgres pg_dump -Fc -U "$db_user" campusstay_fpt > "$BACKUP_DIR/$ts.db.dump.part"
mv "$BACKUP_DIR/$ts.db.dump.part" "$BACKUP_DIR/$ts.db.dump"
compose exec -T backend tar czf - -C /data/uploads . > "$BACKUP_DIR/$ts.uploads.tar.gz.part"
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
