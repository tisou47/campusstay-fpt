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
case " $* " in *" up "*) if [ -f "$FAIL_UP_ONCE" ]; then rm -f "$FAIL_UP_ONCE"; exit 1; fi ;; esac
exit 0
FAKE
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH" CMDS="$tmp/cmds" FAIL_UP_ONCE="$tmp/fail-up" LOG_FILE="$tmp/demo-reset.log"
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
printf 'SPRING_PROFILES_ACTIVE="prod, demo"\n' > "$tmp/env-quoted"
: > "$CMDS"
ENV_FILE="$tmp/env-quoted" "$script" --force > /dev/null 2>&1
check "profile có nháy, khoảng trắng vẫn nhận là demo" 'grep -q "up -d" "$CMDS"'

[ "$fails" = 0 ] && echo "Tất cả đạt." || { echo "$fails mục hỏng."; exit 1; }
