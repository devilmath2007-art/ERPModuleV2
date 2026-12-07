# Safe mock checks: never adds a firewall rule or changes a network profile.
$ErrorActionPreference='Stop'
. (Join-Path (Split-Path $PSScriptRoot -Parent) 'Emp3-Preview.Network.ps1')
$script:checks=0
function Assert($Condition,[string]$Message){if(!$Condition){throw $Message};$script:checks++}
function Reject([scriptblock]$Code){$failed=$false;try{& $Code|Out-Null}catch{$failed=$true};Assert $failed 'Expected fail-closed rejection'}
foreach($address in @('10.1.2.3','172.16.0.1','172.30.1.17','172.31.255.254','192.168.1.2')){Assert (Test-PreviewPrivateIPv4 $address) 'Private IPv4 rejected'}
foreach($address in @('0.0.0.0','127.0.0.1','169.254.1.2','172.15.1.1','172.32.1.1','8.8.8.8','::1','not-an-ip')){Assert (!(Test-PreviewPrivateIPv4 $address)) 'Unsafe address accepted'}
$script:category='Public';$script:addresses=@('172.30.1.17');$script:enabled=$true
function Get-NetRoute { [pscustomobject]@{InterfaceIndex=8} }
function Get-NetConnectionProfile { [pscustomobject]@{NetworkCategory=$script:category} }
function Get-NetIPAddress { $script:addresses|ForEach-Object{[pscustomobject]@{IPAddress=$_;InterfaceIndex=8;InterfaceAlias='Wi-Fi';PrefixLength=24}} }
function Get-NetFirewallProfile { [pscustomobject]@{Enabled=$script:enabled;DefaultInboundAction='Block'} }
Reject {Get-PreviewLanInterface}
$script:category='Private';$lan=Get-PreviewLanInterface;Assert ($lan.Address -eq '172.30.1.17') 'Wrong interface'
$script:addresses=@('172.30.1.17','10.0.0.1');Reject {Get-PreviewLanInterface};$script:addresses=@('172.30.1.17')
$script:enabled=$false;Reject {Assert-PreviewLanInterface $lan};$script:enabled=$true
$script:category='Public';Reject {Assert-PreviewLanInterface $lan};$script:category='Private'
$script:rules=@()
function New-NetFirewallRule {param($Name,$DisplayName,$Group,$PolicyStore,$Direction,$Action,$Enabled,$Profile,$Protocol,$LocalAddress,$LocalPort,$RemoteAddress,$InterfaceAlias,$Program,$EdgeTraversalPolicy,$ErrorAction);$script:rule=$PSBoundParameters;$script:rules+=@($PSBoundParameters)}
$runId='12345678-1234-1234-1234-123456789012'
New-PreviewFirewall "ERPModuleV2-Preview-$runId" $lan 18089 'C:\jdk\bin\java.exe'
Assert ($script:rules.Count -eq 3) 'Expected allow plus two precedence blocks'
Assert ($script:rules[0].Action -eq 'Block' -and $script:rules[0].Profile -eq 'Any') 'Outside subnet must block all profiles'
Assert (($script:rules[0].RemoteAddress -join ',') -eq '0.0.0.0-172.30.0.255,172.30.2.0-255.255.255.255') 'Subnet complement incorrect'
Assert (($script:rules[1].Profile -join ',') -eq 'Public,Domain' -and $script:rules[1].Action -eq 'Block') 'Non-Private block missing'
Reject {Get-PreviewOutsideSubnet ([pscustomobject]@{Address='172.30.1.17';PrefixLength=0})}
foreach($pair in @(@('PolicyStore','ActiveStore'),@('Profile','Private'),@('RemoteAddress','LocalSubnet'),@('LocalAddress','172.30.1.17'),@('LocalPort',18089),@('InterfaceAlias','Wi-Fi'),@('Program','C:\jdk\bin\java.exe'),@('Protocol','TCP'),@('Direction','Inbound'),@('EdgeTraversalPolicy','Block'))){Assert ($script:rule[$pair[0]] -eq $pair[1]) "Wrong rule $($pair[0])"}
$script:removed=0
function Get-NetFirewallRule {param($Name,$PolicyStore,$ErrorAction);[pscustomobject]@{Name=$Name}}
function Remove-NetFirewallRule {param([Parameter(ValueFromPipeline=$true)]$InputObject);process{$script:removed++}}
Reject {Remove-PreviewFirewall 'some-other-rule' $runId};Assert ($script:removed -eq 0) 'Foreign rule removed'
Remove-PreviewFirewall "ERPModuleV2-Preview-$runId" $runId;Assert ($script:removed -eq 3) 'Owned rules not removed'
@{status='PASS';assertions=$script:checks;actualFirewallMutations=0;actualNetworkChanges=0}|ConvertTo-Json
