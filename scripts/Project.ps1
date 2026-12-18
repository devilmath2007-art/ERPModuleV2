param(
    [Parameter(Mandatory = $true)][ValidateSet('Setup', 'Check', 'Start', 'Stop')][string]$Action,
    [switch]$NonInteractive,
    [switch]$SkipBuild
)
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
function Invoke-AnalyticsCommand([string]$Mode) {
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'Analytics.ps1') -Action $Mode
    if($LASTEXITCODE -ne 0){throw "Python $Mode failed; no unrelated process was stopped."}
}

try {
    Set-Location -LiteralPath $script:ProjectRoot
    $runtime = Join-Path $script:ProjectRoot '.runtime'
    if (!(Test-Path -LiteralPath $runtime)) { New-Item -ItemType Directory -Path $runtime | Out-Null }
    Protect-LocalPath $runtime
    $statePath = Join-Path $runtime 'process.json'

    if ($Action -eq 'Stop') {
        if (!(Test-Path -LiteralPath $statePath)) { Invoke-AnalyticsCommand 'Stop'; Write-Output 'WARNING No script-managed V2 process. Other processes were not touched.'; exit 0 }
        $state = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
        $process = Get-ManagedProcess $state
        if (!$process) { Invoke-AnalyticsCommand 'Stop'; Write-Output 'WARNING Recorded process has already exited. Other processes were not touched.'; exit 0 }
        $runDirectory = Join-Path $runtime $state.RunId
        [IO.File]::WriteAllText((Join-Path $runDirectory 'stop'), $state.RunId)
        $deadline = (Get-Date).AddSeconds(45)
        do {
            Start-Sleep -Milliseconds 500
            $process = Get-ManagedProcess $state
        } while ($process -and (Get-Date) -lt $deadline)
        if ($process) { throw 'Graceful shutdown timed out; no forced termination was attempted.' }
        if ((Get-ListeningProcess ([int]$state.Port)).Count) { throw 'Managed process exited, but port is occupied. No other process was stopped.' }
        Invoke-AnalyticsCommand 'Stop'
        Write-Output 'PASS V2 graceful shutdown and port release'
        exit 0
    }

    $java = Get-JavaCommand
    Write-Output 'PASS Java 21'
    foreach ($file in @('gradlew.bat', 'gradle\wrapper\gradle-wrapper.jar', 'gradle\wrapper\gradle-wrapper.properties', 'build.gradle', 'settings.gradle', 'front\package-lock.json', '.env.example')) {
        if (!(Test-Path -LiteralPath (Join-Path $script:ProjectRoot $file))) { throw "Missing project file: $file" }
    }
    Write-Output 'PASS Gradle Wrapper and project files'
    foreach ($command in @('node.exe', 'npm.cmd')) {
        $null = Get-Command $command -ErrorAction Stop
        & $command --version
        if ($LASTEXITCODE -ne 0) { throw "Unable to run $command" }
    }
    Write-Output 'PASS Node.js and npm'

    if ($Action -eq 'Setup') {
        $envPath = Join-Path $script:ProjectRoot '.env'
        if (Test-Path -LiteralPath $envPath) {
            Protect-LocalPath $envPath
            Write-Output 'PASS Existing .env preserved; no overwrite'
        } else {
            Copy-Item -LiteralPath (Join-Path $script:ProjectRoot '.env.example') -Destination $envPath
            Protect-LocalPath $envPath
            if ($NonInteractive) { throw '.env template created. Fill its missing local DB settings safely before running again.' }
            $url = Read-Host 'DB_URL (Oracle thin JDBC URL)'
            $username = Read-Host 'DB_USERNAME'
            $secure = Read-Host 'DB_PASSWORD (hidden)' -AsSecureString
            try {
                $password = [Net.NetworkCredential]::new('', $secure).Password
                $port = Read-Host 'SERVER_PORT [8088]'
                if (!$port) { $port = '8088' }
                $lines = @('# Local only; Java properties syntax.', ('DB_URL=' + (ConvertTo-PropertyValue $url)),
                    ('DB_USERNAME=' + (ConvertTo-PropertyValue $username)), ('DB_PASSWORD=' + (ConvertTo-PropertyValue $password)), ('SERVER_PORT=' + $port))
                [IO.File]::WriteAllLines($envPath, $lines, [Text.UTF8Encoding]::new($false))
            } finally { $password = $null; $lines = $null; $secure.Dispose() }
        }
    }

    $settings = Get-ProjectSettings
    Assert-ProjectSettings $settings
    Set-ChildEnvironment $settings
    Write-Output 'PASS Required configuration present (values hidden)'
    if ($Action -eq 'Setup') {
        if (!(Test-Path -LiteralPath 'front\node_modules\.bin\vite.cmd')) {
            if ($NonInteractive) { throw 'Frontend dependencies missing. Run setup.bat interactively.' }
            Push-Location front
            try { & npm.cmd ci; if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' } } finally { Pop-Location }
        } else { Write-Output 'PASS Existing frontend dependencies preserved' }
        & .\gradlew.bat classes --console=plain *> (Join-Path $runtime 'setup-build.log')
        if ($LASTEXITCODE -ne 0) { throw 'Dependency resolution/build failed. Inspect .runtime/setup-build.log locally.' }
        Test-OracleConnection $settings $java
        Invoke-AnalyticsCommand 'Setup'
        Write-Output 'PASS Setup complete. Run check-env.bat, then start.bat. Stop with stop.bat.'
        exit 0
    }

    if ($Action -eq 'Check') {
        if (!(Test-Path -LiteralPath 'front\node_modules\.bin\vite.cmd')) { throw 'Frontend dependencies missing. Run setup.bat.' }
        & .\gradlew.bat --version *> (Join-Path $runtime 'gradle-version.log')
        if ($LASTEXITCODE -ne 0) { throw 'Gradle Wrapper could not run.' }
        Write-Output 'PASS Gradle Wrapper execution'
        Test-OracleConnection $settings $java
        Invoke-AnalyticsCommand 'Check'
        if ((Get-ListeningProcess ([int]$settings.SERVER_PORT)).Count) { Write-Output 'WARNING Server port is occupied; start.bat will refuse a duplicate.' }
        else { Write-Output 'PASS Server port available' }
        Write-Output 'PASS Environment checks complete; review any WARNING above.'
        exit 0
    }

    $launchLock = [IO.File]::Open((Join-Path $runtime 'launch.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    try {
        if (Test-Path -LiteralPath $statePath) {
            $oldState = Get-Content -LiteralPath $statePath -Raw | ConvertFrom-Json
            if (Get-ManagedProcess $oldState) { throw 'V2 is already running. Use stop.bat first.' }
        }
        if ((Get-ListeningProcess ([int]$settings.SERVER_PORT)).Count) { throw 'Server port is occupied. Existing processes were not stopped.' }
        if (!$SkipBuild) {
            & .\gradlew.bat bootWar --console=plain *> (Join-Path $runtime 'start-build.log')
            if ($LASTEXITCODE -ne 0) { throw 'WAR build failed. Inspect .runtime/start-build.log locally.' }
        }
        $war = Join-Path $script:ProjectRoot 'build\libs\ERPModuleV2-0.0.1-SNAPSHOT.war'
        if (!(Test-Path -LiteralPath $war)) { throw 'V2 WAR missing; run start.bat without -SkipBuild.' }
        Test-OracleConnection $settings $java
        $pythonStatePath=Join-Path $runtime 'python-process.json'
        $previousPythonId=if(Test-Path -LiteralPath $pythonStatePath){(Get-Content $pythonStatePath -Raw|ConvertFrom-Json).RunId}else{''}
        Invoke-AnalyticsCommand 'Start'
        $currentPythonId=if(Test-Path -LiteralPath $pythonStatePath){(Get-Content $pythonStatePath -Raw|ConvertFrom-Json).RunId}else{''}
        $analyticsStartedHere=$currentPythonId -and $currentPythonId -ne $previousPythonId
        $runId = [guid]::NewGuid().ToString('N')
        $runDirectory = Join-Path $runtime $runId
        New-Item -ItemType Directory -Path $runDirectory | Out-Null
        $runtimeWar = Join-Path $runDirectory 'app.war'
        Copy-Item -LiteralPath $war -Destination $runtimeWar -ErrorAction Stop
        if (!(Test-Path -LiteralPath $runtimeWar)) {
            throw 'Runtime WAR copy failed.'
        }
        $arguments = @("-Derp.runtime.directory=`"$runDirectory`"", "-Derp.runtime.id=$runId", '-Derp.browser.enabled=false',
            '-Derp.bootstrap.enabled=false', '-Dspring.jpa.hibernate.ddl-auto=none', '-Dspring.sql.init.mode=never', '-jar', "`"$runtimeWar`"")
        $child = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $script:ProjectRoot -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput (Join-Path $runDirectory 'stdout.log') -RedirectStandardError (Join-Path $runDirectory 'stderr.log')
        $process = Get-CimInstance Win32_Process -Filter "ProcessId=$($child.Id)"
        if (!$process) { throw 'V2 exited before process registration. Inspect local runtime logs.' }
        $state = @{ ProcessId = $child.Id; RunId = $runId; Port = [int]$settings.SERVER_PORT; CreatedUtc = $process.CreationDate.ToUniversalTime().ToString('o') }
        $state | ConvertTo-Json | Set-Content -LiteralPath $statePath -Encoding UTF8
        $deadline = (Get-Date).AddSeconds(90)
        while ((Get-Date) -lt $deadline) {
            if (!(Get-ManagedProcess $state)) { throw 'V2 exited during startup. Inspect local runtime logs.' }
            if ((Test-Path -LiteralPath (Join-Path $runDirectory 'ready')) -and
                [IO.File]::ReadAllText((Join-Path $runDirectory 'ready')) -eq $runId) {
                $reply = Invoke-WebRequest -Uri "http://localhost:$($state.Port)/login" -UseBasicParsing -TimeoutSec 5
                if ($reply.StatusCode -eq 200) { $javaReady=$true; Write-Output "PASS V2 ready: http://localhost:$($state.Port)/ (PID $($child.Id)); use stop.bat"; exit 0 }
            }
            Start-Sleep -Milliseconds 500
        }
        throw 'Startup timeout. Process state retained; use stop.bat. No process was force-killed.'
    } finally { $launchLock.Dispose() }
} catch {
    if($analyticsStartedHere -and !$javaReady){
        if($runDirectory){[IO.File]::WriteAllText((Join-Path $runDirectory 'stop'),$runId)}
        try{Invoke-AnalyticsCommand 'Stop'}catch{Write-Output 'WARNING Managed Python state retained; run stop.bat to inspect normal shutdown.'}
    }
    # Only controlled messages are emitted. Never print native exception values or settings.
    $message = $_.Exception.Message
    if ($message -match '^(Missing configuration:|Invalid .env|Duplicate configuration|DB_URL must|SERVER_PORT must|Java 21|Missing project file:|Oracle |\.env template|Frontend dependencies|npm ci failed|Dependency resolution|Gradle Wrapper|WAR build|V2 |Server port|Process identity|Invalid process|Graceful shutdown|Managed process|Startup timeout)') {
        Write-Output "FAIL $message"
    } else { Write-Output ("FAIL Project command failed ({0}, line {1}). Check local installation, permissions and configuration; values hidden." -f $_.Exception.GetType().Name, $_.InvocationInfo.ScriptLineNumber) }
    exit 1
}
