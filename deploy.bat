@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0" || exit /b 1
set "ROOT=%~dp0"
set "LOG=%ROOT%.runtime\deploy-last.log"
if not exist "%ROOT%.runtime" mkdir "%ROOT%.runtime" || exit /b 1
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; try { $root=$env:ROOT; $stateFile=Join-Path $root '.runtime\process.json'; $port=8088; $settings=Join-Path $root '.env'; if(Test-Path $settings){$line=Get-Content $settings | Where-Object {$_ -match '^SERVER_PORT\s*='} | Select-Object -Last 1; if($line){$port=[int](($line -split '=',2)[1].Trim())}}; $owners=@(Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique); if(Test-Path $stateFile){$s=Get-Content $stateFile -Raw | ConvertFrom-Json; $p=Get-CimInstance Win32_Process -Filter ('ProcessId='+[int]$s.ProcessId); if($p){if($p.CommandLine -notlike ('*'+$s.RunId+'*')){throw 'Managed PID identity mismatch. Deployment refused.'}; if($owners.Count -ne 1 -or $owners[0] -ne [int]$s.ProcessId){throw 'Port owner differs from managed process. Deployment refused.'}}elseif($owners.Count){throw 'Port occupied by unmanaged process. Deployment refused.'}}elseif($owners.Count){throw 'Port occupied without managed state. Deployment refused.'}; 'PASS deployment preflight' } catch { 'FAIL '+$_.Exception.Message; exit 1 }" > "%LOG%" 2>&1
if errorlevel 1 goto fail
set "WAR=%ROOT%build\libs\ERPModuleV2-0.0.1-SNAPSHOT.war"
set "BACKUP=%ROOT%.runtime\deploy-previous.war"
if exist "%WAR%" (
  copy /y "%WAR%" "%BACKUP%" >> "%LOG%" 2>&1
  if errorlevel 1 goto fail
) else (
  if exist "%BACKUP%" del /q "%BACKUP%"
)
echo [1/3] Building React and WAR...
call "%ROOT%gradlew.bat" bootWar --console=plain >> "%LOG%" 2>&1
if errorlevel 1 goto fail
if not exist "%WAR%" goto fail
echo [2/3] Stopping managed V2...
call "%ROOT%stop.bat" >> "%LOG%" 2>&1
if errorlevel 1 goto fail
echo [3/3] Starting V2 using new WAR...
call "%ROOT%start.bat" -SkipBuild >> "%LOG%" 2>&1
if not errorlevel 1 goto success
echo WARNING: New WAR failed to start. Attempting previous WAR recovery.
if not exist "%BACKUP%" goto fail
call "%ROOT%stop.bat" >> "%LOG%" 2>&1
if errorlevel 1 goto fail
copy /y "%BACKUP%" "%WAR%" >> "%LOG%" 2>&1
if errorlevel 1 goto fail
call "%ROOT%start.bat" -SkipBuild >> "%LOG%" 2>&1
if errorlevel 1 goto fail
echo FAIL: New deployment failed; previous WAR was restarted.
goto fail
:success
echo PASS: ERPModuleV2 deployed. http://localhost:8088/
powershell.exe -NoLogo -NoProfile -Command "Set-Clipboard -Value 'PASS: ERPModuleV2 deployed. See .runtime/deploy-last.log.'"
exit /b 0
:fail
echo FAIL: Deployment did not complete. Review .runtime\deploy-last.log.
powershell.exe -NoLogo -NoProfile -Command "$p=Join-Path (Get-Location) '.runtime\deploy-last.log'; $v=if(Test-Path $p){Get-Content $p -Tail 35 | Out-String}else{'Deployment failed before log creation'}; if([string]::IsNullOrWhiteSpace($v)){$v='Deployment failed; empty log'}; Set-Clipboard -Value $v"
exit /b 1
