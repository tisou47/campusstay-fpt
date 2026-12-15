# shellcheck shell=bash
# Phần chung của run.sh, run-checkin.sh, run-import.sh (lát 33). Không chạy trực tiếp: script đặt OUT rồi source file này.
VPS=${VPS:-deploy@103.178.233.76}
SSH_KEY=${SSH_KEY:-$HOME/.ssh/campusstay_vps}
BASE_URL=${BASE_URL:-https://campusstay.bid}
K6=${K6:-k6}
ROOT=$(pwd -W 2>/dev/null || pwd) # k6.exe trên Windows cần đường dẫn D:/...
COMPOSE='docker compose --env-file .env -f docker-compose.prod.yml'
PSQL="$COMPOSE exec -T postgres psql -U \$(grep -E '^DB_USER=' .env | tail -1 | cut -d= -f2-) -d campusstay_fpt -qAt"
# Mất mạng thì lệnh hỏng sau khoảng một phút thay vì treo.
SSH_OPTS=(-i "$SSH_KEY" -o BatchMode=yes -o ConnectTimeout=15 -o ServerAliveInterval=15)
RESTORE_LOG=/tmp/campusstay-restore-loadtest.log # trên VPS
backup="" stats_pid="" ok=false
mkdir -p "$OUT"

vps() { ssh "${SSH_OPTS[@]}" "$VPS" "cd /opt/campusstay && $1"; }
# Không bao giờ hỏng: cửa sổ đã đóng thì phần dọn dẹp vẫn phải chạy tiếp.
log() { echo "[$(date +%T)] $*" | tee -a "$OUT/run.log" || true; }

# Trạng thái demo để so trước và sau. Dòng "info:" chỉ để đọc: phục hồi đưa giờ demo về lúc tạo bản sao lưu, nên
# offset_seconds sau khi đo nhỏ hơn trước đúng bằng thời gian đã trôi.
demo_state() {
  vps "$PSQL" <<'SQL'
SELECT 'students', count(*)::text FROM students
UNION ALL SELECT 'users', count(*)::text FROM users
UNION ALL SELECT 'room_applications', count(*)::text FROM room_applications
UNION ALL SELECT 'bookings', count(*)::text FROM bookings
UNION ALL SELECT 'invoices', count(*)::text FROM invoices
UNION ALL SELECT 'payment_transactions', count(*)::text FROM payment_transactions
UNION ALL SELECT 'uploaded_files', count(*)::text FROM uploaded_files
UNION ALL SELECT 'info: giờ demo', to_char((now() + offset_seconds * interval '1 second') AT TIME ZONE 'Asia/Ho_Chi_Minh',
    'YYYY-MM-DD HH24:MI:SS') FROM demo_clock WHERE id = 1
UNION ALL SELECT 'info: offset_seconds', offset_seconds::text FROM demo_clock WHERE id = 1;
SQL
}

backup_demo() {
  local free leftover
  free=$(vps "df -Pk . | awk 'NR == 2 {print \$4}'")
  [ "$free" -ge 3145728 ] || { log "VPS chỉ còn $((free / 1024)) MB, cần ít nhất 3 GB. Chưa đổi gì."; exit 1; }
  leftover=$(vps "$PSQL" <<'SQL'
SELECT count(*) FROM users WHERE email LIKE '%@loadtest.invalid';
SQL
)
  [ "$leftover" = 0 ] || { log "Demo còn $leftover tài khoản của lần đo trước. Phục hồi bản sao lưu của lần đó (tên bản trong loadtest/out/…/backup.log) rồi chạy lại. Chưa đổi gì."; exit 1; }
  demo_state > "$OUT/truoc.txt"
  log "1. Sao lưu"
  vps "deploy/backup.sh" > "$OUT/backup.log" 2>&1
  backup=$(sed -nE 's/.*Bản: ([0-9]{8}-[0-9]{4}).*/\1/p' "$OUT/backup.log")
  [ -n "$backup" ] || { log "Không đọc được tên bản sao lưu"; exit 1; }
}

# Gọi trong trap EXIT. ok=true thì phục hồi bản sao lưu; lỗi thì GIỮ dữ liệu để điều tra.
restore_demo() {
  local old
  [ -n "$backup" ] || return 0
  if [ "$ok" != true ]; then
    log "LỖI: GIỮ dữ liệu kiểm thử trên demo để điều tra. Xong thì chạy trên VPS: deploy/restore.sh $backup"
    return 0
  fi
  log "Phục hồi bản $backup"
  # Ghi ra file trên VPS: mất SSH giữa chừng thì restore.sh vẫn chạy hết, không chết khi đang dừng web.
  vps "deploy/restore.sh $backup --force > $RESTORE_LOG 2>&1 < /dev/null; rc=\$?; cat $RESTORE_LOG; exit \$rc" > "$OUT/restore.log" 2>&1 || {
    log "KHÔNG xác nhận được phục hồi, web có thể đang dừng. Xem $RESTORE_LOG trên VPS: không còn chạy mà chưa có dòng 'Xong phục hồi' thì chạy deploy/restore.sh $backup"; exit 1; }
  # Bản vừa bị thay chỉ có thêm dữ liệu kiểm thử.
  old=$(grep -oE 'campusstay_fpt_truoc_[0-9]{14}' "$OUT/restore.log" | head -1)
  vps "$COMPOSE exec -T postgres dropdb -U \$(grep -E '^DB_USER=' .env | tail -1 | cut -d= -f2-) $old"
  demo_state > "$OUT/sau.txt"
  if ! diff <(grep -v '^info' "$OUT/truoc.txt") <(grep -v '^info' "$OUT/sau.txt") >> "$OUT/run.log"; then
    log "Số dòng sau phục hồi KHÁC trước khi đo, so $OUT/truoc.txt với $OUT/sau.txt"; exit 1
  fi
  log "Đã phục hồi và xóa $old, số dòng như trước khi đo"
}

# CPU/RAM từng container và số kết nối Postgres, mỗi 2 giây, cho tới stop_stats.
# ssh chạy trực tiếp (không qua hàm vps) để $! là chính tiến trình ssh.
start_stats() {
  ssh "${SSH_OPTS[@]}" "$VPS" "cd /opt/campusstay && while true; do date +%T; docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}'; \
       echo pg_connections \$($PSQL -c 'SELECT count(*) FROM pg_stat_activity'); sleep 2; done" < /dev/null > "$1" 2>&1 &
  stats_pid=$!
}
stop_stats() {
  [ -n "$stats_pid" ] || return 0
  kill "$stats_pid" 2>/dev/null || true
  # Vòng lặp trên VPS không tự dừng khi ssh bị ngắt. Hỏng thì giữ stats_pid để lần dọn cuối thử lại.
  if vps "pkill -u \$(id -u) -f '[d]ocker stats --no-stream --format' || true"; then stats_pid=""
  else log "Không dừng được vòng thu số liệu trên VPS (docs/TRIEN-KHAI.md mục 7)"; fi
}

# fetch_nginx <từ lúc> <file>: chỉ dòng access log (IP rồi [giờ]); dòng error log bắt đầu bằng ngày nên bị loại.
fetch_nginx() {
  vps "$COMPOSE logs --no-log-prefix --since $1 nginx" 2>/dev/null | grep -E '^[0-9a-fA-F.:]+ \[[^]]+\] "' > "$2" || true
}

# pct <file> <regex> <cột> <tên>: p50/p95/p99 theo log_format "timed" (deploy/nginx/default.conf).
# Cột 7 ($request_time) tính từ lúc nginx nhận yêu cầu; cột 8 ($upstream_response_time) chỉ là phần của backend, nên
# không gồm thời gian gửi ảnh hay file.
pct() {
  { grep -E "$2" "$1" || true; } | awk -v c="$3" '{print $c}' | sort -n | awk -v name="$4" '
    { v[NR] = $1 }
    function p(q, i) { i = int(NR * q); return v[i + (NR * q > i)] * 1000 }
    END { if (NR == 0) { print name ": không có dòng"; exit }
          printf "%-22s n=%-5d p50=%.0f ms p95=%.0f ms p99=%.0f ms max=%.0f ms\n", name, NR, p(0.5), p(0.95), p(0.99), v[NR] * 1000 }'
}
