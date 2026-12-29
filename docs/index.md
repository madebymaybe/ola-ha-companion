# S1Scope for Ola S1 scooters

> An independent project for Ola S1 scooters. It reads telemetry from the
> S1Scope Node service running on your own scooter — no Ola Electric cloud, no Ola
> account, and no Ola servers.
>
> Not affiliated with or endorsed by Ola Electric.

S1Scope is our own system for Ola scooters — the **S1Scope Mobile** phone app,
the **S1Scope Node** scooter-side service, and the optional **S1Scope Relay**
server. Unlike setups that depend on a manufacturer's cloud account, or only
work while your phone is on your home Wi-Fi, this one works at home **and**
away: over your own network, through a relay server you run yourself, or
through the developer's relay built into the app.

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
| Android phone | **S1Scope Mobile** — [download beta APK v0.2.2](https://github.com/madebymaybe/s1scope-mobile/releases/download/v0.2.2/s1scope-mobile-0.2.2-phone.apk) ([all releases](https://github.com/madebymaybe/s1scope-mobile/releases)) (package `com.s1scope.mobile`) | The scooter head unit |
| Scooter head unit | **S1Scope Node** — [download beta APK v0.4.0](https://github.com/madebymaybe/s1scope-node/releases/download/v0.4.0/s1scope-node-0.4.0-scooter.apk) ([all releases](https://github.com/madebymaybe/s1scope-node/releases)) (package `com.olaha.telemetry`) | Your phone |

The S1Scope Mobile beta is available now for Android 10 or newer. If you had
an earlier debug build installed, back up your ride history in the app and
uninstall it once before installing this release-signed APK — the two builds
use different signing keys. Release-signed v0.1.1 and later installs can update
directly. Use the S1Scope Node download only for the head unit; do not sideload it on
your phone. Release-signed Node v0.3.7/v0.3.8 installs can update directly;
debug-signed Node installs need one uninstall/reinstall.

S1Scope Mobile checks for newer releases automatically about every 3 days
and on demand under **Settings → App updates** (at the bottom of the
setup/Settings screen); see the
[FAQ](faq#how-do-i-update-s1scope-mobile) for how updates are installed.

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

The S1Scope Node service also serves Home Assistant on your home network. Home
Assistant is a separate local client, not a sync mode: it discovers the
scooter over mDNS (`_ola-telemetry._tcp`) and pairs with its own fresh
6-digit code from the head unit. Phone pairing is separate, and Home
Assistant does not need a relay.

Full Home Assistant setup lives with **S1Scope for Home Assistant**:
[`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha) — install it
there (the current release installs through HACS as a custom repository),
then discover the scooter in Home Assistant and enter the code shown on the
head unit. Scanning the head-unit QR code with a phone camera does not open
Home Assistant; use discovery plus the code.

## Set up — pick your path

1. **S1Scope Mobile:** S1Scope Node is already running on your scooter.
   Start with [Getting Started](getting-started), or the step-by-step
   [connect guide](how-to/connect-to-scooter).
2. **Home Assistant:** follow the S1Scope for Home Assistant guide in
   [`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha). It needs
   S1Scope Node running first, on the same network.
3. **Nothing installed yet:** installing S1Scope Node on the head unit is
   the prerequisite for both paths above. The easiest way is from S1Scope
   Mobile itself: on the setup screen, the **S1Scope Node on this scooter**
   card installs or updates Node over the scooter's Wi-Fi — no computer
   needed (the scooter must be parked, and on some builds automatic ADB
   setup is not supported; see the
   [FAQ](faq#how-do-i-install-or-update-s1scope-node-on-the-scooter)).
   Installing from a computer also works — see the
   [S1Scope Node notes](https://github.com/madebymaybe/s1scope-node).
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
- The developer relay uses TLS and authenticated device streams. With
  current releases (S1Scope Mobile 0.2.0+ and S1Scope Node 0.4.0+), queued
  telemetry batches and addressed live-status frames are end-to-end encrypted
  between your scooter and phone, so the relay stores and forwards ciphertext
  only. Older app/node combinations still fall back to plaintext while
  upgrading. The relay operator can still see connection times, addresses and
  traffic volume; end-to-end acknowledgements, verified deletion and a QR
  pairing handshake are not implemented yet. We do not call the whole system
  end-to-end private.
- Ride history lives on your phone (with backup options in the app), not
  in an Ola account — there is no Ola account involved at any point.

See [Privacy & security questions](faq#privacy-and-safety) for plain-word
details.

## Help

- 📚 [Frequently Asked Questions](faq)
- 📚 [Getting Started](getting-started)
- 📚 [How to view ride history](how-to/view-ride-history)

There is no support email or chat. This is a community beta: check the guides
above, report a bug in the [S1Scope issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues),
or ask a question there. For security problems, do not open a public issue —
use [private vulnerability reporting](https://github.com/madebymaybe/ola-ha-companion/security/advisories/new).

---
GPL-3.0 · Independent community project — not affiliated with, endorsed by,
or supported by Ola Electric. See the repository `NOTICE` file.
