param([switch]$IncludeHistory = $true)
. (Join-Path $PSScriptRoot 'Project.Common.ps1')
Set-Location -LiteralPath $script:ProjectRoot
$ErrorActionPreference = 'Stop'

function Test-UnsafeContent([string]$Text) {
    foreach ($secret in $script:KnownSecrets) {
        if ($secret.Length -ge 4 -and $Text.Contains($secret)) { return $true }
    }
    return $Text -match '(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{30,}|sk-[A-Za-z0-9_-]{24,}|-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----)'
}

try {
    $null = & git rev-parse --git-dir 2>$null
    if ($LASTEXITCODE -ne 0) { throw 'Run the safety scan inside the V2 Git repository.' }
    $settings = Get-ProjectSettings
    $script:KnownSecrets = @('DB_PASSWORD', 'INTERNAL_API_KEY', 'OPENAI_API_KEY', 'ERP_REMEMBER_ME_KEY' | ForEach-Object {
        if ($settings.ContainsKey($_) -and ![string]::IsNullOrEmpty($settings[$_])) {
            $settings[$_]
            ConvertTo-PropertyValue $settings[$_]
        }
    }) | Select-Object -Unique
    $paths = @(& git -c core.quotepath=false ls-files --cached --others --exclude-standard | Sort-Object -Unique)
    if ($LASTEXITCODE -ne 0) { throw 'Cannot enumerate upload candidates.' }
    $failures = @()
    foreach ($path in $paths) {
        $path = $path.Trim('"')
        if ($path -match '(^|/)(\.env($|\.(?!example$))|\.runtime/|\.idea/|\.gradle/|node_modules/|build/|dist/)' -or $path -match '\.(log|pem|key|p12|pfx|dmp|dump)$') {
            $failures += "Forbidden tracked/candidate path: $path"
            continue
        }
        $full = Join-Path $script:ProjectRoot $path
        if (Test-Path -LiteralPath $full -PathType Leaf) {
            $text = [Text.Encoding]::UTF8.GetString([IO.File]::ReadAllBytes($full))
            if (Test-UnsafeContent $text) { $failures += "Sensitive content detected: $path" }
        }
    }
    # Inspect index blobs separately: staged data may differ from the working tree.
    $entries = @(& git -c core.quotepath=false ls-files --stage)
    foreach ($entry in $entries) {
        if ($entry -match '^\d+ ([0-9a-f]{40}) \d+\t(.+)$') {
            $objectId = $matches[1]; $path = $matches[2]
            $content = (& git cat-file blob $objectId | Out-String)
            if (Test-UnsafeContent $content) { $failures += "Sensitive index blob: $path" }
        }
    }
    $historyBlobs = 0
    if ($IncludeHistory) {
        foreach ($entry in @(& git rev-list --objects --all)) {
            if ($entry -match '^([0-9a-f]{40})(?: (.*))?$') {
                $objectId = $matches[1]
                if ((& git cat-file -t $objectId) -eq 'blob') {
                    $historyBlobs++
                    $content = (& git cat-file blob $objectId | Out-String)
                    if (Test-UnsafeContent $content) { $failures += "Sensitive historical blob: $objectId" }
                }
            }
        }
    }
    if ($failures.Count) {
        $failures | Select-Object -Unique | ForEach-Object { Write-Output "FAIL $_" }
        exit 1
    }
    Write-Output "PASS Upload candidates=$($paths.Count), index entries=$($entries.Count), historical blobs=$historyBlobs; known local secrets and credential patterns absent."
    Write-Output 'WARNING Pattern/known-value scanning cannot prove absence of all unknown secrets; review staged diff before upload.'
    exit 0
} catch {
    Write-Output 'FAIL Repository safety scan could not complete; no upload should occur. Values hidden.'
    exit 1
}
