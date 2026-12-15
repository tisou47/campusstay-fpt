#!/usr/bin/env bash
# Một lần đo tải đợt đăng ký (lát 12, đặc tả §4.5). Chạy trên MÁY ĐO (máy dev, Git Bash), điều khiển VPS qua SSH.
# Dùng: loadtest/run.sh [bậc VU ...]      mặc định: 100 300 600 1000
# Biến: VPS (deploy@103.178.233.76), SSH_KEY (~/.ssh/campusstay_vps), BASE_URL (https://campusstay.bid), K6 (k6).
#
# Đổi gì trên VPS: SEPAY_WEBHOOK_KEY trong .env tạm thay bằng khóa ngẫu nhiên (bản gốc: .env.before-loadtest), nạp dữ
# liệu LT% vào database demo. Xong: trả .env gốc rồi phục hồi bản sao lưu lấy ở bước 1, nên demo trở lại như trước khi đo.
# Lỗi giữa chừng (hậu kiểm có vi phạm, 5xx, ...): vẫn trả khóa thật nhưng GIỮ dữ liệu để điều tra, in ra lệnh phục hồi.
# JWT_SECRET và khóa thật không rời VPS; token đi thẳng từ VPS về loadtest/out/tokens.json và bị xóa khi kết thúc.
set -euo pipefail
cd "$(dirname "$0")/.."

STUDENTS=3000
ROOMS=25 # mỗi giới tính 25 phòng × 10 giường: 500 giường
LEVELS=("$@")
[ ${#LEVELS[@]} -gt 0 ] || LEVELS=(100 300 600 1000)

OUT=loadtest/out/$(date +%Y%m%d-%H%M%S)
TOKENS=loadtest/out/tokens.json
# shellcheck source=loadtest/lib.sh
source loadtest/lib.sh

key_swapped=false
key_failed() {
  log "KHÔNG trả được khóa webhook thật (xem $OUT/run.log). Làm tay ngay theo docs/TRIEN-KHAI.md mục 7, bản sao lưu: deploy/restore.sh $backup"
  exit 1
}
# Chạy lại được nhiều lần: lần trước có thể đã đổi file nhưng mất mạng trước khi bật lại backend.
return_key() { vps "{ [ ! -e .env.before-loadtest ] || mv .env.before-loadtest .env; } && $COMPOSE up -d backend" >> "$OUT/run.log" 2>&1; }
cleanup() {
  rm -f "$TOKENS"
  # Khóa thật trước hết, không để bước nào đứng trước làm hỏng.
  if [ "$key_swapped" = true ]; then
    log "Trả khóa webhook thật"
    return_key || { sleep 10; return_key; } || { sleep 30; return_key; } || key_failed
  fi
  stop_stats
  restore_demo
}
trap cleanup EXIT

wait_backend() {
  for _ in $(seq 1 60); do
    [ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/api/v1/me/registration")" = 401 ] && return 0
    sleep 3
  done
  log "Backend không lên sau 180 giây"; return 1
}

log "Bắt đầu: bậc ${LEVELS[*]}, kết quả ở $OUT"
backup_demo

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

  start_stats "$OUT/stats-$L.txt"
  since=$(vps "date -u +%Y-%m-%dT%H:%M:%SZ")

  log "5. k6"
  rc=0
  "$K6" run -e BASE_URL="$BASE_URL" -e VUS="$VUS" -e TERM_ID="$TERM_ID" -e ROOM_TYPE_ID="$ROOM_TYPE_ID" \
    -e WEBHOOK_KEY="$WEBHOOK_KEY" -e TOKENS="$ROOT/$TOKENS" -e OUT="$ROOT/$OUT/summary-$L.json" \
    loadtest/registration.js > "$OUT/k6-$L.txt" 2>&1 || rc=$?
  stop_stats
  sed -n '/^VU:/,$p' "$OUT/k6-$L.txt" | tee -a "$OUT/run.log"

  log "6. Hậu kiểm"
  vps "$PSQL" < loadtest/verify.sql | tee "$OUT/verify-$L.txt" >> "$OUT/run.log"
  fetch_nginx "$since" "$OUT/nginx-$L.log"
  {
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/applications ' 7 'nginx tạo đơn'
    pct "$OUT/nginx-$L.log" '"' 7 'nginx mọi yêu cầu'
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
