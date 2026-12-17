# Threat model (beta)

Scope: the beta deployment of the S1Scope system — Android phone companion,
scooter-side node, and the self-hosted relay on a VPS. It records what we
protect, who we defend against, what is already mitigated, and what remains
before 10–15 external testers can use it.

This is a living document, not a guarantee. The relay is routing-only by
design (ADR-0004): it is untrusted for authenticity, deletion authority and
loss assertion.

## System and trust boundaries

```
scooter node ──(LAN API / local sync)── phone app
      │                                    │
      └──────────── relay (VPS, gRPC) ──────┘
                     ▲
                 operator SSH
```

Trust boundaries:

1. **Scooter node** is trusted for its own data; it holds the pairing
   identities and the plaintext ride history.
2. **Phone app** is trusted for its own installation; it holds the phone
   identity and the decrypted history it synced.
3. **Relay** is untrusted for payload confidentiality and authenticity. It
   must only ever hold opaque ciphertext and routing metadata.
4. **VPS host / provider** is not trusted with plaintext; it can read or
   destroy anything the relay stores.
5. **Network** between devices and relay is untrusted.

## Assets

| Asset | Where it lives | Impact if lost |
|---|---|---|
| Ride history (plaintext) | scooter + phone | High (privacy) |
| Device identity private keys | scooter, phone | High (impersonation) |
| Pairing tokens / shared secrets | scooter, phone | High |
| Relay ciphertext batches | VPS disk | Medium (opaque without keys) |
| Relay routing metadata (device IDs, counts) | VPS DB | Low/Medium (metadata) |
| Relay availability | VPS | Medium (sync stops; no data loss) |
| SSH/root access to VPS | operator | Critical |

## Adversaries

| Adversary | Capability | Notes |
|---|---|---|
| Internet Scanner | Port scans, protocol fuzzing, brute force | Continuous noise; must find nothing useful |
| Unauthenticated gRPC client | Speaks the relay protocol, opens streams, sends batches | The relay currently has placeholder stream auth |
| Malicious paired phone | Valid registration, can fetch its own batches | Should not read other phones' data |
| Network attacker | Can observe/modify traffic if TLS absent | TLS at proxy or relay mandatory |
| Compromised VPS/host | Reads disk and memory | Must only see ciphertext |
| Physical disk thief | Offline access to `/var/lib/ola-relay` | Must only see ciphertext |
| Supply chain | Malicious dependency/update | Pin versions, verified updates |

## Entry points

- `50051/tcp` gRPC relay (currently publicly reachable, no TLS in front).
- `22/tcp` SSH (key-only after hardening).
- Provider API (AIC Cloud) with API key.
- systemd unit `ola-relay` running as `ola`.
- Package updates (`apt`).

## Controls in place (2026-12-17)

Host (`95.135.166.158`, Ubuntu 24.04):

- SSH: key-only; `PermitRootLogin prohibit-password`;
  `PasswordAuthentication no`; `KbdInteractiveAuthentication no`.
- `ufw` active: deny incoming by default; allow `22/tcp`, `80/tcp` (ACME
  renewal) and `443/tcp` only. The relay binds `127.0.0.1:50051` and is not
  publicly reachable.
- TLS at nginx (`85743642.xyz`, Let's Encrypt) terminating HTTP/2 and
  proxying gRPC to the relay over loopback.
- `unattended-upgrades` installed and enabled; pending updates applied.
- Relay runs as dedicated `ola` user from `/opt/ola-relay`; install
  directories are no longer world-writable; `relay.conf` is `640`.

Relay design:

- Stores and forwards opaque ciphertext only; never parses payloads.
- Per-scooter quota, global cap, TTL reaper, dedupe, exact-retry idempotency.
- Max inbound message size is bounded by configuration.
- No reflection service; no accounts; SQLite with `synchronous=FULL`.

## Known gaps before beta

1. **Relay stream authentication is a placeholder.** Anyone who reaches
   `50051` and speaks the protocol can open streams. This is the top gap;
   the real X25519 challenge-response from `docs/SECURITY_CONTRACT.md` must
   land before the relay is treated as safe.
2. ~~No TLS in front of the relay~~ — resolved: nginx terminates TLS on
   `85743642.xyz:443`, the relay is loopback-only and `50051` is closed.
3. ~~No connection limits on the Netty server~~ — resolved: concurrent
   calls, idle/age caps and keepalive policy are configured.
4. **Pairing/encryption are not fully implemented**; the phone currently
   trusts the relay configuration it is given.
5. No log aggregation or disk-space alerting on the VPS.

## Residual risks accepted for beta

- The relay operator (the user) can see routing metadata and can drop or
  delay ciphertext; it cannot forge content within the end-to-end design.
- A compromised VPS can withhold service; it must not yield plaintext.
- Physical access to the scooter/phone defeats app-level protections.
- A malicious tester with a paired phone is trusted for their own scooter
  traffic; revocation is a manual, scooter-authorized operation.

## Out of scope

- Manufacturer cloud services, firmware and the vehicle CAN bus.
- Denial of service by a well-resourced attacker.
- Law-enforcement or provider-level access.
