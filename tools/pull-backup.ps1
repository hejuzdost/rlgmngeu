# Downloads the newest server backup from the VPS into a folder on this PC (default: zalohy\ next to tools\).
# Run by the scheduled task "RLGMNG zaloha" (daily at 4:30, or as soon as the PC is on after that), or by hand:
#   powershell -ExecutionPolicy Bypass -File tools\pull-backup.ps1
# Needs the SSH key login for the user mc, as tools\deploy-vps.ps1 does.
param(
    [string]$Server = '185.32.183.56',
    [string]$Dest = (Join-Path $PSScriptRoot '..\zalohy'),
    [int]$Keep = 7
)
$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Force $Dest | Out-Null
$Dest = (Resolve-Path $Dest).Path
$log = Join-Path $Dest 'stahovani.log'
function Say([string]$text) {
    $line = "[$(Get-Date -Format 'dd.MM.yyyy HH:mm:ss')] $text"
    $line
    Add-Content -Path $log -Value $line -Encoding utf8
}

try {
    # the newest finished backup on the VPS: name and size (a backup still being written is a .part or .tmp)
    $newest = ssh -o BatchMode=yes -o ConnectTimeout=20 "mc@$Server" 'cd ~/redline-server/backups 2>/dev/null && for f in $(ls -1t rlgmng-*.zip 2>/dev/null | head -1); do echo $f $(stat -c %s $f); done'
    if ($LASTEXITCODE -ne 0) { throw 'Could not connect to the VPS as mc (is the PC online, does the SSH key work?)' }
    if (-not $newest) { Say 'Na VPS zatim neni zadna zaloha.'; exit 0 }
    $name, $size = ($newest.Trim() -split ' ')
    $size = [long]$size
    $target = Join-Path $Dest $name
    if ((Test-Path $target) -and (Get-Item $target).Length -eq $size) { Say "$name uz je stazena."; exit 0 }

    # into a .part first: a half-downloaded file never looks like a backup
    $part = "$target.part"
    if (Test-Path $part) { Remove-Item $part -Force }
    Push-Location $Dest
    scp -o BatchMode=yes -q "mc@${Server}:redline-server/backups/$name" "$name.part"
    $code = $LASTEXITCODE
    Pop-Location
    if ($code -ne 0) { throw "Download of $name failed" }
    if ((Get-Item $part).Length -ne $size) { Remove-Item $part -Force; throw "$name came incomplete" }
    Move-Item $part $target -Force
    Say "Stazeno: $name ($([math]::Round($size / 1MB)) MB)"

    # only the newest few stay here
    Get-ChildItem $Dest -Filter 'rlgmng-*.zip' | Sort-Object Name -Descending | Select-Object -Skip $Keep | ForEach-Object {
        Remove-Item $_.FullName -Force
        Say "Stara zaloha smazana: $($_.Name)"
    }
} catch {
    Say "CHYBA: $($_.Exception.Message)"
    exit 1
}
