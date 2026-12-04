. (Join-Path $PSScriptRoot 'Project.Common.ps1')
$checks = 0
function Assert-Check([bool]$Condition, [string]$Name) {
    if (!$Condition) { throw "Script verification failed: $Name" }
    $script:checks++
    Write-Output "PASS $Name"
}

$sample = 'synthetic space \ unicode 한글 = : # ! $ value'
Assert-Check ((ConvertFrom-PropertyValue (ConvertTo-PropertyValue $sample)) -ceq $sample) 'Java properties round-trip'
try { Assert-ProjectSettings @{}; throw 'Expected missing configuration rejection' }
catch { Assert-Check ($_.Exception.Message -like 'Missing configuration:*DB_URL*DB_USERNAME*DB_PASSWORD*') 'Missing names without values' }
try { Assert-ProjectSettings @{ DB_URL='jdbc:oracle:thin:@synthetic'; DB_USERNAME='synthetic'; DB_PASSWORD='synthetic'; SERVER_PORT='70000' }; throw 'Expected invalid port rejection' }
catch { Assert-Check ($_.Exception.Message -eq 'SERVER_PORT must be an integer from 1 to 65535.') 'Invalid port without value echo' }
$savedUrl = [Environment]::GetEnvironmentVariable('DB_URL', 'Process')
try {
    $env:DB_URL = 'jdbc:oracle:thin:@synthetic-override'
    $settings = Get-ProjectSettings
    Assert-Check ($settings.DB_URL -eq $env:DB_URL) 'OS environment overrides .env'
} finally { [Environment]::SetEnvironmentVariable('DB_URL', $savedUrl, 'Process') }
$statePath = Join-Path $script:ProjectRoot '.runtime\process.json'
$savedState = if (Test-Path -LiteralPath $statePath) { [IO.File]::ReadAllText($statePath) } else { $null }
try {
    # The current PowerShell process must not pass the Java/WAR/run identity checks.
    $self = Get-CimInstance Win32_Process -Filter "ProcessId=$PID"
    $fake = @{ ProcessId=$PID; RunId=('a' * 32); Port=8088; CreatedUtc=$self.CreationDate.ToUniversalTime().ToString('o') }
    $fake | ConvertTo-Json | Set-Content -LiteralPath $statePath -Encoding UTF8
    & (Join-Path $script:ProjectRoot 'stop.bat') *> $null
    Assert-Check ($LASTEXITCODE -eq 1 -and $null -ne (Get-Process -Id $PID)) 'stop refuses unrelated process identity'
} finally {
    if ($null -ne $savedState) { [IO.File]::WriteAllText($statePath, $savedState) }
    else { [IO.File]::Delete($statePath) }
}
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 8088)
try {
    $listener.Start()
    & (Join-Path $script:ProjectRoot 'start.bat') '-SkipBuild' *> $null
    Assert-Check ($LASTEXITCODE -eq 1 -and (Get-ListeningProcess 8088).Count -gt 0) 'start refuses occupied port without stopping listener'
} finally { $listener.Stop() }
Write-Output "PASS Script assertions=$checks"
