# How to Use Remote Sync

Remote sync lets your phone get scooter readings while you are away from
home, through a relay server. There are two ways to use it:

- **Developer's relay (easiest):** already built into the app. One tap.
- **Your own relay (advanced):** you run the relay server yourself.

Your phone can be anywhere for remote sync, but the scooter still needs
Wi-Fi to send — Ola blocks non-Ola connections over mobile data. If the
scooter is offline, readings sync later when it is back on Wi-Fi.

## Before You Start

- Your phone has paired with your scooter over your home Wi-Fi at least
  once. Pairing first is required: the phone sends the relay settings to
  the scooter over that local connection.
- S1Scope Node is running.

## Path A: Developer's relay (one tap)

### Option 1: During first setup

1. Pair your phone as in
   [How to Connect Your Phone to Your Scooter](connect-to-scooter).
2. Tick **Use developer's relay for remote sync**.
3. Finish connecting.

With this choice, your home Wi-Fi stays preferred, and the developer's
relay is used as a fallback when the scooter is not reachable at home.

### Option 2: Later, from Connection settings

1. Open **S1Scope Mobile**.
2. Open **Connection settings**.
3. In the **Developer relay** card, tap **Connect to developer's relay**.

This fills in the developer relay address (with TLS), turns relay sync on,
and prefers the relay over the local scooter connection. Tap
**Save & connect** if the app asks you to save.

![Connection settings screen showing the Developer relay card, relay host and sync status](../images/connection-settings.png)

Good to know: the relay uses TLS and authenticated device streams, and with
current releases (S1Scope Mobile 0.2.4+ and S1Scope Node 0.4.2+) queued
telemetry batches and addressed live-status frames are end-to-end encrypted
between your scooter and phone, so the relay stores and forwards ciphertext
only. Older app/node combinations still fall back to plaintext while
upgrading. End-to-end acknowledgements and verified deletion are not
implemented yet. The relay is run by the developer — not by Ola — and a relay
operator can still see connection times, addresses, and how much data passes
through. If that is not acceptable, use home-Wi-Fi-only mode (Path B off) or
your own relay.

### To turn the developer's relay off

1. Open **Connection settings**.
2. Turn off **Enable relay sync (fallback)**.
3. Tap **Save**.

Your phone then only connects directly on your home network.

## Path B: Your own relay (advanced)

Do this only if you (or someone helping you) already run a relay. Full
server setup: [Run Your Own Relay](run-your-own-relay).

1. Open **S1Scope Mobile** and open **Connection settings**.
2. In the relay settings, enter the **Relay host** and **Port** you were
   given for your relay.
3. Turn on **TLS transport** only if your relay uses it.
4. Turn on **Enable relay sync (fallback)**.
5. Leave **Prefer local scooter sync** on if you want home Wi-Fi tried
   first, with your relay as fallback.
6. Tap **Save & connect**.
7. If prompted, pair over your home Wi-Fi first, then tap
   **Send relay keys to scooter** so the scooter trusts your phone through
   the relay.

Check the **Sync status** card on the same screen: **Connection** should
say connected, and stored/synced counts should rise when the scooter is
online.

## Troubleshooting

**Problem**: Remote readings do not arrive

- Is the scooter on Wi-Fi? Remote sync cannot work over mobile data.
- Is S1Scope Node running?
- For your own relay: check the host, port, and TLS setting match your
  relay, and that the relay itself is up.

**Problem**: It worked at home but not away

- At home your phone may be using the direct connection. Away from home it
  needs the relay: re-check Path A or B above, and that relay sync is on.
- Give it a few moments after the scooter rejoins Wi-Fi.

**Problem**: "Send relay keys to scooter" fails

- This step needs a paired home-Wi-Fi connection. Pair first (see the
  connect guide), then try again.

## Related Guides

- [Getting Started with S1Scope Mobile](../getting-started)
- [Run Your Own Relay](run-your-own-relay)
- [How to View Your Ride History](view-ride-history)
- [Frequently Asked Questions](../faq)
