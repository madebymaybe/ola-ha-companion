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

## Pending

- [ ] Remove `85743642.xyz` from the AIC dashboard's VPS custom domains so
      the old HTTP/1.1 route is not used.
- [ ] Implement real relay stream authentication (`docs/SECURITY_CONTRACT.md`);
      the current auth is a placeholder.
- [ ] Provider API automation (DNS, firewall, snapshots) once an API key is
      available: the key is read from an environment variable, never stored in
      the repo.
