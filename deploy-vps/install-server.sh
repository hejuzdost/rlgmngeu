#!/usr/bin/env bash
# Unpacks the server uploaded from the PC and starts it. Run as root:
#   bash /root/deploy-vps/install-server.sh [/root/redline-server.tar.gz]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
archive="${1:-/root/redline-server.tar.gz}"
dir=/home/mc/redline-server

[ -f "$archive" ] || { echo "Missing $archive - upload it first"; exit 1; }
systemctl stop rlgmng 2>/dev/null || true

echo "== unpacking $archive"
mkdir -p /home/mc
tar -xzf "$archive" -C /home/mc

echo "== Linux start scripts instead of the Windows ones"
cp "$here/start.sh" "$here/apply-updates.sh" "$here/console.sh" "$dir/"
sed -i 's/\r$//' "$dir"/*.sh
chmod +x "$dir"/*.sh
rm -rf "$dir/java" "$dir/start.bat" "$dir/apply-updates.ps1"

echo "== settings for the VPS"
# the resource pack comes straight from this server (port 8164), not through playit.gg
sed -i 's#^\(  public-url:\).*#\1 ""#' "$dir/plugins/RedlineCore/config.yml"
# start.sh restarts after a crash itself; Spigot's own restart would start a second copy outside the console
sed -i 's/^\(  restart-on-crash:\).*/\1 false/' "$dir/spigot.yml"

chown -R mc:mc /home/mc

echo "== starting"
systemctl start rlgmng
sleep 3
systemctl --no-pager status rlgmng | head -5
echo
echo "The server is starting. Console:  bash $dir/console.sh   (leave it with Ctrl+B, then D)"
