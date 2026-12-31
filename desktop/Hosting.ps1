# Run from the extracted StarSync folder as the Windows user that set up hosting.
[CmdletBinding()]
param([ValidateSet("Install","Pause","Resume","Status","Remove")][string]$Action="Status")
$ErrorActionPreference="Stop"
$identity=[Security.Principal.WindowsIdentity]::GetCurrent()
$name="StarSync Private Cloud "+$identity.User.Value
$homeDir=Join-Path $env:LOCALAPPDATA "StarSync\PrivateCloud"
$task=Get-ScheduledTask -TaskName $name -TaskPath '\' -ErrorAction SilentlyContinue
if($task -and $task.Description -ne 'StarSync private cloud host v0.7'){throw 'Another task uses this name.'}
if($Action -eq 'Status'){
    if($task){$task | Select-Object TaskName,State}else{Write-Output 'Not installed'}
    $statusFile=Join-Path $homeDir 'hosting-status.txt'
    if(Test-Path -LiteralPath $statusFile){Write-Output 'Last heartbeat (UTC)';Get-Content -LiteralPath $statusFile}
    if(Test-Path (Join-Path $homeDir 'live-status.txt')){Get-Content (Join-Path $homeDir 'live-status.txt')}
    return
}
if(-not ([Security.Principal.WindowsPrincipal]$identity).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)){
    throw 'Use elevated PowerShell under the same Windows account that configured StarSync.'
}
if($Action -eq 'Install'){
    if($task){throw 'Already installed. Use Resume or Remove first.'}
    $java=Join-Path $PSScriptRoot 'runtime\bin\java.exe'
    $jar=Join-Path $PSScriptRoot 'app\StarSync.jar'
    foreach($file in @($java,$jar,(Join-Path $homeDir 'background-ip.txt'),(Join-Path $homeDir 'host.p12'))){
        if(!(Test-Path -LiteralPath $file -PathType Leaf)){throw "Missing $file. Extract the app, prepare always-on hosting, then stop the interactive host."}
    }
    $argsText='-cp "'+$jar+'" io.nexora.sync.HostDaemon'
    $exec=New-ScheduledTaskAction -Execute $java -Argument $argsText -WorkingDirectory $PSScriptRoot
    $trigger=New-ScheduledTaskTrigger -AtStartup
    $principal=New-ScheduledTaskPrincipal -UserId $identity.Name -LogonType S4U -RunLevel Limited
    $settings=New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1) -MultipleInstances IgnoreNew -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
    Register-ScheduledTask -TaskName $name -TaskPath '\' -Action $exec -Trigger $trigger -Settings $settings -Principal $principal -Description 'StarSync private cloud host v0.7' | Out-Null
    Start-ScheduledTask -TaskName $name
    Write-Output 'Started. Run Hosting.ps1 -Action Status to check the heartbeat.'
    return
}
if(!$task){throw 'This user has no StarSync background task.'}
switch($Action){
    'Pause' {Disable-ScheduledTask -TaskName $name | Out-Null; Stop-ScheduledTask -TaskName $name}
    'Resume' {Enable-ScheduledTask -TaskName $name | Out-Null; Start-ScheduledTask -TaskName $name}
    'Remove' {Disable-ScheduledTask -TaskName $name | Out-Null;Stop-ScheduledTask -TaskName $name;Unregister-ScheduledTask -TaskName $name -Confirm:$false}
}

