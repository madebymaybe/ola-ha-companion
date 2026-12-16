#!/usr/bin/env bash
# Deploys a built relay distribution to /opt/ola-relay on the VPS.
#
# Usage (on the VPS, as root): deploy.sh /tmp/ola-relay-dist.tar.gz
#
# The tarball is produced locally with:
#   tar -czf ola-relay-dist.tar.gz -C relay/build/install ola-relay
#
# Keeps the previous installation as /opt/ola-relay.prev-<timestamp> for a
# manual rollback, and preserves the live relay.conf.
set -euo pipefail

TARBALL="${1:?usage: deploy.sh <ola-relay-dist.tar.gz>}"
NEW=/opt/ola-relay.new
STAMP=$(date +%Y%m%d%H%M%S)

rm -rf "$NEW"
mkdir -p "$NEW"
tar -xzf "$TARBALL" -C "$NEW" --strip-components=1
cp /opt/ola-relay/relay.conf "$NEW/relay.conf"

chown -R ola:ola "$NEW"
find "$NEW" -type d -exec chmod 755 {} \;
find "$NEW" -type f -exec chmod 644 {} \;
find "$NEW/bin" -type f -exec chmod 755 {} \;
chmod 640 "$NEW/relay.conf"

systemctl stop ola-relay
mv /opt/ola-relay "/opt/ola-relay.prev-$STAMP"
mv "$NEW" /opt/ola-relay
systemctl start ola-relay

sleep 3
echo "--- service ---"
systemctl is-active ola-relay
echo "--- port ---"
ss -tlnp | grep 50051 || true
echo "--- rollback dir: /opt/ola-relay.prev-$STAMP ---"
