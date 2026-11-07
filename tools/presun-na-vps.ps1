# Celý přesun serveru na VPS najednou. Spouští se dvojklikem na PRESUN-NA-VPS.bat.
# Dá se spouštět opakovaně: co už je hotové, přeskočí.
param([string]$Server = '185.32.183.56')
# errors are checked by hand (Kontrola): with 'Stop', Windows PowerShell 5.1 treats text that ssh writes to stderr as a crash
$ErrorActionPreference = 'Continue'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
# uploads use short paths from this folder
Set-Location $root
$opts = @('-o', 'StrictHostKeyChecking=accept-new', '-o', 'ConnectTimeout=20')

function Krok($n, $text) {
    Write-Host ''
    Write-Host "=== Krok $n z 6: $text" -ForegroundColor Cyan
}
function Ok($text) { Write-Host "    Hotovo: $text" -ForegroundColor Green }
function Heslo {
    Write-Host '    Když se zeptá na heslo: napiš HESLO OD VPS a Enter. Při psaní se nic neukazuje, to je normální.' -ForegroundColor Yellow
}
function Kontrola($co) {
    if ($LASTEXITCODE -ne 0) {
        Write-Host ''
        Write-Host "CHYBA: $co" -ForegroundColor Red
        Write-Host 'Nic se nerozbilo. Zkus PRESUN-NA-VPS.bat spustit znovu, nebo pošli Claudovi, co se tu vypsalo.' -ForegroundColor Yellow
        exit 1
    }
}
function BezHesla($user) {
    & ssh @opts -o BatchMode=yes "$user@$Server" 'true' 2>$null
    return $LASTEXITCODE -eq 0
}

Write-Host 'Přesun serveru RLGMNG na VPS' -ForegroundColor White
Write-Host "VPS: $Server" -ForegroundColor White

# ---------------------------------------------------------------- 1. klíč
Krok 1 'Přihlašování bez hesla'
$key = Join-Path $env:USERPROFILE '.ssh\id_ed25519'
if (-not (Test-Path $key)) {
    New-Item -ItemType Directory -Force (Split-Path $key) | Out-Null
    ssh-keygen -t ed25519 -N '""' -f $key -q
    Kontrola 'nepodařilo se vytvořit klíč'
}
if (BezHesla 'root') {
    Ok 'přihlašování bez hesla už funguje'
} else {
    $pub = (Get-Content "$key.pub" -Raw).Trim()
    Heslo
    # the key goes in the command itself (piping it in loses it on older Windows), and key logins are switched on
    & ssh @opts "root@$Server" "mkdir -p ~/.ssh && chmod 700 ~/.ssh && touch ~/.ssh/authorized_keys && (grep -qxF '$pub' ~/.ssh/authorized_keys || echo '$pub' >> ~/.ssh/authorized_keys) && chmod 600 ~/.ssh/authorized_keys && echo 'PubkeyAuthentication yes' > /etc/ssh/sshd_config.d/00-rlgmng-keys.conf && (systemctl reload ssh || systemctl reload sshd || true)"
    Kontrola 'přihlášení nevyšlo (nejspíš špatné heslo)'
    if (BezHesla 'root') { Ok 'tvoje PC se teď na VPS přihlašuje samo' }
    else { Write-Host '    Bez hesla to nejde, nevadí: na heslo se zeptá ještě párkrát, vždycky ho napiš.' -ForegroundColor Yellow }
}

# ---------------------------------------------------------------- 2. heslo
Krok 2 'Nové heslo k VPS'
$change = Read-Host '    Chceš změnit heslo? Když už jsi ho změnil, napiš n. Jinak a. Pak Enter'
if ($change -match '^[aAyY]') {
    Write-Host '    Napiš NOVÉ heslo, Enter, a pak ho napiš ještě jednou, Enter. Zase se nebude nic ukazovat.' -ForegroundColor Yellow
    Write-Host '    Heslo si někam zapiš.' -ForegroundColor Yellow
    & ssh @opts -t "root@$Server" 'passwd'
    Kontrola 'heslo se nezměnilo (asi se ta dvě nová neshodovala)'
    Ok 'heslo je změněné'
} else {
    Write-Host '    Přeskočeno.'
}

# ---------------------------------------------------------------- 3. příprava VPS
Krok 3 'Příprava VPS (Java, uživatel, firewall)'
& ssh @opts -o BatchMode=yes "root@$Server" 'systemctl is-enabled rlgmng && command -v java' 2>$null | Out-Null
if ($LASTEXITCODE -eq 0) {
    Ok 'VPS už je připravená'
} else {
    Heslo
    & scp @opts -r -q 'deploy-vps' "root@${Server}:/root/"
    Kontrola 'nepodařilo se nahrát instalační soubory'
    & ssh @opts "root@$Server" 'bash /root/deploy-vps/setup.sh'
    Kontrola 'příprava VPS selhala'
    Ok 'VPS je připravená'
}
# always the newest instructions on the VPS, and the key for the user mc (uploads of the plugin)
& scp @opts -r -q 'deploy-vps' "root@${Server}:/root/"
Kontrola 'nepodařilo se nahrát instalační soubory'
& ssh @opts "root@$Server" 'mkdir -p /home/mc/.ssh && cp ~/.ssh/authorized_keys /home/mc/.ssh/ && chown -R mc:mc /home/mc/.ssh && chmod 700 /home/mc/.ssh && chmod 600 /home/mc/.ssh/authorized_keys'
Kontrola 'nepodařilo se nastavit přihlašování pro uživatele mc'

# ---------------------------------------------------------------- 4. server na PC musí být vypnutý
Krok 4 'Vypnutí serveru na PC'
$serverDir = Join-Path $root 'redline-server'  # not $server: PowerShell names ignore case, that would overwrite $Server (the VPS address)
function Bezi { [bool](Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -and $_.CommandLine.Contains($serverDir) }) }
if (Bezi) {
    Write-Host '    Server na tomhle PC ještě běží. Napiš do jeho okna  stop  a zmáčkni Enter.' -ForegroundColor Yellow
    Write-Host '    Počkám, až se vypne...' -ForegroundColor Yellow
    while (Bezi) { Start-Sleep -Seconds 3 }
}
Ok 'server na PC je vypnutý'

# ---------------------------------------------------------------- 5. zabalit a nahrát
Krok 5 'Zabalení a nahrání serveru (podle internetu pár minut)'
$tar = Join-Path $root 'redline-server.tar.gz'
$newest = (Get-ChildItem $serverDir -Recurse -File -ErrorAction SilentlyContinue | Where-Object { $_.FullName -notmatch '\\(logs|backups|java)\\' } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1).LastWriteTime
if ((Test-Path $tar) -and (Get-Item $tar).LastWriteTime -gt $newest) {
    Ok 'balík už je hotový a aktuální'
} else {
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'pack-server.ps1')
    Kontrola 'zabalení selhalo'
}
Write-Host '    Nahrávám... (ukazuje se procento, chvíli to trvá)'
& scp @opts 'redline-server.tar.gz' "root@${Server}:/root/"
Kontrola 'nahrání serveru selhalo'
Ok 'server je nahraný'

# ---------------------------------------------------------------- 6. spustit
Krok 6 'Spuštění serveru na VPS'
& ssh @opts "root@$Server" 'bash /root/deploy-vps/install-server.sh'
Kontrola 'spuštění selhalo'

Write-Host ''
Write-Host '============================================================' -ForegroundColor Green
Write-Host " HOTOVO! Server běží na VPS. Za minutu se připoj na: $Server" -ForegroundColor Green
Write-Host ' Server na PC už nezapínej.' -ForegroundColor Green
Write-Host '============================================================' -ForegroundColor Green
