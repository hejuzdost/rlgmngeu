#!/usr/bin/env bash
# Turns on RCON for the crew.sk shop (automatic VIP after a purchase). Run as root:  bash /root/deploy-vps/enable-rcon.sh
# Makes a new random password each time it runs (then it has to be changed on crew.sk too).
# The plugin lets RCON run only "rank <nick> vip|vip+ <days>", so the password can't do anything else.
set -euo pipefail
props=/home/mc/redline-server/server.properties
port=25575
[ -f "$props" ] || { echo "server.properties not found: $props"; exit 1; }

# (head first: "tr < /dev/urandom | head" ends tr with SIGPIPE, which pipefail turns into an exit)
pass=$(head -c 512 /dev/urandom | tr -dc 'A-Za-z0-9' | cut -c1-32)
[ ${#pass} -ge 24 ] || { echo "Could not make a password"; exit 1; }

set_prop() {
    if grep -q "^$1=" "$props"; then sed -i "s|^$1=.*|$1=$2|" "$props"; else echo "$1=$2" >> "$props"; fi
}
set_prop enable-rcon true
set_prop rcon.port "$port"
set_prop rcon.password "$pass"
set_prop broadcast-rcon-to-ops false
chown mc:mc "$props"
chmod 600 "$props"

{ ufw allow "$port"/tcp >/dev/null && echo "Firewall: port $port open"; } \
    || echo "ufw is not available - open TCP $port in the crew.sk panel if the shop can't connect"

echo
echo "RCON is on. Fill this in on crew.sk:"
echo "   IP:     $(curl -s -4 ifconfig.me 2>/dev/null || hostname -I | awk '{print $1}')"
echo "   Port:   $port"
echo "   Heslo:  $pass"
echo
echo "Then restart the server:  systemctl restart rlgmng"
