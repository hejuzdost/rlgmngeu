# Runs the offline Duels AI simulator (DuelBrain + DuelSim) and writes the report.
#   powershell -ExecutionPolicy Bypass -File plugin-src\sim\run-sim.ps1 [fights per cell] [all|humans|ladder|scenarios]
param([int]$Fights = 100, [string]$Part = 'all')
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$jdk = Join-Path $root 'tools\jdk\bin'
$out = Join-Path $env:TEMP 'duelsim'
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
& "$jdk\javac.exe" -encoding UTF-8 -d $out (Join-Path $root 'plugin-src\src\main\java\eu\theredline\core\DuelBrain.java') (Join-Path $PSScriptRoot 'eu\theredline\core\DuelSim.java')
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
& "$jdk\java.exe" '-Dstdout.encoding=UTF-8' -cp $out eu.theredline.core.DuelSim $Fights $Part (Join-Path $PSScriptRoot 'RESULTS.md')
