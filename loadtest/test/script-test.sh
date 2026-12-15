#!/usr/bin/env bash
# Kiểm đường dọn dẹp của các script đo tải với ssh, k6, curl giả, không đụng VPS. Chạy: loadtest/test/script-test.sh
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/bin"
cp -R "$here/.." "$tmp/loadtest" && rm -rf "$tmp/loadtest/out" # kết quả ghi vào thư mục tạm, không lẫn số đo thật

cat > "$tmp/bin/ssh" <<'FAKE'
#!/usr/bin/env bash
cmd=${!#}
echo "$cmd" >> "$T/cmds"
# DROP_AT: mất mạng ở lệnh khớp mẫu này và lệnh ngay sau nó, rồi có mạng lại.
if [ -e "$T/dropped" ]; then rm "$T/dropped"; exit 255; fi
if [ -n "${DROP_AT:-}" ] && [[ "$cmd" == *"$DROP_AT"* ]]; then touch "$T/dropped"; exit 255; fi
case "$cmd" in
  *"while true"*) echo $$ >> "$T/stats.pids"; exec sleep 60 ;;
  *"df -Pk"*) echo "${DF_KB:-9000000}" ;;
  *deploy/backup.sh*) echo "Đã đẩy lên r2:x. Bản: 20261215-1000. Thời gian: 3s" ;;
  *deploy/restore.sh*) touch "$T/restored"; echo "được giữ ở campusstay_fpt_truoc_20261215110000. Kiểm tra" ;;
  *"logs --no-log-prefix"*) cat "$T/nginx.log" ;;
  *"date -u"*) echo 2026-12-15T10:00:00Z ;;
  *python3*) cat > /dev/null; echo '["tok"]' ;;
  *psql*)
    in=$(cat)
    case "$in" in
      *"giờ demo"*) if [ -f "$T/restored" ]; then echo "students|${AFTER:-60}"; else echo "students|60"; fi; echo "info: giờ demo|$RANDOM" ;;
      *TERM_ID*) printf 'TERM_ID=1\nROOM_TYPE_ID=2\n' ;;
      *json_agg*) echo '[{"booking":1,"room":1}]' ;;
      *"student_code BETWEEN"*) echo 0 ;;
      *"FROM users WHERE email LIKE '%@loadtest.invalid'"*) echo "${LEFTOVER:-0}" ;;
      *AS\ violations*) echo "kiem|0" ;;
    esac ;;
esac
exit 0
FAKE
cat > "$tmp/bin/k6" <<'FAKE'
#!/usr/bin/env bash
echo "VU: giả"; exit "${K6_RC:-0}"
FAKE
cat > "$tmp/bin/curl" <<'FAKE'
#!/usr/bin/env bash
case "$*" in
  *students/import*) touch "$T/imported"; printf '%s 1.5' "${HTTP:-200}" ;;
  *) printf 401 ;;
esac
FAKE
chmod +x "$tmp/bin/"*
export PATH="$tmp/bin:$PATH" T="$tmp"
fails=0
check() { if eval "$2"; then echo "ĐẠT: $1"; else echo "HỎNG: $1"; fails=$((fails + 1)); fi; }
access='1.2.3.4 [2026-12-15T10:00:00+07:00] "POST /api/v1/me/applications HTTP/1.1" 201 0.100 0.090'
run() { # run <script> [tham số]: chạy từ đầu, mã thoát ở $code, đầu ra ở $tmp/out
  rm -rf "$tmp/cmds" "$tmp/stats.pids" "$tmp/restored" "$tmp/dropped" "$tmp/loadtest/out"; : > "$tmp/stats.pids"
  bash "$tmp/loadtest/$1" "${@:2}" < /dev/null > "$tmp/out" 2>&1; code=$?
}
line() { grep -nF -m1 -- "$1" "$tmp/cmds" | cut -d: -f1; }
stats_dead() { local p; while read -r p; do ! kill -0 "$p" 2>/dev/null || return 1; done < "$tmp/stats.pids"; }

echo "(a) run.sh chạy trọn"
echo "$access" > "$tmp/nginx.log"
run run.sh 100
check "thoát 0" '[ "$code" = 0 ]'
check "trả khóa thật trước khi phục hồi" '[ "$(line "mv .env.before-loadtest .env")" -lt "$(line "restore.sh 20261215-1000 --force")" ]'
check "backend nhận lại khóa thật" 'grep -F "mv .env.before-loadtest .env" "$tmp/cmds" | grep -q "up -d backend"'
check "không đặt lại về dữ liệu mẫu" '! grep -q demo-reset "$tmp/cmds"'
check "xóa database tạm sau phục hồi" 'grep "dropdb" "$tmp/cmds" | grep -q campusstay_fpt_truoc_20261215110000'
check "xóa token" '[ ! -e "$tmp/loadtest/out/tokens.json" ]'

echo "(a2) run-checkin.sh chạy trọn"
run run-checkin.sh 50
check "thoát 0" '[ "$code" = 0 ]'
check "phục hồi bản sao lưu" 'grep -q "restore.sh 20261215-1000 --force" "$tmp/cmds"'

for s in run.sh run-checkin.sh; do
  echo "(b) $s: k6 trượt ngưỡng"
  K6_RC=99 run "$s" 100
  check "thoát khác 0" '[ "$code" != 0 ]'
  check "giữ dữ liệu để điều tra" '! grep -q "restore.sh" "$tmp/cmds"'
  check "in lệnh phục hồi tay" 'grep -q "deploy/restore.sh 20261215-1000" "$tmp/out"'
  check "vòng thu đã dừng" 'stats_dead'
done
echo "(b2) run.sh: lỗi đúng lúc đang thu docker stats"
sed -i 's/^echo "VU: giả"/kill -TERM $PPID; sleep 1; echo "VU: giả"/' "$tmp/bin/k6"
run run.sh 100
check "vẫn trả khóa thật" 'grep -qF "mv .env.before-loadtest .env" "$tmp/cmds"'
check "vòng thu đã dừng" 'stats_dead'
sed -i 's/^kill -TERM $PPID; sleep 1; //' "$tmp/bin/k6"

echo "(c) log nginx không có dòng nào"
: > "$tmp/nginx.log"
for s in run.sh run-checkin.sh; do
  run "$s" 50
  check "$s vẫn chạy hết" '[ "$code" = 0 ]'
  check "$s ghi không có dòng" 'grep -q "không có dòng" "$tmp/out"'
done

echo "(d) VPS gần đầy"
DF_KB=2000000 run run-checkin.sh 50
check "thoát khác 0" '[ "$code" != 0 ]'
check "chưa sao lưu, chưa đổi gì" '! grep -q "backup.sh" "$tmp/cmds"'

echo "(f) dòng error log của nginx có dấu nháy"
{ echo "$access"; echo '2026/12/15 10:00:00 [error] 29#29: *1 upstream timed out, request: "POST /api/v1/me/applications HTTP/1.1"'; } > "$tmp/nginx.log"
run run.sh 100
check "chỉ giữ dòng access log" '[ "$(cat "$tmp"/loadtest/out/*/nginx-100.log | wc -l)" = 1 ]'

echo "(g) số dòng sau phục hồi khác trước"
AFTER=61 run run.sh 100
check "thoát khác 0" '[ "$code" != 0 ]'

echo "(e) run-import.sh: nginx trả 504 khi đang nhập (backend có thể vẫn đang lưu)"
HTTP=504 run run-import.sh
check "đã gọi API nhập" '[ -e "$tmp/imported" ]'
check "thoát khác 0" '[ "$code" != 0 ]'
check "không phục hồi đè lên lượt đang chạy" '! grep -q "restore.sh" "$tmp/cmds"'
check "in lệnh phục hồi tay" 'grep -q "deploy/restore.sh 20261215-1000" "$tmp/out"'
check "xóa token" '! ls "$tmp"/loadtest/out/*token* 2>/dev/null'

echo "(h) run.sh: mất mạng ngắn khi đang đo, lệnh dọn đầu tiên cũng có thể hỏng"
DROP_AT="date -u" run run.sh 100
check "thoát khác 0" '[ "$code" != 0 ]'
check "trả khóa hỏng lần đầu thì thử lại" '[ "$(grep -cF "mv .env.before-loadtest .env" "$tmp/cmds")" -gt 1 ]'
check "in lệnh phục hồi tay" 'grep -q "deploy/restore.sh 20261215-1000" "$tmp/out"'
check "vẫn dừng vòng thu trên VPS" 'grep -q "pkill" "$tmp/cmds"'

echo "(h2) run.sh: mất mạng đúng lúc dừng vòng thu ở cuối bậc"
DROP_AT="pkill" run run.sh 100
check "vẫn trả khóa thật" 'grep -qF "mv .env.before-loadtest .env" "$tmp/cmds"'

echo "(h3) run.sh: cửa sổ nhận đầu ra bị đóng giữa chừng"
rm -rf "$tmp/cmds" "$tmp/restored" "$tmp/dropped" "$tmp/loadtest/out"; : > "$tmp/stats.pids"
bash "$tmp/loadtest/run.sh" 100 < /dev/null 2>&1 | head -3 > /dev/null
check "vẫn trả khóa thật" '! grep -qF "cp -p .env .env.before-loadtest" "$tmp/cmds" || grep -qF "mv .env.before-loadtest .env" "$tmp/cmds"'
check "có đổi khóa (ca này thật sự thử được)" 'grep -qF "cp -p .env .env.before-loadtest" "$tmp/cmds"'

echo "(i) demo còn dữ liệu của lần đo hỏng trước"
for s in run.sh run-checkin.sh run-import.sh; do
  LEFTOVER=3000 run "$s"
  check "$s thoát khác 0" '[ "$code" != 0 ]'
  check "$s không sao lưu bản bẩn" '! grep -q "backup.sh" "$tmp/cmds"'
done

echo "(k) phục hồi không phụ thuộc kết nối SSH"
run run.sh 100
check "đầu ra của restore.sh ghi vào file trên VPS" 'grep -qE "restore.sh 20261215-1000 --force > [^ ]+ 2>&1 < /dev/null" "$tmp/cmds"'

echo; [ "$fails" = 0 ] && echo "Tất cả đạt." || { echo "$fails kiểm tra hỏng."; exit 1; }
