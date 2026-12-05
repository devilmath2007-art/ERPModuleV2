param([ValidatePattern('^E3_REHEARSAL_[A-Z0-9_]{1,16}$')][string]$Name='E3_REHEARSAL_20261206')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
Set-Location $script:ProjectRoot
$dir=Join-Path $script:ProjectRoot '.runtime/emp3-rehearsal'
if(Test-Path (Join-Path $dir 'credentials.json')){throw 'Existing rehearsal checkpoint; reuse it. Never recreate a schema automatically.'}
New-Item -ItemType Directory -Force $dir | Out-Null
Protect-LocalPath $dir
$bytes=New-Object byte[] 24
$rng=[Security.Cryptography.RandomNumberGenerator]::Create()
try {$rng.GetBytes($bytes)} finally {$rng.Dispose()}
$password=([BitConverter]::ToString($bytes)).Replace('-','')
@{username=$Name;password=$password} | ConvertTo-Json | Set-Content (Join-Path $dir 'credentials.json')
Protect-LocalPath (Join-Path $dir 'credentials.json')
# OS DBA authentication is required; SQL/password travel through stdin, never process arguments.
$sql=@"
set echo off heading off feedback off pagesize 0
whenever sqlerror exit failure
alter session set container=FREEPDB1;
create user $Name identified by "$password" default tablespace USERS quota 200M on USERS;
grant create session, create table to $Name;
select 'PASS isolated rehearsal schema created' from dual;
exit
"@
$sql | & sqlplus.exe -s '/ as sysdba' > (Join-Path $dir 'create-schema.txt')
if($LASTEXITCODE -ne 0){throw 'Rehearsal creation failed; inspect protected evidence. Existing schema not replaced.'}
Write-Output 'PASS isolated rehearsal schema created; credentials protected/excluded'
