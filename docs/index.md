# S1 Scope for Ola S1 scooters

> An independent companion for Ola S1 scooters. It reads telemetry from a
> small service running on your own scooter — no Ola Electric cloud, no Ola
> account, and no Ola servers.
>
> Not affiliated with or endorsed by Ola Electric.

S1 Scope is our own companion system — phone app, scooter-side service, and
an optional relay server — built for Ola scooters. Some companion setups
depend on a manufacturer's cloud account, or only work while your phone is
on your home Wi-Fi. This one works at home **and** away: over your own
network, through a relay server you run yourself, or through the developer's
relay built into the app.

```text
At home:    Scooter ──────────────► Phone
Away:       Scooter ──► Relay ────► Phone
Home Assistant also reads the scooter directly on your home network.
```

> **About this site:** this is the user guide. Some older design documents
> in this repository describe an earlier combined version of the project.
> Where they differ, the linked app repositories below are canonical.

## Download — choose your device

There are two different apps. Install each one only on its own device.

| Your device | Get this | Do not install it on |
| --- | --- | --- |
| Android phone | **S1 Scope app** — [download beta APK](https://github.com/madebymaybe/s1scope-mobile/releases/download/v0.1.1/s1scope-mobile-0.1.1-phone.apk) ([all releases](https://github.com/madebymaybe/s1scope-mobile/releases)) (package `com.s1scope.mobile`) | The scooter head unit |
| Scooter head unit | **Scooter telemetry service** — [latest release in ola-ha](https://github.com/madebymaybe/ola-ha/releases/latest) (package `com.olaha.telemetry`) | Your phone |

The phone app beta is available now for Android 10 or newer. If you had an
earlier debug build installed, back up your ride history in the app and
uninstall it once before installing this release-signed APK — the two builds
use different signing keys. Use the scooter-service download only for the
head unit; do not sideload it on your phone.

## How it connects — at home, away, or both

| Mode | Works when | Good for |
| --- | --- | --- |
| **Direct at home** | Phone and scooter are on the same Wi-Fi network (or the scooter hotspot) | Everyday use at home; no server needed |
| **Remote via the developer's relay** | Your phone is anywhere, and the scooter is on Wi-Fi | Checking your scooter while you are out |
| **Remote via your own relay** | Same as above, but you run the relay server yourself | Running everything on your own hardware (advanced) |

For remote sync, your phone can be anywhere — but the scooter still needs
Wi-Fi to send, because Ola blocks non-Ola connections over mobile data. If
the scooter is offline, readings sync later when it is back on Wi-Fi.

## Works alongside Home Assistant

The scooter service also serves Home Assistant on your home network. Home
Assistant is a separate local client, not a sync mode: it discovers the
scooter over mDNS (`_ola-telemetry._tcp`) and pairs with its own fresh
6-digit code from the head unit. Phone pairing is separate, and Home
Assistant does not need a relay.

Full Home Assistant setup lives with the integration itself:
[`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha) — install it
there (the current release installs through HACS as a custom repository),
then discover the scooter in Home Assistant and enter the code shown on the
head unit. Scanning the head-unit QR code with a phone camera does not open
Home Assistant; use discovery plus the code.

## Set up — pick your path

1. **Phone app:** the scooter service is already running on your scooter.
   Start with [Getting Started](getting-started), or the step-by-step
   [connect guide](how-to/connect-to-scooter).
2. **Home Assistant:** follow the guide in
   [`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha). It needs
   the scooter service running first, on the same network.
3. **Nothing installed yet:** installing the scooter service on the head
   unit is the prerequisite for both paths above. That step is advanced
   (sideloading or building), so ask the person helping you to do it with
   the [scooter service notes](https://github.com/madebymaybe/ola-ha).
   A fresh install takes longer than the phone pairing steps below.

Once your phone is connected, try the
[first live ride tutorial](tutorials/first-live-ride), then
[remote sync](how-to/enable-relay-sync).

## Honest limits before you start

- Core telemetry is read-only: readings, status, and history. (Current app
  builds also contain a separate, experimental Bluetooth lock/unlock —
  treat it as experimental and keep the scooter parked and in sight for
  first use.)
- At home, your phone connects directly on your own Wi-Fi. Use it only on
  a network you trust — this connection is not encrypted like a bank
  website. Never expose the scooter port (`8765`) to the internet.
- The developer relay uses TLS and authenticated device streams, but
  payload-level end-to-end encryption is not implemented yet. We do not
  call it end-to-end private.
- Ride history lives on your phone (with backup options in the app), not
  in an Ola account — there is no Ola account involved at any point.

See [Privacy & security questions](faq#privacy-and-safety) for plain-word
details.

## Help

- 📚 [Frequently Asked Questions](faq)
- 📚 [Getting Started](getting-started)
- 📚 [How to view ride history](how-to/view-ride-history)

There is no support email or chat for this project. Ask the person who
installed S1 Scope for you, or check the guides above.

---
GPL-3.0 · Independent community project — not affiliated with, endorsed by,
or supported by Ola Electric. See the repository `NOTICE` file.
