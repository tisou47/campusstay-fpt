#!/usr/bin/env bash
# Một lần đo tải ngày nhận phòng (lát 19, đặc tả §3). Chạy trên MÁY ĐO (máy dev, Git Bash), điều khiển VPS qua SSH.
# Dùng: loadtest/run-checkin.sh [bậc VU ...]      mặc định: 50 100 200 300
# Biến: VPS, SSH_KEY, BASE_URL, K6 như loadtest/run.sh.
#
# Đổi gì trên VPS: nạp sinh viên LT%, tòa LTC, kỳ LTCHECKIN vào database demo, ghi ảnh vào thư mục ảnh. Xong: phục hồi
# bản sao lưu lấy ở bước 1, nên demo trở lại đúng như trước khi đo. Lỗi giữa chừng: GIỮ dữ liệu để điều tra, in ra lệnh
# phục hồi. Không đổi khóa nào. JWT_SECRET không rời VPS; token bị xóa khỏi máy đo khi kết thúc.
set -euo pipefail
cd "$(dirname "$0")/.."

VPS=${VPS:-deploy@103.178.233.76}
SSH_KEY=${SSH_KEY:-$HOME/.ssh/campusstay_vps}
BASE_URL=${BASE_URL:-https://campusstay.bid}
K6=${K6:-k6}
WARMUP=50
LEVELS=("$@")
[ ${#LEVELS[@]} -gt 0 ] || LEVELS=(50 100 200 300)
STUDENTS=$WARMUP
for L in "${LEVELS[@]}"; do STUDENTS=$((STUDENTS + L)); done

ROOT=$(pwd -W 2>/dev/null || pwd) # k6.exe trên Windows cần đường dẫn D:/...
OUT=loadtest/out/checkin-$(date +%Y%m%d-%H%M%S)
DATA=loadtest/out/checkin-data.json
mkdir -p "$OUT"
COMPOSE='docker compose --env-file .env -f docker-compose.prod.yml'
PSQL="$COMPOSE exec -T postgres psql -U \$(grep -E '^DB_USER=' .env | tail -1 | cut -d= -f2-) -d campusstay_fpt -qAt"

vps() { ssh -i "$SSH_KEY" -o BatchMode=yes "$VPS" "cd /opt/campusstay && $1"; }
log() { echo "[$(date +%T)] $*" | tee -a "$OUT/run.log"; }

backup="" ok=false
cleanup() {
  rm -f "$DATA"
  [ -n "$backup" ] || return 0
  if [ "$ok" != true ]; then
    log "LỖI: GIỮ dữ liệu kiểm thử trên demo để điều tra. Xong thì chạy trên VPS: deploy/restore.sh $backup"
    return 0
  fi
  log "Phục hồi bản $backup"
  vps "deploy/restore.sh $backup --force" > "$OUT/restore.log" 2>&1 || {
    log "KHÔNG phục hồi được, xem $OUT/restore.log"; exit 1; }
  # Bản vừa bị thay chỉ có thêm dữ liệu kiểm thử.
  old=$(grep -oE 'campusstay_fpt_truoc_[0-9]{14}' "$OUT/restore.log" | head -1)
  vps "$COMPOSE exec -T postgres dropdb -U \$(grep -E '^DB_USER=' .env | tail -1 | cut -d= -f2-) $old"
  log "Đã phục hồi và xóa $old"
}
trap cleanup EXIT

# p50/p95/p99 thời gian backend xử lý (cột upstream_response_time của log_format "timed"): nginx nhận đủ ảnh rồi mới
# chuyển cho backend, nên số này không gồm thời gian gửi ảnh.
pct() {
  grep -E "$2" "$1" | awk '{print $8}' | sort -n | awk -v name="$3" '
    { v[NR] = $1 }
    function p(q, i) { i = int(NR * q); return v[i + (NR * q > i)] * 1000 }
    END { if (NR == 0) { print name ": không có dòng"; exit }
          printf "%-22s n=%-5d p50=%.0f ms p95=%.0f ms p99=%.0f ms max=%.0f ms\n", name, NR, p(0.5), p(0.95), p(0.99), v[NR] * 1000 }'
}

log "Bắt đầu: bậc ${LEVELS[*]}, $STUDENTS sinh viên ảo, kết quả ở $OUT"
log "1. Sao lưu"
vps "deploy/backup.sh" > "$OUT/backup.log" 2>&1
ts=$(sed -nE 's/.*Bản: ([0-9]{8}-[0-9]{4}).*/\1/p' "$OUT/backup.log")
[ -n "$ts" ] || { log "Không đọc được tên bản sao lưu"; exit 1; }
backup=$ts

log "2. Nạp dữ liệu kiểm thử, ký token (hạn 1 giờ)"
(
  umask 077
  stays=$(vps "$PSQL -v students=$STUDENTS" < loadtest/checkin-seed.sql | tail -1)
  staff=$(vps "python3 - --staff" < loadtest/mint-tokens.py)
  tokens=$(vps "python3 -" < loadtest/mint-tokens.py)
  printf '{"staff":%s,"tokens":%s,"stays":%s}' "$(tr -d '[]' <<< "$staff")" "$tokens" "$stays" > "$DATA"
)

# Lượt "warmup" làm nóng JVM, không vào bảng. Mỗi bậc dùng sinh viên mới nên không phải dọn giữa các bậc.
used=0
for L in warmup "${LEVELS[@]}"; do
  VUS=$L; SPREAD=180
  if [ "$L" = warmup ]; then VUS=$WARMUP; SPREAD=30; fi
  log "=== Bậc $L ($VUS sinh viên trong $SPREAD giây) ==="
  ssh -i "$SSH_KEY" -o BatchMode=yes "$VPS" "cd /opt/campusstay && while true; do date +%T; docker stats --no-stream --format '{{.Name}} {{.CPUPerc}} {{.MemUsage}}'; \
       echo pg_connections \$($PSQL -c 'SELECT count(*) FROM pg_stat_activity'); sleep 2; done" < /dev/null > "$OUT/stats-$L.txt" 2>&1 &
  stats_pid=$!
  since=$(vps "date -u +%Y-%m-%dT%H:%M:%SZ")
  rc=0
  "$K6" run --quiet -e BASE_URL="$BASE_URL" -e DATA="$ROOT/$DATA" -e VUS="$VUS" -e OFFSET="$used" -e SPREAD_S="$SPREAD" \
    -e OUT="$ROOT/$OUT/summary-$L.json" loadtest/checkin.js > "$OUT/k6-$L.txt" 2>&1 || rc=$?
  kill "$stats_pid" 2>/dev/null || true
  vps "pkill -u \$(id -u) -f '[d]ocker stats --no-stream --format' || true" # vòng lặp trên VPS không tự dừng khi ssh bị ngắt
  sed -n '/^VU:/,$p' "$OUT/k6-$L.txt" | tee -a "$OUT/run.log"
  used=$((used + VUS))

  vps "$PSQL -v expected=$used" < loadtest/checkin-verify.sql | tee "$OUT/verify-$L.txt" >> "$OUT/run.log"
  vps "$COMPOSE logs --no-log-prefix --since $since nginx" 2>/dev/null | grep -F '"' > "$OUT/nginx-$L.log" || true
  server5xx=$(awk '$6 ~ /^5/' "$OUT/nginx-$L.log" | wc -l)
  {
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/bookings/[0-9]+/check-in ' 'backend nhận phòng'
    pct "$OUT/nginx-$L.log" '"GET /api/v1/me/door-code ' 'backend xem mã cửa'
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/photos ' 'backend lưu ảnh'
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/bookings/[0-9]+/inspections ' 'backend gửi biên bản'
    pct "$OUT/nginx-$L.log" '"GET /api/v1/' 'backend mọi lượt đọc'
    echo "nginx 5xx: $server5xx"
  } | tee "$OUT/nginx-$L.txt" | tee -a "$OUT/run.log"

  violations=$(awk -F'|' '$1 !~ /^info/ && $2 != 0' "$OUT/verify-$L.txt")
  if [ "$rc" -ne 0 ] || [ -n "$violations" ] || [ "$server5xx" -ne 0 ] || [ ! -s "$OUT/verify-$L.txt" ]; then
    log "DỪNG ở bậc $L: k6 thoát $rc, vi phạm hậu kiểm: ${violations:-không}, 5xx phía nginx: $server5xx"
    exit 1
  fi
done

log "3. Băm lại từng ảnh trên đĩa, so với database"
vps "$COMPOSE exec -T backend sh -c 'cd /data/uploads && sha256sum *'" | tr -d '*' | awk '{print $2, $1}' | sort > "$OUT/disk.txt"
vps "$PSQL -F ' ' -c 'SELECT id, sha256 FROM uploaded_files WHERE sha256 IS NOT NULL'" | sort > "$OUT/db.txt"
bad=$(comm -13 "$OUT/disk.txt" "$OUT/db.txt" | wc -l)
log "Ảnh trong database: $(wc -l < "$OUT/db.txt"), thiếu hoặc sai băm trên đĩa: $bad"
[ "$bad" -eq 0 ]

ok=true
log "Xong mọi bậc, kết quả ở $OUT"
