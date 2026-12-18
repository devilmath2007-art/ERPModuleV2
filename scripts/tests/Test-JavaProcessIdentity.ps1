# Isolated regression: no real process lookup, stop signal, server or database.
$ErrorActionPreference='Stop'
$tokens=$null;$errors=$null
$ast=[Management.Automation.Language.Parser]::ParseFile((Join-Path $PSScriptRoot '..\Project.Common.ps1'),[ref]$tokens,[ref]$errors)
if($errors.Count){throw 'Common script parse failed'}
$definition=$ast.Find({param($node) $node -is [Management.Automation.Language.FunctionDefinitionAst] -and $node.Name -eq 'Get-ManagedProcess'},$true)
. ([scriptblock]::Create($definition.Extent.Text))
$script:ProjectRoot='C:\fixture'
$war=Join-Path $script:ProjectRoot 'build\libs\ERPModuleV2-0.0.1-SNAPSHOT.war'
$stamp=[datetime]::Parse('2026-12-15T08:52:53.1246650Z').ToUniversalTime()
$run='a'*32
$script:fixture=[pscustomobject]@{ProcessId=123;Name='java.exe';CommandLine="java -Derp.runtime.id=$run -jar $war";CreationDate=$stamp}
function Get-CimInstance {param($ClassName,$Filter) if($Filter -eq 'ProcessId=999'){return $null};if($Filter -ne 'ProcessId=123'){throw 'Unexpected lookup'};return $script:fixture}
$state=[pscustomobject]@{ProcessId=123;RunId=$run;CreatedUtc=$stamp.ToString('o')}
$checks=0
function Assert-Rejected {
    $rejected=$false
    try {$value=Get-ManagedProcess $state;$rejected=$null -eq $value} catch {$rejected=$true}
    if(!$rejected){throw 'Invalid identity accepted'}
    $script:checks++
}
foreach($date in @($stamp.ToString('o'),$stamp,$stamp.ToLocalTime(),'2026-12-15T17:52:53.1246650+09:00',('{"CreatedUtc":"'+$stamp.ToString('o')+'"}'|ConvertFrom-Json).CreatedUtc)){
    $state.CreatedUtc=$date
    if(!(Get-ManagedProcess $state)){throw 'Valid identity rejected'}
    $checks++
}
foreach($date in @($stamp.AddTicks(1),$stamp.AddTicks(-1),'invalid','', $null,'2026-12-15T08:52:53.1246650','2026-99-15T08:52:53.1246650Z',[datetime]::SpecifyKind($stamp,[DateTimeKind]::Unspecified))){
    $state.CreatedUtc=$date;Assert-Rejected
}
$state.CreatedUtc=$stamp
$state.ProcessId=999;Assert-Rejected;$state.ProcessId=123
$script:fixture.ProcessId=999;Assert-Rejected;$script:fixture.ProcessId=123
foreach($command in @("java -Derp.runtime.id=$('b'*32) -jar $war","java -Derp.runtime.id=$run -jar C:\unrelated.war")){
    $original=$script:fixture.CommandLine;$script:fixture.CommandLine=$command;Assert-Rejected;$script:fixture.CommandLine=$original
}
$script:fixture.Name='unrelated.exe';Assert-Rejected
Write-Output "PASS isolated Java identity checks=$checks PowerShell=$($PSVersionTable.PSVersion)"
