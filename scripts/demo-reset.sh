#!/usr/bin/env bash
# Đặt lại demo CampusStay: xóa volume database, khởi động lại Postgres + Mailpit, in lệnh chạy backend profile demo.
# Dùng: scripts/demo-reset.sh [--force]   (--force: không hỏi xác nhận)
set -euo pipefail
cd "$(dirname "$0")/.."

force=false
for arg in "$@"; do
  case "$arg" in
    --force|-f) force=true ;;
    *) echo "Tham số không hợp lệ: $arg (chỉ nhận --force)" >&2; exit 2 ;;
  esac
done

if [ "$force" != true ]; then
  echo "CẢNH BÁO: lệnh này XÓA TOÀN BỘ dữ liệu trong database của máy này (docker compose down -v)."
  read -r -p "Gõ 'xoa' để tiếp tục: " answer
  if [ "$answer" != "xoa" ]; then
    echo "Đã hủy, không xóa gì."
    exit 1
  fi
fi

docker compose down -v
docker compose up -d postgres mailpit

echo "Chờ Postgres sẵn sàng..."
for _ in $(seq 1 60); do
  status=$(docker inspect -f '{{.State.Health.Status}}' "$(docker compose ps -q postgres)" 2>/dev/null || true)
  [ "$status" = "healthy" ] && break
  sleep 1
done
[ "${status:-}" = "healthy" ] || { echo "Postgres chưa sẵn sàng sau 60 giây, kiểm tra 'docker compose logs postgres'." >&2; exit 1; }

cat <<'MSG'

Database đã trống. Chạy backend với dữ liệu demo (giờ demo bắt đầu 03/11/2026 08:00):

  cd backend
  ./mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"

Rồi chạy frontend (cd frontend && npm run dev), mở http://localhost:5173. Kịch bản: docs/demo/kich-ban-demo.md
MSG
