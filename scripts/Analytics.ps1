param([Parameter(Mandatory=$true)][ValidateSet('Setup','Check','Start','Stop')][string]$Action)
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
$ErrorActionPreference='Stop'
$runtime=Join-Path $script:ProjectRoot '.runtime'
$statePath=Join-Path $runtime 'python-process.json'
$python=Join-Path $script:ProjectRoot 'python\.venv\Scripts\python.exe'

function Get-PythonProcess($State) {
    if($State.RunId -notmatch '^[a-f0-9]{32}$'){throw 'Python process state invalid; nothing stopped.'}
    $process=Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$State.ProcessId)"
    if(!$process){return $null}
    # PowerShell 7 converts JSON ISO timestamps to DateTime; Windows PowerShell keeps strings.
    $createdUtc=if($State.CreatedUtc -is [datetime]){$State.CreatedUtc.ToUniversalTime().ToString('o')}else{$State.CreatedUtc}
    if($process.ExecutablePath -ne $python -or $process.CommandLine -notmatch ([regex]::Escape("-m app.server --run-id $($State.RunId)")) -or $process.CreationDate.ToUniversalTime().ToString('o') -ne $createdUtc){throw 'Python identity mismatch; unrelated processes protected.'}
    return $process
}
function Test-PythonHealth($Settings) {
    try {
        $response=Invoke-WebRequest -Uri "$($Settings.FASTAPI_URL.TrimEnd('/'))/internal/health" -Headers @{'X-Internal-Key'=$Settings.INTERNAL_API_KEY} -UseBasicParsing -TimeoutSec 3
        $body=$response.Content|ConvertFrom-Json
        return $response.StatusCode -eq 200 -and $body.status -eq 'ready' -and $body.apiVersion -eq 1
    }catch{return $false}
}

try {
    if($Action -eq 'Stop') {
        if(!(Test-Path -LiteralPath $statePath)){Write-Output 'WARNING No managed Python process.';exit 0}
        $state=Get-Content -LiteralPath $statePath -Raw|ConvertFrom-Json
        if(!(Get-PythonProcess $state)){Write-Output 'WARNING Managed Python already exited; no other process touched.';exit 0}
        $managed=Get-Process -Id ([int]$state.ProcessId) -ErrorAction Stop
        try {
            # Pin the process before revalidating: CIM can lose fields during exit.
            $null=$managed.Handle
            if(!(Get-PythonProcess $state)){throw 'Python exited before stop signal; no other process touched.'}
            [IO.File]::WriteAllText((Join-Path (Join-Path $runtime $state.RunId) 'stop'),$state.RunId)
            if(!$managed.WaitForExit(15000)){throw 'Python normal stop timeout; no force kill performed.'}
        }finally{$managed.Dispose()}
        if((Get-ListeningProcess ([int]$state.Port)).Count){throw 'Python exited but port remains occupied; other processes protected.'}
        Write-Output 'PASS Python graceful shutdown and port release';exit 0
    }
    $settings=Get-ProjectSettings
    $enabled=if($settings.ContainsKey('ERP_ANALYTICS_ENABLED')){$settings.ERP_ANALYTICS_ENABLED.ToLowerInvariant()}else{'false'}
    if($enabled -notin @('true','false')){throw 'ERP_ANALYTICS_ENABLED must be true or false.'}
    if($enabled -eq 'false'){Write-Output 'PASS Analytics disabled; Python and internal key are optional.';exit 0}
    if(!$settings.ContainsKey('FASTAPI_PORT')){$settings.FASTAPI_PORT='8000'}
    if(!$settings.ContainsKey('FASTAPI_URL')){$settings.FASTAPI_URL='http://127.0.0.1:8000'}
    $port=0
    if(![int]::TryParse($settings.FASTAPI_PORT,[ref]$port) -or $port -lt 1 -or $port -gt 65535 -or $port -eq [int]$settings.SERVER_PORT){throw 'Invalid FASTAPI_PORT; choose a separate port.'}
    $url=$null
    if(![uri]::TryCreate($settings.FASTAPI_URL,[UriKind]::Absolute,[ref]$url) -or $url.Scheme -ne 'http' -or $url.Host -notin @('127.0.0.1','localhost') -or $url.Port -ne $port -or $url.UserInfo -or $url.Query -or $url.Fragment -or $url.AbsolutePath -ne '/') {throw 'FASTAPI_URL must be a loopback HTTP root with matching FASTAPI_PORT.'}
    if([string]::IsNullOrEmpty($settings.INTERNAL_API_KEY) -or $settings.INTERNAL_API_KEY.Length -lt 32){throw 'INTERNAL_API_KEY must be at least 32 characters (value hidden).'}
    if(!(Test-Path -LiteralPath $runtime)){New-Item -ItemType Directory -Path $runtime|Out-Null}
    Protect-LocalPath $runtime
    if($Action -eq 'Setup') {
        if(!(Test-Path -LiteralPath $python)) {
            $basePython=(Get-Command python.exe -ErrorAction Stop).Source
            $version=& $basePython --version
            if($version -notmatch '^Python 3\.12\.'){throw 'Python 3.12 is required for the pinned environment.'}
            & $basePython -m venv (Join-Path $script:ProjectRoot 'python\.venv')
            if($LASTEXITCODE -ne 0){throw 'Python venv creation failed.'}
        }
        $lock=Join-Path $script:ProjectRoot 'python\requirements.lock'
        $wanted=@(Get-Content -LiteralPath $lock|Where-Object {$_ -and $_ -notmatch '^#'}|Sort-Object)
        $installed=@(& $python -m pip freeze |Sort-Object)
        if(Compare-Object $wanted $installed) {
            & $python -m pip install --no-cache-dir -r $lock *> (Join-Path $runtime 'python-setup.log')
            if($LASTEXITCODE -ne 0){throw 'Python dependency setup failed; inspect local runtime log.'}
        }else{Write-Output 'PASS Existing pinned Python dependencies preserved'}
        & $python -m pip check *> (Join-Path $runtime 'python-dependencies.log')
        if($LASTEXITCODE -ne 0){throw 'Python dependency check failed.'}
        Write-Output 'PASS Python setup complete';exit 0
    }
    if(!(Test-Path -LiteralPath $python)){throw 'Python environment missing; run setup.bat.'}
    $state=$null;$process=$null
    if(Test-Path -LiteralPath $statePath){$state=Get-Content -LiteralPath $statePath -Raw|ConvertFrom-Json;$process=Get-PythonProcess $state}
    if($Action -eq 'Check') {
        if($process){if(!(Test-PythonHealth $settings)){throw 'Python managed process health check failed.'};Write-Output 'PASS Managed Python authenticated health'}
        elseif((Get-ListeningProcess $port).Count){throw 'Python port is occupied by another process; no process stopped.'}
        else{Write-Output 'WARNING Python is configured but not running; start.bat will start it.'}
        Write-Output 'PASS Python configuration and environment';exit 0
    }
    $launchLock=[IO.File]::Open((Join-Path $runtime 'python-launch.lock'),'OpenOrCreate','ReadWrite','None')
    try {
        if($process){if(!(Test-PythonHealth $settings)){throw 'Python managed process health check failed.'};Write-Output 'PASS Managed Python already running';exit 0}
        if((Get-ListeningProcess $port).Count){throw 'Python port is occupied; no process stopped.'}
        $id=[guid]::NewGuid().ToString('N');$directory=Join-Path $runtime $id;New-Item -ItemType Directory -Path $directory|Out-Null
        # Restrict the child's environment. No DB credentials, API tokens or user PYTHONPATH are inherited.
        $saved=@{};Get-ChildItem Env:|ForEach-Object {$saved[$_.Name]=$_.Value}
        try {
            foreach($name in @($saved.Keys)){if($name.ToUpperInvariant() -notin @('SYSTEMROOT','WINDIR','PATH','PATHEXT','COMSPEC','TEMP','TMP','USERPROFILE','APPDATA','LOCALAPPDATA')){[Environment]::SetEnvironmentVariable($name,$null,'Process')}}
            $env:INTERNAL_API_KEY=$settings.INTERNAL_API_KEY;$env:FASTAPI_PORT=$settings.FASTAPI_PORT
            foreach($chatbotName in @('ERP_CHATBOT_RESEARCH_ROOT','ERP_CHATBOT_PYTHON')){if($settings.ContainsKey($chatbotName)){[Environment]::SetEnvironmentVariable($chatbotName,$settings[$chatbotName],'Process')}}
            $env:ERP_PYTHON_RUNTIME_DIRECTORY=$directory;$env:ERP_PYTHON_RUNTIME_ID=$id;$env:PYTHONUTF8='1'
            # Let Windows detach the console; pipe-based redirection can keep the calling script alive.
            # The server opens its own runtime logs before starting Uvicorn.
            $child=Start-Process -FilePath $python -ArgumentList @('-m','app.server','--run-id',$id) -WorkingDirectory (Join-Path $script:ProjectRoot 'python') -WindowStyle Hidden -PassThru
        } finally {
            Get-ChildItem Env:|Where-Object {!$saved.ContainsKey($_.Name)}|ForEach-Object {[Environment]::SetEnvironmentVariable($_.Name,$null,'Process')}
            foreach($name in $saved.Keys){[Environment]::SetEnvironmentVariable($name,$saved[$name],'Process')}
        }
        $process=Get-CimInstance Win32_Process -Filter "ProcessId=$($child.Id)"
        if(!$process){throw 'Python exited before registration; inspect local runtime logs.'}
        $state=@{ProcessId=$child.Id;RunId=$id;Port=$port;CreatedUtc=$process.CreationDate.ToUniversalTime().ToString('o')}
        $state|ConvertTo-Json|Set-Content -LiteralPath $statePath -Encoding UTF8
        $deadline=(Get-Date).AddSeconds(20)
        while((Get-Date) -lt $deadline) {
            if(!(Get-PythonProcess $state)){throw 'Python exited during startup; inspect local runtime logs.'}
            if((Test-Path -LiteralPath (Join-Path $directory 'ready')) -and (Test-PythonHealth $settings)){Write-Output "PASS Python ready on loopback port $port";exit 0}
            Start-Sleep -Milliseconds 200
        }
        throw 'Python startup timeout; state retained for stop.bat.'
    }finally{$launchLock.Dispose()}
}catch {
    $message=$_.Exception.Message
    if($message -match '^(Python|Invalid FASTAPI|INTERNAL_API_KEY|ERP_ANALYTICS_ENABLED|FASTAPI_URL)'){Write-Output "FAIL $message"}
    else{Write-Output 'FAIL Analytics command failed; values hidden. Check local runtime logs and permissions.'}
    exit 1
}
