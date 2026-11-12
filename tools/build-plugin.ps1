# Compiles plugin-src into RedlineCore.jar and copies it into the server's plugins folder.
#   powershell -ExecutionPolicy Bypass -File tools\build-plugin.ps1
param([string]$ServerDir = (Join-Path $PSScriptRoot '..\redline-server'))
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$src = Join-Path $root 'plugin-src'
$jdk = Join-Path $PSScriptRoot 'jdk\bin'
$out = Join-Path $src 'build'

if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force "$out\classes" | Out-Null

# compile against every library the server ships (paper-api, adventure, joml, ...)
# (javac argument files treat "\" as an escape character, so use forward slashes)
# (after a Paper update the old versions stay in libraries\: only the newest version of each library counts)
$cp = (Get-ChildItem (Join-Path $ServerDir 'libraries') -Recurse -Filter *.jar |
        Group-Object { $_.Directory.Parent.FullName } |
        ForEach-Object { $_.Group | Sort-Object { $_.Directory.LastWriteTime } -Descending | Select-Object -First 1 } |
        ForEach-Object { $_.FullName -replace '\\', '/' }) -join ';'
# PacketEvents (a soft dependency: the capes ride the players with it)
$pe = Get-ChildItem (Join-Path $ServerDir 'plugins') -Filter 'packetevents*.jar' | Select-Object -First 1
if ($pe) { $cp = $cp + ';' + ($pe.FullName -replace '\\', '/') }
# GrimAC (the anticheat; its API is inside its jar), from plugins\ or still waiting in update\plugins\
$grim = @(Get-ChildItem (Join-Path $ServerDir 'plugins') -Filter 'grimac*.jar') + @(Get-ChildItem (Join-Path $ServerDir 'update\plugins') -Filter 'grimac*.jar' -ErrorAction SilentlyContinue) | Select-Object -First 1
if ($grim) { $cp = $cp + ';' + ($grim.FullName -replace '\\', '/') }
# Vault (our coins as its economy for the Vegas casino games), likewise
$vault = @(Get-ChildItem (Join-Path $ServerDir 'plugins') -Filter 'Vault*.jar') + @(Get-ChildItem (Join-Path $ServerDir 'update\plugins') -Filter 'Vault*.jar' -ErrorAction SilentlyContinue) | Select-Object -First 1
if ($vault) { $cp = $cp + ';' + ($vault.FullName -replace '\\', '/') }
$sources = Get-ChildItem (Join-Path $src 'src\main\java') -Recurse -Filter *.java | ForEach-Object { "`"$($_.FullName -replace '\\', '/')`"" }
Set-Content "$out\sources.txt" $sources -Encoding ascii
Set-Content "$out\cp.txt" "-cp `"$cp`"" -Encoding ascii

& "$jdk\javac.exe" --release 25 -encoding UTF-8 -nowarn "@$out\cp.txt" -d "$out\classes" "@$out\sources.txt"
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }

Copy-Item (Join-Path $src 'src\main\resources\*') "$out\classes" -Recurse
$jar = Join-Path $out 'RedlineCore.jar'
& "$jdk\jar.exe" --create --file $jar -C "$out\classes" .
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed' }

$plugins = Join-Path $ServerDir 'plugins'
New-Item -ItemType Directory -Force $plugins | Out-Null
# A running server still reads classes from the old jar: overwriting it makes them fail to load
# (NoClassDefFoundError, "zip file closed"). Then the jar goes to plugins\update (bukkit.yml
# update-folder), which the server swaps in itself on the next start.
$serverPath = (Resolve-Path $ServerDir).Path
$running = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -and $_.CommandLine.Contains($serverPath) }
if ($running) {
    $update = Join-Path $plugins 'update'
    New-Item -ItemType Directory -Force $update | Out-Null
    Copy-Item $jar $update -Force
    "Built $jar - the server is running, so it waits in $update and goes live on the next restart"
} else {
    # an older build still waiting in plugins\update would replace this one on the next start
    $waiting = Join-Path $plugins 'update\RedlineCore.jar'
    if (Test-Path $waiting) { Remove-Item -Force $waiting }
    Copy-Item $jar $plugins -Force
    "Built $jar and installed it to $plugins"
}
