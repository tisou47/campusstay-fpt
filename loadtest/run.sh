#!/usr/bin/env bash
# Một lần đo tải đợt đăng ký (lát 12, đặc tả §4.5). Chạy trên MÁY ĐO (máy dev, Git Bash), điều khiển VPS qua SSH.
# Dùng: loadtest/run.sh [bậc VU ...]      mặc định: 100 300 600 1000
# Biến: VPS (deploy@103.178.233.76), SSH_KEY (~/.ssh/campusstay_vps), BASE_URL (https://campusstay.bid), K6 (k6).
#
# Đổi gì trên VPS: SEPAY_WEBHOOK_KEY trong .env tạm thay bằng khóa ngẫu nhiên (bản gốc: .env.before-loadtest), nạp dữ
# liệu LT% vào database demo. Xong: trả .env gốc rồi deploy/demo-reset.sh --force (xóa sạch, nạp lại dữ liệu mẫu).
# Lỗi giữa chừng (hậu kiểm có vi phạm, 5xx, ...): vẫn trả khóa thật nhưng GIỮ dữ liệu để điều tra; đặt lại demo bằng tay.
# JWT_SECRET và khóa thật không rời VPS; token đi thẳng từ VPS về loadtest/out/tokens.json và bị xóa khi kết thúc.
set -euo pipefail
cd "$(dirname "$0")/.."

VPS=${VPS:-deploy@103.178.233.76}
SSH_KEY=${SSH_KEY:-$HOME/.ssh/campusstay_vps}
BASE_URL=${BASE_URL:-https://campusstay.bid}
K6=${K6:-k6}
STUDENTS=3000
ROOMS=25 # mỗi giới tính 25 phòng × 10 giường: 500 giường
LEVELS=("$@")
[ ${#LEVELS[@]} -gt 0 ] || LEVELS=(100 300 600 1000)

ROOT=$(pwd -W 2>/dev/null || pwd) # k6.exe trên Windows cần đường dẫn D:/...
OUT=loadtest/out/$(date +%Y%m%d-%H%M%S)
TOKENS=loadtest/out/tokens.json
mkdir -p "$OUT"
COMPOSE='docker compose --env-file .env -f docker-compose.prod.yml'
PSQL="$COMPOSE exec -T postgres psql -U \$(grep -E '^DB_USER=' .env | tail -1 | cut -d= -f2-) -d campusstay_fpt -qAt"

vps() { ssh -i "$SSH_KEY" -o BatchMode=yes "$VPS" "cd /opt/campusstay && $1"; }
log() { echo "[$(date +%T)] $*" | tee -a "$OUT/run.log"; }

key_swapped=false
ok=false
restore_failed() {
  log "KHÔNG trả được khóa webhook thật (xem $OUT/run.log). Làm tay ngay theo docs/TRIEN-KHAI.md mục 7."
  exit 1
}
cleanup() {
  rm -f "$TOKENS"
  [ "$key_swapped" = true ] || return 0
  if [ "$ok" = true ]; then
    log "Trả khóa webhook thật và đặt lại demo"
    vps "mv .env.before-loadtest .env && deploy/demo-reset.sh --force" >> "$OUT/run.log" 2>&1 || restore_failed
  else
    log "LỖI: trả khóa webhook thật, GIỮ dữ liệu kiểm thử để điều tra. Đặt lại demo sau: deploy/demo-reset.sh"
    vps "mv .env.before-loadtest .env && $COMPOSE up -d backend" >> "$OUT/run.log" 2>&1 || restore_failed
  fi
}
trap cleanup EXIT

wait_backend() {
  for _ in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/api/v1/me/registration")" = 401 ] && return 0
    sleep 3
  done
  log "Backend không lên sau 180 giây"; return 1
}

# p50/p95/p99 của cột request_time (log_format "timed" trong deploy/nginx/default.conf) cho các dòng khớp mẫu.
pct() {
  grep -F "$2" "$1" | awk '{print $7}' | sort -n | awk -v name="$3" '
    { v[NR] = $1 }
    END { if (NR == 0) { print name ": không có dòng"; exit }
          printf "%s: n=%d p50=%.0f ms p95=%.0f ms p99=%.0f ms max=%.0f ms\n", name, NR,
            v[int(NR*0.50)+(NR*0.50>int(NR*0.50))]*1000, v[int(NR*0.95)+(NR*0.95>int(NR*0.95))]*1000,
            v[int(NR*0.99)+(NR*0.99>int(NR*0.99))]*1000, v[NR]*1000 }'
}

log "Bắt đầu: bậc ${LEVELS[*]}, kết quả ở $OUT"
log "1. Sao lưu"
vps "deploy/backup.sh" >> "$OUT/run.log" 2>&1

log "2. Khóa webhook tạm"
WEBHOOK_KEY=$(openssl rand -hex 32)
vps "test ! -e .env.before-loadtest && cp -p .env .env.before-loadtest" || {
  log "Đã có .env.before-loadtest từ lần chạy trước: kiểm tra và trả khóa thật bằng tay trước"; exit 1; }
key_swapped=true
vps "sed -i 's/^SEPAY_WEBHOOK_KEY=.*/SEPAY_WEBHOOK_KEY=$WEBHOOK_KEY/' .env && grep -q '^SEPAY_WEBHOOK_KEY=$WEBHOOK_KEY\$' .env && $COMPOSE up -d backend" >> "$OUT/run.log" 2>&1
wait_backend

# Lượt "warmup" 50 VU trước: backend vừa khởi động lại (đổi khóa) nên JVM còn nguội; số của lượt này không vào bảng.
for L in warmup "${LEVELS[@]}"; do
  VUS=$L; [ "$L" = warmup ] && VUS=50
  log "=== Bậc $L ($VUS VU) ==="
  log "3. Nạp / đặt lại dữ liệu kiểm thử"
  ids=$(vps "$PSQL -v students=$STUDENTS -v rooms=$ROOMS" < loadtest/seed.sql)
  TERM_ID=$(sed -n 's/^TERM_ID=//p' <<< "$ids"); ROOM_TYPE_ID=$(sed -n 's/^ROOM_TYPE_ID=//p' <<< "$ids")

  log "4. Ký token (hạn 1 giờ)"
  (umask 077; vps "python3 -" < loadtest/mint-tokens.py > "$TOKENS")

  # CPU/RAM từng container và số kết nối Postgres, mỗi 2 giây, cho tới khi ngắt ssh.
  # ssh chạy trực tiếp (không qua hàm vps) để $! là chính tiến trình ssh.
  ssh -i "$SSH_KEY" -o BatchMode=yes "$VPS" "cd /opt/campusstay && while true; do date +%T; docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}'; \
       echo pg_connections \$($PSQL -c 'SELECT count(*) FROM pg_stat_activity'); sleep 2; done" < /dev/null > "$OUT/stats-$L.txt" 2>&1 &
  stats_pid=$!
  since=$(vps "date -u +%Y-%m-%dT%H:%M:%SZ")

  log "5. k6"
  rc=0
  "$K6" run -e BASE_URL="$BASE_URL" -e VUS="$VUS" -e TERM_ID="$TERM_ID" -e ROOM_TYPE_ID="$ROOM_TYPE_ID" \
    -e WEBHOOK_KEY="$WEBHOOK_KEY" -e TOKENS="$ROOT/$TOKENS" -e OUT="$ROOT/$OUT/summary-$L.json" \
    loadtest/registration.js > "$OUT/k6-$L.txt" 2>&1 || rc=$?
  kill "$stats_pid" 2>/dev/null || true
  vps "pkill -u \$(id -u) -f '[d]ocker stats --no-stream --format' || true" # vòng lặp trên VPS không tự dừng khi ssh bị ngắt
  sed -n '/^VU:/,$p' "$OUT/k6-$L.txt" | tee -a "$OUT/run.log"

  log "6. Hậu kiểm"
  vps "$PSQL" < loadtest/verify.sql | tee "$OUT/verify-$L.txt" >> "$OUT/run.log"
  vps "$COMPOSE logs --no-log-prefix --since $since nginx" 2>/dev/null | grep -F '"' > "$OUT/nginx-$L.log" || true
  {
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/applications ' 'nginx tạo đơn'
    pct "$OUT/nginx-$L.log" '"' 'nginx mọi yêu cầu'
    echo "nginx 5xx: $(awk '$6 ~ /^5/' "$OUT/nginx-$L.log" | wc -l)"
  } | tee "$OUT/nginx-$L.txt" | tee -a "$OUT/run.log"

  violations=$(awk -F'|' '$1 !~ /^info/ && $2 != 0' "$OUT/verify-$L.txt")
  server5xx=$(awk '$6 ~ /^5/' "$OUT/nginx-$L.log" | wc -l)
  if [ "$rc" -ne 0 ] || [ -n "$violations" ] || [ "$server5xx" -ne 0 ]; then
    log "DỪNG ở bậc $L: k6 thoát $rc, vi phạm hậu kiểm: ${violations:-không}, 5xx phía nginx: $server5xx"
    exit 1
  fi
done

ok=true
log "Xong mọi bậc, kết quả ở $OUT"
