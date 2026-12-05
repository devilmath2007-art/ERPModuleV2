param([ValidateSet('preflight','create','load','verify','protect','metadata','counts','rollback-test')][string]$Mode,
      [ValidateSet('rehearsal','project')][string]$Target,
      [string]$Source='data/emp3/full', [string]$Plan='.runtime/emp3-oracle-plan', [switch]$AllowAuditRegression)
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
Set-Location $script:ProjectRoot
$settings=Get-ProjectSettings
if($Target -eq 'rehearsal') {
    $credentials=Get-Content -LiteralPath '.runtime/emp3-rehearsal/credentials.json' -Raw | ConvertFrom-Json
    $settings.DB_USERNAME=$credentials.username
    $settings.DB_PASSWORD=$credentials.password
}
Set-ChildEnvironment $settings
$env:ERP_EMP3_EXPECT_AUDIT_REGRESSION=if($AllowAuditRegression){'true'}else{'false'}
$evidence="docs/ERPModuleV2/stage9-11-12-2026-12-06/evidence/$Target"
New-Item -ItemType Directory -Force $evidence | Out-Null
if($Target -eq 'project' -and $Mode -eq 'create') {
    $proof='docs/ERPModuleV2/stage9-11-12-2026-12-06/evidence'
    foreach($name in @('rehearsal-load.txt','rehearsal-verify.txt')) {
        if(!(Test-Path "$proof/$name") -or (Get-Content "$proof/$name" -Raw) -notmatch 'PASS'){throw 'Successful rehearsal evidence required before project DDL.'}
    }
    $expected=(Get-FileHash 'db/migrations/011_emp3.sql' -Algorithm SHA256).Hash.ToLowerInvariant()
    if((Get-Content "$proof/rehearsal/ddl-sha256.txt" -Raw) -ne $expected){throw 'Deployment DDL differs from rehearsal.'}
}
& (Get-JavaCommand) '-Doracle.net.CONNECT_TIMEOUT=5000' '-Doracle.jdbc.ReadTimeout=120000' --class-path (Get-OracleDriver) (Join-Path $PSScriptRoot 'Emp3Schema.java') $Mode $evidence $Source $Plan
if($LASTEXITCODE -ne 0){throw "EMP3 $Target $Mode failed; inspect checkpoint before any retry."}
