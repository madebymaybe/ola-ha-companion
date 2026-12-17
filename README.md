# Ola HA Companion

An early-stage project for an Android phone companion to the Ola HA scooter
telemetry service, with an optional self-hosted relay for remote sync.

## Status

Planning scaffold only. The phone app, pairing protocol, encrypted sync, local
ride-history database, and VPS relay are **not implemented**.

The intended product is read-only telemetry, not a replacement for the
manufacturer's account, navigation, firmware-update, or vehicle-control
features. Do not add remote vehicle commands, CAN writes, or lock/unlock paths.

## Project layout

- `scooter-service/` — source snapshot of the existing scooter-side Android
  service.
- `phone-app/` — planned Android companion app; Android is the first target.
- `relay/` — planned optional VPS service, designed to forward encrypted
  telemetry without accounts or access to plaintext ride history.
- `docs/ARCHITECTURE.md` — proposed data flow, security boundaries, and open
  design decisions.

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

- Keep the scooter API read-only and local; never expose port `8765` directly
  to the internet.
- Pair a phone through a short-lived, single-use code requiring physical access
  to the scooter.
- Keep readable ride history on the phone.
- If a relay is used, encrypt telemetry on the scooter for the paired phone;
  the relay should only hold opaque ciphertext temporarily.
- Buffer telemetry durably on the scooter while offline, then sync it after
  connectivity returns.
- Store no user account or plaintext ride history on the hosted relay.

These are design goals, not implemented guarantees. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) before treating any of them as
available behavior.
