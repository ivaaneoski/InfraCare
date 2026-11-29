#!/usr/bin/env bash
set -euo pipefail

# One-time Ubuntu 24.04 VM bootstrap for InfraCare cloud demo
if [[ $EUID -ne 0 ]]; then
  echo "Run as root (sudo ./scripts/linux/bootstrap-vm.sh <owner-ip>)"
  exit 1
fi

OWNER_IP="${1:-}"
apt-get update
apt-get install -y ca-certificates curl gnupg ufw unattended-upgrades

# Install Docker Engine & Compose plugin from official Docker repository
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | gpg --dearmor -o /etc/apt/keyrings/docker.gpg
chmod a+r /etc/apt/keyrings/docker.gpg
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" > /etc/apt/sources.list.d/docker.list
apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin

# Add 2G swap if total RAM <= 4GB
MEM_KB=$(awk '/MemTotal/ {print $2}' /proc/meminfo)
if (( MEM_KB <= 4200000 )) && [[ ! -f /swapfile ]]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# Firewall: deny incoming except 80, 443, and SSH restricted to owner IP
ufw default deny incoming
ufw default allow outgoing
ufw allow 80/tcp
ufw allow 443/tcp
if [[ -n "$OWNER_IP" ]]; then
  ufw allow from "$OWNER_IP" to any port 22 proto tcp
else
  ufw allow 22/tcp
fi
ufw --force enable

echo "Bootstrap complete. Create /opt/infracare/.env (chmod 600) and run scripts/linux/deploy.sh"
