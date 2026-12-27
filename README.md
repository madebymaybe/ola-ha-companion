# S1Scope

S1Scope is our own system for Ola S1 scooters: the **S1Scope Mobile** Android
phone app, the **S1Scope Node** scooter-side service, and the optional
**S1Scope Relay** for remote sync. It works over your home network, through a
relay you run yourself, or through the developer's relay built into the phone
app — and it works alongside Home Assistant.

This is an independent community project. It has nothing to do with Ola
Electric and does not use Ola's cloud, backend, API, or accounts.

**Start here:** [`docs/index.md`](docs/index.md) (published as the project
site) — downloads, how the connection modes work, Home Assistant, and links
to the phone-app setup guides and FAQ.

## Status

The components are implemented and split across repositories:

| Repository | Contents |
| --- | --- |
| [`madebymaybe/s1scope-mobile`](https://github.com/madebymaybe/s1scope-mobile) | S1Scope Mobile Android phone app and optional S1Scope Relay |
| [`madebymaybe/s1scope-node`](https://github.com/madebymaybe/s1scope-node) | S1Scope Node Android head-unit (scooter) service |
| [`madebymaybe/s1scope-protocol`](https://github.com/madebymaybe/s1scope-protocol) | Shared record/protocol code and design documents |
| [`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha) | S1Scope for Home Assistant integration (legacy repo name) |

This repository is the earlier combined checkout/snapshot the split came
from. It is kept as a reference and as the home of the user guides in
[`docs/`](docs/index.md); where its snapshots and the canonical
repositories differ, the canonical repositories win.

Core telemetry is read-only. Current phone-app builds also contain a
separate, experimental Bluetooth lock/unlock feature — see the FAQ in
[`docs/faq.md`](docs/faq.md) before using it.

## Names and legacy identifiers

The user-facing names are **S1Scope Mobile**, **S1Scope Node**, **S1Scope
Relay**, and **S1Scope for Home Assistant**. Some technical identifiers keep
older names so existing installs, links, and Home Assistant setups keep
working:

| Component | User-facing name | Legacy/technical identifiers |
| --- | --- | --- |
| Phone app | S1Scope Mobile | repo `s1scope-mobile`, package `com.s1scope.mobile` |
| Scooter app | S1Scope Node | repo `s1scope-node`, package `com.olaha.telemetry`, namespace `com.olaha.service` |
| Relay | S1Scope Relay | source in `s1scope-mobile/relay`, service/binary `ola-relay` |
| Home Assistant | S1Scope for Home Assistant | repo `ola-ha`, integration domain `ola_scooter`, pairing URI `ola-scooter://` |
| User guide | S1Scope User Guide | repo `ola-ha-companion` |

## Support and security

There is no support email or chat. Report bugs and ask questions in the
[S1Scope issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues).
For security problems, do not open a public issue — use
[private vulnerability reporting](https://github.com/madebymaybe/ola-ha-companion/security/advisories/new).
See [`SECURITY.md`](SECURITY.md) for what not to paste publicly.

## Downloads

- **Android phone:** S1Scope Mobile —
  [download beta APK v0.2.1](https://github.com/madebymaybe/s1scope-mobile/releases/download/v0.2.1/s1scope-mobile-0.2.1-phone.apk)
  ([all releases](https://github.com/madebymaybe/s1scope-mobile/releases))
  (package `com.s1scope.mobile`; Android 10 or newer). Release-signed
  installs can update directly; earlier debug-signed installs must
  be uninstalled once before installing this release-signed APK. The app checks
  `docs/releases.json` automatically about every 3 days and on demand under
  **Settings → App updates** (bottom of the setup/Settings screen).
- **Scooter head unit:** S1Scope Node —
  [download beta APK v0.4.0](https://github.com/madebymaybe/s1scope-node/releases/download/v0.4.0/s1scope-node-0.4.0-scooter.apk)
  ([all releases](https://github.com/madebymaybe/s1scope-node/releases))
  (package `com.olaha.telemetry`). Release-signed v0.3.7/v0.3.8 installs can
  update directly; debug-signed installs need one uninstall/reinstall. Install
  this one only on the head unit, never on your phone.

## Project layout (this repo)

- `scooter-service/` — snapshot of the S1Scope Node Android service.
- `phone-app/` — earlier snapshot of the S1Scope Mobile app. Use the
  [`s1scope-mobile`](https://github.com/madebymaybe/s1scope-mobile) phone app
  for current builds and screens.
- `relay/` — snapshot of the optional S1Scope Relay. Current relay source
  lives in `s1scope-mobile/relay/`.
- `docs/index.md` — project site and user-guide home page.
- `docs/getting-started.md` — S1Scope Mobile quick start, with how-to guides,
  a tutorial, and an FAQ under `docs/how-to/`, `docs/tutorials/`, and
  `docs/faq.md`.
- `docs/ARCHITECTURE.md` and the other documents in `docs/` — design and
  security documents from the combined-checkout era. Read their status
  notes before treating them as current.

## Source and license

The S1Scope Node service was copied from
[`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha) at commit
`50e67ddd16fd972fb91bbe2f8c5c32f840491a85` (the merged `master` snapshot used
when this project was created). It is a snapshot, not a Git submodule, so
future changes to the original service will need to be deliberately reviewed
and brought over. See [`docs/PROVENANCE.md`](docs/PROVENANCE.md) for the
verified snapshot inventory, package identity, and known drift.

This project is GPL-3.0. Keep the included `LICENSE` and `NOTICE` with
redistributed source and binaries. The project is independent and is not
affiliated with, endorsed by, or supported by Ola Electric.

## Safety and privacy goals

- Keep the scooter API local; never expose port `8765` directly to the
  internet.
- Pair a phone through a short-lived, single-use code requiring physical
  access to the scooter.
- Keep readable ride history on the phone.
- If a relay is used, the relay should only route and temporarily queue
  readings; it has no accounts.
- Buffer telemetry on the scooter while offline, then sync it after
  connectivity returns.
- Store no user account or plaintext ride history on a hosted relay.

These are design goals, not blanket guarantees. Current honest limits —
trusted-network-only LAN connection; TLS/authenticated relay streams; queued
batches and addressed live frames end-to-end encrypted between current Node
and Mobile releases, with older app/node combinations falling back to
plaintext while upgrading; end-to-end acks, verified deletion and a QR
pairing handshake not yet implemented — are stated on the
[project site](docs/index.md#honest-limits-before-you-start) and in the
[FAQ](docs/faq.md#privacy-and-safety).
