#!/usr/bin/env bash
# Đưa giờ demo về một mốc mà KHÔNG xóa dữ liệu (lát 31, T2), ví dụ khi đã đặt lại demo từ hôm trước.
# Dùng: deploy/demo-mark.sh [--moc "YYYY-MM-DD HH:MM"]   (giờ Việt Nam, mặc định 2026-11-03 08:00)
# Chỉ lùi giờ, tối đa 2 ngày sau mốc, và chỉ khi chưa bấm Tua; ngoài ra dùng deploy/demo-reset.sh.
# Backend dừng trong lúc đổi giờ rồi bật lại để đọc giờ mới (~30 giây).
set -euo pipefail
cd "$(dirname "$0")/.."

moc="2026-11-03 08:00"
while [ $# -gt 0 ]; do
  case "$1" in
    --moc) [ $# -ge 2 ] || { echo "Thiếu giá trị sau --moc" >&2; exit 2; }; moc=$2; shift 2 ;;
    *) echo "Tham số không hợp lệ: $1 (chỉ nhận --moc \"YYYY-MM-DD HH:MM\")" >&2; exit 2 ;;
  esac
done
[[ "$moc" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}\ [0-9]{2}:[0-9]{2}$ ]] || { echo "Mốc phải có dạng \"YYYY-MM-DD HH:MM\", ví dụ \"2026-11-03 08:00\"" >&2; exit 2; }

ENV_FILE=${ENV_FILE:-.env}
env_val() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
compose() { docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml "$@"; }

# Như demo-reset.sh (H3): chỉ chạy trên máy demo.
case ",$(env_val SPRING_PROFILES_ACTIVE | tr -d "\"' ")," in
  *,demo,*) ;;
  *) echo "Từ chối: .env không bật profile demo, đây có thể là bản thật." >&2; exit 1 ;;
esac

# Dừng backend trước: tác vụ chạy mỗi phút với giờ cũ trong bộ nhớ, chạy xen giữa lúc đổi giờ và lúc bật lại sẽ đánh
# dấu các ngày sau mốc là đã chạy. Lỗi thì vẫn bật lại backend với giờ cũ.
compose stop backend
{ echo "SET campusstay.moc = '$moc';"; cat deploy/dat-moc-gio-demo.sql; } \
  | compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U "$(env_val DB_USER)" -d campusstay_fpt \
  || { compose start backend; exit 1; }
compose start backend
echo "Giờ demo đã về $moc. Chờ khoảng 30 giây rồi mở web kiểm thanh giờ demo."
