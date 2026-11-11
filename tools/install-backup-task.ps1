# Sets up the Windows scheduled task "RLGMNG zaloha": tools\pull-backup.ps1 every day at 4:30, and if the PC was
# off then, as soon as it is on again. For this user only, no admin rights needed. Run again to update it;
#   Unregister-ScheduledTask -TaskName 'RLGMNG zaloha'   removes it.
#   powershell -ExecutionPolicy Bypass -File tools\install-backup-task.ps1
$ErrorActionPreference = 'Stop'
$script = (Resolve-Path (Join-Path $PSScriptRoot 'pull-backup.ps1')).Path
$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$script`""
$trigger = New-ScheduledTaskTrigger -Daily -At '04:30'
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -RunOnlyIfNetworkAvailable -ExecutionTimeLimit (New-TimeSpan -Hours 2) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
Register-ScheduledTask -TaskName 'RLGMNG zaloha' -Description 'Stahne nejnovejsi zalohu serveru RLGMNG z VPS do slozky zalohy.' `
    -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
"Naplanovano: kazdy den ve 4:30 (nebo hned po zapnuti PC) se stahne nejnovejsi zaloha."
