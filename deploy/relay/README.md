# Relay deployment (AIC Cloud VPS)

Runbook for the self-hosted relay on the beta VPS. Provider: AIC Cloud
(`https://api.aiccloud.in`, dashboard at `aiccloud.in`). Host is Ubuntu 24.04,
reached over SSH as `root` with the `id_ed25519_s1scope_vps` key.

## Host facts

- VPS at `95.135.166.158` (`vps-koex`), Ubuntu 24.04, 2 GiB RAM, 20 GiB disk.
- Relay: systemd unit `ola-relay`, runs as user `ola` from `/opt/ola-relay`,
  listens on `0.0.0.0:50051` (plaintext gRPC until a TLS proxy exists).
- Data: `/var/lib/ola-relay` (SQLite + opaque ciphertext).

## Applied hardening (2026-12-17)

- SSH: key-only. `PermitRootLogin prohibit-password`,
  `PasswordAuthentication no`, `KbdInteractiveAuthentication no`, in
  `/etc/ssh/sshd_config.d/99-aic-allow-root-pass.conf` (the provider's file
  wins by ordering; edit it, not a new `99-*` file).
- `ufw` enabled: default deny incoming; allow `22/tcp` and `50051/tcp`
  (the latter is temporary until the TLS proxy exists).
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

## Pending

- [ ] Buy a domain and point it at the provider's auto-SSL reverse proxy.
- [ ] Confirm the provider proxy speaks gRPC/HTTP2; otherwise run Caddy with
      `grpc` handling on the VPS.
- [ ] Once TLS is in front: bind the relay to `127.0.0.1`, remove the public
      `50051/tcp` ufw rule, and update the relay endpoint in the apps.
- [ ] Implement real relay stream authentication (`docs/SECURITY_CONTRACT.md`);
      the current auth is a placeholder.
- [ ] Provider API automation (DNS, firewall, snapshots) once an API key is
      available: the key is read from an environment variable, never stored in
      the repo.
