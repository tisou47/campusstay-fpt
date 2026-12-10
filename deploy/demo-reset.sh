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
compose() { docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml "$@"; }

if [ "$force" != true ]; then
  echo "CẢNH BÁO: lệnh này XÓA TOÀN BỘ dữ liệu và ảnh trên máy chủ này (docker compose down -v)."
  read -r -p "Gõ 'xoa' để tiếp tục: " answer
  if [ "$answer" != "xoa" ]; then
    echo "Đã hủy, không xóa gì."
    exit 1
  fi
fi

compose down -v
compose up -d

cat <<'MSG'

Đã đặt lại demo (giờ demo bắt đầu 03/11/2026 08:00). Backend cần khoảng 30 giây để nạp dữ liệu mẫu.
Đăng nhập nhân viên bằng ADMIN_EMAIL; mật khẩu xem trên VPS: grep ADMIN_PASSWORD /opt/campusstay/.env
Kịch bản: docs/demo/kich-ban-demo.md
MSG
