#!/usr/bin/env bash
# Kiểm deploy/demo-mark.sh với docker giả, không đụng máy thật. Chạy: deploy/test/demo-mark-test.sh
# Phần SQL được DemoMarkSqlIT chạy trên database thật.
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
script="$here/../demo-mark.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/bin"
cat > "$tmp/bin/docker" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$CMDS"
case " $* " in *" psql "*) cat >> "$STDIN" ;; esac
exit 0
FAKE
chmod +x "$tmp/bin/docker"
export PATH="$tmp/bin:$PATH" CMDS="$tmp/cmds" STDIN="$tmp/stdin"
printf 'DB_USER=campusstay\nSPRING_PROFILES_ACTIVE=demo\n' > "$tmp/env-demo"
printf 'DB_USER=campusstay\nSPRING_PROFILES_ACTIVE=prod\n' > "$tmp/env-prod"
fails=0
check() { if eval "$2"; then echo "ĐẠT: $1"; else echo "HỎNG: $1"; fails=$((fails + 1)); fi; }

# (a) .env không bật profile demo: từ chối, không gọi docker.
: > "$CMDS"
ENV_FILE="$tmp/env-prod" "$script" > /dev/null 2>&1; code=$?
check "không phải demo thì thoát 1" '[ "$code" = 1 ]'
check "không phải demo thì không gọi docker" '[ ! -s "$CMDS" ]'

# (b) mốc sai định dạng: thoát 2, không gọi docker.
for bad in "03/11/2026 08:00" "2026-11-03" "2026-11-03 08:00'; DROP TABLE x; --"; do
  : > "$CMDS"
  ENV_FILE="$tmp/env-demo" "$script" --moc "$bad" > /dev/null 2>&1; code=$?
  check "mốc '$bad' bị từ chối (thoát 2)" '[ "$code" = 2 ]'
  check "mốc '$bad' không gọi docker" '[ ! -s "$CMDS" ]'
done

# (c) mặc định: dừng backend (tác vụ mỗi phút không chạy xen), psql nhận mốc 03/11 08:00 rồi file SQL, bật lại backend.
: > "$CMDS"; : > "$STDIN"
ENV_FILE="$tmp/env-demo" "$script" > "$tmp/out-c" 2>&1; code=$?
check "chạy đúng thì thoát 0" '[ "$code" = 0 ]'
check "psql nhận mốc mặc định" 'grep -qx "SET campusstay.moc = '"'"'2026-11-03 08:00'"'"';" "$STDIN"'
check "psql nhận file SQL" 'grep -q "RAISE EXCEPTION" "$STDIN"'
check "psql dừng khi lỗi" 'grep -q "ON_ERROR_STOP=1" "$CMDS"'
check "dừng backend trước psql" '[ "$(grep -n "stop backend" "$CMDS" | cut -d: -f1)" -lt "$(grep -n psql "$CMDS" | cut -d: -f1)" ]'
check "bật backend sau psql" '[ "$(grep -nw "start backend" "$CMDS" | cut -d: -f1)" -gt "$(grep -n psql "$CMDS" | cut -d: -f1)" ]'

# (d) mốc tùy chọn.
: > "$CMDS"; : > "$STDIN"
ENV_FILE="$tmp/env-demo" "$script" --moc "2026-11-04 09:30" > /dev/null 2>&1
check "psql nhận mốc tùy chọn" 'grep -qx "SET campusstay.moc = '"'"'2026-11-04 09:30'"'"';" "$STDIN"'

# (e) psql lỗi (đã tua giờ): thoát khác 0, backend vẫn được bật lại với giờ cũ.
cat > "$tmp/bin/docker" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$CMDS"
case " $* " in *" psql "*) cat > /dev/null; echo "ERROR: Giờ demo đã được tua" >&2; exit 3 ;; esac
exit 0
FAKE
: > "$CMDS"
ENV_FILE="$tmp/env-demo" "$script" > /dev/null 2>&1; code=$?
check "psql lỗi thì thoát khác 0" '[ "$code" != 0 ]'
check "psql lỗi thì vẫn bật lại backend" 'grep -qw "start backend" "$CMDS"'

[ "$fails" = 0 ] && echo "Tất cả đạt." || { echo "$fails mục hỏng."; exit 1; }
