param([ValidateSet('Start','Stop')][string]$Action='Start',[ValidateSet('Local','Lan')][string]$Mode='Lan')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Emp3-Preview.Network.ps1')
$root=Split-Path $PSScriptRoot -Parent
$activePath=Join-Path $root '.runtime/emp3-preview-active.json'
$port=18089
if($Action -eq 'Stop' -and !(Test-Path -LiteralPath $activePath)){throw 'No managed preview marker. No legacy or unrelated process was stopped.'}
if(Test-Path -LiteralPath $activePath){
    $active=Get-Content -LiteralPath $activePath -Raw | ConvertFrom-Json
    if($active.port -lt 18089 -or $active.port -gt 18199){throw 'Invalid active preview port.'}
    if($Action -eq 'Start'){throw 'A managed preview is already active or needs cleanup. Use preview-stop.bat first.'}
    $port=[int]$active.port
}
if($Action -eq 'Start'){
    while(Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue){$port++;if($port -gt 18199){throw 'No free preview port; nothing stopped.'}}
    if($port -ne 18089){Write-Output "18089 is occupied and preserved. Using preview port $port."}
}
$runtime=if($port -eq 18089){'.runtime/emp3-ui'}else{".runtime/emp3-ui-$port"}
$statePath=Join-Path $root "$runtime/host.json"
$needsAdmin=$Action -eq 'Start' -and $Mode -eq 'Lan'
if($Action -eq 'Start' -and $Mode -eq 'Lan'){Get-PreviewLanInterface | Out-Null}
elseif($Action -eq 'Stop' -and (Test-Path -LiteralPath $statePath)){$state=Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json;$needsAdmin=$state.mode -eq 'Lan' -or !!$state.rule}
$scriptPath=Join-Path $PSScriptRoot 'Emp3-Preview.ps1'
if($needsAdmin -and !(Test-PreviewAdministrator)){
    Write-Output 'Approve Windows UAC to manage only this temporary Private/LocalSubnet preview firewall rule.'
    $arguments='-NoProfile -ExecutionPolicy Bypass -File "'+$scriptPath+'" '+$Action+' -Mode '+$Mode+' -Port '+$port
    try{$child=Start-Process -FilePath 'powershell.exe' -Verb RunAs -ArgumentList $arguments -WorkingDirectory $root -WindowStyle Normal -PassThru -Wait;exit $child.ExitCode}catch{throw 'Administrator approval was not completed. No LAN server started by this entry point.'}
}
& $scriptPath -Action $Action -Mode $Mode -Port $port
