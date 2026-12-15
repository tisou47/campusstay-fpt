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

WARMUP=50
LEVELS=("$@")
[ ${#LEVELS[@]} -gt 0 ] || LEVELS=(50 100 200 300)
STUDENTS=$WARMUP
for L in "${LEVELS[@]}"; do STUDENTS=$((STUDENTS + L)); done

OUT=loadtest/out/checkin-$(date +%Y%m%d-%H%M%S)
DATA=loadtest/out/checkin-data.json
# shellcheck source=loadtest/lib.sh
source loadtest/lib.sh

cleanup() {
  rm -f "$DATA"
  stop_stats
  restore_demo
}
trap cleanup EXIT

log "Bắt đầu: bậc ${LEVELS[*]}, $STUDENTS sinh viên ảo, kết quả ở $OUT"
backup_demo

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
  start_stats "$OUT/stats-$L.txt"
  since=$(vps "date -u +%Y-%m-%dT%H:%M:%SZ")
  rc=0
  "$K6" run --quiet -e BASE_URL="$BASE_URL" -e DATA="$ROOT/$DATA" -e VUS="$VUS" -e OFFSET="$used" -e SPREAD_S="$SPREAD" \
    -e OUT="$ROOT/$OUT/summary-$L.json" loadtest/checkin.js > "$OUT/k6-$L.txt" 2>&1 || rc=$?
  stop_stats
  sed -n '/^VU:/,$p' "$OUT/k6-$L.txt" | tee -a "$OUT/run.log"
  used=$((used + VUS))

  vps "$PSQL -v expected=$used" < loadtest/checkin-verify.sql | tee "$OUT/verify-$L.txt" >> "$OUT/run.log"
  fetch_nginx "$since" "$OUT/nginx-$L.log"
  server5xx=$(awk '$6 ~ /^5/' "$OUT/nginx-$L.log" | wc -l)
  {
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/bookings/[0-9]+/check-in ' 8 'backend nhận phòng'
    pct "$OUT/nginx-$L.log" '"GET /api/v1/me/door-code ' 8 'backend xem mã cửa'
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/photos ' 8 'backend lưu ảnh'
    pct "$OUT/nginx-$L.log" '"POST /api/v1/me/bookings/[0-9]+/inspections ' 8 'backend gửi biên bản'
    pct "$OUT/nginx-$L.log" '"GET /api/v1/' 8 'backend mọi lượt đọc'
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
