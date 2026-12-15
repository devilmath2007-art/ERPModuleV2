# Isolated identity regression: no real process lookup, stop signal, server or database.
$ErrorActionPreference='Stop'
$tokens=$null;$errors=$null
$ast=[Management.Automation.Language.Parser]::ParseFile((Join-Path $PSScriptRoot '..\Analytics.ps1'),[ref]$tokens,[ref]$errors)
if($errors.Count){throw 'Analytics script parse failed'}
$definition=$ast.Find({param($node) $node -is [Management.Automation.Language.FunctionDefinitionAst] -and $node.Name -eq 'Get-PythonProcess'},$true)
. ([scriptblock]::Create($definition.Extent.Text))
$python='C:\fixture\python\.venv\Scripts\python.exe'
$stamp=[datetime]::Parse('2026-12-10T07:04:22.8841700Z').ToUniversalTime()
$run='a'*32
$script:fixture=[pscustomobject]@{ProcessId=123;ExecutablePath=$python;CommandLine="`"$python`" -m app.server --run-id $run";CreationDate=$stamp}
function Get-CimInstance {param($ClassName,$Filter) if($Filter -ne 'ProcessId=123'){throw 'Unexpected PID lookup'};return $script:fixture}
$state=[pscustomobject]@{ProcessId=123;RunId=$run;CreatedUtc=$stamp.ToString('o')}
$checks=0
foreach($date in @($stamp.ToString('o'),$stamp)){
    $state.CreatedUtc=$date
    if(!(Get-PythonProcess $state)){throw 'Valid identity rejected'}
    $checks++
}
foreach($field in @('RunId','CreatedUtc')){
    $original=$state.$field
    $state.$field=if($field -eq 'RunId'){'b'*32}else{$stamp.AddTicks(1)}
    $rejected=$false
    try{Get-PythonProcess $state|Out-Null}catch{$rejected=$true}
    if(!$rejected){throw "$field mismatch accepted"}
    $state.$field=$original;$checks++
}
$script:fixture.ExecutablePath='C:\fixture\unrelated\python.exe'
$rejected=$false
try{Get-PythonProcess $state|Out-Null}catch{$rejected=$true}
if(!$rejected){throw 'Unrelated executable accepted'}
$checks++
$script:fixture=$null
if($null -ne (Get-PythonProcess $state)){throw 'Exited process accepted'}
$checks++
Write-Output "PASS isolated Python identity checks=$checks"
