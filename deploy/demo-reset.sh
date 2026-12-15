#!/usr/bin/env bash
# Đặt lại demo trên VPS: xóa volume database và ảnh, khởi động lại stack (profile demo nạp lại dữ liệu mẫu).
# Giữ nguyên .env và các lời giải thích của AI (lát 32). Dùng: deploy/demo-reset.sh [--force]   (--force: không hỏi xác nhận)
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
AI_FILE=${AI_FILE:-deploy/ai-explanations.sql}
AI_LOAD_TRIES=${AI_LOAD_TRIES:-60}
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

# Lát 32: giữ lời giải thích của AI đã bấm sẵn. Hỏng ở phần này chỉ cảnh báo, không chặn việc đặt lại.
db_user=$(env_val DB_USER | tr -d "\"' ") # bỏ nháy như compose
if compose exec -T postgres pg_dump -U "$db_user" -d campusstay_fpt --data-only --inserts --on-conflict-do-nothing \
    --table=ai_explanations < /dev/null > "$AI_FILE.part"; then
  if grep -q "^INSERT INTO" "$AI_FILE.part"; then # bảng trống thì giữ file của lần trước
    # Lần trước nạp hỏng thì lời cũ chỉ còn trong file: gộp vào, không ghi đè.
    if [ -s "$AI_FILE" ]; then grep "^INSERT INTO" "$AI_FILE" | grep -vxFf "$AI_FILE.part" >> "$AI_FILE.part" || true; fi
    mv -f "$AI_FILE.part" "$AI_FILE" || echo "CẢNH BÁO: không ghi được $AI_FILE, lời giải thích mới của AI sẽ mất."
  fi
else
  echo "CẢNH BÁO: không xuất được lời giải thích của AI; lời chưa có trong $AI_FILE sẽ mất. Chỉ bỏ qua được nếu đây là lần đặt lại đầu tiên sau khi nâng cấp."
fi
rm -f "$AI_FILE.part" || true

stopped=true # trước down: down lỗi giữa chừng thì vẫn bật lại
compose down -v
compose up -d
stopped=false

if [ -s "$AI_FILE" ]; then
  echo "Nạp lại lời giải thích của AI..."
  tries=0
  # Backend tạo bảng lúc khởi động, nên thử tới khi bảng có. Nạp hai lần cũng không trùng dòng.
  until error=$(compose exec -T postgres psql -q -v ON_ERROR_STOP=1 -U "$db_user" -d campusstay_fpt < "$AI_FILE" 2>&1 > /dev/null); do
    tries=$((tries + 1))
    if [ "$tries" -ge "$AI_LOAD_TRIES" ]; then
      printf '%s\n' "$error"
      echo "CẢNH BÁO: chưa nạp lại được lời giải thích của AI; nạp tay file $AI_FILE (docs/TRIEN-KHAI.md mục 4)."
      break
    fi
    sleep 2
  done
fi

cat <<'MSG'

Đã đặt lại demo (giờ demo bắt đầu 03/11/2026 08:00). Backend cần khoảng 30 giây để nạp dữ liệu mẫu.
Đăng nhập nhân viên bằng ADMIN_EMAIL; mật khẩu xem trên VPS: grep ADMIN_PASSWORD /opt/campusstay/.env
Kịch bản: docs/demo/kich-ban-demo.md
MSG
