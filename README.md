# Ola HA Companion

Our own companion system for Ola S1 scooters: a scooter-side telemetry
service, the S1 Scope Android phone app, and an optional relay for remote
sync. It works over your home network, through a relay you run yourself, or
through the developer's relay built into the phone app — and it works
alongside Home Assistant.

This is an independent community project. It has nothing to do with Ola
Electric and does not use Ola's cloud, backend, API, or accounts.

**Start here:** [`docs/index.md`](docs/index.md) (published as the project
site) — downloads, how the connection modes work, Home Assistant, and links
to the phone-app setup guides and FAQ.

## Status

The components are implemented and split across repositories:

| Repository | Contents |
| --- | --- |
| [`madebymaybe/s1scope-mobile`](https://github.com/madebymaybe/s1scope-mobile) | S1 Scope Android phone app and the optional relay |
| [`madebymaybe/s1scope-node`](https://github.com/madebymaybe/s1scope-node) | Android head-unit (scooter) service |
| [`madebymaybe/s1scope-protocol`](https://github.com/madebymaybe/s1scope-protocol) | Shared record/protocol code and design documents |
| [`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha) | Home Assistant integration and signed scooter-service releases |

This repository is the earlier combined checkout/snapshot the split came
from. It is kept as a reference and as the home of the user guides in
[`docs/`](docs/index.md); where its snapshots and the canonical
repositories differ, the canonical repositories win.

Core telemetry is read-only. Current phone-app builds also contain a
separate, experimental Bluetooth lock/unlock feature — see the FAQ in
[`docs/faq.md`](docs/faq.md) before using it.

## Downloads

- **Android phone:** S1 Scope app —
  [download beta APK v0.1.1](https://github.com/madebymaybe/s1scope-mobile/releases/download/v0.1.1/s1scope-mobile-0.1.1-phone.apk)
  ([all releases](https://github.com/madebymaybe/s1scope-mobile/releases))
  (package `com.s1scope.mobile`; Android 10 or newer). Earlier debug-signed
  installs must be uninstalled once before installing this release-signed APK.
- **Scooter head unit:** telemetry service —
  [`ola-ha` latest release](https://github.com/madebymaybe/ola-ha/releases/latest)
  (package `com.olaha.telemetry`). Install this one only on the head unit,
  never on your phone.

## Project layout (this repo)

- `scooter-service/` — snapshot of the scooter-side Android service.
- `phone-app/` — earlier snapshot of the Android companion app. Use the
  [`s1scope-mobile`](https://github.com/madebymaybe/s1scope-mobile) phone
  app for current builds and screens.
- `relay/` — snapshot of the optional relay server. Current relay source
  lives in `s1scope-mobile/relay/`.
- `docs/index.md` — project site and user-guide home page.
- `docs/getting-started.md` — phone-app quick start, with how-to guides, a
  tutorial, and an FAQ under `docs/how-to/`, `docs/tutorials/`, and
  `docs/faq.md`.
- `docs/ARCHITECTURE.md` and the other documents in `docs/` — design and
  security documents from the combined-checkout era. Read their status
  notes before treating them as current.

## Source and license

The scooter service was copied from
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
trusted-network-only LAN connection, TLS/authenticated relay streams with
payload-level end-to-end encryption not yet implemented — are stated on the
[project site](docs/index.md#honest-limits-before-you-start) and in the
[FAQ](docs/faq.md#privacy-and-safety).
