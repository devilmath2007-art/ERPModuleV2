param([ValidateSet('Start','Stop')][string]$Action='Start',[ValidateRange(18089,18199)][int]$Port=18089)
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
Set-Location $script:ProjectRoot
$runtime=Join-Path $script:ProjectRoot $(if($Port -eq 18089){'.runtime/emp3-ui'}else{".runtime/emp3-ui-$Port"})
if($Action -eq 'Stop') {
    $ready=Join-Path $runtime 'ready'
    if(!(Test-Path -LiteralPath $ready)){throw 'No preview ready marker; no process stopped.'}
    $runId=(Get-Content -LiteralPath $ready -Raw).Trim()
    if($runId -notmatch '^[0-9a-f-]{36}$'){throw 'Invalid preview run ID; no process stopped.'}
    [IO.File]::WriteAllText((Join-Path $runtime 'stop'),$runId)
    Write-Output 'Matching preview shutdown requested. Other processes are untouched.'
    exit
}
if(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue){throw 'Preview port occupied; no process stopped.'}
$path=Join-Path $script:ProjectRoot '.runtime/emp3-rehearsal/credentials.json'
if(!(Test-Path -LiteralPath $path)){throw 'Existing approved rehearsal required. This script never creates a schema or loads data.'}
$credentials=Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
if($credentials.username -notmatch '^E3_REHEARSAL_[A-Z0-9_]+$'){throw 'Rehearsal identity required.'}
$settings=Get-ProjectSettings
$settings.DB_USERNAME=$credentials.username
$settings.DB_PASSWORD=$credentials.password
Set-ChildEnvironment $settings
$env:ERP_AUDIT_ENABLED='false'
$env:ERP_BROWSER_ENABLED='false'
$env:ERP_AUDIT_WRITE_INTEGRATION='false'
$env:ERP_EMP3_GRANT_WRITE_INTEGRATION='false'
$env:ERP_EMP3_PREVIEW_PORT=[string]$Port
Write-Output "Starting read-only synthetic preview at http://127.0.0.1:$Port/Emp3View"
& (Join-Path $script:ProjectRoot 'gradlew.bat') emp3UiServer --console=plain
if($LASTEXITCODE -ne 0){throw 'Preview exited unsuccessfully; inspect local log without exposing credentials.'}
