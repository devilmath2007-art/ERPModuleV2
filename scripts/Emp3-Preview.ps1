param([ValidateSet('Start','Stop')][string]$Action='Start',[ValidateRange(18089,18199)][int]$Port=18089,[ValidateSet('Local','Lan')][string]$Mode='Local')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
. (Join-Path $PSScriptRoot 'Emp3-Preview.Network.ps1')
Set-Location $script:ProjectRoot
$activePath=Join-Path $script:ProjectRoot '.runtime/emp3-preview-active.json'
$runtime=Join-Path $script:ProjectRoot $(if($Port -eq 18089){'.runtime/emp3-ui'}else{".runtime/emp3-ui-$Port"})
$statePath=Join-Path $runtime 'host.json'
if($Action -eq 'Stop') {
    $ready=Join-Path $runtime 'ready'
    if(!(Test-Path -LiteralPath $ready)){throw 'No preview ready marker; no process stopped.'}
    $runId=(Get-Content -LiteralPath $ready -Raw).Trim()
    if($runId -notmatch '^[0-9a-f-]{36}$'){throw 'Invalid preview run ID; no process stopped.'}
    $state=if(Test-Path -LiteralPath $statePath){Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json}else{$null}
    if($state -and $state.runId -ne $runId){throw 'Preview state mismatch; nothing stopped.'}
    if($state -and ($state.mode -eq 'Lan' -or $state.rule) -and !(Test-PreviewAdministrator)){throw 'LAN cleanup needs Administrator. Run preview-stop.bat and approve UAC.'}
    [IO.File]::WriteAllText((Join-Path $runtime 'stop'),$runId)
    Write-Output 'Matching preview normal shutdown requested. Other processes untouched.'
    $until=[DateTime]::UtcNow.AddSeconds(50)
    do {
        $listeners=@(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
        if(!$listeners.Count){break}
        Start-Sleep -Milliseconds 500
    } while([DateTime]::UtcNow -lt $until)
    if($listeners.Count){throw 'Normal shutdown pending; no process force-stopped.'}
    if($state -and $state.rule){Remove-PreviewFirewall $state.rule $runId}
    Write-Output 'Preview stopped; port returned; owned temporary firewall rule removed (if any).'
    exit
}
$lan=$null
if($Mode -eq 'Lan'){
    $lan=Get-PreviewLanInterface;Assert-PreviewLanInterface $lan
    if(!(Test-PreviewAdministrator)){throw 'LAN needs Administrator for a Private/LocalSubnet temporary rule. Run preview-lan.bat and approve UAC.'}
}
New-Item -ItemType Directory -Force -Path $runtime | Out-Null
$lock=$null;$process=$null;$runId=[guid]::NewGuid().ToString();$rule=$null;$ready=$false;$ownedState=$false
try {
    try{$lock=[IO.File]::Open((Join-Path $runtime 'launch.lock'),[IO.FileMode]::OpenOrCreate,[IO.FileAccess]::ReadWrite,[IO.FileShare]::None)}catch{throw 'Another preview controller owns this port. No process stopped.'}
    if(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue){throw 'Preview port occupied; no process stopped. Stop the matching preview or choose another port.'}
    if(Test-Path -LiteralPath $statePath){
        $old=Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
        if($old.rule){
            if(!(Test-PreviewAdministrator)){throw 'Previous LAN cleanup needs Administrator. Run preview-stop.bat or preview-lan.bat.'}
            Remove-PreviewFirewall $old.rule $old.runId
        }
    }
    $path=Join-Path $script:ProjectRoot '.runtime/emp3-rehearsal/credentials.json'
    if(!(Test-Path -LiteralPath $path)){throw 'Existing approved rehearsal required; preview never creates a schema or loads data.'}
    $credentials=Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
    if($credentials.username -notmatch '^E3_REHEARSAL_[A-Z0-9_]+$'){throw 'Rehearsal identity required.'}
    $settings=Get-ProjectSettings;$settings.DB_USERNAME=$credentials.username;$settings.DB_PASSWORD=$credentials.password
    Set-ChildEnvironment $settings
    $java=Get-JavaCommand
    $env:ERP_AUDIT_ENABLED='false';$env:ERP_BROWSER_ENABLED='false';$env:ERP_ANALYTICS_ENABLED='false'
    $env:ERP_AUDIT_WRITE_INTEGRATION='false';$env:ERP_EMP3_GRANT_WRITE_INTEGRATION='false'
    $env:ERP_EMP3_PREVIEW_PORT=[string]$Port;$env:ERP_EMP3_PREVIEW_MODE=$Mode
    $env:ERP_EMP3_PREVIEW_ADDRESS=if($lan){$lan.Address}else{'127.0.0.1'}
    $env:ERP_EMP3_PREVIEW_RUN_ID=$runId
    if($lan){$rule="ERPModuleV2-Preview-$runId";New-PreviewFirewall $rule $lan $Port $java}
    @{runId=$runId;mode=$Mode;address=$env:ERP_EMP3_PREVIEW_ADDRESS;port=$Port;rule=$rule;status='starting';controllerPid=$PID} | ConvertTo-Json | Set-Content -LiteralPath $statePath
    @{runId=$runId;port=$Port} | ConvertTo-Json | Set-Content -LiteralPath $activePath
    $ownedState=$true
    foreach($name in @('ready','stop','command','process.json')){Remove-Item -LiteralPath (Join-Path $runtime $name) -Force -ErrorAction SilentlyContinue}
    # Fixed command; credentials remain only in the inherited process environment.
    $arguments='/d /c ""'+(Join-Path $script:ProjectRoot 'gradlew.bat')+'" emp3UiServer --console=plain"'
    $process=Start-Process -FilePath $env:ComSpec -ArgumentList $arguments -WorkingDirectory $script:ProjectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runtime 'stdout.log') -RedirectStandardError (Join-Path $runtime 'stderr.log')
    $until=[DateTime]::UtcNow.AddMinutes(4)
    do {
        if($process.HasExited){throw 'Preview exited before ready. Inspect local runtime logs without sharing credentials.'}
        if($lan){Assert-PreviewLanInterface $lan}
        $marker=Join-Path $runtime 'ready'
        if((Test-Path -LiteralPath $marker) -and (Get-Content -LiteralPath $marker -Raw).Trim() -eq $runId){$ready=$true;break}
        Start-Sleep -Milliseconds 750
    } while([DateTime]::UtcNow -lt $until)
    if(!$ready){throw 'Preview ready timeout; matching shutdown requested, no force stop.'}
    $url="http://$($env:ERP_EMP3_PREVIEW_ADDRESS):$Port/Emp3View"
    $response=Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 15
    if($response.StatusCode -ne 200){throw 'Preview HTTP readiness failed.'}
    @{runId=$runId;mode=$Mode;address=$env:ERP_EMP3_PREVIEW_ADDRESS;port=$Port;rule=$rule;status='ready';controllerPid=$PID;url=$url} | ConvertTo-Json | Set-Content -LiteralPath $statePath
    Write-Output 'READY - synthetic Oracle / memory identities, permissions and audit / read-only'
    Write-Output "This computer: $url"
    if($lan){Write-Output "Other devices on the same Private local subnet: $url";Write-Output 'LAN binds only the selected IPv4. Use Local mode for loopback.'}
    Write-Output 'Login: emp3-hr (reader), emp3-admin (management detail), emp3-finance (FIN only), emp3-payroll, emp3-none (denied).'
    Write-Output 'Test-only password for these synthetic identities: Synthetic-screen-only!'
    Write-Output "Stop: preview-stop.bat (default port) or scripts/Emp3-Preview.ps1 Stop -Port $Port. Keep this controller running."
    while(!$process.WaitForExit(1000)){if($lan){Assert-PreviewLanInterface $lan}}
    if($process.ExitCode -ne 0){throw 'Preview exited unsuccessfully; see local logs.'}
} finally {
    if($process -and !$process.HasExited){[IO.File]::WriteAllText((Join-Path $runtime 'stop'),$runId);[void]$process.WaitForExit(45000)}
    if($rule){Remove-PreviewFirewall $rule $runId}
    if($ownedState){@{runId=$runId;mode=$Mode;rule=$null;status='stopped';port=$Port} | ConvertTo-Json | Set-Content -LiteralPath $statePath}
    if($ownedState -and (Test-Path -LiteralPath $activePath)){$active=Get-Content -LiteralPath $activePath -Raw|ConvertFrom-Json;if($active.runId -eq $runId){Remove-Item -LiteralPath $activePath -Force}}
    if($lock){$lock.Dispose()}
}
