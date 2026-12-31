param([ValidateSet('Install','Start','Stop','Status','Remove')][string]$Action='Status')
$ErrorActionPreference='Stop'
$name='StarSyncHost'
$service=Get-Service -Name $name -ErrorAction SilentlyContinue
$exe=Join-Path $PSScriptRoot 'app\starsync-cloud.exe'
$command='"'+$exe+'" --service'
if($Action -eq 'Status'){if($service){$service}else{'Not installed'};return}
if($Action -eq 'Install'){
 if($service){throw 'Service already installed'}
 if(!(Test-Path $exe) -or !(Test-Path "$env:LOCALAPPDATA\StarSync\PrivateCloud\background-ip.txt")){throw 'Prepare hosting and extract the complete package first'}
 $user=[Security.Principal.WindowsIdentity]::GetCurrent().Name
 $credential=Get-Credential -UserName $user -Message 'Enter the Windows account password for the prepared host'
 if(!$credential -or $credential.UserName -ne $user){throw 'Use the prepared Windows account'}
 New-Service -Name $name -DisplayName 'StarSync Private Cloud' -BinaryPathName $command -Credential $credential -StartupType Automatic
 return
}
if(!$service -or (Get-CimInstance Win32_Service -Filter "Name='StarSyncHost'").PathName -ne $command){throw 'Service does not match this installation'}
if($Action -eq 'Start'){Start-Service $name;return}
Stop-Service $name
if($Action -eq 'Remove'){& sc.exe delete $name}
