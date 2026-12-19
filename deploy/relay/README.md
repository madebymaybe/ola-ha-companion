# Relay deployment (AIC Cloud VPS)

Runbook for the self-hosted relay on the beta VPS. Provider: AIC Cloud
(`https://api.aiccloud.in`, dashboard at `aiccloud.in`). Host is Ubuntu 24.04,
reached over SSH as `root` with the `id_ed25519_s1scope_vps` key.

## Host facts

- VPS at `95.135.166.158` (`vps-koex`), Ubuntu 24.04, 2 GiB RAM, 20 GiB disk.
- Relay: systemd unit `ola-relay`, runs as user `ola` from `/opt/ola-relay`,
  listens on `127.0.0.1:50051` (h2c gRPC behind nginx TLS).
- Data: `/var/lib/ola-relay` (SQLite + opaque ciphertext).

## Applied hardening (2026-12-17)

- SSH: key-only. `PermitRootLogin prohibit-password`,
  `PasswordAuthentication no`, `KbdInteractiveAuthentication no`, in
  `/etc/ssh/sshd_config.d/99-aic-allow-root-pass.conf` (the provider's file
  wins by ordering; edit it, not a new `99-*` file).
- `ufw` enabled: default deny incoming; allow only `22/tcp`, `80/tcp` and
  `443/tcp` (the relay's `50051` listener is loopback-only).
- `unattended-upgrades` installed and enabled; all pending updates applied.
- `/opt/ola-relay*` owned by `ola:ola`, not world-writable; `relay.conf` 640.
- `ola-relay.service` sandboxed (see `ola-relay.service` in this directory):
  `ProtectSystem=strict`, `PrivateTmp`, `NoNewPrivileges`, address-family and
  syscall restrictions, `ReadWritePaths=/var/lib/ola-relay`.
- Relay Netty limits: concurrent calls per connection, connection idle/age,
  keepalive policy (`RelayServer.kt`).

After a package upgrade, re-check `ufw status`: a netfilter upgrade can leave
the firewall inactive until re-enabled (`ufw --force enable`).

## Deploy a new relay build

From the repo on the workstation:

```powershell
cd relay
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat build installDist
tar -czf "$env:TEMP\ola-relay-dist.tar.gz" -C build\install ola-relay
scp -i $HOME\.ssh\id_ed25519_s1scope_vps `
    "$env:TEMP\ola-relay-dist.tar.gz" deploy\relay\deploy.sh `
    root@95.135.166.158:/tmp/
ssh -i $HOME\.ssh\id_ed25519_s1scope_vps root@95.135.166.158 `
    "sed -i 's/\r$//' /tmp/deploy.sh; bash /tmp/deploy.sh /tmp/ola-relay-dist.tar.gz"
```

`deploy.sh` keeps `relay.conf`, installs the new distribution and starts the
service. The previous installation stays at
`/opt/ola-relay.prev-<timestamp>`.

Rollback:

```bash
systemctl stop ola-relay
mv /opt/ola-relay /opt/ola-relay.failed
mv /opt/ola-relay.prev-<timestamp> /opt/ola-relay
systemctl start ola-relay
```

## TLS endpoint

Public endpoint: `85743642.xyz:443` (Let's Encrypt certificate, renewed by
certbot's systemd timer). Topology:

```
devices ──TLS/HTTP2──> nginx :443 ──h2c gRPC──> 127.0.0.1:50051 (relay)
```

- DNS: A record `85743642.xyz -> 95.135.166.158` at Namecheap, no AAAA.
- `deploy/relay/nginx-ola-relay.conf` is the nginx site.
- The provider's automatic SSL proxy could not carry gRPC (HTTP/2 with
  trailers); it only forwards HTTP/1.1, so TLS is terminated on the VPS.
- `ufw` allows only `22`, `80`, `443`; `50051` is loopback-only.
- Devices use relay host `85743642.xyz`, port `443`, TLS on
  (`relay_host`/`relay_port`/`relay_tls` prefs on the phone app and the
  scooter's `ola_companion` prefs).

## Relay stream authentication (staged beta rollout)

The relay authenticates both device streams with X25519 + keyed BLAKE2b-256 +
ChaCha20-Poly1305. This is routing authentication only; it does not authorize
record deletion or replace end-to-end acknowledgements.

1. Deploy a relay build containing `RelayKeyTool` with
   `require_stream_authentication=false` initially. Generate the identity on
   the VPS (the private key must not be copied to a workstation or committed):

   ```bash
   cd /opt/ola-relay
   java -cp 'lib/*' com.olaha.relay.auth.RelayKeyToolKt
   ```

   Put `relay_id_hex` and `relay_private_key_hex` in `relay.conf` (mode `640`,
   owned by `ola:ola`) and restart `ola-relay`. Give only
   `relay_public_key_hex` to device owners. Keep a sealed offline backup of the
   private key; losing it requires re-provisioning every device.

2. On each phone, open **Relay sync**, enter the relay host `85743642.xyz`,
   port `443`, TLS on, and the 64-character relay public key. Copy the phone's
   **Phone identity public key** (not its private key) into the scooter node's
   **Companion settings** along with the phone ID. The node generates its own
   persistent scooter identity automatically. Save/apply both apps.

3. Confirm both apps can connect and sync with the relay still in migration
   mode. Then set `require_stream_authentication=true`, restart the relay, and
   verify a fresh reconnect and a negative test with a wrong/tampered proof.

Device keys are registered **bind-once (TOFU)** per `(role, device_id)` in the
relay SQLite database. Reinstalling an app creates a new identity; a replacement
phone/scooter therefore requires an explicit operator key rotation, not a silent
rebind. Back up `/var/lib/ola-relay` before any manual rotation. Local LAN sync
continues to use its existing API-key development handshake and is independent
of the relay public key.

## Local backups and monitoring

Two small standard-library Python scripts and systemd timers live in this
directory and run on the VPS as root. They write only aggregate operational
data; no payloads, keys, or user data are logged or sent in alerts.

- **`relay_backup.py` / `s1scope-relay-backup.timer`** - daily at 03:15 UTC
  (plus a persisted catch-up run after downtime). Snapshots use the SQLite
  backup API for `relay.db` (consistent with WAL), copy `ciphertext/`
  best-effort, check `PRAGMA integrity_check`, write a `manifest.json` with
  sizes/SHA-256, and keep the newest `BACKUP_RETENTION_COUNT` (default 3)
  snapshots under `/root/relay-backups/`. Refuses to run if free disk is below
  `BACKUP_MIN_FREE_MIB` (default 1024 MiB).
- **`relay_monitor.py` / `s1scope-relay-monitor.timer`** - every 5 minutes.
  Checks `ola-relay` and `nginx` active state, loopback port `50051`, root disk
  use (warning 80%, critical 90%), relay data directory size (warning 8192 MiB,
  critical 9800 MiB), TLS certificate expiry (warning 14 days, critical 3
  days), and newest backup age (warning 36 hours, critical 72 hours). Sends
  state changes/recoveries and repeats unresolved alerts every 6 hours through
  Telegram (`ALERT_TELEGRAM_BOT_TOKEN` + `ALERT_TELEGRAM_CHAT_ID`) or optionally
  ntfy (`ALERT_NTFY_URL`); if no channel is configured it only logs. The free
  ntfy.sh service hit its daily message quota from the VPS IP, so Telegram is
  the default choice.

Install or update on the VPS (from this directory on the workstation):

```powershell
$key = "$HOME\.ssh\id_ed25519_s1scope_vps"
ssh -i $key root@95.135.166.158 "install -d -m 0700 /opt/s1scope-relay-ops /root/relay-backups"
scp -i $key relay_monitor.py relay_backup.py s1scope-relay-monitor.service s1scope-relay-monitor.timer s1scope-relay-backup.service s1scope-relay-backup.timer root@95.135.166.158:/tmp/
ssh -i $key root@95.135.166.158 @'
install -m 0700 /tmp/relay_monitor.py /tmp/relay_backup.py /opt/s1scope-relay-ops/
sed -i 's/\r$//' /opt/s1scope-relay-ops/*.py /tmp/s1scope-relay-*.service /tmp/s1scope-relay-*.timer
install -m 0644 /tmp/s1scope-relay-monitor.service /tmp/s1scope-relay-monitor.timer /tmp/s1scope-relay-backup.service /tmp/s1scope-relay-backup.timer /etc/systemd/system/
rm -f /tmp/relay_monitor.py /tmp/relay_backup.py /tmp/s1scope-relay-*.service /tmp/s1scope-relay-*.timer
systemctl daemon-reload
systemctl enable --now s1scope-relay-monitor.timer s1scope-relay-backup.timer
systemctl start s1scope-relay-backup.service
systemctl status s1scope-relay-backup.service --no-pager
'@
```

Create `/etc/s1scope-relay-monitor.env` (mode `600`, root-only) with the
Telegram bot credentials before enabling the timer:

```bash
ALERT_TELEGRAM_BOT_TOKEN=<bot token from @BotFather>
ALERT_TELEGRAM_CHAT_ID=<your numeric chat id>
```

Create a bot with @BotFather, send it a message so it can chat with you, and
look up your chat id (for example through `@userinfobot` or the Bot API
`getUpdates`). Never commit the real token/chat id. Test the configured alert
path once (load the env file explicitly when running by hand):

```bash
set -a; . /etc/s1scope-relay-monitor.env; set +a
python3 /opt/s1scope-relay-ops/relay_monitor.py --test-alert
```

Offsite copy: `pull-offsite-backup.ps1` archives the newest snapshot on the
VPS, pulls that single tarball to `$HOME\relay-backups\` on the workstation,
extracts it, verifies `manifest.json` integrity, and keeps the newest 3 copies.
It is registered as the daily **S1Scope Relay Offsite Backup** Windows
Scheduled Task at 09:00 (interactive logon; if the workstation is off, run the
script manually later). Keep the local copies user-only because relay data is
not yet payload-encrypted at rest on the server.

```powershell
powershell -ExecutionPolicy Bypass -File .\pull-offsite-backup.ps1
```

## Pending

- [x] Local daily relay backups with integrity checks and retention.
- [x] Relay health/disk/quota/TLS/backup monitoring with ntfy alerts.
- [x] Add offsite pull script (`pull-offsite-backup.ps1`) with integrity check and local retention.
- [x] Register the offsite pull as a daily Scheduled Task on the workstation (**S1Scope Relay Offsite Backup**, 09:00). Future: move to cloud storage if an always-on destination is desired.
- [ ] Remove `85743642.xyz` from the AIC dashboard's VPS custom domains so
      the old HTTP/1.1 route is not used.
- [ ] Automate pairing/identity provisioning (`docs/SECURITY_CONTRACT.md`);
      beta provisioning is deliberately manual.
- [ ] Provider API automation (DNS, firewall, snapshots) once an API key is
      available: the key is read from an environment variable, never stored in
      the repo.
