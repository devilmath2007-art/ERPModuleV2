. (Join-Path $PSScriptRoot 'Project.Common.ps1')
Set-Location -LiteralPath $script:ProjectRoot
$checks=0
function Assert-Check([bool]$Condition,[string]$Name){if(!$Condition){throw "Analytics script check failed: $Name"};$script:checks++;Write-Output "PASS $Name"}
function Invoke-PythonCommand([string]$Mode){& powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'Analytics.ps1') -Action $Mode *> (Join-Path $script:ProjectRoot '.runtime\analytics-test-command.log');return $LASTEXITCODE}
$names=@('ERP_ANALYTICS_ENABLED','INTERNAL_API_KEY','FASTAPI_URL','FASTAPI_PORT','SPRING_CONFIG_LOCATION')
$saved=@{};foreach($name in $names){$saved[$name]=[Environment]::GetEnvironmentVariable($name,'Process')}
$settings=Get-ProjectSettings;$port=[int]$settings.FASTAPI_PORT
try {
    $env:ERP_ANALYTICS_ENABLED='false';$env:INTERNAL_API_KEY='short'
    Assert-Check ((Invoke-PythonCommand 'Check') -eq 0) 'disabled mode does not require an internal key'
    $env:ERP_ANALYTICS_ENABLED='true'
    Assert-Check ((Invoke-PythonCommand 'Check') -eq 1) 'short internal key rejected without echo'
    [Environment]::SetEnvironmentVariable('INTERNAL_API_KEY',$saved.INTERNAL_API_KEY,'Process')
    $env:FASTAPI_URL='http://external.invalid:8000'
    Assert-Check ((Invoke-PythonCommand 'Check') -eq 1) 'non-loopback endpoint rejected before any request'
    [Environment]::SetEnvironmentVariable('FASTAPI_URL',$saved.FASTAPI_URL,'Process')
    $path=Join-Path $script:ProjectRoot '.runtime\python-process.json';$original=[IO.File]::ReadAllText($path)
    try{
        $self=Get-CimInstance Win32_Process -Filter "ProcessId=$PID"
        @{ProcessId=$PID;RunId=('a'*32);Port=$port;CreatedUtc=$self.CreationDate.ToUniversalTime().ToString('o')}|ConvertTo-Json|Set-Content -LiteralPath $path -Encoding UTF8
        Assert-Check ((Invoke-PythonCommand 'Stop') -eq 1 -and $null -ne (Get-Process -Id $PID)) 'unrelated process identity protected'
    }finally{[IO.File]::WriteAllText($path,$original)}
    Assert-Check ((Invoke-PythonCommand 'Stop') -eq 0) 'managed Python normal stop'
    $listener=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$port)
    try{
        $listener.Start()
        Assert-Check ((Invoke-PythonCommand 'Start') -eq 1 -and (Get-ListeningProcess $port).Count -gt 0) 'occupied Python port is not killed'
    }finally{$listener.Stop()}
    # Only this child startup is deliberately failed; original WAR/config files stay untouched.
    if((Get-ListeningProcess ([int]$settings.SERVER_PORT)).Count){throw 'Stop the managed V2/review server before partial-start test'}
    $env:SPRING_CONFIG_LOCATION='file:./.runtime/expected-missing-config.yml'
    & (Join-Path $script:ProjectRoot 'start.bat') -SkipBuild *> (Join-Path $script:ProjectRoot '.runtime\partial-start-test.log')
    Assert-Check ($LASTEXITCODE -eq 1 -and (Get-ListeningProcess $port).Count -eq 0 -and (Get-ListeningProcess ([int]$settings.SERVER_PORT)).Count -eq 0) 'Java startup failure cleans up only its new Python process'
    [Environment]::SetEnvironmentVariable('SPRING_CONFIG_LOCATION',$saved.SPRING_CONFIG_LOCATION,'Process')
    Assert-Check ((Invoke-PythonCommand 'Start') -eq 0) 'Python restarts after failed partial startup'
    Write-Output "PASS Analytics script assertions=$checks"
}finally{foreach($name in $names){[Environment]::SetEnvironmentVariable($name,$saved[$name],'Process')}}
