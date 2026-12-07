# Preview-only policy; never changes connection categories or existing firewall rules.
function Test-PreviewAdministrator {
    ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}
function Test-PreviewPrivateIPv4([string]$Address) {
    $ip=$null
    if(![Net.IPAddress]::TryParse($Address,[ref]$ip) -or $ip.AddressFamily -ne [Net.Sockets.AddressFamily]::InterNetwork){return $false}
    $b=$ip.GetAddressBytes()
    return $b[0] -eq 10 -or ($b[0] -eq 172 -and $b[1] -ge 16 -and $b[1] -le 31) -or ($b[0] -eq 192 -and $b[1] -eq 168)
}
function Get-PreviewLanInterface {
    $candidates=@(Get-NetRoute -AddressFamily IPv4 -DestinationPrefix '0.0.0.0/0' -ErrorAction Stop | ForEach-Object {
        $route=$_;$profile=Get-NetConnectionProfile -InterfaceIndex $route.InterfaceIndex -ErrorAction SilentlyContinue
        if($profile -and [string]$profile.NetworkCategory -eq 'Private'){
            Get-NetIPAddress -InterfaceIndex $route.InterfaceIndex -AddressFamily IPv4 -AddressState Preferred -ErrorAction Stop | Where-Object { Test-PreviewPrivateIPv4 $_.IPAddress } | ForEach-Object {
                [pscustomobject]@{Address=$_.IPAddress;InterfaceIndex=$_.InterfaceIndex;Alias=$_.InterfaceAlias;PrefixLength=$_.PrefixLength}
            }
        }
    } | Sort-Object Address -Unique)
    if($candidates.Count -ne 1){throw 'LAN needs exactly one Private RFC1918 IPv4 gateway interface. Set your trusted home/office connection to Private in Windows Settings. Public is never exposed. Disconnect ambiguous VPN/adapters and retry.'}
    return $candidates[0]
}
function Assert-PreviewLanInterface($Lan) {
    $profile=Get-NetConnectionProfile -InterfaceIndex $Lan.InterfaceIndex -ErrorAction Stop
    $address=@(Get-NetIPAddress -InterfaceIndex $Lan.InterfaceIndex -AddressFamily IPv4 -AddressState Preferred -ErrorAction Stop | Where-Object {$_.IPAddress -eq $Lan.Address -and $_.PrefixLength -eq $Lan.PrefixLength -and $_.InterfaceAlias -eq $Lan.Alias})
    if([string]$profile.NetworkCategory -ne 'Private' -or !$address.Count){throw 'LAN address/profile changed; preview must stop.'}
    $fw=Get-NetFirewallProfile -Name Private -PolicyStore ActiveStore -ErrorAction Stop
    if(!$fw.Enabled -or [string]$fw.DefaultInboundAction -eq 'Allow'){throw 'Private firewall must be enabled with inbound blocking. No firewall settings changed.'}
}
function New-PreviewFirewall([string]$Name,$Lan,[int]$Port,[string]$Java) {
    Assert-PreviewLanInterface $Lan
    $outside=Get-PreviewOutsideSubnet $Lan
    # Explicit narrow blocks override pre-existing broad Java allow rules, without altering them.
    New-NetFirewallRule -Name "$Name-outside" -DisplayName 'ERPModuleV2 preview outside-subnet block' -Group 'ERPModuleV2 Preview Temporary' -PolicyStore ActiveStore -Direction Inbound -Action Block -Enabled True -Profile Any -Protocol TCP -LocalAddress $Lan.Address -LocalPort $Port -RemoteAddress $outside -InterfaceAlias $Lan.Alias -Program $Java -EdgeTraversalPolicy Block -ErrorAction Stop | Out-Null
    New-NetFirewallRule -Name "$Name-nonprivate" -DisplayName 'ERPModuleV2 preview non-Private block' -Group 'ERPModuleV2 Preview Temporary' -PolicyStore ActiveStore -Direction Inbound -Action Block -Enabled True -Profile Public,Domain -Protocol TCP -LocalAddress $Lan.Address -LocalPort $Port -RemoteAddress Any -InterfaceAlias $Lan.Alias -Program $Java -EdgeTraversalPolicy Block -ErrorAction Stop | Out-Null
    New-NetFirewallRule -Name $Name -DisplayName 'ERPModuleV2 temporary synthetic EMP3 preview' -Group 'ERPModuleV2 Preview Temporary' -PolicyStore ActiveStore -Direction Inbound -Action Allow -Enabled True -Profile Private -Protocol TCP -LocalAddress $Lan.Address -LocalPort $Port -RemoteAddress LocalSubnet -InterfaceAlias $Lan.Alias -Program $Java -EdgeTraversalPolicy Block -ErrorAction Stop | Out-Null
}
function Remove-PreviewFirewall([string]$Name,[string]$RunId) {
    if($RunId -notmatch '^[0-9a-f-]{36}$' -or $Name -cne "ERPModuleV2-Preview-$RunId"){throw 'Firewall ownership mismatch; nothing removed.'}
    foreach($ownedName in @($Name,"$Name-outside","$Name-nonprivate")){
        Get-NetFirewallRule -Name $ownedName -PolicyStore ActiveStore -ErrorAction SilentlyContinue | Remove-NetFirewallRule -ErrorAction Stop
    }
}
function Get-PreviewOutsideSubnet($Lan) {
    $b=([Net.IPAddress]::Parse($Lan.Address)).GetAddressBytes()
    $minimum=if($b[0] -eq 10){8}elseif($b[0] -eq 172){12}else{16}
    if($Lan.PrefixLength -lt $minimum -or $Lan.PrefixLength -gt 32){throw 'Unsafe private subnet prefix; no LAN rule created.'}
    $number=[uint64]$b[0]*16777216+[uint64]$b[1]*65536+[uint64]$b[2]*256+[uint64]$b[3]
    $size=[uint64][math]::Pow(2,32-$Lan.PrefixLength)
    $first=[uint64]([math]::Floor($number/$size)*$size);$last=$first+$size-1
    function Format-IPv4([uint64]$Value){'{0}.{1}.{2}.{3}' -f (($Value -shr 24) -band 255),(($Value -shr 16) -band 255),(($Value -shr 8) -band 255),($Value -band 255)}
    return @("0.0.0.0-$(Format-IPv4 ($first-1))","$(Format-IPv4 ($last+1))-255.255.255.255")
}
