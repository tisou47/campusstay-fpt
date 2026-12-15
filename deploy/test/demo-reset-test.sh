#!/usr/bin/env bash
# Kiểm deploy/demo-reset.sh với docker giả, không đụng máy thật. Chạy: deploy/test/demo-reset-test.sh
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
script="$here/../demo-reset.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/bin"
cat > "$tmp/bin/docker" <<'FAKE'
#!/usr/bin/env bash
sleep 0.3 # như docker thật: in ra sau một lúc, khi head có thể đã đóng ống
for i in 1 2 3; do echo "docker $* ($i)"; done
echo "$*" >> "$CMDS"
case " $* " in
  *" pg_dump "*)
    [ -z "${FAIL_DUMP:-}" ] || exit 1
    [ -n "${EMPTY_DUMP:-}" ] || echo "INSERT INTO public.ai_explanations VALUES ('moi') ON CONFLICT DO NOTHING;" ;;
  *" psql "*) [ -z "${FAIL_PSQL:-}" ] || exit 1; cat > "$LOADED" ;;
esac
case " $* " in *" up "*) if [ -f "$FAIL_UP_ONCE" ]; then rm -f "$FAIL_UP_ONCE"; exit 1; fi ;; esac
exit 0
FAKE
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH" CMDS="$tmp/cmds" FAIL_UP_ONCE="$tmp/fail-up" LOG_FILE="$tmp/demo-reset.log"
export AI_FILE="$tmp/ai.sql" AI_LOAD_TRIES=2 LOADED="$tmp/loaded"
fails=0
check() { if eval "$2"; then echo "ĐẠT: $1"; else echo "HỎNG: $1"; fails=$((fails + 1)); fi; }

# (a) .env không bật profile demo: từ chối, không gọi docker.
printf 'DB_USER=x\nSPRING_PROFILES_ACTIVE=prod\n' > "$tmp/env-prod"
: > "$CMDS"
ENV_FILE="$tmp/env-prod" "$script" --force > "$tmp/out-a" 2>&1; code=$?
check "không phải demo thì thoát 1" '[ "$code" = 1 ]'
check "không phải demo thì không gọi docker" '[ ! -s "$CMDS" ]'
check "báo lý do từ chối" 'grep -q "không bật profile demo" "$tmp/out-a"'

# (b) output bị pipe vào head: script vẫn chạy hết, down rồi up.
printf 'DB_USER=x\nSPRING_PROFILES_ACTIVE=demo\n' > "$tmp/env-demo"
: > "$CMDS"
ENV_FILE="$tmp/env-demo" "$script" --force | head -1 > /dev/null
sleep 1
check "pipe vào head vẫn chạy down -v" 'grep -q "down -v" "$CMDS"'
check "pipe vào head vẫn chạy up -d" 'grep -q "up -d" "$CMDS"'
check "ghi log đầy đủ" 'grep -q "Đã đặt lại demo" "$LOG_FILE"'

# (c) up lỗi lần đầu: trap vẫn bật lại stack.
: > "$CMDS"; touch "$FAIL_UP_ONCE"
ENV_FILE="$tmp/env-demo" "$script" --force > /dev/null 2>&1; code=$?
check "up lỗi thì thoát khác 0" '[ "$code" != 0 ]'
check "up lỗi thì trap gọi up -d lần nữa" '[ "$(grep -c "up -d" "$CMDS")" = 2 ]'

# (d) profile viết có nháy và khoảng trắng (compose và Spring vẫn hiểu là demo): vẫn chạy.
printf 'DB_USER="x"\nSPRING_PROFILES_ACTIVE="prod, demo"\n' > "$tmp/env-quoted"
: > "$CMDS"
ENV_FILE="$tmp/env-quoted" "$script" --force > /dev/null 2>&1
check "profile có nháy, khoảng trắng vẫn nhận là demo" 'grep -q "up -d" "$CMDS"'
check "DB_USER có nháy vẫn đúng tên" 'grep -q "pg_dump -U x " "$CMDS"'

# Lát 32: lời giải thích của AI đi qua lần đặt lại; hỏng ở bước này thì chỉ cảnh báo.
line() { grep -n -m1 -- "$1" "$CMDS" | cut -d: -f1; }
run() { : > "$CMDS"; rm -f "$LOADED"; ENV_FILE="$tmp/env-demo" "$script" --force > "$tmp/out" 2>&1; code=$?; }

# (e) chạy thường: xuất trước khi xóa, nạp sau khi bật.
rm -f "$AI_FILE"; run
check "xuất lời giải thích trước khi xóa" '[ "$(line pg_dump)" -lt "$(line "down -v")" ]'
check "nạp lại sau khi bật" '[ "$(line psql)" -gt "$(line "up -d")" ]'
check "nạp đúng nội dung đã xuất" 'grep -q "INSERT INTO.*moi" "$LOADED"'

# (f) xuất hỏng: vẫn đặt lại, file cũ còn nguyên và vẫn được nạp.
echo "INSERT INTO cu" > "$AI_FILE"; FAIL_DUMP=1 run
check "xuất hỏng vẫn đặt lại xong" '[ "$code" = 0 ] && grep -q "down -v" "$CMDS" && grep -q "up -d" "$CMDS"'
check "xuất hỏng thì cảnh báo" 'grep -q "CẢNH BÁO" "$tmp/out"'
check "xuất hỏng thì giữ và nạp file cũ" '[ "$(cat "$AI_FILE")" = "INSERT INTO cu" ] && grep -q "INSERT INTO cu" "$LOADED"'

# (g) bảng trống: không ghi đè file cũ.
EMPTY_DUMP=1 run
check "bảng trống thì giữ file cũ" '[ "$(cat "$AI_FILE")" = "INSERT INTO cu" ]'

# (h) nạp luôn hỏng: vẫn thoát 0, chỉ ra file để nạp tay.
FAIL_PSQL=1 run
check "nạp hỏng vẫn thoát 0" '[ "$code" = 0 ] && grep -q "Đã đặt lại demo" "$tmp/out"'
check "nạp hỏng thì thử đủ số lần" '[ "$(grep -c psql "$CMDS")" = 2 ]'
check "nạp hỏng thì cảnh báo kèm tên file" 'grep "CẢNH BÁO" "$tmp/out" | grep -q "$AI_FILE"'

# (i) lần đầu sau nâng cấp: chưa có bảng, chưa có file.
rm -f "$AI_FILE"; FAIL_DUMP=1 run
check "chưa có gì để nạp thì không gọi psql" '[ "$code" = 0 ] && ! grep -q psql "$CMDS"'

# (k) lần trước nạp hỏng rồi có lời mới: file giữ cả lời cũ lẫn lời mới, không lặp dòng.
echo "INSERT INTO cu" > "$AI_FILE"; run; run
check "xuất lời mới không làm mất lời cũ" '[ "$(grep -c "INSERT INTO cu" "$AI_FILE")" = 1 ] && [ "$(grep -c moi "$AI_FILE")" = 1 ]'

# (l) không ghi được file: chỉ cảnh báo, vẫn đặt lại.
printf '#!/bin/sh\nexit 1\n' | tee "$tmp/bin/mv" > "$tmp/bin/rm"; chmod +x "$tmp/bin/mv" "$tmp/bin/rm"
: > "$CMDS"; ENV_FILE="$tmp/env-demo" "$script" --force > "$tmp/out" 2>&1; code=$?
/usr/bin/rm -f "$tmp/bin/mv" "$tmp/bin/rm"; hash -r
check "không ghi được file vẫn đặt lại xong" '[ "$code" = 0 ] && grep -q "up -d" "$CMDS"'
check "không ghi được file thì cảnh báo" 'grep -q "CẢNH BÁO" "$tmp/out"'

[ "$fails" = 0 ] && echo "Tất cả đạt." || { echo "$fails mục hỏng."; exit 1; }
