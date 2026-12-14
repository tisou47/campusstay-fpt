#!/usr/bin/env bash
# Đặt lại demo trên VPS: xóa volume database và ảnh, khởi động lại stack (profile demo nạp lại dữ liệu mẫu).
# Giữ nguyên .env. Dùng: deploy/demo-reset.sh [--force]   (--force: không hỏi xác nhận)
set -euo pipefail
cd "$(dirname "$0")/.."

force=false
for arg in "$@"; do
  case "$arg" in
    --force|-f) force=true ;;
    *) echo "Tham số không hợp lệ: $arg (chỉ nhận --force)" >&2; exit 2 ;;
  esac
done

ENV_FILE=${ENV_FILE:-.env}
LOG_FILE=${LOG_FILE:-deploy/demo-reset.log}
env_val() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
compose() { docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml "$@"; }

# H3: chỉ chạy trên máy demo. Bản thật không bật profile demo.
case ",$(env_val SPRING_PROFILES_ACTIVE | tr -d "\"' ")," in # bỏ nháy, khoảng trắng như compose và Spring
  *,demo,*) ;;
  *) echo "Từ chối: .env không bật profile demo, đây có thể là bản thật." >&2; exit 1 ;;
esac

if [ "$force" != true ]; then
  echo "CẢNH BÁO: lệnh này XÓA TOÀN BỘ dữ liệu và ảnh trên máy chủ này (docker compose down -v)."
  read -r -p "Gõ 'xoa' để tiếp tục: " answer
  if [ "$answer" != "xoa" ]; then
    echo "Đã hủy, không xóa gì."
    exit 1
  fi
fi

# Dòng 83: output bị pipe vào lệnh đóng sớm (head) hay SSH rớt thì script vẫn chạy hết; log đủ ở $LOG_FILE.
trap '' PIPE HUP
exec > >(tee -p -a "$LOG_FILE") 2>&1
echo "== $(date '+%F %T') đặt lại demo"
stopped=false
trap 'if [ "$stopped" = true ]; then echo "Bật lại stack sau lỗi..."; compose up -d || true; fi' EXIT

stopped=true # trước down: down lỗi giữa chừng thì vẫn bật lại
compose down -v
compose up -d
stopped=false

cat <<'MSG'

Đã đặt lại demo (giờ demo bắt đầu 03/11/2026 08:00). Backend cần khoảng 30 giây để nạp dữ liệu mẫu.
Đăng nhập nhân viên bằng ADMIN_EMAIL; mật khẩu xem trên VPS: grep ADMIN_PASSWORD /opt/campusstay/.env
Kịch bản: docs/demo/kich-ban-demo.md
MSG
