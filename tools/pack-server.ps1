# Packs redline-server for the VPS into redline-server.tar.gz (next to this folder's parent).
# Stop the local server first, so the worlds are saved.
#   powershell -ExecutionPolicy Bypass -File tools\pack-server.ps1
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$out = Join-Path $root 'redline-server.tar.gz'
$server = (Resolve-Path (Join-Path $root 'redline-server')).Path
$running = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -and $_.CommandLine.Contains($server) }
if ($running) { throw 'The local server is still running: stop it first (stop in its console), so the worlds are saved.' }

if (Test-Path $out) { Remove-Item -Force $out }
# not needed on Linux: the Windows Java, logs, old backups and the old Paper jar
& "$env:SystemRoot\System32\tar.exe" -czf $out -C $root `
    --exclude 'redline-server/java' --exclude 'redline-server/logs' --exclude 'redline-server/backups' `
    --exclude 'redline-server/*.bak' --exclude 'redline-server/session.lock' --exclude '*/session.lock' `
    redline-server
if ($LASTEXITCODE -ne 0) { throw 'Packing failed' }
"Packed: $out ({0:N0} MB)" -f ((Get-Item $out).Length / 1MB)
