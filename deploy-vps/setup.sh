#!/usr/bin/env bash
# One-time preparation of the VPS (Ubuntu 24.04). Run as root:  bash /root/deploy-vps/setup.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"

echo "== system updates and tools"
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get -y upgrade
apt-get install -y wget gpg tmux ufw tar

echo "== Java 25 (Eclipse Temurin)"
wget -qO- https://packages.adoptium.net/artifactory/api/gpg/key/public | gpg --dearmor --yes -o /usr/share/keyrings/adoptium.gpg
echo "deb [signed-by=/usr/share/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb $(. /etc/os-release; echo "$VERSION_CODENAME") main" > /etc/apt/sources.list.d/adoptium.list
apt-get update
apt-get install -y temurin-25-jre
java -version

echo "== user 'mc' (the server never runs as root)"
id mc >/dev/null 2>&1 || useradd -m -s /bin/bash mc
mkdir -p /home/mc/redline-server
chown -R mc:mc /home/mc

echo "== 2 GB swap (a safety net, so a memory peak doesn't kill the server)"
if ! swapon --show | grep -q /swapfile; then
    { fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile \
        && grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab; } \
        || echo "   swap could not be made here (some VPS types don't allow it) - that's fine"
fi

echo "== firewall: SSH, Minecraft, resource pack"
{ ufw allow 22/tcp && ufw allow 25565/tcp && ufw allow 8164/tcp && ufw --force enable; } \
    || echo "   ufw is not available on this VPS - check the provider's panel for a firewall instead"

echo "== service"
sed 's/\r$//' "$here/rlgmng.service" > /etc/systemd/system/rlgmng.service
systemctl daemon-reload
systemctl enable rlgmng

echo
echo "Done. Next: upload redline-server.tar.gz and run  bash /root/deploy-vps/install-server.sh"
