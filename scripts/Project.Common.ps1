$ErrorActionPreference = 'Stop'
$script:ProjectRoot = Split-Path $PSScriptRoot -Parent

function Protect-LocalPath([string]$Path) {
    $sid = [Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    $item = Get-Item -LiteralPath $Path
    $rights = if ($item.PSIsContainer) { '(OI)(CI)F' } else { 'F' }
    & icacls.exe $Path '/inheritance:r' '/grant:r' "*${sid}:$rights" "*S-1-5-18:$rights" "*S-1-5-32-544:$rights" '/remove:g' '*S-1-1-0' '*S-1-5-11' '*S-1-5-32-545' *> $null
    if ($LASTEXITCODE -ne 0) { throw 'Local file permission protection failed.' }
}

function ConvertTo-PropertyValue([string]$Value) {
    $buffer = [Text.StringBuilder]::new()
    foreach ($character in $Value.ToCharArray()) {
        if ($character -eq '\') { [void]$buffer.Append('\\') }
        elseif ([int]$character -lt 33 -or [int]$character -gt 126) { [void]$buffer.Append(('\u{0:x4}' -f [int]$character)) }
        else { [void]$buffer.Append($character) }
    }
    $buffer.ToString()
}

function ConvertFrom-PropertyValue([string]$Value) {
    [regex]::Replace($Value, '\\u([0-9a-fA-F]{4})|\\(.)', {
        param($match)
        if ($match.Groups[1].Success) { return [string][char][Convert]::ToInt32($match.Groups[1].Value, 16) }
        switch -CaseSensitive ($match.Groups[2].Value) {
            'n' { return "`n" } 'r' { return "`r" } 't' { return "`t" } 'f' { return "`f" }
            default { return $match.Groups[2].Value }
        }
    })
}

function Get-ProjectSettings {
    $settings = @{}
    $path = Join-Path $script:ProjectRoot '.env'
    if (Test-Path -LiteralPath $path) {
        foreach ($line in [IO.File]::ReadAllLines($path)) {
            if ($line -match '^\s*(#|!|$)') { continue }
            if ($line -notmatch '^([A-Z][A-Z0-9_]*)=(.*)$') { throw 'Invalid .env format. Use setup.bat and Java properties KEY=value syntax.' }
            $key = $matches[1]; $value = $matches[2]
            if ($settings.ContainsKey($key)) { throw 'Duplicate configuration key in .env.' }
            $settings[$key] = ConvertFrom-PropertyValue $value
        }
    }
    foreach ($key in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'SERVER_PORT', 'ERP_REMEMBER_ME_KEY', 'ERP_ANALYTICS_ENABLED', 'FASTAPI_URL', 'FASTAPI_PORT', 'INTERNAL_API_KEY', 'ERP_CHATBOT_ENABLED', 'ERP_CHATBOT_RESEARCH_ROOT', 'ERP_CHATBOT_PYTHON')) {
        $value = [Environment]::GetEnvironmentVariable($key, 'Process')
        if ($null -ne $value) { $settings[$key] = $value }
    }
    if (!$settings.ContainsKey('SERVER_PORT')) { $settings.SERVER_PORT = '8088' }
    return $settings
}

function Assert-ProjectSettings($Settings) {
    $missing = @(@('DB_URL', 'DB_USERNAME', 'DB_PASSWORD') | Where-Object { [string]::IsNullOrWhiteSpace($Settings[$_]) })
    if ($missing.Count) { throw ('Missing configuration: ' + ($missing -join ', ') + '. Run setup.bat.') }
    if ($Settings.DB_URL -notmatch '^jdbc:oracle:thin:@') { throw 'DB_URL must use the Oracle thin JDBC format.' }
    $port = 0
    if (![int]::TryParse($Settings.SERVER_PORT, [ref]$port) -or $port -lt 1 -or $port -gt 65535) { throw 'SERVER_PORT must be an integer from 1 to 65535.' }
}

function Set-ChildEnvironment($Settings) {
    foreach ($key in $Settings.Keys) { [Environment]::SetEnvironmentVariable($key, $Settings[$key], 'Process') }
    # Normal tooling never initializes shared Oracle accounts.
    $env:ERP_BOOTSTRAP_ENABLED = 'false'
}

function Get-JavaCommand {
    $command = if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        Join-Path $env:JAVA_HOME 'bin\java.exe'
    } else { (Get-Command java.exe -ErrorAction Stop).Source }
    $savedPreference = $ErrorActionPreference
    try {
        # Windows PowerShell 5 treats java -version's stderr as an ErrorRecord.
        $ErrorActionPreference = 'Continue'
        $version = (& $command -version 2>&1 | Out-String)
        $javaExit = $LASTEXITCODE
    } finally { $ErrorActionPreference = $savedPreference }
    if ($javaExit -ne 0) { throw 'Java 21 JDK is required. Check JAVA_HOME.' }
    if ($version -notmatch 'version "21[.\"]') { throw 'Java 21 JDK is required. Check JAVA_HOME.' }
    return $command
}

function Get-ListeningProcess([int]$Port) {
    @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique)
}

function Get-OracleDriver {
    $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
    $cache = Join-Path $gradleHome 'caches\modules-2\files-2.1\com.oracle.database.jdbc\ojdbc17'
    $driver = Get-ChildItem -LiteralPath $cache -Recurse -Filter 'ojdbc17-*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch '-sources|-javadoc' } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (!$driver) { throw 'Oracle JDBC driver not cached. Run setup.bat to resolve project dependencies.' }
    return $driver.FullName
}

function Test-OracleConnection($Settings, [string]$Java) {
    Set-ChildEnvironment $Settings
    $driver = Get-OracleDriver
    & $Java '-Doracle.net.CONNECT_TIMEOUT=5000' '-Doracle.jdbc.ReadTimeout=10000' '--class-path' $driver (Join-Path $PSScriptRoot 'OracleProbe.java')
    if ($LASTEXITCODE -ne 0) { throw 'Oracle read-only connection check failed; no database changes were attempted.' }
}

function Get-ManagedProcess($State) {
    if ($State.RunId -notmatch '^[0-9a-f]{32}$') { throw 'Invalid process state; nothing was stopped.' }
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$State.ProcessId)"
    if (!$process) { return $null }
    # PS7 JSON dates are DateTime; Windows PowerShell leaves ISO dates as strings.
    # Require an explicit timezone and retain all 100ns ticks; invalid dates fail closed.
    $recordedDate = $State.CreatedUtc
    if ($recordedDate -is [datetime] -and $recordedDate.Kind -ne [DateTimeKind]::Unspecified) {
        $recordedUtc = $recordedDate.ToUniversalTime()
    } elseif ($recordedDate -is [string] -and $recordedDate -cmatch '^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,7})?(Z|[+-]\d{2}:\d{2})$') {
        $parsedDate = [datetimeoffset]::MinValue
        if (![datetimeoffset]::TryParse($recordedDate, [Globalization.CultureInfo]::InvariantCulture, [Globalization.DateTimeStyles]::None, [ref]$parsedDate)) {
            throw 'Invalid process timestamp; nothing was stopped.'
        }
        $recordedUtc = $parsedDate.UtcDateTime
    } else { throw 'Invalid process timestamp; nothing was stopped.' }
    $runtimeWar = Join-Path (Join-Path (Join-Path $script:ProjectRoot '.runtime') $State.RunId) 'app.war'
    $legacyWar = Join-Path $script:ProjectRoot 'build\libs\ERPModuleV2-0.0.1-SNAPSHOT.war'
    if ($process.CommandLine -match [regex]::Escape($runtimeWar)) {
        $war = $runtimeWar
    } elseif ($process.CommandLine -match [regex]::Escape($legacyWar)) {
        $war = $legacyWar
    } else {
        throw 'Managed WAR path mismatch; nothing was stopped.'
    }
    if ($process.ProcessId -ne [int]$State.ProcessId -or $process.Name -ne 'java.exe' -or $process.CommandLine -notmatch [regex]::Escape($war) -or
        $process.CommandLine -notmatch [regex]::Escape("-Derp.runtime.id=$($State.RunId)") -or
        $process.CreationDate.ToUniversalTime().Ticks -ne $recordedUtc.Ticks) {
        throw 'Process identity mismatch; V1 and unrelated processes are protected. Nothing was stopped.'
    }
    return $process
}
