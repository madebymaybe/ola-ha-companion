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
| Unauthenticated gRPC client | Speaks the relay protocol, opens streams, sends batches | X25519 stream auth is implemented; enforcement is staged while devices are provisioned |
| Malicious paired phone | Valid registration, can fetch its own batches | Should not read other phones' data |
| Network attacker | Can observe/modify traffic if TLS absent | TLS at proxy or relay mandatory |
| Compromised VPS/host | Reads disk and memory | Must only see ciphertext |
| Physical disk thief | Offline access to `/var/lib/ola-relay` | Must only see ciphertext |
| Supply chain | Malicious dependency/update | Pin versions, verified updates |

## Entry points

- `443/tcp` nginx TLS/HTTP2 gRPC endpoint; it proxies to the relay's
  loopback-only `127.0.0.1:50051` listener.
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
- Queued batches are encrypted end-to-end by the scooter for the paired phone
  (`BatchEnvelope` v2); live frames addressed to one phone are encrypted end
  to end (`LiveTelemetryEnvelope` v2). A phone identity private key is wrapped
  at rest by an Android Keystore AES-256-GCM key.
- Per-scooter quota, global cap, TTL reaper, dedupe, exact-retry idempotency.
- Max inbound message size is bounded by configuration.
- No reflection service; no accounts; SQLite with `synchronous=FULL`.
- Device stream authentication uses X25519, keyed BLAKE2b-256 and
  ChaCha20-Poly1305 over a fresh relay challenge. Device public keys are
  registered bind-once per role/device id; stream auth is routing-only and
  grants no deletion authority.

## Known gaps before beta

1. **Relay stream authentication is in a staged rollout.** The verifier and
   device proofs are implemented and integration-tested, but
   `require_stream_authentication` remains false until every beta device has
   its persistent identity and pinned relay public key. It must be enabled
   before the relay is treated as authenticated for beta.
2. ~~No TLS in front of the relay~~ — resolved: nginx terminates TLS on
   `85743642.xyz:443`, the relay is loopback-only and `50051` is closed.
3. ~~No connection limits on the Netty server~~ — resolved: concurrent
   calls, idle/age caps and keepalive policy are configured.
4. **Encryption is implemented for payloads, but the upgrade is staged and
   acks/pairing are incomplete**: queued batches use the v2 `BatchEnvelope`
   and addressed live frames use the v2 `LiveTelemetryEnvelope` (X25519 +
   ChaCha20-Poly1305, routing metadata bound as AAD) once the phone has
   advertised `envelope_v2` during companion provisioning. Devices that have
   not provisioned since updating (and older app builds) still exchange the
   plaintext development envelope. The phone pins the scooter's identity
   public key from the LAN provisioning response (API-key authenticated over
   plain HTTP) rather than a QR pairing handshake. End-to-end ack
   authentication and verified deletion are not implemented, so the node
   retains relay-forwarded acks as advisory. Independent security review is
   outstanding.
5. No log aggregation or disk-space alerting on the VPS.

## Residual risks accepted for beta

- The relay operator (the user) can see routing metadata and can drop or
  delay ciphertext; it cannot forge content within the end-to-end design.
- A compromised VPS can withhold service; it must not yield plaintext once
  both devices are on the v2 envelopes.
- Static-static X25519 is part of both envelopes: compromise of both identity
  private keys later can expose recorded batches, and encrypted live frames,
  captured earlier. Ephemeral DH protects a batch against compromise of only
  one identity key; live frames use only the static-static key.
- Physical access to the scooter/phone defeats app-level protections.
- A malicious tester with a paired phone is trusted for their own scooter
  traffic; revocation is a manual, scooter-authorized operation.
- Device-key registration is bind-once (TOFU): a first connector could squat an
  unregistered device id, and reinstalling a device requires an explicit
  operator key rotation. Automated pairing/identity registration is deferred.

## Out of scope

- Manufacturer cloud services, firmware and the vehicle CAN bus.
- Denial of service by a well-resourced attacker.
- Law-enforcement or provider-level access.
