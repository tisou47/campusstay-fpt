# Đặt lại demo CampusStay: xóa volume database, khởi động lại Postgres + Mailpit, in lệnh chạy backend profile demo.
# Dùng: .\scripts\demo-reset.ps1 [-Force]   (-Force: không hỏi xác nhận)
param([switch]$Force)
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

if (-not $Force) {
    Write-Host 'CẢNH BÁO: lệnh này XÓA TOÀN BỘ dữ liệu trong database của máy này (docker compose down -v).'
    $answer = Read-Host "Gõ 'xoa' để tiếp tục"
    if ($answer -ne 'xoa') {
        Write-Host 'Đã hủy, không xóa gì.'
        exit 1
    }
}

docker compose down -v
if ($LASTEXITCODE -ne 0) { throw 'docker compose down -v thất bại' }
docker compose up -d postgres mailpit
if ($LASTEXITCODE -ne 0) { throw 'docker compose up thất bại' }

Write-Host 'Chờ Postgres sẵn sàng...'
$status = ''
for ($i = 0; $i -lt 60; $i++) {
    $id = docker compose ps -q postgres
    $status = docker inspect -f '{{.State.Health.Status}}' $id 2>$null
    if ($status -eq 'healthy') { break }
    Start-Sleep -Seconds 1
}
if ($status -ne 'healthy') { throw "Postgres chưa sẵn sàng sau 60 giây, kiểm tra 'docker compose logs postgres'." }

Write-Host @'

Database đã trống. Chạy backend với dữ liệu demo (giờ demo bắt đầu 03/11/2026 08:00):

  cd backend
  .\mvnw spring-boot:run "-Dspring-boot.run.profiles=demo" "-Dspring-boot.run.arguments=--app.bootstrap-admin.email=manager.tanuyen@fpt.edu.vn --app.bootstrap-admin.password=Admin@123"

Rồi chạy frontend (cd frontend; npm run dev), mở http://localhost:5173. Kịch bản: docs\demo\kich-ban-demo.md
'@
