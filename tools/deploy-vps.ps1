# Builds RedlineCore and uploads it to the VPS. It goes live on the server's next restart
# (plugins/update is swapped in by the server itself, as on the PC).
#   powershell -ExecutionPolicy Bypass -File tools\deploy-vps.ps1
# Needs the SSH key login for the user mc (see deploy-vps\NAVOD.md, step 6).
param([string]$Server = '185.32.183.56')
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')

# compiles against the libraries of the local redline-server folder, so keep that folder on the PC
& (Join-Path $PSScriptRoot 'build-plugin.ps1')
$jar = Join-Path $root 'plugin-src\build\RedlineCore.jar'

ssh "mc@$Server" 'mkdir -p ~/redline-server/plugins/update'
if ($LASTEXITCODE -ne 0) { throw 'Could not connect to the VPS as mc' }
Push-Location (Split-Path $jar)
scp RedlineCore.jar "mc@${Server}:redline-server/plugins/update/RedlineCore.jar"
$code = $LASTEXITCODE
Pop-Location
$global:LASTEXITCODE = $code
if ($LASTEXITCODE -ne 0) { throw 'Upload failed' }

# other plugins waiting in redline-server\update\plugins (e.g. GrimAC): to the VPS's update\plugins, which
# apply-updates.sh swaps in at the next start; here they move on to plugins\ so they go up only once
$waiting = Join-Path $root 'redline-server\update\plugins'
$jars = @(Get-ChildItem $waiting -Filter *.jar -ErrorAction SilentlyContinue)
if ($jars.Count -gt 0) {
    ssh "mc@$Server" 'mkdir -p ~/redline-server/update/plugins'
    Push-Location $waiting
    foreach ($j in $jars) {
        scp $j.Name "mc@${Server}:redline-server/update/plugins/$($j.Name)"
        if ($LASTEXITCODE -ne 0) { Pop-Location; throw "Upload of $($j.Name) failed" }
        "Uploaded plugin $($j.Name)"
    }
    Pop-Location
    $plugins = Join-Path $root 'redline-server\plugins'
    foreach ($j in $jars) {
        $base = ($j.BaseName -replace '-[0-9].*$', '')
        Get-ChildItem $plugins -Filter "$base-*.jar" -ErrorAction SilentlyContinue | Remove-Item
        Move-Item $j.FullName (Join-Path $plugins $j.Name) -Force
    }
}
"Uploaded to the VPS - it goes live on the next restart (/restart, or the restart button in /admin)"
