# 프로젝트 루트에서 실행: .\scripts\Initialize-Developer.ps1
# ACCOUNT가 비어 있을 때만 계정 1개를 생성하며 서버 종료 후 환경변수를 제거한다.
$ErrorActionPreference = 'Stop'
if ($env:ERP_BOOTSTRAP_ENABLED -or $env:ERP_BOOTSTRAP_USERNAME -or $env:ERP_BOOTSTRAP_PASSWORD) {
    throw '기존 ERP_BOOTSTRAP 환경변수가 있습니다. 값을 확인하고 제거한 뒤 실행하세요.'
}
$initialSecret = Read-Host 'devil2026 초기 비밀번호' -AsSecureString
try {
    $env:ERP_BOOTSTRAP_ENABLED = 'true'
    $env:ERP_BOOTSTRAP_USERNAME = 'devil2026'
    $env:ERP_BOOTSTRAP_PASSWORD = [System.Net.NetworkCredential]::new('', $initialSecret).Password
    Push-Location (Split-Path $PSScriptRoot -Parent)
    try { & .\gradlew.bat bootRun --console=plain } finally { Pop-Location }
} finally {
    Remove-Item Env:ERP_BOOTSTRAP_ENABLED -ErrorAction SilentlyContinue
    Remove-Item Env:ERP_BOOTSTRAP_USERNAME -ErrorAction SilentlyContinue
    Remove-Item Env:ERP_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
    $initialSecret.Dispose()
}
