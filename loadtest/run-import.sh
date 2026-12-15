#!/usr/bin/env bash
# Đo thời gian nhập danh sách 5.000 sinh viên (lát 33, đặc tả mục 4.2). Chạy trên MÁY ĐO (Git Bash), điều khiển VPS qua
# SSH. Dùng: loadtest/run-import.sh      Biến: VPS, SSH_KEY, BASE_URL như loadtest/run.sh.
#
# Đổi gì trên VPS: thêm một quản lý ảo và 10.000 sinh viên nhap…@loadtest.invalid vào database demo. Xong: phục hồi bản
# sao lưu lấy ở bước 1. Lỗi giữa chừng: GIỮ dữ liệu, in ra lệnh phục hồi. Nếu lỗi là 504 thì backend có thể vẫn đang lưu:
# chờ nó xong rồi mới phục hồi. Quá ngưỡng 30 giây không phải là lỗi: ghi "Không đạt" và đo tiếp.
set -euo pipefail
cd "$(dirname "$0")/.."

ROWS=5000
LIMIT_S=30 # NFR-07

OUT=loadtest/out/import-$(date +%Y%m%d-%H%M%S)
TOKEN=loadtest/out/manager-token.txt # dòng header cho curl, để token không lên dòng lệnh
# shellcheck source=loadtest/lib.sh
source loadtest/lib.sh

cleanup() {
  rm -f "$TOKEN"
  stop_stats
  restore_demo
}
trap cleanup EXIT

# luot <tên> <file> <dryRun> <báo cáo: tạo> <không đổi> <số sinh viên ảo phải có sau lượt>
luot() {
  local name=$1 file=$2 dry=$3 since result http client server clash violations
  clash=$(vps "$PSQL" <<'SQL'
SELECT count(*) FROM students WHERE student_code BETWEEN 'LT900001' AND 'LT910000' AND email NOT LIKE 'nhap%@loadtest.invalid';
SQL
)
  [ "$clash" = 0 ] || { log "DỪNG: $clash sinh viên thật có MSSV trong dải LT900001–LT910000"; exit 1; }
  since=$(vps "date -u +%Y-%m-%dT%H:%M:%SZ")
  result=$(curl -s -o "$OUT/report-$name.json" -w '%{http_code} %{time_total}' --max-time 120 -H "@$TOKEN" \
    -F "file=@$file" "$BASE_URL/api/v1/admin/students/import?dryRun=$dry") || true
  read -r http client <<< "$result"
  fetch_nginx "$since" "$OUT/nginx-$name.log"
  server=$({ grep -F '"POST /api/v1/admin/students/import' "$OUT/nginx-$name.log" || true; } | tail -1 | awk '{print $8}')
  [ "$http" = 200 ] || { log "DỪNG ở lượt $name: HTTP $http sau $client giây"; exit 1; }
  if [ "$(cat "$OUT/report-$name.json")" != "{\"total\":$ROWS,\"created\":$4,\"updated\":0,\"unchanged\":$5,\"errors\":[],\"warnings\":[]}" ]; then
    log "DỪNG ở lượt $name: báo cáo nhập không như dự kiến: $(head -c 300 "$OUT/report-$name.json")"; exit 1
  fi
  vps "$PSQL -v expected=$6" < loadtest/import-verify.sql > "$OUT/verify-$name.txt"
  violations=$(awk -F'|' '$1 !~ /^info/ && $2 != 0' "$OUT/verify-$name.txt")
  if [ -n "$violations" ] || [ ! -s "$OUT/verify-$name.txt" ]; then
    log "DỪNG ở lượt $name: hậu kiểm vi phạm: $violations"; exit 1
  fi
  log "$(awk -v n="$name" -v s="$server" -v c="$client" -v l="$LIMIT_S" 'BEGIN {
    printf "%-18s máy chủ %6.2f giây   máy đo %6.2f giây   %s", n, s, c, s == "" ? "không có dòng nginx" : s + 0 <= l ? "Đạt" : "Không đạt" }')" \
    | tee -a "$OUT/ket-qua.txt"
}

log "Bắt đầu: $ROWS dòng mỗi file, kết quả ở $OUT"
backup_demo

log "2. Tạo quản lý ảo, sinh file, ký token"
vps "$PSQL" <<'SQL'
INSERT INTO users (email, roles, enabled) VALUES ('lt-manager@loadtest.invalid', ARRAY['DORM_MANAGER'], TRUE);
SQL
vps "python3 - xlsx 900001 $ROWS" < loadtest/make-import.py > "$OUT/sinh-vien.xlsx"
vps "python3 - csv 905001 $ROWS" < loadtest/make-import.py > "$OUT/sinh-vien.csv"
(umask 077; printf 'Authorization: Bearer %s' "$(vps "python3 - --manager" < loadtest/mint-tokens.py | tr -d '[]" ')" > "$TOKEN")

log "3. Đo"
start_stats "$OUT/stats.txt"
luot 1-xlsx-thu  "$OUT/sinh-vien.xlsx" true  "$ROWS" 0 0
luot 2-xlsx-luu  "$OUT/sinh-vien.xlsx" false "$ROWS" 0 "$ROWS"
luot 3-xlsx-lai  "$OUT/sinh-vien.xlsx" false 0 "$ROWS" "$ROWS"
if ! cmp -s "$OUT/verify-2-xlsx-luu.txt" "$OUT/verify-3-xlsx-lai.txt"; then
  log "DỪNG: nhập lại cùng file đã tạo hoặc sửa dòng"; exit 1
fi
luot 4a-csv-thu  "$OUT/sinh-vien.csv"  true  "$ROWS" 0 "$ROWS"
luot 4b-csv-luu  "$OUT/sinh-vien.csv"  false "$ROWS" 0 $((2 * ROWS))
stop_stats

ok=true
log "Xong, kết quả ở $OUT"
