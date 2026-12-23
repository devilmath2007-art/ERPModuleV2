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

function Get-ArtifactHash([string]$Path) {
    $stream = [IO.File]::OpenRead($Path); $sha = [Security.Cryptography.SHA256]::Create()
    try { return ([BitConverter]::ToString($sha.ComputeHash($stream))).Replace('-','') }
    finally { $sha.Dispose(); $stream.Dispose() }
}

# Only WAR inputs, never .env, tests, node_modules or generated React resources.
function Get-WarSourceFingerprint {
    $files = @('build.gradle','settings.gradle','gradle.properties','gradlew.bat',
        'gradle/wrapper/gradle-wrapper.properties','front/package.json','front/package-lock.json') |
        ForEach-Object { Join-Path $script:ProjectRoot $_ } | Where-Object { Test-Path -LiteralPath $_ }
    foreach ($folder in @('src/main','front/src','front/public')) {
        $path = Join-Path $script:ProjectRoot $folder
        if (Test-Path -LiteralPath $path) {
            $files += @(Get-ChildItem -LiteralPath $path -Recurse -File | Where-Object {
                $_.FullName -notlike '*\src\main\resources\static\react\*' -and
                $_.Name -notmatch '\.(bak|backup|i02backup)$|\.backup-' -and
                $_.Name -notmatch '\.(test|spec)\.'
            } | ForEach-Object FullName)
        }
    }
    $files += @(Get-ChildItem -LiteralPath (Join-Path $script:ProjectRoot 'front') -File -Filter 'vite.config.*' | ForEach-Object FullName)
    # Windows PowerShell/.NET Framework and PS7/ICU have different culture sort orders.
    [string[]]$ordered = @($files)
    [Array]::Sort($ordered, [StringComparer]::Ordinal)
    $entries = @($ordered | ForEach-Object {
        $_.Substring($script:ProjectRoot.Length).Replace('\','/') + ':' + (Get-ArtifactHash $_)
    })
    $sha = [Security.Cryptography.SHA256]::Create()
    try { return ([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes(($entries -join "`n"))))).Replace('-','') }
    finally { $sha.Dispose() }
}

function Stop-ManagedJava($State, [string]$Runtime) {
    $process = Get-ManagedProcess $State
    if ($process) {
        $managed = Get-Process -Id ([int]$State.ProcessId) -ErrorAction Stop
        try {
            $null = $managed.Handle
            # Validate before signalling, then wait on the pinned handle: CIM fields may vanish during exit.
            if (Get-ManagedProcess $State) {
                [IO.File]::WriteAllText((Join-Path (Join-Path $Runtime $State.RunId) 'stop'), $State.RunId)
            }
            if (!$managed.WaitForExit(45000)) { throw 'Graceful shutdown timed out; no forced termination was attempted.' }
        } finally { $managed.Dispose() }
    }
    if (Get-Process -Id ([int]$State.ProcessId) -ErrorAction SilentlyContinue) { throw 'Managed process still exists; shutdown not confirmed.' }
    if ((Get-ListeningProcess ([int]$State.Port)).Count) { throw 'Managed process exited, but port is occupied. No other process was stopped.' }
}

function Assert-WarBuildRecord([string]$War, [string]$Record) {
    if (!(Test-Path -LiteralPath $War) -or !(Test-Path -LiteralPath $Record)) {
        throw 'WAR verification record missing. Run build.bat explicitly; startup never builds.'
    }
    $info = Get-Content -LiteralPath $Record -Raw | ConvertFrom-Json
    if ($info.Version -ne 1 -or $info.WarHash -ne (Get-ArtifactHash $War) -or
        $info.SourceHash -ne (Get-WarSourceFingerprint)) {
        throw 'WAR/source mismatch. Run build.bat explicitly; stale WAR was not started.'
    }
}

function Assert-NoActiveBuild([string]$Runtime) {
    $path = Join-Path $Runtime 'build-process.json'
    if (!(Test-Path -LiteralPath $path)) { return }
    $state = Get-Content -LiteralPath $path -Raw | ConvertFrom-Json
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$state.ProcessId)"
    if (!$process) { return }
    if ($state.RunId -notmatch '^[0-9a-f]{32}$' -or $process.Name -ne 'cmd.exe' -or
        $process.CommandLine -notmatch [regex]::Escape("-PerpBuildRun=$($state.RunId)") -or
        $process.CreationDate.ToUniversalTime().Ticks -ne ([datetimeoffset]::Parse($state.CreatedUtc)).UtcDateTime.Ticks) {
        throw 'Build process identity changed; inspect the retained record before proceeding. Nothing was stopped.'
    }
    throw 'Build is still running. Inspect its recorded logs; no concurrent operation was started.'
}

function Invoke-WarBuild([string]$Runtime, [int]$TimeoutSeconds = 600) {
    Assert-NoActiveBuild $Runtime
    $sourceHash = Get-WarSourceFingerprint
    $id = [guid]::NewGuid().ToString('N')
    $directory = Join-Path (Join-Path $Runtime 'builds') $id
    New-Item -ItemType Directory -Path $directory -Force | Out-Null
    $war = Join-Path $script:ProjectRoot 'build/libs/ERPModuleV2-0.0.1-SNAPSHOT.war'
    if (Test-Path -LiteralPath $war) { Copy-Item -LiteralPath $war -Destination (Join-Path $directory 'previous.war') -ErrorAction Stop }
    $stdout = Join-Path $directory 'stdout.log'; $stderr = Join-Path $directory 'stderr.log'
    Write-Output "BUILD React -> resources -> bootWar; timeout ${TimeoutSeconds}s; logs: $directory"
    $command = '""' + (Join-Path $script:ProjectRoot 'gradlew.bat') + '" bootWar --console=plain -PerpBuildRun=' + $id + '"'
    $child = Start-Process -FilePath $env:ComSpec -ArgumentList @('/d','/c',$command) -WorkingDirectory $script:ProjectRoot `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    try {
        $null = $child.Handle
        $process = Get-CimInstance Win32_Process -Filter "ProcessId=$($child.Id)"
        if (!$process) { throw 'Build exited before registration; inspect build logs.' }
        @{ProcessId=$child.Id;RunId=$id;CreatedUtc=$process.CreationDate.ToUniversalTime().ToString('o');Logs=$directory} |
            ConvertTo-Json | Set-Content -LiteralPath (Join-Path $Runtime 'build-process.json') -Encoding UTF8
        $clock = [Diagnostics.Stopwatch]::StartNew(); $nextNotice = 5
        while (!$child.WaitForExit(500)) {
            if ($clock.Elapsed.TotalSeconds -ge $TimeoutSeconds) {
                throw 'Build timeout. Owned build record/logs retained; no process was force-killed. Do not start another build until it exits.'
            }
            if ($clock.Elapsed.TotalSeconds -ge $nextNotice) {
                Write-Output ("BUILD running {0}s; latest: {1}" -f [int]$clock.Elapsed.TotalSeconds, ((Get-Content -LiteralPath $stdout -Tail 1) -join ''))
                $nextNotice += 5
            }
        }
        if ($child.ExitCode -ne 0) { throw 'WAR build failed; inspect the displayed build log directory. Previous WAR backup retained.' }
        if (!(Test-Path -LiteralPath $war) -or $sourceHash -ne (Get-WarSourceFingerprint)) {
            throw 'WAR build inputs changed or artifact missing; no verification record was published.'
        }
        $hash = Get-ArtifactHash $war
        @{Version=1;SourceHash=$sourceHash;WarHash=$hash;BuiltUtc=[datetime]::UtcNow.ToString('o');Logs=$directory} |
            ConvertTo-Json | Set-Content -LiteralPath (Join-Path $Runtime 'war-build.json') -Encoding UTF8
        Write-Output "PASS WAR verified: $war SHA256=$hash"
    } finally { $child.Dispose() }
}
