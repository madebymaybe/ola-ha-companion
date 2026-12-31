# Frequently Asked Questions (FAQ)

## Getting connected

### Do I need an account?

No. There is no sign-up and no password, and S1Scope Mobile never uses an Ola
account. You pair your phone with your own scooter using either:

- The **6-digit pairing code** shown on the head unit (works only once), or
- The **API key** shown on the head unit, under manual entry.

See [Getting Started](getting-started).

### How does the phone find my scooter?

On your home Wi-Fi, S1Scope Mobile searches for nearby scooters automatically —
tap yours under **Nearby scooters**, or tap **Scan pairing QR** and scan the
code on the head unit. Typing the host and port by hand is still available
under **Advanced: manual entry**.

### My phone cannot find or reach the scooter. What should I check?

1. Is your phone on the same Wi-Fi network as the scooter, or connected to
   the scooter hotspot?
2. Is S1Scope Node running on the head unit?
3. Stay on the setup screen — searching only runs while it is open.
4. Or use **Advanced: manual entry** with the host (for example
   `192.168.1.42`) and port (`8765` unless the head unit shows another),
   then tap **Check reachability**.

See [How to Connect Your Phone to Your Scooter](how-to/connect-to-scooter).

### Can I scan the QR code on the head unit?

Yes — tap **Scan pairing QR** in S1Scope Mobile and scan the head-unit QR code.
That is for pairing the phone app. (A phone camera scan does not open Home
Assistant; Home Assistant uses discovery plus the 6-digit code — see
[S1Scope for Home Assistant](https://github.com/madebymaybe/ola-ha).)

## Features

### What can S1Scope Mobile do?

- Show live scooter readings and status.
- Record rides and list ride history on your phone.
- Sync readings through a relay when you are away from home, if you turn
  that on.
- Work alongside Home Assistant, which reads the same S1Scope Node service on
  your home network with its own separate pairing.

### Is the phone app read-only?

Core telemetry is read-only: the app reads health, state, and pairing
responses from the scooter. Current builds also contain a separate,
experimental Bluetooth lock/unlock feature. Treat that feature as
experimental, and keep the scooter parked and in sight the first time you
use it.

### How do I keep or back up my ride history?

Ride history is stored on your phone. The app's Connection settings include
**Backup & restore history** options. If you unpair a scooter, the app asks
whether to keep or delete its history.

### How do I update S1Scope Mobile?

S1Scope Mobile checks the [release manifest](releases.json) automatically
about every 3 days (not on every launch, to avoid hammering the manifest
host) and shows an **Update available** dialog when a newer version exists.
You can also open **Settings → App updates → Check for updates** — at the
bottom of the setup/Settings screen — at any time; a manual check always runs
immediately. Updates are
never installed silently: tap **Open download**, open the downloaded APK, and
confirm the Android install prompt. Back up your ride history first if you
want an extra copy. Android may ask you to allow installing unknown apps for
your browser or file manager. To update **S1Scope Node** on the scooter, see
[above](faq#how-do-i-install-or-update-s1scope-node-on-the-scooter) — it can
be updated from this phone.

### How do I install or update S1Scope Node on the scooter?

From S1Scope Mobile, with the phone on the same Wi-Fi as the scooter and the
scooter parked: on the setup screen (Connect your scooter / Settings), open
the **S1Scope Node on this scooter** card, check the scooter address with
**Check scooter**, and tap **Install S1Scope Node** (or **Update** when a
newer release exists). The app downloads Node from the
[release manifest](releases.json), verifies its SHA-256 checksum and the
S1Scope Node release signing key, installs it over ADB (port 5555), starts
it in the background, and leaves the scooter's home screen as it was.

On a fresh scooter, adbd may not trust this phone yet. **Set up scooter
access** authorizes this phone's ADB key through the scooter's diagnostics
service, preserving every key already authorized — including OpenDash
Companion's and your computer's. If your scooter build does not support
automatic setup, the card shows this phone's ADB key to authorize from a
computer instead; you can also install Node from a computer directly with
`adb install` (key injection and install steps are in the
[S1Scope Node notes](https://github.com/madebymaybe/s1scope-node)).

Notes:

- If the scooter has a Node build signed with a different (e.g. debug) key,
  the installer reports that you must uninstall Node on the scooter once
  before installing the release build. Uninstalling removes Node's local
  queue; rides already synced to your phone are unaffected.
- ADB authorization on some builds does not survive a scooter reboot. If a
  later install/update says this phone is not authorized, tap
  **Set up scooter access** again.
- Accessing the head unit over ADB is not offered by Ola and may affect
  warranty. Use it only on your own scooter, parked.

### How often do readings update?

About every 2 seconds while the live screen is open. Rides can also arrive
later by syncing with the scooter or a relay.

## Ride history

### Why do I see "No rides recorded yet"?

Nothing has been recorded or synced yet. Connect to the scooter with the
service running, then open Ride history again.

### Where is my ride history stored?

On your phone. Rides synced from the scooter or a relay are listed there
too. There is no Ola account involved.

## Remote sync (relay)

### Do I need a relay?

No. On your home Wi-Fi, the direct connection is enough. A relay is only
for getting readings while you are away from home.

### What is the developer's relay, and how do I turn it on?

It is a hosted S1Scope Relay server run by the project's developer — not by Ola. Tap
**Connect to developer's relay** on the Connection settings screen (or tick
**Use developer's relay for remote sync** during first setup). The app
fills in the address for you; there is nothing to type.

The two choices behave slightly differently: the first-run tick keeps your
home Wi-Fi preferred with the relay as fallback, while the button prefers
the relay. Either way, the scooter still needs Wi-Fi to send, and you can
turn relay sync off again in Connection settings.

### Can I run my own relay instead?

Yes — that is the advanced option. See
[Run Your Own Relay](how-to/run-your-own-relay), then Path B in
[How to Use Remote Sync](how-to/enable-relay-sync#path-b-your-own-relay-advanced).

### What does an "advisory gap" message mean?

It means the app noticed a missing stretch of readings and is telling you
about it. It does not, by itself, mean readings were lost for good. Check
**Sync status** on the Connection settings screen.

## Home Assistant

### Does S1Scope Mobile work with Home Assistant?

Yes. S1Scope Node serves Home Assistant on your home network
(mDNS `_ola-telemetry._tcp`), and Home Assistant pairs separately with its
own fresh 6-digit code from the head unit. Phone pairing, Home Assistant
pairing, and any relay are independent — you can use any combination.

Full setup lives with S1Scope for Home Assistant:
[`madebymaybe/ola-ha`](https://github.com/madebymaybe/ola-ha).

## Privacy and safety

### Does S1Scope Mobile send my readings to Ola?

No. S1Scope Mobile does not use Ola's cloud, app, or account. Readings go to your
phone, either directly at home or through a relay **only if you turn relay
sync on**.

### If readings pass through a relay, who can see what?

- **No relay (home Wi-Fi only):** readings stay between your scooter and
  your phone on your own network. Use only a network you trust — this
  connection is not encrypted like a bank website — and never expose the
  scooter port (`8765`) to the internet.
- **Developer's relay:** readings pass through a server run by the
  developer (not Ola) over TLS with authenticated device streams. With
  current releases (S1Scope Mobile 0.2.4+ and S1Scope Node 0.4.2+), queued
  telemetry batches and addressed live-status frames are end-to-end encrypted
  between your scooter and phone, so the relay stores and forwards ciphertext
  only; older app/node combinations still fall back to plaintext while
  upgrading. A relay operator can still see connection times, addresses and
  traffic volume, and end-to-end acknowledgements, verified deletion and a QR
  pairing handshake are not implemented yet — so do not treat the whole
  system as end-to-end private.
- **Your own relay:** the operator above is you.

Your API key is stored on your phone. Keep your phone's lock screen on.

## Reporting problems

- **Bug or question:** open an issue in the
  [S1Scope issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues).
  Include your app version when known, your phone/Android version or scooter
  model, and whether you use local Wi-Fi or a relay.
- **Security issue:** do not open a public issue. Use
  [private vulnerability reporting](https://github.com/madebymaybe/ola-ha-companion/security/advisories/new).
  Never post API keys, pairing codes, relay private keys, backup files, or
  screenshots containing real device data publicly.

## Still Have Questions?

- 📚 [Getting Started](getting-started)
- 📚 [Home](index)
- 🏠 [S1Scope for Home Assistant](https://github.com/madebymaybe/ola-ha)

There is no support email or chat. This is a community beta: check the guides
above, report a bug in the [S1Scope issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues),
or ask a question there. For security problems, do not open a public issue —
use [private vulnerability reporting](https://github.com/madebymaybe/ola-ha-companion/security/advisories/new).
