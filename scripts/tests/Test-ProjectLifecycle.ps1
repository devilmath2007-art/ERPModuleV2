# Pure filesystem/process doubles; no server, Oracle or real process termination.
$ErrorActionPreference='Stop'
$tokens=$null;$errors=$null
$common=Join-Path $PSScriptRoot '../Project.Common.ps1'
$ast=[Management.Automation.Language.Parser]::ParseFile($common,[ref]$tokens,[ref]$errors)
if($errors.Count){throw 'Common parse failed'}
foreach($name in @('Get-ArtifactHash','Get-WarSourceFingerprint','Assert-WarBuildRecord','Assert-NoActiveBuild','Stop-ManagedJava','Invoke-WarBuild')) {
    $definition=$ast.Find({param($n) $n -is [Management.Automation.Language.FunctionDefinitionAst] -and $n.Name -eq $name},$true)
    . ([scriptblock]::Create($definition.Extent.Text))
}
$fixtureRoot=Join-Path ([IO.Path]::GetTempPath()) ('erp-lifecycle-'+[guid]::NewGuid().ToString('N'))
$script:ProjectRoot=$fixtureRoot
$checks=0
function Check($Condition,[string]$Message){if(!$Condition){throw $Message};$script:checks++}
function Reject([scriptblock]$Operation){$caught=$false;try{& $Operation}catch{$caught=$true};Check $caught 'Expected safe rejection'}
foreach($dir in @('front/src','src/main/java','src/main/resources/static/react','build/libs','.runtime')){
    New-Item -ItemType Directory -Path (Join-Path $fixtureRoot $dir) -Force|Out-Null
}
try {
    $source=Join-Path $fixtureRoot 'front/src/example.jsx';[IO.File]::WriteAllText($source,'source-v1')
    $upper=Join-Path $fixtureRoot 'front/src/Z.jsx';[IO.File]::WriteAllText($upper,'upper')
    $accent=Join-Path $fixtureRoot ('front/src/'+[char]0xe4+'.jsx');[IO.File]::WriteAllText($accent,'accent')
    $war=Join-Path $fixtureRoot 'build/libs/ERPModuleV2-0.0.1-SNAPSHOT.war';[IO.File]::WriteAllText($war,'existing-war')
    $runtime=Join-Path $fixtureRoot '.runtime';$record=Join-Path $runtime 'war-build.json'
    $hash=Get-WarSourceFingerprint
    $expectedEntries=@(('/front/src/Z.jsx:'+(Get-ArtifactHash $upper)),('/front/src/example.jsx:'+(Get-ArtifactHash $source)),('/front/src/'+[char]0xe4+'.jsx:'+(Get-ArtifactHash $accent)))
    $digest=[Security.Cryptography.SHA256]::Create();try{$expected=([BitConverter]::ToString($digest.ComputeHash([Text.Encoding]::UTF8.GetBytes(($expectedEntries -join "`n"))))).Replace('-','')}finally{$digest.Dispose()}
    Check ($hash -eq $expected) 'Source fingerprint must use ordinal ordering across supported shells'
    [IO.File]::WriteAllText((Join-Path $fixtureRoot 'src/main/resources/static/react/generated.js'),'generated')
    Check ((Get-WarSourceFingerprint) -eq $hash) 'Generated React output must not invalidate source fingerprint'
    Reject {Assert-WarBuildRecord $war $record}
    @{Version=1;SourceHash=$hash;WarHash=(Get-FileHash $war).Hash}|ConvertTo-Json|Set-Content $record
    Assert-WarBuildRecord $war $record;Check $true 'Valid artifact rejected'
    [IO.File]::WriteAllText($source,'source-v2');Reject {Assert-WarBuildRecord $war $record}
    [IO.File]::WriteAllText($source,'source-v1');[IO.File]::WriteAllText($war,'modified-war');Reject {Assert-WarBuildRecord $war $record}
    [IO.File]::WriteAllText($war,'existing-war')
    $script:lookup=$null
    function Get-CimInstance {param($ClassName,$Filter) return $script:lookup}
    Assert-NoActiveBuild $runtime;Check $true 'No build record should allow operation'
    $buildRun='b'*32;$created=[datetime]::UtcNow
    @{ProcessId=123;RunId=$buildRun;CreatedUtc=$created.ToString('o')}|ConvertTo-Json|Set-Content (Join-Path $runtime 'build-process.json')
    $script:lookup=[pscustomobject]@{Name='cmd.exe';CommandLine="cmd -PerpBuildRun=$buildRun";CreationDate=$created}
    Reject {Assert-NoActiveBuild $runtime}
    $script:lookup.CommandLine='unrelated';Reject {Assert-NoActiveBuild $runtime}
    $script:lookup=$null;Assert-NoActiveBuild $runtime;Check $true 'Exited build must not block'
    $run='a'*32;New-Item -ItemType Directory -Path (Join-Path $runtime $run)|Out-Null
    $script:alive=$true;$script:portOccupied=$false;$script:waitResult=$true;$script:identityCalls=0
    function Get-ManagedProcess {param($State) $script:identityCalls++;if($script:alive){return [pscustomobject]@{ProcessId=123}}}
    function Get-ListeningProcess {param($Port) if($script:portOccupied){return @(999)};return @()}
    $script:fake=[pscustomobject]@{Handle=123}
    $script:fake|Add-Member ScriptMethod WaitForExit {param($ms) if($script:waitResult){$script:alive=$false};return $script:waitResult}
    $script:fake|Add-Member ScriptMethod Dispose {}
    function Get-Process {param($Id,$ErrorAction) if($script:alive){return $script:fake}}
    $state=[pscustomobject]@{ProcessId=123;RunId=$run;Port=8088}
    Stop-ManagedJava $state $runtime
    Check ($script:identityCalls -eq 2) 'CIM identity must be checked before signalling, not polled during exit'
    Check ([IO.File]::ReadAllText((Join-Path (Join-Path $runtime $run) 'stop')) -eq $run) 'Stop run identity not preserved'
    $script:alive=$true;$script:waitResult=$false;Reject {Stop-ManagedJava $state $runtime}
    $script:alive=$false;$script:portOccupied=$true;Reject {Stop-ManagedJava $state $runtime}
    $script:portOccupied=$false
    # Native build double: an owned, successful command never launches Gradle.
    $script:fakeBuild=[pscustomobject]@{Id=456;Handle=456;ExitCode=0}
    $script:fakeBuild|Add-Member ScriptMethod WaitForExit {param($ms) return $true}
    $script:fakeBuild|Add-Member ScriptMethod Dispose {}
    function Start-Process {param($FilePath,$ArgumentList,$WorkingDirectory,$WindowStyle,[switch]$PassThru,$RedirectStandardOutput,$RedirectStandardError)
        $script:lookup=[pscustomobject]@{CreationDate=[datetime]::UtcNow};return $script:fakeBuild
    }
    Invoke-WarBuild $runtime 1|Out-Null
    Assert-WarBuildRecord $war $record
    Check (@(Get-ChildItem (Join-Path $runtime 'builds') -Recurse -Filter previous.war).Count -eq 1) 'Previous WAR must be preserved'
    $script:lookup=$null;$script:fakeBuild.ExitCode=1
    Reject {Invoke-WarBuild $runtime 1|Out-Null}
    Check ((Get-FileHash $war).Hash -eq (Get-FileHash (Get-ChildItem (Join-Path $runtime 'builds') -Recurse -Filter previous.war|Select-Object -First 1).FullName).Hash) 'Existing WAR changed'
    $script:lookup=$null;$script:fakeBuild.ExitCode=0
    $script:fakeBuild|Add-Member ScriptMethod WaitForExit {param($ms) Start-Sleep -Milliseconds 500;return $false} -Force
    Reject {Invoke-WarBuild $runtime 1|Out-Null}
    Check (Test-Path -LiteralPath (Join-Path $runtime 'build-process.json')) 'Timed-out build identity/log record must remain for safe diagnosis'
    Write-Output "PASS isolated lifecycle checks=$checks PowerShell=$($PSVersionTable.PSVersion)"
} finally {
    $resolved=[IO.Path]::GetFullPath($fixtureRoot)
    $temp=[IO.Path]::GetFullPath([IO.Path]::GetTempPath())
    if(!$resolved.StartsWith($temp,[StringComparison]::OrdinalIgnoreCase) -or (Split-Path $resolved -Leaf) -notlike 'erp-lifecycle-*'){throw 'Unsafe fixture cleanup path'}
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
