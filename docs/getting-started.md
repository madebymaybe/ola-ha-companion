# Getting Started with S1Scope Mobile

Welcome to S1Scope Mobile! This guide connects your phone to your scooter.
The phone steps take a few minutes once S1Scope Node is already running on
your scooter.

S1Scope Mobile shows scooter readings on your phone. Core telemetry is
read-only. You do not need an Ola account — S1Scope never uses one.

## Before you start

- S1Scope Node is running on your scooter's head unit. If it is not installed
  yet, install it from this phone first — see Step 0 below.
- S1Scope Mobile is installed on your Android phone. See
  [Download — choose your device](index#download--choose-your-device)
  and install only the phone app on your phone.
- Your phone is nearby, and you can see the scooter head unit screen.

## Step 0: (Only if needed) Install S1Scope Node from this phone

If the scooter's head unit does not show an S1Scope Node pairing code yet,
Node is not installed. You can install it from S1Scope Mobile — no computer
needed:

1. Put the scooter **parked**, and your phone on the same Wi-Fi as the scooter.
2. Open **S1Scope Mobile**. At the top of the setup screen is the
   **S1Scope Node on this scooter** card.
3. Check the scooter address, then tap **Install S1Scope Node**. The app
   downloads Node, checks its checksum and signing key, authorizes this phone
   for ADB access on the scooter if needed (keeping any keys already
   authorized, including OpenDash Companion's), installs Node, starts it, and
   leaves the scooter's home screen as it was. This restarts the dash screen
   briefly.
4. If automatic setup is not supported on your scooter, the card shows this
   phone's ADB key to authorize from a computer instead; a computer can also
   install Node directly — see the [FAQ](faq#how-do-i-install-or-update-s1scope-node-on-the-scooter).

Then continue with Step 1 below and pair with the code Node shows on the dash.

## Step 1: Join the same network

1. On your phone, open your Wi-Fi settings.
2. Connect to the same Wi-Fi network as the scooter head unit.
   - Or connect to the scooter hotspot, if you use one.

## Step 2: Open S1Scope Mobile and find your scooter

1. Open **S1Scope Mobile**.
2. In **Nearby scooters**, tap your scooter.
   - If only one scooter is found, it is selected for you.
   - You can also tap **Scan pairing QR** and scan the QR code on the head
     unit.
3. If no scooter is found, see
   [How to Connect Your Phone to Your Scooter](how-to/connect-to-scooter).

![S1Scope Mobile setup screen showing Nearby scooters, Scan pairing QR and the pairing-code field](images/setup-screen.png)

## Step 3: Pair with the 6-digit code

1. Look at the scooter head unit. It shows a 6-digit pairing code.
2. Enter the code in S1Scope Mobile.
3. Tap **Pair & connect**.

A pairing code works only once. After pairing, the app saves the API key on
your phone, so you should not need the code again.

## Step 4: (Optional) Turn on remote sync now

During first setup you can tick **Use developer's relay for remote sync**.
With this choice, your home Wi-Fi stays preferred and the developer's relay
is the fallback when you are away.

You can also turn this on later. See
[How to Use Remote Sync](how-to/enable-relay-sync).

## Step 5: See live readings

The live screen opens by itself. Readings update about every 2 seconds
while this screen stays open, and rides also appear in your ride history.

🎉 Congratulations! Your phone is now connected to your scooter.

## Next Steps

- [How to Connect Your Phone to Your Scooter](how-to/connect-to-scooter)
- [How to View Your Ride History](how-to/view-ride-history)
- [How to Use Remote Sync](how-to/enable-relay-sync)
- [Tutorial: Your First Live Ride](tutorials/first-live-ride)
- [Frequently Asked Questions](faq)

## Need Help?

- 📚 [Frequently Asked Questions](faq)
- 🏠 [S1Scope for Home Assistant setup](https://github.com/madebymaybe/ola-ha)

There is no support email or chat. This is a community beta: check the guides
above, report a bug in the [S1Scope issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues),
or ask a question there. For security problems, do not open a public issue —
use [private vulnerability reporting](https://github.com/madebymaybe/ola-ha-companion/security/advisories/new).
