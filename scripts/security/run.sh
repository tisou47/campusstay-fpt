#!/usr/bin/env bash
# Kiểm thử bảo mật CampusStay (đặc tả lát 19 mục 4, lát 22 mục 7). Mỗi mục in một dòng:
#   ĐẠT <mã> <lý do> | KHÔNG ĐẠT <mã> <lý do> | BỎ QUA <mã> <lý do>
# Mã thoát 1 nếu có KHÔNG ĐẠT. Không phá dữ liệu, không làm sập, không quét lỗ hổng tự động.
# Cách dùng và biến môi trường: scripts/security/README.md.
set -uo pipefail

BASE=${1:?Dùng: scripts/security/run.sh <base-url>, ví dụ http://localhost:8080}
BASE=${BASE%/}
API="$BASE/api/v1"
: "${ADMIN_EMAIL:?Đặt ADMIN_EMAIL (tài khoản SUPER_ADMIN)}"
: "${ADMIN_PASSWORD:?Đặt ADMIN_PASSWORD}"
STUDENT_A=${STUDENT_A:-}
STUDENT_B=${STUDENT_B:-}
OTP_SOURCE=${OTP_SOURCE:-mailpit}
MAILPIT=${MAILPIT:-http://localhost:8025}
CHECK_INFRA=${CHECK_INFRA:-0}
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

failed=0
pass() { echo "ĐẠT $1 $2"; }
fail() { echo "KHÔNG ĐẠT $1 $2"; failed=1; }
skip() { echo "BỎ QUA $1 $2"; }
# expect <mã> <mô tả> <mã HTTP thật> <mã HTTP mong đợi...>
expect() {
  local id=$1 what=$2 got=$3; shift 3
  for want in "$@"; do [ "$got" = "$want" ] && { pass "$id" "$what: $got"; return 0; }; done
  fail "$id" "$what: được $got, mong đợi $*"; return 1
}

# --- HTTP và JSON (không cần jq: chỉ lấy vài trường đơn giản) ---
# call METHOD PATH [TOKEN] [BODY] → in mã HTTP, thân trả về ở $TMP/body
call() {
  local method=$1 path=$2 token=${3:-} body=${4:-}
  local args=(-s -o "$TMP/body" -w '%{http_code}' -X "$method")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H 'Content-Type: application/json' --data-binary "$body")
  curl "${args[@]}" "$API$path"
}
body() { cat "$TMP/body"; }
# field NAME: giá trị chuỗi hoặc số đầu tiên của "NAME" trong thân trả về
field() { tr -d '\n' < "$TMP/body" | grep -o "\"$1\":\(\"[^\"]*\"\|[0-9-]*\|true\|false\)" | head -1 | sed -E "s/^\"$1\"://; s/^\"//; s/\"$//"; }

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
unb64url() { local s; s=$(tr -- '-_' '+/'); while [ $(( ${#s} % 4 )) -ne 0 ]; do s="$s="; done; echo "$s" | openssl base64 -d -A; }

# --- Thư và OTP qua Mailpit (máy dev) ---
mail_text() { # mail_text EMAIL → nội dung thư mới nhất gửi tới EMAIL
  local id
  for _ in $(seq 1 20); do
    id=$(curl -s "$MAILPIT/api/v1/search?query=to:$1&limit=1" | grep -o '"ID":"[^"]*"' | head -1 | cut -d'"' -f4)
    [ -n "$id" ] && break
    sleep 0.5
  done
  [ -n "$id" ] && curl -s "$MAILPIT/api/v1/message/$id" | grep -o '"Text":"[^"]*"' | head -1 | cut -d'"' -f4
}
clear_mail() { curl -s -X DELETE "$MAILPIT/api/v1/search?query=to:$1" -o /dev/null; }

student_email() { # MSSV → email, đọc bằng token quản trị
  call GET "/admin/students?q=$1&size=1" "$ADMIN" >/dev/null
  field email
}

otp_login() { # otp_login MSSV → in accessToken (rỗng nếu không được)
  local email code
  email=$(student_email "$1")
  [ -z "$email" ] && return 1
  clear_mail "$email"
  call POST /auth/otp/request "" "{\"studentCode\":\"$1\"}" >/dev/null
  code=$(mail_text "$email" | grep -o '[0-9]\{6\}' | head -1)
  [ -z "$code" ] && return 1
  call POST /auth/otp/verify "" "{\"studentCode\":\"$1\",\"code\":\"$code\"}" >/dev/null
  field accessToken
}

login() { call POST /auth/login "" "{\"email\":\"$1\",\"password\":\"$2\"}"; }

# new_staff ROLE → tạo tài khoản LT, đổi mật khẩu tạm; đặt NEW_ID, NEW_EMAIL, NEW_PASSWORD, NEW_TOKEN.
new_staff() {
  NEW_EMAIL="lt-$(echo "$1" | tr 'A-Z_' 'a-z-')-$(date +%s%N | tail -c 7)@campusstay.test"
  clear_mail "$NEW_EMAIL"
  call POST /admin/accounts "$ADMIN" "{\"email\":\"$NEW_EMAIL\",\"fullName\":\"Kiểm thử bảo mật\",\"roles\":[\"$1\"]}" >/dev/null
  NEW_ID=$(field id)
  local temp
  temp=$(mail_text "$NEW_EMAIL" | grep -o 'Mật khẩu tạm: [^\\ ]*' | head -1 | sed 's/Mật khẩu tạm: //')
  login "$NEW_EMAIL" "$temp" >/dev/null
  TEMP_TOKEN=$(field accessToken)
  TEMP_PASSWORD=$temp
  NEW_PASSWORD="Lt-$(openssl rand -hex 8)"
  call POST /auth/change-password "$TEMP_TOKEN" "{\"currentPassword\":\"$temp\",\"newPassword\":\"$NEW_PASSWORD\"}" >/dev/null
  NEW_TOKEN=$(field accessToken)
}

# ================================ Chuẩn bị ================================
login "$ADMIN_EMAIL" "$ADMIN_PASSWORD" >/dev/null
ADMIN=$(field accessToken)
[ -z "$ADMIN" ] && { echo "Không đăng nhập được bằng ADMIN_EMAIL: $(body)" >&2; exit 2; }

STAFF=""; ACCOUNTANT=""
if [ "$OTP_SOURCE" = mailpit ]; then
  new_staff DORM_STAFF; STAFF=$NEW_TOKEN
  new_staff ACCOUNTANT; ACCOUNTANT=$NEW_TOKEN
fi

# ================================ Đăng nhập ================================
group_login() {
  # Token giả: lấy phần thân của token quản trị thật, đổi chữ ký hoặc thuật toán.
  local header payload sig
  IFS=. read -r header payload sig <<< "$ADMIN"
  # Đổi ký tự đầu của chữ ký (ký tự cuối có thể chỉ mang bit đệm).
  local flipped
  if [ "${sig:0:1}" = A ]; then flipped="B${sig:1}"; else flipped="A${sig:1}"; fi
  expect DN-CHU-KY "token sai chữ ký" "$(call GET /auth/me "$header.$payload.$flipped")" 401
  local none
  none=$(printf '{"alg":"none","typ":"JWT"}' | b64url)
  expect DN-ALG-NONE "token alg none" "$(call GET /auth/me "$none.$payload.")" 401
  if [ -n "${JWT_SECRET:-}" ]; then
    local old exp_payload signed
    old=$(echo "$payload" | unb64url | sed -E 's/"exp":[0-9]+/"exp":1700000000/')
    exp_payload=$(printf '%s' "$old" | b64url)
    signed=$(printf '%s' "$header.$exp_payload" | openssl dgst -sha256 -hmac "$JWT_SECRET" -binary | b64url)
    expect DN-HET-HAN "token hết hạn, chữ ký đúng" "$(call GET /auth/me "$header.$exp_payload.$signed")" 401
  else
    skip DN-HET-HAN "cần JWT_SECRET để ký token hết hạn"
  fi

  if [ -n "$STUDENT_A" ] && [ "$OTP_SOURCE" = mailpit ]; then
    local email code
    email=$(student_email "$STUDENT_A")
    clear_mail "$email"
    call POST /auth/otp/request "" "{\"studentCode\":\"$STUDENT_A\"}" >/dev/null
    code=$(mail_text "$email" | grep -o '[0-9]\{6\}' | head -1)
    local wrong=$(( (10#${code:-0} + 1) % 1000000 ))
    for _ in 1 2 3 4 5; do
      call POST /auth/otp/verify "" "{\"studentCode\":\"$STUDENT_A\",\"code\":\"$(printf %06d $wrong)\"}" >/dev/null
    done
    expect DN-OTP-5-LAN "mã đúng sau 5 lần sai" \
      "$(call POST /auth/otp/verify "" "{\"studentCode\":\"$STUDENT_A\",\"code\":\"$code\"}")" 401
  else
    skip DN-OTP-5-LAN "cần STUDENT_A và OTP_SOURCE=mailpit"
  fi

  # Lỗi 16: hai câu trả lời giống hệt nhau (thời gian được test tích hợp OtpTimingIT kiểm bằng số lần băm).
  call POST /auth/otp/request "" '{"studentCode":"ZZ000000"}' > "$TMP/c1"; cp "$TMP/body" "$TMP/b1"
  if [ -n "$STUDENT_B" ]; then
    call POST /auth/otp/request "" "{\"studentCode\":\"$STUDENT_B\"}" > "$TMP/c2"
    if [ "$(cat "$TMP/c1")" = "$(cat "$TMP/c2")" ] && cmp -s "$TMP/b1" "$TMP/body"; then
      pass DN-OTP-MSSV "xin OTP: MSSV có và không có trả lời giống nhau ($(cat "$TMP/c1"))"
    else
      fail DN-OTP-MSSV "MSSV có: $(cat "$TMP/c2") $(body); không có: $(cat "$TMP/c1") $(cat "$TMP/b1")"
    fi
  else
    skip DN-OTP-MSSV "cần STUDENT_B"
  fi
}

# ================================ Phân quyền ================================
ADMIN_GETS=(/admin/students /admin/accounts /admin/audit-log /admin/rooms /admin/buildings /admin/room-types /admin/terms
  /admin/settings /admin/payments/transactions /admin/refunds /admin/refund-queue /admin/damage-charges /admin/front-desk
  /admin/inspection-items /admin/forced-checkouts /admin/upcoming-no-shows /dashboard/revenue /dashboard/debts)

group_roles() {
  local bad=""
  for p in "${ADMIN_GETS[@]}"; do
    local c; c=$(call GET "$p")
    [ "$c" = 401 ] || bad="$bad $p=$c"
  done
  [ -z "$bad" ] && pass PQ-KHONG-TOKEN "${#ADMIN_GETS[@]} API quản trị đều 401 khi không có token" || fail PQ-KHONG-TOKEN "không 401:$bad"

  if [ -n "${A_TOKEN:-}" ]; then
    bad=""
    for p in "${ADMIN_GETS[@]}"; do
      local c; c=$(call GET "$p" "$A_TOKEN")
      [ "$c" = 403 ] || bad="$bad $p=$c"
    done
    [ -z "$bad" ] && pass PQ-TOKEN-SV "${#ADMIN_GETS[@]} API quản trị đều 403 với token sinh viên" || fail PQ-TOKEN-SV "không 403:$bad"
  else
    skip PQ-TOKEN-SV "cần STUDENT_A"
  fi

  if [ -n "$STAFF" ]; then
    bad=""
    for p in /dashboard/revenue /dashboard/debts /dashboard/debts.csv /admin/refund-queue.csv; do
      local c; c=$(call GET "$p" "$STAFF")
      [ "$c" = 403 ] || bad="$bad $p=$c"
    done
    [ -z "$bad" ] && pass PQ-QUAY-TIEN "nhân viên quầy không xem được doanh thu, công nợ, file hoàn tiền" || fail PQ-QUAY-TIEN "không 403:$bad"
  else
    skip PQ-QUAY-TIEN "cần OTP_SOURCE=mailpit để tạo tài khoản quầy"
  fi

  if [ -n "$ACCOUNTANT" ]; then
    # id không có thật: nếu phân quyền hỏng thì 404, không xóa gì.
    expect PQ-KT-PHONG "kế toán xóa phòng" "$(call DELETE /admin/rooms/999999999 "$ACCOUNTANT")" 403
    expect PQ-KT-PHONG-SUA "kế toán đổi trạng thái phòng" \
      "$(call PATCH /admin/beds/999999999 "$ACCOUNTANT" '{"status":"MAINTENANCE"}')" 403
  else
    skip PQ-KT-PHONG "cần OTP_SOURCE=mailpit để tạo tài khoản kế toán"
  fi
}

# ================================ Dữ liệu người khác ================================
group_others() {
  if [ -z "${A_TOKEN:-}" ] || [ -z "${B_TOKEN:-}" ]; then
    skip DL "cần STUDENT_A, STUDENT_B và OTP_SOURCE=mailpit"
    return
  fi
  local inv booking insp photo
  call GET /me/invoices "$B_TOKEN" >/dev/null; inv=$(field id)
  call GET /me/stays "$B_TOKEN" >/dev/null; booking=$(field bookingId); [ -z "$booking" ] && booking=$(field id)
  call GET /me/inspections "$B_TOKEN" >/dev/null; insp=$(field id)
  if [ -n "$insp" ]; then
    call GET "/me/inspections/$insp" "$B_TOKEN" >/dev/null
    photo=$(tr -d '\n' < "$TMP/body" | grep -o '[0-9a-f]\{8\}-[0-9a-f]\{4\}-[0-9a-f]\{4\}-[0-9a-f]\{4\}-[0-9a-f]\{12\}' | head -1)
  fi
  # Đối chứng: B đọc được của mình, nên A bị 403/404 là do phân quyền chứ không phải id sai.
  [ -n "$inv" ] && [ "$(call GET "/me/invoices/$inv" "$B_TOKEN")" != 200 ] && inv=""
  [ -n "$insp" ] && [ "$(call GET "/me/inspections/$insp" "$B_TOKEN")" != 200 ] && insp=""
  [ -n "$booking" ] && [ "$(call GET "/me/bookings/$booking/inspections" "$B_TOKEN")" != 200 ] && booking=""
  if [ -n "$inv" ]; then expect DL-HOA-DON "A đọc hóa đơn $inv của B" "$(call GET "/me/invoices/$inv" "$A_TOKEN")" 403 404
  else skip DL-HOA-DON "B chưa có hóa đơn"; fi
  if [ -n "$booking" ]; then
    expect DL-BANG-KE "A đọc bảng kê đơn $booking của B" "$(call GET "/me/bookings/$booking/settlement" "$A_TOKEN")" 403 404
    expect DL-DON "A đọc biên bản theo đơn $booking của B" "$(call GET "/me/bookings/$booking/inspections" "$A_TOKEN")" 403 404
    expect DL-HOAN "A đọc tiến độ hoàn của đơn $booking" "$(call GET "/me/bookings/$booking/refund-progress" "$A_TOKEN")" 403 404
  else skip DL-DON "B chưa có đơn ở"; fi
  if [ -n "$insp" ]; then expect DL-BIEN-BAN "A đọc biên bản $insp của B" "$(call GET "/me/inspections/$insp" "$A_TOKEN")" 403 404
  else skip DL-BIEN-BAN "B chưa có biên bản"; fi
  if [ -n "$photo" ]; then expect DL-ANH "A tải ảnh $photo của B" "$(call GET "/files/$photo" "$A_TOKEN")" 403 404
  else skip DL-ANH "biên bản của B chưa có ảnh"; fi
  # Mã cửa: API không nhận id, chỉ trả phòng của chính người gọi.
  call GET /me/door-code "$A_TOKEN" > "$TMP/ca"; cp "$TMP/body" "$TMP/da"
  call GET /me/door-code "$B_TOKEN" > "$TMP/cb"
  if [ "$(cat "$TMP/ca")" = 200 ] && [ "$(cat "$TMP/cb")" = 200 ] && cmp -s "$TMP/da" "$TMP/body"; then
    fail DL-MA-CUA "A và B thấy cùng một mã cửa (cùng phòng?) — kiểm tay"
  else
    pass DL-MA-CUA "API mã cửa không nhận id; A: $(cat "$TMP/ca"), B: $(cat "$TMP/cb")"
  fi
}

# ================================ Đầu vào ================================
group_input() {
  local uploader=${STAFF:-}
  if [ -n "$uploader" ]; then
    # Đường dẫn tương đối: curl bản Windows không đọc được /tmp của Git Bash.
    printf 'day khong phai anh' > "$TMP/fake.jpg"
    head -c $((6 * 1024 * 1024)) /dev/zero > "$TMP/big.jpg"
    upload() { (cd "$TMP" && curl -s -o body -w '%{http_code}' -H "Authorization: Bearer $uploader" -F "file=@$1;type=image/jpeg" "$API/admin/files"); }
    expect DV-ANH-GIA "tải file chữ đổi đuôi .jpg" "$(upload fake.jpg)" 422 400
    expect DV-QUA-5MB "tải file 6 MB" "$(upload big.jpg)" 413 422 400
  else
    skip DV-ANH "cần tài khoản quầy"
  fi
  skip DV-MA-BAM "ảnh sai mã băm: kiểm bằng test tích hợp (FileStorage), cần sửa file trên đĩa máy chủ"

  local c
  c=$(call GET "/admin/students?q=%27%20OR%201%3D1--&size=5" "$ADMIN")
  if [ "$c" = 200 ] && [ "$(field total)" = 0 ]; then pass DV-SQL "ô tìm kiếm nhận ' OR 1=1--: 200, 0 kết quả"
  else fail DV-SQL "ô tìm kiếm với ' OR 1=1--: $c $(field total)"; fi
  c=$(call GET "/admin/students?q=%3Cscript%3Ealert(1)%3C%2Fscript%3E" "$ADMIN")
  expect DV-SCRIPT "ô tìm kiếm nhận <script>" "$c" 200
  skip DV-KHIEU-NAI "lý do khiếu nại có script: cần đơn đang chờ quyết toán; web hiển thị bằng React (tự thoát ký tự)"
  skip DV-CSV "ô công thức trong CSV: kiểm bằng test đơn vị CsvCells (thêm dấu ' trước = + - @)"

  c=$(call GET "/admin/students?page=abc" "$ADMIN")
  if grep -q 'Exception\|at vn\.\|at org\.' "$TMP/body"; then fail DV-VET-LOI "lỗi trả vết ngăn xếp: $(body | head -c 200)"
  else pass DV-VET-LOI "tham số sai ($c) không lộ vết lỗi"; fi
}

# ================================ Webhook ================================
group_webhook() {
  local wh=/payments/webhook/sepay body='{"id":1,"transferAmount":1000,"content":"LT kiem thu","transferType":"in"}'
  expect WH-KHONG-KHOA "webhook không khóa" "$(call POST $wh "" "$body")" 401
  expect WH-SAI-KHOA "webhook sai khóa" "$(curl -s -o "$TMP/body" -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
    -H 'Authorization: Apikey sai-khoa' --data-binary "$body" "$API$wh")" 401
  if [ -n "${SEPAY_KEY:-}" ]; then
    local tx="99$(date +%s)" first second
    body="{\"id\":$tx,\"gateway\":\"LT\",\"transferAmount\":1000,\"content\":\"LT kiem thu trung\",\"transferType\":\"in\",\"referenceCode\":\"LT$tx\"}"
    for n in 1 2; do
      curl -s -o /dev/null -X POST -H 'Content-Type: application/json' -H "Authorization: Apikey $SEPAY_KEY" \
        --data-binary "$body" "$API$wh"
    done
    call GET "/admin/payments/transactions?q=LT$tx" "$ADMIN" >/dev/null
    local count; count=$(tr -d '\n' < "$TMP/body" | grep -o "LT$tx" | wc -l)
    [ "$count" -le 2 ] && [ "$(tr -d '\n' < "$TMP/body" | grep -o '"id":' | wc -l)" -le 1 ] \
      && pass WH-TRUNG "gửi trùng giao dịch $tx chỉ ghi một lần" || fail WH-TRUNG "giao dịch $tx: $(body | head -c 300)"
  else
    skip WH-TRUNG "cần SEPAY_KEY"
  fi
}

# ================================ Hạ tầng (chỉ trên VPS) ================================
group_infra() {
  if [ "$CHECK_INFRA" != 1 ]; then
    skip HT "CHECK_INFRA=1 mới chạy (cần nginx, Cloudflare, VPS); máy dev gọi thẳng backend"
    skip DN-429 "giới hạn tần suất là của nginx, cần CHECK_INFRA=1"
    return
  fi
  local host=${HOST_IP:?Đặt HOST_IP: IP công khai của VPS}
  local open=""
  for p in 80 443 5432 8080 8025 1025; do
    timeout 3 bash -c "</dev/tcp/$host/$p" 2>/dev/null && open="$open $p"
  done
  [ -z "$open" ] && pass HT-CONG "IP $host không mở cổng web, DB, Mailpit" || fail HT-CONG "cổng mở:$open"
  timeout 3 bash -c "</dev/tcp/$host/22" 2>/dev/null && pass HT-SSH "cổng 22 mở" || skip HT-SSH "cổng 22 đóng với máy này"
  local h; h=$(curl -sI "$BASE/")
  local miss=""
  for want in 'x-content-type-options: nosniff' 'x-frame-options: DENY' 'referrer-policy:'; do
    echo "$h" | grep -qi "$want" || miss="$miss [$want]"
  done
  [ -z "$miss" ] && pass HT-HEADER "đủ header bảo mật" || fail HT-HEADER "thiếu$miss"
  echo "$h" | grep -qiE '^server: .*[0-9]' && fail HT-PHIEN-BAN "header Server lộ phiên bản" || pass HT-PHIEN-BAN "không lộ phiên bản"
  expect HT-SWAGGER "Swagger" "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/v3/api-docs")" 404
  local bad=""
  for p in /backup /backups/ /db.sql /campusstay.dump /.env; do
    curl -s "$BASE$p" -o "$TMP/bk"
    grep -qiE 'PGDMP|CREATE TABLE|JWT_SECRET' "$TMP/bk" && bad="$bad $p"
  done
  [ -z "$bad" ] && pass HT-SAO-LUU "không tải được bản sao lưu, .env qua web" || fail HT-SAO-LUU "tải được:$bad"
  local codes="" n
  for n in $(seq 1 12); do codes="$codes $(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
    --data-binary '{"email":"lt-429@campusstay.test","password":"sai"}' "$API/auth/login")"; done
  [[ "$codes" == *429* ]] && pass DN-429 "12 lần đăng nhập liền nhau có 429" || fail DN-429 "không có 429:$codes"
  expect DN-IP-GIA "đổi X-Forwarded-For, X-Real-IP vẫn 429" "$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
    -H "X-Forwarded-For: 203.0.113.$((RANDOM % 250))" -H "X-Real-IP: 203.0.113.9" \
    --data-binary '{"email":"lt-429@campusstay.test","password":"sai"}' "$API/auth/login")" 429
  # Cloudflare tự chặn yêu cầu có sẵn CF-Connecting-IP (403, mã lỗi 1000) trước khi tới nginx: cũng là không né được.
  local cf; cf=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
    -H "CF-Connecting-IP: 203.0.113.$((RANDOM % 250))" \
    --data-binary '{"email":"lt-429@campusstay.test","password":"sai"}' "$API/auth/login")
  [ "$cf" = 429 ] || [ "$cf" = 403 ] && pass DN-IP-GIA-CF "giả CF-Connecting-IP: $cf" || fail DN-IP-GIA-CF "giả CF-Connecting-IP: được $cf, mong đợi 429 hoặc 403"
}

# ================================ Nhật ký ================================
group_audit() {
  local c; c=$(call POST /admin/audit-log/check "$ADMIN")
  if [ "$c" = 200 ] && [ "$(field passed)" = true ]; then pass NK-CHUOI "kiểm tra chuỗi nhật ký: đạt"
  else fail NK-CHUOI "kiểm tra chuỗi: $c $(body | head -c 200)"; fi
  skip NK-SUA-LEN "sửa lén một dòng cần quyền vào database: cảnh demo bước 12 và AuditChainIT"
}

# ================================ Tài khoản (lát 22) ================================
group_accounts() {
  [ "$OTP_SOURCE" = mailpit ] || { skip TK "cần OTP_SOURCE=mailpit (thư mật khẩu tạm)"; return; }
  local bad="" t
  for t in "$STAFF" "$ACCOUNTANT" "${A_TOKEN:-}"; do
    [ -z "$t" ] && continue
    local c; c=$(call GET /admin/accounts "$t"); [ "$c" = 403 ] || bad="$bad $c"
    c=$(call POST /admin/accounts "$t" '{"email":"lt-x@campusstay.test","fullName":"x","roles":["SUPER_ADMIN"]}'); [ "$c" = 403 ] || bad="$bad $c"
  done
  [ -z "$bad" ] && pass TK-QUYEN "quầy, kế toán, sinh viên gọi API tài khoản đều 403" || fail TK-QUYEN "không 403:$bad"

  call GET /auth/me "$ADMIN" >/dev/null
  local me; me=$(field id)
  expect TK-TU-KHOA "quản trị tự khóa mình" "$(call POST "/admin/accounts/$me/lock" "$ADMIN")" 422
  call GET /admin/accounts "$ADMIN" >/dev/null
  local admins; admins=$(tr -d '\n' < "$TMP/body" | grep -o '"roles":\[[^]]*SUPER_ADMIN[^]]*\],"enabled":true' | wc -l)
  if [ "$admins" -eq 1 ]; then
    expect TK-QUAN-TRI-CUOI "bỏ vai trò quản trị của quản trị cuối cùng" \
      "$(call PATCH "/admin/accounts/$me" "$ADMIN" '{"roles":["DORM_MANAGER"]}')" 422
  else
    skip TK-QUAN-TRI-CUOI "đang có $admins quản trị mở; không thử bỏ vai trò để khỏi đổi dữ liệu thật"
  fi

  # Token mật khẩu tạm: đặt lại mật khẩu cho một tài khoản LT mới rồi đăng nhập bằng mật khẩu tạm.
  new_staff DORM_STAFF
  call POST "/admin/accounts/$NEW_ID/reset-password" "$ADMIN" >/dev/null
  local temp
  sleep 0.5
  temp=$(mail_text "$NEW_EMAIL" | grep -o 'Mật khẩu tạm: [^\\ ]*' | head -1 | sed 's/Mật khẩu tạm: //')
  login "$NEW_EMAIL" "$temp" >/dev/null
  local pcr; pcr=$(field accessToken)
  local me_code admin_code file_code
  me_code=$(call GET /auth/me "$pcr")
  admin_code=$(call GET /admin/students "$pcr"); local code1; code1=$(field code)
  file_code=$(call GET /files/00000000-0000-0000-0000-000000000000 "$pcr")
  if [ "$me_code" = 200 ] && [ "$admin_code" = 403 ] && [ "$code1" = PASSWORD_CHANGE_REQUIRED ] && [ "$file_code" = 403 ]; then
    pass TK-MAT-KHAU-TAM "token mật khẩu tạm: me 200, API khác 403 PASSWORD_CHANGE_REQUIRED"
  else
    fail TK-MAT-KHAU-TAM "me=$me_code admin=$admin_code ($code1) files=$file_code"
  fi
}

# ================================ Phiên (lát 22) ================================
group_sessions() {
  [ "$OTP_SOURCE" = mailpit ] || { skip PH "cần OTP_SOURCE=mailpit"; return; }
  new_staff DORM_STAFF
  local id=$NEW_ID tok=$NEW_TOKEN
  call POST "/admin/accounts/$id/lock" "$ADMIN" >/dev/null
  call POST "/admin/accounts/$id/unlock" "$ADMIN" >/dev/null
  expect PH-KHOA-MO "token cũ sau khóa rồi mở" "$(call GET /auth/me "$tok")" 401

  login "$NEW_EMAIL" "$NEW_PASSWORD" >/dev/null; tok=$(field accessToken)
  call PATCH "/admin/accounts/$id" "$ADMIN" '{"roles":["ACCOUNTANT"]}' >/dev/null
  expect PH-VAI-TRO "token cũ sau đổi vai trò" "$(call GET /auth/me "$tok")" 401

  login "$NEW_EMAIL" "$NEW_PASSWORD" >/dev/null; tok=$(field accessToken)
  local other; other=$tok
  local next="Lt-$(openssl rand -hex 8)"
  call POST /auth/change-password "$tok" "{\"currentPassword\":\"$NEW_PASSWORD\",\"newPassword\":\"$next\"}" >/dev/null
  local fresh; fresh=$(field accessToken)
  expect PH-DOI-MAT-KHAU "token cũ sau đổi mật khẩu" "$(call GET /auth/me "$other")" 401
  expect PH-TOKEN-MOI "token mới trả về khi đổi mật khẩu" "$(call GET /auth/me "$fresh")" 200

  call POST /auth/logout-all "$fresh" >/dev/null
  expect PH-DANG-XUAT "token sau đăng xuất mọi máy" "$(call GET /auth/me "$fresh")" 401
  # Dọn: khóa tài khoản LT (không xóa được tài khoản).
  call POST "/admin/accounts/$id/lock" "$ADMIN" >/dev/null
}

# ================================ Chạy ================================
A_TOKEN=""; B_TOKEN=""
group_login
if [ -n "$STUDENT_A" ] && [ -n "$STUDENT_B" ] && [ "$OTP_SOURCE" = mailpit ]; then
  # Mã của A vừa bị khóa ở DN-OTP-5-LAN; xin mã mới phải cách 60 giây.
  sleep 61
  A_TOKEN=$(otp_login "$STUDENT_A")
  B_TOKEN=$(otp_login "$STUDENT_B")
  [ -z "$A_TOKEN" ] && echo "Không lấy được token của $STUDENT_A" >&2
  [ -z "$B_TOKEN" ] && echo "Không lấy được token của $STUDENT_B" >&2
fi
group_roles
group_others
group_input
group_webhook
group_audit
group_accounts
group_sessions
group_infra
# Tài khoản LT dùng để thử quyền: khóa lại sau khi chạy.
if [ "$OTP_SOURCE" = mailpit ]; then
  call GET /admin/accounts "$ADMIN" >/dev/null
  for id in $(tr -d '\n' < "$TMP/body" | grep -o '"id":[0-9]*,"email":"lt-[^"]*@campusstay.test","fullName":"[^"]*","roles":\[[^]]*\],"enabled":true' | grep -o '^"id":[0-9]*' | cut -d: -f2); do
    call POST "/admin/accounts/$id/lock" "$ADMIN" >/dev/null
  done
fi
exit $failed
