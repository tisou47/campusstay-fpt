"""Ký token đăng nhập cho sinh viên kiểm thử tải LT% (lát 12, đặc tả §4.2). Chỉ thư viện chuẩn.

Chạy TRÊN VPS, trong /opt/campusstay, qua stdin của ssh để JWT_SECRET không rời máy chủ và token
không nằm trên đĩa VPS:
    ssh vps 'cd /opt/campusstay && python3 -' < loadtest/mint-tokens.py > loadtest/out/tokens.json
In ra stdout một mảng JSON token, theo thứ tự student_code (LT00001, LT00002, ...: lẻ nam, chẵn nữ).
Token giống JwtService: HS256, sub = users.id, roles = ["STUDENT"], ver = users.token_version, hạn 1 giờ,
khóa = JWT_SECRET (UTF-8).

Tùy chọn: --env-file (mặc định .env), --compose (lệnh docker compose, mặc định theo docker-compose.prod.yml),
--ttl (giây, mặc định 3600), --self-test,
--staff (lát 19: chỉ in một token DORM_STAFF của nhân viên ảo lt-staff@loadtest.invalid),
--manager (lát 33: chỉ in một token DORM_MANAGER của quản lý ảo lt-manager@loadtest.invalid).
"""
import argparse
import base64
import hashlib
import hmac
import json
import shlex
import subprocess
import sys
import time


def b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def sign(secret: bytes, sub: str, now: int, ttl: int = 3600, role: str = "STUDENT", ver: int = 0) -> str:
    header = b64(json.dumps({"alg": "HS256"}, separators=(",", ":")).encode())
    payload = b64(json.dumps({"sub": sub, "iat": now, "exp": now + ttl, "roles": [role], "ver": ver},
                             separators=(",", ":")).encode())
    mac = hmac.new(secret, f"{header}.{payload}".encode(), hashlib.sha256).digest()
    return f"{header}.{payload}.{b64(mac)}"


def env_value(path: str, key: str) -> str:
    value = None
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith(key + "="):
                value = line.rstrip("\r\n").split("=", 1)[1]  # dòng cuối thắng, như backup.sh
    if not value:
        sys.exit(f"Thiếu {key} trong {path}")
    return value


def self_test() -> None:
    got = sign(b"0123456789abcdef0123456789abcdef", "42", 1_800_000_000, ver=3)
    # Vector tính độc lập bằng openssl dgst -sha256 -hmac.
    expected = ("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI0MiIsImlhdCI6MTgwMDAwMDAwMCwiZXhwIjoxODAwMDAzNjAwLCJyb2xlcyI6WyJTVFVERU5UIl0sInZlciI6M30."
                "r9SAEG85xeCxI_wWaN6Fe6VSAEMHhd33io5EAUn32u8")
    if got != expected:
        sys.exit(f"Self-test SAI:\n{got}")
    print("OK")


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--env-file", default=".env")
    p.add_argument("--compose", default=None)
    p.add_argument("--ttl", type=int, default=3600)
    p.add_argument("--self-test", action="store_true")
    p.add_argument("--staff", action="store_true")
    p.add_argument("--manager", action="store_true")
    a = p.parse_args()
    if a.self_test:
        self_test()
        return
    secret = env_value(a.env_file, "JWT_SECRET").encode("utf-8")
    if len(secret) < 32:
        sys.exit("JWT_SECRET phải dài ít nhất 32 byte")
    compose = shlex.split(a.compose) if a.compose else [
        "docker", "compose", "--env-file", a.env_file, "-f", "docker-compose.prod.yml"]
    role = "STUDENT"
    sql = ("SELECT u.id || ':' || u.token_version FROM users u JOIN students s ON s.id = u.student_id "
           "WHERE s.email LIKE 'lt%@loadtest.invalid' AND u.enabled ORDER BY s.student_code")
    if a.staff or a.manager:
        role, email = ("DORM_STAFF", "lt-staff") if a.staff else ("DORM_MANAGER", "lt-manager")
        sql = f"SELECT id || ':' || token_version FROM users WHERE email = '{email}@loadtest.invalid'"
    out = subprocess.run(compose + ["exec", "-T", "postgres", "psql", "-U", env_value(a.env_file, "DB_USER"),
                                    "-d", "campusstay_fpt", "-qAt", "-c", sql],
                         check=True, capture_output=True, text=True).stdout
    users = [line.split(":") for line in out.split()]
    if not users:
        sys.exit("Không có tài khoản kiểm thử @loadtest.invalid: hãy nạp dữ liệu kiểm thử trước")
    now = int(time.time())
    json.dump([sign(secret, sub, now, a.ttl, role, int(ver)) for sub, ver in users], sys.stdout)


if __name__ == "__main__":
    main()
